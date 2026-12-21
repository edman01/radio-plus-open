package fi.radioplus.app;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public final class AtotoA5lTest {
    public interface Events {
        void onEvent(int kind, String data);
        void onEvent(int kind, Info data);
    }

    public static final class Info {
        public int mFreq = 98100;
        public String mPSname = "";
        public String mRTtype = "";
        public int mRDSstate = 4;
    }

    public static final class Player {
        final Info info = new Info();
        final AtomicInteger reads = new AtomicInteger();
        final CountDownLatch reading = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        boolean waitForCallback;

        public Info getRadioInfo() throws InterruptedException {
            reads.incrementAndGet();
            if (waitForCallback) {
                reading.countDown();
                release.await();
            }
            return info;
        }

        public void setOnEventListener(Events listener) {
            fail("A band change must not take over the screen's listener");
        }
    }

    private final Player player = new Player();
    private final RadioMetadataReader reader = new RadioMetadataReader(RadioMetadataReader.ListenerMode.ATOTO);

    private Events listen() {
        reader.configurePlayer(player, Player.class, Info.class, null, null);
        return (Events) reader.eventListener(Events.class);
    }

    @Test public void restrictToVerifiedAtotoFactoryPackage() {
        String hash = RadioBackendProfile.ATOTO_A5L_APK_SHA256;
        RadioBackendProfile legacy = RadioBackendProfile.HCN_LEGACY_25;
        assertTrue(new RadioApiFactory.Detection(legacy, "", hash, "").isAtotoA5L());
        assertFalse(new RadioApiFactory.Detection(legacy, "other", "", hash, "").isAtotoA5L());
        assertFalse(new RadioApiFactory.Detection(legacy, "", RadioBackendProfile.MT8163_APK_SHA256,
                "").isAtotoA5L());
        assertFalse(new RadioApiFactory.Detection(RadioBackendProfile.HCN_CURRENT_31,
                "", hash, "").isAtotoA5L());
    }

    @Test public void onlyTheVerifiedA5lAndLegacyEndpointUseTheAtotoAudioPath() {
        String apk = RadioBackendProfile.ATOTO_A5L_APK_SHA256;
        RadioBackendProfile legacy = RadioBackendProfile.HCN_LEGACY_25;
        LegacyHcnRadioApi endpoint = new LegacyHcnRadioApi(null);
        RadioApiFactory.Detection atoto = new RadioApiFactory.Detection(legacy, "", apk, "");
        assertTrue(RadioPlaybackService.usesAtotoFactoryAudio(endpoint, atoto));
        assertFalse(RadioPlaybackService.usesAtotoFactoryAudio(null, atoto));
        assertFalse(RadioPlaybackService.usesAtotoFactoryAudio(new ZeHcnRadioApi(null), atoto));
        assertFalse(RadioPlaybackService.usesAtotoFactoryAudio(endpoint, null));
        assertFalse(RadioPlaybackService.usesAtotoFactoryAudio(endpoint,
                new RadioApiFactory.Detection(legacy, "other", "", apk, "")));
        for (RadioBackendProfile profile : RadioBackendProfile.values()) {
            for (String hash : new String[]{apk, apk.substring(1), "", RadioBackendProfile.MT8163_APK_SHA256,
                    RadioBackendProfile.MT8163_20240912_APK_SHA256, RadioBackendProfile.MT8163_20250919_APK_SHA256,
                    RadioBackendProfile.V7_APK_SHA256, RadioBackendProfile.ZE_20260317_APK_SHA256}) {
                RadioApiFactory.Detection device = new RadioApiFactory.Detection(profile, "", hash, "");
                assertEquals(profile.name(), profile == legacy && apk.equals(hash),
                        RadioPlaybackService.usesAtotoFactoryAudio(endpoint, device));
            }
        }
    }

    @Test public void callbacksReturnWhileRadioInfoReadIsOutstanding() throws Exception {
        Events events = listen();
        player.waitForCallback = true;
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Future<RadioMetadataReader.Metadata> poll = threads.submit(() -> reader.read(98100));
            assertTrue(player.reading.await(2, TimeUnit.SECONDS));
            Future<?> callback = threads.submit(() -> {
                events.onEvent(38, "First FM");
                events.onEvent(41, "First title");
                events.onEvent(0, player.info);
                events.onEvent(7, "other event");
            });
            // A callback that takes the poller's lock or calls the player again
            // cannot finish until the fake firmware releases getRadioInfo().
            callback.get(2, TimeUnit.SECONDS);
            assertEquals(1, player.reads.get());
            player.release.countDown();
            assertEquals("First FM", poll.get(2, TimeUnit.SECONDS).stationName);
        } finally {
            player.release.countDown();
            threads.shutdownNow();
        }
    }

    @Test public void textAndSnapshotFollowTheStationWithoutAnotherTunerRead() {
        Events events = listen();
        events.onEvent(38, "Before first frequency");
        assertEquals("", reader.read(98100).stationName);
        events.onEvent(38, "First FM");
        events.onEvent(41, "First title");
        events.onEvent(7, "unrelated");
        assertEquals(1, player.reads.get());
        RadioMetadataReader.Metadata first = reader.read(98100);
        assertEquals("First FM", first.stationName);
        assertEquals("First title", first.radioText);
        player.info.mFreq = 100100;
        RadioMetadataReader.Metadata second = reader.read(100100);
        assertEquals("", second.stationName);
        assertEquals("", second.radioText);
        Info next = new Info();
        next.mFreq = 100100;
        next.mPSname = "Second FM";
        events.onEvent(0, next);
        assertEquals("Second FM", reader.read(100100).stationName);
        events.onEvent(4, "0");
        assertEquals("", reader.read(100100).stationName);
    }

    @Test public void tuningHelperDoesNotReplaceTheMetadataListener() {
        RadioMetadataReader tuning = new RadioMetadataReader(RadioMetadataReader.ListenerMode.TUNING_ONLY);
        tuning.configurePlayer(player, Player.class, Info.class, null, Events.class);
        assertEquals(98100, tuning.read().frequency);
        assertEquals(0, tuning.featureMask() & 16);
    }
}
