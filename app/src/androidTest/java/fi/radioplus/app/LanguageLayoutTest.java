package fi.radioplus.app;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/** Run on API 29+ emulator at each supported viewport; no physical tuner is required. */
public final class LanguageLayoutTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();

    @Test public void allLanguagesTranslateResourcesAndDynamicText() {
        Context context = instrumentation.getTargetContext();
        String previous = AppLanguage.selection(context);
        try {
            assertEquals(40, AppLanguage.codes().length);
            assertEquals(40, AppLanguage.names().length);
            assertEquals(41, AppLanguage.options(context).length);
            assertEquals(40, new java.util.HashSet<>(java.util.Arrays.asList(AppLanguage.codes())).size());
            assertEquals(40, new java.util.HashSet<>(java.util.Arrays.asList(AppLanguage.names())).size());
            for (String language : AppLanguage.codes()) {
                AppLanguage.set(context, language);
                assertEquals(language, AppLanguage.get(context));
                assertEquals(language, AppLanguage.wrap(context).getResources()
                        .getConfiguration().getLocales().get(0).toLanguageTag());
                Context localized = AppLanguage.wrap(context);
                int direction = "ar".equals(language) || "he".equals(language)
                        ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR;
                assertEquals(language, direction, localized.getResources().getConfiguration().getLayoutDirection());
                if (direction == View.LAYOUT_DIRECTION_RTL) {
                    // Without a left-to-right mark, the plus sign precedes the brand
                    // and a version suffix can appear before the version number.
                    assertTrue(language, localized.getString(R.string.about_title).contains("Radio+\u200E"));
                    assertTrue(language, localized.getString(R.string.about_version, "1.2-beta")
                            .contains("\u200E1.2-beta\u200E"));
                }
                assertNotEquals(language, "", localized.getString(R.string.language_automatic));
                for (DisplayPreferences.Level level : DisplayPreferences.Level.values()) {
                    assertFalse(language, localized.getString(level.title).isEmpty());
                }
                assertTrue(language, localized.getString(R.string.sample_rds).contains("RDS"));
                assertFalse(language, localized.getString(R.string.sample_playing_station).isEmpty());
                assertFalse(language, localized.getString(R.string.settings_full_screen).isEmpty());
                assertFalse(language, localized.getString(R.string.settings_full_screen_hint).isEmpty());
                if (!language.equals("en")) {
                    assertNotEquals(language, "Automatic", localized.getString(R.string.language_automatic));
                    assertNotEquals(language, "Language", localized.getString(R.string.settings_language));
                }
                assertTrue(language, localized.getString(R.string.settings_auto_start_enabled_junsun).contains("Empty"));
                assertTrue(language, localized.getString(R.string.about_support).contains("Ko-fi"));
                for (java.util.Map.Entry<String, Integer> entry : TranslationCatalog.entries().entrySet()) {
                    String actual = AppLanguage.wrap(context).getString(entry.getValue());
                    assertFalse(language + ": " + entry.getKey(), actual.isEmpty());
                    // "Pause" is also the correct German and French spelling.
                    if (!language.equals("en") && !language.equals("fi")) {
                        if (!entry.getKey().equals("Pause") && !(language.equals("da") && entry.getKey().equals("Stop")))
                            assertNotEquals(language + ": untranslated " + entry.getKey(), entry.getKey(), actual);
                        assertEquals(actual, AppLanguage.text(context, "unused", entry.getKey()));
                    }
                    assertEquals("placeholder count for " + entry.getKey(),
                            placeholders(entry.getKey()), placeholders(actual));
                }
                assertEquals("USER CUSTOM NAME", AppLanguage.stationName(context, "USER CUSTOM NAME"));
                assertEquals("101.7 MHz", AppLanguage.stationName(context, "101.7 MHz"));
                assertEquals(AppLanguage.displayName(context),
                        AppLanguage.names()[AppLanguage.selectedIndex(context) - 1]);
            }
            AppLanguage.set(context, "pt-BR");
            assertEquals("pt", AppLanguage.get(context));
            AppLanguage.set(context, "unknown");
            assertEquals("en", AppLanguage.get(context));
        } finally { AppLanguage.set(context, previous); }
    }

    private List<String> placeholders(String value) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("%(?:[0-9]+\\$)?[ds]").matcher(value);
        List<String> result = new ArrayList<>();
        while (matcher.find()) result.add(matcher.group());
        return result;
    }

    @Test public void displayOptionsAreIndependentOfLanguageAndAndroidTextSize() {
        Context context = instrumentation.getTargetContext();
        int previous = DisplayPreferences.Level.TEXT.selected(context);
        boolean wasFull = DisplayPreferences.fullScreen(context);
        String language = AppLanguage.selection(context);
        float system = context.getResources().getConfiguration().fontScale;
        try {
            assertEquals(9, DisplayPreferences.Level.TEXT.labels(context).length);
            for (int index = 0; index < 9; index++) {
                DisplayPreferences.Level.TEXT.set(context, index);
                DisplayPreferences.setFullScreen(context, index == 4);
                Context ui = AppLanguage.wrap(DisplayPreferences.withTextSize(context));
                assertEquals(index, DisplayPreferences.Level.TEXT.selected(ui));
                assertEquals(system * (80 + index * 5) / 100f,
                        ui.getResources().getConfiguration().fontScale, 0.0001f);
                assertEquals(index == 4, DisplayPreferences.fullScreen(ui));
                assertEquals(system, context.getResources().getConfiguration().fontScale, 0f);
                assertEquals(language, AppLanguage.selection(context));
            }
        } finally {
            DisplayPreferences.Level.TEXT.set(context, previous);
            DisplayPreferences.setFullScreen(context, wasFull);
        }
    }

    @Test public void languagePickerPersistsSelectionAndRecreatesActivity() {
        if (android.os.Build.VERSION.SDK_INT < 29) return;
        Context context = instrumentation.getTargetContext();
        String previous = AppLanguage.selection(context);
        Activity current = null;
        try {
            AppLanguage.set(context, "en");
            current = instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    .putExtra("preview", true));
            int languageCount = AppLanguage.options(context).length;
            for (int step = 0; step < languageCount; step++) {
                final int index = (step + 2) % languageCount;
                final boolean firstSelection = step == 0;
                Activity old = current;
                    instrumentation.runOnMainSync(() -> {
                        if (firstSelection) {
                            old.findViewById(R.id.more_button).performClick();
                            try {
                                java.lang.reflect.Field f = MainActivity.class.getDeclaredField("settingsDialog");
                                f.setAccessible(true);
                                ((RadioSettingsDialog) f.get(old)).showGeneral();
                            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                        }
                        for (View root : WindowInspector.getGlobalWindowViews()) {
                            View row = root.findViewById(R.id.settings_language);
                            if (row != null && row.isShown()) { row.performClick(); return; }
                        }
                        fail("The language change did not keep General settings open");
                    });
                    instrumentation.waitForIdleSync();
                    instrumentation.runOnMainSync(() -> {
                        android.widget.ListView list = null;
                        for (View root : WindowInspector.getGlobalWindowViews()) {
                            android.widget.ListView candidate = findList(root);
                            if (candidate != null) list = candidate;
                        }
                        assertNotNull("language list", list);
                        assertEquals(languageCount, list.getAdapter().getCount());
                        View row = list.getAdapter().getView(index, null, list);
                        list.performItemClick(row, index, list.getAdapter().getItemId(index));
                    });
                    // Dismissing the picker can briefly resume the old activity before
                    // recreation. Wait for the new resumed instance, not that callback.
                    Activity[] recreated = {null};
                    long deadline = android.os.SystemClock.uptimeMillis() + 5000;
                    while (recreated[0] == null && android.os.SystemClock.uptimeMillis() < deadline) {
                        instrumentation.runOnMainSync(() -> {
                            for (Activity candidate : androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
                                    .getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)) {
                                if (candidate instanceof MainActivity && candidate != old) recreated[0] = candidate;
                            }
                        });
                        if (recreated[0] == null) android.os.SystemClock.sleep(50);
                    }
                    current = recreated[0];
                    assertNotNull("activity recreated", current);
                    assertEquals(index, AppLanguage.selectedIndex(context));
                    assertEquals(index == 0 ? AppLanguage.AUTO : AppLanguage.codes()[index - 1],
                            AppLanguage.selection(context));
                    assertEquals(AppLanguage.get(context), current.getResources()
                            .getConfiguration().getLocales().get(0).toLanguageTag());
            }
        } finally {
            if (current != null) {
                Activity last = current;
                instrumentation.runOnMainSync(last::finish);
            }
            AppLanguage.set(context, previous);
        }
    }

    private android.widget.ListView findList(View view) {
        if (view instanceof android.widget.ListView) return (android.widget.ListView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                android.widget.ListView result = findList(group.getChildAt(i));
                if (result != null) return result;
            }
        }
        return null;
    }

    /** Check every row, including those outside the visible part of the scroll view. */
    @Test public void appearanceTranslationsFitAtLargeTextSize() {
        assumeTrue(BuildConfig.DEBUG && "ranchu".equals(android.os.Build.HARDWARE));
        Context context = instrumentation.getTargetContext();
        String previous = AppLanguage.selection(context);
        DisplayPreferences.Level text = DisplayPreferences.Level.TEXT;
        int previousSize = text.selected(context);
        List<String> failures = new ArrayList<>();
        try {
            text.set(context, text.labels(context).length - 1);
            for (String code : AppLanguage.codes()) {
                AppLanguage.set(context, code);
                Activity activity = instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        .putExtra("preview", true));
                try {
                    instrumentation.runOnMainSync(() -> {
                        assertEquals(code, activity.getResources().getConfiguration().getLocales().get(0).toLanguageTag());
                        RadioSettingsDialog menu = new RadioSettingsDialog(activity, false, new RadioSettingsDialog.Listener() {
                            public void onLanguage() {}
                            public void onSensitivity() {}
                            public void onAbout() {}
                            public void onAutoStartChanged(boolean enabled) {}
                        });
                        menu.showAppearance();
                        checkDialogText(menu, code, failures);
                        menu.findViewById(R.id.settings_arrows).performClick();
                        Dialog arrows = menu.currentChoice();
                        try {
                            checkDialogText(arrows, code, failures);
                        } finally {
                            arrows.dismiss();
                        }
                        for (DisplayPreferences.Tone tone : DisplayPreferences.Tone.values()) {
                            checkDialogText(new RadioColorDialog(activity, tone, () -> {}), code, failures);
                        }
                    });
                } finally {
                    instrumentation.runOnMainSync(activity::finish);
                }
            }
        } finally {
            text.set(context, previousSize);
            AppLanguage.set(context, previous);
        }
        assertTrue(failures.toString(), failures.isEmpty());
    }

    @Test public void troubleshootingFitsEveryLanguageWithLargeText() {
        assumeTrue(BuildConfig.DEBUG && "ranchu".equals(android.os.Build.HARDWARE));
        Context context = instrumentation.getTargetContext();
        String previous = AppLanguage.selection(context);
        DisplayPreferences.Level text = DisplayPreferences.Level.TEXT;
        int previousSize = text.selected(context);
        List<String> failures = new ArrayList<>();
        try {
            text.set(context, text.labels(context).length - 1);
            for (String code : AppLanguage.codes()) {
                AppLanguage.set(context, code);
                Activity activity = instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        .putExtra("preview", true));
                try {
                    instrumentation.runOnMainSync(() -> {
                        assertEquals(code, activity.getResources().getConfiguration().getLocales().get(0).toLanguageTag());
                        View viewport = activity.findViewById(android.R.id.content);
                        for (int hint : new int[]{R.string.help_access_hint, R.string.help_restore,
                                R.string.help_seek_hint, R.string.backend_feature_unverified}) {
                            Dialog dialog = new TroubleshootingDialog(activity, () -> hint,
                                    () -> {}, () -> {}, () -> {}, () -> {});
                            View root = dialog.getWindow().getDecorView();
                            int width = dialog.getWindow().getAttributes().width;
                            int height = viewport.getHeight();
                            root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST));
                            root.layout(0, 0, width, root.getMeasuredHeight());
                            checkLabels(root, code, failures);
                            ViewGroup rows = dialog.findViewById(R.id.help_actions);
                            int min = Math.round(48 * activity.getResources().getDisplayMetrics().density);
                            assertTrue(code, ((View) rows.getParent()).getHeight() >= min);
                            for (int i = 0; i < rows.getChildCount(); i++) {
                                View row = rows.getChildAt(i);
                                assertTrue(code, row.getHeight() >= min && row.isFocusable() && row.isClickable());
                                assertFalse(code, ((TextView) row.findViewById(android.R.id.text2)).getText().toString().isEmpty());
                            }
                        }
                    });
                } finally {
                    instrumentation.runOnMainSync(activity::finish);
                }
            }
        } finally {
            text.set(context, previousSize);
            AppLanguage.set(context, previous);
            // Instrumentation may exit before the last asynchronous preference writes finish.
            assertTrue(context.getSharedPreferences("radio_plus_ui", Context.MODE_PRIVATE).edit().commit());
        }
        assertTrue(failures.toString(), failures.isEmpty());
    }

    private void checkDialogText(Dialog dialog, String code, List<String> failures) {
        android.view.Window window = dialog.getWindow();
        View root = window.getDecorView();
        int w = window.getAttributes().width, h = window.getAttributes().height;
        assertTrue(w > 0 && h > 0);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        checkLabels(root, code, failures);
    }

    private void checkLabels(View view, String code, List<String> failures) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof TextView) {
            TextView label = (TextView) view;
            if (label.length() == 0) return;
            android.text.Layout layout = label.getLayout();
            int h = label.getHeight() - label.getCompoundPaddingTop() - label.getCompoundPaddingBottom();
            if (layout == null || layout.getHeight() > h + 2 || layout.getLineCount() == 0) {
                failures.add(code + " height " + label.getText());
                return;
            }
            int w = label.getWidth() - label.getCompoundPaddingLeft() - label.getCompoundPaddingRight();
            if (layout.getLineEnd(layout.getLineCount() - 1) < label.length()) {
                failures.add(code + " incomplete " + label.getText());
            }
            for (int line = 0; line < layout.getLineCount(); line++) {
                if (layout.getEllipsisCount(line) > 0 || layout.getLineMax(line) > w + 2) {
                    failures.add(code + " width " + label.getText());
                }
            }
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) checkLabels(group.getChildAt(i), code, failures);
        }
    }

    @Test public void translatedScreensFitViewport() throws Exception {
        if (android.os.Build.VERSION.SDK_INT < 29) return;
        assumeTrue("Preview cleanup requires a debug build", BuildConfig.DEBUG);
        assumeTrue("Preview cleanup is restricted to an Android emulator",
                "ranchu".equals(android.os.Build.HARDWARE)
                        || "goldfish".equals(android.os.Build.HARDWARE)
                        || android.os.Build.PRODUCT.startsWith("sdk"));
        Context context = instrumentation.getTargetContext();
        // Do not take ownership of, or stop, a service that predates this fixture.
        assertNull("Stop playback before running the layout fixture", runningPlaybackService());
        String previous = AppLanguage.selection(context);
        java.lang.reflect.Field detection = RadioApiFactory.class.getDeclaredField("latest");
        detection.setAccessible(true);
        Object previousDetection = detection.get(null);
        try {
            List<String> screenFailures = new ArrayList<>();
            String filter = InstrumentationRegistry.getArguments().getString("onlyLanguage");
            if (filter != null) assertTrue("Unknown language: " + filter,
                    java.util.Arrays.asList(AppLanguage.codes()).contains(filter));
            for (String language : AppLanguage.codes()) {
                if (filter != null && !filter.equals(language)) continue;
                AppLanguage.set(context, language);
                Intent intent = new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        .putExtra("preview", true);
                Activity activity = instrumentation.startActivitySync(intent);
                try {
                    inspect(screenFailures, language + "-main");
                    RadioSettingsDialog[] settings = new RadioSettingsDialog[1];
                    instrumentation.runOnMainSync(() -> {
                        settings[0] = new RadioSettingsDialog(activity, false, new RadioSettingsDialog.Listener() {
                            public void onLanguage() {}
                            public void onSensitivity() {}
                            public void onAbout() {}
                            public void onAutoStartChanged(boolean enabled) {}
                        });
                        settings[0].updateAf(true, false, false);
                        settings[0].show();
                    });
                    inspect(screenFailures, language + "-settings-radio");
                    if ("fi".equals(language)) {
                        instrumentation.runOnMainSync(() -> {
                            View viewport = activity.findViewById(android.R.id.content);
                            float density = activity.getResources().getDisplayMetrics().density;
                            Rect frame = new Rect();
                            viewport.getWindowVisibleDisplayFrame(frame);
                            if (Math.min(frame.height(), viewport.getHeight()) < 636 * density
                                    || Math.min(frame.width(), viewport.getWidth()) < 1152 * density
                                    || activity.getResources().getConfiguration().fontScale > 1.15f) return;
                            for (int id : new int[]{R.id.settings_auto_start, R.id.settings_af,
                                    R.id.settings_radio_text}) {
                                View toggle = settings[0].findViewById(id);
                                Rect visible = new Rect();
                                assertTrue(toggle.getGlobalVisibleRect(visible));
                                assertEquals("Switch should fit without scrolling", toggle.getHeight(), visible.height());
                            }
                        });
                    }
                    instrumentation.runOnMainSync(() -> settings[0].showAppearance());
                    inspect(screenFailures, language + "-settings-appearance");
                    instrumentation.runOnMainSync(() -> settings[0].showGeneral());
                    inspect(screenFailures, language + "-settings-general");
                    instrumentation.runOnMainSync(() -> settings[0].dismiss());
                    Dialog[] station = new Dialog[1];
                    instrumentation.runOnMainSync(() -> {
                        String[] labels = {
                            AppLanguage.text(activity, "Poista suosikeista", "Remove from favorites"),
                            AppLanguage.text(activity, "Nimeä uudelleen", "Rename"),
                            AppLanguage.text(activity, "Vaihda logo", "Change logo"),
                            AppLanguage.text(activity, "Järjestä suosikkeja", "Reorder favorites")
                        };
                        station[0] = new StationOptionsDialog(activity, "Velora", "98.1 MHz", labels, true, action -> {});
                        station[0].show();
                    });
                    inspect(screenFailures, language + "-station");
                    instrumentation.runOnMainSync(() -> station[0].dismiss());
                    for (String method : new String[]{"showAboutDialog", "showHelpDialog",
                            "showSteeringKeySetup", "showSteeringDiagnostics", "fieldTest", "exportSupportLog",
                            "showLanguageDialog", "showLevelPicker", "showReceptionModeDialog",
                            "showStationActionsDialog", "showManualTuningDialog", "showLogoRepositories"}) {
                        instrumentation.runOnMainSync(() -> {
                            // Show the supported HCN layout without connecting to hardware.
                            // UNKNOWN correctly blocks tuning and sensitivity in the real app.
                            try {
                                detection.set(null, new RadioApiFactory.Detection(
                                        RadioBackendProfile.HCN_CURRENT_31, "", "", ""));
                            } catch (IllegalAccessException error) { throw new AssertionError(error); }
                            if (method.equals("showLevelPicker")) {
                                invoke(activity, method, new Class<?>[]{DisplayPreferences.Level.class},
                                        DisplayPreferences.Level.TEXT);
                            } else invoke(activity, method, new Class<?>[]{});
                        });
                        inspect(screenFailures, language + "-" + method);
                        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
                        instrumentation.waitForIdleSync();
                    }
                } finally {
                    instrumentation.runOnMainSync(activity::finish);
                    instrumentation.waitForIdleSync();
                }
            }
            assertTrue(screenFailures.toString(), screenFailures.isEmpty());
        } finally {
            try {
                // Opening Manual tuning currently starts playback even in preview.
                // Activity.finish() alone cannot clean up that foreground service.
                instrumentation.runOnMainSync(() ->
                        context.stopService(new Intent(context, RadioPlaybackService.class)));
                long deadline = android.os.SystemClock.elapsedRealtime() + 5000L;
                while (runningPlaybackService() != null
                        && android.os.SystemClock.elapsedRealtime() < deadline) {
                    android.os.SystemClock.sleep(20L);
                }
                assertNull("Layout fixture playback service must stop", runningPlaybackService());
            } finally {
                detection.set(null, previousDetection);
                AppLanguage.set(context, previous);
            }
        }
    }

    private static Object runningPlaybackService() {
        try {
            java.lang.reflect.Field field = RadioPlaybackService.class.getDeclaredField("runningInstance");
            field.setAccessible(true);
            return field.get(null);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void invoke(Object target, String name, Class<?>[] signature, Object... args) {
        try {
            Method method = target.getClass().getDeclaredMethod(name, signature);
            method.setAccessible(true);
            method.invoke(target, args);
        } catch (Exception e) { throw new AssertionError(name, e); }
    }

    private void inspect(List<String> screenFailures, String name) throws Exception {
        instrumentation.waitForIdleSync();
        // Allow the next layout/draw following dialog show or configuration recreation.
        android.os.SystemClock.sleep(200);
        List<String> failures = new ArrayList<>();
        instrumentation.runOnMainSync(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) audit(root, failures);
        });
        Bundle args = InstrumentationRegistry.getArguments();
        if ("true".equals(args.getString("screenshots"))) {
            File directory = instrumentation.getTargetContext().getExternalFilesDir("language-audit");
            assertNotNull(directory);
            Bitmap bitmap = instrumentation.getUiAutomation().takeScreenshot();
            if (bitmap != null) {
                try (FileOutputStream output = new FileOutputStream(new File(directory, name + ".png"))) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
                } finally { bitmap.recycle(); }
            }
        }
        if (!failures.isEmpty()) screenFailures.add(name + ": " + failures);
    }

    private void audit(View view, List<String> failures) {
        if (!view.isShown()) return;
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            Rect visible = new Rect();
            if (text.getText().length() > 0 && text.getGlobalVisibleRect(visible)
                    && text.getWidth() > 4 && text.getHeight() > 4 && text.getLayout() != null) {
                android.text.Layout layout = text.getLayout();
                // Scrolling clips the viewport, not the measured text view; compare its full size.
                int space = text.getHeight() - text.getCompoundPaddingTop() - text.getCompoundPaddingBottom();
                if (layout.getHeight() > space + 2) failures.add("height: " + text.getText());
                for (int line = 0; line < layout.getLineCount(); line++) {
                    // User-provided station names intentionally ellipsize; audit translated UI labels.
                    if (layout.getEllipsisCount(line) > 0
                            && text.getId() != R.id.favorite_name)
                        failures.add("ellipsis: " + text.getText());
                    // A wrap may leave a trailing space outside the line box.
                    // Check rendered text extent, not invisible trailing whitespace.
                    if (layout.getLineMax(line) > layout.getWidth() + 2)
                        failures.add("width: " + text.getText());
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) audit(group.getChildAt(i), failures);
        }
    }
}
