package fi.radioplus.app;

import android.content.Context;
import android.os.IBinder;
import android.os.RemoteException;
import android.os.SystemClock;
import com.hcn.autoradio.IRadioCallBack;
import com.hcn.autoradio.IRadioServiceAPI;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

import static fi.radioplus.app.SyuToolkit.*;

/** MainServer owns the audio route. UI and playback share a single pending operation. */
final class SyuRadioApi extends ConfirmedSourceRadio implements SyuToolkit.Updates {
    static final int FM_BASE = 65536;
    private static final int UNKNOWN = -1, SOURCE = 30;
    private static final int RADIO = 1, IDLE = 0;
    interface Host {
        boolean prepare(BooleanSupplier current);
        void focusMcu(BooleanSupplier current, boolean alreadySelected);
        default boolean mcuFocusReady() { return true; }
        void sourceLeft();
        void close();
    }

    private final Host host;
    private String ps = "", radioText = "";
    private long textGeneration, requestedTextGeneration = -1;
    private static final long TEXT_RETRY_MS = 500;
    private int retryTextChannels;
    private long textRetryAt;
    private boolean initialRadioText;
    private String previousRadioText = "";
    private int previousTextFrequency = UNKNOWN, previousTextBand = UNKNOWN;
    private final SyuToolkit wire;
    private final IntSupplier typeReader;
    final RadioBackendProfile profile;
    final int type;
    private final long timeout;
    private final AtomicLong cancellation = new AtomicLong();
    private final Object state = new Object();
    private final int[] values = new int[SOURCE + 1];
    private int pending = UNKNOWN, expected;
    // A lost reply must not keep the serialized command slot occupied. Suppress
    // only a repeat of that write while its eventual delivery is uncertain.
    private final int[] unconfirmed = new int[SOURCE + 1];
    private final long[] retryAfter = new long[SOURCE + 1];
    private long handoffs;
    private long pausedHandoff = -1;
    // A cached station is still useful for navigation, but cannot prove a cold FM start.
    // These flags belong to the current source epoch and are guarded by state.
    private boolean awaitingFreshFm;
    private boolean mcuFocusConfirmed;
    private boolean observedTuner;
    private boolean invalid;
    private SyuFactoryTune failedTune;
    private long dialRevision;
    private long seekEpoch;
    private long lastDialChange;
    private static final class UpdateTimeout extends CommandRejectedException {
        UpdateTimeout() { super("SYU update timed out"); }
    }
    private volatile boolean closed;

    static final class UnsupportedType extends RemoteException {
        UnsupportedType(int value) {
            super("SYU tuner type " + (value < 0 ? "unavailable" : value) + ". Control disabled.");
        }
    }

