package fi.radioplus.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.ImageButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** Landscape settings with a stable category rail and large, descriptive controls. */
final class RadioSettingsDialog extends Dialog {
    interface Listener {
        void onLanguage();
        default void onTextSize() { }
        default void onFullScreenChanged(boolean enabled) { }
        void onSensitivity();
        void onAbout();
        default void onHelp() { }
        void onAutoStartChanged(boolean enabled);
        default void onRadioTextChanged(boolean enabled) { }
        default void onAfChanged(boolean enabled) { }
        default void onFactoryRadio() { }
    }

    private static final int WHITE = Color.rgb(240, 243, 247);
    private static final int MUTED = Color.rgb(160, 173, 189);
    private static final int PANEL = Color.rgb(23, 31, 42);
    private final Activity activity;
    private final Listener listener;
    private Boolean localMode;
    private boolean localModePending;
    private Boolean af;
    private boolean afPending, factoryAf;
    private int selectedCategory;
    private final LinearLayout content;
    private final TextView[] categories = new TextView[2];
    private final int accent;
    private final boolean compact;

    RadioSettingsDialog(Activity activity, Boolean localMode, Listener listener) {
        super(activity, R.style.RadioDialogTheme);
        this.activity = activity;
        this.listener = listener;
        this.localMode = localMode;
        accent = activity.getColor(R.color.accent);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        View viewport = activity.findViewById(android.R.id.content);
        int availableWidth = viewport.getWidth();
        int availableHeight = viewport.getHeight();
        if (availableWidth <= 0 || availableHeight <= 0) {
            availableWidth = activity.getResources().getDisplayMetrics().widthPixels;
            availableHeight = activity.getResources().getDisplayMetrics().heightPixels;
        }
        Rect visible = new Rect();
        activity.getWindow().getDecorView().getWindowVisibleDisplayFrame(visible);
        if (!visible.isEmpty()) {
            availableWidth = Math.min(availableWidth, visible.width());
            availableHeight = Math.min(availableHeight, visible.height());
        }
        int width = Math.max(1, Math.min(dp(1120), availableWidth - dp(32)));
        // Leave room for both AF and RadioText on 720p head units.
        int height = Math.max(1, Math.min(dp(624), availableHeight - dp(24)));
        compact = height < dp(460);
        boolean landscape = width >= dp(620);
        LinearLayout root = column();
        root.setPadding(dp(20), dp(16), dp(20), dp(16));
        root.setBackground(shape(Color.rgb(12, 18, 27), Color.rgb(62, 75, 92), 12));
        LinearLayout header = row();
        ImageButton back = new ImageButton(activity);
        back.setId(R.id.settings_close);
        back.setContentDescription(activity.getString(R.string.settings_navigate_back));
        back.setImageResource(R.drawable.ic_settings_back);
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setPadding(0, 0, 0, 0);
        back.setStateListAnimator(null);
        back.setElevation(0f);
        StateListDrawable backBackground = new StateListDrawable();
        backBackground.addState(new int[]{android.R.attr.state_pressed}, shape(PANEL, accent, 8));
        backBackground.addState(new int[]{android.R.attr.state_focused}, shape(PANEL, accent, 8));
        backBackground.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        back.setBackground(backBackground);
        back.setOnClickListener(v -> dismiss());
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(dp(52), dp(52));
        backParams.setMarginEnd(dp(8));
        header.addView(back, backParams);
        TextView title = text(R.string.action_setup, 28, WHITE);
        title.setTypeface(null, Typeface.BOLD);
        heading(title);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(52), 1));
        root.addView(header);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(-1, dp(1));
        dividerParams.topMargin = dp(16);
        root.addView(line(), dividerParams);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        body.setPadding(0, dp(16), 0, 0);
        LinearLayout rail = new LinearLayout(activity);
        rail.setOrientation(landscape ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        int[] labels = {R.string.settings_radio, R.string.settings_general};
        for (int i = 0; i < labels.length; i++) {
            final int page = i;
            TextView tab = text(labels[i], landscape ? 23 : 20, MUTED);
            // Longer category names can wrap at larger app and system text sizes.
            tab.setMinHeight(dp(64));
            tab.setPaddingRelative(dp(16), 0, dp(12), 0);
            tab.setBackground(categoryBackground());
            tab.setFocusable(true);
            tab.setOnClickListener(v -> showCategory(page));
            LinearLayout.LayoutParams params = landscape
                    ? new LinearLayout.LayoutParams(-1, -2)
                    : new LinearLayout.LayoutParams(0, -2, 1);
            params.bottomMargin = dp(10);
            rail.addView(tab, params);
            categories[i] = tab;
        }
        if (landscape) {
            ScrollView railScroll = new ScrollView(activity);
            railScroll.addView(rail);
            body.addView(railScroll, new LinearLayout.LayoutParams(
                    Math.min(dp(210), width / 4), -1));
        } else {
            body.addView(rail, new LinearLayout.LayoutParams(-1, -2));
        }
        ScrollView scroll = new ScrollView(activity);
        scroll.setClipToPadding(false);
        scroll.setPaddingRelative(landscape ? dp(24) : 0, 0, 0, dp(4));
        content = column();
        scroll.addView(content);
        body.addView(scroll, landscape ? new LinearLayout.LayoutParams(0, -1, 1)
                : new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        showCategory(0);
        setCanceledOnTouchOutside(false);
        Window window = getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0.84f);
            window.setLayout(width, height);
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) DisplayPreferences.applyBars(getWindow(), DisplayPreferences.fullScreen(activity));
    }

    private void showCategory(int index) {
        selectedCategory = index;
        for (int i = 0; i < categories.length; i++) {
            categories[i].setSelected(i == index);
            categories[i].setTextColor(i == index ? accent : MUTED);
            categories[i].setTypeface(null, i == index ? Typeface.BOLD : Typeface.NORMAL);
        }
        content.removeAllViews();
        if (index == 0) {
            section(R.string.settings_playback, R.string.settings_playback_hint);
            addToggle(R.id.settings_auto_start, R.string.settings_auto_start,
                    R.string.settings_auto_start_hint, AutoStartPreferences.isEnabled(activity),
                    listener::onAutoStartChanged);
            int sensitivity = localMode == null ? R.string.settings_unknown
                    : localMode ? R.string.settings_local : R.string.settings_dx;
            addAction(R.id.settings_sensitivity, R.string.settings_sensitivity,
                    activity.getString(sensitivity) + (localModePending ? "…" : ""),
                    listener::onSensitivity, localMode == null);
            if (factoryAf) {
                addAction(R.id.settings_af, R.string.af_title, R.string.af_factory, listener::onFactoryRadio);
            } else if (af != null) {
                addToggle(R.id.settings_af, R.string.af_title, R.string.af_hint, af, listener::onAfChanged);
            }
            addToggle(R.id.settings_radio_text, R.string.settings_radio_text,
                    R.string.settings_radio_text_hint, RadioTextPreferences.isEnabled(activity),
                    listener::onRadioTextChanged);
        } else {
            section(R.string.settings_general, 0);
            addAction(R.id.settings_language, R.string.settings_language,
                    AppLanguage.displayName(activity),
                    listener::onLanguage);
            addAction(R.id.settings_text_size, R.string.settings_text_size,
                    DisplayPreferences.sizeLabels(activity)[DisplayPreferences.selectedSize(activity)],
                    listener::onTextSize);
            addToggle(R.id.settings_full_screen, R.string.settings_full_screen,
                    R.string.settings_full_screen_hint, DisplayPreferences.fullScreen(activity),
                    enabled -> {
                        listener.onFullScreenChanged(enabled);
                        DisplayPreferences.applyBars(getWindow(), enabled);
                    });
            addAction(R.id.settings_about, R.string.settings_about,
                    activity.getString(R.string.about_version, BuildConfig.VERSION_NAME),
                    listener::onAbout);
            addAction(R.id.settings_help, R.string.help_title, "", listener::onHelp);
        }
    }

    void updateLocalMode(Boolean mode, boolean pending) {
        if (java.util.Objects.equals(localMode, mode) && localModePending == pending) return;
        localMode = mode;
        localModePending = pending;
        if (selectedCategory == 0) showCategory(0);
    }

    void showGeneral() { showCategory(1); }

    void setLanguageSummary(String language) {
        View row = findViewById(R.id.settings_language);
        if (row != null) ((TextView) row.findViewById(android.R.id.summary)).setText(language);
    }

    void updateAf(Boolean confirmed, boolean factory, boolean pending) {
        if (java.util.Objects.equals(af, confirmed) && factoryAf == factory && afPending == pending) return;
        af = confirmed; factoryAf = factory; afPending = pending;
        if (selectedCategory == 0) showCategory(0);
    }

    private void section(int title, int subtitle) {
        TextView name = text(title, compact ? 24 : 26, WHITE);
        name.setTypeface(null, Typeface.BOLD);
        heading(name);
        if (subtitle == 0) name.setPadding(0, 0, 0, dp(compact ? 12 : 18));
        content.addView(name);
        if (subtitle == 0) return;
        TextView hint = text(subtitle, 16, MUTED);
        hint.setPadding(0, dp(6), 0, dp(12));
        content.addView(hint);
    }

    private LinearLayout label(int title, int subtitle) {
        LinearLayout label = column();
        label.addView(text(title, compact ? 22 : 24, WHITE));
        TextView hint = text(subtitle, 16, MUTED);
        hint.setPadding(0, dp(6), 0, 0);
        label.addView(hint);
        return label;
    }

    private LinearLayout card() {
        LinearLayout row = row();
        int vertical = dp(selectedCategory == 1 ? 7 : compact ? 10 : 12);
        row.setPadding(dp(18), vertical, dp(18), vertical);
        row.setMinimumHeight(dp(selectedCategory == 1 ? 78 : compact ? 80 : 96));
        row.setBackground(interactive());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        // Keep the gap between cards without extra scrolling after the last row.
        if (content.getChildAt(content.getChildCount() - 1) instanceof LinearLayout) {
            params.topMargin = dp(selectedCategory == 1 ? 8 : 10);
        }
        content.addView(row, params);
        return row;
    }

    private void addAction(int id, int title, int subtitle, Runnable callback) {
        addAction(id, title, activity.getString(subtitle), callback);
    }

    private void addAction(int id, int title, String subtitle, Runnable callback) {
        addAction(id, title, subtitle, callback, false);
    }

    private void addAction(int id, int title, String subtitle, Runnable callback, boolean infoOnly) {
        LinearLayout row = card();
        row.setId(id);
        row.setFocusable(true);
        LinearLayout labels = label(title, 0);
        TextView summary = (TextView) labels.getChildAt(1);
        if (id == R.id.settings_language) summary.setId(android.R.id.summary);
        summary.setText(subtitle);
        if (subtitle.isEmpty()) summary.setVisibility(View.GONE);
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        View indicator;
        if (infoOnly) {
            ImageView info = new ImageView(activity);
            info.setId(R.id.settings_sensitivity_info);
            info.setImageResource(R.drawable.ic_settings_info);
            info.setScaleType(ImageView.ScaleType.CENTER);
            row.setContentDescription(activity.getString(title) + ". " + subtitle + ". "
                    + activity.getString(R.string.settings_more_info));
            labels.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            indicator = info;
        } else {
            TextView chevron = text(0, 34, MUTED);
            chevron.setText("›");
            chevron.setGravity(Gravity.CENTER);
            indicator = chevron;
        }
        indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        addTrailingControl(row, indicator, dp(48));
        // Keep the selected settings page underneath its child dialog so
        // the child's Back button returns here instead of to the radio.
        row.setOnClickListener(v -> callback.run());
    }

    private interface ToggleListener { void changed(boolean enabled); }

    /** Every affordance shares the same trailing centerline; state text is outside this column. */
    private void addTrailingControl(LinearLayout row, View control, int width) {
        FrameLayout column = new FrameLayout(activity);
        column.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        column.addView(control, new FrameLayout.LayoutParams(width, dp(56), Gravity.CENTER));
        row.addView(column, new LinearLayout.LayoutParams(dp(80), dp(56)));
    }

    private void addToggle(int id, int title, int subtitle, boolean checked, ToggleListener listener) {
        LinearLayout row = card();
        LinearLayout labels = label(title, subtitle);
        labels.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        TextView state = text(checked ? R.string.settings_toggle_on : R.string.settings_toggle_off,
                compact ? 16 : 18, WHITE);
        if (id == R.id.settings_auto_start) state.setId(R.id.settings_auto_start_state);
        state.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        state.setPaddingRelative(dp(4), 0, dp(6), 0);
        row.addView(state, new LinearLayout.LayoutParams(-2, -2));
        Switch toggle = new Switch(activity);
        toggle.setId(id);
        toggle.setContentDescription(activity.getString(title) + ". " + activity.getString(subtitle));
        toggle.setShowText(false);
        toggle.setTextOn(activity.getString(R.string.settings_toggle_on));
        toggle.setTextOff(activity.getString(R.string.settings_toggle_off));
        toggle.setSwitchMinWidth(dp(60));
        toggle.setPadding(0, 0, 0, 0);
        toggle.setGravity(Gravity.CENTER_VERTICAL);
        toggle.setSplitTrack(false);
        int[][] states = {new int[]{android.R.attr.state_checked}, new int[]{}};
        GradientDrawable track = shape(0, 0, 20);
        track.setSize(dp(60), dp(26));
        track.setColor(new ColorStateList(states, new int[]{accent, Color.rgb(99, 118, 135)}));
        track.setStroke(dp(1), new ColorStateList(states, new int[]{accent, Color.rgb(155, 173, 188)}));
        toggle.setTrackTintList(null);
        toggle.setTrackDrawable(track);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setSize(dp(20), dp(20));
        thumb.setColor(new ColorStateList(states, new int[]{Color.rgb(27, 44, 18), WHITE}));
        // Switch subtracts a thumb's optical insets from the track. Inset the
        // painted layer instead so the 3 dp rim stays visible at both ends.
        LayerDrawable thumbSlot = new LayerDrawable(new Drawable[]{thumb});
        int rim = dp(3);
        thumbSlot.setLayerInset(0, rim, rim, rim, rim);
        toggle.setThumbTintList(null);
        toggle.setThumbDrawable(thumbSlot);
        toggle.setChecked(checked);
        boolean hardware = id == R.id.settings_af;
        if (hardware && afPending) toggle.setEnabled(false);
        toggle.setOnCheckedChangeListener((button, enabled) -> {
            if (hardware) {
                // The worker will refresh from the tuner. Keep the last confirmed state while waiting.
                toggle.setChecked(checked);
                if (!afPending) {
                    updateAf(checked, false, true);
                    listener.changed(enabled);
                }
                return;
            }
            state.setText(enabled ? R.string.settings_toggle_on : R.string.settings_toggle_off);
            listener.changed(enabled);
        });
        addTrailingControl(row, toggle, dp(60));
        row.setOnClickListener(v -> { if (toggle.isEnabled()) toggle.setChecked(!toggle.isChecked()); });
        row.setFocusable(false);
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(activity);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return view;
    }

    private LinearLayout row() {
        LinearLayout view = new LinearLayout(activity);
        view.setOrientation(LinearLayout.HORIZONTAL);
        // These are visual rows, not inline text: baseline alignment shifts
        // buttons and glyphs away from the actual row centre.
        view.setBaselineAligned(false);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private TextView text(int label, int size, int color) {
        TextView view = new TextView(activity);
        if (label != 0) view.setText(label);
        view.setTextSize(size);
        view.setIncludeFontPadding(false);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private void heading(TextView view) {
        if (Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
    }

    private View line() {
        View view = new View(activity);
        view.setBackgroundColor(Color.rgb(48, 60, 75));
        return view;
    }

    private GradientDrawable shape(int fill, int border, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(dp(radius));
        if (border != 0) background.setStroke(dp(1), border);
        return background;
    }

    private StateListDrawable interactive() {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, shape(Color.rgb(38, 49, 60), accent, 8));
        states.addState(new int[]{android.R.attr.state_focused}, shape(PANEL, accent, 8));
        states.addState(new int[]{}, shape(PANEL, Color.rgb(43, 55, 70), 8));
        return states;
    }

    private StateListDrawable categoryBackground() {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_selected}, shape(Color.rgb(34, 46, 35), 0, 8));
        states.addState(new int[]{android.R.attr.state_pressed}, shape(PANEL, 0, 8));
        states.addState(new int[]{android.R.attr.state_focused}, shape(PANEL, accent, 8));
        states.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return states;
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
