package fi.radioplus.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.ViewOutlineProvider;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.DecimalFormatSymbols;

import fi.radioplus.app.DisplayPreferences.Tone;

/** One draft per opening. Back, Cancel and closing the parent never persist a preview. */
final class RadioColorDialog extends Dialog {
    private static final int[] BACKGROUNDS = {0xff050608, 0xff172335, 0xff083b46, 0xff163d33,
            0xff443022, 0xff502332, 0xff34244b, 0xffe6edf2};
    private final Activity screen;
    private final Tone tone;
    private final int[] samples;
    private final ColorField field;
    private final Button custom;
    private final int width, height, collapsedHeight;
    private final Button[] swatches;
    private final Button save;
    private final TextView preview, hex, dial;
    private final LinearLayout example;
    private final GradientDrawable chip;
    private int draft;

    RadioColorDialog(Activity screen, Tone tone, Runnable applied) {
        super(screen, R.style.RadioDialogTheme);
        this.screen = screen;
        this.tone = tone;
        samples = tone == Tone.BACKGROUND ? BACKGROUNDS : new int[]{
                screen.getColor(R.color.accent), RadioPalette.FREQUENCY_DEFAULT, 0xff609aff, 0xffc299ff,
                0xffff5656, 0xffffa258, 0xffffdb58, 0xffffffff};
        swatches = new Button[samples.length];
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        int title = tone.title;
        setTitle(title);
        View viewport = screen.findViewById(android.R.id.content);
        width = Math.min(dp(764), viewport.getWidth() - dp(32));
        height = Math.min(dp(466), viewport.getHeight() - dp(24));
        boolean compact = height < dp(464);
        boolean wide = width >= dp(644);
        int columns = wide || width >= dp(494) ? 8 : 4;
        int other = dp(compact ? 16 + 44 + 56 + 56 : 30 + 52 + 74 + 64)
                + dp(compact ? 64 : 78) * (samples.length / columns) + (wide ? 0 : dp(54));
        collapsedHeight = Math.min(height, other);
        LinearLayout root = box(true);
        root.setPadding(dp(18), dp(compact ? 8 : 16), dp(18), dp(compact ? 8 : 14));
        root.setBackground(shape(0xff0c121b, 0xff3e4b5c, 1, 14));

        LinearLayout header = box(false);
        TextView heading = label(23, Color.WHITE);
        heading.setText(title);
        fit(heading, 23);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        hex = label(17, 0xffb5cbe0);
        hex.setId(R.id.palette_hex);
        hex.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        hex.setTypeface(Typeface.MONOSPACE);
        hex.setPaddingRelative(dp(8),0,0,0);
        chip = shape(Color.TRANSPARENT,0xff77899b,1,6);
        chip.setSize(dp(24),dp(24));
        hex.setCompoundDrawablePadding(dp(9));
        hex.setCompoundDrawablesRelativeWithIntrinsicBounds(chip,null,null,null);
        header.addView(hex);
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(compact ? 44 : 52)));

        ScrollView scroll = new ScrollView(screen);
        LinearLayout controls = box(true);
        preview = label(23, Color.WHITE);
        preview.setId(R.id.palette_preview);
        preview.setGravity(Gravity.CENTER);
        preview.setEllipsize(android.text.TextUtils.TruncateAt.END);
        preview.setPadding(dp(14),0,dp(14),0);
        fit(preview, 21);
        example = box(false);
        example.setGravity(Gravity.CENTER);
        example.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(10));
            }
        });
        example.setClipToOutline(true);
        dial = label(20,Color.WHITE);
        dial.setId(R.id.palette_dial);
        dial.setGravity(Gravity.CENTER);
        dial.setTextDirection(View.TEXT_DIRECTION_LTR);
        fit(dial,20);
        configureExample(compact);
        controls.addView(example, new LinearLayout.LayoutParams(-1,dp(compact ? 56 : 74)));
        LinearLayout palette = null;
        for (int i = 0; i < samples.length; i++) {
            if (i % columns == 0) {
                palette = box(false);
                controls.addView(palette, new LinearLayout.LayoutParams(-1,dp(compact ? 64 : 78)));
            }
            int color = samples[i];
            Button swatch = button(0,0);
            swatch.setTextColor(RadioPalette.textOn(color));
            swatch.setForeground(new RippleDrawable(ColorStateList.valueOf(0x4294ddff),
                    null, shape(Color.WHITE, 0, 0, 10)));
            swatch.setContentDescription(RadioPalette.hex(color));
            swatch.setOnClickListener(v -> choose(color));
            swatches[i] = swatch;
            palette.addView(swatch, part(48, 4));
        }
        field = new ColorField(screen, color -> {
            draft = color;
            render();
        });
        field.setVisibility(View.GONE);
        custom = button(R.id.palette_custom, R.string.color_custom);
        custom.setOnClickListener(v -> showField(!field.isShown()));
        if (wide) {
            LinearLayout.LayoutParams end = new LinearLayout.LayoutParams(dp(140),dp(48));
            end.setMarginStart(dp(6));
            end.setMarginEnd(dp(4));
            palette.addView(custom,end);
        } else {
            controls.addView(custom,new LinearLayout.LayoutParams(-1,dp(54)));
        }
        controls.addView(field, new LinearLayout.LayoutParams(-1, Math.max(dp(126),height - other)));
        scroll.addView(controls);
        root.addView(scroll, new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout actions = box(false);
        Button reset = button(R.id.palette_reset,R.string.color_default);
        reset.setOnClickListener(v -> choose(0));
        actions.addView(reset, part(50, 4));
        Button cancel = button(R.id.palette_cancel,R.string.message_017);
        cancel.setOnClickListener(v -> dismiss());
        actions.addView(cancel, part(50, 4));
        save = button(R.id.palette_save,R.string.message_077);
        save.setTextColor(0xff081624);
        save.setOnClickListener(v -> {
            boolean changed = DisplayPreferences.color(screen,tone) != draft;
            if (changed) DisplayPreferences.setColor(screen,tone,draft);
            dismiss();
            if (changed) applied.run();
        });
        actions.addView(save, part(50,4));
        root.addView(actions, new LinearLayout.LayoutParams(-1,dp(compact ? 56 : 64)));
        setContentView(root);
        Window window = getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(.78f);
            window.setLayout(Math.max(1,width),Math.max(1,collapsedHeight));
        }
        int stored = DisplayPreferences.color(screen,tone);
        choose(stored);
        if (stored != 0 && !isPreset()) showField(true);
    }

    private void configureExample(boolean compact) {
        switch (tone) {
            case METADATA:
                TextView current = screen.findViewById(R.id.dial_frequency);
                if (current == null) current = screen.findViewById(R.id.classic_dial);
                if (current != null && current.getText().toString().matches(".*[0-9].*")) {
                    dial.setText(current.getText());
                } else {
                    char decimal = DecimalFormatSymbols.getInstance(
                            screen.getResources().getConfiguration().getLocales().get(0)).getDecimalSeparator();
                    FavoriteStation sample = new FavoriteStation(0, 98600, "");
                    dial.setText(screen.getString(R.string.sample_frequency,
                            BandUi.labelForBand(sample.band), CarouselPanel.dial(sample, decimal)));
                }
                preview.setText(R.string.sample_rds);
                example.addView(dial, new LinearLayout.LayoutParams(0,-1,1));
                example.addView(preview, new LinearLayout.LayoutParams(0,-1,1));
                return;
            case SETTINGS:
                preview.setText(R.string.settings_appearance);
                dial.setText("✓");
                example.addView(preview, new LinearLayout.LayoutParams(0,-1,1));
                example.addView(dial, dp(54), -1);
                return;
            case FRAME:
                preview.setText(R.string.sample_playing_station);
                break;
            case ACCENT:
                preview.setText(R.string.action_saved);
                break;
            case BACKGROUND:
                preview.setText(DisplayPreferences.theme(screen).label);
                break;
        }
        int sampleWidth = dp(tone == Tone.FRAME ? 340 : 262);
        example.addView(preview, Math.min(sampleWidth, width - dp(60)), dp(compact ? 48 : 60));
    }

    private boolean isPreset() {
        for (int color : samples) if (draft == color) return true;
        return false;
    }

    private void showField(boolean open) {
        field.setVisibility(open ? View.VISIBLE : View.GONE);
        custom.setSelected(open);
        Window window = getWindow();
        if (window != null) window.setLayout(Math.max(1,width),Math.max(1,open ? height : collapsedHeight));
        render();
    }

    private void choose(int color) {
        draft = color;
        field.setColor(new RadioPalette(screen,tone,color).swatch(tone));
        render();
    }

    private void render() {
        RadioPalette palette = new RadioPalette(screen,tone,draft);
        if (tone == Tone.SETTINGS) {
            example.setBackground(shape(palette.menuSelection, palette.menuAccent, 1, 9));
            preview.setTextColor(palette.menuAccent);
            dial.setTextColor(palette.menuAccent);
        } else {
            if (tone == Tone.BACKGROUND || example.getBackground() == null) {
                example.setBackground(new RadioBackdrop(screen, palette));
            }
            preview.setTextColor(tone == Tone.METADATA ? palette.rds : palette.ink);
            dial.setTextColor(palette.dial);
            if (palette.split && (tone == Tone.ACCENT || tone == Tone.FRAME)) {
                boolean row = tone == Tone.FRAME;
                preview.setBackground(palette.splitSelection(row));
                preview.setTextColor(row ? palette.splitRowInk() : palette.ink);
            } else if (tone == Tone.FRAME) {
                preview.setBackground(shape(Color.TRANSPARENT, palette.marker, 3, 10));
            } else if (tone == Tone.ACCENT && palette.simple) {
                GradientDrawable bar = shape(palette.accent, 0, 0, 2);
                bar.setSize(dp(104), dp(3));
                preview.setCompoundDrawablesWithIntrinsicBounds(null, null, null, bar);
            } else if (tone == Tone.ACCENT) {
                preview.setTextColor(Color.WHITE);
                preview.setBackground(shape(0xff101728, palette.accent, 2, 2));
            }
        }
        if (!Integer.valueOf(palette.menuAccent).equals(save.getTag())) {
            save.setBackground(shape(palette.menuAccent, palette.menuAccent, 1, 9));
            save.setTag(palette.menuAccent);
        }
        hex.setText(draft == 0 ? screen.getString(R.string.color_default) : RadioPalette.hex(draft));
        boolean open = field.getVisibility() == View.VISIBLE;
        int customTint = open ? palette.menuAccent : 0;
        if (!Integer.valueOf(customTint).equals(custom.getTag())) {
            custom.setBackground(shape(open ? palette.menuSelection : 0xff182738,
                    open ? palette.menuAccent : 0xff395065, 1, 9));
            custom.setTextColor(open ? palette.menuAccent : Color.WHITE);
            custom.setTag(customTint);
        }
        chip.setColor(palette.swatch(tone));
        for (int i=0; i<samples.length; i++) {
            Button swatch = swatches[i];
            boolean chosen = draft == samples[i];
            if (swatch.getTag() != null && swatch.isSelected() == chosen) continue;
            swatch.setTag(Boolean.TRUE);
            swatch.setSelected(chosen);
            swatch.setText(chosen ? "✓" : "");
            swatch.setBackground(shape(samples[i],chosen ? Color.WHITE : 0x607d96aa, chosen ? 2 : 1, 10));
        }
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) DisplayPreferences.applyBars(getWindow(), DisplayPreferences.fullScreen(screen));
    }

    private int dp(int value) {
        return Math.round(value * screen.getResources().getDisplayMetrics().density);
    }

    private LinearLayout box(boolean vertical) {
        LinearLayout view = new LinearLayout(screen);
        view.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setBaselineAligned(false);
        return view;
    }

    private LinearLayout.LayoutParams part(int h, int margin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,dp(h),1f);
        p.setMargins(dp(margin),0,dp(margin),0);
        return p;
    }

    private GradientDrawable shape(int color, int stroke, int width, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setStroke(dp(width),stroke);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private TextView label(int size, int color) {
        TextView v = new TextView(screen);
        v.setTextColor(color);
        v.setTextSize(size);
        v.setIncludeFontPadding(false);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    private void fit(TextView view, int max) {
        view.setMaxLines(1);
        view.setAutoSizeTextTypeUniformWithConfiguration(11,max,1,android.util.TypedValue.COMPLEX_UNIT_SP);
    }

    private Button button(int id, int text) {
        Button view = new Button(screen);
        if (id != 0) view.setId(id);
        if (text != 0) view.setText(text);
        view.setPadding(dp(4),0,dp(4),0);
        view.setMinimumWidth(0);
        view.setMinWidth(0);
        view.setStateListAnimator(null);
        view.setAllCaps(false);
        view.setTextColor(Color.WHITE);
        view.setBackground(shape(0xff182738,0xff395065,1,9));
        view.setForeground(CarouselPanel.ripple());
        fit(view,19);
        return view;
    }
}
