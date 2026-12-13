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
    static final int OTHER_THEME = 5;
    static final int CHEVRON = 6, DARK = 7, GRAPHITE = 8, LIGHT = 9;
    private static final int[] ORDER = {0, OTHER_THEME, CHEVRON, DARK, GRAPHITE, LIGHT, 1, 2, 3, 4};
    private static final int[] NAMES = {0, R.string.arrow_straight, R.string.arrow_double,
            R.string.arrow_triangle, R.string.arrow_skip, 0, R.string.arrow_plain,
            R.string.arrow_dark, R.string.arrow_graphite, R.string.arrow_light};
    static final int COUNT = ORDER.length;

    static int styleAt(int position) {
        return ORDER[position];
    }

    static String label(Context context, int style) {
        boolean simple = DisplayPreferences.theme2(context);
        if (style == 0) return DisplayPreferences.themeName(context, simple)
                + " (" + context.getString(R.string.color_default) + ")";
        if (style == OTHER_THEME) return DisplayPreferences.themeName(context, !simple);
        return context.getString(NAMES[style]);
    }

    static boolean hasFrame(int style, boolean simple) {
        return (simple ? style == 0 : style == OTHER_THEME)
                || style == DARK || style == GRAPHITE || style == LIGHT;
    }
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final boolean back;

    private StationArrows(int style, boolean back, int color) {
        this.back = back;
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setStrokeWidth(2.1f);
        pen.setColor(color);
        switch (style) {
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
            default:
                path.moveTo(9, 5); path.lineTo(16, 12); path.lineTo(9, 19);
        }
    }

    private static Drawable symbol(Context context, int style, boolean back, int color) {
        if (style >= 1 && style <= 4) return new StationArrows(style, back, color);
        if (style == GRAPHITE) return new StationArrows(2, back, color);
        boolean classic = style == 0 || style == OTHER_THEME;
        int icon = classic ? (back ? R.drawable.ic_arrow_previous_skoda : R.drawable.ic_arrow_next_skoda)
                : (back ? R.drawable.theme2_back : R.drawable.theme2_forward);
        Drawable glyph = context.getDrawable(icon).mutate();
        glyph.setTint(color);
        return glyph;
    }

    // Draw the complete button as one square image. A rectangular touch target (Classic)
    // must not stretch the ring or tint the bezel when the radio uses a light background.
    private static Drawable design(Context context, int style, boolean back, int color,
                                   boolean live, float scale) {
        boolean simple = DisplayPreferences.theme2(context);
        if (!hasFrame(style, simple)) {
            Drawable glyph = symbol(context, style, back, color);
            if (scale == 1f) return glyph;
            // Scale only the artwork about its centre, keeping the button and touch area fixed.
            return new DrawableWrapper(glyph) {
                @Override public void draw(Canvas canvas) {
                    int save = canvas.save();
                    canvas.scale(scale, scale, getBounds().exactCenterX(), getBounds().exactCenterY());
                    super.draw(canvas);
                    canvas.restoreToCount(save);
                }
            };
        }
        int top = 0xff1a374f, bottom = 0xff081524, edge = 0x887db7d7, ink = Color.WHITE;
        if (style == DARK) {
            top = 0xff11151b; bottom = 0xff030508; edge = 0xff566575; ink = 0xffd5dee7;
        } else if (style == GRAPHITE) {
            top = 0xff313841; bottom = 0xff111419; edge = 0xff65707c; ink = 0xffe6edf2;
        } else if (style == LIGHT) {
            top = 0xffe7eff5; bottom = 0xffb7c8d6; edge = 0xff93adbf; ink = 0xff0a1620;
        }
        GradientDrawable bezel = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        bezel.setSize(120, 120);
        if (style == GRAPHITE) bezel.setCornerRadius(28);
        else bezel.setShape(GradientDrawable.OVAL);
        bezel.setStroke(2, edge);
        Drawable glyph = symbol(context, style == 0 || style == OTHER_THEME ? CHEVRON : style, back, ink);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{bezel, glyph});
        layers.setPaddingMode(LayerDrawable.PADDING_MODE_STACK);
        int size = Math.round((style == GRAPHITE ? 66 : 56) * scale);
        layers.setLayerSize(1, size, size);
        layers.setLayerGravity(1, Gravity.CENTER);
        return live ? new RippleDrawable(ColorStateList.valueOf(0x7094ddff), layers, null) : layers;
    }

    static void apply(ImageView button, int style, boolean back, int color) {
        Context context = button.getContext();
        button.setImageTintList(null);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (hasFrame(style, DisplayPreferences.theme2(context))) {
            button.setPadding(0,0,0,0);
            button.setBackground(null);
        }
        button.setImageDrawable(design(context, style, back, color, true,
                DisplayPreferences.Level.ARROWS.scale(context)));
    }

    static LinearLayout pair(Context context, int style, int color, int sizeDp) {
        return pair(context, style, color, sizeDp, DisplayPreferences.Level.ARROWS.scale(context));
    }

    static LinearLayout pair(Context context, int style, int color, int sizeDp, float scale) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER);
        row.setLayoutDirection(android.view.View.LAYOUT_DIRECTION_LTR);
        int d = Math.round(context.getResources().getDisplayMetrics().density * sizeDp);
        for (boolean back : new boolean[]{true, false}) {
            ImageView glyph = new ImageView(context);
            glyph.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            glyph.setScaleType(ImageView.ScaleType.FIT_CENTER);
            glyph.setImageDrawable(design(context, style, back, color, false, scale));
            if (!hasFrame(style, DisplayPreferences.theme2(context))) {
                int pad = d / 8;
                glyph.setPadding(pad,pad,pad,pad);
            }
            row.addView(glyph, d + d/5, d);
        }
        return row;
    }

    @Override public int getIntrinsicWidth() { return 64; }
    @Override public int getIntrinsicHeight() { return 64; }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public void setAlpha(int alpha) { pen.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { pen.setColorFilter(filter); invalidateSelf(); }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        float s = Math.min(bounds.width(), bounds.height()) / 24f;
        int save = canvas.save();
        canvas.translate(bounds.exactCenterX(), bounds.exactCenterY());
        canvas.scale(back ? -s : s, s);
        canvas.translate(-12,-12);
        canvas.drawPath(path, pen);
        canvas.restoreToCount(save);
    }
}
