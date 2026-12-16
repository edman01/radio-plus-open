package fi.radioplus.app;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static fi.radioplus.app.SupportTestLog.Event;
import static org.junit.Assert.*;

public final class StartupCheckTest {
    private final List<Event> events = new ArrayList<>();
    private final StartupCheck check = new StartupCheck(events::add);

    @Test public void responsiveMainThreadProducesOnlyTwoMarkers() {
        check.onMain(1);
        check.onDeadline(1);
        check.onMain(5);
        check.onDeadline(5);
        assertEquals(Arrays.asList(Event.UI_1S, Event.UI_5S), events);
    }

    @Test public void slowMainThreadCanStillRecover() {
        check.onDeadline(1);
        check.onMain(1);
        check.onDeadline(5);
        check.onMain(5);
        assertEquals(Arrays.asList(Event.UI_1S_LATE, Event.UI_1S, Event.UI_5S_LATE, Event.UI_5S), events);
    }

    @Test public void rotationCancelsOutstandingProbes() {
        check.onMain(1);
        check.close();
        check.onDeadline(5);
        check.onMain(5);
        assertEquals(Arrays.asList(Event.UI_1S), events);
    }

    @Test public void reportDistinguishesMissingReturnFromOldOrCompletedRead() {
        String first = "+1ms START a=145 b=28\n+4ms UI_CREATE a=0 b=0\n"
                + "+800ms HCN_INFO_BEGIN a=0 b=0\n+2500ms UI_1S_LATE a=0 b=0\n";
        String status = SupportTestLog.interpretation(first);
        assertTrue(status.contains("no recorded return"));
        assertTrue(status.contains("main-thread check ran late"));
        assertFalse(status.contains("Java exception was recorded"));
        assertFalse(SupportTestLog.interpretation(first + "+3300ms HCN_INFO_END a=0 b=0\n")
                .contains("no recorded return"));
        for (String reset : new String[]{" START ", " UI_CREATE "}) {
            String next = SupportTestLog.interpretation(first + "+1ms" + reset + "a=0 b=0\n");
            assertFalse(next.contains("no recorded return"));
            assertFalse(next.contains("main-thread check ran late"));
        }
    }
}
