package com.shomer.launcher2;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

/**
 * The modern-1 look: colours, sizes and the focus ring. Every size is in mock pixels: the approved mockups
 * are drawn on a 240x320 screen, and {@link #px} scales them to the real screen width, so the phone shows
 * exactly the mockup whatever density it reports.
 */
final class Look {
    private Look() {}

    /** Window background: Dark (default) or Black, from Settings › Theme. */
    static int BG = 0xFF0B0E13;
    static final int CARD = 0xFF161B22, CARD2 = 0xFF1C222B, LINE = 0xFF232A35;
    static final int TX = 0xFFF2F4F7, DIM = 0xFF9AA4B2, ACC = 0xFF3D8BFF, FOCUS_FILL = 0xFF1E2A3C;
    static final int SOFT_BAR = 0xFF10141A, LABEL = 0xFFC9D1DC, KEYNUM = 0xFF5D6878, KEYNUM_F = 0xFF8DB8FF;
    static final int HINT = 0xFF6B7688, MATCH = 0xFF7FB0FF, PALE = 0xFFBFD4FF, BADGE = 0xFFE5484D, DOT = 0xFF3A4350;
    static final int DOCK_BG = 0xEB161B22;

    /** Scale: real pixels per mock pixel (1 on a 240-wide screen, 2 in the 2x screenshots). */
    static float scale = 1f;
    /** Text size factor from Home settings (1, 1.15, 1.3). */
    static float text = 1f;

    static void init(Context c) {
        int w = Math.min(c.getResources().getDisplayMetrics().widthPixels, c.getResources().getDisplayMetrics().heightPixels);
        scale = w / 240f;
        if (scale <= 0) scale = 1f;
    }

    static int px(float mock) {
        return Math.round(mock * scale);
    }

    private static Typeface icons, light, medium, bold;

    static Typeface icons(Context c) {
        if (icons == null) icons = Typeface.createFromAsset(c.getAssets(), "icons.ttf");
        return icons;
    }

    static Typeface face(int weight) {
        if (weight <= 300) {
            if (light == null) light = Typeface.create("sans-serif-light", Typeface.NORMAL);
            return light;
        }
        if (weight <= 400) return Typeface.SANS_SERIF;
        if (weight <= 500) {
            if (medium == null) medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
            return medium;
        }
        if (bold == null) bold = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
        return bold;
    }

    /** A one-line label in mock px. */
    static TextView text(Context c, CharSequence s, float size, int weight, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * scale * text);
        t.setTypeface(face(weight));
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        t.setFontFeatureSettings("tnum");
        return t;
    }

    /** A Material icon glyph (see Icon for the code points). */
    static TextView icon(Context c, char glyph, float size, int color) {
        TextView t = new TextView(c);
        t.setText(String.valueOf(glyph));
        t.setTypeface(icons(c));
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * scale);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        return t;
    }

    static GradientDrawable round(int fill, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(px(radius));
        return d;
    }

    static GradientDrawable round(int fill, float radius, int stroke, float strokeW) {
        GradientDrawable d = round(fill, radius);
        d.setStroke(Math.max(1, px(strokeW)), stroke);
        return d;
    }

    /** The focus ring: 2px accent ring over the focus fill; `normal` (may be null) otherwise. */
    static Drawable focusable(Drawable normal, float radius) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, round(FOCUS_FILL, radius, ACC, 2));
        s.addState(new int[]{android.R.attr.state_selected}, round(FOCUS_FILL, radius, ACC, 2));
        s.addState(new int[]{}, normal == null ? round(0, radius) : normal);
        return s;
    }

    /** Makes a view a D-pad stop: focusable, no stock highlight, our ring. */
    static void stop(View v, Drawable normal, float radius) {
        v.setFocusable(true);
        v.setFocusableInTouchMode(true); // ring shows from the first frame, before any key press
        v.setDefaultFocusHighlightEnabled(false);
        v.setBackground(focusable(normal, radius));
    }
}
