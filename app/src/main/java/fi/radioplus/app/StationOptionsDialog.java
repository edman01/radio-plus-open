package fi.radioplus.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Station management is opened by holding a station card, never from Settings. */
final class StationOptionsDialog extends Dialog {
    interface Listener { void selected(int action); }
    private final Activity activity;
    private final int accent;
    private final boolean simple;
    private ScrollView menu;
    private LinearLayout menuBody;
    private final View viewport;
    private final Rect frame = new Rect();
    private final ViewTreeObserver.OnGlobalLayoutListener resize = this::updateWindowSize;

    StationOptionsDialog(Activity activity, String name, String frequency, String[] actions,
            boolean favorite, Listener listener) {
        this(activity, name, frequency, actions, favorite, null, null, listener);
    }

    StationOptionsDialog(Activity activity, String name, String frequency, String[] actions,
            boolean favorite, FavoriteStation item, FavoriteAdapter adapter, Listener listener) {
        super(activity, R.style.RadioDialogTheme);
        simple = item != null;
        this.activity = activity;
        viewport = activity.findViewById(android.R.id.content);
        accent = activity.getColor(R.color.accent);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (simple) {
            simpleMenu(item, adapter, name, actions, favorite, listener);
            return;
        }
        LinearLayout root = column();
        root.setPadding(dp(20), dp(16), dp(20), dp(16));
        LinearLayout header = row();
        LinearLayout titles = column();
        TextView title = text(name, 26, 0xfff0f3f7);
        title.setTypeface(null, Typeface.BOLD);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        if (android.os.Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        titles.addView(title);
        if (!name.equals(frequency)) titles.addView(text(frequency, 18, 0xffa0adbd));
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        Button close = button(activity.getString(R.string.settings_close), 0xfff0f3f7);
        close.setOnClickListener(v -> dismiss());
        close.setMinimumWidth(dp(112));
        header.addView(close, new LinearLayout.LayoutParams(-2, dp(52)));
        root.addView(header, new LinearLayout.LayoutParams(-1, -2));
        View divider = new View(activity);
        divider.setBackgroundColor(0xff303c4b);
        LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(-1, dp(1));
        line.topMargin = dp(16);
        line.bottomMargin = dp(16);
        root.addView(divider, line);
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setBackground(shape(0xff0c121b, 0xff3e4b5c));
        for (int i = 0; i < actions.length; i += 2) {
            LinearLayout pair = row();
            for (int j = i; j < Math.min(i + 2, actions.length); j++) {
                final int action = j;
                Button control = button(actions[j], j == 0 ? (favorite ? 0xffff9292 : accent) : 0xfff0f3f7);
                control.setOnClickListener(v -> { dismiss(); listener.selected(action); });
                control.setMinHeight(dp(72));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
                if (j == i) params.rightMargin = dp(12);
                pair.addView(control, params);
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = dp(12);
            root.addView(pair, params);
        }
        // On very short displays or at large font scales the header must
        // scroll too, otherwise it can consume every pixel above the choices.
        scroll.addView(root);
        setContentView(scroll);
        Window window = getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0.8f);
        }
    }

