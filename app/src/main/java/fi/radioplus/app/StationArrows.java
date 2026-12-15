package fi.radioplus.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;

/** The setting preview and the actual controls share the same vector paths. */
final class StationArrows extends Drawable {
    // Values are stored per theme. The order in the chooser is independent of these IDs.
    static final int SKIP = 4, OTHER_THEME = 5;
    static final int CHEVRON = 6, CIRCLE = 7, GRAPHITE = 8, LEGACY_LIGHT = 9;
    private static final int BOLD = 10, FAST = 11, TRACK = 12, SQUARE = 13, THIN = 14;
    private static final int[] ORDER = {0, OTHER_THEME, CHEVRON, CIRCLE, GRAPHITE, SQUARE,
            1, 2, 3, 4, BOLD, THIN, FAST, TRACK};
    private static final int[] NAMES = {0, R.string.arrow_straight, R.string.arrow_double,
            R.string.arrow_triangle, R.string.arrow_skip, 0, R.string.arrow_plain,
            R.string.arrow_circle, R.string.arrow_graphite, 0, R.string.arrow_bold,
            R.string.arrow_fast, R.string.arrow_track, R.string.arrow_square, R.string.arrow_thin};
    static final int COUNT = ORDER.length;

    enum Shade {
        DEFAULT(R.string.color_default, R.id.arrow_default, 0),
        DARK(R.string.arrow_dark, R.id.arrow_dark, 1),
        LIGHT(R.string.arrow_light, R.id.arrow_light, 2);

        final int label, id, value;
        Shade(int label, int id, int value) {
            this.label = label;
            this.id = id;
            this.value = value;
        }
    }

    static int styleAt(int position) {
        return ORDER[position];
    }

    static int storedStyle(int value) {
        if (value == LEGACY_LIGHT) return CIRCLE;
        return value >= 0 && value < NAMES.length ? value : 0;
    }

    static String label(Context context, int style) {
        DisplayPreferences.Theme theme = DisplayPreferences.theme(context);
        if (style == (theme == DisplayPreferences.Theme.SPLIT ? SKIP : 0)) {
            return context.getString(theme.label) + " (" + context.getString(R.string.color_default) + ")";
        }
        if (style == 0) return context.getString(R.string.theme_classic);
        if (style == OTHER_THEME) return context.getString(theme == DisplayPreferences.Theme.SIMPLE
                ? R.string.theme_classic : R.string.theme_two);
        return context.getString(NAMES[style]);
    }

    static boolean hasFrame(int style, boolean simple) {
        return (simple ? style == 0 : style == OTHER_THEME)
                || style == CIRCLE || style == GRAPHITE || style == SQUARE;
    }

    static Drawable chevron(int color) {
        return new StationArrows(CHEVRON, false, color, 0, 0);
    }

    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Paint contour;
    private final boolean classic;
    private final boolean back;

    private StationArrows(int style, boolean back, int color, int edge, int strength) {
        this.back = back;
        classic = style == 0 || style == OTHER_THEME;
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setStrokeWidth(2.1f);
        pen.setColor(color);
        switch (style) {
            case 0:
            case OTHER_THEME:
                // The original Classic vector uses a 48 by 64 viewport.
                pen.setStrokeJoin(Paint.Join.MITER);
                pen.setStrokeWidth(3);
                path.moveTo(10, 5); path.lineTo(39, 32); path.lineTo(10, 59); path.close();
                break;
            case CHEVRON:
                pen.setStrokeWidth(2.2f);
                path.moveTo(9, 5); path.lineTo(16, 12); path.lineTo(9, 19);
                break;
            case 1:
                path.moveTo(4, 12); path.lineTo(20, 12);
                path.moveTo(13, 5); path.lineTo(20, 12); path.lineTo(13, 19);
                break;
            case 2:
                for (int x : new int[]{5, 13}) {
                    path.moveTo(x, 6); path.lineTo(x + 6, 12); path.lineTo(x, 18);
                }
                break;
            case 3:
            case 4:
                path.moveTo(6, 4); path.lineTo(19, 12); path.lineTo(6, 20); path.close();
                if (style == 3) pen.setStyle(Paint.Style.FILL);
                else {
                    pen.setStrokeWidth(1.7f);
                    path.moveTo(20, 4); path.lineTo(20, 20);
                }
                break;
            case FAST:
                pen.setStyle(Paint.Style.FILL);
                for (int x : new int[]{3, 12}) {
                    path.moveTo(x, 5); path.lineTo(x + 9, 12); path.lineTo(x, 19); path.close();
                }
                break;
            case TRACK:
                pen.setStyle(Paint.Style.FILL);
                path.moveTo(5, 4); path.lineTo(16, 12); path.lineTo(5, 20); path.close();
                path.addRect(17, 4, 20, 20, Path.Direction.CW);
                break;
            case BOLD:
                pen.setStrokeWidth(4.5f);
                pen.setStrokeCap(Paint.Cap.SQUARE);
                pen.setStrokeJoin(Paint.Join.MITER);
                path.moveTo(8, 5); path.lineTo(15, 12); path.lineTo(8, 19);
                break;
            case THIN:
                pen.setStrokeWidth(1.25f);
                path.moveTo(7, 3); path.lineTo(16, 12); path.lineTo(7, 21);
                break;
            default:
                throw new IllegalArgumentException("Unknown arrow " + style);
        }
        if (strength == 0) {
            contour = null;
        } else {
            contour = new Paint(pen);
            contour.setStyle(Paint.Style.STROKE);
            contour.setStrokeJoin(Paint.Join.ROUND);
            contour.setColor(edge);
            float stroke = pen.getStyle() == Paint.Style.FILL ? 0 : pen.getStrokeWidth();
            contour.setStrokeWidth(stroke + (classic ? 5f : 2.2f) * strength / 100f);
        }
    }

