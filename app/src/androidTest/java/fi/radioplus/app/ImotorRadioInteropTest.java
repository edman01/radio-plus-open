package fi.radioplus.app;

import static org.junit.Assert.*;

import android.media.AudioManager;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;
import org.junit.Test;

/** Synthetic Binder and focus only. These tests cannot establish reception or audible sound. */
public final class ImotorRadioInteropTest {
    private interface Attempt { void run() throws Exception; }

    /** Behaves like the inspected service, including its false tune success outside radio mode. */
    private static final class Endpoint extends Binder {
        final List<String> writes = new ArrayList<>();
        int frequency = 9740, implementation = 1, am = 0;
        int tunerFrequency = 9740;
        int[] seekHits = {};
        int nextHit;
        boolean radioMode, paused, applyTune = true, answerModeOn = true, finishSeek = true;
        int workMode;
        String name = "RIRE &";
        IBinder callback;

        Endpoint() { attachInterface(null, ImotorRadioApi.DESCRIPTOR); }

        boolean audible() { return radioMode && !paused && workMode == 0; }

        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
            in.enforceInterface(ImotorRadioApi.DESCRIPTOR);
            int result = 0;
            Runnable after = null;
            switch (code) {
                case 1:
                    in.readString();
                    callback = in.readStrongBinder();
                    after = () -> { mode(workMode); station(); status(); };
                    break;
                case 2: in.readString(); assertSame(callback, in.readStrongBinder()); callback = null; break;
                case 3: {
                    int command = in.readInt();
                    writes.add("cmd " + command);
                    assertTrue(command == 186 || command == 187);
                    after = () -> {
                        mode(2);
                        if (!finishSeek) return;
                        frequency = tunerFrequency = seekHits[nextHit++ % seekHits.length];
                        station();
                        mode(0);
                    };
                    break;
                }
                case 4: result = frequency; break;
                case 5: {
                    int band = in.readInt(), target = in.readInt();
                    writes.add("play " + band + " " + target);
                    if (applyTune) {
                        frequency = target;
                        if (radioMode) tunerFrequency = target;
                        after = this::station;
                    }
                    break;
                }
                case 13: result = implementation; break;
                case 14: writes.add("stop"); after = () -> mode(0); break;
                case 15: {
                    int on = in.readInt();
                    writes.add("mode " + on);
                    if (on == 0 || answerModeOn) radioMode = on == 1;
                    break;
                }
                case 21: result = in.readInt() == 1 ? 1 : am; break;
                case 23: {
                    assertEquals(4, in.readInt());
                    paused = in.readInt() == 1;
                    writes.add("paused " + (paused ? 1 : 0));
                    break;
                }
                case 24:
                    assertEquals(0, in.readInt());
                    out.writeNoException();
                    for (int v : new int[]{1, 0, 8750, 10800, 5, 10}) out.writeInt(v);
                    return true;
                default: fail("Unexpected transaction " + code);
            }
            assertEquals(0, in.dataAvail());
            out.writeNoException();
            out.writeInt(result);
            if (after != null) after.run();
            return true;
        }

