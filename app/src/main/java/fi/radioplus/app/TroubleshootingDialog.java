package fi.radioplus.app;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.IntSupplier;

/** Entry points only. The existing diagnostic dialogs still own their actions. */
final class TroubleshootingDialog extends Dialog {
    private final Activity activity;
    private final LinearLayout actions;
    private final int accent;
    private final boolean compact;
    private final IntSupplier steeringHint;
    private final View steering;
    private final View test;
    private final Runnable refreshTest = this::updateTest;

    TroubleshootingDialog(Activity activity, IntSupplier steeringHint, Runnable openSteering,
            Runnable openTest, Runnable openInfo, Runnable exportLog) {
        super(activity, R.style.RadioDialogTheme);
        this.activity = activity;
        this.steeringHint = steeringHint;
        accent = new RadioPalette(activity).menuAccent;
        View viewport = activity.findViewById(android.R.id.content);
        float density = activity.getResources().getDisplayMetrics().density;
        compact = viewport.getHeight() < 440 * density;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setTitle(R.string.help_title);
        setContentView(R.layout.dialog_troubleshooting);
        if (android.os.Build.VERSION.SDK_INT >= 28) findViewById(R.id.help_heading).setAccessibilityHeading(true);
        findViewById(R.id.help_back).setOnClickListener(v -> dismiss());
        actions = findViewById(R.id.help_actions);
        steering = addRow(R.id.settings_steering, R.drawable.ic_help_steering,
                R.string.settings_steering, steeringHint.getAsInt(), openSteering);
        test = addRow(R.id.help_test, R.drawable.ic_help_test,
                R.string.steering_test_buttons, R.string.help_test_hint, () -> {
                    dismiss();
                    openTest.run();
                });
        addRow(R.id.help_device, R.drawable.ic_help_radio,
                R.string.help_device, R.string.help_device_hint, openInfo);
        if (BuildConfig.REGLINK_STOCK_ASSISTED) {
            addRow(R.id.help_export, R.drawable.ic_help_export,
                    R.string.support_log_export, R.string.help_export_hint, exportLog);
        }
        Window window = getWindow();
        if (window != null) {
            int width = Math.min(Math.round(740 * density), viewport.getWidth() - Math.round(28 * density));
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(Math.max(1, width), LinearLayout.LayoutParams.WRAP_CONTENT);
            window.setDimAmount(.72f);
        }
    }

    private View addRow(int id, int icon, int title, int hint, Runnable action) {
        View view = getLayoutInflater().inflate(R.layout.row_troubleshooting, actions, false);
        view.setId(id);
        if (compact) view.findViewById(R.id.help_content).setMinimumHeight(
                Math.round(68 * activity.getResources().getDisplayMetrics().density));
        if (actions.getChildCount() == 0) view.findViewById(R.id.help_divider).setVisibility(View.GONE);
        ImageView symbol = view.findViewById(android.R.id.icon);
        symbol.setImageResource(icon);
        symbol.setColorFilter(accent);
        ((TextView) view.findViewById(android.R.id.text1)).setText(title);
        ((TextView) view.findViewById(android.R.id.text2)).setText(hint);
        view.setOnClickListener(v -> action.run());
        actions.addView(view);
        return view;
    }

    // A field test can finish while this menu remains open.
    private void updateTest() {
        test.removeCallbacks(refreshTest);
        boolean active = WheelFieldTrace.INSTANCE.active();
        if (active && test.hasWindowFocus()) test.postDelayed(refreshTest, 1000);
        if (test.isActivated() == active) return;
        test.setActivated(active);
        ((TextView) test.findViewById(android.R.id.text1)).setText(
                active ? R.string.wheel_field_stop : R.string.steering_test_buttons);
        ((TextView) test.findViewById(android.R.id.text2)).setText(
                active ? R.string.help_test_active_hint : R.string.help_test_hint);
        test.findViewById(R.id.help_chevron).setVisibility(active ? View.INVISIBLE : View.VISIBLE);
    }

    @Override protected void onStart() {
        super.onStart();
        // Show the correct action even before the window receives focus.
        if (BuildConfig.REGLINK_STOCK_ASSISTED) updateTest();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) {
            DisplayPreferences.applyBars(getWindow(), DisplayPreferences.fullScreen(activity));
            ((TextView) steering.findViewById(android.R.id.text2)).setText(steeringHint.getAsInt());
            if (BuildConfig.REGLINK_STOCK_ASSISTED) updateTest();
        } else {
            test.removeCallbacks(refreshTest);
        }
    }

    @Override protected void onStop() {
        test.removeCallbacks(refreshTest);
        super.onStop();
    }
}
