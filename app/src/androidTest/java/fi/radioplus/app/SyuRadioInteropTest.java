package fi.radioplus.app;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

/** Simulated factory IPC, with no vendor binaries or external hardware. */
public class SyuRadioInteropTest {
    private static final String REMOTE = "com.syu.ipc.IRemoteModule";
    private static final String TOOLS = "com.syu.ipc.IRemoteToolkit";
    private static final String CB = "com.syu.ipc.IModuleCallback";

    static final class Module extends Binder {
        final boolean main;
        final Map<Integer, IBinder> callbacks = new HashMap<>();
        final int[] data = new int[30];
        final int[] registrations = new int[30], rejectRegistrations = new int[30];
        final List<String> commands = new ArrayList<>();
        boolean drop, wrong, malformed, missing, shortSource, deferredFrequency;
        Runnable onWrite;

        Module(boolean main) {
            this.main = main;
            attachInterface(null, REMOTE);
            data[0] = main ? 1 : 65536;
            data[1] = 9810;
            data[15] = data[29] = 1;
        }


        void publishText(int id, String... strings) throws RemoteException {
            IBinder callback = callbacks.get(id);
            if (callback == null) return;
            Parcel p = Parcel.obtain();
            try {
                p.writeInterfaceToken(CB);
                p.writeInt(id);
                p.writeIntArray(null);
                p.writeFloatArray(null);
                p.writeStringArray(strings);
                assertTrue(callback.transact(1, p, null, IBinder.FLAG_ONEWAY));
            } finally { p.recycle(); }
        }

        void publish(int id, int value) throws RemoteException {
            data[id] = value;
            IBinder callback = callbacks.get(id);
            if (callback == null) return;
            Parcel p = Parcel.obtain();
            try {
                assertEquals(CB, callback.getInterfaceDescriptor());
                p.writeInterfaceToken(CB);
                p.writeInt(id);
                p.writeIntArray(new int[]{value});
                p.writeFloatArray(null);
                if (!malformed) p.writeStringArray(null);
                assertTrue(callback.transact(1, p, null, IBinder.FLAG_ONEWAY));
            } finally { p.recycle(); }
        }

        @Override protected boolean onTransact(int code, Parcel p, Parcel out, int flags) throws RemoteException {
            p.enforceInterface(REMOTE);
            assertEquals(code == 2 ? 0 : IBinder.FLAG_ONEWAY, flags);
            if (code == 4 || code == 3) {
                IBinder cb = p.readStrongBinder();
                int key = p.readInt();
                if (code == 3) {
                    assertEquals(1, p.readInt());
                    if (++registrations[key] <= rejectRegistrations[key]) return false;
                    assertNull(callbacks.put(key, cb));
                    if (!missing && !(deferredFrequency && key == 1)) {
                        if (!main && (key == 13 || key == 26)) publishText(key, "");
                        else publish(key, data[key]);
                    }
                } else if (callbacks.containsKey(key)) assertSame(callbacks.remove(key), cb);
            } else {
                int id = p.readInt();
                int[] a = p.createIntArray();
                assertNull(p.createFloatArray());
                assertNull(p.createStringArray());
                if (code == 2) {
                    assertTrue(main);
                    assertEquals(0, id);
                    assertNull(a);
                    out.writeNoException();
                    out.writeInt(1);
                    out.writeIntArray(new int[]{data[0]});
                    out.writeFloatArray(null);
                    if (!shortSource) out.writeStringArray(null);
                } else {
                    assertEquals(1, code);
                    commands.add(id + Arrays.toString(a));
                    if (onWrite != null) onWrite.run();
                    if (drop) return true;
                    if (main) {
                        assertEquals(0, id);
                        publish(0, a[0]);
                    } else if (id == 13) {
                        publish(1, wrong ? a[1] + 10 : a[1]);
                    } else if (id == 11) {
                        publish(0, a[0]);
                    } else if (id == 20) {
                        assertArrayEquals(new int[]{2}, a);
                        publish(6, 1 - data[6]);
                    } else fail("Unexpected SYU command " + id);
                }
            }
            assertEquals(0, p.dataAvail());
            return true;
        }
    }

