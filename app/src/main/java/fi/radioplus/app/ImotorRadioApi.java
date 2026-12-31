package fi.radioplus.app;

import android.content.Context;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.os.SystemClock;
import com.hcn.autoradio.IRadioCallBack;
import com.hcn.autoradio.IRadioServiceAPI;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/**
 * iMotor im_radio_service with a digitally captured FM tuner.
 *
 * system_server plays the tuner whenever radio mode is on, whoever turned it on. The firmware
 * turns radio mode off only for its own app, so Radio+ must do that itself when it loses focus.
 * Outside radio mode the service accepts and reports a tune without sending it to the tuner.
 */
final class ImotorRadioApi extends ConfirmedSourceRadio {
    static final String SERVICE = "im_radio_service";
    static final String DESCRIPTOR = "com.imotor.framework.radio.ILocalRadio";
    /** Reported only while Radio+ holds media focus for the tuner. */
    static final String RADIO_SOURCE = "com.imotor.radio.radioplus";
    private static final String FACTORY = RadioBackendProfile.IMOTOR_PACKAGE;
    private static final BooleanSupplier CURRENT = () -> true;
    private static final long AUDIO_CHECK_MS = 900;

    interface Host {
        /** Runs granted before any change of the new focus session can be delivered. */
        boolean requestFocus(long session, Runnable granted, IntConsumer changes);
        /** Does nothing if a newer session holds focus. */
        void abandonFocus(long session);
        boolean tunerAudible();
        /** Top media-focus package, empty for none or null when unavailable. */
        String focusOwner();
        String packageName();
        void post(Runnable task, long delayMs);
        boolean leftPlaying();
        void rememberPlaying(boolean playing);
        void close();
    }

    private enum Focus { NONE, HELD, SUSPENDED }

    static final class Connections {
        private ImotorRadioApi active;
        private int users;

        ImotorRadioApi acquire(IBinder binder, Context app) throws RemoteException {
            if (active == null || active.asBinder() != binder || !active.live()) {
                if (active != null) active.close();
                active = null;
                users = 0;
                active = new ImotorRadioApi(binder, new ImotorRadioHost(app), 2_500);
            }
            users++;
            return active;
        }

        void release(IRadioServiceAPI api) {
            if (active != null && api == active && --users == 0) {
                active.close();
                active = null;
            }
        }
    }

    private final ImotorRadioWire wire;
    private final Host host;
    private final long timeout;
    private final AtomicLong cancellation = new AtomicLong();
    // Guards everything below. Never wait for a command while holding it, except state.wait().
    private final Object state = new Object();
    private Focus focus = Focus.NONE;
    private long session;
    private boolean closed, synced;
    private int workMode, dial, status;
    private long lastChange;
    // The last name the tuner decoded, and that name while it may belong to an earlier station.
    private String ps = "", decodedPs = "", earlierPs = "";
    private long earlierPsSince;
    long repeatedNameMs = 8_000;

    ImotorRadioApi(IBinder binder, Host host, long timeout) throws RemoteException {
        this.host = host;
        this.timeout = timeout;
        wire = new ImotorRadioWire(binder, host.packageName() + ":" + SystemClock.elapsedRealtimeNanos(), this::onStatus);
        boolean ready = false;
        try {
            // The analog tuner needs a source that the firmware grants only to its own app.
            // On this firmware FM without AM identifies the captured tuner.
            if (wire.call(ImotorRadioWire.IMPLEMENTATION) != 1 || wire.call(ImotorRadioWire.BAND_VALID, 1) != 1
                    || wire.call(ImotorRadioWire.BAND_VALID, 2) != 0) {
                throw new RemoteException("Unsupported iMotor tuner");
            }
            wire.register();
            await(() -> synced, CURRENT, timeout);
            synchronized (state) { if (!synced) throw new RemoteException("iMotor tuner state unavailable"); }
            stopAbandonedPlayback();
            ready = true;
        } finally { if (!ready) close(); }
    }

    /** system_server keeps playing FM if our process died. Stop only a session that we started. */
    private void stopAbandonedPlayback() throws RemoteException {
        if (!host.leftPlaying()) return;
        if (!factoryOwns(host.focusOwner())) wire.call(ImotorRadioWire.RADIO_MODE, 0);
        host.rememberPlaying(false);
    }

