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
    private static final int[] SIZES = {90, 95, 100, 105, 110};

    private DisplayPreferences() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("radio_plus_ui", Context.MODE_PRIVATE);
    }

    static int selectedSize(Context context) {
        int percent = prefs(context).getInt(TEXT_SIZE, 100);
        for (int i = 0; i < SIZES.length; i++) {
            if (SIZES[i] == percent) return i;
        }
        return java.util.Arrays.binarySearch(SIZES, 100);
    }

    static float scale(Context context) {
        return SIZES[selectedSize(context)] / 100f;
    }

    static String[] sizeLabels(Context context) {
        NumberFormat format = NumberFormat.getPercentInstance(
                context.getResources().getConfiguration().getLocales().get(0));
        String[] result = new String[SIZES.length];
        for (int i = 0; i < result.length; i++) result[i] = format.format(SIZES[i] / 100d);
        return result;
    }

    static void setSize(Context context, int index) {
        prefs(context).edit().putInt(TEXT_SIZE, SIZES[index]).apply();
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