    // Framed controls use the chosen shade for the surface and a contrasting symbol.
    // On a bare arrow the symbol itself is the surface.
    private static Drawable design(Context context, int style, boolean back, int foreground,
                                   boolean live, float scale, Shade shade, int strength) {
        if (!hasFrame(style, DisplayPreferences.theme(context) == DisplayPreferences.Theme.SIMPLE)) {
            int fill = shade == Shade.DEFAULT ? foreground
                    : shade == Shade.DARK ? 0xff0a1620 : 0xfff8fbff;
            boolean lowContrast = RadioPalette.contrast(fill, foreground) > 3f;
            // Keep a visible fill even when the border is turned all the way off.
            if (lowContrast) fill = shade == Shade.DARK ? 0xff62778c : 0xff8795a3;
            int edge = RadioPalette.mix(fill, lowContrast ? foreground : RadioPalette.textOn(fill),
                    strength / 100f);
            return scaled(new StationArrows(style, back, fill, edge, strength), scale);
        }
        boolean square = style == GRAPHITE || style == SQUARE;
        int top = 0xff1a374f, bottom = 0xff081524, edge = 0x887db7d7, ink = Color.WHITE;
        if (style == CIRCLE) {
            top = 0xff11151b; bottom = 0xff030508; edge = 0xff566575; ink = 0xffd5dee7;
        } else if (square) {
            top = 0xff313841; bottom = 0xff111419; edge = 0xff65707c; ink = 0xffe6edf2;
        }
        if (shade == Shade.DARK && style != CIRCLE) {
            top = square ? 0xff252b35 : 0xff0d2438;
            bottom = 0xff050b12;
        } else if (shade == Shade.LIGHT) {
            ink = 0xff0a1620;
            top = 0xffe7eff5; bottom = 0xffb7c8d6; edge = 0xff93adbf;
            if (style != CIRCLE && !square) {
                top = 0xffb4edff; bottom = 0xff77bcdd; edge = 0xff5089a6;
            }
        }
        Drawable bezel = new Bezel(square, top, bottom, edge, ink, strength);
        Drawable glyph;
        if (square) {
            glyph = new StationArrows(style == GRAPHITE ? 2 : 1, back, ink, 0, 0);
        } else {
            glyph = context.getDrawable(back ? R.drawable.theme2_back : R.drawable.theme2_forward).mutate();
            glyph.setTint(ink);
        }
        LayerDrawable layers = new LayerDrawable(new Drawable[]{bezel, glyph});
        layers.setPaddingMode(LayerDrawable.PADDING_MODE_STACK);
        int size = square ? 66 : 56;
        layers.setLayerSize(1, size, size);
        layers.setLayerGravity(1, Gravity.CENTER);
        Drawable button = live ? new RippleDrawable(ColorStateList.valueOf(0x7094ddff), layers, null) : layers;
        // The largest frame fills the slot. Keep the symbol, surface and rim in proportion.
        return scaled(button, scale / MAX_SCALE);
    }

    static final float MAX_SCALE = DisplayPreferences.ARROW_MAX / 100f;

    private static Drawable scaled(Drawable artwork, float scale) {
        if (scale == 1f) return artwork;
        return new DrawableWrapper(artwork) {
            @Override public void draw(Canvas canvas) {
                int save = canvas.save();
                canvas.scale(scale, scale, getBounds().exactCenterX(), getBounds().exactCenterY());
                super.draw(canvas);
                canvas.restoreToCount(save);
            }
        };
    }

    // GradientDrawable.setStroke accepts whole pixels only. Draw the outline separately
    // so the preview and live button both support intermediate strengths.
    private static final class Bezel extends GradientDrawable {
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int opacity;

