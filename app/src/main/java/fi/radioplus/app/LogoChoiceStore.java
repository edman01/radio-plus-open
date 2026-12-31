package fi.radioplus.app;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Remembers which repository logo the user chose for a station.
 *
 * <p>If the station has a custom logo, a remembered address is always the source of
 * that logo. Importing or removing a logo by hand therefore has to forget it.</p>
 */
final class LogoChoiceStore {
    /** Followed by the station name, because another name can have better matches. */
    private static final String SKIPPED = "skipped:";

    private final SharedPreferences preferences;

    LogoChoiceStore(Context context) {
        preferences = context.getSharedPreferences("radio_plus_logo_choices", Context.MODE_PRIVATE);
    }

    /** Null when no repository logo was chosen. */
    String url(FavoriteStation station) {
        String value = preferences.getString(station.key(), null);
        return value == null || value.startsWith(SKIPPED) ? null : value;
    }

    boolean skipped(FavoriteStation station) {
        return (SKIPPED + station.name).equals(preferences.getString(station.key(), null));
    }

    void choose(FavoriteStation station, String url) {
        preferences.edit().putString(station.key(), url).apply();
    }

    void skip(FavoriteStation station) {
        preferences.edit().putString(station.key(), SKIPPED + station.name).apply();
    }

    void forget(FavoriteStation station) {
        preferences.edit().remove(station.key()).apply();
    }
}
