package fi.radioplus.app;

import org.junit.Test;
import java.util.concurrent.*;
import static org.junit.Assert.*;

/** Synthetic Junsun frameworks. The OEM may deliver RDS while a read is in flight. */
public final class JunsunStartupTest {
    private static final String APK = RadioBackendProfile.MT8163_20240912_APK_SHA256;
    private static final RadioBackendProfile LEGACY = RadioBackendProfile.HCN_LEGACY_25;

    public interface Events {
        void onEvent(int kind, String data);
        void onEvent(int kind, Info data);
    }
    public static final class Info {
        public int mFreq = 95500;
        public String mPSname = "";
        public String mRTtype = "";
        public int mRDSstate = 4;
    }
    public static final class Player {
        final Info info = new Info();
        final CountDownLatch reading = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        volatile int reads;
        boolean wait;
        Events inline;
        public Info getRadioInfo() throws InterruptedException {
            if (++reads > 1 && inline != null) throw new AssertionError("Re-entered getRadioInfo");
            if (inline != null) inline.onEvent(38, "Inline");
            if (wait) {
                reading.countDown();
                release.await();
            }
            return info;
        }
    }

    private static RadioApiFactory.Detection device() {
        return new RadioApiFactory.Detection(RadioBackendProfile.forApkSha256(APK), "", APK, "");
    }

    private final Player player = new Player();
    private final RadioMetadataReader reader = new RadioMetadataReader(device().listenerMode());
    private Events listen() {
        reader.configurePlayer(player, Player.class, Info.class, null, null);
        return (Events) reader.eventListener(Events.class);
    }

    @Test public void restrictToVerifiedFactoryPackageAndInterface() {
        assertTrue(device().isJunsunV1ProC2024());
        assertFalse(device().isAtotoA5L());
        assertEquals(AlternativeFrequencies.Kind.HCN_SESSION, AlternativeFrequencies.kind(device()));
        assertEquals(RadioMetadataReader.ListenerMode.JUNSUN_V1_PRO_C, device().listenerMode());
        for (RadioApiFactory.Detection other : new RadioApiFactory.Detection[]{
                new RadioApiFactory.Detection(LEGACY, "other", "", APK, ""),
                new RadioApiFactory.Detection(RadioBackendProfile.HCN_CURRENT_31, "", APK, ""),
                new RadioApiFactory.Detection(LEGACY, "", RadioBackendProfile.MT8163_APK_SHA256, ""),
                new RadioApiFactory.Detection(LEGACY, "", RadioBackendProfile.MT8163_20250919_APK_SHA256, "")}) {
            assertFalse(other.isJunsunV1ProC2024());
            assertEquals(RadioMetadataReader.ListenerMode.STANDARD, other.listenerMode());
        }
    }

    @Test public void onlyTheSeptemberProCWithItsLegacyEndpointSkipsTheKeyTrack() {
        LegacyHcnRadioApi endpoint = new LegacyHcnRadioApi(null);
        assertTrue(RadioPlaybackService.usesProCFactoryAudio(endpoint, device()));
        assertFalse(RadioPlaybackService.usesProCFactoryAudio(endpoint, null));
        assertFalse(RadioPlaybackService.usesProCFactoryAudio(null, device()));
        assertFalse(RadioPlaybackService.usesProCFactoryAudio(new ZeHcnRadioApi(null), device()));
        assertFalse(RadioPlaybackService.usesProCFactoryAudio(endpoint,
                new RadioApiFactory.Detection(LEGACY, "other", "", APK, "")));
        for (RadioBackendProfile profile : RadioBackendProfile.values()) {
            for (String hash : new String[]{APK, RadioBackendProfile.ATOTO_A5L_APK_SHA256,
                    RadioBackendProfile.MT8163_APK_SHA256, RadioBackendProfile.MT8163_20250919_APK_SHA256,
                    RadioBackendProfile.MT8163_20260617_APK_SHA256, RadioBackendProfile.V7_APK_SHA256,
                    RadioBackendProfile.V7_20260918_APK_SHA256, RadioBackendProfile.ZE_20260317_APK_SHA256,
                    APK.substring(1), ""}) {
                RadioApiFactory.Detection candidate = new RadioApiFactory.Detection(profile, "", hash, "");
                boolean exactMatch = profile == LEGACY && APK.equals(hash);
                assertEquals(profile.name(), exactMatch, RadioPlaybackService.usesProCFactoryAudio(endpoint, candidate));
                assertEquals(profile.name(), exactMatch,
                        AlternativeFrequencies.kind(candidate) == AlternativeFrequencies.Kind.HCN_SESSION);
            }
        }
    }

