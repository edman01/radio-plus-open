package fi.radioplus.app;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;
import static fi.radioplus.app.FmSeekScan.Step.*;
import static org.junit.Assert.*;

public class FmSeekScanTest {
    @Test public void crossesBandEdgeAndIncludesOriginOnlyAfterSeek() {
        for (int band = 0; band < 3; band++) {
            FmSeekScan scan = new FmSeekScan(band, 98_100, () -> true);
            assertEquals(MORE, scan.accept(98_150));
            assertEquals(MORE, scan.accept(108_000));
            assertEquals(MORE, scan.accept(87_500));
            assertEquals(COMPLETE, scan.accept(98_100));
            assertFalse(scan.getAsBoolean());
            assertEquals(3, scan.count());
            assertArrayEquals(new int[]{87_500,98_100,108_000}, scan.additions(Collections.emptyList(), false));
        }
    }

    @Test public void gapAtStartAndNoHigherStationStillComplete() {
        FmSeekScan scan = new FmSeekScan(2, 107_900, () -> true);
        assertEquals(MORE, scan.accept(90_700));
        assertEquals(MORE, scan.accept(99_900));
        assertEquals(COMPLETE, scan.accept(90_700));
        assertEquals(2, scan.count());
        assertArrayEquals(new int[]{90_700,99_900}, scan.additions(Collections.emptyList(), false));
    }

    @Test public void qfDoesNotDuplicateAnotherBankOrReplaceExistingData() {
        FmSeekScan scan = new FmSeekScan(0, 98_100, () -> true);
        assertEquals(MORE, scan.accept(101_500));
        assertEquals(MORE, scan.accept(91_300));
        assertEquals(COMPLETE, scan.accept(101_500));
        FavoriteStation fm2 = new FavoriteStation(1, 101_500, "Name", "custom.png");
        assertArrayEquals(new int[]{91_300}, scan.additions(Arrays.asList(fm2), true));
        assertArrayEquals(new int[]{91_300,101_500}, scan.additions(Arrays.asList(fm2), false));
        assertEquals("custom.png", fm2.logo);
    }

    @Test public void partialUnchangedInvalidOrInterruptedResultsCannotBeCommitted() {
        for (int invalid : new int[]{0, -1, 99_900, 108_050, 87_450, 99_970, Integer.MAX_VALUE}) {
            FmSeekScan scan = new FmSeekScan(1, 98_100, () -> true);
            assertEquals(MORE, scan.accept(99_900));
            assertEquals(0, scan.additions(Collections.emptyList(), true).length);
            assertEquals(ABORT, scan.accept(invalid));
            assertEquals(0, scan.additions(Collections.emptyList(), false).length);
        }
        AtomicBoolean valid = new AtomicBoolean(true);
        FmSeekScan scan = new FmSeekScan(0, 98_100, valid::get);
        scan.accept(99_900);
        valid.set(false);
        assertEquals(ABORT, scan.accept(98_100));
        assertEquals(0, scan.additions(Collections.emptyList(), false).length);
        assertFalse(FmSeekScan.valid(3, 999));
        assertFalse(FmSeekScan.valid(3, 98_100));
        scan = new FmSeekScan(0, 98_100, () -> true);
        scan.cancel();
        assertEquals(ABORT, scan.accept(99_900));
    }

    @Test public void everyStartingPointFinishesInOnePassPlusOneConfirmation() {
        int[] stations = {87_500,90_700,98_100,103_900,108_000};
        for (int from = 87_500; from <= 108_000; from += 50) {
            FmSeekScan scan = new FmSeekScan(0, from, () -> true);
            for (int i = 0; i <= stations.length && scan.getAsBoolean(); i++) {
                int next = stations[0];
                for (int khz : stations) if (khz > scan.from()) { next = khz; break; }
                scan.accept(next);
            }
            assertArrayEquals(stations, scan.additions(Collections.emptyList(), true));
        }
    }
}
