package fi.radioplus.app;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;

/** Native scrolling and fling between individual stations. Only a hold starts a drag. */
@android.annotation.SuppressLint("ViewConstructor")
final class SplitRows extends ListView {
    private final MainActivity host;
    private final FavoriteAdapter artwork;
    private final RadioPalette palette;
    private final SplitList state = new SplitList();
    private final ArrayList<FavoriteStation> items = new ArrayList<>();
    private final Stations adapter = new Stations();
    private final char decimal;
    private final boolean showDial;
    private final int slop;
    private final float logoScale, textScale;
    private int rowSize, viewport, capacity = 6;
    private int anchor, anchorTop;
    private boolean favorites;
    private float downY, fingerY;
    private boolean touching, moved, consumeGesture;
    private SplitList.Drag drag;
    private Row floating;
    private int startTop;
    private long lastFrame;
    private final Runnable edgeScroll = this::scrollAtEdge;

    SplitRows(MainActivity activity, FavoriteAdapter covers, RadioPalette colors) {
        super(activity);
        host = activity;
        artwork = covers;
        palette = colors;
        slop = ViewConfiguration.get(activity).getScaledTouchSlop();
        decimal = DecimalFormatSymbols.getInstance(getResources().getConfiguration()
                .getLocales().get(0)).getDecimalSeparator();
        showDial = DisplayPreferences.showFrequency(activity);
        logoScale = DisplayPreferences.iconScale(activity);
        textScale = DisplayPreferences.scale(activity);
        setId(R.id.split_rows);
        setDivider(null);
        setDividerHeight(0);
        setPadding(0, 0, 0, 0);
        setCacheColorHint(Color.TRANSPARENT);
        setSelector(new ColorDrawable(Color.TRANSPARENT));
        setVerticalScrollBarEnabled(true);
        setSmoothScrollbarEnabled(true);
        setLongClickable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setAdapter(adapter);
        setOnItemClickListener((parent, row, index, id) -> {
            FavoriteStation station = ((Row) row).station;
            if (editing()) host.pickInRibbon(station.key());
            else host.onTune(station);
        });
        setOnItemLongClickListener((parent, view, index, id) -> {
            if (touching && items.size() > 1) beginDrag((Row) view, index);
            else if (!editing()) host.onOptions(((Row) view).station);
            return true;
        });
    }

    boolean editing() { return state.editing(); }

    boolean hasMoreThanOnePage() { return items.size() > capacity; }

    void scrollPage(int direction) {
        if (drag == null && canScrollList(direction)) smoothScrollBy(direction * viewport, 240);
    }

    void submit(List<FavoriteStation> list, boolean saved, String move, String active, String tuned) {
        boolean switched = state.switched(saved);
        boolean changed = switched || !items.equals(list);
        boolean willEdit = !move.isEmpty();
        if (drag != null && (changed || editing() != willEdit)) endDrag(false);
        if (!editing() && willEdit) {
            anchor = getFirstVisiblePosition();
            anchorTop = getChildCount() == 0 ? 0 : getChildAt(0).getTop();
        }
        favorites = saved;
        items.clear();
        items.addAll(list);
        int target = state.update(items, saved, move, active, tuned);
        if (changed) adapter.notifyDataSetChanged();
        else bindVisible();
        if (drag != null || items.isEmpty()) return;
        if (switched || getChildCount() == 0) {
            setSelectionFromTop(target < capacity ? 0 : Math.max(0, target - capacity / 2), 0);
        } else if (target >= 0) {
            View row = getChildAt(target - getFirstVisiblePosition());
            if (row == null || row.getTop() < 0 || row.getBottom() > getHeight()) {
                smoothScrollToPosition(target);
            }
        }
    }

    void restoreEditorAnchor() {
        if (!items.isEmpty()) setSelectionFromTop(Math.min(anchor, items.size() - 1), anchorTop);
    }

    @Override protected void onMeasure(int ws, int hs) {
        int h = MeasureSpec.getSize(hs), w = MeasureSpec.getSize(ws);
        float density = getResources().getDisplayMetrics().density;
        int n = h < 440 * density ? 5 : h >= 700 * density ? 7 : 6;
        int size = Math.max(1, Math.min(h / n, Math.round(w * .20f)));
        if (rowSize != size || h != viewport || capacity != n) {
            if (drag != null) endDrag(false);
            rowSize = size;
            viewport = h;
            capacity = n;
            adapter.notifyDataSetChanged();
        }
        super.onMeasure(ws, hs);
    }

