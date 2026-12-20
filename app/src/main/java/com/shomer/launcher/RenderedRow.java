package com.shomer.launcher;

import java.util.List;

/** A tap/accessibility action belongs to a row of the current rendering, not a captured slot. */
final class RenderedRow {
    private RenderedRow() {}

    static int currentIndex(List<?> visible, Object tapped, boolean foreground) {
        if (!foreground || tapped == null) return -1;
        for (int i = 0; i < visible.size(); i++) if (visible.get(i) == tapped) return i;
        return -1;
    }

    static String describe(String label, String value) {
        return value == null || value.isEmpty() ? label : label + ", " + value;
    }
}