        void send(int event, Bundle values) {
            if (callback == null) return;
            Parcel data = Parcel.obtain();
            try {
                data.writeInterfaceToken(ImotorRadioWire.CALLBACK);
                data.writeInt(event);
                data.writeInt(1);
                values.writeToParcel(data, 0);
                callback.transact(1, data, null, FLAG_ONEWAY);
            } catch (RemoteException e) { throw new AssertionError(e); }
            finally { data.recycle(); }
        }
        void station() { Bundle b = new Bundle(); b.putInt("band", 2); b.putInt("freq", frequency); send(1, b); }
        void status() {
            Bundle b = new Bundle();
            b.putInt("radiostatus", Integer.MIN_VALUE);
            b.putCharSequence("psName", name);
            send(11, b);
        }
        void mode(int value) { workMode = value; Bundle b = new Bundle(); b.putInt("workmode", value); send(14, b); }
    }

    private static final class Host implements ImotorRadioApi.Host {
        final Endpoint endpoint;
        final List<Runnable> posted = new ArrayList<>();
        String owner = "";
        boolean grant = true, playing, closed;
        int requests;
        long session;
        IntConsumer changes;

        Host(Endpoint endpoint) { this.endpoint = endpoint; }
        @Override public boolean requestFocus(long id, Runnable granted, IntConsumer listener) {
            requests++;
            if (!grant) return false;
            session = id;
            changes = listener;
            owner = packageName();
            granted.run();
            return true;
        }
        @Override public void abandonFocus(long id) {
            if (changes == null || session != id) return;
            changes = null;
            if (packageName().equals(owner)) owner = "";
        }
        @Override public boolean tunerAudible() { return endpoint.audible(); }
        @Override public String focusOwner() { return owner; }
        @Override public String packageName() { return "fi.radioplus.test"; }
        @Override public void post(Runnable task, long delay) { posted.add(task); }
        @Override public boolean leftPlaying() { return playing; }
        @Override public void rememberPlaying(boolean value) { playing = value; }
        @Override public void close() { closed = true; }

        void lose(int change, String next) { owner = next; changes.accept(change); }
        void runPosted() {
            List<Runnable> now = new ArrayList<>(posted);
            posted.clear();
            for (Runnable task : now) task.run();
        }
    }

    private final Endpoint endpoint = new Endpoint();
    private final Host host = new Host(endpoint);

    private ImotorRadioApi connect() throws RemoteException { return new ImotorRadioApi(endpoint, host, 60); }
    private ImotorRadioApi playing() throws RemoteException {
        ImotorRadioApi api = connect();
        assertTrue(api.requestPlayAudio(() -> true, true));
        endpoint.writes.clear();
        return api;
    }

    private static void rejected(Attempt attempt) throws Exception {
        try { attempt.run(); }
        catch (ConfirmedSourceRadio.CommandRejectedException expected) { return; }
        fail("Expected a rejected command");
    }

    @Test public void connectingAndReadingSendsNoCommands() throws Exception {
        ImotorRadioApi api = connect();
        ConfirmedSourceRadio.Station station = api.station();
        assertEquals(0, station.band); // FM3 is only a preset page.
        assertEquals(97_400, station.frequency);
        assertEquals("RIRE &", station.ps);
        assertTrue(api.IsStereo());
        host.owner = "com.example.music";
        assertEquals("com.example.music", api.readHealth().sourcePackage);
        assertFalse(api.readHealth().radioOwnsSource());
        rejected(() -> api.requestPlayAudio(() -> true, false));
        assertEquals(0, host.requests);
        assertTrue(endpoint.writes.isEmpty());
    }

    @Test public void anAnalogOrMcuTunerIsRejectedBeforeRegistering() {
        for (int[] type : new int[][]{{1, 1}, {0, 0}}) {
            endpoint.implementation = type[0];
            endpoint.am = type[1];
            try { connect(); fail("Unsupported tuner"); }
            catch (RemoteException expected) { }
            assertNull(endpoint.callback);
            assertTrue(endpoint.writes.isEmpty());
        }
    }

    @Test public void playTakesFocusAndPauseTurnsTheTunerOff() throws Exception {
        ImotorRadioApi api = connect();
        assertTrue(api.requestPlayAudio(() -> true, true));
        assertEquals(Arrays.asList("paused 0", "mode 1"), endpoint.writes);
        assertTrue(host.playing);
        assertTrue(api.readHealth().radioOwnsSource());
        assertFalse(api.readHealth().muted);
        assertTrue(api.requestPlayAudio(() -> true, true)); // Already playing.
        assertEquals(1, host.requests);
        endpoint.writes.clear();
        assertTrue(api.pauseRadioSource(() -> true));
        assertEquals(Arrays.asList("mode 0", "paused 0"), endpoint.writes);
        assertFalse(host.playing);
        assertNull(host.changes);
        assertFalse(api.pauseRadioSource(() -> true));
    }

    @Test public void deniedFocusNeverStartsTheTuner() throws Exception {
        host.grant = false;
        ImotorRadioApi api = connect();
        rejected(() -> api.requestPlayAudio(() -> true, true));
        assertTrue(endpoint.writes.isEmpty());
    }

    @Test public void unconfirmedPlaybackReleasesFocusAndRadioMode() throws Exception {
        endpoint.answerModeOn = false;
        ImotorRadioApi api = connect();
        rejected(() -> api.requestPlayAudio(() -> true, true));
        assertEquals("paused 0", endpoint.writes.get(endpoint.writes.size() - 1));
        assertTrue(endpoint.writes.contains("mode 0"));
        assertNull(host.changes);
    }

    @Test public void tuningOutsideRadioModeIsNeverReportedAsSuccess() throws Exception {
        ImotorRadioApi api = connect();
        rejected(() -> api.tuneToBand(0, 101_900, () -> true));
        assertTrue(endpoint.writes.isEmpty());
        assertTrue(api.requestPlayAudioForTuning(() -> true));
        assertTrue(api.tuneToBand(0, 101_900, () -> true));
        assertEquals(10190, endpoint.tunerFrequency);
        endpoint.writes.clear();
        assertTrue(api.tuneToBand(0, 101_900, () -> true)); // Same station.
        assertTrue(endpoint.writes.isEmpty());
        for (int[] bad : new int[][]{{0, 87_400}, {0, 101_950}, {0, 108_100}, {1, 101_900}, {3, 999}})
            rejected(() -> api.tuneToBand(bad[0], bad[1], () -> true));
        assertTrue(endpoint.writes.isEmpty());
        endpoint.applyTune = false;
        rejected(() -> api.tuneToBand(0, 99_900, () -> true));
        assertEquals(Arrays.asList("play 0 9990"), endpoint.writes); // Never replayed.
        assertFalse(api.tuneToBand(0, 99_900, () -> false));
    }

    @Test public void anotherPlayerStopsTheTunerButTheFactoryRadioKeepsIt() throws Exception {
        ImotorRadioApi api = playing();
        host.lose(AudioManager.AUDIOFOCUS_LOSS, "com.example.music");
        assertEquals(Arrays.asList("mode 0", "paused 0"), endpoint.writes);
        assertFalse(api.readHealth().radioOwnsSource());
        assertFalse(api.holdsFocus());

        assertTrue(api.requestPlayAudio(() -> true, true));
        endpoint.writes.clear();
        host.lose(AudioManager.AUDIOFOCUS_LOSS, "com.imotor.fmam");
        assertTrue(endpoint.writes.isEmpty());
        assertTrue(endpoint.radioMode);
        assertFalse(host.playing);
        assertEquals("com.imotor.fmam", api.readHealth().sourcePackage);
    }

    @Test public void aCallSuspendsFmAndItsEndRestoresRadioMode() throws Exception {
        ImotorRadioApi api = playing();
        host.lose(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, "com.android.server.telecom");
        assertEquals(Arrays.asList("paused 1"), endpoint.writes);
        assertTrue(api.readHealth().radioOwnsSource());
        assertTrue(api.readHealth().muted);
        assertFalse(api.holdsFocus()); // Station naming stops here.
        assertFalse(api.canNameSeekScan());
        rejected(() -> api.tuneToBand(0, 101_900, () -> true)); // Never tune while suspended.
        host.grant = false;
        assertTrue(api.requestPlayAudio(() -> true, true)); // Waits for the call.
        endpoint.radioMode = false; // The firmware leaves radio mode for Bluetooth calls.
        host.lose(AudioManager.AUDIOFOCUS_GAIN, host.packageName());
        assertTrue(endpoint.audible());
        endpoint.radioMode = false; // A traffic announcement can turn it off afterwards.
        host.runPosted();
        assertTrue(endpoint.audible());
    }

    @Test public void navigationPromptsKeepFmPlaying() throws Exception {
        ImotorRadioApi api = playing();
        host.changes.accept(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK);
        assertTrue(endpoint.writes.isEmpty());
        assertFalse(api.readHealth().muted);
    }

    @Test public void lateFocusChangesAndChecksCannotAffectANewSession() throws Exception {
        ImotorRadioApi api = playing();
        IntConsumer old = host.changes;
        assertTrue(api.pauseRadioSource(() -> true));
        assertTrue(api.requestPlayAudio(() -> true, true));
        endpoint.writes.clear();
        old.accept(AudioManager.AUDIOFOCUS_LOSS);
        assertTrue(endpoint.writes.isEmpty());
        assertTrue(api.pauseRadioSource(() -> true));
        endpoint.writes.clear();
        host.runPosted();
        assertTrue(endpoint.writes.isEmpty());
    }

    @Test public void onlyOurAbandonedSessionIsStoppedOnConnect() throws Exception {
        endpoint.radioMode = true;
        host.playing = true;
        connect();
        assertEquals(Arrays.asList("mode 0"), endpoint.writes);
        assertFalse(host.playing);
        endpoint.writes.clear();
        host.playing = true;
        host.owner = "com.imotor.fmam";
        connect();
        assertTrue(endpoint.writes.isEmpty());
    }

    private String nameAfter(ImotorRadioApi api, String received) throws Exception {
        endpoint.name = received;
        endpoint.status();
        return api.station().ps;
    }

    // Order recorded on the GKL089 while tuning 98.6, 99.0 and 99.5 MHz.
    @Test public void aReturningNameIsNeverGivenToTheNextStation() throws Exception {
        ImotorRadioApi api = playing();
        String previous = "RIRE &";
        String[] names = {"R.ALFA", "LATINA", "MAGHREB2"};
        int[] stations = {98_600, 99_000, 99_500};
        for (int i = 0; i < names.length; i++) {
            assertTrue(api.tuneToBand(0, stations[i], () -> true));
            assertEquals("", nameAfter(api, ""));
            assertEquals("", nameAfter(api, previous));
            assertEquals(names[i], nameAfter(api, names[i]));
            previous = names[i];
        }
        // Two stations without RDS in between do not make the old name valid.
        assertTrue(api.tuneToBand(0, 97_800, () -> true));
        assertEquals("", nameAfter(api, ""));
        assertTrue(api.tuneToBand(0, 100_300, () -> true));
        assertEquals("", nameAfter(api, "MAGHREB2"));
        assertEquals("NRJ", nameAfter(api, "NRJ"));
    }

    @Test public void aStationOnTwoFrequenciesGetsItsNameWhenItStays() throws Exception {
        ImotorRadioApi api = playing();
        api.repeatedNameMs = 60;
        assertTrue(api.tuneToBand(0, 101_900, () -> true));
        assertEquals("", nameAfter(api, "RIRE &"));
        Thread.sleep(80);
        assertEquals("RIRE &", api.station().ps);
    }

    @Test public void sweepUsesSeekAndNeverTheFactoryScan() throws Exception {
        ImotorRadioApi api = playing();
        endpoint.seekHits = new int[]{10190, 8840, 9740};
        FmSeekScan scan = new FmSeekScan(0, 97_400, () -> true);
        FmSeekScan.Step step;
        do { step = scan.accept(api.seekNext(scan, () -> true)); } while (step == FmSeekScan.Step.MORE);
        assertEquals(FmSeekScan.Step.COMPLETE, step);
        assertArrayEquals(new int[]{88_400, 97_400, 101_900}, scan.found());
        assertEquals(Arrays.asList("cmd 186", "cmd 186", "cmd 186"), endpoint.writes);
    }

    @Test public void pausingDuringASeekStopsItBeforeLeavingRadioMode() throws Exception {
        ImotorRadioApi api = playing();
        endpoint.finishSeek = false;
        api.onSeekDownEvent();
        assertTrue(api.IsSeek());
        assertTrue(api.pauseRadioSource(() -> true));
        assertEquals(Arrays.asList("cmd 186", "stop", "mode 0", "paused 0"), endpoint.writes);
    }

    @Test public void seekEventsToggleActiveSeekAndRejectWhenPaused() throws Exception {
        ImotorRadioApi api = connect();
        rejected(api::onSeekDownEvent);
        rejected(api::onSeekUpEvent);
        assertTrue(endpoint.writes.isEmpty());

        assertTrue(api.requestPlayAudio(() -> true, true));
        endpoint.writes.clear();
        endpoint.finishSeek = false;
        api.onSeekDownEvent();
        assertTrue(api.IsSeek());
        api.onSeekDownEvent();
        assertFalse(api.IsSeek());
        api.onSeekUpEvent();
        assertTrue(api.IsSeek());
        api.onSeekUpEvent();
        assertFalse(api.IsSeek());
        assertEquals(Arrays.asList("cmd 186", "stop", "cmd 187", "stop"), endpoint.writes);
    }

    @Test public void stopPlaybackAndCloseLeaveRadioModeCleanly() throws Exception {
        ImotorRadioApi api = playing();
        assertTrue(api.readsHalfSteps());
        assertFalse(api.canSwitchBand());
        assertFalse(api.ignoresRawMediaKeys());
        assertTrue(api.canNameSeekScan());

        api.stopPlayback();
        host.runPosted();
        assertEquals(Arrays.asList("mode 0", "paused 0"), endpoint.writes);
        assertFalse(host.closed);
        assertFalse(api.canNameSeekScan());

        assertTrue(api.requestPlayAudio(() -> true, true));
        endpoint.writes.clear();
        api.close();
        assertEquals(Arrays.asList("mode 0", "paused 0"), endpoint.writes);
        assertNull(endpoint.callback);
        assertTrue(host.closed);
        endpoint.writes.clear();
        assertFalse(api.requestPlayAudio(() -> true, true));
        assertTrue(endpoint.writes.isEmpty());
    }

    @Test public void factoryRequiresHostAndMediaKeyPolicyDistinguishesVerifiedImotor() throws Exception {
        try {
            RadioApiFactory.create(RadioBackendProfile.IMOTOR_GKL089, endpoint);
            fail("Expected host requirement");
        } catch (RemoteException expected) { }

        Field latest = RadioApiFactory.class.getDeclaredField("latest");
        latest.setAccessible(true);
        Object previous = latest.get(null);
        try {
            latest.set(null, new RadioApiFactory.Detection(
                    RadioBackendProfile.IMOTOR_GKL089, RadioBackendProfile.IMOTOR_PACKAGE,
                    "1.0", RadioBackendProfile.IMOTOR_RADIO_SHA256, ""));
            assertFalse(RadioPlaybackService.shouldIgnoreRawMediaKeys());
            assertTrue(RadioApiFactory.selectedSupportsStationSeek());

            latest.set(null, new RadioApiFactory.Detection(
                    RadioBackendProfile.UNKNOWN, RadioBackendProfile.IMOTOR_PACKAGE,
                    "2.0", "", "Unverified APK"));
            assertTrue(RadioPlaybackService.shouldIgnoreRawMediaKeys());
            assertFalse(RadioApiFactory.selectedSupportsStationSeek());
        } finally {
            latest.set(null, previous);
        }
    }
}
