package fi.radioplus.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** A small, reusable window into one station list. Browsing never sends tuner commands. */
@android.annotation.SuppressLint("ViewConstructor")
final class StationRibbon extends FrameLayout {
    private static final int CAPACITY = 7;
    private static final long NAME_HOLD_MS = 1500;
    private static final long NAME_FADE_MS = 220;
    private final FavoriteAdapter artwork;
    interface PositionListener { void moved(FavoriteStation station, int index, int count); }
    private final MainActivity listener;
    private final PositionListener positionListener;
    private final List<Cover> covers = new ArrayList<>();
    private final List<FavoriteStation> stations = new ArrayList<>();
    // A station without artwork still needs a distinct tile against the blue backdrop.
    private static final int LABEL_BACKGROUND = 0xffb8c9d8;
    private static final int LABEL_FOREGROUND = 0xff0b233c;
    private final int frameColor;
    private final int separatorColor, handleColor;
    private final float iconScale, enlargement;
    private final TextView browseName;
    private int baseSize;
    private final RectF playingBounds = new RectF();
    private final RectF strokeBounds = new RectF();
    private final Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ValueAnimator motion = ValueAnimator.ofFloat(0f, 1f);
    private final ValueAnimator nameFade = ValueAnimator.ofFloat(1f, 0f);
    private float nameAlpha;
    private final Runnable dismissName = () -> {
        if (ValueAnimator.areAnimatorsEnabled()) nameFade.start();
        else clearBrowseName();
    };
    private final int slop;
    private final float minFling;
    private int size;
    private String playing = "";
    // Fractional index at screen centre. Only an explicit tap or a tuner update changes playback.
    private float centre, destination, glowOpacity, frameOpacity;
    private float downX, downY, origin;
    private float touchOffsetX, touchOffsetY;
    private boolean tracking, dragging, rejected;
    private VelocityTracker tracker;

    // During a move the list is frozen. Only the displayed slot mapping changes.
    private String moveKey = "", editorAnchor = "";
    private int source = -1, target = -1, pressedSlot = -1, edge;
    private float dragX, grabOffset;
    private final RectF handle = new RectF();
    private final Runnable advance = new Runnable() {
        @Override public void run() {
            if (edge == 0 || !dragging || source < 0) return;
            float next = editorCentre(Math.round(centre) + edge);
            if (next == centre) return;
            centre = destination = next;
            preview(dragX);
            postDelayed(this, 360);
        }
    };

