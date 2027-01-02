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
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.ImageButton;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Space;
import android.widget.Switch;
import android.widget.TextView;

import fi.radioplus.app.DisplayPreferences.Level;
import fi.radioplus.app.DisplayPreferences.Tone;
import fi.radioplus.app.StationArrows.Shade;

/** Landscape settings with a stable category rail and large, descriptive controls. */
final class RadioSettingsDialog extends Dialog {
    interface Listener {
        void onLanguage();
        default void onTheme(DisplayPreferences.Theme theme) { }
        default void onAppearanceChanged() { }
        default void onResetAppearance() { }
        default void onLevel(Level level) { }
        default void onColor(Tone tone) { }
        default void onFullScreenChanged(boolean enabled) { }
        void onSensitivity();
        void onAbout();
        default void onHelp() { }
        default void onLogoRepositories() { }
        void onAutoStartChanged(boolean enabled);
        default void onRadioTextChanged(boolean enabled) { }
        default void onAfChanged(boolean enabled) { }
        default void onSessionAf() { }
        default void onFactoryRadio() { }
        default void onSyuRadio() { }
    }

    private static final int WHITE = Color.rgb(240, 243, 247);
    private static final int MUTED = Color.rgb(160, 173, 189);
    private static final int PANEL = Color.rgb(23, 31, 42);
    private final Activity activity;
    private final Listener listener;
    private Boolean localMode;
    private boolean localModePending;
    private Boolean af;
    private boolean afPending, factoryAf, sessionAf;
    private boolean syuRadio;
    private int selectedCategory;
    private final LinearLayout content;
    private final TextView[] categories = new TextView[3];
    private int accent, selection;
    private final boolean compact, paired;
    private Dialog choiceDialog;

    Dialog currentChoice() { return choiceDialog; }
    private final int rowHeight;

