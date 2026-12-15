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

    private DisplayPreferences() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("radio_plus_ui", Context.MODE_PRIVATE);
    }

    enum Theme {
        CLASSIC("classic", R.string.theme_classic, R.id.choose_classic),
        SIMPLE("theme2", R.string.theme_two, R.id.choose_simple),
        SPLIT("split", R.string.theme_split, R.id.choose_split);

        final String key;
        final int label, id;
        Theme(String key, int label, int id) {
            this.key = key;
            this.label = label;
            this.id = id;
        }
    }

    // Existing Classic and Simple installs keep their selection and all their keys.
    static Theme theme(Context context) {
        String key = prefs(context).getString("theme", Theme.CLASSIC.key);
        for (Theme theme : Theme.values()) if (theme.key.equals(key)) return theme;
        return Theme.CLASSIC;
    }

    static void setTheme(Context context, Theme theme) {
        prefs(context).edit().putString("theme", theme.key).apply();
    }

    private static String key(Context context, String option) {
        return theme(context).key + "." + option;
    }

    static final int ARROW_MIN = 70, ARROW_MAX = 130;

    private static int[] arrowSizes() {
        int[] values = new int[ARROW_MAX - ARROW_MIN + 1];
        for (int i = 0; i < values.length; i++) values[i] = ARROW_MIN + i;
        return values;
    }

    enum Level {
        TEXT(TEXT_SIZE, R.string.settings_text_size, R.id.settings_text_size, 80, 85, 90, 95, 100, 105, 110, 115, 120),
        ICONS("station_size", R.string.settings_icon_size, R.id.settings_icon_size, 80, 85, 90, 95, 100, 105, 110),
        LIST_LOGOS("list_logo_size", R.string.settings_list_logo_size, R.id.settings_icon_size, ICONS.choices),
        CURRENT_LOGO("current_logo_size", R.string.settings_current_logo_size, R.id.settings_current_logo_size,
                70, 75, 80, 85, 90, 95, 100, 105, 110, 115, 120, 125, 130),
        ARROWS("arrow_size", R.string.settings_arrow_size, R.id.settings_arrow_size, arrowSizes()),
        GLOW("glow", R.string.settings_glow, R.id.settings_glow, 0, 25, 50, 75, 100);

        final String name;
        final int title, id;
        private final int[] choices;

        Level(String name, int title, int id, int... choices) {
            this.name = name;
            this.title = title;
            this.id = id;
            this.choices = choices;
        }

        int selected(Context context) {
            // Older versions used a shared text size. Keep it until this theme is adjusted.
            int fallback = this == TEXT ? prefs(context).getInt(TEXT_SIZE, 100) : 100;
            // Split previously shared one size. Use it until each logo size is adjusted separately.
            if (this == LIST_LOGOS || this == CURRENT_LOGO) {
                fallback = prefs(context).getInt(key(context, ICONS.name), 100);
            }
            int value = prefs(context).getInt(key(context, name), fallback);
            int index = java.util.Arrays.binarySearch(choices, value);
            return index >= 0 ? index : java.util.Arrays.binarySearch(choices, 100);
        }

        float scale(Context context) {
            return scaleAt(selected(context));
        }

        float scaleAt(int index) {
            return choices[index] / 100f;
        }

        String[] labels(Context context) {
            return percentages(context, choices);
        }

        void set(Context context, int index) {
            prefs(context).edit().putInt(key(context, name), choices[index]).apply();
        }
    }

    static float scale(Context context) {
        return Level.TEXT.scale(context);
    }

    static float iconScale(Context context) {
        return (theme(context) == Theme.SPLIT ? Level.LIST_LOGOS : Level.ICONS).scale(context);
    }

    private static String[] percentages(Context context, int[] choices) {
        NumberFormat format = NumberFormat.getPercentInstance(
                context.getResources().getConfiguration().getLocales().get(0));
        String[] result = new String[choices.length];
        for (int i = 0; i < result.length; i++) result[i] = format.format(choices[i] / 100d);
        return result;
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
        int fallback = theme(context) == Theme.SPLIT ? StationArrows.SKIP : 0;
        return StationArrows.storedStyle(prefs(context).getInt(key(context, "arrows"), fallback));
    }

    static StationArrows.Shade arrowShade(Context context) {
        // Old "Light" was a pale circle. Do not rewrite preferences just for opening Settings.
        SharedPreferences ui = prefs(context);
        int fallback = ui.getInt(key(context, "arrows"), 0) == StationArrows.LEGACY_LIGHT
                ? StationArrows.Shade.LIGHT.value : 0;
        int value = ui.getInt(key(context, "arrow_shade"), fallback);
        for (StationArrows.Shade shade : StationArrows.Shade.values()) {
            if (value == shade.value) return shade;
        }
        return StationArrows.Shade.DEFAULT;
    }

    static int arrowEdge(Context context) {
        int fallback = theme(context) == Theme.SPLIT ? 0 : 50;
        int value = prefs(context).getInt(key(context, "arrow_edge"), fallback);
        return value >= 0 && value <= 100 ? value : fallback;
    }

    static void setArrows(Context context, int style, StationArrows.Shade shade, int edge) {
        prefs(context).edit().putInt(key(context, "arrows"), style)
                .putInt(key(context, "arrow_shade"), shade.value)
                .putInt(key(context, "arrow_edge"), edge).apply();
    }

    static boolean showFrequency(Context context) {
        return prefs(context).getBoolean(key(context,"frequency"), theme(context) != Theme.CLASSIC);
    }

    static void setFrequency(Context context, boolean show) {
        prefs(context).edit().putBoolean(key(context,"frequency"), show).apply();
    }

    static void resetCurrentTheme(Context context) {
        SharedPreferences.Editor edit = prefs(context).edit();
        for (Tone tone : Tone.values()) {
            if (tone != Tone.SETTINGS) edit.remove(colorKey(context, tone));
        }
        for (Level level : Level.values()) {
            if (level != Level.TEXT) edit.remove(key(context, level.name));
        }
        // Override the legacy shared size for this theme only. The other themes can still use it.
        edit.putInt(key(context, TEXT_SIZE), 100)
                .remove(key(context, "arrows"))
                .remove(key(context, "arrow_shade"))
                .remove(key(context, "arrow_edge"))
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
