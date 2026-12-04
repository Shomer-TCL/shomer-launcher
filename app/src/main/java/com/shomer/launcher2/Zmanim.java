package com.shomer.launcher2;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Sunrise and sunset by the NOAA almanac method (accurate to about a minute), for preset cities.
 * Candle lighting = sunset - 18 minutes (Jerusalem: 40); Shabbat ends = sunset + 42 minutes.
 */
final class Zmanim {
    private Zmanim() {}

    static final class City {
        final String name; final double lat, lng; final String tz; final boolean israel; final int candles;
        City(String n, double la, double lo, String tz, boolean il, int candles) {
            name = n; lat = la; lng = lo; this.tz = tz; israel = il; this.candles = candles;
        }
    }

    static final City[] CITIES = {
            new City("New York", 40.6501, -73.9496, "America/New_York", false, 18),
            new City("Lakewood", 40.0821, -74.2097, "America/New_York", false, 18),
            new City("Monsey", 41.1112, -74.0685, "America/New_York", false, 18),
            new City("Baltimore", 39.2904, -76.6122, "America/New_York", false, 18),
            new City("Miami", 25.7617, -80.1918, "America/New_York", false, 18),
            new City("Chicago", 41.8781, -87.6298, "America/Chicago", false, 18),
            new City("Los Angeles", 34.0522, -118.2437, "America/Los_Angeles", false, 18),
            new City("Toronto", 43.6532, -79.3832, "America/Toronto", false, 18),
            new City("Montreal", 45.5017, -73.5673, "America/Toronto", false, 18),
            new City("London", 51.5072, -0.1276, "Europe/London", false, 18),
            new City("Manchester", 53.4808, -2.2426, "Europe/London", false, 18),
            new City("Antwerp", 51.2194, 4.4025, "Europe/Brussels", false, 18),
            new City("Jerusalem", 31.7683, 35.2137, "Asia/Jerusalem", true, 40),
            new City("Bnei Brak", 32.0807, 34.8338, "Asia/Jerusalem", true, 20),
    };

    /** The preset city for this zone (first match), else New York. */
    static int guessCity(String tzId) {
        for (int i = 0; i < CITIES.length; i++) if (CITIES[i].tz.equals(tzId)) return i;
        if ("Asia/Tel_Aviv".equals(tzId)) return 12;
        return 0;
    }

    /** Sunrise (rise=true) or sunset of the civil day `y-m-d` (month 1-12) as epoch ms, or -1 (no event). */
    static long sun(City c, int y, int m, int d, boolean rise) {
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        cal.clear();
        cal.set(y, m - 1, d);
        int n = cal.get(Calendar.DAY_OF_YEAR);
        double lngHour = c.lng / 15.0;
        double t = n + ((rise ? 6 : 18) - lngHour) / 24.0;
        double M = 0.9856 * t - 3.289;
        double L = norm(M + 1.916 * sin(M) + 0.020 * sin(2 * M) + 282.634);
        double RA = norm(Math.toDegrees(Math.atan(0.91764 * Math.tan(Math.toRadians(L)))));
        RA += Math.floor(L / 90) * 90 - Math.floor(RA / 90) * 90;
        RA /= 15;
        double sinDec = 0.39782 * sin(L), cosDec = Math.cos(Math.asin(sinDec));
        double cosH = (Math.cos(Math.toRadians(90.833)) - sinDec * sin(c.lat)) / (cosDec * Math.cos(Math.toRadians(c.lat)));
        if (cosH > 1 || cosH < -1) return -1;
        double H = rise ? 360 - Math.toDegrees(Math.acos(cosH)) : Math.toDegrees(Math.acos(cosH));
        H /= 15;
        double T = H + RA - 0.06571 * t - 6.622;
        double UT = ((T - lngHour) % 24 + 24) % 24;
        // The event belongs to the local civil day: start from local midnight in UTC and pick the right day.
        Calendar local = Calendar.getInstance(TimeZone.getTimeZone(c.tz));
        local.clear();
        local.set(y, m - 1, d, 12, 0);
        long noonUtc = local.getTimeInMillis();
        long dayUtc = cal.getTimeInMillis();
        long ev = dayUtc + Math.round(UT * 3_600_000);
        while (ev < noonUtc - 12 * 3_600_000L) ev += 86_400_000L;
        while (ev > noonUtc + 12 * 3_600_000L) ev -= 86_400_000L;
        return ev;
    }

    private static double sin(double deg) { return Math.sin(Math.toRadians(deg)); }
    private static double norm(double deg) { return ((deg % 360) + 360) % 360; }
}
