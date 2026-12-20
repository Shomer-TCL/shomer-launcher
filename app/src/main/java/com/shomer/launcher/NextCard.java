package com.shomer.launcher;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

/** What the home card shows: the next zman that matters (candle lighting, Shabbat ends, sunset, sunrise). */
final class NextCard {
    final char glyph; final int color; final String title, sub; final long at;

    NextCard(char g, int c, String t, String s, long at) { glyph = g; color = c; title = t; sub = s; this.at = at; }

    static final int FIRE = 0xFFFFB547, SUN = 0xFFFFB547, MOON = 0xFF8DB8FF;
    private static final List<String> YOMTOV = Arrays.asList("Rosh Hashanah", "Yom Kippur", "Sukkot",
            "Shemini Atzeret", "Shemini Atzeret · Simchat Torah", "Pesach", "Shavuot");

    static NextCard compute(long now, Zmanim.City city) {
        // Select the event by the configured city's civil day, not the device clock.
        TimeZone tz = TimeZone.getTimeZone(city.tz);
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(now);
        Date today = c.getTime();
        int y = c.get(Calendar.YEAR), m = c.get(Calendar.MONTH) + 1, d = c.get(Calendar.DAY_OF_MONTH);
        int dow = c.get(Calendar.DAY_OF_WEEK);
        long sunset = Zmanim.sun(city, y, m, d, false);
        String hol = Hebrew.holidayOn(today, tz, city.israel);
        String erev = Hebrew.erev(today, tz, city.israel);
        boolean erevYomTov = erev != null && YOMTOV.contains(erev.substring(5));
        if (sunset > 0) {
            long candles = sunset - city.candles * 60_000L;
            if ((dow == Calendar.FRIDAY || erevYomTov) && now < candles) {
                String sub = erev != null ? erev : hol != null ? hol : "Erev Shabbat";
                return new NextCard(Icon.LOCAL_FIRE_DEPARTMENT, FIRE, "Candle lighting", sub, candles);
            }
            if (dow == Calendar.SATURDAY && now < sunset + 42 * 60_000L) {
                return new NextCard(Icon.DARK_MODE, MOON, "Shabbat ends", hol != null ? hol : "Motzei Shabbat", sunset + 42 * 60_000L);
            }
            if (dow == Calendar.FRIDAY && now >= candles) {
                c.add(Calendar.DAY_OF_MONTH, 1);
                long sat = Zmanim.sun(city, c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), false);
                if (sat > 0) return new NextCard(Icon.DARK_MODE, MOON, "Shabbat ends", "Shabbat", sat + 42 * 60_000L);
            }
        }
        long sunrise = Zmanim.sun(city, y, m, d, true);
        if (sunrise > now) {
            return new NextCard(Icon.WB_TWILIGHT, SUN, "Sunrise", hol != null ? hol : city.name, sunrise);
        }
        if (now < sunset) {
            return new NextCard(Icon.WB_TWILIGHT, SUN, "Sunset", hol != null ? hol : city.name, sunset);
        }
        c.setTimeInMillis(now);
        c.add(Calendar.DAY_OF_MONTH, 1);
        long rise = Zmanim.sun(city, c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), true);
        String tHol = Hebrew.holidayOn(c.getTime(), tz, city.israel);
        return new NextCard(Icon.WB_TWILIGHT, SUN, "Sunrise", tHol != null ? tHol : city.name, rise);
    }

    /** "in 4h 49m" / "in 12m" / "now". */
    static String until(long now, long at) {
        long min = (at - now + 59_999) / 60_000;
        if (min <= 0) return "now";
        if (min < 60) return "in " + min + "m";
        return "in " + (min / 60) + "h " + (min % 60) + "m";
    }
}
