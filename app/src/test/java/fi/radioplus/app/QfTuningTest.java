package fi.radioplus.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public final class QfTuningTest {
    @Test
    public void everyFmCommandSurvivesTheStockFloatConversion() {
        for (int band = 0; band <= 2; band++) {
            for (int khz = 87_500; khz <= 108_000; khz += 100) {
                String mhz = QfTuning.encode(band, khz);
                assertNotNull(mhz);
                assertTrue(mhz, mhz.matches("[0-9]+(\\.[0-9]+)?"));
                // The receiver truncates the scaled float instead of rounding it.
                int dial = (int) (Float.parseFloat(mhz) * 100f);
                assertEquals(khz / 10, dial);
                assertEquals(khz, QfTuning.decode(band, dial, false));
            }
        }
    }

    @Test
    public void acceptsHalfStepsForDisplayButOnlySendsHundredKilohertzSteps() {
        for (int band = 0; band <= 2; band++) {
            for (int dial = 8_755; dial < 10_800; dial += 10) {
                assertEquals(dial * 10, QfTuning.decode(band, dial, false));
                assertNull(QfTuning.encode(band, dial * 10));
            }
        }
    }

    @Test
    public void ignoresIntermediateFrequenciesWhileSearching() {
        assertEquals(-1, QfTuning.decode(0, 9_950, true));
        assertEquals(-1, QfTuning.decode(2, 9_955, true));
        assertEquals(99_500, QfTuning.decode(0, 9_950, false));
    }

    @Test
    public void rejectsAmAndUnknownBandsEvenWithPlausibleFmFrequencies() {
        for (int band : new int[]{Integer.MIN_VALUE, -1, 3, 4, Integer.MAX_VALUE}) {
            assertEquals(-1, QfTuning.decode(band, 9_950, false));
            assertNull(QfTuning.encode(band, 99_500));
        }
        assertEquals(-1, QfTuning.decode(3, 999, false));
        assertNull(QfTuning.encode(3, 999));
    }

    @Test
    public void rejectsOffGridOutOfRangeAndOverflowingFrequencies() {
        // Multiplying this forged dial by ten as an int would wrap to 99,500 kHz.
        int wrappingDial = Integer.MIN_VALUE + 9_950;
        for (int dial : new int[]{Integer.MIN_VALUE, wrappingDial, -1, 0, 8_745, 8_751,
                9_949, 10_799, 10_805, 99_500, Integer.MAX_VALUE}) {
            assertEquals(-1, QfTuning.decode(0, dial, false));
        }
        for (int khz : new int[]{Integer.MIN_VALUE, -1, 0, 9_950, 87_400, 87_501,
                99_499, 107_999, 108_100, Integer.MAX_VALUE}) {
            assertNull(QfTuning.encode(0, khz));
        }
    }

    @Test
    public void resolvesSavedFmBanksByFrequencyAndKeepsKeysNamesAndLogos() {
        FavoriteStation fm2 = new FavoriteStation(1, 98_500, "Local name", "custom.png");
        FavoriteStation fm3 = new FavoriteStation(2, 98_500, "Favorite");
        List<FavoriteStation> catalog = java.util.Arrays.asList(
                new FavoriteStation(3, 98_500, "Invalid AM"), fm2, fm3);
        List<FavoriteStation> favorites = java.util.Collections.singletonList(fm3);
        org.junit.Assert.assertSame(fm2, QfTuning.atFrequency(catalog, 98_500));
        assertEquals("1:98500", QfTuning.displayedKey(catalog, 98_500));
        assertEquals("2:98500", QfTuning.displayedKey(favorites, 98_500));
        assertEquals("0:99500", QfTuning.displayedKey(favorites, 99_500));
        assertNull(QfTuning.atFrequency(catalog, 99_500));
        assertEquals("custom.png", fm2.logo);
        assertEquals("Local name", fm2.name);
    }

    @Test
    public void skipsAmAndDuplicateBanksWithoutModifyingStationStorage() {
        java.util.List<FavoriteStation> saved = java.util.Arrays.asList(
                new FavoriteStation(2, 98_500, "First"),
                new FavoriteStation(3, 999, "AM"),
                new FavoriteStation(0, 98_500, "Duplicate"),
                new FavoriteStation(1, 100_100, "Next"));
        java.util.List<FavoriteStation> fm = QfTuning.fmStations(saved);
        assertEquals(2, fm.size());
        assertEquals("First", fm.get(0).name);
        assertEquals("Next", FavoriteNavigator.selectInStoredOrder(fm, 0, 98_500, true).name);
        assertEquals("First", FavoriteNavigator.selectInStoredOrder(fm, 0, 100_100, true).name);
        assertEquals(2, saved.get(0).band);
        assertEquals(4, saved.size());
    }

    @Test public void displayGridIsIndependentOfTuningAndStorage() {
        for (int band = 0; band <= 2; band++) {
            for (int khz = 87_499; khz <= 108_001; khz++) {
                assertEquals(khz % 50 == 0, QfTuning.isDisplayable(band, khz));
                assertEquals(khz % 100 == 0, FrequencyRules.isValid(band, khz));
            }
        }
        assertEquals("98.15 MHz", new FavoriteStation(1, 98_150, "FM").frequencyLabel());
        for (int band : new int[]{-1, 3, 4}) assertEquals(false, QfTuning.isDisplayable(band, 98_150));
        for (int khz : new int[]{Integer.MIN_VALUE, 87_450, 108_050, Integer.MAX_VALUE}) {
            assertEquals(false, QfTuning.isDisplayable(0, khz));
        }
    }
}
