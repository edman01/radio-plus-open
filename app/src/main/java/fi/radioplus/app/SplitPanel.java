package fi.radioplus.app;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.graphics.text.LineBreaker;
import android.text.Layout;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.AbsListView;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.text.DecimalFormatSymbols;
import java.util.List;

/** Split keeps the tuned station on the right while the list on the left is browsed. */
@android.annotation.SuppressLint("ViewConstructor")
final class SplitPanel extends StationPanel {
    private static final float RAIL = .086f, DIVIDER = .54f, HEADER = .145f, FOOTER = .822f;
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final MainActivity host;
    private final FavoriteAdapter artwork;
    private final RadioPalette palette;
    private final SplitRows rows;
    private final Button[] tabs = new Button[5];
    private final Drawable[] tabIcons = new Drawable[tabs.length];
    private final TextView listTitle, listUnit, frequency, title, track, empty, position, hint;
    private final ImageButton previous, next, star, earlier, later, pageUp, pageDown;
    private final ImageView logo;
    private final ProgressBar progress;
    private final Button cancel, done;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titleMeasure = new Paint();
    private final char decimal;
    private final float scale, logoSize;
    private final boolean framed;
    private int width, height, index;
    private float nameWidth;
    private List<FavoriteStation> stations;
    private FavoriteStation current;
    private boolean hasLogo;

