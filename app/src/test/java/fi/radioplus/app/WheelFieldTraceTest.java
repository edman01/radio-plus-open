package fi.radioplus.app;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Test;
import static org.junit.Assert.*;

public class WheelFieldTraceTest {
    @Test public void captureIsOptInBoundedFreezesAtDeadlineAndReplacesOldRun() {
        AtomicLong clock = new AtomicLong(1000);
        WheelFieldTrace t = new WheelFieldTrace(clock::get);
        t.line("before");
        assertEquals("", t.report());
        t.begin(900);
        for (int i=0; i<WheelFieldTrace.LIMIT+3; i++) t.line("technical=" + i);
        clock.addAndGet(59999);
        t.input(WheelFieldTrace.Input.WINDOW, 87, 0, 0, 1000);
        clock.incrementAndGet();
        t.line("too-late");
        String s = t.report();
        assertTrue(s, s.contains("state=expired input_path_events=1 dropped=4"));
        assertTrue(s.contains("stroke=100"));
        assertFalse(s.contains("too-late"));
        t.begin(10000);
        t.stop();
        t.line("after-stop");
        assertTrue(t.report().contains("state=stopped input_path_events=0 dropped=0"));
        assertFalse(t.report().contains("after-stop"));
        assertFalse(t.report().contains("technical="));
    }

    @Test public void slotsDiscloseNoStationTextAndUnrelatedKeysAreExcluded() {
        WheelFieldTrace t = new WheelFieldTrace(() -> 0L);
        t.begin(30000);
        t.input(WheelFieldTrace.Input.WINDOW, 46, 0, 0, 30005);
        t.input(WheelFieldTrace.Input.ACCESSIBILITY, 40, 1, 0, 30005);
        assertTrue(t.report().contains("observed no Next/Previous"));
        assertFalse(t.report().contains("input=WINDOW"));
        FavoriteStation a = new FavoriteStation(0, 98100, "private name");
        FavoriteStation b = new FavoriteStation(0, 100500, "other name");
        assertEquals(2, WheelFieldTrace.slot(Arrays.asList(a,b),0,100500));
        assertEquals(0, WheelFieldTrace.slot(Arrays.asList(a,b),1,100500));
        assertFalse(t.report().contains("private name"));
    }
}
