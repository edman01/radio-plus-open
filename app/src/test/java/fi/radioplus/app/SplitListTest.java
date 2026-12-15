package fi.radioplus.app;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class SplitListTest {
    private final SplitList list = new SplitList();
    private final List<FavoriteStation> stations = new ArrayList<>();

    public SplitListTest() {
        for (int i = 0; i < 13; i++) stations.add(new FavoriteStation(0, 90000 + i * 100, "Station " + i));
    }

    private int show(int i) {
        String key = stations.get(i).key();
        return list.update(stations, true, "", key, key);
    }

    @Test public void metadataAndReorderingDoNotPullTheListBackToPlayback() {
        assertEquals(1, show(1));
        assertEquals(-1, show(1));
        assertTrue(list.playing(stations.get(1)));
        StationOrder.move(stations, 1, 10);
        assertEquals(-1, show(10));
        assertEquals(12, show(12));
        assertTrue(list.playing(stations.get(12)));
    }

    @Test public void switchingListsLocatesThePlayingStationInTheNewOrder() {
        assertEquals(12, show(12));
        String key = stations.get(12).key();
        Collections.reverse(stations);
        assertEquals(0, list.update(stations, false, "", key, key));
        assertTrue(list.playing(stations.get(0)));
        assertEquals(0, list.update(stations.subList(1, 5), true, "", key, key));
        assertEquals(-1, list.update(Collections.emptyList(), false, "", key, key));
    }

    @Test public void pauseClearsTheHighlightAndKeepsTheScrollPosition() {
        show(8);
        FavoriteStation tuned = stations.get(8);
        assertEquals(-1, list.update(stations, true, "", "", tuned.key()));
        assertFalse(list.playing(tuned));
        assertEquals(8, show(8));
        assertTrue(list.playing(tuned));
    }

    @Test public void editorFollowsThePickedStationUntilClosed() {
        show(1);
        String picked = stations.get(7).key(), active = stations.get(1).key();
        assertEquals(7, list.update(stations, true, picked, active, active));
        assertTrue(list.editing());
        StationOrder.move(stations, 7, 12);
        assertEquals(12, list.update(stations, true, picked, active, active));
        assertTrue(list.picked(stations.get(12)));
        assertEquals(-1, list.update(stations, true, "", active, active));
        assertFalse(list.editing());
    }

    @Test public void dragPreviewMatchesEveryDropIncludingBothEdgesWithoutMutatingSource() {
        for (int from = 0; from < stations.size(); from++) {
            SplitList.Drag drag = new SplitList.Drag(from);
            for (int to = 0; to < stations.size(); to++) {
                drag.to = to;
                List<FavoriteStation> saved = new ArrayList<>(stations);
                StationOrder.move(saved, from, to);
                for (int slot = 0; slot < stations.size(); slot++) {
                    assertSame(saved.get(slot), stations.get(drag.sourceAt(slot)));
                }
            }
        }
        assertEquals(90000, stations.get(0).frequency);
    }

    @Test public void edgeScrollIsProportionalAndStopsInTheMiddle() {
        assertEquals(-4f, SplitList.Drag.rowsPerSecond(-12, 600, 100), 0);
        assertEquals(-2f, SplitList.Drag.rowsPerSecond(32.5f, 600, 100), .001);
        assertEquals(0f, SplitList.Drag.rowsPerSecond(320, 600, 100), 0);
        assertEquals(2f, SplitList.Drag.rowsPerSecond(567.5f, 600, 100), .001);
        assertEquals(4f, SplitList.Drag.rowsPerSecond(600, 600, 100), 0);
    }

    @Test public void columnUnitDescribesOnlyRowsWithASeparateNumber() {
        List<FavoriteStation> mixed = new ArrayList<>();
        assertEquals("", SplitList.columnUnit(mixed));
        mixed.add(new FavoriteStation(0, 88700, ""));
        mixed.add(new FavoriteStation(1, 95000, "95.0 MHz"));
        assertEquals("", SplitList.columnUnit(mixed));
        mixed.add(new FavoriteStation(3, 999, "News"));
        assertEquals("kHz", SplitList.columnUnit(mixed));
        mixed.add(stations.get(0));
        assertEquals("MHz / kHz", SplitList.columnUnit(mixed));
        assertEquals("MHz", SplitList.columnUnit(stations));
    }

    @Test public void dialNumbersRetainFmPrecisionAndAmUnitsStayOutOfRows() {
        assertEquals("88,7", SplitList.frequency(new FavoriteStation(0, 88700, ""), ','));
        assertEquals("88.75", SplitList.frequency(new FavoriteStation(0, 88750, ""), '.'));
        assertEquals("999", SplitList.frequency(new FavoriteStation(3, 999, ""), ','));
    }
}