    RadioSettingsDialog(Activity activity, Boolean localMode, Listener listener) {
        super(activity, R.style.RadioDialogTheme);
        this.activity = activity;
        this.listener = listener;
        this.localMode = localMode;
        RadioPalette palette = new RadioPalette(activity);
        accent = palette.menuAccent;
        selection = palette.menuSelection;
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
        compact = height < dp(560);
        boolean landscape = width >= dp(620);
        int railWidth = landscape ? Math.min(dp(210), width / 5) : 0;
        int gutter = landscape ? dp(compact ? 14 : 24) : 0;
        int inset = dp(compact ? 12 : 20);
        int pageWidth = width - railWidth - gutter - 2 * inset;
        paired = pageWidth >= dp(546);
        rowHeight = Math.max(dp(48), Math.min(dp(76), (height - dp(compact ? 152 : 203)) / 7));
        LinearLayout root = column();
        root.setPadding(inset, dp(compact ? 8 : 16), inset, dp(compact ? 8 : 16));
        root.setBackground(shape(0xff0c141e, 0xff334252, 12));
        LinearLayout header = row();
        ImageButton back = new ImageButton(activity);
        back.setId(R.id.settings_close);
        back.setContentDescription(activity.getString(R.string.settings_navigate_back));
        back.setImageResource(R.drawable.ic_settings_back);
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setPadding(0, 0, 0, 0);
        back.setStateListAnimator(null);
        back.setElevation(0f);
        back.setBackground(backBackground());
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
        dividerParams.topMargin = dp(compact ? 6 : 16);
        root.addView(line(), dividerParams);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        body.setPadding(0, dp(compact ? 8 : 16), 0, 0);
        LinearLayout rail = new LinearLayout(activity);
        rail.setOrientation(landscape ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        int[] labels = {R.string.settings_radio, R.string.settings_appearance, R.string.settings_general};
        for (int i = 0; i < labels.length; i++) {
            final int page = i;
            TextView tab = text(labels[i], landscape && !compact ? 23 : 20, MUTED);
            // Longer category names can wrap at larger app and system text sizes.
            tab.setMinHeight(dp(compact ? 54 : 64));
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
                    railWidth, -1));
        } else {
            body.addView(rail, new LinearLayout.LayoutParams(-1, -2));
        }
        ScrollView scroll = new ScrollView(activity);
        scroll.setClipToPadding(false);
        scroll.setPaddingRelative(gutter, 0, 0, dp(4));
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
            categories[i].setTypeface(Typeface.create(i == index ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        }
        content.removeAllViews();
        ((ScrollView) content.getParent()).scrollTo(0, 0);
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
            if (sessionAf) {
                addAction(R.id.settings_af, R.string.af_title, R.string.af_session, listener::onSessionAf);
            } else if (factoryAf) {
                addAction(R.id.settings_af, R.string.af_title, R.string.af_factory, listener::onFactoryRadio);
            } else if (af != null) {
                addToggle(R.id.settings_af, R.string.af_title, R.string.af_hint, af, listener::onAfChanged);
            }
            addToggle(R.id.settings_radio_text, R.string.settings_radio_text,
                    R.string.settings_radio_text_hint, RadioTextPreferences.isEnabled(activity),
                    listener::onRadioTextChanged);
            if (syuRadio) {
                addAction(R.id.settings_syu_radio, R.string.settings_syu_radio,
                        R.string.settings_syu_radio_hint, listener::onSyuRadio);
            }
        } else if (index == 1) {
            showStyleControls();
        } else {
            section(R.string.settings_general, 0);
            addAction(R.id.settings_language, R.string.settings_language,
                    AppLanguage.displayName(activity),
                    listener::onLanguage);
            addAction(R.id.settings_logos, R.string.logo_repos_title, R.string.logo_repos_hint,
                    listener::onLogoRepositories);
            addAction(R.id.settings_about, R.string.settings_about,
                    activity.getString(R.string.about_version, BuildConfig.VERSION_NAME),
                    listener::onAbout);
            addAction(R.id.settings_help, R.string.help_title, R.string.help_hint, listener::onHelp);
        }
    }

    void updateSyuRadio(boolean connected) {
        if (syuRadio == connected) return;
        syuRadio = connected;
        if (selectedCategory == 0) showCategory(0);
    }

    void updateLocalMode(Boolean mode, boolean pending) {
        if (java.util.Objects.equals(localMode, mode) && localModePending == pending) return;
        localMode = mode;
        localModePending = pending;
        if (selectedCategory == 0) showCategory(0);
    }

    void showAppearance() { showCategory(1); }
    void refreshAppearance() {
        if (selectedCategory != 1) return;
        ScrollView scroll = (ScrollView) content.getParent();
        int y = scroll.getScrollY();
        showAppearance();
        if (y != 0) scroll.post(() -> {
            if (selectedCategory == 1) scroll.scrollTo(0, y);
        });
    }

    private Drawable backBackground() {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, shape(PANEL, accent, 8));
        states.addState(new int[]{android.R.attr.state_focused}, shape(PANEL, accent, 8));
        states.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return states;
    }

    void refreshMenuColor() {
        RadioPalette palette = new RadioPalette(activity);
        accent = palette.menuAccent;
        selection = palette.menuSelection;
        findViewById(R.id.settings_close).setBackground(backBackground());
        for (TextView tab : categories) tab.setBackground(categoryBackground());
        refreshAppearance();
    }

    private RadioButton themeChoice(DisplayPreferences.Theme theme, boolean selected, Dialog picker) {
        RadioButton option = new RadioButton(activity);
        option.setId(theme.id);
        option.setButtonDrawable(null);
        option.setText(theme.label);
        option.setTextColor(selected ? accent : WHITE);
        option.setTextSize(21);
        option.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        option.setIncludeFontPadding(false);
        option.setPaddingRelative(dp(18), 0, dp(18), 0);
        if (selected) {
            Drawable tick = activity.getDrawable(R.drawable.ic_station_check).mutate();
            tick.setTint(accent);
            option.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, tick, null);
        }
        option.setSelected(selected);
        option.setBackground(categoryBackground());
        option.setOnClickListener(v -> {
            picker.dismiss();
            if (theme != DisplayPreferences.theme(activity)) listener.onTheme(theme);
        });
        return option;
    }

    private void showThemePicker() {
        if (choiceDialog != null && choiceDialog.isShowing()) return;
        Dialog picker = new Dialog(activity, R.style.RadioDialogTheme);
        RadioGroup styles = new RadioGroup(activity);
        styles.setOrientation(LinearLayout.VERTICAL);
        DisplayPreferences.Theme current = DisplayPreferences.theme(activity);
        for (DisplayPreferences.Theme theme : DisplayPreferences.Theme.values()) {
            RadioGroup.LayoutParams slot = new RadioGroup.LayoutParams(-1, dp(compact ? 60 : 68));
            if (styles.getChildCount() != 0) slot.topMargin = dp(4);
            styles.addView(themeChoice(theme, theme == current, picker), slot);
        }
        styles.check(current.id);
        showPicker(picker, R.string.settings_theme, styles, 134 + styles.getChildCount() * (compact ? 64 : 72));
    }

    private void addThemeControls(RadioPalette palette) {
        View theme = action(R.id.settings_theme, R.string.settings_theme,
                activity.getString(palette.theme.label), null, this::showThemePicker);
        theme.setBackground(interactive());
        theme.setMinimumHeight(rowHeight);
        theme.setPaddingRelative(dp(16),dp(4),dp(12),dp(4));

        TextView reset = text(R.string.reset_appearance, compact ? 17 : 18, WHITE);
        reset.setId(R.id.settings_reset_appearance);
        reset.setGravity(Gravity.CENTER);
        reset.setBackground(interactive());
        reset.setMinHeight(rowHeight);
        reset.setPadding(dp(16),dp(4),dp(16),dp(4));
        reset.setFocusable(true);
        reset.setContentDescription(activity.getString(palette.theme.label) + ", " + reset.getText());
        reset.setOnClickListener(v -> listener.onResetAppearance());

        LinearLayout controls = paired ? row() : column();
        int gap = dp(compact ? 8 : 12);
        if (paired) {
            controls.addView(theme, new LinearLayout.LayoutParams(0, -1, 1));
            // Let longer translations wrap without squeezing the theme selector.
            reset.setMaxWidth(dp(240));
            LinearLayout.LayoutParams button = new LinearLayout.LayoutParams(-2, -1);
            button.setMarginStart(gap);
            controls.addView(reset, button);
        } else {
            controls.addView(theme, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams button = new LinearLayout.LayoutParams(-1, -2);
            button.topMargin = gap;
            controls.addView(reset, button);
        }
        LinearLayout.LayoutParams bar = new LinearLayout.LayoutParams(-1, -2);
        bar.bottomMargin = gap;
        content.addView(controls, bar);
    }

    private void showStyleControls() {
        RadioPalette palette = new RadioPalette(activity);
        addThemeControls(palette);

        appearanceHeading(R.string.appearance_sizes, false);
        if (palette.split) {
            group(levelRow(Level.TEXT), null);
            group(levelRow(Level.LIST_LOGOS), levelRow(Level.CURRENT_LOGO));
        } else {
            group(levelRow(Level.TEXT), levelRow(Level.ICONS));
        }
        appearanceHeading(R.string.appearance_arrows, true);
        int arrows = DisplayPreferences.arrows(activity);
        View arrow = action(R.id.settings_arrows, R.string.settings_arrows, "",
                StationArrows.pair(activity, arrows, WHITE, compact ? 31 : 36), this::showArrows);
        arrow.setContentDescription(arrowDescription(arrows) + ", " + activity.getString(DisplayPreferences.arrowShade(activity).label));
        group(arrow, levelRow(Level.ARROWS));
        appearanceHeading(R.string.appearance_background, true);
        group(colorRow(palette, Tone.BACKGROUND), levelRow(Level.GLOW));
        group(colorRow(palette, Tone.ACCENT), colorRow(palette, Tone.FRAME));
        appearanceHeading(R.string.appearance_station, true);
        group(colorRow(palette, Tone.METADATA), switchRow(R.id.settings_frequency, R.string.settings_frequency, 0,
                DisplayPreferences.showFrequency(activity), show -> {
                    DisplayPreferences.setFrequency(activity, show);
                    listener.onAppearanceChanged();
                }));
        // These two choices are shared and deliberately outside the theme reset.
        if (paired) addHorizontalRule();
        appearanceHeading(R.string.appearance_shared, false);
        group(colorRow(palette, Tone.SETTINGS), null);
        group(switchRow(R.id.settings_full_screen, R.string.settings_full_screen,
                R.string.settings_full_screen_hint, DisplayPreferences.fullScreen(activity), enabled -> {
                    listener.onFullScreenChanged(enabled);
                    DisplayPreferences.applyBars(getWindow(),enabled);
                }), null);
    }

    private void appearanceHeading(int title, boolean betweenPairedRows) {
        TextView name = text(title, compact ? 16 : 17, accent);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        name.setPaddingRelative(dp(4), dp(compact ? 6 : 10), dp(4), dp(5));
        heading(name);
        if (paired && betweenPairedRows) {
            addPairedRow(name, new Space(activity));
        } else {
            content.addView(name);
        }
    }

    private LinearLayout switchRow(int id, int label, int hint, boolean checked, ToggleListener listener) {
        LinearLayout row = row();
        bindToggle(row, id, label, hint, checked, listener);
        styleRow(row, hint == 0 ? 2 : 12);
        return row;
    }

    private View levelRow(Level level) {
        String value = level.labels(activity)[level.selected(activity)];
        return action(level.id, level.title, value, null, () -> {
            if (level == Level.ARROWS) showArrowSize();
            else if (level == Level.GLOW) showGlow();
            else listener.onLevel(level);
        });
    }

    private View colorRow(RadioPalette palette, Tone tone) {
        View sample = new View(activity);
        int color = palette.swatch(tone);
        sample.setBackground(shape(color, 0xff758796, 15));
        sample.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        sample.setLayoutParams(new LinearLayout.LayoutParams(dp(29),dp(29)));
        View row = action(tone.id, tone.title, "", sample, () -> listener.onColor(tone));
        String value = DisplayPreferences.color(activity,tone) == 0
                ? activity.getString(R.string.color_default) : RadioPalette.hex(color);
        row.setContentDescription(activity.getString(tone.title) + ", " + value);
        return row;
    }

    private void styleRow(LinearLayout line, int verticalPaddingDp) {
        line.setMinimumHeight(rowHeight);
        int vertical = dp(verticalPaddingDp);
        line.setPaddingRelative(dp(compact ? 8 : 14), vertical, dp(8), vertical);
        StateListDrawable state = new StateListDrawable();
        state.addState(new int[]{android.R.attr.state_pressed}, shape(0xff24394a,0,4));
        state.addState(new int[]{android.R.attr.state_focused}, shape(0xff192c3e,accent,4));
        state.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        line.setBackground(state);
    }

    private View action(int id, int title, String value, View icon, Runnable open) {
        LinearLayout line = row();
        styleRow(line, 2);
        line.setId(id);
        line.setFocusable(true);
        line.setOnClickListener(v -> open.run());
        TextView label = text(title,compact ? 18 : 20, WHITE);
        label.setPaddingRelative(0,0,dp(8),0);
        line.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        if (icon != null) line.addView(icon);
        if (!value.isEmpty()) {
            TextView summary = text(0,compact ? 17 : 19,0xffb6cadd);
            summary.setId(android.R.id.summary);
            summary.setText(value);
            line.addView(summary);
        }
        if (id == R.id.settings_arrows) return line;
        ImageView chevron = new ImageView(activity);
        chevron.setImageResource(R.drawable.ic_settings_back);
        chevron.setScaleX(-1f);
        chevron.setImageTintList(ColorStateList.valueOf(0xff8da4b7));
        chevron.setPaddingRelative(dp(10),dp(4),0,dp(4));
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        line.addView(chevron,dp(30),dp(26));
        return line;
    }

    private void addHorizontalRule() {
        content.addView(line(), new LinearLayout.LayoutParams(-1, dp(1)));
    }

    private void addPairedRow(View left, View right) {
        LinearLayout pair = row();
        pair.addView(left, new LinearLayout.LayoutParams(0, -1, 1));
        pair.addView(line(), new LinearLayout.LayoutParams(dp(1), -1));
        pair.addView(right, new LinearLayout.LayoutParams(0, -1, 1));
        content.addView(pair, new LinearLayout.LayoutParams(-1, -2));
    }

    private void group(View left, View right) {
        addHorizontalRule();
        if (paired && right != null) {
            addPairedRow(left, right);
        } else {
            content.addView(left,new LinearLayout.LayoutParams(-1,-2));
            if (right != null) group(right,null);
        }
    }

    private String arrowDescription(int i) {
        return activity.getString(R.string.settings_arrows) + ", " + StationArrows.label(activity,i);
    }

    private void showGlow() {
        if (choiceDialog != null && choiceDialog.isShowing()) return;
        Dialog dialog = new Dialog(activity, R.style.RadioDialogTheme);
        GridLayout options = new GridLayout(activity);
        int available = activity.findViewById(android.R.id.content).getWidth();
        options.setColumnCount(1);
        Level level = Level.GLOW;
        int current = level.selected(activity);
        String[] labels = level.labels(activity);
        RadioPalette palette = new RadioPalette(activity);
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            View sample = new View(activity);
            sample.setBackground(new RadioBackdrop(activity, palette, level.scaleAt(i)));
            sample.setLayoutParams(new LinearLayout.LayoutParams(
                    Math.min(dp(220), available / 3), dp(compact ? 40 : 50)));
            addOption(options, labels[i], sample, current == index, () -> {
                dialog.dismiss();
                if (current == index) return;
                level.set(activity, index);
                listener.onAppearanceChanged();
            });
        }
        showPicker(dialog, level.title, options, 138 + labels.length * (compact ? 58 : 70));
    }

    private void showArrowSize() {
        if (choiceDialog != null && choiceDialog.isShowing()) return;
        Dialog dialog = new Dialog(activity, R.style.RadioDialogTheme);
        int style = DisplayPreferences.arrows(activity);
        Shade shade = DisplayPreferences.arrowShade(activity);
        int edge = DisplayPreferences.arrowEdge(activity);
        int selected = Level.ARROWS.selected(activity);
        LinearLayout content = column();
        LinearLayout sample = StationArrows.pair(activity, style, WHITE, compact ? 88 : 108);
        sample.setId(R.id.arrow_size_preview);
        content.addView(sample, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout slider = percentSlider(true, DisplayPreferences.ARROW_MIN + selected,
                value -> StationArrows.updatePair(sample, style, WHITE, value / 100f, shade, edge));
        slider.setPadding(0, dp(12), 0, 0);
        content.addView(slider, new LinearLayout.LayoutParams(-1, -2));
        SeekBar seek = slider.findViewById(R.id.arrow_size);
        showPicker(dialog, Level.ARROWS.title, content, compact ? 292 : 324, null, () -> {
            int index = seek.getProgress() - DisplayPreferences.ARROW_MIN;
            dialog.dismiss();
            if (index == selected) return;
            Level.ARROWS.set(activity, index);
            listener.onAppearanceChanged();
        });
    }

    private LinearLayout percentSlider(boolean size, int initial, java.util.function.IntConsumer changed) {
        LinearLayout slider = row();
        int label = size ? R.string.settings_arrow_size : R.string.arrow_edge;
        SeekBar seek = new SeekBar(activity);
        seek.setId(size ? R.id.arrow_size : R.id.arrow_edge);
        seek.setContentDescription(activity.getString(label));
        seek.setMax(size ? DisplayPreferences.ARROW_MAX : 100);
        seek.setMin(size ? DisplayPreferences.ARROW_MIN : 0);
        seek.setKeyProgressIncrement(1);
        seek.setProgress(initial);
        seek.setProgressTintList(ColorStateList.valueOf(accent));
        seek.setThumbTintList(ColorStateList.valueOf(accent));
        java.text.NumberFormat percent = java.text.NumberFormat.getPercentInstance(
                activity.getResources().getConfiguration().getLocales().get(0));
        View minus = stepButton(seek, -1, size ? R.id.arrow_size_decrease : R.id.arrow_edge_decrease, percent);
        View plus = stepButton(seek, 1, size ? R.id.arrow_size_increase : R.id.arrow_edge_increase, percent);
        slider.addView(minus, dp(48), dp(48));
        slider.addView(seek, new LinearLayout.LayoutParams(0, dp(48), 1));
        slider.addView(plus, dp(48), dp(48));
        TextView value = text(0, 17, WHITE);
        value.setId(size ? R.id.arrow_size_value : R.id.arrow_edge_value);
        value.setText(percent.format(initial / 100d));
        value.setMinWidth(dp(16) + (int) Math.ceil(value.getPaint().measureText(percent.format(1d))));
        value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        value.setPaddingRelative(dp(8), 0, dp(8), 0);
        slider.addView(value);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                value.setText(percent.format(progress / 100d));
                minus.setEnabled(progress > bar.getMin());
                plus.setEnabled(progress < bar.getMax());
                changed.accept(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        return slider;
    }

    private View stepButton(SeekBar seek, int step, int id, java.text.NumberFormat percent) {
        android.widget.Button button = new android.widget.Button(activity);
        button.setId(id);
        String sign = step < 0 ? "−" : "+";
        button.setText(sign);
        button.setContentDescription(seek.getContentDescription() + " " + sign + percent.format(.01d));
        button.setTextSize(24);
        button.setGravity(Gravity.CENTER);
        button.setPadding(0, 0, 0, 0);
        button.setBackground(interactive());
        button.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{0xff627183, accent}));
        button.setEnabled(step < 0 ? seek.getProgress() > seek.getMin() : seek.getProgress() < seek.getMax());
        button.setOnClickListener(v -> seek.setProgress(seek.getProgress() + step));
        return button;
    }

    private void showArrows() {
        if (choiceDialog == null || !choiceDialog.isShowing()) new ArrowPicker().show();
    }

    /** Edit the glyph and its shade together. Only Save changes the playing screen. */
    private final class ArrowPicker {
        final Dialog dialog = new Dialog(activity, R.style.RadioDialogTheme);
        final GridLayout options = new GridLayout(activity);
        final RadioGroup shades = new RadioGroup(activity);
        int style = DisplayPreferences.arrows(activity);
        Shade shade = DisplayPreferences.arrowShade(activity);
        int edge = DisplayPreferences.arrowEdge(activity);
        final float scale = Level.ARROWS.scale(activity);
        boolean refreshPending;

        void show() {
            int width = activity.findViewById(android.R.id.content).getWidth();
            int columns = width >= dp(720) ? 2 : 1;
            options.setColumnCount(columns);
            options.setId(R.id.arrow_options);
            LinearLayout controls = column();
            LinearLayout colorRow = width >= dp(600) ? row() : column();
            controls.addView(colorRow, new LinearLayout.LayoutParams(-1, -2));
            TextView title = text(R.string.arrow_color, 18, WHITE);
            title.setPaddingRelative(dp(8), dp(3), dp(8), dp(4));
            colorRow.addView(title, width >= dp(600) ? new LinearLayout.LayoutParams(0, -2, 1)
                    : new LinearLayout.LayoutParams(-1, -2));
            shades.setOrientation(LinearLayout.HORIZONTAL);
            shades.setBaselineAligned(false);
            for (Shade item : Shade.values()) {
                RadioButton button = new RadioButton(activity);
                button.setButtonDrawable(null);
                button.setId(item.id);
                button.setText(item.label);
                button.setGravity(Gravity.CENTER);
                button.setPadding(dp(3), 0, dp(3), 0);
                button.setTextSize(compact ? 16 : 18);
                button.setMinHeight(dp(48));
                button.setBackground(shadeBackground());
                button.setTextColor(new ColorStateList(new int[][]{
                        {android.R.attr.state_checked}, {}}, new int[]{accent, WHITE}));
                RadioGroup.LayoutParams slot = new RadioGroup.LayoutParams(0, -2, 1);
                slot.setMargins(dp(3), 0, dp(3), 0);
                shades.addView(button, slot);
            }
            colorRow.addView(shades, width >= dp(600) ? new LinearLayout.LayoutParams(0, -2, 2.4f)
                    : new LinearLayout.LayoutParams(-1, -2));
            controls.addView(edgeControl(), new LinearLayout.LayoutParams(-1, -2));
            shades.check(shade.id);
            shades.setOnCheckedChangeListener((group, id) -> {
                for (Shade item : Shade.values()) {
                    if (item.id == id) {
                        shade = item;
                        updateSamples();
                        break;
                    }
                }
            });
            for (int i = 0; i < StationArrows.COUNT; i++) {
                int index = StationArrows.styleAt(i);
                View option = addOption(options, StationArrows.label(activity, index), pair(index),
                        style == index, () -> {
                            style = index;
                            for (int j = 0; j < options.getChildCount(); j++) {
                                options.getChildAt(j).setSelected(StationArrows.styleAt(j) == style);
                            }
                        });
                option.setContentDescription(arrowDescription(index));
            }
            int rows = (StationArrows.COUNT + columns - 1) / columns;
            showPicker(dialog, R.string.settings_arrows, options, 224 + rows * (compact ? 58 : 66),
                    controls, this::save);
        }

        LinearLayout edgeControl() {
            LinearLayout bar = row();
            TextView title = text(R.string.arrow_edge, compact ? 16 : 18, WHITE);
            title.setPaddingRelative(dp(8), dp(2), dp(8), dp(2));
            title.setLabelFor(R.id.arrow_edge);
            bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout slider = percentSlider(false, edge, progress -> {
                edge = progress;
                updateSamples();
            });
            bar.addView(slider, new LinearLayout.LayoutParams(0, -2, 2.4f));
            return bar;
        }

        StateListDrawable shadeBackground() {
            StateListDrawable background = new StateListDrawable();
            background.addState(new int[]{android.R.attr.state_pressed}, shape(PANEL, accent, 8));
            background.addState(new int[]{android.R.attr.state_focused}, shape(PANEL, accent, 8));
            background.addState(new int[]{android.R.attr.state_checked}, shape(selection, accent, 8));
            background.addState(new int[]{}, shape(PANEL, 0xff334252, 8));
            return background;
        }

        View pair(int style) {
            return StationArrows.pair(activity, style, WHITE, compact ? 42 : 50, scale, shade, edge);
        }

        void updateSamples() {
            // A drag can deliver several values per frame. Keep the preview views in place.
            if (refreshPending) return;
            refreshPending = true;
            options.postOnAnimation(() -> {
                refreshPending = false;
                if (!dialog.isShowing()) return;
                for (int i = 0; i < options.getChildCount(); i++) {
                    LinearLayout option = (LinearLayout) options.getChildAt(i);
                    StationArrows.updatePair((LinearLayout) option.getChildAt(1),
                            StationArrows.styleAt(i), WHITE, scale, shade, edge);
                }
            });
        }

        void save() {
            dialog.dismiss();
            if (style == DisplayPreferences.arrows(activity) && shade == DisplayPreferences.arrowShade(activity)
                    && edge == DisplayPreferences.arrowEdge(activity)) return;
            DisplayPreferences.setArrows(activity, style, shade, edge);
            listener.onAppearanceChanged();
        }
    }

    /** Both ends of the viewport fall between rows, even with multi-line translations. */
    private final class ArrowScroll extends ScrollView {
        private final GridLayout grid;
        private int step;
        private boolean dragging, opened;
        private final Runnable align = () -> {
            if (!dragging && step > 0) scrollTo(0, Math.round((float)getScrollY() / step) * step);
        };

        ArrowScroll(GridLayout options) {
            super(activity);
            grid = options;
            addView(grid);
            setVerticalFadingEdgeEnabled(false);
            setOverScrollMode(OVER_SCROLL_NEVER);
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            super.onMeasure(widthSpec, heightSpec);
            int tallest = 0;
            for (int i = 0; i < grid.getChildCount(); i++)
                tallest = Math.max(tallest, grid.getChildAt(i).getMeasuredHeight());
            if (tallest == 0) return;
            boolean changed = false;
            for (int i = 0; i < grid.getChildCount(); i++) {
                View option = grid.getChildAt(i);
                if (option.getMinimumHeight() < tallest) {
                    option.setMinimumHeight(tallest);
                    changed = true;
                }
            }
            if (changed) super.onMeasure(widthSpec, heightSpec);
            step = tallest + 2 * dp(1);
            int rows = getMeasuredHeight() / step;
            if (rows > 0) setMeasuredDimension(getMeasuredWidth(), rows * step);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            if (opened || step == 0) return;
            opened = true;
            for (int i = 0; i < grid.getChildCount(); i++) {
                if (grid.getChildAt(i).isSelected()) {
                    int row = i / grid.getColumnCount();
                    scrollTo(0, Math.max(0, row - getHeight() / step / 2) * step);
                    break;
                }
            }
        }

        @Override public boolean dispatchTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragging = true;
                    removeCallbacks(align);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    postDelayed(align, 90);
                    break;
            }
            return super.dispatchTouchEvent(event);
        }

        @Override protected void onScrollChanged(int x, int y, int oldX, int oldY) {
            super.onScrollChanged(x,y,oldX,oldY);
            removeCallbacks(align);
            if (!dragging && step > 0 && y % step != 0) postDelayed(align, 90);
        }
    }

    private View addOption(GridLayout options, String name, View sample, boolean selected, Runnable choose) {
        LinearLayout option = row();
        option.setFocusable(true);
        option.setMinimumHeight(dp(compact ? 56 : 64));
        option.setPaddingRelative(dp(12), dp(4), dp(8), dp(4));
        option.setBackground(categoryBackground());
        TextView label = text(0, compact ? 17 : 18, WHITE);
        label.setTextColor(new ColorStateList(new int[][]{
                {android.R.attr.state_selected}, {}}, new int[]{accent, WHITE}));
        label.setText(name);
        label.setPaddingRelative(0, 0, dp(6), 0);
        option.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        option.addView(sample);
        TextView check = text(0, 23, accent);
        check.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        check.setText("✓");
        check.setTextColor(new ColorStateList(new int[][]{
                {android.R.attr.state_selected}, {}}, new int[]{accent, Color.TRANSPARENT}));
        check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        option.addView(check, new LinearLayout.LayoutParams(dp(32), -2));
        option.setOnClickListener(v -> choose.run());
        int i = options.getChildCount(), columns = options.getColumnCount();
        GridLayout.LayoutParams slot = new GridLayout.LayoutParams(
                GridLayout.spec(i / columns, GridLayout.FILL),
                GridLayout.spec(i % columns, GridLayout.FILL, 1f));
        slot.width = 0;
        slot.setMargins(dp(2), dp(1), dp(2), dp(1));
        option.setSelected(selected);
        options.addView(option, slot);
        return option;
    }

    private void showPicker(Dialog dialog, int title, View options, int height) {
        showPicker(dialog, title, options, height, null, null);
    }

    private void showPicker(Dialog dialog, int title, View options, int height, View controls, Runnable save) {
        choiceDialog = dialog;
        dialog.setOnDismissListener(d -> {
            if (choiceDialog == d) choiceDialog = null;
        });
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = column();
        box.setPadding(dp(16), dp(12), dp(16), dp(12));
        box.setBackground(shape(0xff0c141e, 0xff334252, 12));
        TextView heading = text(title, 22, WHITE);
        heading.setPaddingRelative(dp(6),0,dp(6),dp(12));
        heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        heading(heading);
        box.addView(heading);
        if (controls != null) box.addView(controls, new LinearLayout.LayoutParams(-1,-2));
        if (controls == null) {
            ScrollView scroll = new ScrollView(activity);
            scroll.addView(options);
            box.addView(scroll, new LinearLayout.LayoutParams(-1,0,1));
        } else {
            FrameLayout viewport = new FrameLayout(activity);
            viewport.addView(new ArrowScroll((GridLayout) options),
                    new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER_VERTICAL));
            box.addView(viewport, new LinearLayout.LayoutParams(-1,0,1));
        }
        TextView cancel = text(R.string.message_017,19,WHITE);
        cancel.setGravity(Gravity.CENTER);
        cancel.setFocusable(true);
        cancel.setBackground(interactive());
        cancel.setOnClickListener(v -> dialog.dismiss());
        if (save == null) {
            box.addView(cancel,new LinearLayout.LayoutParams(-1,dp(52)));
        } else {
            cancel.setId(R.id.arrow_cancel);
            LinearLayout footer = row();
            footer.setPadding(0, dp(8), 0, 0);
            footer.addView(cancel,new LinearLayout.LayoutParams(0,dp(52),1));
            TextView apply = text(R.string.message_077, 19, RadioPalette.textOn(accent));
            apply.setId(R.id.arrow_save);
            apply.setGravity(Gravity.CENTER);
            apply.setBackground(shape(accent, 0, 8));
            apply.setForeground(CarouselPanel.ripple());
            apply.setFocusable(true);
            apply.setOnClickListener(v -> save.run());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,dp(52),1);
            params.setMarginStart(dp(10));
            footer.addView(apply, params);
            box.addView(footer);
        }
        dialog.setContentView(box);
        Window window = dialog.getWindow();
        if (window != null) {
            View view = activity.findViewById(android.R.id.content);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = title == R.string.settings_theme ? 420 : title == R.string.settings_glow ? 460
                    : title == R.string.settings_arrow_size ? 680 : 840;
            window.setLayout(Math.min(dp(width),view.getWidth()-dp(28)),
                    Math.min(dp(height),view.getHeight()-dp(28)));
        }
        dialog.show();
        DisplayPreferences.applyBars(window,DisplayPreferences.fullScreen(activity));
    }

    @Override public void dismiss() {
        if (choiceDialog != null) choiceDialog.dismiss();
        super.dismiss();
    }

    void showGeneral() { showCategory(2); }

    void setLanguageSummary(String language) {
        View row = findViewById(R.id.settings_language);
        if (row != null) ((TextView) row.findViewById(android.R.id.summary)).setText(language);
    }

    void updateAf(Boolean confirmed, boolean factory, boolean pending) {
        if (!sessionAf && java.util.Objects.equals(af, confirmed) && factoryAf == factory && afPending == pending) return;
        sessionAf = false;
        af = confirmed; factoryAf = factory; afPending = pending;
        if (selectedCategory == 0) showCategory(0);
    }

    void showSessionAf() {
        if (sessionAf) return;
        sessionAf = true;
        af = null;
        factoryAf = afPending = false;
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
        label.addView(text(title, selectedCategory == 1 ? compact ? 18 : 20 : compact ? 22 : 24, WHITE));
        TextView hint = text(subtitle, 16, MUTED);
        hint.setPadding(0, dp(6), 0, 0);
        label.addView(hint);
        return label;
    }

    private LinearLayout card() {
        LinearLayout row = row();
        int vertical = dp(selectedCategory != 0 ? 7 : compact ? 10 : 12);
        row.setPadding(dp(18), vertical, dp(18), vertical);
        row.setMinimumHeight(dp(selectedCategory != 0 ? 78 : compact ? 80 : 96));
        row.setBackground(interactive());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        // Keep the gap between cards without extra scrolling after the last row.
        if (content.getChildAt(content.getChildCount() - 1) instanceof LinearLayout) {
            params.topMargin = dp(selectedCategory != 0 ? 8 : 10);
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
        summary.setId(android.R.id.summary);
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
        int height = dp(selectedCategory == 1 ? 48 : 56);
        column.addView(control, new FrameLayout.LayoutParams(width, height, Gravity.CENTER));
        int trailing = selectedCategory == 1 ? 70 : 80;
        row.addView(column, new LinearLayout.LayoutParams(dp(trailing), height));
    }

    private void addToggle(int id, int title, int subtitle, boolean checked, ToggleListener listener) {
        bindToggle(card(), id, title, subtitle, checked, listener);
    }

    private void bindToggle(LinearLayout row, int id, int title, int subtitle, boolean checked,
            ToggleListener listener) {
        LinearLayout labels = label(title, subtitle);
        if (subtitle == 0) labels.getChildAt(1).setVisibility(View.GONE);
        labels.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        TextView state = text(checked ? R.string.settings_toggle_on : R.string.settings_toggle_off,
                compact ? 16 : 18, WHITE);
        if (id == R.id.settings_auto_start) state.setId(R.id.settings_auto_start_state);
        state.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        state.setPaddingRelative(dp(4), 0, dp(6), 0);
        if (subtitle != 0) row.addView(state, new LinearLayout.LayoutParams(-2, -2));
        Switch toggle = new Switch(activity);
        toggle.setId(id);
        toggle.setContentDescription(activity.getString(title) + (subtitle == 0 ? "" : ". " + activity.getString(subtitle)));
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
        thumb.setColor(new ColorStateList(states, new int[]{0xff092631, WHITE}));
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
        states.addState(new int[]{android.R.attr.state_selected}, shape(selection, 0, 8));
        states.addState(new int[]{android.R.attr.state_pressed}, shape(PANEL, 0, 8));
        states.addState(new int[]{android.R.attr.state_focused}, shape(PANEL, accent, 8));
        states.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return states;
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