    StationRibbon(MainActivity context, FavoriteAdapter artwork, TextView browseName,
                  PositionListener positionListener) {
        super(context);
        RadioPalette palette = new RadioPalette(context);
        frameColor = palette.marker;
        separatorColor = palette.outline;
        handleColor = RadioPalette.readable(palette.accent, palette.paper);
        iconScale = DisplayPreferences.iconScale(context);
        this.browseName = browseName;
        enlargement = Math.max(0, iconScale - 1f);
        this.artwork = artwork;
        listener = context;
        this.positionListener = positionListener;
        setId(R.id.station_ribbon);
        setWillNotDraw(false);
        halo.setStyle(Paint.Style.STROKE);
        frame.setStyle(Paint.Style.STROKE);
        ViewConfiguration config = ViewConfiguration.get(context);
        slop = config.getScaledTouchSlop();
        minFling = Math.max(config.getScaledMinimumFlingVelocity(), 425 * getResources().getDisplayMetrics().density);
        motion.setInterpolator(new PathInterpolator(.19f, .66f, .23f, 1f));
        motion.addUpdateListener(a -> {
            centre = (float) a.getAnimatedValue();
            place();
        });
        motion.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                holdBrowseName();
            }
        });
        nameFade.setDuration(NAME_FADE_MS);
        nameFade.addUpdateListener(a -> {
            nameAlpha = (float) a.getAnimatedValue();
            updateBrowseName();
        });
    }

    private void beginBrowsing() {
        removeCallbacks(dismissName);
        nameFade.cancel();
        nameAlpha = 1f;
    }

    private void holdBrowseName() {
        removeCallbacks(dismissName);
        if (nameAlpha > 0) postDelayed(dismissName, NAME_HOLD_MS);
    }

    private void clearBrowseName() {
        removeCallbacks(dismissName);
        nameFade.cancel();
        nameAlpha = 0f;
        updateBrowseName();
    }

    // The centred cover can differ from the station that is actually playing.
    private void updateBrowseName() {
        if (nameAlpha > 0 && source < 0 && !stations.isEmpty()) {
            FavoriteStation focused = atSlot(Math.round(centre));
            for (Cover c : covers) {
                if (!c.needed || c.station != focused || c.logo.getVisibility() != VISIBLE) continue;
                CharSequence name = c.label.getText();
                if (!TextUtils.equals(browseName.getText(), name)) browseName.setText(name);
                browseName.setAlpha(nameAlpha);
                browseName.setVisibility(VISIBLE);
                return;
            }
        }
        browseName.setVisibility(INVISIBLE);
    }

    private int index(int i) {
        return Math.floorMod(i, stations.size());
    }

    void submit(List<FavoriteStation> items, String active, String tuned, boolean switching, String editing) {
        boolean sameOrder = !switching && stations.equals(items);
        boolean changedEditor = !moveKey.equals(editing);
        String previousMove = moveKey;
        if (changedEditor || !sameOrder) {
            stopEditorTouch();
            source = target = editing.isEmpty() ? -1 : StationOrder.indexOf(items, editing);
            moveKey = source < 0 ? "" : editing;
        }
        boolean follow = changedEditor || switching || (source < 0 && !playing.equals(active));
        String anchor = stations.isEmpty() ? "" : stations.get(index(Math.round(destination))).key();
        if (changedEditor && previousMove.isEmpty()) editorAnchor = anchor;
        stations.clear();
        stations.addAll(items);
        if (source >= 0) updatePosition();
        playing = active;
        int n = stations.size();
        if (follow || !sameOrder || n == 0) {
            motion.cancel();
            clearBrowseName();
            if (tracking) rejected = true;
            dragging = false;
        }
        while (covers.size() < Math.min(n, CAPACITY)) {
            Cover c = new Cover(getContext());
            covers.add(c);
            addView(c, new FrameLayout.LayoutParams(1, 1, Gravity.CENTER));
        }
        if (n == 0) {
            for (Cover c : covers) c.setVisibility(INVISIBLE);
            centre = destination = glowOpacity = frameOpacity = 0;
            invalidate();
            return;
        }
        // An RDS refresh or a logo change must not pull the user back to the playing station.
        for (Cover c : covers) {
            if (c.station == null) continue;
            int index = StationOrder.indexOf(stations, c.station.key());
            if (index < 0) c.station = null;
            else c.bind(stations.get(index), stations.get(index).key().equals(playing));
        }
        if (sameOrder && !follow) {
            place();
            return;
        }
        if (source >= 0) {
            // Enter the editor centred once. Picking a neighbour or dropping a card
            // must leave the other slots under the same screen coordinates.
            if (previousMove.isEmpty() || switching) moveTo(editorCentre(source), 0);
            else place();
            return;
        }
        if (!previousMove.isEmpty() && !switching) {
            int moved = StationOrder.indexOf(stations, previousMove);
            if (moved >= 0) {
                moveTo(moved, 0);
                return;
            }
        }
        int next = StationOrder.indexOf(stations, active.isEmpty() ? tuned : active);
        if (next < 0 && !switching) next = StationOrder.indexOf(stations, anchor);
        if (next < 0) next = 0;
        float target = next;
        if (sameOrder && n > 2) target += Math.round((centre - next) / n) * n;
        moveTo(target, sameOrder && Math.abs(centre - target) < 2.6f ? 270 : 0);
    }

    void restoreEditorAnchor() {
        int position = StationOrder.indexOf(stations, editorAnchor);
        if (position >= 0) moveTo(position, 0);
    }

    private void moveTo(float target, long ms) {
        motion.cancel();
        destination = target;
        boolean moving = ms > 0 && Math.abs(centre - target) > .001f && isShown() && size > 0;
        if (moving && source < 0 && !rejected) beginBrowsing();
        if (moving && ValueAnimator.areAnimatorsEnabled()) {
            motion.setFloatValues(centre, target);
            motion.setDuration(ms);
            motion.start();
        } else {
            centre = target;
            place();
            holdBrowseName();
        }
    }

    private float step() {
        return Math.max(1f, Math.min(getWidth() * .226f, baseSize * 1.07f));
    }

    private float editorCentre(int position) {
        // Keep both ends visible on short lists. Editing cannot wrap from last to first.
        float margin = Math.min(2f, (stations.size() - 1) * .5f);
        return Math.max(margin, Math.min(stations.size() - 1 - margin, position));
    }

    private FavoriteStation atSlot(int slot) {
        if (source < 0) return stations.get(index(slot));
        if (slot == target) return stations.get(source);
        if (slot >= source && slot < target) return stations.get(slot + 1);
        if (slot > target && slot <= source) return stations.get(slot - 1);
        return stations.get(slot);
    }

    private void place() {
        int n = stations.size();
        if (size <= 0 || n == 0) return;
        // Reuse a view for every station that stays in the window, including across a wrap.
        int first = Math.round(centre) - 3;
        int last = first + 6;
        if (source >= 0) {
            first = Math.max(0, first);
            last = Math.min(n - 1, last);
        } else if (n < CAPACITY) {
            first = n == 2 ? 0 : (int) Math.floor(centre - n * .5f) + 1;
            last = first + n - 1;
        }
        for (Cover c : covers) c.needed = false;
        for (int i = first; i <= last; i++) {
            FavoriteStation item = atSlot(i);
            for (Cover c : covers) {
                if (c.station == item) {
                    c.needed = true;
                    c.offset = i - centre;
                    break;
                }
            }
        }
        for (int i = first; i <= last; i++) {
            FavoriteStation item = atSlot(i);
            Cover free = null;
            boolean found = false;
            for (Cover c : covers) {
                if (c.station == item) { found = true; break; }
                if (!c.needed) free = c;
            }
            if (!found && free != null) {
                free.needed = true;
                free.offset = i - centre;
                free.bind(item, item.key().equals(playing));
            }
        }
        glowOpacity = frameOpacity = 0;
        handle.setEmpty();
        for (Cover c : covers) {
            float distance = Math.abs(c.offset);
            float limit = source >= 0 || n < 3 || n == 4 ? 3f : Math.min(3f, n * .5f);
            float opacity = Math.min(1f, (limit - distance) * 2.5f);
            if (!c.needed || opacity <= .001f) {
                c.setVisibility(INVISIBLE);
                continue;
            }
            c.setVisibility(VISIBLE);
            float near = Math.min(1f, distance);
            float far = Math.max(0, distance - 1f);
            // Reserve a gap for the playing frame even at the largest size.
            float scale = 1f - (.225f + .40f * enlargement) * near - (.16f - .08f * enlargement) * far;
            float x = Math.copySign(step() * (near + .78f * far), c.offset);
            // Square, pixel-aligned resting edges avoid stair-stepping on head-unit displays.
            if (centre == Math.round(centre)) {
                x = Math.round(x);
                scale = (size - 2 * Math.round(size * (1 - scale) / 2)) / (float) size;
            }
            boolean picked = source >= 0 && c.station == stations.get(source);
            c.setSelected(picked);
            c.setTranslationZ(picked && dragging ? 1f : 0f);
            if (picked && dragging) {
                scale = .88f;
                float bound = (getWidth() - size * scale) * .5f - 6;
                x = Math.max(-bound, Math.min(bound, dragX - getWidth() * .5f));
            }
            if (picked) {
                float cx = c.getLeft() + size / 2f + x;
                float thickness = Math.max(3, size * .015f);
                float top = Math.min(getHeight() - thickness - 1, c.getTop() + size * (.55f + scale * .5f));
                handle.set(cx - size * .14f, top, cx + size * .14f, top + thickness);
            }
            c.setTranslationX(x);
            c.setScaleX(scale);
            c.setScaleY(scale);
            c.setAlpha(opacity);
            c.shade.setAlpha(picked ? 0f : Math.min(.64f, .13f * near + .18f * far));
            if (c.isActivated()) {
                float half = size * scale / 2f, cx = c.getLeft() + size / 2f + x, cy = c.getTop() + size / 2f;
                playingBounds.set(cx - half, cy - half, cx + half, cy + half);
                frameOpacity = opacity;
                glowOpacity = opacity * (1f - near);
            }
        }
        updateBrowseName();
        invalidate();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec), h = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(w, h);
        baseSize = Math.max(1, Math.min(Math.round(w * .224f), Math.round(h * .826f)));
        size = Math.max(1, Math.round(baseSize * iconScale));
        int exact = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY);
        for (Cover c : covers) {
            c.resize(size);
            c.measure(exact, exact);
        }
    }

    int coverTopInset() {
        return (getMeasuredHeight() - size) / 2;
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int x = (r - l - size) / 2, y = coverTopInset();
        for (Cover c : covers) c.layout(x, y, x + size, y + size);
        place();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (glowOpacity == 0) return;
        float radius = playingBounds.width() * .055f;
        for (int i = 1; i <= 6; i++) {
            halo.setColor((frameColor & 0x00ffffff) | (Math.round(glowOpacity * 9 / i) << 24));
            halo.setStrokeWidth(size * .012f * i);
            canvas.drawRoundRect(playingBounds, radius, radius, halo);
        }
    }

    // Paint the playing ring outside the artwork in screen pixels. A dark inner edge
    // separates it from white logos even when the playing station moves to the side.
    @Override protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (source >= 0 && !handle.isEmpty()) {
            frame.setStyle(Paint.Style.FILL);
            frame.setColor(handleColor);
            canvas.drawRoundRect(handle, handle.height(), handle.height(), frame);
            frame.setStyle(Paint.Style.STROKE);
        }
        if (frameOpacity <= 0f) return;
        float width = Math.max(3, Math.round(size * .014f));
        float separator = Math.max(1, Math.round(width / 3f));
        float radius = playingBounds.width() * .055f;
        drawRing(canvas, radius, width * .5f, width + 2 * separator, separatorColor);
        drawRing(canvas, radius, width * .5f, width, frameColor);
    }

    private void drawRing(Canvas canvas, float radius, float offset, float width, int color) {
        strokeBounds.set(playingBounds);
        strokeBounds.inset(-offset, -offset);
        frame.setStrokeWidth(width);
        frame.setColor(color);
        frame.setAlpha(Math.round(frameOpacity * 255));
        canvas.drawRoundRect(strokeBounds, radius + offset, radius + offset, frame);
    }

    private void updatePosition() {
        positionListener.moved(stations.get(source), target, stations.size());
    }

    private void stopEditorTouch() {
        removeCallbacks(advance);
        edge = 0;
        pressedSlot = -1;
        if (source >= 0) {
            dragging = false;
            target = source;
        }
    }

    private void preview(float x) {
        dragX = x;
        // Invert the same perspective spacing as place(). The floating cover
        // itself must never be treated as the drop target.
        float distance = (x - getWidth() * .5f) / step();
        float slots = Math.min(2f, Math.abs(distance) <= 1f
                ? Math.abs(distance) : 1f + (Math.abs(distance) - 1f) / .78f);
        int drop = Math.round(centre + Math.copySign(slots, distance));
        drop = Math.max(0, Math.min(stations.size() - 1, drop));
        if (target != drop) {
            target = drop;
            updatePosition();
        }
        place();
    }

    // Keep a full-size target for small covers. Visible artwork wins first, then the
    // closest centre wins in the gap between adjacent stations.
    private Cover touchCover(float x, float y) {
        float radius = Math.max(baseSize * .5f, 24 * getResources().getDisplayMetrics().density);
        float nearest = Float.MAX_VALUE;
        Cover match = null;
        for (Cover c : covers) {
            if (c.getVisibility() != VISIBLE) continue;
            float dx = Math.abs(x - c.getX() - size * .5f);
            float dy = Math.abs(y - c.getY() - size * .5f);
            float half = size * c.getScaleX() * .5f;
            if (dx <= half && dy <= half) return c;
            if (dx <= radius && dy <= radius && dx < nearest) {
                nearest = dx;
                match = c;
            }
        }
        return match;
    }

    private boolean editTouch(MotionEvent event) {
        int action = event.getActionMasked();
        float x = event.getX(), y = event.getY();
        if (action == MotionEvent.ACTION_DOWN) {
            stopEditorTouch();
            downX = x;
            Cover cover = touchCover(x, y);
            if (cover == null) return true;
            int slot = Math.round(centre + cover.offset);
            grabOffset = cover.getX() + size * .5f - x;
            // Selecting a card synchronously refreshes the draft, resetting pressedSlot.
            // Start the gesture afterwards so the very first drag can move this card.
            if (slot != source) listener.pickInRibbon(stations.get(slot).key());
            if (source == slot) pressedSlot = slot;
            return true;
        }
        if (pressedSlot < 0) return true;
        if (event.getPointerCount() > 1 || action == MotionEvent.ACTION_CANCEL) {
            stopEditorTouch();
            if (Math.abs(source - centre) > 2f) moveTo(editorCentre(source), 0);
            else place();
            updatePosition();
            return true;
        }
        if (action != MotionEvent.ACTION_MOVE && action != MotionEvent.ACTION_UP) return true;
        // A little vertical motion before a sideways drag is common on touchscreens.
        if (Math.abs(x - downX) > slop) dragging = true;
        if (dragging) {
            preview(x + grabOffset);
            int direction = x < getWidth() * .06f ? -1 : x > getWidth() * .94f ? 1 : 0;
            if (direction != edge) {
                removeCallbacks(advance);
                edge = direction;
                if (edge != 0) postDelayed(advance, 460);
            }
        }
        if (action == MotionEvent.ACTION_UP) {
            int drop = target;
            stopEditorTouch();
            if (drop != source) listener.dropInRibbon(stations.get(drop).key());
            else place();
        }
        return true;
    }

    // The title shares this gesture recognizer, but never forwards clicks to a logo.
    boolean browseCaption(MotionEvent event) {
        return source < 0 && track(event, true);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        return source >= 0 ? editTouch(event) : track(event, false);
    }

    private boolean track(MotionEvent event, boolean caption) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            recycleTracker();
            tracker = VelocityTracker.obtain();
            downX = event.getX();
            downY = event.getY();
            tracking = true;
            dragging = rejected = false;
        }
        if (!tracking) return caption || super.dispatchTouchEvent(event);
        tracker.addMovement(event);
        if (event.getPointerCount() > 1 || action == MotionEvent.ACTION_CANCEL) rejected = true;
        float dx = event.getX() - downX;
        float dy = event.getY() - downY;
        if (!rejected && (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP)) {
            if (!dragging && Math.max(Math.abs(dx), Math.abs(dy)) > slop) {
                if (Math.abs(dx) <= Math.abs(dy) * 1.12f || stations.size() < 2) {
                    rejected = true;
                } else {
                    origin = centre;
                    motion.cancel();
                    beginBrowsing();
                    dragging = true;
                }
            }
            if (dragging) {
                float travel = Math.copySign(Math.max(0, Math.abs(dx) - slop), dx);
                centre = constrain(origin - travel / step());
                place();
            }
        }
        boolean handled = caption || dispatchCoverTouch(event);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (dragging) {
                tracker.computeCurrentVelocity(1000);
                float velocity = tracker.getXVelocity();
                // Some panels deliver just one or two MOVE samples before release. In that case
                // the trailing velocity can already be zero, even for a deliberate, short flick.
                long elapsed = Math.max(1L, event.getEventTime() - event.getDownTime());
                if (elapsed < 125 && Math.abs(velocity) < minFling) velocity = dx * 1000f / elapsed;
                boolean fling = Math.abs(dx) >= Math.max(2 * slop, .085f * step())
                        && Math.abs(velocity) >= minFling && dx * velocity > 0;
                float target = destination;
                if (!rejected && Math.abs(dx) > Math.abs(dy) * 1.12f
                        && (fling || Math.abs(dx) >= Math.max(2 * slop, .22f * step()))) {
                    float projected = centre;
                    if (fling) projected -= Math.copySign(Math.min(.85f, Math.abs(velocity) * .075f / step()), velocity);
                    target = Math.round(projected);
                    float minimum = Math.round(origin) - Math.signum(dx);
                    target = dx < 0 ? Math.max(target, minimum) : Math.min(target, minimum);
                }
                if (rejected) clearBrowseName();
                moveTo(constrain(target), 210);
            }
            tracking = dragging = rejected = false;
            recycleTracker();
        }
        return handled;
    }

    private boolean dispatchCoverTouch(MotionEvent event) {
        // Only offset the events sent to the child. Swipe distance, velocity and
        // cancellation use the original coordinates for the entire gesture.
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            touchOffsetX = touchOffsetY = 0;
            Cover cover = touchCover(downX, downY);
            if (cover != null) {
                float dx = cover.getX() + size * .5f - downX;
                float dy = cover.getY() + size * .5f - downY;
                if (Math.max(Math.abs(dx), Math.abs(dy)) > size * cover.getScaleX() * .5f) {
                    touchOffsetX = dx;
                    touchOffsetY = dy;
                }
            }
        }
        if (touchOffsetX == 0 && touchOffsetY == 0) return super.dispatchTouchEvent(event);
        MotionEvent shifted = MotionEvent.obtain(event);
        try {
            shifted.offsetLocation(touchOffsetX, touchOffsetY);
            return super.dispatchTouchEvent(shifted);
        } finally {
            shifted.recycle();
        }
    }

    private float constrain(float pos) {
        return stations.size() == 2 ? Math.max(0, Math.min(1, pos)) : pos;
    }

    private void recycleTracker() {
        if (tracker != null) tracker.recycle();
        tracker = null;
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        return dragging || rejected;
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility") // Cover children perform all clicks.
    @Override public boolean onTouchEvent(MotionEvent event) {
        return true;
    }

    @Override protected void onDetachedFromWindow() {
        motion.cancel();
        clearBrowseName();
        stopEditorTouch();
        recycleTracker();
        tracking = dragging = rejected = false;
        super.onDetachedFromWindow();
    }

    private final class Cover extends FrameLayout {
        final ImageView logo;
        final TextView label;
        final View shade;
        final GradientDrawable background = new GradientDrawable();
        FavoriteStation station;
        boolean needed;
        float offset;
        int side;

        Cover(Context context) {
            super(context);
            setBackground(background);
            setClipToOutline(true);
            setFocusable(true);
            setOnClickListener(v -> {
                if (source >= 0) listener.pickInRibbon(station.key());
                else listener.onTune(station);
            });
            setOnLongClickListener(v -> {
                if (source >= 0) return true;
                if (tracking) rejected = true;
                listener.onOptions(station);
                return true;
            });
            logo = new ImageView(context);
            label = new TextView(context);
            label.setGravity(Gravity.CENTER);
            label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            label.setTextColor(LABEL_FOREGROUND);
            label.setMaxLines(2);
            label.setEllipsize(TextUtils.TruncateAt.END);
            shade = new View(context);
            shade.setBackgroundColor(0xff010b19);
            addView(logo);
            addView(label);
            addView(shade);
            setForeground(CarouselPanel.ripple());
        }

        void resize(int px) {
            if (side == px) return;
            side = px;
            background.setCornerRadius(px * .055f);
            label.setPadding(px / 18, 0, px / 18, 0);
            label.setAutoSizeTextTypeUniformWithConfiguration(Math.max(10, px / 12),
                    Math.max(16, px / 6), 2, TypedValue.COMPLEX_UNIT_PX);
        }

        void bind(FavoriteStation item, boolean active) {
            setActivated(active);
            setEnabled(true);
            FavoriteStation old = station;
            station = item;
            if (item.equals(old) && item.name.equals(old.name) && item.logo.equals(old.logo)
                    && !item.logo.startsWith(StationLogoResolver.FILE_PREFIX)) return;
            String name = item.name.isEmpty() || item.hasGeneratedFrequencyName() ? CarouselPanel.dial(item,
                    java.text.DecimalFormatSymbols.getInstance(getResources().getConfiguration()
                            .getLocales().get(0)).getDecimalSeparator())
                    : AppLanguage.stationName(getContext(), item.name);
            setContentDescription(item.name.isEmpty() ? name : name + ", " + item.frequencyLabel());
            boolean image = artwork.cover(logo, item, name);
            // Avoid a light seam peeking through a dark, scaled opaque logo.
            background.setColor(!image ? LABEL_BACKGROUND :
                    logo.getDrawable() instanceof StationLogoDrawable
                            ? ((StationLogoDrawable) logo.getDrawable()).backdrop() : 0xfff8fbff);
            logo.setVisibility(image ? VISIBLE : GONE);
            label.setVisibility(image ? GONE : VISIBLE);
            label.setText(name);
        }
    }
}
