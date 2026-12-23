package com.shomer.launcher;

/** How the home card draws a Calendar zman: its glyph and color, and the "in 4h 49m" countdown. */
final class NextCard {
    private NextCard() {}

    static final int FIRE = 0xFFFFB547, SUN = 0xFFFFB547, MOON = 0xFF8DB8FF;

    /** Candle lighting a flame; nightfall, Shabbos/fast ends and midnight a moon; the day's zmanim the sun. */
    static char glyph(String key) {
        if ("candles".equals(key)) return Icon.LOCAL_FIRE_DEPARTMENT;
        return night(key) ? Icon.DARK_MODE : Icon.WB_TWILIGHT;
    }

    static int color(String key) {
        if ("candles".equals(key)) return FIRE;
        return night(key) ? MOON : SUN;
    }

    private static boolean night(String key) {
        if (key == null) return false;
        return key.startsWith("tzeis") || key.startsWith("bhs") || key.equals("havdalah") || key.equals("fastEnds")
                || key.equals("chatzosLayla") || key.equals("civilDusk");
    }

    /** "in 4h 49m" / "in 12m" / "now". */
    static String until(long now, long at) {
        long min = (at - now + 59_999) / 60_000;
        if (min <= 0) return "now";
        if (min < 60) return "in " + min + "m";
        return "in " + (min / 60) + "h " + (min % 60) + "m";
    }
}