    private static boolean factoryOwns(String owner) {
        // Traffic announcements request focus with the .rds suffix.
        return FACTORY.equals(owner) || (FACTORY + ".rds").equals(owner);
    }

    @Override public IBinder asBinder() { return wire.binder(); }

    private boolean live() {
        synchronized (state) { return !closed && wire.binder().isBinderAlive(); }
    }

    private void onStatus(int event, Bundle values) {
        synchronized (state) {
            if (closed) return;
            long now = SystemClock.elapsedRealtime();
            switch (event) {
                case ImotorRadioWire.EVENT_STATION:
                    int next = values.getInt("freq");
                    if (next != dial) {
                        if (dial != 0) forgetName();
                        dial = next;
                        lastChange = now;
                    }
                    break;
                case ImotorRadioWire.EVENT_WORK_MODE:
                    int mode = values.getInt("workmode");
                    if (mode != workMode) lastChange = now;
                    workMode = mode;
                    break;
                case ImotorRadioWire.EVENT_STATUS:
                    status = values.getInt("radiostatus");
                    CharSequence name = values.getCharSequence("psName");
                    receiveName(name == null ? "" : name.toString().trim(), now);
                    synced = true;
                    break;
                default: return;
            }
            state.notifyAll();
        }
    }

    // After a tune the tuner sends blanks, then the last name it decoded, then the new one.
    // The old name can return seconds later and survive several tunes, so a delay after
    // tuning is not enough. Radio+ would save it permanently for the wrong station.
    private void forgetName() {
        ps = "";
        earlierPs = decodedPs;
        earlierPsSince = 0;
    }

    private void receiveName(String name, long now) {
        if (name.isEmpty()) {
            ps = "";
            earlierPsSince = 0;
        } else if (name.equals(earlierPs)) {
            if (earlierPsSince == 0) earlierPsSince = now;
        } else {
            earlierPs = "";
            ps = decodedPs = name;
        }
    }

    // Two frequencies can carry the same station. Accept a repeated name once it stays.
    private String currentName() {
        if (!earlierPs.isEmpty() && earlierPsSince != 0
                && SystemClock.elapsedRealtime() - earlierPsSince >= repeatedNameMs) {
            ps = earlierPs;
            earlierPs = "";
        }
        return ps;
    }

    private interface Condition { boolean met() throws RemoteException; }

