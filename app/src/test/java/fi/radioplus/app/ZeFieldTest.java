package fi.radioplus.app;

import com.hcn.autoradio.IRadioServiceAPI;
import java.lang.reflect.Proxy;
import org.junit.Test;
import static org.junit.Assert.*;

/** Replays timing and metadata combinations a ZE owner can encounter. */
public final class ZeFieldTest {
    public interface Events {
        void onEvent(int kind, String data);
        void onEvent(int kind, Info data);
    }

    public static final class Info {
        public int mFreq;
        public String mPSname = "";
    }

    public static final class Player {
        Info info;
        public Info getRadioInfo() { return info; }
    }

    private final Player player = new Player();
    private final RadioMetadataReader reader = reader(RadioMetadataReader.ListenerMode.JUNSUN_ZE, Info.class);

    private RadioMetadataReader reader(RadioMetadataReader.ListenerMode mode, Class<?> info) {
        RadioMetadataReader result = new RadioMetadataReader(mode);
        result.configurePlayer(player, Player.class, info, null, null);
        return result;
    }

    @Test public void zeSkipsTheHcnNameSweep() {
        IRadioServiceAPI stock = (IRadioServiceAPI) Proxy.newProxyInstance(
                IRadioServiceAPI.class.getClassLoader(), new Class<?>[]{IRadioServiceAPI.class},
                (proxy, method, args) -> { throw new AssertionError(method.getName()); });
        assertFalse(RadioApiFactory.Detection.isUis8581(stock, null));
        assertTrue(RadioApiFactory.Detection.isUis8581(new ZeHcnRadioApi(stock), null));
        assertTrue(RadioServiceClient.canTuneForStationNames(stock));
        assertFalse(RadioServiceClient.canTuneForStationNames(new ZeHcnRadioApi(stock)));
        assertFalse(RadioServiceClient.canTuneForStationNames(null));
    }

    @Test public void stringOnlyEventsNeedALiveFmFrequencyAndNeverCrossATune() {
        Events events = (Events) reader.eventListener(Events.class);
        events.onEvent(38, "Before binding");
        assertNull(reader.read(98000));
        events.onEvent(38, "Ze FM");
        assertEquals("Ze FM", reader.read(98000).stationName);
        assertNull(reader.read(98100));
        events.onEvent(38, "Next FM");
        assertEquals("Next FM", reader.read(98100).stationName);
        events.onEvent(4, "0");
        assertNull(reader.read(98100));
        assertNull(reader.read(999));
        events.onEvent(38, "Not FM");
        assertNull(reader.read(999));
    }

    @Test public void missingFrequencyFieldOnlyEnablesTheZeEventPath() {
        for (RadioMetadataReader.ListenerMode mode : RadioMetadataReader.ListenerMode.values()) {
            RadioMetadataReader other = reader(mode, null);
            Events events = (Events) other.eventListener(Events.class);
            assertNull(other.read(95500));
            if (mode.usesCachedEvents()) events.onEvent(38, "Test");
            if (mode == RadioMetadataReader.ListenerMode.JUNSUN_ZE)
                assertEquals("Test", other.read(95500).stationName);
            else assertNull(other.read(95500));
        }
    }

    @Test public void mismatchedPositiveSnapshotBlocksEventFallbackAndClearsAmbiguousData() {
        player.info = new Info();
        Events events = (Events) reader.eventListener(Events.class);
        assertNull(reader.read(98100));
        events.onEvent(38, "Test");
        assertEquals("Test", reader.read(98100).stationName);
        player.info.mFreq = 98200;
        player.info.mPSname = "Wrong";
        assertNull(reader.read(98100));
        events.onEvent(38, "Late");
        player.info = null;
        assertNull(reader.read(98100));
    }

    @Test public void sweepingDropsOldAndTransientEventsIncludingReturnToSameStation() {
        Events events = (Events) reader.eventListener(Events.class);
        assertNull(reader.read(98300));
        events.onEvent(38, "First");
        assertEquals("First", reader.read(98300).stationName);
        reader.discardUisSample();
        Info transientInfo = new Info();
        transientInfo.mFreq = 98300;
        transientInfo.mPSname = "Sweeping";
        events.onEvent(38, transientInfo);
        events.onEvent(38, "Transient");
        assertNull(reader.read(98300));
        events.onEvent(38, "Final");
        assertEquals("Final", reader.read(98300).stationName);
    }

