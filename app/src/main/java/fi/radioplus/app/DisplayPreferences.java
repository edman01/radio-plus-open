package fi.radioplus.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;

import java.text.NumberFormat;

/** Display choices are local to the radio UI and never change Android settings. */
final class DisplayPreferences {
    private static final String FULL_SCREEN = "full_screen";
    private static final String TEXT_SIZE = "text_size_percent";
    private static final int[] SIZES = {80, 85, 90, 95, 100, 105, 110, 115, 120};
    private static final int[] ICON_SIZES = {80, 85, 90, 95, 100, 105, 110};

    private DisplayPreferences() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("radio_plus_ui", Context.MODE_PRIVATE);
    }

    // An upgrade from a version without a theme picker keeps the original layout.
    static boolean theme2(Context context) {
        return "theme2".equals(prefs(context).getString("theme", "classic"));
    }

    static void setThemeTwo(Context context, boolean enabled) {
        prefs(context).edit().putString("theme", enabled ? "theme2" : "classic").apply();
    }

    static String themeName(Context context, boolean enabled) {
        return enabled ? context.getString(R.string.theme_two) : "Classic";
    }

    private static String key(Context context, String option) {
        return (theme2(context) ? "theme2." : "classic.") + option;
    }

    private static int selected(Context context, String name, int[] choices, int fallback) {
        int percent = prefs(context).getInt(key(context, name), fallback);
        int index = java.util.Arrays.binarySearch(choices, percent);
        return index >= 0 ? index : java.util.Arrays.binarySearch(choices, 100);
    }

    static int selectedSize(Context context) {
        // Keep the user's pre-theme text size until each theme is explicitly adjusted.
        return selected(context, TEXT_SIZE, SIZES, prefs(context).getInt(TEXT_SIZE, 100));
    }

    static int selectedIconSize(Context context) {
        return selected(context, "station_size", ICON_SIZES, 100);
    }

    static float scale(Context context) {
        return SIZES[selectedSize(context)] / 100f;
    }

    static float iconScale(Context context) {
        return ICON_SIZES[selectedIconSize(context)] / 100f;
    }

    static String[] sizeLabels(Context context) {
        return percentages(context, SIZES);
    }

    static String[] iconLabels(Context context) {
        return percentages(context, ICON_SIZES);
    }

    private static String[] percentages(Context context, int[] choices) {
        NumberFormat format = NumberFormat.getPercentInstance(
                context.getResources().getConfiguration().getLocales().get(0));
        String[] result = new String[choices.length];
        for (int i = 0; i < result.length; i++) result[i] = format.format(choices[i] / 100d);
        return result;
    }

    static void setSize(Context context, int index) {
        prefs(context).edit().putInt(key(context, TEXT_SIZE), SIZES[index]).apply();
    }

    static void setIconSize(Context context, int index) {
        prefs(context).edit().putInt(key(context, "station_size"), ICON_SIZES[index]).apply();
    }

    enum Tone {
        BACKGROUND("background", R.string.settings_background_color, R.id.settings_background_color),
        ACCENT("accent", R.string.settings_accent_color, R.id.settings_accent_color),
        FRAME("frame", R.string.settings_playing_frame, R.id.settings_playing_frame),
        METADATA("metadata", R.string.settings_metadata_color, R.id.settings_metadata_color),
        SETTINGS("settings_accent", R.string.settings_menu_accent, R.id.settings_menu_accent);

        final String key;
        final int title, id;
        Tone(String key, int title, int id) {
            this.key = key;
            this.title = title;
            this.id = id;
        }
    }

    private static String colorKey(Context context, Tone tone) {
        return tone == Tone.SETTINGS ? tone.key : key(context, tone.key);
    }

    // Zero is the built-in palette. Even pure black is stored as opaque ARGB.
    static int color(Context context, Tone tone) {
        return prefs(context).getInt(colorKey(context, tone), 0);
    }

    static void setColor(Context context, Tone tone, int color) {
        String key = colorKey(context, tone);
        SharedPreferences.Editor edit = prefs(context).edit();
        if (color == 0) edit.remove(key);
        else edit.putInt(key, color | 0xff000000);
        edit.apply();
    }

    static int arrows(Context context) {
        int value = prefs(context).getInt(key(context,"arrows"), 0);
        return value >= 0 && value < StationArrows.COUNT ? value : 0;
    }

    static void setArrows(Context context, int index) {
        prefs(context).edit().putInt(key(context,"arrows"), index).apply();
    }

    static boolean showFrequency(Context context) {
        return prefs(context).getBoolean(key(context,"frequency"), theme2(context));
    }

    static void setFrequency(Context context, boolean show) {
        prefs(context).edit().putBoolean(key(context,"frequency"), show).apply();
    }

    static void resetCurrentTheme(Context context) {
        SharedPreferences.Editor edit = prefs(context).edit();
        for (Tone tone : Tone.values()) {
            if (tone != Tone.SETTINGS) edit.remove(colorKey(context, tone));
        }
        // Override the legacy shared size for this theme only. The other theme can still use it.
        edit.putInt(key(context, TEXT_SIZE), 100)
                .remove(key(context, "station_size"))
                .remove(key(context, "arrows"))
                .remove(key(context, "frequency"))
                .apply();
    }

    static Context withTextSize(Context base) {
        float factor = scale(base);
        if (factor == 1f) return base;
        // Always start from the activity's unmodified system scale, including after recreation.
        Configuration override = new Configuration();
        override.fontScale = base.getResources().getConfiguration().fontScale * factor;
        return base.createConfigurationContext(override);
    }

    static boolean fullScreen(Context context) {
        return prefs(context).getBoolean(FULL_SCREEN, false);
    }

    static void setFullScreen(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(FULL_SCREEN, enabled).apply();
    }

    static void applyBars(Window window, boolean hide) {
        if (window == null) return;
        View decor = window.getDecorView();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = decor.getWindowInsetsController();
            if (controller == null) return; // Re-applied once the window gains focus.
            if (hide) {
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_DEFAULT);
                }
                controller.show(WindowInsets.Type.systemBars());
            }
            controller.setSystemBarsAppearance(0,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        } else {
            decor.setSystemUiVisibility(hide
                    ? View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    : View.SYSTEM_UI_FLAG_VISIBLE);
        }
    }
}