    // LineBreaker.BREAK_STRATEGY_BALANCED inlines the same value as Layout.BREAK_STRATEGY_BALANCED on API 27–28.
    @android.annotation.SuppressLint("InlinedApi")
    SplitPanel(MainActivity activity, FavoriteAdapter adapter) {
        super(activity);
        host = activity;
        artwork = adapter;
        artwork.roundedArtwork = true;
        palette = new RadioPalette(activity);
        scale = DisplayPreferences.scale(activity);
        logoSize = DisplayPreferences.Level.CURRENT_LOGO.scale(activity);
        decimal = DecimalFormatSymbols.getInstance(getResources().getConfiguration()
                .getLocales().get(0)).getDecimalSeparator();
        setWillNotDraw(false);
        int[] ids = {R.id.band_button, R.id.stations_button, R.id.saved_button,
                R.id.auto_scan_button, R.id.more_button};
        int[] icons = {0, R.drawable.split_stations, R.drawable.split_star,
                R.drawable.split_tuning, R.drawable.theme2_gear};
        for (int i = 0; i < tabs.length; i++) {
            Button button = take(ids[i]);
            tabs[i] = button;
            button.setStateListAnimator(null);
            button.setGravity(Gravity.CENTER);
            button.setTypeface(MEDIUM);
            button.setCompoundDrawables(null, null, null, null);
            button.setPadding(0, 0, 0, 0);
            button.setSingleLine(true);
            button.setTextColor(i == 0 ? palette.ink : Color.TRANSPARENT);
            if (i != 0) {
                if (TextUtils.isEmpty(button.getContentDescription())) button.setContentDescription(button.getText());
                button.setTextSize(TypedValue.COMPLEX_UNIT_PX, 1);
                tabIcons[i] = host.getDrawable(icons[i]).mutate();
                tabIcons[i].setTint(palette.ink);
            }
            StateListDrawable background = new StateListDrawable();
            background.addState(new int[]{android.R.attr.state_selected}, palette.splitSelection(false));
            background.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
            button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33a0b0c0), background, null));
        }
        progress = take(R.id.scan_progress);
        progress.setIndeterminateTintList(ColorStateList.valueOf(RadioPalette.readable(palette.accent, palette.paper)));
        listTitle = label(R.id.split_title, Gravity.START, palette.ink);
        listTitle.setTypeface(MEDIUM);
        listUnit = label(R.id.split_unit, Gravity.END, palette.dial);
        listUnit.setTextDirection(TEXT_DIRECTION_LTR);
        rows = new SplitRows(host, adapter, palette);
        addView(rows);
        pageUp = vertical(-1, v -> rows.scrollPage(-1));
        pageDown = vertical(1, v -> rows.scrollPage(1));
        pageUp.setId(R.id.split_page_up);
        pageDown.setId(R.id.split_page_down);
        pageUp.setContentDescription(host.getString(R.string.content_page_up));
        pageDown.setContentDescription(host.getString(R.string.content_page_down));
        rows.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int state) {}

            @Override public void onScroll(AbsListView view, int first, int visible, int total) {
                setAvailable(pageUp, view.canScrollList(-1));
                setAvailable(pageDown, view.canScrollList(1));
            }
        });
        empty = take(R.id.empty_favorites);
        empty.setTextColor(palette.secondary);
        frequency = label(R.id.dial_frequency, Gravity.CENTER, palette.dial);
        frequency.setVisibility(DisplayPreferences.showFrequency(activity) ? VISIBLE : GONE);
        logo = new ImageView(host);
        logo.setId(R.id.split_logo);
        logo.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(logo);
        title = take(R.id.station_text);
        title.setSingleLine(false);
        title.setMaxLines(2);
        title.setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED);
        title.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
        title.setTypeface(MEDIUM);
        title.setTextColor(palette.ink);
        title.setLetterSpacing(-.015f);
        track = take(R.id.radio_text);
        track.setMaxLines(2);
        track.setTypeface(Typeface.DEFAULT);
        track.setTextColor(palette.rds);
        previous = take(R.id.seek_down_button);
        next = take(R.id.seek_up_button);
        int style = DisplayPreferences.arrows(host);
        framed = StationArrows.hasFrame(style, false);
        for (ImageButton b : new ImageButton[]{previous, next}) {
            b.setStateListAnimator(null);
            b.setLayoutDirection(LAYOUT_DIRECTION_LTR);
            b.setBackground(CarouselPanel.ripple());
            StationArrows.apply(b, style, b == previous, palette.ink);
        }
        star = iconButton();
        star.setId(R.id.split_favorite);
        star.setVisibility(GONE);
        star.setOnClickListener(v -> {
            if (current != null && !rows.editing()) host.onToggleFavorite(current);
        });
        position = label(R.id.ribbon_position, Gravity.CENTER, palette.ink);
        hint = label(NO_ID, Gravity.CENTER, palette.secondary);
        hint.setText(R.string.message_088);
        hint.setMaxLines(2);
        earlier = vertical(-1, v -> move(-1));
        later = vertical(1, v -> move(1));
        cancel = editorButton(R.id.cancel_ribbon_move, R.string.message_017, false);
        done = editorButton(R.id.save_ribbon_order, R.string.ribbon_done, true);
        cancel.setOnClickListener(v -> host.cancelRibbonMove());
        done.setOnClickListener(v -> host.saveRibbonOrder());
        attach();
    }

    private Button editorButton(int id, int label, boolean primary) {
        Button b = new Button(host);
        b.setId(id);
        b.setText(label);
        b.setAllCaps(false);
        b.setMaxLines(1);
        b.setPadding(0, 0, 0, 0);
        b.setTypeface(MEDIUM);
        b.setTextColor(primary ? RadioPalette.textOn(palette.accent) : palette.ink);
        b.setBackgroundColor(primary ? palette.accent : RadioPalette.mix(palette.paper, palette.ink, .08f));
        b.setForeground(CarouselPanel.ripple());
        addView(b);
        return b;
    }

    private TextView label(int id, int gravity, int color) {
        TextView view = new TextView(host);
        if (id != NO_ID) view.setId(id);
        view.setGravity(gravity | Gravity.CENTER_VERTICAL);
        view.setTextColor(color);
        view.setMaxLines(1);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setIncludeFontPadding(false);
        addView(view);
        return view;
    }

    private ImageButton iconButton() {
        ImageButton button = new ImageButton(host);
        button.setPadding(0, 0, 0, 0);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setStateListAnimator(null);
        button.setBackground(CarouselPanel.ripple());
        button.setImageTintList(ColorStateList.valueOf(palette.ink));
        addView(button);
        return button;
    }

    private ImageButton vertical(int direction, OnClickListener action) {
        ImageButton button = iconButton();
        button.setLayoutDirection(LAYOUT_DIRECTION_LTR);
        android.graphics.drawable.RotateDrawable turn = new android.graphics.drawable.RotateDrawable();
        turn.setDrawable(StationArrows.chevron(palette.ink));
        turn.setFromDegrees(90f * direction);
        turn.setToDegrees(90f * direction);
        turn.setLevel(10000);
        button.setImageDrawable(turn);
        button.setOnClickListener(action);
        return button;
    }

    private void move(int delta) {
        int target = index + delta;
        if (rows.editing() && target >= 0 && target < stations.size()) host.dropInRibbon(stations.get(target).key());
    }

    private static void setAvailable(ImageButton b, boolean enabled) {
        b.setEnabled(enabled);
        b.setAlpha(enabled ? 1f : .32f);
    }

    private void setStep(ImageButton b, int target, int total) {
        setAvailable(b, target >= 1 && target <= total);
        b.setContentDescription(getResources().getString(R.string.ribbon_slot, Math.max(1, Math.min(target, total)), total));
    }

    @Override void showStations(List<FavoriteStation> items, boolean favorites, String moveKey,
                                String playing, String tuned) {
        stations = items;
        listTitle.setText(favorites ? R.string.action_saved : R.string.action_stations);
        String unit = frequency.getVisibility() == VISIBLE ? SplitList.columnUnit(items) : "";
        listUnit.setText(unit);
        listUnit.setVisibility(unit.isEmpty() ? GONE : VISIBLE);
        rows.submit(items, favorites, moveKey, playing, tuned);
        boolean editing = rows.editing();
        for (View view : new View[]{earlier, later, position, hint, cancel, done}) {
            view.setVisibility(editing ? VISIBLE : GONE);
        }
        for (View view : new View[]{previous, next, title}) view.setVisibility(editing ? GONE : VISIBLE);
        track.setVisibility(!editing && track.length() > 0 ? VISIBLE : GONE);
        if (editing) {
            index = StationOrder.indexOf(items, moveKey);
            int count = items.size();
            if (index >= 0) {
                FavoriteStation item = items.get(index);
                CharSequence name = item.name.isEmpty() || item.hasGeneratedFrequencyName()
                        ? CarouselPanel.dial(item, decimal) : AppLanguage.stationName(host, item.name);
                position.setText(getResources().getString(R.string.station_meta, name,
                        getResources().getString(R.string.ribbon_slot, index + 1, count)));
                setStep(earlier, index, count);
                setStep(later, index + 2, count);
            }
        }
        updateArtwork();
        invalidate();
    }

    @Override void restoreEditorAnchor() {
        rows.restoreEditorAnchor();
    }

    @Override void bind(RadioServiceClient.RadioState state, String name, FavoriteStation known) {
        boolean valid = FrequencyRules.isValid(state.band, state.frequency);
        FavoriteStation station = known != null ? known : new FavoriteStation(state.band, state.frequency, state.rdsName);
        boolean unnamed = name.equalsIgnoreCase(station.frequencyLabel());
        String dial = CarouselPanel.dial(station, decimal);
        title.setText(unnamed ? dial : name);
        String band = BandUi.labelForBand(state.band);
        frequency.setText(!valid ? "" : unnamed ? band : getResources().getString(R.string.sample_frequency, band, dial));
        current = valid && !state.autoScanning && !state.scanning && !state.seeking ? station : null;
        updateArtwork();
    }

    private void updateArtwork() {
        boolean available = current != null && !rows.editing();
        star.setVisibility(available ? VISIBLE : GONE);
        if (available) {
            boolean saved = host.findFavorite(current.band, current.frequency) != null;
            if (star.getDrawable() == null || star.isSelected() != saved) {
                star.setSelected(saved);
                star.setImageResource(saved ? R.drawable.split_star : R.drawable.simple_favorite);
                star.setImageTintList(ColorStateList.valueOf(saved
                        ? RadioPalette.readable(palette.accent, palette.paper) : palette.ink));
                star.setContentDescription(getResources().getString(saved
                        ? R.string.content_remove_favorite : R.string.content_add_favorite));
            }
        }
        boolean visible = available && artwork.splitCover(logo, current, title.getText().toString());
        if (visible != hasLogo) {
            hasLogo = visible;
            requestLayout();
        }
        logo.setVisibility(visible ? VISIBLE : GONE);
    }

    static void fit(TextView field, float px) {
        int max = Math.max(12, Math.round(px));
        if (field.getAutoSizeMaxTextSize() == max) return;
        // Two-line names and RadioText can be much longer than the usual short labels.
        float minScale = field.getMaxLines() == 2 ? .25f : .62f;
        field.setAutoSizeTextTypeUniformWithConfiguration(Math.max(8, Math.round(max * minScale)),
                max, 1, TypedValue.COMPLEX_UNIT_PX);
    }

    private void geometry() {
        float unit = Math.min(width / 704f, height / 396f);
        float text = unit * scale;
        fit(tabs[0], 16 * text);
        fit(listTitle, 21 * text);
        fit(listUnit, 14 * text);
        fit(frequency, 16 * text);
        fit(track, 16 * text);
        fit(empty, 18 * text);
        fit(hint, 17 * text);
        fit(position, 22 * text);
        fit(done, 16 * text);
        fit(cancel, 16 * text);
        for (ImageButton action : new ImageButton[]{previous, next, star, earlier, later, pageUp, pageDown}) {
            boolean transport = action == previous || action == next;
            int inset = Math.round(unit * (transport ? (framed ? 2 : 12) : action == star ? 8 : 10));
            action.setPadding(inset, inset, inset, inset);
        }
        int pad = Math.round(10 * unit);
        progress.setPadding(pad, pad, pad, pad);
    }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        setMeasuredDimension(w, h);
        if (w == 0 || h == 0) return;
        if (w != width || h != height) {
            width = w;
            height = h;
            geometry();
        }
        arrange(true);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        arrange(false);
    }

    private void slot(boolean measure, View v, float x, float y, float w, float h) {
        int left = Math.round(width * x), top = Math.round(height * y);
        int right = Math.round(width * (x + w)), bottom = Math.round(height * (y + h));
        if (measure) {
            v.measure(MeasureSpec.makeMeasureSpec(Math.max(1, right - left), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.max(1, bottom - top), MeasureSpec.EXACTLY));
        } else v.layout(left, top, right, bottom);
    }

    private void arrange(boolean m) {
        if (width <= 0 || height <= 0) return;
        float unit = Math.min(width / 704f, height / 396f);
        slot(m, rows, RAIL, HEADER, DIVIDER - RAIL, 1 - HEADER);
        slot(m, empty, RAIL + .022f, HEADER, DIVIDER - RAIL - .044f, 1 - HEADER);
        for (int i = 0; i < tabs.length; i++) slot(m, tabs[i], 0, i * .2f, RAIL, .2f);
        slot(m, progress, .006f, .62f, RAIL - .012f, .16f);
        float margin = rows.columnInset() / (float) width;
        float column = listUnit.getVisibility() == GONE ? 0 : listUnit.length() > 3 ? .115f : .07f;
        boolean paging = rows.hasMoreThanOnePage();
        pageUp.setVisibility(paging ? VISIBLE : GONE);
        pageDown.setVisibility(paging ? VISIBLE : GONE);
        float arrow = paging ? .073f : 0;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float controls = column + 2 * arrow;
        slot(m, listTitle, RAIL + margin + (rtl ? controls : 0), 0,
                DIVIDER - RAIL - 2 * margin - controls, HEADER);
        if (paging) {
            float start = rtl ? RAIL + margin + column : DIVIDER - margin - controls;
            slot(m, pageUp, start, 0, arrow, HEADER);
            slot(m, pageDown, start + arrow, 0, arrow, HEADER);
        }
        slot(m, listUnit, rtl ? RAIL + margin : DIVIDER - margin - column, 0, column, HEADER);
        float side = Math.min(.25f * width, .35f * height) * logoSize;
        float x = side / width, y = side / height;
        float logoTop = .337f - y / 2;
        slot(m, frequency, .558f, 0, .424f, hasLogo ? Math.min(HEADER, logoTop - .01f) : HEADER);
        slot(m, logo, .77f - x / 2, logoTop, x, y);
        boolean withTrack = track.getVisibility() == VISIBLE;
        // Keep the gap below the logo constant and share the remaining space with RadioText.
        float titleTop = hasLogo ? logoTop + y + (withTrack ? .028f : .04f) : (withTrack ? .251f : .351f);
        float titleHeight = hasLogo ? (withTrack ? (.81f - titleTop) * .52f : .18f) : .232f;
        float titleCenter = titleTop + titleHeight / 2;
        // Centre the pair using the preferred text size, not the previous station's fitted size.
        float buttonSize = (hasLogo ? 41 : 44) * unit;
        float buttonWidth = star.getVisibility() == VISIBLE ? buttonSize / width : 0;
        if (m) {
            fit(title, (hasLogo ? 27 : 36) * unit * scale);
            titleMeasure.set(title.getPaint());
            titleMeasure.setTextSize(title.getAutoSizeMaxTextSize());
            nameWidth = Math.min(.424f - buttonWidth,
                    (titleMeasure.measureText(title.getText(), 0, title.length()) + 2 * unit) / width);
        }
        float nameLeft = .77f - (nameWidth + buttonWidth) / 2;
        slot(m, title, nameLeft, titleTop, nameWidth, titleHeight);
        slot(m, star, nameLeft + nameWidth, titleCenter - buttonSize / height / 2,
                buttonWidth, buttonSize / height);
        slot(m, track, .558f, titleTop + titleHeight, .424f, hasLogo ? .81f - titleTop - titleHeight : .148f);
        slot(m, previous, .562f, .833f, .196f, .154f);
        slot(m, next, .782f, .833f, .196f, .154f);
        slot(m, position, .564f, .24f, .412f, .13f);
        slot(m, hint, .564f, .37f, .412f, .13f);
        slot(m, earlier, .61f, .55f, .14f, .14f);
        slot(m, later, .79f, .55f, .14f, .14f);
        slot(m, cancel, .562f, .847f, .196f, .125f);
        slot(m, done, .782f, .847f, .196f, .125f);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float rail = width * RAIL, boundary = width * DIVIDER;
        line.setColor(0x0b8994a6);
        canvas.drawRect(0, 0, rail, height, line);
        line.setColor((palette.ink & 0x00ffffff) | 0x3c000000);
        canvas.drawLine(rail, 0, rail, height, line);
        canvas.drawLine(boundary, 0, boundary, height, line);
        canvas.drawLine(rail, height * HEADER, boundary, height * HEADER, line);
        canvas.drawLine(.565f * width, height * FOOTER, .975f * width, height * FOOTER, line);
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        // Draw above the native button backgrounds, independently of text and foreground tint.
        // The buttons retain their full touch targets, enabled state and accessibility labels.
        int side = Math.round(24 * Math.min(width / 704f, height / 396f));
        for (int i = 1; i < tabs.length; i++) {
            Button tab = tabs[i];
            if (tab.getVisibility() != VISIBLE || (i == 3 && progress.getVisibility() == VISIBLE)) continue;
            int left = tab.getLeft() + (tab.getWidth() - side) / 2;
            int top = tab.getTop() + (tab.getHeight() - side) / 2;
            Drawable icon = tabIcons[i];
            icon.setBounds(left, top, left + side, top + side);
            icon.setAlpha(Math.round(tab.getAlpha() * 255));
            icon.draw(canvas);
        }
        float top = height * (tabs[2].isSelected() ? .4f : .2f);
        line.setColor(palette.accent);
        canvas.drawRect(0, top, Math.max(3, .005f * width), top + height * .2f, line);
    }
}
