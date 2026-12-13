package fi.radioplus.app;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Fit the complete station mark, extending only the background into spare space. */
final class StationLogoDrawable extends Drawable {
    private final Bitmap bitmap;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect source;
    private final RectF target = new RectF();
    private final float outline;
    private final boolean solidBackground;
    private final float insetRatio;

    StationLogoDrawable(Bitmap bitmap, float density) {
        this(bitmap, density, 0);
    }

    StationLogoDrawable(Bitmap bitmap, float density, float insetRatio) {
        this.insetRatio = insetRatio;
        this.bitmap = bitmap;
        outline = 3f * density; // Selected station outline overlays the artwork.
        source = new Rect(0, 0, bitmap.getWidth(), bitmap.getHeight());
        if (bitmap.getConfig() == Bitmap.Config.HARDWARE) {
            solidBackground = false;
            return;
        }
        if (bitmap.hasAlpha()) trimTransparentMargin(bitmap, source);
        int right = bitmap.getWidth() - 1;
        int bottom = bitmap.getHeight() - 1;
        int corner = bitmap.getPixel(0, 0);
        // Even a flat white JPEG often has slightly different corner pixels.
        solidBackground = similar(corner, bitmap.getPixel(right, 0))
                && similar(corner, bitmap.getPixel(0, bottom))
                && similar(corner, bitmap.getPixel(right, bottom));
        if (solidBackground) {
            paint.setColor(corner);
        } else if (Color.alpha(corner) == 255) {
            // A colour gradient can continue past a smooth edge. Never stretch
            // the letters of a wordmark that runs right up to the image edge.
            if (smoothBorder(bitmap, right, bottom)) {
                paint.setShader(new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            }
        }
    }

    private static void trimTransparentMargin(Bitmap bitmap, Rect source) {
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        int[] row = new int[w];
        Rect visible = new Rect();
        for (int y = 0; y < h; y++) {
            bitmap.getPixels(row, 0, w, 0, y, w, 1);
            int left = 0;
            // Ignore near-invisible compression noise in transparent margins.
            while (left < w && Color.alpha(row[left]) <= 8) left++;
            if (left == w) continue;
            int right = w - 1;
            while (right > left && Color.alpha(row[right]) <= 8) right--;
            visible.union(left, y, right + 1, y + 1);
        }
        if (!visible.isEmpty()) source.set(visible);
    }

    private static boolean smoothBorder(Bitmap bitmap, int right, int bottom) {
        int[] edge = new int[Math.max(right, bottom) + 1];
        return smoothEdge(bitmap, edge, 0, 0, right + 1, 1)
                && smoothEdge(bitmap, edge, 0, bottom, right + 1, 1)
                && smoothEdge(bitmap, edge, 0, 0, 1, bottom + 1)
                && smoothEdge(bitmap, edge, right, 0, 1, bottom + 1);
    }

    private static boolean smoothEdge(Bitmap bitmap, int[] edge, int x, int y, int w, int h) {
        bitmap.getPixels(edge, 0, w, x, y, w, h);
        for (int i = 1; i < w * h; i++) {
            if (!similar(edge[i - 1], edge[i])) return false;
        }
        return true;
    }

    private static boolean similar(int a, int b) {
        return Color.alpha(a) == 255 && Color.alpha(b) == 255
                && Math.abs(Color.red(a) - Color.red(b)) <= 16
                && Math.abs(Color.green(a) - Color.green(b)) <= 16
                && Math.abs(Color.blue(a) - Color.blue(b)) <= 16;
    }

    @Override protected void onBoundsChange(Rect bounds) {
        target.set(bounds);
        if (bounds.isEmpty()) return;
        if (paint.getShader() == null) {
            float margin = Math.min(outline, Math.min(bounds.width(), bounds.height()) / 4f);
            target.inset(margin, margin);
        }
        if (insetRatio > 0 && (bitmap.hasAlpha() || solidBackground || paint.getShader() != null)) {
            float inset = Math.min(target.width(), target.height()) * insetRatio;
            target.inset(inset, inset);
        }
        Matrix fit = new Matrix();
        RectF image = new RectF(source);
        fit.setRectToRect(image, target, Matrix.ScaleToFit.CENTER);
        fit.mapRect(target, image);
        if (paint.getShader() != null) paint.getShader().setLocalMatrix(fit);
    }

    @Override public void draw(Canvas canvas) {
        if (paint.getShader() != null) {
            canvas.drawRect(getBounds(), paint);
        } else {
            if (solidBackground) canvas.drawRect(getBounds(), paint);
            canvas.drawBitmap(bitmap, source, target, paint);
        }
    }

    int backdrop() { return solidBackground ? paint.getColor() : 0xfff8fbff; }
    boolean displays(Bitmap other) { return bitmap == other; }

    @Override public int getIntrinsicWidth() { return bitmap.getWidth(); }
    @Override public int getIntrinsicHeight() { return bitmap.getHeight(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
}