    private void simpleMenu(FavoriteStation station, FavoriteAdapter artwork, String name,
                            String[] actions, boolean favorite, Listener listener) {
        menu = new ScrollView(activity);
        menuBody = column();
        menuBody.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable surface = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff132b43, 0xff0a1c30, 0xff091b2d});
        surface.setCornerRadius(dp(22));
        surface.setStroke(dp(1), 0xff3d566d);
        menu.setBackground(surface);
        menu.setClipToOutline(true);
        menu.addView(menuBody);
        boolean compact = viewport.getHeight() < dp(550);
        LinearLayout header = row();
        int gap = dp(compact ? 11 : 17);
        header.setPaddingRelative(dp(17), gap, dp(13), gap + dp(5));
        ImageView logo = new ImageView(activity);
        if (artwork.cover(logo, station, name)) {
            GradientDrawable square = new GradientDrawable();
            square.setColor(0xfff9fbff);
            square.setCornerRadius(dp(10));
            logo.setBackground(square);
            logo.setClipToOutline(true);
            logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            int side = dp(compact ? 62 : 76);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(side, side);
            lp.setMarginEnd(dp(18));
            header.addView(logo, lp);
        }
        LinearLayout titles = column();
        String dial = CarouselPanel.dial(station, java.text.DecimalFormatSymbols.getInstance(
                activity.getResources().getConfiguration().getLocales().get(0)).getDecimalSeparator());
        boolean named = !station.name.isEmpty() && !station.hasGeneratedFrequencyName();
        TextView title = text(named ? name : dial, compact ? 26 : 30, Color.WHITE);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        if (android.os.Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        titles.addView(title);
        TextView frequency = text(BandUi.labelForBand(station.band) + (named ? "  " + dial : ""),
                compact ? 17 : 18, 0xff9fbed7);
        frequency.setPadding(0, dp(4), 0, 0);
        titles.addView(frequency);
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton close = new ImageButton(activity);
        close.setImageResource(R.drawable.simple_close);
        close.setContentDescription(activity.getString(R.string.settings_close));
        close.setBackground(surfaceButton(0xff203a52, Color.TRANSPARENT, 26));
        close.setOnClickListener(v -> dismiss());
        close.setStateListAnimator(null);
        header.addView(close, new LinearLayout.LayoutParams(dp(52), dp(52)));
        menuBody.addView(header, new LinearLayout.LayoutParams(-1, -2));

        // A single, consistent touch target per action. Keep removal out of the main edit group.
        int[] icons = {R.drawable.simple_favorite, R.drawable.simple_rename,
                R.drawable.simple_art, R.drawable.simple_order};
        for (int action : new int[]{3, 1, 2, 0}) {
            boolean remove = action == 0 && favorite;
            boolean groupStart = action == 3 || action == 0;
            View divider = new View(activity);
            divider.setBackgroundColor(groupStart ? 0xff354d62 : 0xff21374b);
            LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(-1, dp(1));
            line.setMarginStart(dp(groupStart ? 16 : 73));
            line.setMarginEnd(dp(16));
            menuBody.addView(divider, line);
            int tint = remove ? 0xffffa49e : action == 0 ? accent : 0xff89ddf5;
            Button control = button(actions[action], remove ? tint : 0xfff1f7fc);
            control.setTextSize(compact ? 20 : 22);
            control.setMinHeight(dp(compact ? 69 : 84));
            control.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            control.setPaddingRelative(dp(24), dp(10), dp(22), dp(10));
            control.setBackground(surfaceButton(Color.TRANSPARENT, Color.TRANSPARENT, 12));
            control.setCompoundDrawablesRelative(symbol(icons[action], 28, tint), null,
                    action == 0 ? null : symbol(R.drawable.simple_chevron, 22, 0xff8ca6bc), null);
            control.setCompoundDrawablePadding(dp(21));
            control.setOnClickListener(v -> { dismiss(); listener.selected(action); });
            menuBody.addView(control, new LinearLayout.LayoutParams(-1, -2));
        }
        setContentView(menu);
        Window w = getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(.66f);
        }
    }

    private Drawable symbol(int res, int size, int tint) {
        Drawable icon = activity.getDrawable(res).mutate();
        icon.setBounds(0, 0, dp(size), dp(size));
        icon.setTint(tint);
        return icon;
    }

    private Drawable surfaceButton(int fill, int stroke, int radius) {
        GradientDrawable shape = shape(fill, stroke);
        shape.setCornerRadius(dp(radius));
        return new RippleDrawable(ColorStateList.valueOf(0x4470e7ff), shape, null);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && simple) DisplayPreferences.applyBars(getWindow(), DisplayPreferences.fullScreen(activity));
    }

    @Override protected void onStart() {
        super.onStart();
        viewport.getViewTreeObserver().addOnGlobalLayoutListener(resize);
        updateWindowSize();
    }

    @Override protected void onStop() {
        ViewTreeObserver observer = viewport.getViewTreeObserver();
        if (observer.isAlive()) observer.removeOnGlobalLayoutListener(resize);
        super.onStop();
    }

    private void updateWindowSize() {
        Window window = getWindow();
        if (window == null) return;
        viewport.getWindowVisibleDisplayFrame(frame);
        int width = extent(viewport.getWidth(), frame.width(), dp(simple ? 548 : 880));
        int height = extent(viewport.getHeight(), frame.height(), dp(simple ? 490 : 340));
        if (simple && width > 0 && height > 0) {
            menuBody.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            height = Math.min(height, menuBody.getMeasuredHeight());
        }
        if (window.getAttributes().width != width || window.getAttributes().height != height) {
            window.setLayout(width, height);
        }
    }

    private int extent(int host, int visible, int cap) {
        // Either measurement can be missing before the first host layout.
        // Re-evaluate even while the dialog is open (insets, split screen).
        int available = host > 0 && visible > 0 ? Math.min(host, visible) : Math.max(host, visible);
        if (available <= 0) return android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
        return Math.min(cap, available - Math.min(dp(32), available / 10));
    }

    private Button button(String label, int color) {
        Button button = new Button(activity);
        button.setText(label);
        button.setTextSize(22);
        button.setTextColor(color);
        button.setAllCaps(false);
        button.setIncludeFontPadding(false);
        button.setPadding(dp(12), 0, dp(12), 0);
        button.setGravity(Gravity.CENTER);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setStateListAnimator(null);
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_pressed}, shape(0xff26313c, accent));
        background.addState(new int[]{android.R.attr.state_focused}, shape(0xff171f2a, accent));
        background.addState(new int[]{}, shape(0xff171f2a, 0xff364354));
        button.setBackground(background);
        return button;
    }
    private TextView text(String label, int size, int color) {
        TextView text = new TextView(activity);
        text.setText(label);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setIncludeFontPadding(false);
        return text;
    }
    private LinearLayout column() {
        LinearLayout view = new LinearLayout(activity);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }
    private LinearLayout row() {
        LinearLayout view = new LinearLayout(activity);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setBaselineAligned(false);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }
    private GradientDrawable shape(int fill, int border) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setStroke(dp(1), border);
        shape.setCornerRadius(dp(8));
        return shape;
    }
    private int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
}
