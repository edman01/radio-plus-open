package fi.radioplus.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.DecimalFormatSymbols;
import java.util.List;

/** Alternative landscape layout. MainActivity remains the sole owner of tuning and stored stations. */
@android.annotation.SuppressLint("ViewConstructor") // Composed by the activity with its live controls.
final class CarouselPanel extends ViewGroup {
    private final RadioPalette palette;
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ImageView settingsIcon;
    private final Button[] tabs = new Button[5];
    private final ImageButton back, next;
    private final boolean framedArrows;
    private final TextView title, text, frequency, empty, browseName;
    private final View progress;
    private final TextView moveName, moveHint, position;
    private final Button cancelMove, done;
    private final StationRibbon ribbon;
    private final char decimal;
    private final float fontScale;
    private final boolean showDial;
    private final ValueAnimator tabMotion = ValueAnimator.ofFloat(0, 1);
    private final PathInterpolator ease = new PathInterpolator(.18f, .68f, .20f, 1f);
    private int width, height;
    private float underline = .5f;
    private boolean editing, initialized;
    private String tuned = "";

    CarouselPanel(MainActivity activity, FavoriteAdapter adapter) {
        super(activity);
        setWillNotDraw(false);
        fontScale = DisplayPreferences.scale(activity);
        palette = new RadioPalette(activity);
        showDial = DisplayPreferences.showFrequency(activity);
        int primary = palette.surface == 0 ? Color.WHITE : palette.ink;
        decimal = DecimalFormatSymbols.getInstance(getResources().getConfiguration()
                .getLocales().get(0)).getDecimalSeparator();
        adapter.roundedArtwork = true;
        LinearLayout root = activity.findViewById(R.id.app_root);
        root.findViewById(R.id.primary_pane).setVisibility(GONE);
        root.findViewById(R.id.stations_pane).setVisibility(GONE);
        root.getChildAt(2).setVisibility(GONE);
        int[] ids = {R.id.band_button, R.id.stations_button, R.id.saved_button,
                R.id.auto_scan_button, R.id.more_button};
        for (int i = 0; i < tabs.length; i++) {
            Button b = take(root, ids[i]);
            tabs[i] = b;
            b.setStateListAnimator(null);
            b.setBackground(ripple());
            b.setTypeface(MEDIUM);
            b.setCompoundDrawables(null, null, null, null);
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, 0, 0, 0);
            b.setMinWidth(0);
            b.setMinHeight(0);
            b.setMinimumWidth(0);
            b.setMinimumHeight(0);
            b.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_selected},{}},
                    new int[]{primary, palette.secondary}));
            b.setSingleLine(true);
            b.setEllipsize(TextUtils.TruncateAt.END);
        }
        tabs[4].setText("");
        settingsIcon = headerIcon(R.drawable.theme2_gear);
        tabs[0].setTextColor(primary);
        progress = take(root, R.id.scan_progress);
        ((android.widget.ProgressBar) progress).setIndeterminateTintList(ColorStateList.valueOf(RadioPalette.readable(palette.accent, palette.paper)));
        title = take(root, R.id.station_text);
        text = take(root, R.id.radio_text);
        empty = take(root, R.id.empty_favorites);
        title.setTypeface(MEDIUM);
        title.setTextColor(palette.ink);
        title.setLetterSpacing(-.015f);
        text.setTypeface(Typeface.DEFAULT);
        text.setTextColor(palette.rds);
        empty.setTextColor(palette.secondary);
        frequency = new TextView(activity);
        frequency.setId(R.id.dial_frequency);
        frequency.setGravity(Gravity.CENTER);
        frequency.setTypeface(MEDIUM);
        frequency.setTextColor(palette.dial);
        frequency.setVisibility(showDial ? VISIBLE : GONE);
        frequency.setLetterSpacing(.055f);
        frequency.setIncludeFontPadding(false);
        addView(frequency);
        back = take(root, R.id.seek_down_button);
        next = take(root, R.id.seek_up_button);
        for (ImageButton b : new ImageButton[]{back, next}) {
            b.setScaleType(ImageView.ScaleType.FIT_CENTER);
            b.setStateListAnimator(null);
        }
        int arrows = DisplayPreferences.arrows(activity);
        framedArrows = StationArrows.hasFrame(arrows, true);
        StationArrows.apply(back,arrows,true,primary);
        StationArrows.apply(next,arrows,false,primary);
        moveName = editLabel(primary);
        moveName.setTypeface(MEDIUM);
        moveHint = editLabel(palette.secondary);
        moveHint.setText(R.string.message_088);
        position = editLabel(RadioPalette.readable(palette.accent, palette.paper));
        position.setId(R.id.ribbon_position);
        position.setTypeface(MEDIUM);
        cancelMove = editorButton(R.id.cancel_ribbon_move, R.string.message_017, Color.WHITE);
        cancelMove.setOnClickListener(v -> activity.cancelRibbonMove());
        done = editorButton(R.id.save_ribbon_order, R.string.ribbon_done, RadioPalette.readable(0xff04172a, palette.accent));
        done.setOnClickListener(v -> activity.saveRibbonOrder());
        browseName = editLabel(palette.ink);
        browseName.setId(R.id.ribbon_browse_name);
        browseName.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        browseName.setTypeface(MEDIUM);
        browseName.setIncludeFontPadding(false);
        browseName.setHorizontallyScrolling(false);
        browseName.setVisibility(INVISIBLE);
        ribbon = new StationRibbon(activity, adapter, browseName, (station, index, count) -> {
            moveName.setText(station.name.isEmpty() || station.hasGeneratedFrequencyName()
                    ? dial(station, decimal) : AppLanguage.stationName(getContext(), station.name));
            position.setText(getResources().getString(R.string.ribbon_slot, index + 1, count));
        });
        addView(ribbon);
        enableCaptionSwipe();
        tabMotion.setDuration(220);
        tabMotion.setInterpolator(ease);
        tabMotion.addUpdateListener(a -> {
            underline = (float) a.getAnimatedValue();
            invalidate();
        });
        root.addView(this, 0, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT));
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility") // Browsing, no hidden click action.
    private void enableCaptionSwipe() {
        OnTouchListener swipe = (v, event) -> ribbon.isShown() && ribbon.browseCaption(event);
        title.setOnTouchListener(swipe);
        text.setOnTouchListener(swipe);
        frequency.setOnTouchListener(swipe);
    }

    private <T extends View> T take(ViewGroup root, int id) {
        T view = root.findViewById(id);
        ((ViewGroup) view.getParent()).removeView(view);
        addView(view, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        return view;
    }

    static RippleDrawable ripple() {
        return new RippleDrawable(ColorStateList.valueOf(0x426dcaff), null, new ColorDrawable(Color.WHITE));
    }

    private ImageView headerIcon(int res) {
        ImageView icon = new ImageView(getContext());
        icon.setImageResource(res);
        icon.setImageTintList(ColorStateList.valueOf(palette.secondary));
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(icon);
        return icon;
    }

    static String dial(FavoriteStation station, char separator) {
        return station.frequencyLabel().replace('.', separator);
    }

    void bind(RadioServiceClient.RadioState state, String name) {
        boolean haveState = FrequencyRules.isValid(state.band, state.frequency) && !state.autoScanning && !state.scanning;
        String key = state.band + ":" + state.frequency;
        FavoriteStation station = new FavoriteStation(state.band, state.frequency, "");
        boolean unnamed = name.equalsIgnoreCase(station.frequencyLabel());
        title.setText(unnamed ? dial(station, decimal) : name);
        String band = BandUi.labelForBand(state.band);
        frequency.setText(FrequencyRules.isValid(state.band, state.frequency)
                ? (unnamed ? band : band + "  " + dial(station, decimal)) : "");
        if (key.equals(tuned)) return;
        if (!tuned.isEmpty() && isShown() && haveState && ValueAnimator.areAnimatorsEnabled()) {
            title.animate().cancel();
            title.setAlpha(.65f);
            title.setTranslationY(height * .012f);
            title.animate().alpha(1).translationY(0).setDuration(210).setInterpolator(ease).start();
        }
        tuned = key;
    }

    private Button editorButton(int id, int label, int color) {
        Button b = new Button(getContext());
        b.setId(id);
        b.setText(label);
        b.setTextColor(color);
        b.setTypeface(MEDIUM);
        b.setAllCaps(false);
        b.setSingleLine(true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(0, 0, 0, 0);
        b.setStateListAnimator(null);
        b.setVisibility(GONE);
        addView(b);
        return b;
    }

    private TextView editLabel(int color) {
        TextView field = new TextView(getContext());
        field.setGravity(Gravity.CENTER);
        field.setSingleLine(true);
        field.setEllipsize(TextUtils.TruncateAt.END);
        field.setTextColor(color);
        field.setVisibility(GONE);
        addView(field);
        return field;
    }

    private void updateEditor(boolean active) {
        if (editing == active) return;
        editing = active;
        for (View v : new View[]{position, moveName, moveHint, cancelMove, done}) {
            v.setVisibility(editing ? VISIBLE : GONE);
        }
        for (View v : new View[]{back, next, title}) {
            v.setVisibility(editing ? GONE : VISIBLE);
        }
        frequency.setVisibility(!editing && showDial ? VISIBLE : GONE);
        text.setVisibility(!editing && text.length() > 0 ? VISIBLE : GONE);
    }

    void showStations(List<FavoriteStation> items, boolean favorites, String moveKey, String key, String tunedKey) {
        boolean switching = initialized && tabs[2].isSelected() != favorites;
        updateEditor(!moveKey.isEmpty());
        if (switching && ValueAnimator.areAnimatorsEnabled()) {
            ribbon.animate().cancel();
            ribbon.setAlpha(.6f);
            ribbon.animate().alpha(1f).setDuration(180).setInterpolator(ease).start();
        }
        float target = favorites ? .5f : .287f;
        if (!initialized || switching) {
            tabMotion.cancel();
            if (initialized && ValueAnimator.areAnimatorsEnabled()) {
                tabMotion.setFloatValues(underline, target);
                tabMotion.start();
            } else underline = target;
            invalidate();
        }
        initialized = true;
        ribbon.submit(items, key, tunedKey, switching, moveKey);
    }

    void restoreEditorAnchor() {
        ribbon.restoreEditorAnchor();
    }

    private void fit(TextView field, float maxPx, float minFraction) {
        int max = Math.max(12, Math.round(maxPx * fontScale));
        field.setAutoSizeTextTypeUniformWithConfiguration(
                Math.max(9, Math.round(max * minFraction)), max, 1, TypedValue.COMPLEX_UNIT_PX);
    }

    private void geometry(int w, int h) {
        width = w;
        height = h;
        float unit = Math.min(w / 704f, h / 396f);
        for (Button b : tabs) fit(b, 15.5f * unit, .65f);
        fit(tabs[0], 17 * unit, .75f);
        fit(title, 31.7f * unit, .61f);
        fit(browseName, 17.5f * unit, .62f);
        fit(frequency, 14f * unit, .78f);
        fit(text, 17.6f * unit, .75f);
        fit(empty, 21 * unit, .67f);
        int d = Math.round(60 * unit);
        for (ImageButton b : new ImageButton[]{back, next}) {
            int pad = framedArrows ? 0 : Math.round(d * .18f);
            b.setPadding(pad, pad, pad, pad);
        }
        fit(position, 14 * unit, .75f);
        fit(moveName, 27 * unit, .6f);
        fit(moveHint, 17.6f * unit, .64f);
        fit(cancelMove, 17 * unit, .56f);
        fit(done, 17 * unit, .56f);
        GradientDrawable primary = new GradientDrawable();
        primary.setColor(palette.accent);
        if (RadioPalette.contrast(palette.accent, palette.paper) < 3f)
            primary.setStroke(Math.max(1, Math.round(unit)), palette.ink);
        primary.setCornerRadius(23 * unit);
        done.setBackground(new RippleDrawable(ColorStateList.valueOf(0x4304152a), primary, null));
        GradientDrawable button = new GradientDrawable();
        button.setColor(0xff10263d);
        button.setCornerRadius(23 * unit);
        button.setStroke(Math.max(1, Math.round(unit)), 0x997db7d7);
        cancelMove.setBackground(new RippleDrawable(ColorStateList.valueOf(0x7094ddff), button, null));
    }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        setMeasuredDimension(w, h);
        if (w == 0 || h == 0) return;
        if (w != width || h != height) geometry(w, h);
        arrange(true);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        arrange(false);
    }

    private void slot(boolean measure, View v, float x, float y, float w, float h) {
        int left = Math.round(x * width), top = Math.round(y * height);
        int px = Math.max(1, Math.round(w * width)), py = Math.max(1, Math.round(h * height));
        if (measure) {
            v.measure(MeasureSpec.makeMeasureSpec(px, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(py, MeasureSpec.EXACTLY));
        } else {
            v.layout(left, top, left + px, top + py);
        }
    }

    private void arrange(boolean m) {
        if (width <= 0 || height <= 0) return;
        float d = Math.min(width * .091f, height * .152f);
        float dx = d / width, dy = d / height;
        slot(m, tabs[0], .011f, 0, .116f, .14f);
        float u = Math.min(width / 704f, height / 396f);
        slot(m, settingsIcon, .954f - 11 * u / width, .07f - 11 * u / height,
                22 * u / width, 22 * u / height);
        slot(m, tabs[1], .18f, 0, .214f, .14f);
        slot(m, tabs[2], .394f, 0, .212f, .14f);
        slot(m, tabs[3], .606f, 0, .214f, .14f);
        slot(m, tabs[4], .888f, 0, .112f, .14f);
        // Keep the spinner small, but use the space between Tuning and Settings for its hit area.
        float hit = Math.min(width * .068f, height * .14f);
        if (m) {
            int pad = Math.max(0, Math.round((hit - d * .35f) / 2));
            if (progress.getPaddingTop() != pad) progress.setPadding(pad, pad, pad, pad);
        }
        slot(m, progress, .854f - hit / (2 * width), .07f - hit / (2 * height),
                hit / width, hit / height);
        slot(m, ribbon, 0, .17f, 1, .478f);
        // Use the existing gap above the largest cover, including when icons are enlarged.
        // The text stays centred and never changes the size or position of the artwork.
        float nameBottom = .17f + ribbon.coverTopInset() / (float) height - .012f;
        float nameTop = Math.max(.129f, nameBottom - .064f);
        slot(m, browseName, .18f, nameTop, .64f, nameBottom - nameTop);
        slot(m, empty, .085f, .16f, .83f, .42f);
        slot(m, cancelMove, .026f, .73f, .175f, .128f);
        slot(m, position, .33f, .674f, .34f, .062f);
        slot(m, moveName, .21f, .736f, .58f, .105f);
        slot(m, moveHint, .21f, .843f, .58f, .09f);
        slot(m, done, .799f, .73f, .175f, .128f);
        slot(m, frequency, .255f, .674f, .49f, .064f);
        float offset = showDial ? 0f : -.035f;
        slot(m, back, .106f - dx / 2, .794f + offset - dy / 2, dx, dy);
        slot(m, next, .894f - dx / 2, .794f + offset - dy / 2, dx, dy);
        slot(m, title, .17f, .741f + offset, .66f, .106f);
        slot(m, text, .17f, .848f + offset, .66f, .112f);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (width <= 0 || height <= 0) return;
        float cx = underline * width, y = height * .119f;
        float half = width * .047f, stroke = Math.max(1, height * .0025f);
        ink.setColor(RadioPalette.contrast(palette.accent, palette.paper) < 3f
                ? palette.ink : (palette.accent & 0xffffff) | 0x12000000);
        canvas.drawRoundRect(cx - half, y - 2*stroke, cx + half, y + 2*stroke, 2*stroke, 2*stroke, ink);
        ink.setColor(palette.accent);
        canvas.drawRoundRect(cx - half, y - stroke, cx + half, y + stroke, stroke, stroke, ink);
    }

    @Override protected void onDetachedFromWindow() {
        tabMotion.cancel();
        super.onDetachedFromWindow();
    }
}
