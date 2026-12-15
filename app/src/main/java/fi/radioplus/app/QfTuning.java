package fi.radioplus.app;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** The QF status dial is in 10 kHz units. Its station command expects decimal MHz. */
final class QfTuning {
    private QfTuning() {}

    static boolean isDisplayable(int band, int khz) {
        return FrequencyRules.isFm(band) && khz >= FrequencyRules.FM_MIN
                && khz <= FrequencyRules.FM_MAX && khz % 50 == 0;
    }

    static int decode(int band, int dial, boolean searching) {
        if (searching || dial < FrequencyRules.FM_MIN / 10 || dial > FrequencyRules.FM_MAX / 10) return -1;
        return isDisplayable(band, dial * 10) ? dial * 10 : -1;
    }

    // The factory app keeps the active preset bank. Compare FM favorites by
    // frequency only, without modifying the saved bands or their order.
    static List<FavoriteStation> fmStations(List<FavoriteStation> stations) {
        List<FavoriteStation> fm = new ArrayList<>();
        HashSet<Integer> seen = new HashSet<>();
        for (FavoriteStation item : stations) {
            if (FrequencyRules.isFm(item.band) && FrequencyRules.isValid(item.band, item.frequency)
                    && seen.add(item.frequency)) {
                fm.add(new FavoriteStation(0, item.frequency, item.name, item.logo));
            }
        }
        return fm;
    }

    // Keep the original key, user name and logo when resolving a confirmed dial.
    static FavoriteStation atFrequency(List<FavoriteStation> stations, int khz) {
        for (FavoriteStation item : stations) {
            if (item.frequency == khz && item.isFm()) return item;
        }
        return null;
    }

    static String displayedKey(List<FavoriteStation> stations, int khz) {
        FavoriteStation match = atFrequency(stations, khz);
        return match == null ? "0:" + khz : match.key();
    }

    static String encode(int band, int khz) {
        if (!FrequencyRules.isFm(band) || !FrequencyRules.isValid(band, khz)) return null;
        return (khz / 1000) + "." + (khz / 100 % 10);
    }
}
