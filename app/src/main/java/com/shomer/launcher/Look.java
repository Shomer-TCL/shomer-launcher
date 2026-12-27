package com.shomer.launcher;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/**
 * The modern-1 look: colours, sizes and the focus ring. Every size is in mock pixels: the approved mockups
 * are drawn on a 240x320 screen, and {@link #px} scales them to the real screen width, so the phone shows
 * exactly the mockup whatever density it reports.
 */
final class Look {
    private Look() {}

    /** Settings › Theme, as stored: 0 and 1 are what 0.1.7 and earlier stored; nothing stored = FOLLOW. */
    static final int DARK = 0, BLACK = 1, LIGHT = 2, FOLLOW = 3;

    /** The look in use now: LIGHT, DARK or BLACK (FOLLOW is already settled into one of them). */
    static int look = -1;
    static int BG, CARD, CARD2, LINE, TX, DIM, ACC, FOCUS_FILL, SOFT_BAR, LABEL, DOCK_BG;
    /** On a focused row: its text, and its icon. */
    static int FOCUS_TX, FOCUS_ICON;
    /** Chevrons and move arrows on a focused row; the letters a search matched; the Hebrew date; an alert's words. */
    static int CHEVRON, MATCH, HEBREW, BODY;
    static int BADGE, DOT, EDGE, TRACK, KNOB, GLOW, GLYPH_TILE, FIRE, MOON;

    static { use(DARK); }

    /** The look for a stored theme choice on this phone now. */
    static int choose(int theme, Context c) {
        if (theme == DARK || theme == BLACK || theme == LIGHT) return theme;
        int night = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES ? DARK : LIGHT;
    }

    static boolean light() { return look == LIGHT; }

    static void use(int which) {
        look = which;
        boolean l = which == LIGHT;
        BG = l ? 0xFFE2ECF7 : which == BLACK ? 0xFF000000 : 0xFF0B0E13;
        CARD = l ? 0xFFF1F7FD : 0xFF161B22;
        CARD2 = l ? 0xFFD5E3F2 : 0xFF1C222B;
        LINE = l ? 0xFFBFD1E6 : 0xFF232A35;
        TX = l ? 0xFF14202E : 0xFFF2F4F7;
        DIM = l ? 0xFF4C5B70 : 0xFF9AA4B2;
        ACC = l ? 0xFF1B57B0 : 0xFF3D8BFF;
        FOCUS_FILL = l ? 0xFFA9CBF1 : 0xFF1E2A3C;
        SOFT_BAR = l ? 0xFFCFDFF0 : 0xFF10141A;
        LABEL = l ? 0xFF34435A : 0xFFC9D1DC;
        DOCK_BG = l ? 0xEBF1F7FD : 0xEB161B22;
        FOCUS_TX = l ? 0xFF0A2540 : 0xFFFFFFFF;
        FOCUS_ICON = l ? 0xFF0A2540 : 0xFFBFD4FF;
        CHEVRON = l ? 0xFF0A2540 : 0xFF8DB8FF;
        MATCH = l ? 0xFF17479A : 0xFF7FB0FF;
        HEBREW = l ? 0xFF17479A : 0xFFBFD4FF;
        BODY = l ? 0xFF34435A : 0xFFB8C1CD;
        BADGE = l ? 0xFFAE231B : 0xFFE5484D;
        DOT = l ? 0xFF6B7E98 : 0xFF3A4350;
        EDGE = l ? 0xFFBFD1E6 : 0xFF2A313C;
        TRACK = l ? 0xFF7F97B5 : 0xFF2A313C;
        KNOB = l ? 0xFF1B57B0 : 0xFFFFFFFF;
        GLOW = l ? 0xFFF8FBFF : 0xFF15203A;
        GLYPH_TILE = l ? 0xFF5E6B7E : 0xFF1C222B;
        FIRE = l ? 0xFF744B00 : 0xFFFFB547;
        MOON = l ? 0xFF2A5AA8 : 0xFF8DB8FF;
    }

    /** Views that keep their own colors on a focused row (an icon on its own tile). */
    static final String KEEP = "keep";

    /**
     * Light look: every word and icon on a stop turns to the focus text color while the stop is focused. Call it
     * once the row has all its views; a color set later by the row itself still wins.
     */
    static void track(View v) {
        if (!light()) return;
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            t.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_focused}, {android.R.attr.state_selected}, {}},
                    new int[]{FOCUS_TX, FOCUS_TX, t.getCurrentTextColor()}));
        } else if (v instanceof ViewGroup && v.findViewWithTag("badge") == null || v.isFocusable()) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (KEEP.equals(c.getTag())) continue;
                track(c);
                // A parent passes its state only to children that asked for it before they were added.
                ViewGroup.LayoutParams lp = c.getLayoutParams();
                c.setDuplicateParentStateEnabled(true);
                g.removeViewAt(i);
                g.addView(c, i, lp);
            }
        }
    }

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
