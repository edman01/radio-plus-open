package fi.radioplus.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.IBinder;
import android.os.SystemClock;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.TextView;
import android.widget.ListView;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.Switch;

import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;
import static org.junit.Assume.assumeTrue;

/** Stock-emulator preview only; browser launches are intercepted before leaving the app. */
public final class AboutAppUiTest {
    private static final String PROJECT_URL = "https://github.com/edman01/radio-plus-open";
    private static final String[] PREFERENCES = {
            "radio_plus_favorites", "radio_plus_station_catalog",
            "radio_plus_navigation", "radio_plus_migrations", "radio_plus_ui"
    };
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Map<String, Map<String, ?>> savedPreferences = new HashMap<>();
    private Context context;
    private MainActivity activity;
    private AlertDialog about;
    private BrowserMonitor browserMonitor;

    @Before public void setUp() {
        assumeTrue("Preview requires a debug build", BuildConfig.DEBUG);
        assumeFalse("Use a stock Android emulator", hasVendorFramework());
        context = instrumentation.getTargetContext();
        assertNoPlayback();
        for (String name : PREFERENCES) {
            SharedPreferences preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE);
            savedPreferences.put(name, new HashMap<>(preferences.getAll()));
            assertTrue(preferences.edit().clear().commit());
        }
        startPreview();
    }

    @After public void tearDown() {
        if (browserMonitor != null) instrumentation.removeMonitor(browserMonitor);
        try {
            instrumentation.runOnMainSync(() -> {
                if (about != null) about.dismiss();
                if (activity != null) activity.finish();
            });
            instrumentation.waitForIdleSync();
            if (context != null) context.stopService(new Intent(context, RadioPlaybackService.class));
        } finally {
            for (Map.Entry<String, Map<String, ?>> entry : savedPreferences.entrySet()) {
                restorePreferences(entry.getKey(), entry.getValue());
            }
            if (!savedPreferences.isEmpty()) StationWidgetProvider.requestDataRefresh(context);
        }
    }

    @Test public void settingsGeneralAboutShowsLocalizedVersionAndProjectWithoutTruncation() {
        for (String language : AppLanguage.codes()) {
            AppLanguage.set(context, language);
            Context localized = AppLanguage.wrap(context);
            for (int id : new int[]{R.string.settings_about, R.string.about_title,
                    R.string.about_open_github, R.string.about_browser_unavailable, R.string.about_free,
                    R.string.about_support, R.string.about_open_kofi,
                    R.string.settings_back}) {
                assertFalse(language + ": empty About label", localized.getString(id).trim().isEmpty());
            }
            assertTrue(localized.getString(R.string.about_version, BuildConfig.VERSION_NAME)
                    .contains(BuildConfig.VERSION_NAME));
        }
        boolean support = MainActivity.showSupportFor(Resources.getSystem().getConfiguration().getLocales().get(0));
        String englishTitle = null;
        for (String language : AppLanguage.codes()) {
            instrumentation.runOnMainSync(activity::finish);
            instrumentation.waitForIdleSync();
            AppLanguage.set(context, language);
            startPreview();
            openAboutThroughSettings();
            if (englishTitle == null) englishTitle = activity.getString(R.string.about_title);
            else assertNotEquals(language + " title must be translated", englishTitle,
                    activity.getString(R.string.about_title));
            instrumentation.runOnMainSync(() -> {
                assertEquals(language, activity.getResources().getConfiguration()
                        .getLocales().get(0).toLanguageTag());
                TextView title = findText(about.getWindow().getDecorView(),
                        activity.getString(R.string.about_title));
                assertNotNull("Localized About title", title);
                TextView message = about.findViewById(android.R.id.message);
                assertEquals(activity.getString(R.string.about_version, BuildConfig.VERSION_NAME)
                        + "\n\n" + PROJECT_URL + "\n\n" + activity.getString(R.string.about_free)
                        + (support ? "\n" + activity.getString(R.string.about_support) : "")
                        + (RadioApiFactory.selectedIsUnknown()
                        ? "\n\n" + activity.getString(R.string.backend_unrecognized) : ""),
                        message.getText().toString());
                Button koFi = about.getButton(AlertDialog.BUTTON_NEUTRAL);
                assertEquals(language, support, koFi.isShown());
                if (support) {
                    assertEquals(activity.getString(R.string.about_open_kofi), koFi.getText().toString());
                    assertTextFits(koFi);
                }
                assertTextFits(title);
                assertTextFits(message); // Full measured text may live inside a scrolling viewport.
                assertEquals(activity.getString(R.string.about_open_github),
                        about.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
                assertEquals(activity.getString(R.string.settings_back),
                        about.getButton(AlertDialog.BUTTON_NEGATIVE).getText().toString());
                assertTextFits(about.getButton(AlertDialog.BUTTON_POSITIVE));
                assertTextFits(about.getButton(AlertDialog.BUTTON_NEGATIVE));
            });
            clickAboutButton(AlertDialog.BUTTON_NEGATIVE);
            assertFalse(about.isShowing());
            assertNull(field(MainActivity.class, "aboutDialog", activity));
            assertTrue(((RadioSettingsDialog) field(MainActivity.class,
                    "settingsDialog", activity)).isShowing());
        }
        assertNoPlayback();
    }

    @Test public void generalHelpHoldsDiagnosticsSeparatelyFromRadioControls() {
        assumeTrue(android.os.Build.VERSION.SDK_INT >= 29);
        openAboutThroughSettings();
        clickAboutButton(AlertDialog.BUTTON_NEGATIVE);
        RadioSettingsDialog settings = (RadioSettingsDialog) field(MainActivity.class, "settingsDialog", activity);
        assertNull(settings.findViewById(R.id.settings_af));
        assertNotNull(findText(settings.findViewById(R.id.settings_help), activity.getString(R.string.help_hint)));
        clickSettingsAction(settings, R.id.settings_help);
        TroubleshootingDialog help = helpMenu();
        instrumentation.runOnMainSync(() -> {
            ViewGroup rows = help.findViewById(R.id.help_actions);
            assertEquals(BuildConfig.REGLINK_STOCK_ASSISTED ? 4 : 3, rows.getChildCount());
            assertEquals(R.id.settings_steering, rows.getChildAt(0).getId());
            assertNotNull(findText(rows.getChildAt(0), activity.getString(R.string.help_access_hint)));
            assertNotNull(findText(rows.getChildAt(1), activity.getString(R.string.steering_test_buttons)));
            assertNotNull(findText(rows.getChildAt(1), activity.getString(R.string.help_test_hint)));
            assertNotNull(findText(rows.getChildAt(2), activity.getString(R.string.help_device)));
            assertNotNull(findText(rows.getChildAt(2), activity.getString(R.string.help_device_hint)));
            assertEquals(BuildConfig.REGLINK_STOCK_ASSISTED,
                    findText(rows, activity.getString(R.string.help_export_hint)) != null);
            assertEquals(BuildConfig.REGLINK_STOCK_ASSISTED,
                    findText(rows, activity.getString(R.string.support_log_export)) != null);
            assertNull(findText(rows, activity.getString(R.string.steering_restore_route)));
            assertTrue(help.findViewById(R.id.help_device).performClick());
        });
        instrumentation.waitForIdleSync();
        clickChildBack();
        assertSame(help, helpMenu());
        clickHelpBack(help);
        instrumentation.runOnMainSync(() -> {
            findText(settings.getWindow().getDecorView(), activity.getString(R.string.settings_radio)).performClick();
            settings.updateAf(true, false, false);
            assertNotNull(settings.findViewById(R.id.settings_af));
            assertNull(settings.findViewById(R.id.settings_help));
        });
        assertNoPlayback();
    }

    @Test public void troubleshootingOpensOriginalTestWithoutStartingCapture() {
        assumeTrue(android.os.Build.VERSION.SDK_INT >= 29);
        openAboutThroughSettings();
        clickAboutButton(AlertDialog.BUTTON_NEGATIVE);
        RadioSettingsDialog settings = (RadioSettingsDialog) field(MainActivity.class, "settingsDialog", activity);
        clickSettingsAction(settings, R.id.settings_help);
        TroubleshootingDialog help = helpMenu();
        instrumentation.runOnMainSync(() -> assertTrue(help.findViewById(R.id.help_test).performClick()));
        instrumentation.waitForIdleSync();
        assertFalse(help.isShowing());
        assertFalse(WheelFieldTrace.INSTANCE.active());
        assertFalse(SteeringDiagnosticTrace.get().isRecording());
        instrumentation.runOnMainSync(() -> {
            int label = BuildConfig.REGLINK_STOCK_ASSISTED
                    ? R.string.wheel_field_help : R.string.steering_test_instructions;
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (findText(root, activity.getString(label)) != null) return;
            }
            fail("Expected the existing test instructions for this build");
        });
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        instrumentation.waitForIdleSync();
        assertTrue(settings.isShowing());
        assertNotNull(settings.findViewById(R.id.settings_help));
        assertNoPlayback();
    }

    @Test public void troubleshootingShowsStopOnlyDuringAnActiveFieldTest() {
        assumeTrue(BuildConfig.REGLINK_STOCK_ASSISTED && android.os.Build.VERSION.SDK_INT >= 29);
        openAboutThroughSettings();
        clickAboutButton(AlertDialog.BUTTON_NEGATIVE);
        RadioSettingsDialog settings = (RadioSettingsDialog) field(MainActivity.class, "settingsDialog", activity);
        WheelFieldTrace trace = WheelFieldTrace.INSTANCE;
        assumeTrue(trace.report().isEmpty());
        trace.begin(android.os.SystemClock.uptimeMillis());
        try {
            clickSettingsAction(settings, R.id.settings_help);
            TroubleshootingDialog help = helpMenu();
            instrumentation.runOnMainSync(() -> {
                View row = help.findViewById(R.id.help_test);
                assertNotNull(findText(row, activity.getString(R.string.wheel_field_stop)));
                assertNotNull(findText(row, activity.getString(R.string.help_test_active_hint)));
                assertTrue(row.performClick());
            });
            instrumentation.waitForIdleSync();
            assertFalse(trace.active());
            assertFalse(help.isShowing());
            assertTrue(settings.isShowing());
            clickSettingsAction(settings, R.id.settings_help);
            TroubleshootingDialog reopened = helpMenu();
            instrumentation.runOnMainSync(() -> assertNotNull(findText(reopened.findViewById(R.id.help_test),
                    activity.getString(R.string.steering_test_buttons))));
            clickHelpBack(reopened);
            assertNoPlayback();
        } finally {
            trace.stop();
        }
    }

    @Test public void issue6SessionAfMenuKeepsRadioTextAvailable() throws Exception {
        assumeTrue(BuildConfig.AF_TEST && android.os.Build.VERSION.SDK_INT >= 29);
        RadioServiceClient client = (RadioServiceClient) field(MainActivity.class, "radioClient", activity);
        Field detection = RadioServiceClient.class.getDeclaredField("boundDetection");
        Field service = RadioServiceClient.class.getDeclaredField("service");
        detection.setAccessible(true);
        service.setAccessible(true);
        RadioBackendInteropTest.SessionPlayer player = new RadioBackendInteropTest.SessionPlayer();
        RadioMetadataReader metadata = (RadioMetadataReader) field(RadioServiceClient.class, "metadataReader", client);
        metadata.configurePlayer(player, player.getClass(), null, null, null);
        String hash = RadioBackendProfile.MT8163_20240912_APK_SHA256;
        RadioBackendProfile profile = RadioBackendProfile.forApkSha256(hash);
        detection.set(client, new RadioApiFactory.Detection(profile, "V.1.0.2409121625", hash, ""));
        service.set(client, RadioApiFactory.create(profile, new RadioBackendInteropTest.Tuner(true)));
        try {
            instrumentation.runOnMainSync(() -> activity.findViewById(R.id.more_button).performClick());
            RadioSettingsDialog settings = (RadioSettingsDialog) field(MainActivity.class, "settingsDialog", activity);
            await(() -> {
                AtomicBoolean ready = new AtomicBoolean();
                instrumentation.runOnMainSync(() -> ready.set(settings.findViewById(R.id.settings_af) != null));
                return ready.get();
            }, "AF action missing");
            assertTrue(player.calls.isEmpty());
            for (int index = 0; index < 2; index++) {
                int choice = index;
                clickSettingsAction(settings, R.id.settings_af);
                instrumentation.runOnMainSync(() -> {
                    assertNotNull(settings.findViewById(R.id.settings_radio_text));
                    assertFalse(settings.findViewById(R.id.settings_af) instanceof Switch);
                    int listId = activity.getResources().getIdentifier("select_dialog_listview", "id", "android");
                    for (View root : WindowInspector.getGlobalWindowViews()) {
                        ListView list = root.findViewById(listId);
                        if (list == null || !list.isShown()) continue;
                        assertEquals(activity.getString(choice == 0 ? R.string.settings_toggle_on
                                : R.string.settings_toggle_off), list.getItemAtPosition(choice));
                        list.performItemClick(list.getChildAt(choice), choice, list.getItemIdAtPosition(choice));
                        return;
                    }
                    fail("Missing AF choices");
                });
                await(() -> player.calls.size() == choice + 1, "AF request missing");
                instrumentation.waitForIdleSync();
            }
            assertEquals(java.util.Arrays.asList(true, false), player.calls);
        } finally {
            service.set(client, null);
            detection.set(client, null);
        }
    }

    @Test public void unsupportedScanIsHiddenButTsManualTuningRemainsReachable() throws Exception {
        checkTuningMenu(false, TsRadioInteropTest.tsProfiles());
        checkTuningMenu(false, RadioBackendProfile.UNKNOWN);
    }

    @Test public void qfOffersFmSweepWithoutStockPresetScan() throws Exception {
        assumeTrue(BuildConfig.QF_TEST);
        checkTuningMenu(false, RadioBackendProfile.QF_EXT);
    }

    @Test public void issue14SyuOffersFmSweepWithoutStockPresetScan() throws Exception {
        assumeTrue(BuildConfig.SYU_TEST);
        checkTuningMenu(false, RadioBackendProfile.SYU_250613);
    }

    @Test public void issue14StockRadioActionTracksLiveSyuOnly() throws Exception {
        assumeTrue(BuildConfig.SYU_TEST);
        RadioServiceClient client = (RadioServiceClient) field(MainActivity.class, "radioClient", activity);
        Field service = RadioServiceClient.class.getDeclaredField("service");
        service.setAccessible(true);
        SyuRadioInteropTest.Toolkit toolkit = new SyuRadioInteropTest.Toolkit();
        toolkit.type = 3;
        SyuRadioApi api = toolkit.api();
        browserMonitor = new BrowserMonitor();
        instrumentation.addMonitor(browserMonitor);
        try {
            instrumentation.runOnMainSync(() -> activity.findViewById(R.id.more_button).performClick());
            instrumentation.waitForIdleSync();
            RadioSettingsDialog settings = (RadioSettingsDialog) field(MainActivity.class, "settingsDialog", activity);
            assertNull(settings.findViewById(R.id.settings_syu_radio));
            service.set(client, api);
            instrumentation.runOnMainSync(() -> activity.onConnectionChanged(true, "SYU"));
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                View row = settings.findViewById(R.id.settings_syu_radio);
                assertNotNull(row);
                assertTextFits(findText(row, activity.getString(R.string.settings_syu_radio)));
                assertTextFits(findText(row, activity.getString(R.string.settings_syu_radio_hint)));
                assertNull(settings.findViewById(R.id.settings_af));
                settings.updateAf(true, false, false);
                assertTrue(settings.findViewById(R.id.settings_af) instanceof Switch);
                assertNotNull(settings.findViewById(R.id.settings_syu_radio));
            });
            assertEquals(0, browserMonitor.launches);
            service.set(client, null);
            instrumentation.runOnMainSync(() -> {
                // A stale row cannot launch a factory activity after a disconnect.
                settings.findViewById(R.id.settings_syu_radio).performClick();
                activity.onConnectionChanged(false, "");
                assertNull(settings.findViewById(R.id.settings_syu_radio));
            });
            assertEquals(0, browserMonitor.launches);
            assertTrue(toolkit.main.commands.isEmpty() && toolkit.radio.commands.isEmpty());
        } finally {
            service.set(client, null);
            api.close();
        }
    }

    @Test public void issue14StockRadioRejectsWrongLauncher() {
        RadioBackendProfile profile = RadioBackendProfile.SYU_250613;
        ActivityInfo info = new ActivityInfo();
        info.packageName = "com.syu.radio";
        info.name = "com.syu.radio.Launch";
        info.applicationInfo = new ApplicationInfo();
        info.enabled = info.applicationInfo.enabled = info.exported = true;
        Intent launch = Intent.makeMainActivity(new ComponentName(info.packageName, info.name));
        assertTrue(MainActivity.isSyuLauncher(profile, launch, info));
        assertFalse(MainActivity.isSyuLauncher(profile, null, info));
        assertFalse(MainActivity.isSyuLauncher(profile, new Intent(Intent.ACTION_MAIN), info));
        assertFalse(MainActivity.isSyuLauncher(profile, new Intent(launch).setAction(Intent.ACTION_VIEW), info));
        assertFalse(MainActivity.isSyuLauncher(profile, new Intent(launch).setClassName("other.app", info.name), info));
        assertFalse(MainActivity.isSyuLauncher(profile, new Intent(launch).setClassName(
                info.packageName, "com.syu.radio.act.ActRadio"), info));
        info.permission = "restricted";
        assertFalse(MainActivity.isSyuLauncher(profile, launch, info));
        info.permission = null;
        info.exported = false;
        assertFalse(MainActivity.isSyuLauncher(profile, launch, info));
        info.exported = true;
        info.applicationInfo.enabled = false;
        assertFalse(MainActivity.isSyuLauncher(profile, launch, info));
    }

    @Test public void junsunZeOpensAutomaticAndManualTuning() throws Exception {
        checkTuningMenu(true, RadioBackendProfile.forApkSha256(RadioBackendProfile.ZE_20260317_APK_SHA256));
    }

    @Test public void issue6Mt8163OpensAutomaticAndManualTuning() throws Exception {
        checkTuningMenu(true, RadioBackendProfile.forApkSha256(RadioBackendProfile.MT8163_20240912_APK_SHA256),
                RadioBackendProfile.HCN_AJ_31);
    }

    private void checkTuningMenu(boolean scanAvailable, RadioBackendProfile... profiles) throws Exception {
        Field latest = RadioApiFactory.class.getDeclaredField("latest"); latest.setAccessible(true);
        Object before = latest.get(null);
        try {
            for (RadioBackendProfile profile : profiles) {
                boolean automatic = scanAvailable || profile.isSyu() || profile == RadioBackendProfile.QF_EXT;
                boolean hasMenu = profile.isTs() || automatic;
                latest.set(null, new RadioApiFactory.Detection(profile, "", "", ""));
                instrumentation.runOnMainSync(() -> {
                    try {
                        Method update = MainActivity.class.getDeclaredMethod("updateScanUi", boolean.class, String.class);
                        update.setAccessible(true); update.invoke(activity, false, "");
                        assertEquals(hasMenu, activity.findViewById(R.id.auto_scan_button).isEnabled());
                        activity.onStateChanged(new RadioServiceClient.RadioState(0, 98100, "", "", "",
                                false, false, false, false, false, false, false));
                        assertEquals(hasMenu, activity.findViewById(R.id.auto_scan_button).isEnabled());
                        assertEquals(scanAvailable, activity.findViewById(R.id.scan_button).isEnabled());
                    } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                });
                if (hasMenu) {
                    instrumentation.runOnMainSync(() -> activity.findViewById(R.id.auto_scan_button).performClick());
                    instrumentation.waitForIdleSync();
                    instrumentation.runOnMainSync(() -> {
                        ListView choices = null;
                        Button close = null;
                        int listId = activity.getResources().getIdentifier("select_dialog_listview", "id", "android");
                        for (View root : WindowInspector.getGlobalWindowViews()) {
                            ListView candidate = root.findViewById(listId);
                            if (candidate != null && candidate.isShown()) {
                                choices = candidate;
                                close = root.findViewById(android.R.id.button2);
                            }
                        }
                        assertNotNull("Tuning menu should open", choices);
                        assertEquals(automatic ? 2 : 1, choices.getAdapter().getCount());
                        if (automatic) assertEquals(activity.getString(R.string.tuning_automatic),
                                choices.getAdapter().getItem(0));
                        assertEquals(activity.getString(R.string.tuning_manual),
                                choices.getAdapter().getItem(automatic ? 1 : 0));
                        assertNotNull(close); assertTrue(close.performClick());
                    });
                    instrumentation.waitForIdleSync();
                }
            }
        } finally { latest.set(null, before); }
    }

    @Test public void tsCommandsFollowTheDirectionRequestedByTheUi() throws Exception {
        TsRadioInteropTest.Endpoint endpoint = new TsRadioInteropTest.Endpoint();
        TsRadioApi api = endpoint.api();
        Object client = field(MainActivity.class, "radioClient", activity);
        Field service = RadioServiceClient.class.getDeclaredField("service"); service.setAccessible(true);
        Field preview = MainActivity.class.getDeclaredField("debugPreview"); preview.setAccessible(true);
        Object before = service.get(client);
        Method seek = MainActivity.class.getDeclaredMethod("seekTunerFrequency", boolean.class);
        Method lower = MainActivity.class.getDeclaredMethod("stepLowerFrequency");
        Method higher = MainActivity.class.getDeclaredMethod("stepHigherFrequency");
        seek.setAccessible(true); lower.setAccessible(true); higher.setAccessible(true);
        try {
            service.set(client, api); preview.setBoolean(activity, false);
            instrumentation.runOnMainSync(() -> invokeUi(seek, true));
            await(() -> endpoint.seekDirection == 1, "UI higher must send native seek-up");
            instrumentation.runOnMainSync(() -> invokeUi(seek, false));
            await(() -> endpoint.seekDirection == 0, "UI lower must send native seek-down");
            instrumentation.runOnMainSync(() -> invokeUi(lower));
            await(() -> endpoint.rawFrequency == 9800, "UI step-down must lower frequency");
            instrumentation.runOnMainSync(() -> invokeUi(higher));
            await(() -> endpoint.rawFrequency == 9810, "UI step-up must raise frequency");
        } finally { service.set(client, before); preview.setBoolean(activity, true); }
        assertNoPlayback();
    }

    private void invokeUi(Method method, Object... args) {
        try { method.invoke(activity, args); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    @Test public void nwdBandButtonDisplaysConfirmedFmAmCycle() throws Exception {
        withNwdTuner(endpoint -> {
            for (int expectedRawBand : new int[]{1, 2, 3, 4, 0}) {
                instrumentation.runOnMainSync(() -> {
                    View button = activity.findViewById(R.id.band_button);
                    assertTrue(button.isEnabled());
                    assertTrue(button.performClick());
                });
                int band = expectedRawBand < 3 ? expectedRawBand : 3;
                await(() -> endpoint.band == expectedRawBand, "Native band must change");
                awaitUiBand(band, band < 3 ? 98100 : 999);
            }
            assertFalse(endpoint.calls.contains(1));
            assertTrue(endpoint.audio.sent.isEmpty());
        });
    }

    @Test public void manualFmAmChoicesTuneAndRestoreTheirOwnFrequencyUnits() throws Exception {
        withNwdTuner(endpoint -> {
            // Use the actual Tuning menu and its Manual entry, not preview tuning.
            instrumentation.runOnMainSync(() -> assertTrue(activity.findViewById(R.id.auto_scan_button).performClick()));
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                int listId = activity.getResources().getIdentifier("select_dialog_listview", "id", "android");
                ListView choices = null;
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    ListView candidate = root.findViewById(listId);
                    if (candidate != null && candidate.isShown()) choices = candidate;
                }
                assertNotNull(choices);
                int manual = -1;
                for (int i = 0; i < choices.getAdapter().getCount(); i++) {
                    if (activity.getString(R.string.tuning_manual).equals(choices.getAdapter().getItem(i))) manual = i;
                }
                assertTrue(manual >= 0);
                choices.performItemClick(choices.getChildAt(manual), manual, choices.getAdapter().getItemId(manual));
            });
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                RadioButton am = (RadioButton) field(MainActivity.class, "manualAmChoice", activity);
                assertNotNull(am); assertTrue(am.isEnabled());
                // CompoundButton reports an OnClickListener result, while the
                // actual band listener is OnCheckedChangeListener.
                am.performClick(); assertTrue(am.isChecked());
            });
            awaitUiBand(3, 999);
            assertEquals(999, endpoint.freq);
            assertManualInput("999", false);
            instrumentation.runOnMainSync(() -> {
                ((EditText) field(MainActivity.class, "manualTuningInput", activity)).setText("900");
                ((AlertDialog) field(MainActivity.class, "manualTuningDialog", activity))
                        .getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            });
            awaitUiBand(3, 900);
            instrumentation.runOnMainSync(() -> ((RadioButton) field(MainActivity.class, "manualFmChoice", activity)).performClick());
            awaitUiBand(0, 98100);
            assertEquals(9810, endpoint.freq);
            assertManualInput("98.1", true);
            instrumentation.runOnMainSync(() -> ((RadioButton) field(MainActivity.class, "manualAmChoice", activity)).performClick());
            awaitUiBand(3, 900);
            assertManualInput("900", false);
            assertEquals("Three selections plus one explicit Tune", 4L,
                    endpoint.calls.stream().filter(c -> c == 1).count());
            assertTrue("Already active radio must not be reinitialized", endpoint.audio.sent.isEmpty());
        });
    }

    @Test public void mcuTouchProfileHidesAutomaticScanButKeepsManualAndLocalControls() throws Exception {
        checkMcuTouchControls(RadioBackendProfile.NWD_230, false);
    }

    @Test public void g5TouchProfileKeepsExistingManualFmAmFlowWithoutAutomaticScan() throws Exception {
        checkMcuTouchControls(RadioBackendProfile.NWD_G5_242, true);
    }

    @Test public void g5ManualFmAmStationsPersistWithoutDuplicatesOrChangingFavorites() throws Exception {
        assumeTrue("Window inspection requires API 29+", android.os.Build.VERSION.SDK_INT >= 29);
        StationStore catalog = new StationStore(context);
        FavoriteStation custom = new FavoriteStation(0, 98300, "My saved G5 station", "qa-g5-logo");
        catalog.replaceOrder(Collections.singletonList(custom));
        Map<String, ?> favoritesBefore = new HashMap<>(context.getSharedPreferences(
                "radio_plus_favorites", Context.MODE_PRIVATE).getAll());
        K4811InteropTest.Endpoint endpoint = new K4811InteropTest.Endpoint();
        NwdRadioApi api = new NwdRadioApi(RadioBackendProfile.NWD_G5_242,
                endpoint, endpoint.audio.routing);
        withNwdTuner(RadioBackendProfile.NWD_G5_242, api, () -> {
            openManualTuningThroughMenu();
            instrumentation.runOnMainSync(() -> {
                AlertDialog dialog = (AlertDialog) field(MainActivity.class, "manualTuningDialog", activity);
                TextView higher = findText(dialog.getWindow().getDecorView(), "+");
                assertNotNull("Manual FM step-up", higher);
                assertTrue(higher.performClick());
            });
            awaitUiBand(0, 98200);
            assertManualInput("98.2", true);
            assertEquals(9820, endpoint.lastTuneFrequency);
            assertNull("A live step is saved when the manual dialog closes", catalog.find(0, 98200));
            closeManualTuning();
            assertNotNull("Closing saves the confirmed FM station", catalog.find(0, 98200));
            assertEquals(2, catalog.load().size());

            openManualTuningThroughMenu();
            tuneManualInput("98.3");
            awaitUiBand(0, 98300);
            awaitManualCatalogCapture();
            assertStationMetadata(catalog.find(0, 98300), custom);
            tuneManualInput("98.3");
            awaitManualCatalogCapture();
            assertEquals("Repeated Tune must update, not duplicate, a station", 2, catalog.load().size());
            assertStationMetadata(catalog.find(0, 98300), custom);

            instrumentation.runOnMainSync(() -> ((RadioButton)
                    field(MainActivity.class, "manualAmChoice", activity)).performClick());
            awaitUiBand(3, 999);
            tuneManualInput("900");
            awaitUiBand(3, 900);
            awaitManualCatalogCapture();
            assertNotNull("Explicit AM Tune saves the confirmed station", catalog.find(3, 900));
            assertEquals("FM MHz and AM kHz remain distinct catalog entries", 3, catalog.load().size());
            tuneManualInput("900");
            awaitManualCatalogCapture();
            closeManualTuning();
            assertEquals("Repeated Tune and Close must not append duplicates", 3, catalog.load().size());
            for (int command : new int[]{3, 4, 6, 7, 8, 27}) {
                assertEquals("Manual saving must not scan or alter other MCU settings", 0L, endpoint.count(command));
            }
            assertTrue("An already active radio must not restart its audio source", endpoint.audio.sent.isEmpty());
            assertEquals(favoritesBefore, context.getSharedPreferences(
                    "radio_plus_favorites", Context.MODE_PRIVATE).getAll());
        });

        // Relaunch only after the synthetic tuner fixture has been restored.
        instrumentation.runOnMainSync(activity::finish);
        instrumentation.waitForIdleSync();
        startPreview();
        StationStore reopened = new StationStore(context);
        assertEquals(3, reopened.load().size());
        assertNotNull(reopened.find(0, 98200));
        assertNotNull(reopened.find(3, 900));
        assertStationMetadata(reopened.find(0, 98300), custom);
        assertEquals(favoritesBefore, context.getSharedPreferences(
                "radio_plus_favorites", Context.MODE_PRIVATE).getAll());
        instrumentation.runOnMainSync(() -> assertTrue(activity.findViewById(R.id.stations_button).performClick()));
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            FavoriteAdapter adapter = (FavoriteAdapter) field(MainActivity.class, "favoriteAdapter", activity);
            assertEquals("Saved stations are loaded into the actual station-list UI", 3, adapter.getCount());
            Set<String> displayed = new HashSet<>();
            for (int i = 0; i < adapter.getCount(); i++) displayed.add(adapter.getItem(i).key());
            assertTrue(displayed.contains("0:98200"));
            assertTrue(displayed.contains("0:98300"));
            assertTrue(displayed.contains("3:900"));
            assertStationMetadata(adapter.getItem(0), custom);
        });
        assertNoPlayback();
    }

    @Test public void g5UnconfirmedManualTargetIsNotSavedWhenDialogCloses() throws Exception {
        assumeTrue("Window inspection requires API 29+", android.os.Build.VERSION.SDK_INT >= 29);
        StationStore catalog = new StationStore(context);
        Map<String, ?> catalogBefore = new HashMap<>(context.getSharedPreferences(
                "radio_plus_station_catalog", Context.MODE_PRIVATE).getAll());
        Map<String, ?> favoritesBefore = new HashMap<>(context.getSharedPreferences(
                "radio_plus_favorites", Context.MODE_PRIVATE).getAll());
        K4811InteropTest.Endpoint endpoint = new K4811InteropTest.Endpoint();
        endpoint.neverAcknowledge = true;
        NwdRadioApi api = new NwdRadioApi(RadioBackendProfile.NWD_G5_242,
                endpoint, endpoint.audio.routing);
        withNwdTuner(RadioBackendProfile.NWD_G5_242, api, () -> {
            openManualTuningThroughMenu();
            tuneManualInput("98.2");
            await(() -> endpoint.count(1) == 1L, "The requested tune must reach the synthetic MCU");
            awaitUiBand(0, 98100);
            assertNull("Sending a tune command is not a confirmed station", catalog.find(0, 98200));
            closeManualTuning();
            assertNull("Closing must not save the unconfirmed requested frequency", catalog.find(0, 98200));
        });
        assertEquals("Unconfirmed tuning must not modify the station catalog", catalogBefore,
                context.getSharedPreferences("radio_plus_station_catalog", Context.MODE_PRIVATE).getAll());
        assertEquals("Manual catalog capture must not alter favorites", favoritesBefore,
                context.getSharedPreferences("radio_plus_favorites", Context.MODE_PRIVATE).getAll());
    }

    private void openManualTuningThroughMenu() {
        instrumentation.runOnMainSync(() -> assertTrue(activity.findViewById(R.id.auto_scan_button).performClick()));
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            int listId = activity.getResources().getIdentifier("select_dialog_listview", "id", "android");
            ListView choices = null;
            for (View root : WindowInspector.getGlobalWindowViews()) {
                ListView candidate = root.findViewById(listId);
                if (candidate != null && candidate.isShown()) choices = candidate;
            }
            assertNotNull("Manual tuning menu must open", choices);
            assertEquals("G5 only offers the verified manual workflow", 1, choices.getAdapter().getCount());
            assertEquals(activity.getString(R.string.tuning_manual), choices.getAdapter().getItem(0));
            assertTrue(choices.performItemClick(choices.getChildAt(0), 0, choices.getAdapter().getItemId(0)));
        });
        instrumentation.waitForIdleSync();
    }

    private void tuneManualInput(String frequency) {
        instrumentation.runOnMainSync(() -> {
            ((EditText) field(MainActivity.class, "manualTuningInput", activity)).setText(frequency);
            assertTrue(((AlertDialog) field(MainActivity.class, "manualTuningDialog", activity))
                    .getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        });
    }

    private void closeManualTuning() {
        instrumentation.runOnMainSync(() -> assertTrue(((AlertDialog)
                field(MainActivity.class, "manualTuningDialog", activity))
                .getButton(AlertDialog.BUTTON_NEGATIVE).performClick()));
        instrumentation.waitForIdleSync();
        assertNull(field(MainActivity.class, "manualTuningDialog", activity));
    }

    private void awaitManualCatalogCapture() {
        await(() -> {
            boolean[] captured = {false};
            instrumentation.runOnMainSync(() -> captured[0] = ((Integer)
                    field(MainActivity.class, "pendingManualCatalogFrequency", activity)) == -1);
            return captured[0];
        }, "A confirmed Tune must finish its pending catalog capture");
    }

    private static void assertStationMetadata(FavoriteStation actual, FavoriteStation expected) {
        assertNotNull(actual);
        assertEquals(expected.key(), actual.key());
        assertEquals("User station name must survive tuning and reopening", expected.name, actual.name);
        assertEquals("User logo token must survive tuning and reopening", expected.logo, actual.logo);
    }

    private void checkMcuTouchControls(RadioBackendProfile profile, boolean exerciseBands) throws Exception {
        assumeTrue("Window inspection requires API 29+", android.os.Build.VERSION.SDK_INT >= 29);
        K4811InteropTest.Endpoint endpoint = new K4811InteropTest.Endpoint();
        NwdRadioApi api = new NwdRadioApi(profile, endpoint, endpoint.audio.routing);
        withNwdTuner(profile, api, () -> {
            instrumentation.runOnMainSync(() -> {
                assertFalse(RadioApiFactory.selectedSupportsScanning());
                assertTrue(RadioApiFactory.selectedSupportsLocalMode());
                assertFalse(activity.findViewById(R.id.scan_button).isEnabled());
                assertTrue(activity.findViewById(R.id.local_button).isEnabled());
                assertTrue(activity.findViewById(R.id.auto_scan_button).isEnabled());
                assertTrue(activity.findViewById(R.id.auto_scan_button).performClick());
            });
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                int listId = activity.getResources().getIdentifier("select_dialog_listview", "id", "android");
                ListView choices = null;
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    ListView candidate = root.findViewById(listId);
                    if (candidate != null && candidate.isShown()) choices = candidate;
                }
                assertNotNull("MCU manual tuning must remain reachable", choices);
                assertEquals("Unverified automatic scan must not be offered", 1, choices.getAdapter().getCount());
                assertEquals(activity.getString(R.string.tuning_manual), choices.getAdapter().getItem(0));
                choices.performItemClick(choices.getChildAt(0), 0, choices.getAdapter().getItemId(0));
            });
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                assertTrue(((RadioButton) field(MainActivity.class, "manualFmChoice", activity)).isEnabled());
                assertTrue(((RadioButton) field(MainActivity.class, "manualAmChoice", activity)).isEnabled());
                assertTrue(((RadioButton) field(MainActivity.class, "manualLocalChoice", activity)).isEnabled());
                assertTrue(((RadioButton) field(MainActivity.class, "manualDxChoice", activity)).isEnabled());
                AlertDialog dialog = (AlertDialog) field(MainActivity.class, "manualTuningDialog", activity);
                TextView lower = findText(dialog.getWindow().getDecorView(), "◀  Seek lower");
                TextView higher = findText(dialog.getWindow().getDecorView(), "Seek higher  ▶");
                assertNotNull(lower); assertNotNull(higher);
                assertFalse(lower.isEnabled()); assertFalse(higher.isEnabled());
            });
            for (int command : new int[]{1, 3, 4, 5, 6, 7, 8}) {
                assertEquals("Opening controls must not mutate the MCU tuner", 0L, endpoint.count(command));
            }
            assertTrue("Opening controls must not change the audio source", endpoint.audio.sent.isEmpty());
            if (exerciseBands) {
                instrumentation.runOnMainSync(() -> {
                    RadioButton am = (RadioButton) field(MainActivity.class, "manualAmChoice", activity);
                    am.performClick();
                    assertTrue(am.isChecked());
                });
                awaitUiBand(3, 999);
                assertEquals(3, endpoint.band);
                assertEquals(999, endpoint.frequency);
                assertManualInput("999", false);
                assertEquals("Band selection already at the target must not tune again", 0L, endpoint.count(1));
                instrumentation.runOnMainSync(() -> {
                    ((EditText) field(MainActivity.class, "manualTuningInput", activity)).setText("900");
                    ((AlertDialog) field(MainActivity.class, "manualTuningDialog", activity))
                            .getButton(AlertDialog.BUTTON_POSITIVE).performClick();
                });
                awaitUiBand(3, 900);
                assertEquals(900, endpoint.lastTuneFrequency);
                assertEquals(1L, endpoint.count(1));
                instrumentation.runOnMainSync(() -> ((RadioButton)
                        field(MainActivity.class, "manualFmChoice", activity)).performClick());
                awaitUiBand(0, 98100);
                assertEquals(9810, endpoint.frequency);
                assertManualInput("98.1", true);
                instrumentation.runOnMainSync(() -> ((RadioButton)
                        field(MainActivity.class, "manualAmChoice", activity)).performClick());
                awaitUiBand(3, 900);
                assertManualInput("900", false);
                assertEquals("Only explicit 900 kHz tuning and later AM restoration write frequency",
                        2L, endpoint.count(1));
                for (int unrequested : new int[]{3, 4, 6, 7, 8, 27}) {
                    assertEquals("Band selection must not scan or change LOCAL/DX", 0L, endpoint.count(unrequested));
                }
                assertTrue("Already active G5 radio must not restart its audio source", endpoint.audio.sent.isEmpty());
            }
        });
    }

    private interface NwdUiAction { void run(NwdRadioInteropTest.Endpoint endpoint) throws Exception; }
    private interface NwdApiUiAction { void run() throws Exception; }

    private void withNwdTuner(NwdUiAction action) throws Exception {
        assumeTrue("Synthetic UI fixture is emulator-only", "ranchu".equals(android.os.Build.HARDWARE)
                || "goldfish".equals(android.os.Build.HARDWARE));
        NwdRadioInteropTest.Endpoint endpoint = new NwdRadioInteropTest.Endpoint();
        endpoint.audio.source = 4; endpoint.enforceBandCooldown = true;
        withNwdTuner(RadioBackendProfile.NWD_222, endpoint.api(), () -> action.run(endpoint));
    }

    private void withNwdTuner(RadioBackendProfile profile, NwdRadioApi api,
            NwdApiUiAction action) throws Exception {
        assumeTrue("Synthetic UI fixture is emulator-only", "ranchu".equals(android.os.Build.HARDWARE)
                || "goldfish".equals(android.os.Build.HARDWARE));
        Object client = field(MainActivity.class, "radioClient", activity);
        Field service = RadioServiceClient.class.getDeclaredField("service"); service.setAccessible(true);
        Field preview = MainActivity.class.getDeclaredField("debugPreview"); preview.setAccessible(true);
        Field latest = RadioApiFactory.class.getDeclaredField("latest"); latest.setAccessible(true);
        Field resolved = RadioApiFactory.class.getDeclaredField("resolvedNwd"); resolved.setAccessible(true);
        Object oldService = service.get(client), oldDetection = latest.get(null);
        Object oldResolved = resolved.get(null);
        boolean oldPreview = preview.getBoolean(activity);
        // The real manual dialog starts the playback service. Its APK discovery
        // would replace this synthetic profile with UNKNOWN on a stock emulator.
        // Bind passively first, then hold discovery while the fake UI endpoint is
        // installed. Playback-service routing is covered by its separate tests.
        AtomicBoolean playbackBound = new AtomicBoolean();
        ServiceConnection playbackConnection = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                playbackBound.set(true);
            }
            @Override public void onServiceDisconnected(ComponentName name) {
                playbackBound.set(false);
            }
        };
        boolean bindingHeld = context.bindService(new Intent(context, RadioPlaybackService.class)
                .setAction("android.media.browse.MediaBrowserService"), playbackConnection,
                Context.BIND_AUTO_CREATE);
        assertTrue("Passively bind the UI fixture's playback service", bindingHeld);
        Field inspecting = RadioPlaybackService.class.getDeclaredField("inspectingBackend");
        inspecting.setAccessible(true);
        Object[] playback = {null};
        boolean[] oldInspecting = {false};
        try {
            await(playbackBound::get, "Passive playback service binding must complete");
            instrumentation.runOnMainSync(() -> {
                playback[0] = field(RadioPlaybackService.class, "runningInstance", null);
                assertNotNull(playback[0]);
                try {
                    oldInspecting[0] = inspecting.getBoolean(playback[0]);
                    inspecting.setBoolean(playback[0], true);
                } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
            });
            service.set(client, api); preview.setBoolean(activity, false);
            latest.set(null, new RadioApiFactory.Detection(profile, "", "", ""));
            resolved.set(null, api);
            instrumentation.runOnMainSync(() -> {
                activity.onConnectionChanged(true, "Synthetic NWD test endpoint");
                activity.onStateChanged(new RadioServiceClient.RadioState(0, 98100, "", "", "",
                        false, false, false, false, false, false, false));
            });
            action.run();
        } finally {
            try {
                instrumentation.runOnMainSync(() -> {
                    AlertDialog manual = (AlertDialog) field(MainActivity.class, "manualTuningDialog", activity);
                    if (manual != null) manual.dismiss();
                });
                context.stopService(new Intent(context, RadioPlaybackService.class));
                context.unbindService(playbackConnection);
                bindingHeld = false;
                await(() -> field(RadioPlaybackService.class, "runningInstance", null) == null,
                        "Release UI test playback service");
            } finally {
                if (bindingHeld) context.unbindService(playbackConnection);
                if (playback[0] != null) inspecting.setBoolean(playback[0], oldInspecting[0]);
                service.set(client, oldService); preview.setBoolean(activity, oldPreview);
                latest.set(null, oldDetection);
                resolved.set(null, oldResolved);
            }
        }
    }

    private void awaitUiBand(int band, int frequency) {
        await(() -> {
            boolean[] matches = {false};
            instrumentation.runOnMainSync(() -> {
                RadioServiceClient.RadioState state = (RadioServiceClient.RadioState)
                        field(MainActivity.class, "currentState", activity);
                matches[0] = state != null && state.band == band && state.frequency == frequency
                        && (band < 3 ? "FM" : "AM").contentEquals(((Button) activity.findViewById(R.id.band_button)).getText());
            });
            return matches[0];
        }, "UI must display confirmed band/frequency " + band + ":" + frequency);
    }

    private void assertManualInput(String text, boolean fm) {
        instrumentation.runOnMainSync(() -> {
            assertEquals(text, ((EditText) field(MainActivity.class, "manualTuningInput", activity)).getText().toString());
            assertEquals(fm, ((RadioButton) field(MainActivity.class, "manualFmChoice", activity)).isChecked());
            assertEquals(!fm, ((RadioButton) field(MainActivity.class, "manualAmChoice", activity)).isChecked());
            assertTrue(((TextView) field(MainActivity.class, "manualTuningStatus", activity)).getText().toString()
                    .contains(fm ? "MHz" : "kHz"));
        });
    }

    @Test public void supportUsesDeviceRegionIndependentlyOfTranslation() {
        assertTrue(MainActivity.showSupportFor(Locale.forLanguageTag("fi-SE")));
        assertFalse(MainActivity.showSupportFor(Locale.forLanguageTag("en-FI")));
        assertFalse(MainActivity.showSupportFor(Locale.forLanguageTag("sv-AX")));
        assertFalse(MainActivity.showSupportFor(Locale.ENGLISH));
    }

    @Test public void unsupportedFirmwareHasALocalizedCloseButtonAndOnlyAppearsOnce() {
        for (String code : AppLanguage.codes()) {
            AppLanguage.set(context, code);
            Context localized = AppLanguage.wrap(context);
            String message = RadioApiFactory.unsupportedMessage(context);
            assertTrue(code, message.contains("GitHub") && message.contains("Radio+"));
            assertFalse(code, localized.getString(R.string.settings_close).isEmpty());
        }
        String message = activity.getString(R.string.backend_unrecognized);
        instrumentation.runOnMainSync(() -> activity.onUnsupportedRadio(message));
        instrumentation.waitForIdleSync();
        AlertDialog notice = (AlertDialog) field(MainActivity.class, "firmwareNotice", activity);
        assertNotNull(notice);
        instrumentation.runOnMainSync(() -> {
            assertEquals(message, ((TextView) notice.findViewById(android.R.id.message)).getText().toString());
            View close = notice.findViewById(R.id.firmware_close);
            assertEquals(activity.getString(R.string.settings_close), close.getContentDescription());
            assertTrue(close.performClick());
        });
        instrumentation.waitForIdleSync();
        assertFalse(notice.isShowing());
        instrumentation.runOnMainSync(() -> activity.onUnsupportedRadio(message));
        assertNull(field(MainActivity.class, "firmwareNotice", activity));
        assertNoPlayback();
    }

    @Test public void supportRequiresATapAndHandlesMissingBrowser() {
        assumeTrue(MainActivity.showSupportFor(Resources.getSystem().getConfiguration().getLocales().get(0)));
        browserMonitor = new BrowserMonitor();
        instrumentation.addMonitor(browserMonitor);
        openAboutThroughSettings();
        assertEquals(0, browserMonitor.launches);
        browserMonitor.unavailable = true;
        clickAboutButton(AlertDialog.BUTTON_NEUTRAL);
        assertTrue(about.isShowing());
        browserMonitor.unavailable = false;
        clickAboutButton(AlertDialog.BUTTON_NEUTRAL);
        assertEquals(2, browserMonitor.launches);
        assertEquals(Intent.ACTION_VIEW, browserMonitor.intent.getAction());
        assertEquals("https://ko-fi.com/edman01", browserMonitor.intent.getDataString());
        assertFalse(about.isShowing());
        assertNoPlayback();
    }

    @Test public void githubRequiresATapUsesCanonicalHttpsAndHandlesMissingBrowser() {
        browserMonitor = new BrowserMonitor();
        instrumentation.addMonitor(browserMonitor);
        openAboutThroughSettings();
        assertEquals("Opening About must not launch a browser", 0, browserMonitor.launches);
        browserMonitor.unavailable = true;
        clickAboutButton(AlertDialog.BUTTON_POSITIVE);
        assertEquals(1, browserMonitor.launches);
        assertTrue("Missing browser must leave About available", about.isShowing());
        assertSame(about, field(MainActivity.class, "aboutDialog", activity));
        browserMonitor.unavailable = false;
        clickAboutButton(AlertDialog.BUTTON_POSITIVE);
        assertEquals(2, browserMonitor.launches);
        assertEquals(Intent.ACTION_VIEW, browserMonitor.intent.getAction());
        assertEquals("https", browserMonitor.intent.getData().getScheme());
        assertEquals(PROJECT_URL, browserMonitor.intent.getDataString());
        assertFalse(about.isShowing());
        assertNull(field(MainActivity.class, "aboutDialog", activity));
        assertFalse(activity.isFinishing());
        assertNoPlayback();
    }

    @Test public void activityRecreationDismissesAndReleasesItsAboutDialog() {
        openAboutThroughSettings();
        MainActivity old = activity;
        AlertDialog oldAbout = about;
        MainActivity[] recreated = {null};
        instrumentation.runOnMainSync(old::recreate);
        await(() -> {
            instrumentation.runOnMainSync(() -> {
                for (Activity candidate : ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(Stage.RESUMED)) {
                    if (candidate instanceof MainActivity && candidate != old) {
                        recreated[0] = (MainActivity) candidate;
                    }
                }
            });
            return recreated[0] != null;
        }, "MainActivity must recreate");
        activity = recreated[0];
        instrumentation.waitForIdleSync();
        assertFalse(oldAbout.isShowing());
        assertNull(field(MainActivity.class, "aboutDialog", old));
        assertNull("Recreation must not reopen About", field(MainActivity.class, "aboutDialog", activity));
        openAboutThroughSettings();
        assertNotSame(oldAbout, about);
        assertNoPlayback();
    }

    @Test public void radioTextTogglePersistsAndOnlyHidesTheSecondLine() {
        instrumentation.runOnMainSync(() -> {
            TextView subtitle = activity.findViewById(R.id.radio_text);
            TextView title = activity.findViewById(R.id.station_text);
            String station = title.getText().toString();
            assertFalse(station.isEmpty());
            assertEquals(View.VISIBLE, subtitle.getVisibility());
            assertEquals("BEHM — Frida", subtitle.getText().toString());
            activity.findViewById(R.id.more_button).performClick();
            RadioSettingsDialog settings = (RadioSettingsDialog) field(
                    MainActivity.class, "settingsDialog", activity);
            settings.updateAf(true, false, false);
            Switch toggle = settings.findViewById(R.id.settings_radio_text);
            assertTrue(toggle.isChecked());
            toggle.performClick();
            assertFalse(RadioTextPreferences.isEnabled(context));
            assertEquals(View.GONE, subtitle.getVisibility());
            assertEquals(station, title.getText().toString());
            assertTrue(((Switch) settings.findViewById(R.id.settings_af)).isChecked());
            settings.dismiss();
            activity.finish();
        });
        instrumentation.waitForIdleSync();
        startPreview();
        instrumentation.runOnMainSync(() -> {
            TextView subtitle = activity.findViewById(R.id.radio_text);
            assertEquals(View.GONE, subtitle.getVisibility());
            activity.findViewById(R.id.more_button).performClick();
            RadioSettingsDialog settings = (RadioSettingsDialog) field(
                    MainActivity.class, "settingsDialog", activity);
            Switch toggle = settings.findViewById(R.id.settings_radio_text);
            assertFalse(toggle.isChecked());
            toggle.performClick();
            assertEquals(View.VISIBLE, subtitle.getVisibility());
            assertEquals("BEHM — Frida", subtitle.getText().toString());
            settings.dismiss();
            activity.onStateChanged(new RadioServiceClient.RadioState(
                    0, 98_100, "Radio Suomipop", "—", "Pop", true, true,
                    false, false, false, false, true));
            assertEquals(View.GONE, subtitle.getVisibility());
            assertEquals("", subtitle.getText().toString());
            assertFalse(((TextView) activity.findViewById(R.id.station_text)).getText().toString().isEmpty());
        });
        assertNoPlayback();
    }

    @Test public void autoStartLabelAndSwitchStayInSyncForRowAndDirectTaps() {
        boolean initial = AutoStartPreferences.isEnabled(context);
        try {
            AutoStartPreferences.setEnabled(context, false);
            instrumentation.runOnMainSync(() -> activity.findViewById(R.id.more_button).performClick());
            instrumentation.waitForIdleSync();
            RadioSettingsDialog settings = (RadioSettingsDialog) field(MainActivity.class, "settingsDialog", activity);
            instrumentation.runOnMainSync(() -> {
                Switch toggle = settings.findViewById(R.id.settings_auto_start);
                TextView state = settings.findViewById(R.id.settings_auto_start_state);
                View info = settings.findViewById(R.id.settings_sensitivity_info);
                assertNotNull(info);
                assertEquals("Info and switch must share a centerline", centerX(info), centerX(toggle), 1f);
                assertFalse(toggle.isChecked());
                assertEquals(activity.getString(R.string.settings_toggle_off), state.getText().toString());
                int offThumbX = assertSwitchIsDrawn(toggle, Color.rgb(99, 118, 135), Color.rgb(240, 243, 247));
                assertTrue(((View) state.getParent()).performClick());
                assertTrue(toggle.isChecked());
                assertTrue(AutoStartPreferences.isEnabled(context));
                assertEquals(activity.getString(R.string.settings_toggle_on), state.getText().toString());
                int onThumbX = assertSwitchIsDrawn(toggle, activity.getColor(R.color.accent), Color.rgb(9, 38, 49));
                assertTrue("The visible thumb must move", Math.abs(onThumbX - offThumbX) > toggle.getWidth() / 4);
                toggle.performClick();
                assertFalse(toggle.isChecked());
                assertFalse(AutoStartPreferences.isEnabled(context));
                assertEquals(activity.getString(R.string.settings_toggle_off), state.getText().toString());
            });
        } finally { AutoStartPreferences.setEnabled(context, initial); }
        assertNoPlayback();
    }

    @Test public void autoStartNoticesAreLocalizedAndOnlyTheJunsunHintNamesTheBrand() {
        for (String lang : AppLanguage.codes()) {
            AppLanguage.set(context, lang);
            Context localized = AppLanguage.wrap(context);
            String generic = localized.getString(AutoStartNotice.messageId(true, "alps", "alps", "V7"));
            String hint = localized.getString(AutoStartNotice.messageId(true, "Junsun", "alps", "V7"));
            String off = localized.getString(AutoStartNotice.messageId(false, "Junsun", null, null));
            assertFalse(lang, generic.trim().isEmpty());
            assertFalse(lang, generic.contains("Junsun"));
            assertFalse(lang, off.contains("Junsun"));
            assertTrue(lang, hint.contains("Junsun") && hint.contains("Empty"));
            assertNotEquals(lang, generic, off);
            if ("fi".equals(lang)) assertEquals("Automaattikäynnistys päällä", generic);
            if ("en".equals(lang)) assertEquals("Auto-start enabled", generic);
        }
    }

    @Test public void stockEmulatorShowsGenericToastWhenAutoStartIsEnabled() throws Exception {
        boolean initial = AutoStartPreferences.isEnabled(context);
        try {
            AutoStartPreferences.setEnabled(context, false);
            instrumentation.runOnMainSync(() -> activity.findViewById(R.id.more_button).performClick());
            instrumentation.waitForIdleSync();
            RadioSettingsDialog settings = (RadioSettingsDialog) field(MainActivity.class, "settingsDialog", activity);
            android.app.UiAutomation ui = instrumentation.getUiAutomation();
            String expected = activity.getString(R.string.settings_auto_start_enabled);
            AccessibilityEvent toast = ui.executeAndWaitForEvent(
                    () -> instrumentation.runOnMainSync(() -> settings.findViewById(R.id.settings_auto_start).performClick()),
                    event -> event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED
                            && event.getText().stream().anyMatch(expected::contentEquals), 5_000);
            toast.recycle();
            assertTrue(AutoStartPreferences.isEnabled(context));
        } finally {
            AutoStartPreferences.setEnabled(context, initial);
        }
        assertNoPlayback();
    }

    private static float centerX(View view) {
        int[] location = new int[2]; view.getLocationOnScreen(location);
        return location[0] + view.getWidth() / 2f;
    }

    private static int assertSwitchIsDrawn(Switch toggle, int trackColor, int thumbColor) {
        toggle.jumpDrawablesToCurrentState();
        Bitmap image = Bitmap.createBitmap(toggle.getWidth(), toggle.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            toggle.draw(new Canvas(image));
            int trackPixels = 0, thumbPixels = 0, thumbX = 0;
            Rect knob = new Rect();
            for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
                int pixel = image.getPixel(x, y);
                if (pixel == trackColor) trackPixels++;
                if (pixel == thumbColor) {
                    thumbPixels++; thumbX += x;
                    knob.union(x, y, x + 1, y + 1);
                }
            }
            assertTrue("Track must be visible inside the control", trackPixels > 5);
            assertTrue("Thumb must be visible inside the control", thumbPixels > 5);
            // The thumb must be surrounded by track, even at either end of its travel.
            int gap = Math.max(1, Math.round(2 * toggle.getResources().getDisplayMetrics().density));
            int cx = knob.centerX(), cy = knob.centerY();
            int[][] rim = {{knob.left - gap, cy}, {knob.right - 1 + gap, cy},
                    {cx, knob.top - gap}, {cx, knob.bottom - 1 + gap}};
            for (int[] point : rim) {
                int x = point[0], y = point[1];
                assertTrue("Rim falls outside the switch", x >= 0 && x < image.getWidth()
                        && y >= 0 && y < image.getHeight());
                int color = image.getPixel(x, y);
                assertTrue("Track rim missing at (" + x + ", " + y + ") when checked=" + toggle.isChecked(),
                        color == trackColor || (!toggle.isChecked() && color == Color.rgb(155, 173, 188)));
            }
            return thumbX / thumbPixels;
        } finally { image.recycle(); }
    }

    @Test public void sensitivityOnlyOffersAChoiceWithCurrentSupportedReadback() throws Exception {
        assumeTrue("Window inspection requires API 29+", android.os.Build.VERSION.SDK_INT >= 29);
        Field latest = RadioApiFactory.class.getDeclaredField("latest"); latest.setAccessible(true);
        Object previous = latest.get(null);
        try {
            latest.set(null, new RadioApiFactory.Detection(RadioBackendProfile.UNKNOWN, "", "", ""));
            instrumentation.runOnMainSync(() -> activity.findViewById(R.id.more_button).performClick());
            instrumentation.waitForIdleSync();
            RadioSettingsDialog settings = (RadioSettingsDialog) field(MainActivity.class, "settingsDialog", activity);
            instrumentation.runOnMainSync(() -> {
                View row = settings.findViewById(R.id.settings_sensitivity);
                assertNotNull(row.findViewById(R.id.settings_sensitivity_info));
                assertNull(findText(row, "›"));
                assertTrue(row.getContentDescription().toString().contains(activity.getString(R.string.settings_more_info)));
            });
            clickSettingsAction(settings, R.id.settings_sensitivity);
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (findText(root, activity.getString(R.string.settings_sensitivity_requirement)) != null) {
                        Button close = root.findViewById(android.R.id.button1);
                        assertNotNull(close);
                        assertTrue(close.performClick());
                        return;
                    }
                }
                fail("Unavailable sensitivity should explain the requirement");
            });
            latest.set(null, new RadioApiFactory.Detection(RadioBackendProfile.HCN_CURRENT_31, "", "", ""));
            Method pending = MainActivity.class.getDeclaredMethod("awaitLocalModeConfirmation", boolean.class);
            pending.setAccessible(true);
            instrumentation.runOnMainSync(() -> {
                activity.onConnectionChanged(false, "");
                activity.onStateChanged(sensitivityState(true)); // late state from the disconnected session
                activity.onConnectionChanged(true, "");
                assertNotNull(settings.findViewById(R.id.settings_sensitivity_info));
                activity.onStateChanged(sensitivityState(false));
                View row = settings.findViewById(R.id.settings_sensitivity);
                assertNull(row.findViewById(R.id.settings_sensitivity_info));
                assertNotNull(findText(row, "›"));
                assertNotNull(findText(row, activity.getString(R.string.settings_dx)));
                activity.onStateChanged(sensitivityState(true));
                assertNotNull(findText(settings.findViewById(R.id.settings_sensitivity), activity.getString(R.string.settings_local)));
                invokeUi(pending, false);
                String dx = activity.getString(R.string.settings_dx);
                assertNotNull(findText(settings.findViewById(R.id.settings_sensitivity), dx + "…"));
                activity.onStateChanged(sensitivityState(true)); // stale poll
                assertNotNull(findText(settings.findViewById(R.id.settings_sensitivity), dx + "…"));
                activity.onStateChanged(sensitivityState(false)); // OEM confirmation
                assertNotNull(findText(settings.findViewById(R.id.settings_sensitivity), dx));
            });
            clickSettingsAction(settings, R.id.settings_sensitivity);
            clickChildBack();
            instrumentation.runOnMainSync(() -> {
                View chevron = findText(settings.findViewById(R.id.settings_sensitivity), "›");
                assertNotNull(chevron);
                assertEquals(centerX(settings.findViewById(R.id.settings_auto_start)), centerX(chevron), 1f);
            });
            instrumentation.runOnMainSync(() -> {
                activity.onConnectionChanged(false, "");
                assertNotNull(settings.findViewById(R.id.settings_sensitivity_info));
            });
        } finally { latest.set(null, previous); }
        assertNoPlayback();
    }

    private static RadioServiceClient.RadioState sensitivityState(boolean local) {
        return new RadioServiceClient.RadioState(0, 98100, "", "", "", false, false, local,
                false, false, false, false);
    }

    @Test public void fullScreenIsOptInAndCanBeReversedFromAppearance() {
        assertFalse(DisplayPreferences.fullScreen(context));
        assertEquals(1f, DisplayPreferences.scale(context), 0f);
        instrumentation.runOnMainSync(() -> activity.findViewById(R.id.more_button).performClick());
        instrumentation.waitForIdleSync();
        RadioSettingsDialog settings = (RadioSettingsDialog) field(MainActivity.class,
                "settingsDialog", activity);
        instrumentation.runOnMainSync(() -> {
            settings.showAppearance();
            View header = activity.findViewById(R.id.header_backdrop);
            int withDivider = headerBlueAt(header, 0, 1.5f);
            Switch toggle = settings.findViewById(R.id.settings_full_screen);
            assertFalse(toggle.isChecked());
            toggle.performClick();
            assertTrue(DisplayPreferences.fullScreen(context));
            int top = headerBlueAt(header, 0, 1.5f);
            assertTrue("The divider disappears", top < withDivider);
            assertEquals("No shadow stripe at the top", headerBlueAt(header, 0, 14f), top, 4);
            assertTrue("The station glow remains", headerBlueAt(header, header.getWidth() / 2, 60f)
                    > headerBlueAt(header, 0, 60f));
            settings.showAppearance();
            toggle = settings.findViewById(R.id.settings_full_screen);
            assertTrue(toggle.isChecked());
            toggle.performClick();
            assertFalse(DisplayPreferences.fullScreen(context));
            assertEquals(withDivider, headerBlueAt(header, 0, 1.5f));
        });
        assertNoPlayback();
    }

    private static int headerBlueAt(View header, int x, float yDp) {
        int y = (int) (yDp * header.getResources().getDisplayMetrics().density);
        Bitmap sample = Bitmap.createBitmap(1, y + 1, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(sample);
            canvas.translate(-x, 0);
            header.draw(canvas);
            return Color.blue(sample.getPixel(0, y));
        } finally {
            sample.recycle();
        }
    }

    @Test public void visibleBackButtonsReturnToSettingsThenRadioWithoutStartingPlayback() throws Exception {
        assumeTrue("Window inspection requires API 29+", android.os.Build.VERSION.SDK_INT >= 29);
        openAboutThroughSettings();
        RadioSettingsDialog settings = (RadioSettingsDialog) field(MainActivity.class,
                "settingsDialog", activity);
        clickAboutButton(AlertDialog.BUTTON_NEGATIVE);
        assertNull("Steering now lives under Troubleshooting", settings.findViewById(R.id.settings_steering));
        assertNull(findText(settings.getWindow().getDecorView(), activity.getString(R.string.settings_general_hint)));
        for (int id : new int[]{R.id.settings_language, R.id.settings_text_size, R.id.settings_help}) {
            instrumentation.runOnMainSync(() -> {
                if (id == R.id.settings_text_size) settings.showAppearance();
                else settings.showGeneral();
            });
            instrumentation.waitForIdleSync();
            clickSettingsAction(settings, id);
            if (id == R.id.settings_help) {
                TroubleshootingDialog help = helpMenu();
                instrumentation.runOnMainSync(() -> {
                    View row = help.findViewById(R.id.settings_steering);
                    assertNotNull(findText(row, activity.getString(R.string.settings_steering)));
                    assertTrue(row.performClick());
                });
                instrumentation.waitForIdleSync();
                clickChildBack();
                assertSame(help, helpMenu());
                clickHelpBack(help);
            } else {
                clickChildBack();
            }
            assertTrue("Child Back returns to settings", settings.isShowing());
            assertNotNull("Back preserves the category that opened the dialog",
                    settings.findViewById(id == R.id.settings_text_size ? R.id.settings_theme : R.id.settings_language));
        }
        instrumentation.runOnMainSync(() -> {
            TextView radio = findText(settings.getWindow().getDecorView(),
                    activity.getString(R.string.settings_radio));
            assertNotNull(radio);
            assertTrue(radio.performClick());
        });
        instrumentation.waitForIdleSync();
        // LOCAL/DX is intentionally disabled until a supported HCN profile is detected.
        Field latest = RadioApiFactory.class.getDeclaredField("latest"); latest.setAccessible(true);
        Object previousProfile = latest.get(null);
        try {
            latest.set(null, new RadioApiFactory.Detection(RadioBackendProfile.HCN_CURRENT_31, "", "", ""));
            instrumentation.runOnMainSync(() -> activity.onStateChanged(sensitivityState(false)));
            clickSettingsAction(settings, R.id.settings_sensitivity);
            clickChildBack();
        } finally { latest.set(null, previousProfile); }
        assertTrue(settings.isShowing());
        assertNotNull("Radio category preserved", settings.findViewById(R.id.settings_sensitivity));
        instrumentation.runOnMainSync(() -> {
            android.widget.ImageButton back = settings.findViewById(R.id.settings_close);
            assertEquals(activity.getString(R.string.settings_navigate_back), back.getContentDescription());
            assertNotNull(back.getDrawable());
            int min = Math.round(48 * activity.getResources().getDisplayMetrics().density);
            assertTrue(back.getWidth() >= min && back.getHeight() >= min);
            TextView title = findText(settings.getWindow().getDecorView(), activity.getString(R.string.action_setup));
            assertNotNull(title);
            assertTrue("Back must be before the settings title", back.getRight() < title.getLeft());
            assertTextFits(title);
            assertTrue(back.performClick());
        });
        instrumentation.waitForIdleSync();
        assertFalse("Root Back returns to radio", settings.isShowing());
        assertFalse(activity.isFinishing());
        assertNoPlayback();
    }

    private void clickSettingsAction(RadioSettingsDialog settings, int id) {
        instrumentation.runOnMainSync(() -> {
            View action = settings.findViewById(id);
            assertNotNull(action);
            action.requestRectangleOnScreen(new Rect(0, 0, action.getWidth(), action.getHeight()), true);
        });
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            View action = settings.findViewById(id);
            assertTrue("Settings action must be visible", action.getGlobalVisibleRect(new Rect()));
            assertTrue(action.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private TroubleshootingDialog helpMenu() {
        TroubleshootingDialog help = (TroubleshootingDialog) field(MainActivity.class, "helpDialog", activity);
        assertNotNull(help);
        assertTrue(help.isShowing());
        return help;
    }

    private void clickHelpBack(TroubleshootingDialog help) {
        instrumentation.runOnMainSync(() -> {
            View back = help.findViewById(R.id.help_back);
            assertEquals(activity.getString(R.string.settings_navigate_back), back.getContentDescription());
            Rect bounds = new Rect();
            assertTrue(back.getGlobalVisibleRect(bounds));
            int min = Math.round(48 * activity.getResources().getDisplayMetrics().density);
            assertTrue(bounds.width() >= min && bounds.height() >= min);
            assertTrue(back.performClick());
        });
        instrumentation.waitForIdleSync();
        assertFalse(help.isShowing());
        assertNull(field(MainActivity.class, "helpDialog", activity));
    }

    private void clickChildBack() {
        instrumentation.runOnMainSync(() -> {
            Button back = null;
            for (View root : WindowInspector.getGlobalWindowViews()) {
                Button candidate = root.findViewById(android.R.id.button2);
                if (candidate != null && candidate.isShown()) back = candidate;
            }
            assertNotNull("Visible child Back button", back);
            assertEquals(activity.getString(R.string.settings_back), back.getText().toString());
            assertTextFits(back);
            assertTrue(back.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void startPreview() {
        activity = (MainActivity) instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra("preview", true));
        instrumentation.waitForIdleSync();
        assertTrue((Boolean) field(MainActivity.class, "debugPreview", activity));
    }

    private void openAboutThroughSettings() {
        instrumentation.runOnMainSync(() -> assertTrue(activity.findViewById(R.id.more_button).performClick()));
        instrumentation.waitForIdleSync();
        RadioSettingsDialog settings = (RadioSettingsDialog) field(MainActivity.class, "settingsDialog", activity);
        assertNotNull(settings);
        instrumentation.runOnMainSync(() -> {
            TextView general = findText(settings.getWindow().getDecorView(), activity.getString(R.string.settings_general));
            assertNotNull("General category", general);
            assertTrue(general.performClick());
        });
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            View action = settings.findViewById(R.id.settings_about);
            assertNotNull("About entry belongs to General", action);
            action.requestRectangleOnScreen(new Rect(0, 0, action.getWidth(), action.getHeight()), true);
        });
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            View action = settings.findViewById(R.id.settings_about);
            assertTrue("About entry must be reachable by scrolling", action.getGlobalVisibleRect(new Rect()));
            assertTrue(action.performClick());
            about = (AlertDialog) field(MainActivity.class, "aboutDialog", activity);
        });
        assertNotNull(about);
        instrumentation.waitForIdleSync();
        await(() -> {
            boolean[] laidOut = {false};
            instrumentation.runOnMainSync(() -> {
                TextView message = about.findViewById(android.R.id.message);
                laidOut[0] = about.isShowing() && message != null && message.getLayout() != null
                        && about.getButton(AlertDialog.BUTTON_POSITIVE).getWidth() > 0;
            });
            return laidOut[0];
        }, "About must be laid out");
        assertTrue("Settings remains available behind About", settings.isShowing());
    }

    private void clickAboutButton(int which) {
        instrumentation.runOnMainSync(() -> assertTrue(about.getButton(which).performClick()));
        instrumentation.waitForIdleSync();
    }

    private void assertNoPlayback() {
        // System UI may passively bind the media browser between tests. A live
        // service is not playback; verify the actual no-audio/no-tuner invariant.
        assertFalse("About must not request playback", RadioPlaybackService.isPlaybackRequested());
        Object service = field(RadioPlaybackService.class, "runningInstance", null);
        if (service != null) {
            assertNull("About must not attach the tuner", field(RadioPlaybackService.class, "radio", service));
            assertEquals("not-requested", field(RadioPlaybackService.class, "routingPulseStatus", service));
        }
    }

    private static void assertTextFits(TextView text) {
        Layout layout = text.getLayout();
        assertNotNull("Text must have a layout: " + text.getText(), layout);
        assertTrue("Text height: " + text.getText(), layout.getHeight() <= text.getHeight()
                - text.getCompoundPaddingTop() - text.getCompoundPaddingBottom() + 2);
        for (int line = 0; line < layout.getLineCount(); line++) {
            assertEquals("Text ellipsis: " + text.getText(), 0, layout.getEllipsisCount(line));
            // Android counts invisible trailing spaces at soft wraps in getLineWidth().
            assertTrue("Text width: " + text.getText(), layout.getLineMax(line) <= layout.getWidth() + 2);
        }
    }

    private static TextView findText(View view, String label) {
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText())) return (TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                TextView match = findText(group.getChildAt(index), label);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static final class BrowserMonitor extends Instrumentation.ActivityMonitor {
        volatile int launches;
        volatile boolean unavailable;
        volatile Intent intent;

        @Override public Instrumentation.ActivityResult onStartActivity(Intent launched) {
            intent = new Intent(launched);
            launches++;
            if (unavailable) throw new ActivityNotFoundException("Test fixture: browser unavailable");
            // Block every start while installed, including unexpected non-browser intents.
            return new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null);
        }
    }

    private static void await(BooleanSupplier condition, String message) {
        long deadline = SystemClock.elapsedRealtime() + 5_000L;
        while (!condition.getAsBoolean() && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(20L);
        assertTrue(message, condition.getAsBoolean());
    }

    private static Object field(Class<?> type, String name, Object target) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException error) { throw new AssertionError(name, error); }
    }

    private static boolean hasVendorFramework() {
        for (String name : new String[]{"android.radio.RadioPlayer", "android.sourceservice.SourceInfo"}) {
            try { Class.forName(name); return true; }
            catch (ClassNotFoundException ignored) { /* Stock emulator only. */ }
        }
        return false;
    }

    private void restorePreferences(String name, Map<String, ?> values) {
        SharedPreferences.Editor editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear();
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (value instanceof String) editor.putString(key, (String) value);
            else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
            else if (value instanceof Integer) editor.putInt(key, (Integer) value);
            else if (value instanceof Long) editor.putLong(key, (Long) value);
            else if (value instanceof Float) editor.putFloat(key, (Float) value);
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked") Set<String> strings = (Set<String>) value;
                editor.putStringSet(key, new HashSet<>(strings));
            } else throw new AssertionError("Unsupported preference type: " + key);
        }
        assertTrue("Restore preferences: " + name, editor.commit());
    }
}