    int columnInset() {
        return Math.round(rowSize * .27f);
    }

    private final class Stations extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public FavoriteStation getItem(int i) {
            return items.get(drag == null ? i : drag.sourceAt(i));
        }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View convert, ViewGroup parent) {
            Row row = convert == null ? new Row() : (Row) convert;
            row.animate().cancel();
            row.setTranslationY(0);
            int k = i % capacity;
            int height = (k + 1) * viewport / capacity - k * viewport / capacity;
            row.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, Math.max(1, height)));
            row.size(rowSize);
            bind(row, i);
            return row;
        }
        void bind(Row row, int i) {
            row.bind(getItem(i));
            row.setAlpha(drag != null && i == drag.to ? 0f : 1f);
        }
    }

    private void bindVisible() {
        for (int child = 0; child < getChildCount(); child++) {
            int i = getFirstVisiblePosition() + child;
            if (i < items.size()) adapter.bind((Row) getChildAt(child), i);
        }
    }

    private void beginDrag(Row row, int index) {
        drag = new SplitList.Drag(index);
        moved = false;
        consumeGesture = true;
        startTop = row.getTop();
        floating = new Row();
        floating.size(rowSize);
        floating.bind(row.station);
        floating.setBackground(palette.splitSelection(true));
        floating.label.setTextColor(palette.splitRowInk());
        floating.number.setTextColor(palette.splitRowInk());
        floating.setActivated(true);
        floating.measure(MeasureSpec.makeMeasureSpec(row.getWidth(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(row.getHeight(), MeasureSpec.EXACTLY));
        floating.layout(0, 0, row.getWidth(), row.getHeight());
        row.setAlpha(0f);
        getParent().requestDisallowInterceptTouchEvent(true);
        invalidate();
    }

    private int floatingTop() {
        return Math.max(0, Math.min(getHeight() - floating.getHeight(),
                startTop + Math.round(fingerY - downY)));
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (drag == null) return;
        int save = canvas.save();
        canvas.translate(0, floatingTop());
        floating.draw(canvas);
        canvas.restoreToCount(save);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (drag != null) endDrag(false);
            touching = true;
            consumeGesture = false;
            downY = fingerY = event.getY();
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                || action == MotionEvent.ACTION_POINTER_DOWN) touching = false;
        if (!consumeGesture) return super.dispatchTouchEvent(event);
        if (drag == null) return true;
        if (action == MotionEvent.ACTION_CANCEL || event.getPointerCount() > 1) {
            endDrag(false);
            return true;
        }
        fingerY = event.getY();
        moved |= Math.abs(fingerY - downY) > slop;
        if (moved) {
            positionDrag();
            if (action == MotionEvent.ACTION_MOVE) scheduleScroll();
        }
        if (action == MotionEvent.ACTION_UP) {
            boolean inside = event.getX() >= 0 && event.getX() < getWidth();
            endDrag(inside);
        }
        return true;
    }

    private void positionDrag() {
        // The surrounding rows animate across the gap. Hit-test their layout
        // bounds so that a moving neighbour cannot pull the gap back again.
        int center = floatingTop() + floating.getHeight() / 2;
        int next = getLastVisiblePosition();
        for (int i = 0; i < getChildCount(); i++) {
            if (center < getChildAt(i).getBottom()) {
                next = getFirstVisiblePosition() + i;
                break;
            }
        }
        if (next >= 0 && next < items.size() && next != drag.to) {
            int old = drag.to;
            drag.to = next;
            for (int i = Math.min(old, next); i <= Math.max(old, next); i++) {
                Row row = (Row) getChildAt(i - getFirstVisiblePosition());
                if (row == null) continue;
                row.animate().cancel();
                adapter.bind(row, i);
                row.setTranslationY(i == next ? 0 : Math.signum(next - old) * row.getHeight());
                if (i != next) row.animate().translationY(0).setDuration(125).start();
            }
        }
        invalidate();
    }

    private float speed() {
        return SplitList.Drag.rowsPerSecond(fingerY, getHeight(), floating.getHeight());
    }

    private void scheduleScroll() {
        if (lastFrame != 0 || speed() == 0) return;
        lastFrame = SystemClock.uptimeMillis();
        postOnAnimation(edgeScroll);
    }

    private void scrollAtEdge() {
        if (drag == null) return;
        long elapsed = Math.min(40, SystemClock.uptimeMillis() - lastFrame);
        lastFrame = 0;
        float speed = speed();
        if (speed == 0 || !canScrollVertically(speed < 0 ? -1 : 1)) return;
        int pixels = Math.max(1, Math.round(Math.abs(speed) * floating.getHeight() * elapsed / 1000f));
        scrollListBy(speed < 0 ? -pixels : pixels);
        positionDrag();
        scheduleScroll();
    }

    private void endDrag(boolean drop) {
        SplitList.Drag finished = drag;
        drag = null;
        floating = null;
        removeCallbacks(edgeScroll);
        lastFrame = 0;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).animate().cancel();
            getChildAt(i).setTranslationY(0);
        }
        bindVisible();
        invalidate();
        if (!drop) return;
        FavoriteStation station = items.get(finished.from);
        if (finished.from != finished.to) {
            host.moveInSplit(station.key(), items.get(finished.to).key(), favorites);
        } else if (!moved) {
            if (editing()) host.pickInRibbon(station.key());
            else host.onOptions(station);
        }
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        if (!focus && drag != null) endDrag(false);
        super.onWindowFocusChanged(focus);
    }

    @Override protected void onDetachedFromWindow() {
        if (drag != null) endDrag(false);
        super.onDetachedFromWindow();
    }

    private final class Row extends LinearLayout {
        final ImageView logo;
        final TextView label, number;
        final GradientDrawable marker = palette.splitSelection(true);
        final GradientDrawable picked = new GradientDrawable();
        final ColorDrawable divider = new ColorDrawable((palette.ink & 0x00ffffff) | 0x25000000);
        final ColorDrawable blank = new ColorDrawable(Color.TRANSPARENT);
        FavoriteStation station;
        private int size;

        Row() {
            super(SplitRows.this.host);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setBaselineAligned(false);
            setWillNotDraw(false);
            setForeground(new RippleDrawable(ColorStateList.valueOf(0x36a5bada), null,
                    new ColorDrawable(Color.WHITE)));
            logo = new ImageView(host);
            logo.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(logo, new LayoutParams(1, 1));
            label = label(R.id.split_row_name, Gravity.START);
            label.setMaxLines(2);
            label.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
            addView(label, new LayoutParams(0, -1, 1));
            number = label(R.id.split_number, Gravity.END);
            addView(number, new LayoutParams(1, -1));
        }

        private TextView label(int id, int gravity) {
            TextView t = new TextView(host);
            t.setId(id);
            t.setGravity(gravity | Gravity.CENTER_VERTICAL);
            t.setMaxLines(1);
            t.setIncludeFontPadding(false);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            return t;
        }

        void size(int px) {
            if (size == px) return;
            size = px;
            int side = Math.max(1, Math.round(px * .71f * logoScale));
            int margin = columnInset();
            setPaddingRelative(margin, 0, margin, 0);
            LayoutParams icon = (LayoutParams) logo.getLayoutParams();
            icon.width = icon.height = side;
            icon.setMarginEnd(Math.round(px * .23f));
            logo.setLayoutParams(icon);
            number.getLayoutParams().width = Math.round(px * 1.30f);
            number.setPaddingRelative(Math.round(px * .07f), 0, 0, 0);
            SplitPanel.fit(label, px * .32f * textScale);
            SplitPanel.fit(number, px * .25f * textScale);
            picked.setStroke(Math.max(2, px / 26), RadioPalette.readable(palette.accent, palette.paper));
        }

        void bind(FavoriteStation item) {
            station = item;
            boolean selected = state.editing() ? state.picked(item) : state.playing(item);
            boolean unnamed = item.name.isEmpty() || item.hasGeneratedFrequencyName();
            String name = unnamed ? CarouselPanel.dial(item, decimal) : AppLanguage.stationName(host, item.name);
            setActivated(selected);
            setContentDescription(unnamed || !showDial ? name : name + ", " + CarouselPanel.dial(item, decimal));
            label.setText(name);
            label.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
            number.setText(SplitList.frequency(item, decimal));
            number.setVisibility(showDial && !unnamed ? VISIBLE : GONE);
            boolean playing = !state.editing() && selected;
            setBackground(playing ? marker : selected ? picked : blank);
            label.setTextColor(playing ? palette.splitRowInk() : palette.ink);
            number.setTextColor(playing ? palette.splitRowInk() : palette.dial);
            logo.setVisibility(artwork.splitCover(logo, item, name) ? VISIBLE : GONE);
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            if (isActivated()) return;
            divider.setBounds(0, getHeight() - 1, getWidth(), getHeight());
            divider.draw(canvas);
        }
    }
}
