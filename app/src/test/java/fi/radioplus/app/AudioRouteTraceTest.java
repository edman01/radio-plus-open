package fi.radioplus.app;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public final class AudioRouteTraceTest {
    private final List<String> lines = new ArrayList<>();
    private final AudioRouteTrace trace = new AudioRouteTrace(lines::add);

    @Test public void stablePlaybackIsQuietAndRepeatedRequestsKeepTheObservation() {
        trace.playback(true);
        for (int i = 0; i < 10_000; i++) {
            trace.playback(true);
            trace.observe(1500L * i, true, true, true, false);
        }
        assertEquals(2, lines.size());
        assertEquals("ROUTE source=radio mute=off", lines.get(1));
    }

    @Test public void muteAndSourceChangesUseIndependentObservationTimes() {
        trace.playback(true);
        trace.observe(0, true, true, true, false);
        trace.observe(120, true, true, true, true);
        trace.observe(155, true, false, true, true);
        trace.observe(765, true, true, true, true);
        trace.observe(990, true, true, true, false);
        assertEquals("ROUTE source=other mute=on", lines.get(3));
        assertEquals("ROUTE source=radio mute=on sourceSampleGapMs=610", lines.get(4));
        assertEquals("ROUTE source=radio mute=off muteSampleGapMs=870", lines.get(5));
    }

    @Test public void unknownMuteOrSourceIsNotProofOfAnInterruptionOrRecovery() {
        trace.playback(true);
        trace.observe(15, true, false, true, true);
        trace.observe(480, false, false, false, false);
        trace.observe(700, false, true, false, true);
        trace.observe(1700, true, true, true, false);
        assertEquals(4, lines.size());
        assertEquals("ROUTE source=unknown mute=unknown", lines.get(2));
        assertEquals("ROUTE source=radio mute=off", lines.get(3));
    }

    @Test public void repeatedServiceLossIsOneEventAndStaleSamplesAreIgnored() {
        trace.playback(true);
        trace.observe(10, true, true, true, true);
        trace.connection(40, false);
        trace.connection(70, false);
        trace.observe(230, true, false, true, false);
        trace.connection(300, true);
        trace.connection(350, true);
        trace.observe(360, true, true, true, false);
        assertEquals(5, lines.size());
        assertEquals("SERVICE_LOST", lines.get(2));
        assertEquals("SERVICE_RECONNECTED afterMs=260", lines.get(3));
        assertEquals("ROUTE source=radio mute=off", lines.get(4));
    }

    @Test public void intentionalPauseCannotCreateAGapAcrossSessions() {
        trace.observe(0, true, true, true, true);
        trace.playback(true);
        trace.observe(20, true, false, true, true);
        trace.playback(false);
        trace.connection(21, false);
        trace.observe(22, true, true, true, false);
        trace.playback(true);
        trace.connection(500, true);
        trace.observe(600, true, true, true, false);
        assertEquals(5, lines.size());
        assertEquals("PLAY_ENDED", lines.get(2));
        assertEquals("ROUTE source=radio mute=off", lines.get(4));
    }
}