    // No implicit default to MCU. A denied, missing or ambiguous property must not enable writes.
    static int readTunerType() {
        Process process = null;
        try {
            process = new ProcessBuilder("/system/bin/getprop", "sys.fyt.radio_type").start();
            if (!process.waitFor(600, TimeUnit.MILLISECONDS) || process.exitValue() != 0) return UNKNOWN;
            try (BufferedReader input = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line = input.readLine();
                return line != null && line.matches("[0-9]") ? line.charAt(0) - '0' : UNKNOWN;
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException ignored) {
            // OEM properties may be unavailable to a regular Android application.
        } finally {
            if (process != null) process.destroy();
        }
        return UNKNOWN;
    }

    /** Accessed serially by the factory inspector. Drop stale results as well as closed bindings. */
    static final class Connections {
        private SyuRadioApi active;
        private int users;

        SyuRadioApi acquire(IBinder binder, IntSupplier reader) throws RemoteException {
            return acquire(binder, reader, null, RadioBackendProfile.SYU_250613);
        }

        SyuRadioApi acquire(IBinder binder, IntSupplier reader, Context application,
                RadioBackendProfile profile) throws RemoteException {
            int type = reader.getAsInt();
            SupportTestLog.event(SupportTestLog.Event.SYU_TYPE, type, 0);
            if (active == null || active.profile != profile || active.asBinder() != binder
                    || active.type != type || !active.live()) {
                if (active != null) active.close();
                active = null;
                users = 0;
                active = new SyuRadioApi(binder, reader, type, 2500,
                        application == null ? null : new SyuRadioHost(application, profile), profile);
            }
            users++;
            return active;
        }

        void release(IRadioServiceAPI api) {
            if (api == active && active != null && --users == 0) {
                active.close();
                active = null;
            }
        }
    }

    SyuRadioApi(IBinder binder, IntSupplier reader, int type, long timeout) throws RemoteException {
        this(binder, reader, type, timeout, null);
    }

    SyuRadioApi(IBinder binder, IntSupplier reader, int type, long timeout, Host host) throws RemoteException {
        this(binder, reader, type, timeout, host, RadioBackendProfile.SYU_250613);
    }

    SyuRadioApi(IBinder binder, IntSupplier reader, int type, long timeout, Host host,
            RadioBackendProfile profile) throws RemoteException {
        if (!profile.isSyu()) throw new IllegalArgumentException("Expected SYU firmware");
        this.profile = profile;
        this.host = host;
        if (type != 1 && type != 3 && type != 4) throw new UnsupportedType(type);
        this.type = type;
        this.typeReader = reader;
        this.timeout = timeout;
        Arrays.fill(values, UNKNOWN);
        wire = new SyuToolkit(binder, type, this);
        boolean ready = false;
        try {
            wire.subscribe();
            waitFor(() -> values[SOURCE] >= 0 && values[BAND] >= 0
                    && (values[FREQUENCY] >= 0 || (type != 1 && host != null
                            && values[BAND] >= FM_BASE && values[BAND] < FM_BASE + 3))
                    && values[SCAN] >= 0 && values[SEARCH] >= 0, () -> true);
            int owner = confirmedOwner();
            refreshTextIfNeeded();
            SupportTestLog.event(SupportTestLog.Event.SYU_READY, type, owner);
            ready = true;
        } finally {
            if (!ready) close();
        }
    }

    void close() {
        closed = true;
        cancelPendingAudioStart();
        if (host != null) host.close();
        wire.close();
    }

    @Override public IBinder asBinder() { return wire.toolkit; }

    @Override public void invalid() {
        synchronized (state) {
            invalid = true;
            state.notifyAll();
        }
    }

    // Called with state locked. Software tuners do not publish an RDS switch.
    private boolean canSubscribeText() {
        return !closed && !invalid && values[SOURCE] == RADIO && idleTuner()
                && values[BAND] >= FM_BASE && values[BAND] < FM_BASE + 3
                && values[FREQUENCY] >= 8750 && values[FREQUENCY] <= 10800
                && pending != FREQUENCY && pending != BAND && (type != 1 || values[RDS] != 0);
    }

    // MainServer publishes a snapshot at registration and then only changes.
    // Wait for FM before asking, and never call Binder inside the callback lock.
    private void refreshTextIfNeeded() {
        refreshTextIfNeeded(false);
    }

    private void refreshTextIfNeeded(boolean beforeTune) {
        long generation;
        boolean retry;
        int channels;
        synchronized (state) {
            if (!canSubscribeText() || (!beforeTune && isAwaitingFreshFm())) return;
            generation = textGeneration;
            retry = requestedTextGeneration == generation;
            if (retry) {
                // A normal FM poll may retry rejected registrations once. Silence and
                // accepted empty snapshots are valid and never trigger a retry.
                if (retryTextChannels == 0 || beforeTune || SystemClock.elapsedRealtime() < textRetryAt) return;
                channels = retryTextChannels;
            } else {
                requestedTextGeneration = generation;
                initialRadioText = true;
                channels = TEXT_CHANNELS;
            }
            retryTextChannels = 0;
        }
        int rejected = wire.subscribeText(generation, channels);
        if (!retry && rejected != 0) {
            synchronized (state) {
                if (!closed && textGeneration == generation) {
                    retryTextChannels = rejected;
                    textRetryAt = SystemClock.elapsedRealtime() + TEXT_RETRY_MS;
                }
            }
        }
    }

    @Override public void text(long generation, int id, String value) {
        synchronized (state) {
            if (generation != textGeneration || !canSubscribeText() || isAwaitingFreshFm()) return;
            String cleaned = RadioMetadataReader.clean(value);
            String prefix = id == PS ? "PS:" : "RT:";
            if (cleaned.regionMatches(true, 0, prefix, 0, prefix.length())) {
                cleaned = RadioMetadataReader.clean(cleaned.substring(prefix.length()));
            }
            if (id == RADIO_TEXT && initialRadioText) {
                initialRadioText = false;
                // This MainServer can retain the previous station's RT across a retune.
                if ((previousTextFrequency != values[FREQUENCY] || previousTextBand != values[BAND])
                        && cleaned.equals(previousRadioText)) return;
            }
            String old = id == PS ? ps : radioText;
            if (old.equals(cleaned)) return;
            if (id == PS) ps = cleaned;
            else if (id == RADIO_TEXT) {
                radioText = cleaned;
                if (!cleaned.isEmpty()) {
                    previousRadioText = cleaned;
                    previousTextFrequency = values[FREQUENCY];
                    previousTextBand = values[BAND];
                }
            } else return;
            if (old.isEmpty() != cleaned.isEmpty()) {
                SupportTestLog.event(SupportTestLog.Event.SYU_TEXT, id, cleaned.isEmpty() ? 0 : 1);
            }
        }
    }

    @Override public void receive(boolean main, int id, int value) {
        synchronized (state) {
            if (closed) return;
            int key = main ? SOURCE : id;
            if (values[key] != value) {
                if (key == SOURCE) handoffs++;
                if (key == SOURCE || key == BAND || (key == POWER && value == 0)) seekEpoch++;
                if (key == FREQUENCY || key == SEARCH || key == SCAN) {
                    lastDialChange = SystemClock.elapsedRealtime();
                }
                boolean retireText = key == SOURCE || (key == RDS && value == 0)
                        || (key == POWER && value == 0 && values[POWER] == 1);
                if (retireText) textGeneration++;
                if (retireText || key == BAND || key == FREQUENCY || key == SEARCH || key == SCAN) {
                    ps = "";
                    radioText = "";
                }
            }
            if (key == SOURCE && values[key] != value) {
                retryAfter[SOURCE] = retryAfter[BAND] = retryAfter[FREQUENCY] = 0;
            }
            // A wheel press or a different station in the stock player supersedes our request.
            if (((key == SOURCE || key == BAND || key == FREQUENCY) && values[key] != value)
                    || (key == SCAN && value != 0) || (key == SEARCH && value != 0)
                    || (key == POWER && value == 0)) {
                if (key != SOURCE || value != RADIO) dialRevision++;
                failedTune = null;
            }
            observeTuner(key, value);
            values[key] = value;
            if (pending == key && expected == value) {
                pending = UNKNOWN;
                retryAfter[key] = 0;
            } else if (unconfirmed[key] == value) {
                // A late reply can settle its own write, never a different target.
                retryAfter[key] = 0;
            }
            state.notifyAll();
        }
        if (main && value != RADIO && host != null) host.sourceLeft();
    }

    private boolean isAwaitingFreshFm() { return awaitingFreshFm; }

    private boolean validStation() {
        synchronized (state) {
            int raw = values[BAND], freq = values[FREQUENCY];
            if (raw >= FM_BASE && raw < FM_BASE + 3) return freq >= 8750 && freq <= 10800;
            return type == 1 && (raw == 0 || raw == 1) && freq >= 522 && freq <= 1620;
        }
    }

    // Only live callbacks on the selected source count. Subscription snapshots
    // are not power transitions. Some MainServer variants never emit event 27.
    private void observeTuner(int key, int value) {
        if (key == SOURCE && values[SOURCE] != value) {
            observedTuner = false;
            mcuFocusConfirmed = false;
            awaitingFreshFm = type != 1 && value == RADIO && values[SOURCE] != UNKNOWN;
        } else if (values[SOURCE] == RADIO) {
            if (key == POWER && value == 0 && values[POWER] == 1) {
                observedTuner = false;
                awaitingFreshFm = true;
                SupportTestLog.event(SupportTestLog.Event.SYU_TUNER, type, 0);
            } else if ((key == FREQUENCY && value >= 8750 && value <= 10800
                        && values[BAND] >= FM_BASE && values[BAND] < FM_BASE + 3
                        && (awaitingFreshFm || values[FREQUENCY] != UNKNOWN))
                    || (key == POWER && value == 1 && values[POWER] == 0)) {
                if (!observedTuner) SupportTestLog.event(SupportTestLog.Event.SYU_TUNER, type, key);
                observedTuner = true;
                awaitingFreshFm = false;
            }
        }
    }

    boolean playbackReady() {
        synchronized (state) {
            return live() && values[SOURCE] == RADIO && validStation() && !awaitingFreshFm
                    && (type == 1 ? host == null || (mcuFocusConfirmed && host.mcuFocusReady())
                                  : observedTuner);
        }
    }

    // Standalone Play waits here. Station selection may first send a different
    // target to the selected source, which can itself supply the first live event.
    void awaitPlayback(BooleanSupplier current) throws RemoteException {
        BooleanSupplier active = guard(current);
        long version;
        synchronized (state) { version = handoffs; }
        waitFor(this::playbackReady, () -> active.getAsBoolean() && values[SOURCE] == RADIO
                && handoffs == version && idleTuner());
        require(confirmedOwner() == RADIO && active.getAsBoolean() && playbackReady());
        refreshTextIfNeeded();
    }

    private boolean live() {
        synchronized (state) { return !invalid && !closed && wire.alive(); }
    }

    private static void require(boolean valid) throws CommandRejectedException {
        if (!valid) throw new CommandRejectedException("SYU state or command not confirmed");
    }

    private int confirmedOwner() throws RemoteException {
        int owner = wire.source();
        synchronized (state) {
            require(live() && owner >= 0 && owner < 20 && owner == values[SOURCE]);
        }
        return owner;
    }

    private BooleanSupplier guard(BooleanSupplier current) {
        long version = cancellation.get();
        return () -> current.getAsBoolean() && version == cancellation.get()
                && !Thread.currentThread().isInterrupted() && !closed;
    }

    // Never hold the callback lock across Binder calls. The MCU publishes changes asynchronously.
    private void waitFor(BooleanSupplier condition, BooleanSupplier current) throws RemoteException {
        long end = SystemClock.elapsedRealtime() + timeout;
        synchronized (state) {
            while (true) {
                require(live() && current.getAsBoolean());
                if (condition.getAsBoolean()) return;
                long left = end - SystemClock.elapsedRealtime();
                if (left <= 0) {
                    SupportTestLog.event(SupportTestLog.Event.SYU_UNCONFIRMED, type, pending);
                    throw new UpdateTimeout();
                }
                try { state.wait(Math.min(left, 40)); }
                catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    throw new CommandRejectedException("SYU operation interrupted");
                }
            }
        }
    }