    @Test public void onlyInspectedProfileAndApkPairsUseCachedEvents() {
        String atoto = RadioBackendProfile.ATOTO_A5L_APK_SHA256;
        String ze = RadioBackendProfile.ZE_20260317_APK_SHA256;
        for (RadioBackendProfile profile : RadioBackendProfile.values()) {
            for (String hash : new String[]{APK, atoto, ze, RadioBackendProfile.V7_APK_SHA256,
                    RadioBackendProfile.MT8163_APK_SHA256, RadioBackendProfile.MT8163_20250919_APK_SHA256,
                    RadioBackendProfile.MT8163_20260617_APK_SHA256,
                    RadioBackendProfile.MT8163_20260915_APK_SHA256, "", APK.substring(1)}) {
                RadioApiFactory.Detection device = new RadioApiFactory.Detection(profile, "", hash, "");
                RadioMetadataReader.ListenerMode expected = RadioMetadataReader.ListenerMode.STANDARD;
                if (profile == LEGACY && APK.equals(hash)) expected = RadioMetadataReader.ListenerMode.JUNSUN_V1_PRO_C;
                if (profile == LEGACY && atoto.equals(hash)) expected = RadioMetadataReader.ListenerMode.ATOTO;
                if (profile == RadioBackendProfile.HCN_ZE_31 && ze.equals(hash)) {
                    expected = RadioMetadataReader.ListenerMode.JUNSUN_ZE;
                }
                assertEquals(profile.name(), expected, device.listenerMode());
                assertEquals(expected != RadioMetadataReader.ListenerMode.STANDARD, device.listenerMode().usesCachedEvents());
            }
        }
        assertFalse(RadioMetadataReader.ListenerMode.TUNING_ONLY.usesCachedEvents());
    }

    @Test public void reopeningPreservesEventOnlyNamesAndSwitchingFactoryApksIsolatesThem() {
        RadioApiFactory.Detection atoto = new RadioApiFactory.Detection(LEGACY, "",
                RadioBackendProfile.ATOTO_A5L_APK_SHA256, "");
        RadioApiFactory.Detection ze = new RadioApiFactory.Detection(RadioBackendProfile.HCN_ZE_31, "",
                RadioBackendProfile.ZE_20260317_APK_SHA256, "");
        RadioMetadataReader current = new RadioMetadataReader();
        for (RadioApiFactory.Detection detection : new RadioApiFactory.Detection[]{atoto, device(), ze, atoto}) {
            RadioMetadataReader next = detection.readerForBinding(current);
            assertNotSame(current, next);
            current = next;
            current.configurePlayer(player, Player.class, Info.class, null, null);
            Events events = (Events) current.eventListener(Events.class);
            player.info.mFreq = 95500;
            assertEquals("", current.read(95500).stationName);
            events.onEvent(38, "First FM");
            RadioMetadataReader resumed = detection.readerForBinding(current);
            assertSame(current, resumed);
            assertEquals("First FM", resumed.read(95500).stationName);
            player.info.mFreq = 101700;
            assertEquals("", resumed.read(101700).stationName);
        }
    }

    @Test public void inFlightReadCannotBlockTextOrSnapshotDelivery() throws Exception {
        checkInFlightRead(reader);
    }

    @Test public void zeDeliversTextAndSnapshotsDuringARead() throws Exception {
        RadioApiFactory.Detection ze = new RadioApiFactory.Detection(RadioBackendProfile.HCN_ZE_31, "",
                RadioBackendProfile.ZE_20260317_APK_SHA256, "");
        checkInFlightRead(new RadioMetadataReader(ze.listenerMode()));
    }

    private void checkInFlightRead(RadioMetadataReader reader) throws Exception {
        reader.configurePlayer(player, Player.class, Info.class, null, null);
        Events events = (Events) reader.eventListener(Events.class);
        player.wait = true;
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Future<RadioMetadataReader.Metadata> first = workers.submit(() -> reader.read(95500));
            assertTrue(player.reading.await(2, TimeUnit.SECONDS));
            Future<?> callback = workers.submit(() -> {
                events.onEvent(38, "Test FM");
                events.onEvent(41, "Test title");
                events.onEvent(0, player.info);
            });
            callback.get(2, TimeUnit.SECONDS);
            assertEquals(1, player.reads);
            player.release.countDown();
            RadioMetadataReader.Metadata result = first.get(2, TimeUnit.SECONDS);
            assertEquals("Test FM", result.stationName);
            assertEquals("Test title", result.radioText);
        } finally {
            player.release.countDown();
            workers.shutdownNow();
        }
    }

    @Test public void inlineCallbackCannotReenterTheTuner() {
        player.inline = listen();
        assertEquals("Inline", reader.read(95500).stationName);
        assertEquals(1, player.reads);
    }

    @Test public void frequencyChangesInvalidateTextAndLateSnapshots() {
        Events events = listen();
        events.onEvent(38, "Unknown station");
        assertEquals("", reader.read(95500).stationName);
        events.onEvent(38, "Station A");
        events.onEvent(41, "Title A");
        assertEquals("Station A", reader.read(95500).stationName);
        player.info.mFreq = 101700;
        assertEquals("", reader.read(101700).radioText);
        Info old = new Info();
        old.mPSname = "Station A";
        events.onEvent(0, old);
        assertEquals("", reader.read(101700).stationName);
        events.onEvent(38, "Station B");
        assertEquals("Station B", reader.read(101700).stationName);
        events.onEvent(4, "0");
        assertEquals("", reader.read(101700).stationName);
    }
}
