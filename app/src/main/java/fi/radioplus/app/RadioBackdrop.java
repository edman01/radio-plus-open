package fi.radioplus.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** The radio canvas and color samples use the same gradient, glow and Classic texture. */
final class RadioBackdrop extends Drawable {
    private final Paint base = new Paint();
    private final Paint glow = new Paint();
    private final Paint lines = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean simple, split;
    private final int surface, washColor;
    private final float intensity, spacing;

    RadioBackdrop(Context context, RadioPalette palette) {
        this(context, palette, DisplayPreferences.Level.GLOW.scale(context));
    }

    RadioBackdrop(Context context, RadioPalette palette, float intensity) {
        simple = palette.simple;
        split = palette.split;
        surface = palette.surface;
        // Darken near-threshold backgrounds when a white label would lose contrast.
        int wash = 0x14ffffff;
        if (surface != 0) {
            int lightest = RadioPalette.mix(surface, Color.WHITE, 20f / 255f);
            if (RadioPalette.contrast(palette.ink, lightest) < 4.5f
                    || RadioPalette.contrast(palette.dial, lightest) < 4.5f
                    || RadioPalette.contrast(palette.rds, lightest) < 4.5f) wash = 0x14000000;
        }
        washColor = wash;
        this.intensity = intensity;
        spacing = 58f * context.getResources().getDisplayMetrics().density;
        base.setColor(palette.paper);
        lines.setColor(0x12869ecd);
        lines.setStrokeWidth(1f);
        setAlpha(255);
    }

    @Override protected void onBoundsChange(Rect bounds) {
        if (bounds.isEmpty()) return;
        float w = bounds.width(), h = bounds.height();
        if (surface == 0 && !split) {
            base.setShader(simple
                    ? new LinearGradient(0, 0, 0, h, 0xff041328, 0xff010916, Shader.TileMode.CLAMP)
                    : new LinearGradient(0, 0, 0, h, new int[]{0xff080e1b, 0xff02050c, 0xff010207},
                            new float[]{0f, .52f, 1f}, Shader.TileMode.CLAMP));
        }
        if (intensity == 0f) return;
        float cy = h * (simple ? .409f : .46f);
        float radius = w * (simple ? .63f : .66f);
        RadialGradient halo;
        if (surface != 0 || split) {
            // A neutral wash leaves the hue of a custom background intact.
            halo = new RadialGradient(w / 2f, cy, radius, washColor,
                    washColor & 0x00ffffff, Shader.TileMode.CLAMP);
        } else {
            halo = new RadialGradient(w / 2f, cy, radius,
                    simple ? new int[]{0x60235383, 0x3815395d, 0x00010d22}
                            : new int[]{0x2e2c3f65, 0x12111a31, Color.TRANSPARENT},
                    new float[]{0f, simple ? .47f : .50f, 1f}, Shader.TileMode.CLAMP);
        }
        // Compress the same centre glow into the shallow sample instead of cropping it.
        if (h < w / 3f) {
            Matrix matrix = new Matrix();
            matrix.setScale(1f, h / (w * 9f / 16f), w / 2f, cy);
            halo.setLocalMatrix(matrix);
        }
        glow.setShader(halo);
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty()) return;
        int save = canvas.save();
        canvas.translate(bounds.left, bounds.top);
        int w = bounds.width(), h = bounds.height();
        canvas.drawRect(0, 0, w, h, base);
        if (intensity > 0f) canvas.drawRect(0, 0, w, h, glow);
        if (!simple && !split && surface == 0) {
            canvas.clipRect(0, 0, w, h);
            float run = h * .48f;
            for (float x = -run; x < w; x += spacing) {
                canvas.drawLine(x, h * .28f, x + run, h * .82f, lines);
            }
        }
        canvas.restoreToCount(save);
    }

    @Override public void setAlpha(int alpha) {
        base.setAlpha(alpha);
        glow.setAlpha(Math.round(intensity * alpha));
        lines.setAlpha(Math.round(18f * alpha / 255f));
        invalidateSelf();
    }

    @Override public void setColorFilter(ColorFilter filter) {
        base.setColorFilter(filter);
        glow.setColorFilter(filter);
        lines.setColorFilter(filter);
        invalidateSelf();
    }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