        Bezel(boolean square, int top, int bottom, int edge, int ink, int strength) {
            super(Orientation.TOP_BOTTOM, new int[]{top, bottom});
            setSize(120, 120);
            if (square) setCornerRadius(28);
            else setShape(OVAL);
            int alpha = Color.alpha(edge);
            if (strength > 50) {
                // Preserve the translucent default without jumping to opaque at 51%.
                alpha += Math.round((255 - alpha) * Math.min(1f, (strength - 50) / 25f));
                edge = RadioPalette.mix(edge, ink, (strength - 50) / 75f);
            }
            float width = strength * .04f;
            opacity = Math.round(alpha * Math.min(1f, width));
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setColor(edge);
            stroke.setStrokeWidth(Math.max(1f, width));
        }

        @Override public void draw(Canvas canvas) {
            super.draw(canvas);
            if (opacity == 0) return;
            Rect b = getBounds();
            float gap = stroke.getStrokeWidth() * .5f;
            float radius = getShape() == OVAL ? b.width() * .5f - gap : getCornerRadius();
            stroke.setAlpha(opacity * getAlpha() / 255);
            canvas.drawRoundRect(b.left + gap, b.top + gap, b.right - gap, b.bottom - gap,
                    radius, radius, stroke);
        }
    }

    static void apply(ImageView button, int style, boolean back, int color) {
        Context context = button.getContext();
        // An explicitly null ImageView tint is still applied to every new drawable.
        // Leave tinting to the glyph, including when it sits inside a ripple.
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (hasFrame(style, DisplayPreferences.theme(context) == DisplayPreferences.Theme.SIMPLE)) {
            button.setPadding(0,0,0,0);
            button.setBackground(null);
        }
        button.setImageDrawable(design(context, style, back, color, true,
                DisplayPreferences.Level.ARROWS.scale(context), DisplayPreferences.arrowShade(context),
                DisplayPreferences.arrowEdge(context)));
    }

    static LinearLayout pair(Context context, int style, int color, int sizeDp) {
        return pair(context, style, color, sizeDp, DisplayPreferences.Level.ARROWS.scale(context));
    }

    static LinearLayout pair(Context context, int style, int color, int sizeDp, float scale) {
        return pair(context, style, color, sizeDp, scale, DisplayPreferences.arrowShade(context),
                DisplayPreferences.arrowEdge(context));
    }

    static LinearLayout pair(Context context, int style, int color, int sizeDp, float scale, Shade shade, int edge) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER);
        row.setLayoutDirection(android.view.View.LAYOUT_DIRECTION_LTR);
        int d = Math.round(context.getResources().getDisplayMetrics().density * sizeDp);
        for (int i = 0; i < 2; i++) {
            ImageView glyph = new ImageView(context);
            glyph.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            glyph.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if (!hasFrame(style, DisplayPreferences.theme(context) == DisplayPreferences.Theme.SIMPLE)) {
                int pad = d / 8;
                glyph.setPadding(pad,pad,pad,pad);
            }
            row.addView(glyph, d + d/5, d);
        }
        updatePair(row, style, color, scale, shade, edge);
        return row;
    }

    static void updatePair(LinearLayout row, int style, int color, float scale, Shade shade, int edge) {
        for (int i = 0; i < row.getChildCount(); i++) {
            ImageView glyph = (ImageView) row.getChildAt(i);
            glyph.setImageDrawable(design(row.getContext(), style, i == 0, color, false, scale, shade, edge));
        }
    }

    @Override public int getIntrinsicWidth() { return classic ? 58 : 64; }
    @Override public int getIntrinsicHeight() { return classic ? 82 : 64; }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public void setAlpha(int alpha) {
        pen.setAlpha(alpha);
        if (contour != null) contour.setAlpha(alpha);
        invalidateSelf();
    }
    @Override public void setColorFilter(ColorFilter filter) {
        pen.setColorFilter(filter);
        if (contour != null) contour.setColorFilter(filter);
        invalidateSelf();
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        int save = canvas.save();
        canvas.translate(bounds.exactCenterX(), bounds.exactCenterY());
        if (classic) {
            boolean mirror = back != (getLayoutDirection() == android.view.View.LAYOUT_DIRECTION_RTL);
            canvas.scale((mirror ? -1 : 1) * bounds.width() / 48f, bounds.height() / 64f);
            canvas.translate(-24, -32);
        } else {
            float s = Math.min(bounds.width(), bounds.height()) / 24f;
            canvas.scale(back ? -s : s, s);
            canvas.translate(-12,-12);
        }
        if (contour != null) canvas.drawPath(path, contour);
        canvas.drawPath(path, pen);
        canvas.restoreToCount(save);
    }
}
