package fi.radioplus.app;

import android.content.Context;

/** Controls only the second line of the station display. */
final class RadioTextPreferences {
    private static final String PREFERENCES = "radio_plus_ui";
    private static final String KEY = "show_radio_text";

    private RadioTextPreferences() {}

    // Keep Classic and Simple on their existing shared setting.
    private static boolean split(Context context) {
        return DisplayPreferences.theme(context) == DisplayPreferences.Theme.SPLIT;
    }

    static boolean isEnabled(Context context) {
        boolean split = split(context);
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .getBoolean(split ? "split." + KEY : KEY, !split);
    }

    static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .edit().putBoolean(split(context) ? "split." + KEY : KEY, enabled).apply();
    }
}