    /** Returns whether the condition was met. A canceled request is never met. */
    private boolean await(Condition condition, BooleanSupplier current, long limit) throws RemoteException {
        long deadline = SystemClock.elapsedRealtime() + limit;
        for (;;) {
            if (!isCurrent(current) || !live()) return false;
            if (condition.met()) return true;
            long remaining = deadline - SystemClock.elapsedRealtime();
            if (remaining <= 0) return false;
            synchronized (state) {
                try { state.wait(Math.min(40, remaining)); }
                catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
        }
    }

    private boolean idle() { synchronized (state) { return workMode == 0; } }
    private boolean focused(Focus... accepted) {
        synchronized (state) {
            for (Focus value : accepted) if (focus == value) return true;
            return false;
        }
    }

    private BooleanSupplier guard(BooleanSupplier current) {
        long revision = cancellation.get();
        return () -> revision == cancellation.get() && isCurrent(current);
    }

    private static boolean isCurrent(BooleanSupplier current) {
        return current != null && current.getAsBoolean() && !Thread.currentThread().isInterrupted();
    }

    private static CommandRejectedException rejected(String message) {
        return new CommandRejectedException(message);
    }

    // Playback and focus

    @Override public boolean requestPlayAudio() throws RemoteException { return requestPlayAudio(CURRENT, false); }

    @Override boolean requestPlayAudioForTuning(BooleanSupplier current) throws RemoteException {
        return requestPlayAudio(current, true);
    }

    @Override synchronized boolean requestPlayAudio(BooleanSupplier caller, boolean explicit) throws RemoteException {
        BooleanSupplier current = guard(caller);
        if (!isCurrent(current)) return false;
        if (focused(Focus.HELD) && audible()) return true;
        if (!explicit) throw rejected("iMotor playback requires an explicit request");
        if (!focused(Focus.HELD)) {
            long id;
            synchronized (state) { id = session + 1; }
            Runnable granted = () -> {
                synchronized (state) {
                    session = id;
                    focus = Focus.HELD;
                }
            };
            if (!host.requestFocus(id, granted, change -> onFocus(id, change))) {
                // For example during a phone call. Our suspended FM resumes when it ends.
                if (focused(Focus.SUSPENDED)) return true;
                throw rejected("Media focus is not available");
            }
        }
        startTuner();
        long id = sessionId();
        watchAudio(id, 2);
        if (await(this::audible, () -> isCurrent(current) && focused(Focus.HELD, Focus.SUSPENDED), timeout)) return true;
        if (!isCurrent(current)) return false;
        if (focused(Focus.SUSPENDED)) return true;
        leave(id, false);
        throw rejected("iMotor playback was not confirmed");
    }

    private long sessionId() { synchronized (state) { return session; } }

    private void startTuner() throws RemoteException {
        host.rememberPlaying(true);
        wire.call(ImotorRadioWire.SET_STATE, ImotorRadioWire.STATE_PAUSED, 0);
        wire.call(ImotorRadioWire.RADIO_MODE, 1);
    }

    /** The service stops its player during a seek and restarts it on the station it finds. */
    private boolean audible() { return !idle() || host.tunerAudible(); }

    // Releasing the factory radio or a traffic announcement turns radio mode off, sometimes
    // after we turned it on. Repeat this absolute command, never a tune, while we hold focus.
    private void watchAudio(long id, int checks) {
        host.post(() -> {
            if (sessionId() != id || !focused(Focus.HELD)) return;
            try { if (!audible()) startTuner(); }
            catch (RemoteException gone) { return; }
            if (checks > 1) watchAudio(id, checks - 1);
        }, AUDIO_CHECK_MS);
    }

    /** Called on the host thread. */
    private void onFocus(long id, int change) {
        try {
            if (change == AudioManager.AUDIOFOCUS_LOSS) {
                // The new owner may be the factory radio, which needs radio mode to stay on.
                leave(id, true);
            } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                synchronized (state) { if (session != id || focus != Focus.HELD) return; focus = Focus.SUSPENDED; }
                // Traffic announcements stay audible in this state.
                wire.call(ImotorRadioWire.SET_STATE, ImotorRadioWire.STATE_PAUSED, 1);
            } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
                synchronized (state) { if (session != id || focus != Focus.SUSPENDED) return; focus = Focus.HELD; }
                startTuner();
                watchAudio(id, 2);
            }
            // Keep playing under navigation prompts, as the factory radio does.
        } catch (RemoteException gone) { /* The Binder death recipient handles recovery. */ }
    }

    private void leave(long id, boolean lostFocus) throws RemoteException {
        synchronized (state) {
            if (session != id || focus == Focus.NONE) return;
            focus = Focus.NONE;
            state.notifyAll();
        }
        try {
            stopTuner(id, lostFocus);
        } finally {
            host.abandonFocus(id);
        }
    }

    private void stopTuner(long id, boolean lostFocus) throws RemoteException {
        if (lostFocus) {
            // The firmware records the new owner just after it reports the loss.
            String self = host.packageName();
            await(() -> !self.equals(host.focusOwner()), CURRENT, 600);
            if (factoryOwns(host.focusOwner())) {
                host.rememberPlaying(false);
                return;
            }
        }
        if (!idle()) {
            // The amplifier stays muted if radio mode ends in the middle of a seek.
            wire.call(ImotorRadioWire.STOP_SEEK);
            await(this::idle, CURRENT, 1_500);
        }
        synchronized (state) { if (session != id || focus != Focus.NONE) return; }
        wire.call(ImotorRadioWire.RADIO_MODE, 0);
        wire.call(ImotorRadioWire.SET_STATE, ImotorRadioWire.STATE_PAUSED, 0);
        host.rememberPlaying(false);
    }

    @Override synchronized boolean pauseRadioSource(BooleanSupplier current) throws RemoteException {
        if (!isCurrent(current) || focused(Focus.NONE)) return false;
        leave(sessionId(), false);
        return await(() -> !host.tunerAudible(), CURRENT, timeout);
    }

    /** False during a call and as soon as another app takes media focus. */
    boolean holdsFocus() { return focused(Focus.HELD); }

    /** Stops FM when the playback service ends while the screen still holds this connection. */
    void stopPlayback() {
        cancelPendingAudioStart();
        long id = sessionId();
        host.post(() -> {
            try { leave(id, false); }
            catch (RemoteException gone) { /* Nothing is left to stop. */ }
        }, 0);
    }

    @Override boolean hasPendingAudioStart() { return false; }
    @Override void cancelPendingAudioStart() { cancellation.incrementAndGet(); }

    @Override RadioPlaybackHealthReader.Snapshot readHealth() {
        if (focused(Focus.SUSPENDED)) return new RadioPlaybackHealthReader.Snapshot(true, RADIO_SOURCE, true, true);
        if (focused(Focus.HELD)) return new RadioPlaybackHealthReader.Snapshot(true, RADIO_SOURCE, true, !audible());
        String owner = host.focusOwner();
        if (owner == null || owner.equals(host.packageName())) {
            return new RadioPlaybackHealthReader.Snapshot(false, "", false, false);
        }
        return new RadioPlaybackHealthReader.Snapshot(true, owner.isEmpty() ? "none" : owner, true, true);
    }

    private void close() {
        long id = sessionId();
        try { leave(id, false); }
        catch (RemoteException gone) { /* The service has already stopped. */ }
        synchronized (state) {
            if (closed) return;
            closed = true;
            state.notifyAll();
        }
        try { wire.unregister(); }
        catch (RemoteException gone) { /* The service drops dead callbacks itself. */ }
        host.close();
    }

    // Tuning

    @Override Station station() throws RemoteException {
        int frequency = wire.call(ImotorRadioWire.FREQUENCY);
        // FM1, FM2 and FM3 are factory preset pages for one dial.
        synchronized (state) { return new Station(0, frequency * 10, frequency == dial ? currentName() : ""); }
    }

    @Override void validateTuningTarget(int band, int khz) throws RemoteException {
        if (band != 0 || !FrequencyRules.isValid(band, khz)) throw rejected("Unsupported iMotor tuning target");
        int[] range;
        try { range = wire.fmRange(); }
        catch (RemoteException unavailable) { throw rejected("iMotor FM range could not be read"); }
        int target = khz / 10;
        if (range[2] <= 0 || target < range[0] || target > range[1] || (target - range[0]) % range[2] != 0) {
            throw rejected("Frequency is outside the iMotor FM range");
        }
    }

    @Override synchronized boolean tuneToBand(int band, int khz, BooleanSupplier caller) throws RemoteException {
        BooleanSupplier current = guard(caller);
        if (!isCurrent(current)) return false;
        validateTuningTarget(band, khz);
        requireRadioMode();
        int target = khz / 10;
        if (!stopSeek(current)) return false;
        if (wire.call(ImotorRadioWire.FREQUENCY) == target) return isCurrent(current);
        wire.call(ImotorRadioWire.PLAY, 0, target);
        if (await(() -> idle() && wire.call(ImotorRadioWire.FREQUENCY) == target,
                () -> isCurrent(current) && focused(Focus.HELD, Focus.SUSPENDED), timeout)) return true;
        if (!isCurrent(current)) return false;
        throw rejected("iMotor tuning was not confirmed");
    }

    private void requireRadioMode() throws RemoteException {
        if (focused(Focus.NONE)) throw rejected("iMotor tuning requires active FM playback");
    }

    private boolean stopSeek(BooleanSupplier current) throws RemoteException {
        if (idle()) return true;
        wire.call(ImotorRadioWire.STOP_SEEK);
        if (await(this::idle, current, 1_500)) return true;
        if (!isCurrent(current)) return false;
        throw rejected("iMotor seek did not stop");
    }

    @Override boolean supportsSeekScan() { return true; }

    @Override synchronized int seekNext(FmSeekScan scan, BooleanSupplier caller) throws RemoteException {
        BooleanSupplier current = guard(() -> scan.getAsBoolean() && caller.getAsBoolean() && focused(Focus.HELD));
        int from = scan.from() / 10;
        if (scan.band != 0 || !isCurrent(current) || !idle() || wire.call(ImotorRadioWire.FREQUENCY) != from) {
            throw rejected("iMotor scan is not available");
        }
        wire.call(ImotorRadioWire.COMMAND, ImotorRadioWire.SEEK_UP);
        boolean found = await(() -> {
            synchronized (state) {
                return workMode == 0 && dial != from
                        && SystemClock.elapsedRealtime() - lastChange >= FmSeekScan.SETTLE_MS;
            }
        }, current, FmSeekScan.SEEK_TIMEOUT_MS);
        if (!found) {
            if (!idle()) wire.call(ImotorRadioWire.STOP_SEEK);
            throw rejected("iMotor scan stopped");
        }
        synchronized (state) { return dial * 10; }
    }

    private synchronized void seek(int command) throws RemoteException {
        requireRadioMode();
        // Like the factory app, a second press stops the seek.
        if (idle()) wire.call(ImotorRadioWire.COMMAND, command);
        else wire.call(ImotorRadioWire.STOP_SEEK);
    }

    // The shared interface names seek directions the opposite way round.
    @Override public void onSeekDownEvent() throws RemoteException { seek(ImotorRadioWire.SEEK_UP); }
    @Override public void onSeekUpEvent() throws RemoteException { seek(ImotorRadioWire.SEEK_DOWN); }

    private void step(int direction) throws RemoteException {
        gotoFreq(FrequencyRules.stepFrom(0, getCurrentFreq(), direction));
    }

    @Override public void onManualUpEvent() throws RemoteException { step(-1); }
    @Override public void onManualDownEvent() throws RemoteException { step(1); }
    @Override public void gotoFreq(int frequency) throws RemoteException {
        if (!tuneToBand(0, frequency, CURRENT)) throw rejected("iMotor tuning was not confirmed");
    }

    @Override public int getCurrentBand() { return 0; }
    @Override public int getCurrentFreq() throws RemoteException { return station().frequency; }
    @Override public String getCurrentFreqRdsPs() throws RemoteException { return station().ps; }
    @Override public boolean IsSeek() { return !idle(); }
    @Override public boolean IsStereo() { synchronized (state) { return status < 0; } }
    @Override public boolean IsAS() { return false; }
    @Override public boolean IsPS() { return false; }
    @Override public boolean IsScan() { return false; }
    @Override public boolean IsDxLocal() { return false; }
    @Override public boolean getFreqIsFavorite(int band, int frequency) { return false; }
    @Override public boolean currentFreqIsFavorite() { return false; }

    private static CommandRejectedException unsupported() { return rejected("Not available on iMotor radios"); }
    @Override public void onBandEvent() throws RemoteException { throw unsupported(); }
    @Override public void onASEvent() throws RemoteException { throw unsupported(); }
    @Override public void onPSEvent() throws RemoteException { throw unsupported(); }
    @Override public void onLocDxEvent() throws RemoteException { throw unsupported(); }
    @Override public void onScanEvent() throws RemoteException { throw unsupported(); }
    @Override public void gotoFreq2(String frequency) throws RemoteException { throw unsupported(); }
    @Override public void gotoFreqIndex(int index) throws RemoteException { throw unsupported(); }
    @Override public void favoriteCurrentFreq() throws RemoteException { throw unsupported(); }
    @Override public void requestAudioFocus() throws RemoteException { throw unsupported(); }
    @Override public void releaseAudioFocus() throws RemoteException { throw unsupported(); }
    @Override public void registerRadioClientBinder(IBinder binder) throws RemoteException { throw unsupported(); }
    @Override public void unRegisterRadioClientBinder() throws RemoteException { throw unsupported(); }
    @Override public void registerRadioCallback(IRadioCallBack callback) throws RemoteException { throw unsupported(); }
    @Override public void unRegisterRadioCallback(IRadioCallBack callback) throws RemoteException { throw unsupported(); }
}
