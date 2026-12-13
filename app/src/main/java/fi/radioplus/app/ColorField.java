package fi.radioplus.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;

/** The full spectrum stays visible even when the previous choice was black. */
@android.annotation.SuppressLint("ViewConstructor") // RadioColorDialog supplies the draft listener directly.
final class ColorField extends LinearLayout {
    interface Listener { void changed(int color); }

    private static final int[] SPECTRUM = {Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN,
            Color.BLUE, Color.MAGENTA, Color.RED};
    private final float[] hsv = new float[3];
    private final float[] bright = {0f, 0f, 1f};
    private final float density = getResources().getDisplayMetrics().density;
    private final Surface spectrum, brightness;
    private final Listener listener;

    ColorField(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setOrientation(HORIZONTAL);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        spectrum = new Surface(context, false);
        brightness = new Surface(context, true);
        addView(spectrum, new LayoutParams(0, -1, 1));
        LayoutParams bar = new LayoutParams(Math.round(54 * density), -1);
        bar.leftMargin = Math.round(8 * density);
        addView(brightness, bar);
    }

    void setColor(int rgb) {
        Color.colorToHSV(rgb, hsv);
        refresh();
    }

    private void refresh() {
        brightness.updateGradient();
        spectrum.invalidate();
        brightness.invalidate();
    }

    private static float unit(float v) {
        return Math.max(0, Math.min(1, v));
    }

    private final class Surface extends View {
        private final boolean isBar;
        private final RectF area = new RectF();
        private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private LinearGradient colors, white;
        private int lastTop;
        private int pointer = MotionEvent.INVALID_POINTER_ID;

        Surface(Context context, boolean isBar) {
            super(context);
            this.isBar = isBar;
            setId(isBar ? R.id.palette_brightness : R.id.palette_field);
            setContentDescription(context.getString(isBar ? R.string.color_brightness : R.string.color_custom));
            setFocusable(true);
            setClickable(true);
        }

        @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            float pad = 5 * density;
            area.set(pad, pad, w - pad, h - pad);
            colors = null;
            if (isBar) {
                updateGradient();
            } else {
                colors = new LinearGradient(area.left, 0, area.right, 0, SPECTRUM, null, Shader.TileMode.CLAMP);
                white = new LinearGradient(0, area.top, 0, area.bottom, 0x00ffffff, Color.WHITE, Shader.TileMode.CLAMP);
            }
        }

        private void updateGradient() {
            if (area.isEmpty()) return;
            bright[0] = hsv[0];
            bright[1] = hsv[1];
            int top = Color.HSVToColor(bright);
            if (colors == null || top != lastTop) {
                colors = new LinearGradient(0, area.top, 0, area.bottom, top, Color.BLACK, Shader.TileMode.CLAMP);
                lastTop = top;
            }
        }

        @Override protected void onDraw(Canvas c) {
            if (area.isEmpty()) return;
            float r = 9 * density;
            brush.setStyle(Paint.Style.FILL);
            brush.setShader(colors);
            c.drawRoundRect(area, r, r, brush);
            if (!isBar) {
                brush.setShader(white);
                c.drawRoundRect(area, r, r, brush);
            }
            brush.setShader(null);
            brush.setStyle(Paint.Style.STROKE);
            if (isFocused()) {
                brush.setColor(Color.WHITE);
                brush.setStrokeWidth(2 * density);
                c.drawRoundRect(area, r, r, brush);
            }
            float x = area.left + area.width() * hsv[0] / 360;
            float y = area.bottom - area.height() * hsv[isBar ? 2 : 1];
            // A two-tone handle stays visible on both ends of the brightness scale.
            for (int pass = 0; pass < 2; pass++) {
                brush.setStrokeWidth((pass == 0 ? 5 : 2.5f) * density);
                brush.setColor(pass == 0 ? 0xb0000000 : Color.WHITE);
                if (isBar) {
                    c.drawRoundRect(area.left, y-3*density, area.right, y+3*density,
                            3*density, 3*density, brush);
                } else {
                    float radius = 10 * density;
                    c.drawCircle(Math.max(radius+3*density, Math.min(getWidth()-radius-3*density,x)),
                            Math.max(radius+3*density, Math.min(getHeight()-radius-3*density,y)),radius,brush);
                }
            }
        }

        private void change(float x, float y) {
            if (isBar) hsv[2] = unit(y);
            else {
                hsv[0] = 360f * unit(x);
                hsv[1] = unit(y);
                if (hsv[2] == 0) hsv[2] = 1;
            }
            refresh();
            listener.changed(Color.HSVToColor(hsv));
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                if (area.isEmpty()) return false;
                pointer = event.getPointerId(0);
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            int index = event.findPointerIndex(pointer);
            boolean up = action == MotionEvent.ACTION_UP || (action == MotionEvent.ACTION_POINTER_UP
                    && index == event.getActionIndex());
            if (index >= 0 && (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE || up)) {
                change((event.getX(index) - area.left) / area.width(),
                        (area.bottom - event.getY(index)) / area.height());
            }
            if (up || action == MotionEvent.ACTION_CANCEL) {
                pointer = MotionEvent.INVALID_POINTER_ID;
                getParent().requestDisallowInterceptTouchEvent(false);
                if (up) performClick();
            }
            return true;
        }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }

        @Override public boolean onKeyDown(int code, KeyEvent event) {
            float x = hsv[0] / 360f, y = hsv[isBar ? 2 : 1];
            if (code == KeyEvent.KEYCODE_DPAD_UP && y < 1) y += .025f;
            else if (code == KeyEvent.KEYCODE_DPAD_DOWN && y > 0) y -= .025f;
            else if (!isBar && code == KeyEvent.KEYCODE_DPAD_LEFT && x > 0) x -= 1f/72;
            else if (!isBar && code == KeyEvent.KEYCODE_DPAD_RIGHT && x < 1) x += 1f/72;
            else return super.onKeyDown(code, event);
            change(x, y);
            return true;
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setContentDescription(getContentDescription() + ", " + (isBar
                    ? Math.round(hsv[2]*100) + "%" : RadioPalette.hex(Color.HSVToColor(hsv))));
        }
    }
}
