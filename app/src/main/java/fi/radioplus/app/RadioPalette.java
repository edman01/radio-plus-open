package fi.radioplus.app;

import android.content.Context;
import fi.radioplus.app.DisplayPreferences.Tone;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;

import java.util.Locale;

/** Menu accents are independent from the current radio theme and surface. */
final class RadioPalette {
    static final int FREQUENCY_DEFAULT = 0xffa7e4ff;
    final int menuChoice, menuAccent, menuSelection;
    final int surface, highlight, frameChoice, metatext, dial, rds;
    final int paper, ink, secondary, marker, accent, outline;
    final DisplayPreferences.Theme theme;
    final boolean simple, split;

    RadioPalette(Context context) {
        this(context, null, 0);
    }

    RadioPalette(Context context, Tone editing, int draft) {
        theme = DisplayPreferences.theme(context);
        simple = theme == DisplayPreferences.Theme.SIMPLE;
        split = theme == DisplayPreferences.Theme.SPLIT;
        int requested = editing == Tone.SETTINGS ? draft : DisplayPreferences.color(context, Tone.SETTINGS);
        menuChoice = requested == 0 ? context.getColor(R.color.accent) : requested;
        menuAccent = legibleAccent(menuChoice);
        menuSelection = mix(0xff0c141e, menuAccent, .14f);
        surface = editing == Tone.BACKGROUND ? draft : DisplayPreferences.color(context, Tone.BACKGROUND);
        highlight = editing == Tone.ACCENT ? draft : DisplayPreferences.color(context, Tone.ACCENT);
        frameChoice = editing == Tone.FRAME ? draft : DisplayPreferences.color(context, Tone.FRAME);
        metatext = editing == Tone.METADATA ? draft : DisplayPreferences.color(context, Tone.METADATA);
        paper = surface != 0 ? surface : split ? 0xff0a0b0e : simple ? 0xff08243e : 0xff070b13;
        ink = surface == 0 ? 0xfff8fbff : textOn(paper);
        secondary = readable(simple ? 0xffc7dced : context.getColor(R.color.text_secondary), paper);
        int defaultAccent = split ? 0xffff5145 : context.getColor(R.color.accent);
        accent = highlight == 0 ? defaultAccent : highlight;
        marker = frameChoice == 0 ? (split ? accent : defaultAccent) : frameChoice;
        outline = contrast(marker, paper) >= 3f ? 0xff061728 : textOn(paper);
        dial = readable(metatext == 0 ? (split ? 0xffc7c9d4 : FREQUENCY_DEFAULT) : metatext, paper);
        rds = metatext == 0 ? secondary : dial;
    }

    int splitRowColor() {
        return mix(paper, marker, .085f);
    }

    int splitRowInk() {
        return readable(ink, splitRowColor());
    }

    GradientDrawable splitSelection(boolean row) {
        if (!row) return new GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT,
                new int[]{paper, mix(paper, accent, .24f)});
        GradientDrawable fill = new GradientDrawable();
        int base = splitRowColor();
        fill.setColor(base);
        fill.setStroke(2, contrast(marker, base) >= 3f ? marker : mix(marker, textOn(base), .6f));
        return fill;
    }

    int swatch(Tone tone) {
        switch (tone) {
            case BACKGROUND: return paper;
            case ACCENT: return accent;
            case SETTINGS: return menuChoice;
            case FRAME: return marker;
            default: return metatext == 0 ? dial : metatext;
        }
    }

    static String hex(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0x00ffffff);
    }

    static int mix(int from, int to, float weight) {
        return Color.rgb(Math.round(Color.red(from) * (1f - weight) + Color.red(to) * weight),
                Math.round(Color.green(from) * (1f - weight) + Color.green(to) * weight),
                Math.round(Color.blue(from) * (1f - weight) + Color.blue(to) * weight));
    }

    // A very dark choice on the always-dark settings panel must stay legible.
    private static int legibleAccent(int requested) {
        for (int step = 0; step < 20; step++) {
            int color = mix(requested, Color.WHITE, step / 20f);
            if (contrast(color, mix(0xff0c141e, color, .14f)) >= 4.5f
                    && contrast(color, 0xff182738) >= 4.5f) return color;
        }
        return Color.WHITE;
    }

    static int textOn(int background) {
        return Color.luminance(background) > .179f ? Color.BLACK : Color.WHITE;
    }

    static float contrast(int a, int b) {
        float first = Color.luminance(a) + .05f;
        float second = Color.luminance(b) + .05f;
        return Math.max(first, second) / Math.min(first, second);
    }

    static int readable(int preferred, int background) {
        return contrast(preferred, background) >= 4.5f ? preferred : textOn(background);
    }

    /** The built-in selectors use a fixed green stroke. Keep the dark label/nav fill. */
    void tintClassicTab(View tab) {
        if (highlight == 0) return;
        int dp = Math.max(1, Math.round(tab.getResources().getDisplayMetrics().density));
        GradientDrawable selected = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff192234, 0xff070a11});
        selected.setStroke(dp * 2, highlight);
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_selected}, new InsetDrawable(selected, dp,dp,dp,dp*3));
        background.addState(new int[]{}, tab.getBackground().mutate());
        tab.setBackground(background);
        if (contrast(highlight, 0xff101728) < 3f) {
            GradientDrawable edge = new GradientDrawable();
            edge.setStroke(dp, Color.WHITE);
            StateListDrawable foreground = new StateListDrawable();
            foreground.addState(new int[]{android.R.attr.state_selected},
                    new InsetDrawable(edge, dp*3, dp*3, dp*3, dp*5));
            tab.setForeground(foreground);
        }
    }

    void tintClassicCard(View card) {
        if (frameChoice == 0) return;
        float dp = card.getResources().getDisplayMetrics().density;
        StateListDrawable states = new StateListDrawable();
        for (int state : new int[]{android.R.attr.state_activated, android.R.attr.state_pressed}) {
            GradientDrawable border = new GradientDrawable();
            border.setCornerRadius(2f * dp);
            border.setStroke(Math.round((state == android.R.attr.state_activated ? 3f : 2f) * dp), marker);
            if (contrast(marker, 0xff101728) < 3f) {
                GradientDrawable inner = new GradientDrawable();
                inner.setStroke(Math.max(1, Math.round(dp)), Color.WHITE);
                states.addState(new int[]{state}, new android.graphics.drawable.LayerDrawable(
                        new android.graphics.drawable.Drawable[]{border, new InsetDrawable(inner, Math.round(dp*3))}));
            } else states.addState(new int[]{state}, border);
        }
        states.addState(new int[]{}, card.getForeground().mutate());
        card.setForeground(states);
    }
}