    static final class Toolkit extends Binder {
        final Module main = new Module(true), radio = new Module(false);
        int type = 1;
        int requests;
        Toolkit() { attachInterface(null, TOOLS); }
        SyuRadioApi api() throws RemoteException { return api(RadioBackendProfile.SYU_250613); }
        SyuRadioApi api(RadioBackendProfile profile) throws RemoteException {
            return new SyuRadioApi(this, () -> type, type, 45, null, profile);
        }
        @Override protected boolean onTransact(int code, Parcel p, Parcel out, int flags) {
            p.enforceInterface(TOOLS);
            assertEquals(0, flags);
            assertEquals(1, code);
            int id = p.readInt();
            assertTrue(id == 0 || id == 1);
            requests++;
            assertEquals(0, p.dataAvail());
            out.writeNoException();
            out.writeStrongBinder(id == 0 ? main : radio);
            return true;
        }
    }

    @Test public void exactProfileUsesOnlyTheSyuService() {
        RadioBackendProfile profile = RadioBackendProfile.forApkSha256(
                "369f9cbad17464534e576f767107e17a589f2beff5f6cef016ebfefcf28d4e1e");
        assertTrue(profile.isSyu());
        assertEquals("com.syu.ms", profile.stockPackage());
        assertEquals(BuildConfig.SYU_TEST, profile.isEnabledForDeviceControl());
        assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256(RadioBackendProfile.SYU_RADIO_SHA256));
        if (BuildConfig.SYU_TEST) {
            assertEquals("app.ToolkitService", RadioBackendContract.serviceIntent(profile).getComponent().getClassName());
            assertEquals("com.syu.ms.toolkit", RadioBackendContract.serviceIntent(profile).getAction());
        }
    }

    @Test public void refusesUnknownTypesBeforeAnyBinderTraffic() {
        Toolkit t = new Toolkit();
        for (int type : new int[]{-1, 0, 2, 5, 42}) {
            t.type = type;
            assertThrows(SyuRadioApi.UnsupportedType.class, t::api);
        }
        assertEquals(0, t.requests);
    }

    @Test public void wrongBinderOrMissingInitialDataCannotCauseAWrite() {
        Toolkit t = new Toolkit();
        t.radio.attachInterface(null, "unrelated");
        assertThrows(RemoteException.class, t::api);
        t.radio.attachInterface(null, REMOTE);
        t.radio.missing = true;
        assertThrows(RemoteException.class, t::api);
        assertTrue(t.main.callbacks.isEmpty() && t.radio.callbacks.isEmpty());
        t.radio.missing = false;
        t.main.shortSource = true;
        assertThrows(RemoteException.class, t::api);
        assertTrue(t.main.commands.isEmpty() && t.radio.commands.isEmpty());
    }

    @Test public void allThreeTunersRoundTripEveryFmChannel() throws Exception {
        checkFmChannels(RadioBackendProfile.SYU_250613);
        checkFmChannels(RadioBackendProfile.DUDU_7862_261118);
    }

    private void checkFmChannels(RadioBackendProfile profile) throws Exception {
        for (int type : new int[]{1, 3, 4}) {
            Toolkit t = new Toolkit();
            t.type = type;
            SyuRadioApi api = t.api(profile);
            assertFalse(RadioApiFactory.usesHcnFramework(api));
            assertFalse(RadioApiFactory.supportsScanning(api));
            assertFalse(RadioApiFactory.supportsLocalMode(api));
            assertTrue(api.readHealth().radioOwnsSource());
            assertEquals(98100, api.getCurrentFreq());
            for (int khz = 87500; khz <= 108000; khz += 100) {
                assertTrue(api.tuneToBand(0, khz, () -> true));
                assertEquals(khz, api.getCurrentFreq());
                assertEquals("13[" + (type == 1 ? 3 : 1) + ", " + khz / 10 + "]",
                        t.radio.commands.get(t.radio.commands.size() - 1));
            }
            assertEquals(206, t.radio.commands.size());
            assertTrue(t.main.commands.isEmpty());
            api.close();
            assertTrue(t.main.callbacks.isEmpty() && t.radio.callbacks.isEmpty());
        }
    }

    @Test public void noScanNoBlindTuningNoOutOfRangeFrequency() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        assertThrows(RemoteException.class, api::onASEvent);
        assertThrows(RemoteException.class, () -> api.tuneToBand(0, 98101, () -> true));
        assertThrows(RemoteException.class, () -> api.tuneToBand(0, 108100, () -> true));
        t.radio.publish(22, 1);
        assertThrows(RemoteException.class, () -> api.tuneToBand(0, 95100, () -> true));
        t.radio.publish(22, 0);
        t.radio.publish(20, 1);
        assertThrows(RemoteException.class, () -> api.tuneToBand(0, 95100, () -> true));
        assertTrue(t.radio.commands.isEmpty());
    }

    @Test public void mcuSelectsBankBeforeFrequencyAndRequiresAmCapability() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        assertTrue(api.tuneToBand(2, 99700, () -> true));
        assertEquals(Arrays.asList("11[65538]", "13[3, 9970]"), t.radio.commands);
        t.radio.publish(29, 0);
        assertThrows(RemoteException.class, () -> api.tuneToBand(3, 999, () -> true));
        t.radio.publish(29, 1);
        assertTrue(api.tuneToBand(3, 999, () -> true));
        assertEquals(999, api.getCurrentFreq());
        assertEquals(3, api.getCurrentBand());
        assertNull(api.af(true, () -> true));
        assertEquals(4, t.radio.commands.size());
    }

    @Test public void assistedTunersRequireCurrentFmBankAndHideAf() throws Exception {
        for (int type : new int[]{3, 4}) {
            Toolkit t = new Toolkit();
            t.type = type;
            SyuRadioApi api = t.api();
            assertNull(api.af(true, () -> true));
            assertThrows(RemoteException.class, () -> api.tuneToBand(3, 999, () -> true));
            assertThrows(RemoteException.class, () -> api.tuneToBand(1, 94900, () -> true));
            t.main.publish(0, 8);
            assertThrows(RemoteException.class, api::requestPlayAudio);
            assertThrows(RemoteException.class, () -> api.tuneToBand(0, 94900, () -> true));
            assertTrue(t.radio.commands.isEmpty() && t.main.commands.isEmpty());
        }
    }

    @Test public void afReadsBeforeToggleAndConfirmsOnce() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        assertEquals(Boolean.FALSE, api.af(null, () -> true));
        assertEquals(Boolean.TRUE, api.af(true, () -> true));
        assertEquals(Boolean.TRUE, api.af(true, () -> true));
        assertEquals(Boolean.FALSE, api.af(false, () -> true));
        t.radio.publish(15, 0);
        assertNull(api.af(true, () -> true));
        assertEquals(Arrays.asList("20[2]", "20[2]"), t.radio.commands);
    }

    @Test public void missingAfConfirmationDoesNotToggleAgain() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        t.radio.drop = true;
        assertThrows(RemoteException.class, () -> api.af(true, () -> true));
        assertThrows(RemoteException.class, () -> api.af(true, () -> true));
        assertEquals(1, t.radio.commands.size());
    }

    @Test public void falseAcknowledgementDoesNotRepeatCommand() throws Exception {
        for (int type : new int[]{1, 3, 4}) {
            Toolkit t = new Toolkit();
            t.type = type;
            SyuRadioApi api = t.api();
            t.radio.wrong = true;
            assertThrows(RemoteException.class, () -> api.tuneToBand(0, 100000, () -> true));
            assertThrows(RemoteException.class, () -> api.tuneToBand(0, 100000, () -> true));
            assertEquals(1, t.radio.commands.size());
        }
    }

    @Test public void routeOnlyMovesForExplicitIntentAndNeverInterruptsCall() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        t.main.publish(0, 2);
        assertThrows(RemoteException.class, api::requestPlayAudio);
        assertFalse(api.pauseRadioSource(() -> true));
        t.main.publish(0, 0);
        assertThrows(RemoteException.class, () -> api.requestPlayAudio(() -> true, false));
        assertTrue(api.requestPlayAudio());
        assertTrue(api.pauseRadioSource(() -> true));
        assertFalse(api.readHealth().radioOwnsSource());
        assertEquals(Arrays.asList("0[1]", "0[0]"), t.main.commands);
    }

    @Test public void mismatchedSourceOrTunerTypeBlocksWrites() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        t.main.data[0] = 3;
        assertThrows(RemoteException.class, () -> api.tuneToBand(0, 95500, () -> true));
        t.main.data[0] = 1;
        t.type = 3;
        assertThrows(RemoteException.class, () -> api.tuneToBand(0, 95500, () -> true));
        assertTrue(t.radio.commands.isEmpty());
    }

    @Test public void cancelledActionsAndMalformedEventsDoNotWrite() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        assertFalse(api.tuneToBand(0, 95500, () -> false));
        t.radio.malformed = true;
        t.radio.publish(1, 9950);
        assertThrows(RemoteException.class, () -> api.tuneToBand(0, 95500, () -> true));
        assertTrue(t.radio.commands.isEmpty());
        assertFalse(api.readHealth().radioOwnsSource());
    }

    @Test public void delayedCallbackRequiresSameSourceThroughout() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = new SyuRadioApi(t, () -> 1, 1, 1000);
        CountDownLatch sent = new CountDownLatch(1);
        t.radio.drop = true;
        t.radio.onWrite = sent::countDown;
        AtomicBoolean reportedSuccess = new AtomicBoolean();
        Thread thread = new Thread(() -> {
            try { reportedSuccess.set(api.tuneToBand(0, 95500, () -> true)); }
            catch (RemoteException expected) { }
        });
        thread.start();
        assertTrue(sent.await(1, TimeUnit.SECONDS));
        t.main.publish(0, 2);
        t.main.publish(0, 1);
        t.radio.publish(1, 9550);
        thread.join(1500);
        assertFalse(thread.isAlive());
        assertFalse(reportedSuccess.get());
        assertTrue(t.main.commands.isEmpty());
    }

    @Test public void twoConsumersShareOneRegistrationUntilLastRelease() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi.Connections connections = new SyuRadioApi.Connections();
        SyuRadioApi first = connections.acquire(t, () -> 1);
        SyuRadioApi second = connections.acquire(t, () -> 1);
        assertSame(first, second);
        connections.release(first);
        assertEquals(2, t.requests);
        assertTrue(second.tuneToBand(0, 96500, () -> true));
        connections.release(second);
        assertTrue(t.main.callbacks.isEmpty() && t.radio.callbacks.isEmpty());
        assertThrows(RemoteException.class, second::getCurrentFreq);
    }

    @Test public void delayedMatchingEventConfirmsWithinDeadline() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = new SyuRadioApi(t, () -> 1, 1, 1500);
        t.radio.drop = true;
        t.radio.onWrite = () -> new Thread(() -> {
            android.os.SystemClock.sleep(35);
            try { t.radio.publish(1, 9570); }
            catch (RemoteException failure) { throw new AssertionError(failure); }
        }).start();
        assertTrue(api.tuneToBand(0, 95700, () -> true));
        assertEquals(95700, api.getCurrentFreq());
    }

    @Test public void unknownBandCannotTriggerAWrite() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        t.radio.publish(0, 22);
        assertThrows(RemoteException.class, () -> api.tuneToBand(0, 94300, () -> true));
        assertTrue(t.radio.commands.isEmpty());
    }

    @Test public void sourceHandoffDuringPropertyCheckCannotReviveAStaleTune() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = new SyuRadioApi(t, () -> {
            try { t.main.publish(0, 2); t.main.publish(0, 1); }
            catch (RemoteException failure) { throw new AssertionError(failure); }
            return 1;
        }, 1, 80);
        assertThrows(RemoteException.class, () -> api.tuneToBand(0, 96700, () -> true));
        assertTrue(t.radio.commands.isEmpty());
    }

    @Test public void assistedRouteCannotSwitchFromIdleWithoutStockFm() throws Exception {
        Toolkit t = new Toolkit();
        t.type = 3;
        t.main.data[0] = 0;
        SyuRadioApi api = t.api();
        assertThrows(RemoteException.class, () -> api.requestPlayAudioForTuning(() -> true));
        assertTrue(t.main.commands.isEmpty());
    }

    @Test public void unknownFrequencyDoesNotPermitDelegatedTuning() throws Exception {
        Toolkit t = new Toolkit();
        t.type = 4;
        SyuRadioApi api = t.api();
        t.radio.publish(1, 0);
        assertThrows(RemoteException.class, () -> api.tuneToBand(0, 96500, () -> true));
        assertTrue(t.radio.commands.isEmpty());
    }

    @Test public void actualSyuPsEventProvidesAStationNameOnAllTuners() throws Exception {
        for (int type : new int[]{1, 3, 4}) {
            Toolkit t = new Toolkit();
            t.type = type;
            SyuRadioApi api = t.api();
            t.radio.publishText(26, "PS:  Radio Suomi  ");
            assertEquals("Radio Suomi", api.getCurrentFreqRdsPs());
            assertEquals("Radio Suomi", api.station().ps);
            assertTrue(api.tuneToBand(0, 90200, () -> true));
            assertEquals("", api.getCurrentFreqRdsPs());
            api.close();
        }
    }

    private static final class TestHost implements SyuRadioApi.Host {
        int calls, closes, focusRequests, losses;
        boolean available = true;
        Runnable onStart;
        @Override public boolean prepare(java.util.function.BooleanSupplier current) {
            assertTrue(current.getAsBoolean());
            calls++;
            if (onStart != null) onStart.run();
            return available && current.getAsBoolean();
        }
        @Override public void focusMcu(java.util.function.BooleanSupplier current, boolean alreadySelected) {
            assertTrue(current.getAsBoolean());
            focusRequests++;
        }
        @Override public void sourceLeft() { losses++; }
        @Override public void close() { closes++; }
    }

    @Test public void coldFmWaitsForHostBeforeSelectingAndTuning() throws Exception {
        for (int type : new int[]{1, 3, 4}) {
            Toolkit t = new Toolkit();
            t.main.data[0] = 0;
            TestHost host = new TestHost();
            host.onStart = () -> assertTrue(t.main.commands.isEmpty() && t.radio.commands.isEmpty());
            SyuRadioApi api = new SyuRadioApi(t, () -> type, type, 250, host);
            assertEquals(0, host.calls);
            assertFalse(api.readHealth().radioOwnsSource());
            assertTrue(api.requestPlayAudioForTuning(() -> true));
            assertEquals(1, host.calls);
            assertTrue(api.readHealth().radioOwnsSource());
            assertTrue(api.tuneToBand(0, 101900, () -> true));
            assertEquals(Arrays.asList("0[1]"), t.main.commands);
            assertEquals(101900, api.getCurrentFreq());
            assertEquals(type == 1 ? 1 : 0, host.focusRequests);
            int before = host.losses;
            assertTrue(api.pauseRadioSource(() -> true));
            assertEquals(before + 1, host.losses);
            api.close();
            assertEquals(1, host.closes);
        }
    }

    @Test public void hostNeverStartsForAPassiveRequestOrACall() throws Exception {
        Toolkit t = new Toolkit();
        TestHost host = new TestHost();
        SyuRadioApi api = new SyuRadioApi(t, () -> 4, 4, 200, host);
        assertTrue(api.requestPlayAudio(() -> true, false));
        t.main.publish(0, 0);
        assertThrows(RemoteException.class, () -> api.requestPlayAudio(() -> true, false));
        t.main.publish(0, 2);
        assertThrows(RemoteException.class, api::requestPlayAudio);
        assertEquals(0, host.calls);
        assertTrue(t.main.commands.isEmpty());
        api.close();
    }

    @Test public void keepAliveFailureDoesNotInventAudioOrBreakAnActiveRadio() throws Exception {
        for (int type : new int[]{3, 4}) {
            Toolkit t = new Toolkit();
            TestHost host = new TestHost();
            host.available = false;
            t.main.data[0] = 0;
            SyuRadioApi api = new SyuRadioApi(t, () -> type, type, 200, host);
            assertThrows(RemoteException.class, api::requestPlayAudio);
            assertFalse(api.readHealth().radioOwnsSource());
            assertTrue(t.main.commands.isEmpty());
            t.main.publish(0, 1);
            assertTrue(api.requestPlayAudio());
            assertTrue(api.tuneToBand(0, 103500, () -> true));
            assertTrue(t.main.commands.isEmpty());
            api.close();
        }
    }

    @Test public void callOrCancellationDuringHostStartupCancelsRequest() throws Exception {
        for (boolean cancel : new boolean[]{true, false}) {
            Toolkit t = new Toolkit();
            TestHost host = new TestHost();
            t.main.data[0] = 0;
            SyuRadioApi api = new SyuRadioApi(t, () -> 3, 3, 200, host);
            host.onStart = () -> {
                if (cancel) api.cancelPendingAudioStart();
                else try {
                    t.main.publish(0, 2);
                    t.main.publish(0, 0);
                } catch (RemoteException error) { throw new AssertionError(error); }
            };
            assertThrows(RemoteException.class, api::requestPlayAudio);
            assertTrue(t.main.commands.isEmpty() && t.radio.commands.isEmpty());
            api.close();
        }
    }

    @Test public void selectedSourceStillPreparesTheHostButNeverRepeatsSourceSelection() throws Exception {
        Toolkit t = new Toolkit();
        TestHost host = new TestHost();
        SyuRadioApi api = new SyuRadioApi(t, () -> 3, 3, 200, host);
        assertTrue(api.requestPlayAudio());
        assertEquals(1, host.calls);
        assertTrue(t.main.commands.isEmpty());
        api.close();
    }

    @Test public void radioTextIsIndependentAndNeverFollowsThePreviousStation() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        t.radio.publishText(26, "NRJ");
        t.radio.publishText(13, "RT: Artist - Title");
        assertEquals("Artist - Title", api.station().radioText);
        assertEquals("NRJ", api.station().ps);
        t.radio.publishText(13, "One","Two");
        assertEquals("", api.station().radioText);
        assertEquals("NRJ", api.station().ps);
        t.radio.publishText(13, "Track");
        t.main.publish(0, 2);
        t.radio.publishText(26, "WRONG");
        t.main.publish(0, 1);
        assertEquals("", api.station().ps);
        assertEquals("", api.station().radioText);
        t.radio.publishText(13, "A new song");
        t.radio.publishText(26, "YLE");
        assertTrue(api.tuneToBand(0, 92300, () -> true));
        assertEquals("", api.station().ps);
        assertEquals("", api.station().radioText);
        t.radio.publishText(13, new String(new char[700]).replace((char)0,'x'));
        assertEquals("", api.station().radioText);
        assertEquals(92300, api.getCurrentFreq());
        api.close();
    }

    @Test public void delayedInitialFmFrequencyDoesNotBlockColdStartOrAllowBlindTuning() throws Exception {
        for (int type : new int[]{3, 4}) {
            Toolkit t = new Toolkit();
            t.main.data[0] = 0;
            t.radio.data[1] = 0;
            t.radio.deferredFrequency = type == 4;
            TestHost host = new TestHost();
            SyuRadioApi api = new SyuRadioApi(t, () -> type, type, 1200, host);
            api.validateTuningTarget(0, 93200);
            CountDownLatch sent = new CountDownLatch(1);
            t.main.onWrite = sent::countDown;
            Thread radio = new Thread(() -> {
                try {
                    if (sent.await(1, TimeUnit.SECONDS)) {
                        Thread.sleep(60);
                        t.radio.publish(1, 9800);
                    }
                } catch (Exception failure) { throw new AssertionError(failure); }
            });
            radio.start();
            try {
                assertTrue(api.requestPlayAudioForTuning(() -> true));
                assertEquals(98000, api.getCurrentFreq());
                assertTrue(t.radio.commands.isEmpty());
                assertTrue(api.tuneToBand(0, 93200, () -> true));
            } finally { radio.join(); api.close(); }
        }
    }

    @Test public void coldFmWaitTimesOutWithoutFrequencyAndNeverTunesBlindly() throws Exception {
        Toolkit t = new Toolkit();
        t.main.data[0] = 0;
        t.radio.data[1] = 0;
        SyuRadioApi api = new SyuRadioApi(t, () -> 4, 4, 45, new TestHost());
        assertThrows(RemoteException.class, () -> api.requestPlayAudioForTuning(() -> true));
        assertEquals(Arrays.asList("0[1]"), t.main.commands);
        assertThrows(RemoteException.class, () -> api.tuneToBand(0, 90300, () -> true));
        assertTrue(t.radio.commands.isEmpty());
        api.close();
    }
}
