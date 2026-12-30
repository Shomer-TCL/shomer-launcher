package com.shomer.launcher;

import android.content.ComponentName;
import android.graphics.drawable.Drawable;

/** One launchable app as the launcher shows it. */
final class App {
    final String key;          // flattened component: package/class
    final String pkg;
    final ComponentName component;
    final String realLabel;
    String label;               // the person's name for it, or the real label
    final char glyph;           // Shomer apps: a Material glyph on a coloured tile; 0 = use `icon`
    final int color;
    Drawable icon;
    int badge;

    App(ComponentName c, String realLabel, char glyph, int color) {
        this.component = c;
        this.key = c.flattenToShortString();
        this.pkg = c.getPackageName();
        this.realLabel = realLabel;
        this.label = realLabel;
        this.glyph = glyph;
        this.color = color;
    }

    String accessibilityLabel() {
        if (badge == BadgeCounts.UNKNOWN) return label + ", new notifications";
        if (badge <= 0) return label;
        if (badge == 1) return label + ", 1 notification";
        if (badge > 99) return label + ", more than 99 notifications";
        return label + ", " + badge + " notifications";
    }

    @Override
    public String toString() {
        return label;
    }
}
