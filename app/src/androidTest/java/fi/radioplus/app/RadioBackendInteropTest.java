package fi.radioplus.app;

import android.content.Context;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;

import androidx.test.platform.app.InstrumentationRegistry;
import com.hcn.autoradio.IRadioCallBack;
import com.hcn.autoradio.IRadioServiceAPI;

import org.junit.Test;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

/** Only synthetic Binder endpoints are used; no OEM APK/code is included in these tests. */
public final class RadioBackendInteropTest {
    static final class Tuner extends Binder {
        final List<Integer> calls = new ArrayList<>();
        final boolean legacy;
        int frequency = 98_100;
        int intArgument;
        String stringArgument;
        IBinder binderArgument;
        boolean reject;
        boolean throwError;
        boolean afEnabled;
        int legacyBand;
        boolean omitValue;

        Tuner(boolean legacy) {
            this.legacy = legacy;
            attachInterface(null, RadioApiFactory.DESCRIPTOR);
        }
        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
            data.enforceInterface(RadioApiFactory.DESCRIPTOR);
            calls.add(code);
            assertEquals(0, flags);
            if (reject) return false;
            if (throwError) {
                reply.writeException(new SecurityException("test permission refusal"));
                return true;
            }
            if (code == 1 || code == 3 || code == 4) binderArgument = data.readStrongBinder();
            if (code == 14) frequency = intArgument = data.readInt();
            if (code == 15) stringArgument = data.readString();
            if (!legacy && code == 16) intArgument = data.readInt();
            if (!legacy && code == 21) { data.readInt(); data.readInt(); }
            if (!legacy && code == 65) afEnabled = data.readInt() != 0;
            assertEquals("Unexpected arguments for transaction " + code, 0, data.dataAvail());
            reply.writeNoException();
            if (legacy) {
                if (code == 17 && !omitValue) reply.writeInt(legacyBand);
                if (code == 18) reply.writeInt(frequency);
                if (code >= 19 && code <= 25) reply.writeInt(code >= 23 ? 1 : 0);
            } else {
                if (code == 18) reply.writeInt(0);
                if (code == 19) reply.writeInt(frequency);
                if (code == 20) reply.writeString("QA station");
                if (code >= 21 && code <= 29) reply.writeInt(1);
                if (code == 53) reply.writeInt(1);
                if (code == 66) reply.writeInt(afEnabled ? 1 : 0);
            }
            return true;
        }
    }

    @Test public void junsunZeUsesCurrentNumbersAndSkipsFactoryStubs() throws Exception {
        RadioBackendProfile ze = RadioBackendProfile.HCN_ZE_31;
        assertEquals(RadioBackendContract.SERVICE_COMPONENT, RadioBackendContract.serviceIntent(ze).getComponent());
        Binder wrong = new Binder();
        wrong.attachInterface(null, "another.radio");
        assertThrows(RemoteException.class, () -> RadioApiFactory.create(ze, wrong));
        assertThrows(RemoteException.class, () -> RadioApiFactory.create(ze, null));
        Tuner tuner = new Tuner(false);
        IRadioServiceAPI api = RadioApiFactory.create(ze, tuner);
        IRadioServiceAPI stock = RadioApiFactory.create(RadioBackendProfile.HCN_CURRENT_31, tuner);
        assertTrue(api instanceof ZeHcnRadioApi);
        assertSame(tuner, api.asBinder());
        assertTrue(RadioApiFactory.usesHcnFramework(api));
        assertTrue(RadioApiFactory.supportsScanning(api));
        assertTrue(RadioApiFactory.supportsLocalMode(api));
        assertFalse(RadioApiFactory.supportsOemFavorites(api));
        assertFalse(RadioApiFactory.supportsSeparateAudioFocus(api));
        assertTrue(RadioApiFactory.supportsOemFavorites(stock));
        assertTrue(RadioApiFactory.supportsSeparateAudioFocus(stock));
        assertEquals("", api.getCurrentFreqRdsPs());
        assertFalse(api.getFreqIsFavorite(0, 98_100));
        assertFalse(api.currentFreqIsFavorite());
        assertThrows(RemoteException.class, api::favoriteCurrentFreq);
        assertThrows(RemoteException.class, () -> api.gotoFreqIndex(1));
        assertThrows(RemoteException.class, api::requestAudioFocus);
        assertThrows(RemoteException.class, api::releaseAudioFocus);
        assertTrue(tuner.calls.isEmpty());
        api.onBandEvent();
        api.onASEvent();
        api.onSeekUpEvent();
        api.onManualDownEvent();
        api.gotoFreq(99_300);
        assertEquals(0, api.getCurrentBand());
        assertEquals(99_300, api.getCurrentFreq());
        assertTrue(api.IsAS());
        assertTrue(api.IsPS());
        assertTrue(api.IsScan());
        assertTrue(api.IsSeek());
        assertTrue(api.IsStereo());
        assertTrue(api.IsDxLocal());
        assertTrue(api.requestPlayAudio());
        assertEquals(Arrays.asList(5, 6, 10, 12, 14, 18, 19, 23, 24, 25, 26, 27, 28, 29), tuner.calls);
        tuner.throwError = true;
        assertThrows(SecurityException.class, api::requestPlayAudio);
    }

    @Test public void legacyUsesVerifiedTransactionMapAndParcelTypes() throws Exception {
        for (String hash : new String[]{RadioBackendProfile.MT8163_APK_SHA256,
                RadioBackendProfile.MT8163_20240912_APK_SHA256, RadioBackendProfile.MT8163_20250919_APK_SHA256,
                RadioBackendProfile.ZA_20250725_APK_SHA256, RadioBackendProfile.ZA_20250825_APK_SHA256,
                RadioBackendProfile.ZE_20251112_APK_SHA256, RadioBackendProfile.ATOTO_A5L_APK_SHA256}) {
            checkLegacyTuner(RadioBackendProfile.forApkSha256(hash));
        }
    }

    private void checkLegacyTuner(RadioBackendProfile profile) throws Exception {
        Intent intent = RadioBackendContract.serviceIntent(profile);
        assertEquals("com.hcn.autoradio", intent.getComponent().getPackageName());
        assertEquals("com.hcn.autoradio.service.FMPlugService", intent.getComponent().getClassName());
        assertEquals("com.hcn.autoradio.FM_PLUG_SERVICE", intent.getAction());
        Tuner tuner = new Tuner(true);
        IRadioServiceAPI api = RadioApiFactory.create(profile, tuner);
        assertTrue(profile.isEnabledForDeviceControl());
        assertTrue(RadioApiFactory.supportsScanning(api));
        assertFalse(RadioApiFactory.supportsSeparateAudioFocus(api));
        assertSame(tuner, api.asBinder());
        Binder client = new Binder();
        api.registerRadioClientBinder(client);
        assertSame(client, tuner.binderArgument);
        api.unRegisterRadioClientBinder();
        IRadioCallBack callback = new IRadioCallBack.Stub() {
            @Override public void onEvent(int event, String value) { }
        };
        api.registerRadioCallback(callback);
        assertSame(callback.asBinder(), tuner.binderArgument);
        api.unRegisterRadioCallback(null);
        assertNull(tuner.binderArgument);
        api.onBandEvent(); api.onASEvent(); api.onPSEvent(); api.onLocDxEvent();
        api.onSeekDownEvent(); api.onSeekUpEvent(); api.onManualUpEvent(); api.onManualDownEvent();
        api.onScanEvent(); api.gotoFreq(101_700); api.gotoFreq2("101700");
        assertEquals(101_700, tuner.intArgument);
        assertEquals("101700", tuner.stringArgument);
        assertEquals(0, api.getCurrentBand());
        assertEquals(101_700, api.getCurrentFreq());
        assertFalse(api.IsAS()); assertFalse(api.IsPS()); assertFalse(api.IsScan()); assertFalse(api.IsSeek());
        assertTrue(api.IsStereo()); assertTrue(api.IsDxLocal()); assertTrue(api.requestPlayAudio());
        assertEquals(Arrays.asList(1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,17,18,19,20,21,22,23,24,25), tuner.calls);
    }

    public static final class SessionPlayer {
        final List<Boolean> calls = new java.util.concurrent.CopyOnWriteArrayList<>();
        public void setAF(boolean enabled) { calls.add(enabled); }
    }

    private static boolean sessionAf(RadioServiceClient client, Boolean desired) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        boolean[] result = {false};
        client.sessionAf(desired, delivered -> { result[0] = delivered; done.countDown(); });
        assertTrue(done.await(5, TimeUnit.SECONDS));
        return result[0];
    }

    @Test public void issue6AfOnlySendsExplicitFmRequestsOnTheMatchingFirmware() throws Exception {
        org.junit.Assume.assumeTrue(BuildConfig.AF_TEST);
        RadioServiceClient client = new RadioServiceClient(
                InstrumentationRegistry.getInstrumentation().getTargetContext(), new RadioServiceClient.Listener() {
            @Override public void onConnectionChanged(boolean connected, String message) { }
            @Override public void onStateChanged(RadioServiceClient.RadioState state) { }
            @Override public void onRadioError(String message) { fail(message); }
        });
        Tuner tuner = new Tuner(true);
        SessionPlayer player = new SessionPlayer();
        try {
            Field service = RadioServiceClient.class.getDeclaredField("service");
            Field detection = RadioServiceClient.class.getDeclaredField("boundDetection");
            Field metadata = RadioServiceClient.class.getDeclaredField("metadataReader");
            service.setAccessible(true); detection.setAccessible(true); metadata.setAccessible(true);
            ((RadioMetadataReader) metadata.get(client)).configurePlayer(player, SessionPlayer.class, null, null, null);
            RadioBackendProfile profile = RadioBackendProfile.HCN_LEGACY_25;
            service.set(client, RadioApiFactory.create(profile, tuner));
            detection.set(client, new RadioApiFactory.Detection(profile, "",
                    RadioBackendProfile.MT8163_20250919_APK_SHA256, ""));
            assertFalse(sessionAf(client, true));
            detection.set(client, new RadioApiFactory.Detection(profile, "",
                    RadioBackendProfile.MT8163_20240912_APK_SHA256, ""));
            assertEquals(AlternativeFrequencies.Kind.HCN_SESSION, client.afKind());
            assertTrue(sessionAf(client, null));
            assertTrue(player.calls.isEmpty());
            assertTrue(sessionAf(client, true));
            assertTrue(sessionAf(client, false));
            tuner.legacyBand = 3;
            assertFalse(sessionAf(client, true));
            tuner.omitValue = true;
            assertFalse(sessionAf(client, true));
            service.set(client, null);
            assertFalse(sessionAf(client, true));
            assertEquals(Arrays.asList(true, false), player.calls);
            assertEquals(Arrays.asList(17, 17, 17, 17, 17), tuner.calls);
        } finally { client.close(); }
    }

    @Test public void atotoDoesNotRequestPlaybackWhenBandChangeFails() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Tuner tuner = new Tuner(true);
        BlockingQueue<Integer> frequencies = new LinkedBlockingQueue<>();
        List<String> errors = new ArrayList<>();
        RadioServiceClient client = new RadioServiceClient(context, new RadioServiceClient.Listener() {
            @Override public void onConnectionChanged(boolean connected, String message) { }
            @Override public void onStateChanged(RadioServiceClient.RadioState state) {
                frequencies.add(state.frequency);
            }
            @Override public void onRadioError(String message) { errors.add(message); }
        });
        try {
            RadioBackendProfile profile = RadioBackendProfile.forApkSha256(RadioBackendProfile.ATOTO_A5L_APK_SHA256);
            Field service = RadioServiceClient.class.getDeclaredField("service");
            service.setAccessible(true);
            service.set(client, RadioApiFactory.create(profile, tuner));
            // No direct band setter on this simulated head unit.
            Field metadata = RadioServiceClient.class.getDeclaredField("metadataReader");
            metadata.setAccessible(true);
            ((RadioMetadataReader) metadata.get(client)).configurePlayer(
                    new SessionPlayer(), SessionPlayer.class, null, null, null);

            client.tuneTo(0, 101_700, () -> true);
            assertEquals(Integer.valueOf(101_700), frequencies.poll(5, TimeUnit.SECONDS));
            assertTrue(errors.isEmpty());
            assertEquals(Arrays.asList(17, 14, 25), tuner.calls.subList(0, 3));

            // The tuner stays on FM despite the AM request. Wait for the post-command poll.
            tuner.calls.clear();
            client.tuneTo(3, 999, () -> true);
            assertEquals(Integer.valueOf(101_700), frequencies.poll(5, TimeUnit.SECONDS));
            assertEquals(1, errors.size());
            assertTrue(tuner.calls.contains(5));
            assertFalse(tuner.calls.contains(14));
            assertFalse("Do not start the previous FM station", tuner.calls.contains(25));
        } finally { client.close(); }
    }

    @Test public void legacyStatePollingCannotAccidentallyPlayAudio() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Tuner tuner = new Tuner(true);
        List<RadioServiceClient.RadioState> states = new ArrayList<>();
        CountDownLatch dispatched = new CountDownLatch(1);
        RadioServiceClient client = new RadioServiceClient(context, new RadioServiceClient.Listener() {
            @Override public void onConnectionChanged(boolean connected, String message) { }
            @Override public void onStateChanged(RadioServiceClient.RadioState state) {
                states.add(state); dispatched.countDown();
            }
            @Override public void onRadioError(String message) { fail(message); }
        });
        try {
            Field service = RadioServiceClient.class.getDeclaredField("service");
            service.setAccessible(true);
            service.set(client, RadioApiFactory.create(RadioBackendProfile.HCN_LEGACY_25, tuner));
            Method poll = RadioServiceClient.class.getDeclaredMethod("pollNow");
            poll.setAccessible(true);
            poll.invoke(client);
            assertTrue(dispatched.await(5, TimeUnit.SECONDS));
            assertEquals(98_100, states.get(0).frequency);
            assertFalse(states.get(0).oemFavorite);
            assertFalse(states.get(0).scanning);
            assertTrue(states.get(0).stereo);
            assertEquals(Arrays.asList(17,18,19,20,21,23,24,22), tuner.calls);
            assertFalse("25 is PlayAudio, not IsScan", tuner.calls.contains(25));
        } finally { client.close(); }
    }

    @Test public void legacyOptionalFeaturesNeverCallMissingOrWrongTransactions() throws Exception {
        Tuner tuner = new Tuner(true);
        IRadioServiceAPI api = RadioApiFactory.create(RadioBackendProfile.HCN_LEGACY_25, tuner);
        assertFalse(RadioApiFactory.supportsOemFavorites(api));
        assertFalse(RadioApiFactory.supportsSeparateAudioFocus(api));
        assertEquals("", api.getCurrentFreqRdsPs());
        assertFalse(api.currentFreqIsFavorite());
        assertFalse(api.getFreqIsFavorite(0, 98_100));
        assertThrows(RemoteException.class, api::favoriteCurrentFreq);
        assertThrows(RemoteException.class, api::requestAudioFocus);
        assertThrows(RemoteException.class, api::releaseAudioFocus);
        assertThrows(RemoteException.class, () -> api.gotoFreqIndex(0));
        assertTrue(tuner.calls.isEmpty());
    }

    @Test public void currentV7ContractRetainsItsOriginalTransactionNumbers() throws Exception {
        Tuner tuner = new Tuner(false);
        IRadioServiceAPI api = RadioApiFactory.create(RadioBackendProfile.HCN_CURRENT_31, tuner);
        assertTrue(RadioApiFactory.supportsSeparateAudioFocus(api));
        assertTrue(RadioApiFactory.supportsOemFavorites(api));
        api.favoriteCurrentFreq();
        assertEquals(0, api.getCurrentBand());
        assertEquals(98_100, api.getCurrentFreq());
        assertEquals("QA station", api.getCurrentFreqRdsPs());
        assertTrue(api.IsAS()); assertTrue(api.IsScan());
        assertTrue(api.requestPlayAudio()); api.requestAudioFocus(); api.releaseAudioFocus();
        assertEquals(Arrays.asList(17,18,19,20,23,25,29,30,31), tuner.calls);
    }

    @Test public void v7AndUpdatedAjUseTheSameFull31MethodPrefix() throws Exception {
        for (String hash : new String[]{RadioBackendProfile.V7_APK_SHA256,
                RadioBackendProfile.V7_20260918_APK_SHA256, RadioBackendProfile.MT8163_20260617_APK_SHA256,
                RadioBackendProfile.MT8163_20260915_APK_SHA256}) {
            Tuner tuner = new Tuner(false);
            IRadioServiceAPI api = RadioApiFactory.create(RadioBackendProfile.forApkSha256(hash), tuner);
            IRadioCallBack callback = new IRadioCallBack.Stub() {
                @Override public void onEvent(int event, String value) { }
            };
            api.registerRadioClientBinder(new Binder());
            api.unRegisterRadioClientBinder();
            api.registerRadioCallback(callback);
            api.unRegisterRadioCallback(callback);
            api.onBandEvent(); api.onASEvent(); api.onPSEvent(); api.onLocDxEvent();
            api.onSeekDownEvent(); api.onSeekUpEvent(); api.onManualUpEvent(); api.onManualDownEvent();
            api.onScanEvent(); api.gotoFreq(101_700); api.gotoFreq2("101700"); api.gotoFreqIndex(2);
            api.favoriteCurrentFreq();
            assertEquals(0, api.getCurrentBand());
            assertEquals(101_700, api.getCurrentFreq());
            assertEquals("QA station", api.getCurrentFreqRdsPs());
            assertTrue(api.getFreqIsFavorite(0, 101_700));
            assertTrue(api.currentFreqIsFavorite());
            assertTrue(api.IsAS()); assertTrue(api.IsPS()); assertTrue(api.IsScan());
            assertTrue(api.IsSeek()); assertTrue(api.IsStereo()); assertTrue(api.IsDxLocal());
            assertTrue(api.requestPlayAudio()); api.requestAudioFocus(); api.releaseAudioFocus();
            List<Integer> expected = new ArrayList<>();
            for (int transaction = 1; transaction <= 31; transaction++) expected.add(transaction);
            assertEquals("Firmware " + hash, expected, tuner.calls);
            assertTrue(RadioApiFactory.supportsSeparateAudioFocus(api));
            assertTrue(RadioApiFactory.supportsOemFavorites(api));
        }
    }

    @Test public void updatedAjUsesTheHcnServiceAndReadsBackAfChanges() throws Exception {
        assertAjAfControl(RadioBackendProfile.MT8163_20260617_APK_SHA256);
        assertAjAfControl(RadioBackendProfile.MT8163_20260915_APK_SHA256);
    }

    private void assertAjAfControl(String hash) throws Exception {
        RadioBackendProfile profile = RadioBackendProfile.forApkSha256(hash);
        assertEquals(RadioBackendContract.SERVICE_COMPONENT, RadioBackendContract.serviceIntent(profile).getComponent());
        Tuner tuner = new Tuner(false);
        IRadioServiceAPI api = RadioApiFactory.create(profile, tuner);
        AlternativeFrequencies.Kind kind = AlternativeFrequencies.kind(
                new RadioApiFactory.Detection(profile, "", hash, ""));
        AlternativeFrequencies.Wire wire = AlternativeFrequencies.wire(api, kind);
        assertEquals(Boolean.TRUE, AlternativeFrequencies.access(kind, wire, true));
        assertEquals(Boolean.FALSE, AlternativeFrequencies.access(kind, wire, false));
        assertEquals(Arrays.asList(53,66,65,53,66, 53,66,65,53,66), tuner.calls);
    }

    @Test public void unknownAndMismatchingBindersFailClosed() throws Exception {
        Tuner tuner = new Tuner(true);
        assertThrows(RemoteException.class, () -> RadioApiFactory.create(RadioBackendProfile.UNKNOWN, tuner));
        Binder other = new Binder(); other.attachInterface(null, "another.service");
        assertThrows(RemoteException.class, () -> RadioApiFactory.create(RadioBackendProfile.HCN_CURRENT_31, other));
        assertThrows(RemoteException.class, () -> RadioApiFactory.create(RadioBackendProfile.HCN_LEGACY_25, null));
        assertTrue(tuner.calls.isEmpty());
    }

    @Test public void legacyFailuresAreNotSilentlyReportedAsSuccess() throws Exception {
        Tuner tuner = new Tuner(true);
        IRadioServiceAPI api = RadioApiFactory.create(RadioBackendProfile.HCN_LEGACY_25, tuner);
        tuner.reject = true;
        assertThrows(RemoteException.class, api::getCurrentFreq);
        tuner.reject = false; tuner.throwError = true;
        assertThrows(SecurityException.class, api::requestPlayAudio);
    }

    @Test public void absentStockApkDetectionIsAsynchronousAndUnknown() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try {
            context.getPackageManager().getPackageInfo(RadioBackendContract.PACKAGE_NAME, 0);
            org.junit.Assume.assumeTrue("Emulator without OEM radio required", false);
        } catch (android.content.pm.PackageManager.NameNotFoundException expected) { }
        CountDownLatch done = new CountDownLatch(1);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> RadioApiFactory.detect(context, result -> {
            assertSame(Looper.getMainLooper(), Looper.myLooper());
            assertEquals(RadioBackendProfile.UNKNOWN, result.profile);
            assertFalse(result.problem.isEmpty());
            done.countDown();
        }));
        assertTrue(done.await(5, TimeUnit.SECONDS));
    }
}
