package fi.radioplus.app;

import android.content.Context;

/** Controls only the second line of the station display. */
final class RadioTextPreferences {
    private static final String PREFERENCES = "radio_plus_ui";
    private static final String KEY = "show_radio_text";

    private RadioTextPreferences() {}

    static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getBoolean(KEY, true);
    }

    static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY, enabled).apply();
    }
}