    @Override Station station() throws RemoteException {
        if (!Thread.holdsLock(state)) refreshTextIfNeeded();
        synchronized (state) {
            require(live());
            int raw = values[BAND], freq = values[FREQUENCY];
            int band = raw == 0 || raw == 1 ? 3 : raw - FM_BASE;
            if (raw >= FM_BASE && raw < FM_BASE + 3 && freq >= 8750 && freq <= 10800) {
                return new Station(band, freq * 10, ps, radioText);
            }
            if ((raw == 0 || raw == 1) && freq >= 522 && freq <= 1620) return new Station(3, freq, "");
            // Missing/transitioning values are not a station or a reason to relaunch the service.
            return new Station(-1, 0, "");
        }
    }

    @Override RadioPlaybackHealthReader.Snapshot readHealth() {
        synchronized (state) {
            int owner = values[SOURCE];
            boolean known = live() && owner >= 0 && owner < 20;
            // Route selection is observable. No claim about the physical volume or speaker output.
            return new RadioPlaybackHealthReader.Snapshot(known,
                    !known ? "" : owner == RADIO ? "com.syu.ms" : "syu.source/" + owner,
                    known && owner != RADIO, owner != RADIO);
        }
    }

    @Override boolean hasPendingAudioStart() {
        synchronized (state) { return pending == SOURCE && expected == RADIO; }
    }

