package fi.radioplus.app;

import org.junit.Test;
import static org.junit.Assert.*;

public final class SyuFmReadbackRulesTest {
    @Test public void onlySyuReadbackAcceptsTheIntermediateFmChannels() {
        for (int band = 0; band < 3; band++) {
            for (int khz = 87_450; khz <= 108_050; khz += 10) {
                boolean inRange = khz >= 87_500 && khz <= 108_000;
                assertEquals(inRange && khz % 50 == 0, FrequencyRules.isValidReadback(band, khz, true));
                assertEquals(inRange && khz % 100 == 0, FrequencyRules.isValidReadback(band, khz, false));
                assertEquals(inRange && khz % 100 == 0, FrequencyRules.isValid(band, khz));
            }
        }
        assertTrue(FrequencyRules.isValidReadback(3, 999, true));
        assertFalse(FrequencyRules.isValidReadback(3, 1_000, true));
        assertFalse(FrequencyRules.isValidReadback(-1, 98_150, true));
        assertFalse(FrequencyRules.isValidReadback(4, 98_150, true));
    }

    @Test public void halfStepKeepsBothDecimalsButIsNotAPreset() {
        assertEquals("98.15 MHz", new FavoriteStation(1, 98_150, "").frequencyLabel());
        assertArrayEquals(new int[]{98_100, 98_200},
                RadioServiceClient.sanitizePresets(1, new int[]{98_100, 98_150, 98_200}));
    }
}
