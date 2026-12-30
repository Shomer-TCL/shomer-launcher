package com.shomer.launcher;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/** The app icon of the mockups: a rounded colour tile with a glyph (or the app's own icon), and a badge. */
final class Tiles {
    private Tiles() {}

    /** An icon `size` mock px square; the badge hangs over its top-right corner (parents must not clip). */
    static FrameLayout icon(Context c, App a, float size) {
        FrameLayout f = new FrameLayout(c);
        f.setClipChildren(false);
        f.setClipToPadding(false);
        if (a.glyph != 0) {
            GradientDrawable base = Look.round(a.color, size * 10f / 34f);
            GradientDrawable shine = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x1AFFFFFF, 0x1A000000});
            shine.setCornerRadius(Look.px(size * 10f / 34f));
            GradientDrawable rim = new GradientDrawable();
            rim.setCornerRadius(Look.px(size * 10f / 34f));
            rim.setColor(0);
            LayerDrawable bg = new LayerDrawable(new Drawable[]{base, shine});
            f.setBackground(bg);
            f.setElevation(0);
            TextView g = Look.icon(c, a.glyph, size * 20f / 34f, 0xFFFFFFFF);
            f.addView(g, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        } else {
            ImageView iv = new ImageView(c);
            iv.setImageDrawable(a.icon);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setClipToOutline(true);
            iv.setBackground(Look.round(Look.CARD2, size * 10f / 34f));
            f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        }
        TextView b = badge(c);
        b.setTag("badge");
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, Look.px(15), Gravity.TOP | Gravity.END);
        b.setTranslationX(Look.px(5));
        b.setTranslationY(-Look.px(4));
        f.addView(b, lp);
        setBadge(f, a.badge);
        return f;
    }

    static TextView badge(Context c) {
        TextView b = new TextView(c);
        b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Look.px(9.5f));
        b.setTypeface(Look.face(700));
        b.setTextColor(0xFFFFFFFF);
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        b.setMinWidth(Look.px(15));
        b.setPadding(Look.px(3), 0, Look.px(3), 0);
        b.setBackground(Look.round(Look.BADGE, 8, Look.BG, 1.5f));
        return b;
    }

    static void setBadge(View icon, int n) {
        TextView b = icon.findViewWithTag("badge");
        if (b == null) return;
        b.setVisibility(n != 0 ? View.VISIBLE : View.GONE);
        b.setText(n == BadgeCounts.UNKNOWN ? "•" : n > 99 ? "99+" : String.valueOf(n));
    }
}