    @Override void cancelPendingAudioStart() {
        cancellation.incrementAndGet();
        synchronized (state) {
            failedTune = null;
            state.notifyAll();
        }
    }

    private int value(int key) {
        synchronized (state) { return values[key]; }
    }

    private static boolean validBank(int raw) {
        return raw == 0 || raw == 1 || (raw >= FM_BASE && raw < FM_BASE + 3);
    }

    @Override boolean readsHalfSteps() { return true; }

    @Override boolean canSwitchBand() {
        return type == 1 && live() && value(AM_SUPPORTED) == 1 && validBank(value(BAND));
    }

    private boolean idleTuner() { return values[SCAN] == 0 && values[SEARCH] == 0; }

    @Override boolean supportsSeekScan() { return true; }

    // A scan is a sequence of individual seeks on the already selected FM bank.
    // Keep callbacks free to run while the worker waits for the dial to settle.
    @Override synchronized int seekNext(FmSeekScan scan, BooleanSupplier current) throws RemoteException {
        BooleanSupplier active = guard(() -> scan.getAsBoolean() && current.getAsBoolean());
        int rawBand = FM_BASE + scan.band;
        int from = scan.from();
        require(FmSeekScan.valid(scan.band, from) && active.getAsBoolean()
                && typeReader.getAsInt() == type && confirmedOwner() == RADIO);
        long epoch;
        synchronized (state) {
            require(live() && active.getAsBoolean() && values[SOURCE] == RADIO
                    && values[BAND] == rawBand && values[FREQUENCY] == from / 10
                    && pending == UNKNOWN && idleTuner());
            epoch = seekEpoch;
            failedTune = null;
        }
        wire.seekUp();
        long deadline = SystemClock.elapsedRealtime() + FmSeekScan.SEEK_TIMEOUT_MS;
        int hit;
        synchronized (state) {
            for (;;) {
                require(live() && active.getAsBoolean() && seekEpoch == epoch
                        && values[SOURCE] == RADIO && values[BAND] == rawBand);
                long now = SystemClock.elapsedRealtime();
                require(now < deadline);
                if (idleTuner() && values[FREQUENCY] != from / 10
                        && now - lastDialChange >= FmSeekScan.SETTLE_MS) {
                    require(validStation());
                    hit = values[FREQUENCY] * 10;
                    require(FmSeekScan.valid(scan.band, hit));
                    break;
                }
                try { state.wait(Math.min(50L, deadline - now)); }
                catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    throw new CommandRejectedException("SYU seek interrupted");
                }
            }
        }
        require(active.getAsBoolean() && confirmedOwner() == RADIO);
        synchronized (state) {
            require(active.getAsBoolean() && seekEpoch == epoch && idleTuner()
                    && values[FREQUENCY] == hit / 10);
        }
        return hit;
    }

    private interface Command { void send() throws RemoteException; }

    private void submit(int key, int target, int owner, BooleanSupplier current, Command command)
            throws RemoteException {
        long version;
        synchronized (state) { version = handoffs; }
        require(current.getAsBoolean() && live() && typeReader.getAsInt() == type);
        require(confirmedOwner() == owner);
        synchronized (state) {
            require(current.getAsBoolean() && values[SOURCE] == owner && pending == UNKNOWN && live()
                    && version == handoffs);
            require(key == SOURCE || idleTuner());
            if (key == AF) require(values[RDS] == 1 && values[AF] == 1 - target
                    && FrequencyRules.isFm(station().band));
            require(unconfirmed[key] != target || SystemClock.elapsedRealtime() >= retryAfter[key]);
            if (values[key] == target) return;
            pending = key;
            expected = target;
        }
        try {
            try {
                command.send();
            } catch (RemoteException | RuntimeException failed) {
                if (!live()) throw failed;
                throw new CommandRejectedException("SYU command delivery unconfirmed");
            }
            int finalOwner = key == SOURCE ? target : owner;
            long finalVersion = key == SOURCE ? version + 1 : version;
            waitFor(() -> pending == UNKNOWN && values[key] == target, () -> current.getAsBoolean()
                    && (handoffs == version || (handoffs == finalVersion && values[SOURCE] == finalOwner))
                    && (key == SOURCE || idleTuner()));
            require(confirmedOwner() == finalOwner);
            synchronized (state) {
                require(current.getAsBoolean() && handoffs == finalVersion && values[key] == target
                        && (key == SOURCE || idleTuner()));
            }
        } finally {
            synchronized (state) {
                if (pending == key) {
                    pending = UNKNOWN;
                    if (key == AF || handoffs == version) {
                        unconfirmed[key] = target;
                        // Only an AF status update can resolve a toggle. A later
                        // explicit absolute selection is safe after the reply window.
                        retryAfter[key] = key == AF ? Long.MAX_VALUE
                                : SystemClock.elapsedRealtime() + Math.max(1000L, timeout);
                    }
                }
            }
        }
    }

    @Override public boolean requestPlayAudio() throws RemoteException {
        return requestPlayAudio(() -> true, true);
    }

    @Override synchronized boolean requestPlayAudio(BooleanSupplier current, boolean explicit)
            throws RemoteException {
        BooleanSupplier active = guard(current);
        if (!active.getAsBoolean()) return false;
        int owner = confirmedOwner();
        if (!explicit) {
            require(owner == RADIO);
            return true;
        }
        // Only an explicit playback request may wake the OEM application. Never claim a
        // call, an unknown source or a hardware input. A selected route alone can be silent.
        require(owner == RADIO || owner == IDLE || owner == 8 || owner == 10);
        long version;
        synchronized (state) {
            require(pending == UNKNOWN && idleTuner());
            version = handoffs;
            if (type != 1) require(values[BAND] >= FM_BASE && values[BAND] < FM_BASE + 3);
        }
        BooleanSupplier unchanged = () -> {
            synchronized (state) {
                return handoffs == version && values[SOURCE] == owner && live() && active.getAsBoolean();
            }
        };
        boolean prepared = false;
        if (host != null) {
            require(typeReader.getAsInt() == type && unchanged.getAsBoolean());
            prepared = host.prepare(unchanged);
            SupportTestLog.event(SupportTestLog.Event.SYU_HOST, type, prepared ? 1 : 0);
            require(unchanged.getAsBoolean() && confirmedOwner() == owner && typeReader.getAsInt() == type);
        }
        synchronized (state) {
            require(unchanged.getAsBoolean() && idleTuner());
            if (type != 1) {
                require(values[BAND] >= FM_BASE && values[BAND] < FM_BASE + 3);
                if (owner != RADIO && !prepared) require(owner == IDLE && handoffs == pausedHandoff
                        && FrequencyRules.isFm(station().band));
            }
        }
        if (owner != RADIO) submit(SOURCE, RADIO, owner, active, () -> wire.switchSource(true));
        long selectedVersion = version + (owner == RADIO ? 0 : 1);
        BooleanSupplier selected = () -> {
            synchronized (state) {
                return active.getAsBoolean() && live() && handoffs == selectedVersion
                        && values[SOURCE] == RADIO && idleTuner();
            }
        };
        require(selected.getAsBoolean());
        if (type != 1 && (prepared || (host != null && owner == RADIO && !validStation()))) {
            // Software FM may not publish a frequency until the source has been selected.
            waitFor(this::validStation, selected);
        } else if (type != 1) {
            synchronized (state) {
                require(validStation());
                // An already active stock radio can still handle an explicit tune.
                if (!observedTuner) awaitingFreshFm = true;
            }
        }
        if (type == 1 && host != null) {
            host.focusMcu(selected, prepared && owner == RADIO);
            synchronized (state) {
                require(selected.getAsBoolean());
                mcuFocusConfirmed = host.mcuFocusReady();
                require(mcuFocusConfirmed);
            }
        }
        require(confirmedOwner() == RADIO && selected.getAsBoolean());
        refreshTextIfNeeded();
        SupportTestLog.event(SupportTestLog.Event.SYU_ROUTE, owner, RADIO);
        return true;
    }

    // The stock page may be absent even though MainServer has selected the FM source.
    // Never launch the page here or issue a second tune on a worker thread.
    synchronized boolean selectStation(int band, int khz, BooleanSupplier current) throws RemoteException {
        BooleanSupplier active = guard(current);
        if (!active.getAsBoolean()) return false;
        validateTuningTarget(band, khz);
        long revision;
        synchronized (state) {
            // A second queued tap during the OEM reply window must not invalidate the first dialog.
            if (failedTune != null && failedTune.band == band && failedTune.khz == khz
                    && SystemClock.elapsedRealtime() < retryAfter[FREQUENCY]) return false;
            failedTune = null;
            revision = dialRevision;
        }
        try {
            if (!requestPlayAudioForTuning(active)) return false;
            return tuneToBand(band, khz, active);
        } catch (UpdateTimeout failed) {
            synchronized (state) {
                if (active.getAsBoolean() && revision == dialRevision && canOfferFactoryTune(band, khz)) {
                    failedTune = new SyuFactoryTune(band, khz);
                }
            }
            throw failed;
        }
    }

    private boolean canOfferFactoryTune(int band, int khz) {
        // DUDUOS's radio icon is a launcher only. It cannot consume radio://tune.
        return profile == RadioBackendProfile.SYU_250613
                && (type == 3 || type == 4) && live() && idleTuner() && pending == UNKNOWN
                && values[SOURCE] == RADIO && FrequencyRules.isFm(band)
                && values[BAND] == FM_BASE + band && FrequencyRules.isValid(band, khz)
                && values[FREQUENCY] != khz / 10
                && (!validStation() || unconfirmed[FREQUENCY] == khz / 10);
    }

    int assistedFmBank() {
        synchronized (state) {
            int bank = values[BAND] - FM_BASE;
            return type != 1 && live() && FrequencyRules.isFm(bank) ? bank : -1;
        }
    }

    // Only the action worker can perform these synchronous OEM checks.
    boolean confirmHandoff(SyuFactoryTune offer) {
        synchronized (state) {
            if (offer == null || offer != failedTune || !offer.offered || !offer.recent()) return false;
        }
        try {
            return typeReader.getAsInt() == type && confirmedOwner() == RADIO;
        } catch (RemoteException | RuntimeException unavailable) {
            return false;
        }
    }

    SyuFactoryTune takeOffer() {
        synchronized (state) {
            SyuFactoryTune offer = failedTune;
            if (offer == null || offer.offered || !offer.recent()
                    || !canOfferFactoryTune(offer.band, offer.khz)) return null;
            offer.offered = true;
            return offer;
        }
    }

    boolean consumeOffer(SyuFactoryTune offer) {
        synchronized (state) {
            if (failedTune != offer || offer == null || !offer.offered || !offer.recent()
                    || !canOfferFactoryTune(offer.band, offer.khz)) return false;
            failedTune = null;
            return true;
        }
    }

    @Override boolean requestPlayAudioForTuning(BooleanSupplier current) throws RemoteException {
        return requestPlayAudio(current, true);
    }

    @Override synchronized boolean pauseRadioSource(BooleanSupplier current) throws RemoteException {
        BooleanSupplier active = guard(current);
        if (!active.getAsBoolean()) return false;
        if (confirmedOwner() != RADIO) return false;
        submit(SOURCE, IDLE, RADIO, active, () -> wire.switchSource(false));
        synchronized (state) { pausedHandoff = handoffs; }
        return true;
    }

    @Override void validateTuningTarget(int band, int khz) throws RemoteException {
        synchronized (state) {
            require(live() && pending == UNKNOWN && idleTuner() && FrequencyRules.isValid(band, khz));
            require(validBank(values[BAND]));
            if (type == 1) require(band != 3 || values[AM_SUPPORTED] == 1);
            else require(FrequencyRules.isFm(band) && values[BAND] == FM_BASE + band
                    && (host != null || band == station().band));
        }
    }

    @Override synchronized boolean tuneToBand(int band, int khz, BooleanSupplier current) throws RemoteException {
        BooleanSupplier active = guard(current);
        if (!active.getAsBoolean()) return false;
        validateTuningTarget(band, khz);
        require(confirmedOwner() == RADIO);
        int targetBand = band == 3 ? 0 : FM_BASE + band;
        if (band != station().band) {
            require(type == 1);
            submit(BAND, targetBand, RADIO, active, () -> wire.selectBand(targetBand));
        }
        int rawBand = value(BAND);
        require(rawBand == targetBand || (band == 3 && rawBand == 1));
        int nativeFreq = band == 3 ? khz : khz / 10;
        // Arm before the one-way tune. A single OEM transaction may publish
        // frequency, PS and RT before control returns to this worker.
        if (nativeFreq != value(FREQUENCY)) refreshTextIfNeeded(true);
        submit(FREQUENCY, nativeFreq, RADIO, () -> active.getAsBoolean() && value(BAND) == rawBand,
                () -> {
                    SupportTestLog.event(SupportTestLog.Event.TUNE_REQUEST, band, khz);
                    wire.tune(nativeFreq);
                });
        boolean needsEvidence;
        synchronized (state) {
            needsEvidence = awaitingFreshFm || (type != 1 && host != null && !observedTuner);
        }
        if (needsEvidence) awaitPlayback(active);
        refreshTextIfNeeded();
        Station tuned = station();
        require(active.getAsBoolean() && tuned.band == band && tuned.frequency == khz);
        SupportTestLog.event(SupportTestLog.Event.TUNE_CONFIRMED, band, khz);
        return true;
    }

    synchronized Boolean af(Boolean desired, BooleanSupplier current) throws RemoteException {
        BooleanSupplier active = guard(current);
        if (type != 1 || !active.getAsBoolean() || !FrequencyRules.isFm(station().band)
                || value(RDS) != 1 || confirmedOwner() != RADIO) return null;
        synchronized (state) {
            require(pending == UNKNOWN && idleTuner());
            if (retryAfter[AF] != 0) {
                if (desired == null) return null;
                throw new CommandRejectedException("SYU AF setting is unconfirmed");
            }
        }
        int old = value(AF);
        if (old != 0 && old != 1) return null;
        if (desired != null && desired != (old == 1)) {
            submit(AF, desired ? 1 : 0, RADIO, active, wire::toggleAf);
        }
        int result = value(AF);
        return (result == 0 || result == 1) && value(RDS) == 1 ? Boolean.valueOf(result == 1) : null;
    }

    @Override public synchronized void onBandEvent() throws RemoteException {
        require(canSwitchBand());
        int next = station().band == 3 ? FM_BASE : 0;
        submit(BAND, next, RADIO, guard(() -> true), () -> wire.selectBand(next));
    }

    private void step(int direction) throws RemoteException {
        Station now = station();
        require(FrequencyRules.isValidReadback(now.band, now.frequency, true));
        tuneToBand(now.band, FrequencyRules.stepFrom(now.band, now.frequency, direction), () -> true);
    }

    @Override public void onManualUpEvent() throws RemoteException { step(-1); }
    @Override public void onManualDownEvent() throws RemoteException { step(1); }
    @Override public void gotoFreq(int khz) throws RemoteException { tuneToBand(station().band, khz, () -> true); }
    @Override public int getCurrentBand() throws RemoteException { return station().band; }
    @Override public int getCurrentFreq() throws RemoteException { return station().frequency; }
    @Override public String getCurrentFreqRdsPs() throws RemoteException { return station().ps; }
    @Override public boolean getFreqIsFavorite(int band, int frequency) { return false; }
    @Override public boolean currentFreqIsFavorite() { return false; }
    @Override public boolean IsAS() { return value(SEARCH) == 1; }
    @Override public boolean IsPS() { return false; }
    @Override public boolean IsScan() { return value(SCAN) == 1; }
    @Override public boolean IsSeek() { return value(SEARCH) > 1; }
    @Override public boolean IsStereo() { return value(STEREO) == 1; }
    @Override public boolean IsDxLocal() { return value(LOCAL) == 1; }
    private static CommandRejectedException unsupported() {
        return new CommandRejectedException("Operation not verified for SYU");
    }
    @Override public void gotoFreq2(String frequency) throws RemoteException { throw unsupported(); }
    @Override public void registerRadioClientBinder(IBinder binder) throws RemoteException { throw unsupported(); }
    @Override public void unRegisterRadioClientBinder() throws RemoteException { throw unsupported(); }
    @Override public void registerRadioCallback(IRadioCallBack callback) throws RemoteException { throw unsupported(); }
    @Override public void unRegisterRadioCallback(IRadioCallBack callback) throws RemoteException { throw unsupported(); }
    @Override public void onASEvent() throws RemoteException { throw unsupported(); }
    @Override public void onPSEvent() throws RemoteException { throw unsupported(); }
    @Override public void onLocDxEvent() throws RemoteException { throw unsupported(); }
    @Override public void onSeekDownEvent() throws RemoteException { throw unsupported(); }
    @Override public void onSeekUpEvent() throws RemoteException { throw unsupported(); }
    @Override public void onScanEvent() throws RemoteException { throw unsupported(); }
    @Override public void gotoFreqIndex(int index) throws RemoteException { throw unsupported(); }
    @Override public void favoriteCurrentFreq() throws RemoteException { throw unsupported(); }
    @Override public void requestAudioFocus() throws RemoteException { throw unsupported(); }
    @Override public void releaseAudioFocus() throws RemoteException { throw unsupported(); }
}