    @Test public void conflictingCallbackRequiresAnotherLivePollOnBothUisReaders() {
        for (RadioMetadataReader.ListenerMode mode : new RadioMetadataReader.ListenerMode[]{
                RadioMetadataReader.ListenerMode.JUNSUN_ZE, RadioMetadataReader.ListenerMode.UIS8581_LEGACY}) {
            RadioMetadataReader current = reader(mode, Info.class);
            Events events = (Events) current.eventListener(Events.class);
            player.info = new Info();
            player.info.mFreq = 98300;
            assertEquals("", current.read(98300).stationName);
            Info callback = new Info();
            callback.mFreq = 98400;
            callback.mPSname = "Wrong";
            events.onEvent(38, callback);
            events.onEvent(38, "Also wrong");
            player.info.mFreq = 98400;
            assertEquals("", current.read(98400).stationName);
            callback.mPSname = "Live";
            events.onEvent(38, callback);
            assertEquals("Live", current.read(98400).stationName);
            current.discardUisSample();
            events.onEvent(38, callback);
            events.onEvent(38, "Sweeping");
            assertEquals("", current.read(98400).stationName);
            events.onEvent(38, "Final");
            assertEquals("Final", current.read(98400).stationName);
        }
    }

    @Test public void legacyRequiresAMatchingLiveSnapshotForStringEvents() {
        RadioMetadataReader legacy = reader(RadioMetadataReader.ListenerMode.UIS8581_LEGACY, Info.class);
        Events events = (Events) legacy.eventListener(Events.class);
        assertNull(legacy.read(98300));
        events.onEvent(38, "Missing");
        player.info = new Info();
        assertNull(legacy.read(98300));
        events.onEvent(38, "Zero");
        player.info.mFreq = 98400;
        assertNull(legacy.read(98300));
        events.onEvent(38, "Conflict");
        player.info.mFreq = 98300;
        assertEquals("", legacy.read(98300).stationName);
        events.onEvent(38, "Confirmed");
        assertEquals("Confirmed", legacy.read(98300).stationName);
        player.info = null;
        assertNull(legacy.read(98300));
        player.info = new Info();
        player.info.mFreq = 98300;
        assertEquals("", legacy.read(98300).stationName);
    }

    @Test public void firstReadAfterPhysicalDownCanAlreadyBeTwoPresetsBehindOnZe() {
        HcnWheelHistory history = new HcnWheelHistory();
        history.record(0, 98300, 1000, false);
        history.pinBeforeDown(1200, 1205);
        assertNull(history.originForTuner(1200, 1250, 0, 98100));
        assertEquals(98300, history.originForZeTuner(1200, 1250, 0, 98100).frequency);
        assertEquals(98300, history.originForZeTuner(1200, 1250, 0, 98400).frequency);
        assertNull(history.originForZeTuner(1200, 1250, 3, 999));
        assertNull(history.originForZeTuner(1200, 2900, 0, 98100));
        assertNull(history.originForZeTuner(0, 1250, 0, 98100));
        history.record(3, 999, 1210, false);
        assertNull(history.originForZeTuner(1200, 1250, 3, 999));
        assertNull(history.originForZeTuner(1200, 2900, 0, 98100));
    }

    @Test public void noGuessWithoutFreshDownOrAfterAStaleSample() {
        HcnWheelHistory history = new HcnWheelHistory();
        history.record(0, 98300, 1000, false);
        assertNull(history.originForZeTuner(1300, 1450, 0, 98100));
        history.pinBeforeDown(2900, 2900);
        assertNull(history.originForZeTuner(2900, 3000, 0, 98100));
        history.record(0, 98100, 2910, false);
        assertNull(history.originForZeTuner(2900, 3000, 0, 98100));
    }

    @Test public void recentObservationKeepsAnOlderConfirmedWheelSelectionFresh() {
        HcnWheelHistory history = new HcnWheelHistory();
        history.confirmWheel(0, 98300, 1000);
        history.record(0, 98300, 2800, false);
        history.record(0, 98400, 2990, false);
        history.pinBeforeDown(3000, 3000);
        assertEquals(98300, history.originForZeTuner(3000, 3020, 0, 98400).frequency);
    }

    @Test public void recentlyCompletedQueuedKeySurvivesADelayedCommand() {
        HcnWheelHistory history = new HcnWheelHistory();
        history.record(0, 98300, 1000, false);
        history.pinBeforeDown(1200, 1200);
        history.confirmWheel(0, 98400, 2900);
        assertEquals(98400, history.originForZeTuner(1200, 2910, 0, 98100).frequency);
        assertNull(history.originForZeTuner(1200, 4600, 0, 98100));
    }

    @Test public void twoSeparatePressesAdvanceFromConfirmedSelection() {
        HcnWheelHistory history = new HcnWheelHistory();
        history.record(0, 98300, 1000, false);
        history.pinBeforeDown(1200, 1200);
        history.record(0, 98100, 1210, false);
        history.pinBeforeDown(1300, 1300);
        assertEquals(98300, history.originForZeTuner(1200, 1350, 0, 98100).frequency);
        history.confirmWheel(0, 98400, 1400);
        assertEquals(98400, history.originForZeTuner(1300, 1410, 0, 98400).frequency);
    }
}
