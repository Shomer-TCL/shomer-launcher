package com.shomer.launcher2;

import android.icu.util.Calendar;
import android.icu.util.HebrewCalendar;
import android.icu.util.TimeZone;

import java.util.Date;

/** Hebrew date (English and Hebrew letters) and the holiday of a day, from ICU's HebrewCalendar. */
final class Hebrew {
    private Hebrew() {}

    private static final String[] EN = {"Tishrei", "Cheshvan", "Kislev", "Tevet", "Shevat", "Adar I", "Adar",
            "Nisan", "Iyar", "Sivan", "Tammuz", "Av", "Elul"};
    private static final String[] HE = {"תשרי", "חשון", "כסלו", "טבת", "שבט", "אדר א׳", "אדר",
            "ניסן", "אייר", "סיון", "תמוז", "אב", "אלול"};

    static final class Day {
        final int day, month, year;
        final boolean leap;
        Day(int d, int m, int y, boolean leap) { day = d; month = m; year = y; this.leap = leap; }
    }

    static Day of(Date when, java.util.TimeZone tz) {
        HebrewCalendar h = new HebrewCalendar(TimeZone.getTimeZone(tz.getID()));
        h.setTime(when);
        int y = h.get(Calendar.YEAR);
        return new Day(h.get(Calendar.DAY_OF_MONTH), h.get(Calendar.MONTH), y, leap(y));
    }

    static boolean leap(int year) {
        return ((7 * year + 1) % 19) < 7;
    }

    static String english(Day d) {
        String m = d.month == HebrewCalendar.ADAR && d.leap ? "Adar II" : EN[d.month];
        return d.day + " " + m + " " + d.year;
    }

    static String hebrew(Day d) {
        String m = d.month == HebrewCalendar.ADAR && d.leap ? "אדר ב׳" : HE[d.month];
        return number(d.day) + " " + m + " " + number(d.year % 1000);
    }

    /** Hebrew numerals with geresh/gershayim (15 = ט״ו, 16 = ט״ז). */
    static String number(int n) {
        StringBuilder s = new StringBuilder();
        int[] v = {400, 300, 200, 100, 90, 80, 70, 60, 50, 40, 30, 20, 10, 9, 8, 7, 6, 5, 4, 3, 2, 1};
        String[] l = {"ת", "ש", "ר", "ק", "צ", "פ", "ע", "ס", "נ", "מ", "ל", "כ", "י", "ט", "ח", "ז", "ו", "ה", "ד", "ג", "ב", "א"};
        while (n >= 400) { s.append("ת"); n -= 400; }
        if (n % 100 == 15) { appendTo(s, n - 15, v, l); s.append("טו"); }
        else if (n % 100 == 16) { appendTo(s, n - 16, v, l); s.append("טז"); }
        else appendTo(s, n, v, l);
        if (s.length() == 1) return s + "׳";
        return s.substring(0, s.length() - 1) + "״" + s.charAt(s.length() - 1);
    }

    private static void appendTo(StringBuilder s, int n, int[] v, String[] l) {
        for (int i = 0; i < v.length && n > 0; i++) while (n >= v[i]) { s.append(l[i]); n -= v[i]; }
    }

    /** The holiday on this Hebrew day, or null. `israel`: one-day festivals. */
    static String holiday(Day d, boolean israel) {
        int m = d.month, n = d.day;
        boolean adar = m == HebrewCalendar.ADAR; // Purim is in Adar (Adar II in a leap year)
        if (m == HebrewCalendar.TISHRI) {
            if (n == 1 || n == 2) return "Rosh Hashanah";
            if (n == 10) return "Yom Kippur";
            if (n >= 15 && n <= 20) return n == 15 || (!israel && n == 16) ? "Sukkot" : "Chol Hamoed Sukkot";
            if (n == 21) return "Hoshana Rabbah";
            if (n == 22) return israel ? "Shemini Atzeret · Simchat Torah" : "Shemini Atzeret";
            if (n == 23 && !israel) return "Simchat Torah";
        }
        if (m == HebrewCalendar.KISLEV && n >= 25) return "Chanukah · day " + (n - 24);
        if (m == HebrewCalendar.TEVET && n <= 3) return null; // filled in by chanukahDay()
        if (m == HebrewCalendar.TEVET && n == 10) return "Asara B'Tevet";
        if (m == HebrewCalendar.SHEVAT && n == 15) return "Tu BiShvat";
        if (adar && n == 13) return "Ta'anit Esther";
        if (adar && n == 14) return "Purim";
        if (adar && n == 15) return "Shushan Purim";
        if (m == HebrewCalendar.NISAN) {
            if (n == 14) return "Erev Pesach";
            if (n == 15 || n == 21 || (!israel && (n == 16 || n == 22))) return "Pesach";
            if (n > 15 && n < 21) return "Chol Hamoed Pesach";
        }
        if (m == HebrewCalendar.IYAR && n == 18) return "Lag BaOmer";
        if (m == HebrewCalendar.SIVAN && (n == 6 || (!israel && n == 7))) return "Shavuot";
        if (m == HebrewCalendar.TAMUZ && n == 17) return "Shiva Asar B'Tammuz";
        if (m == HebrewCalendar.AV && n == 9) return "Tisha B'Av";
        return null;
    }

    /** Holiday name for a civil date, Chanukah days into Tevet included. */
    static String holidayOn(Date when, java.util.TimeZone tz, boolean israel) {
        Day d = of(when, tz);
        String h = holiday(d, israel);
        if (h != null) return h;
        if (d.month == HebrewCalendar.TEVET && d.day <= 3) {
            // Chanukah's last days: count back to 25 Kislev.
            for (int back = 1; back <= 8; back++) {
                Day p = of(new Date(when.getTime() - back * 86_400_000L), tz);
                if (p.month == HebrewCalendar.KISLEV && p.day == 25) {
                    return back + 1 <= 8 ? "Chanukah · day " + (back + 1) : null;
                }
            }
        }
        return null;
    }

    /** "Erev X" when tomorrow is a holiday's first day and today is not that holiday. */
    static String erev(Date when, java.util.TimeZone tz, boolean israel) {
        String today = holidayOn(when, tz, israel);
        String tomorrow = holidayOn(new Date(when.getTime() + 86_400_000L), tz, israel);
        if (tomorrow == null) return null;
        String base = tomorrow.startsWith("Chanukah") ? "Chanukah" : tomorrow;
        if (today != null && today.startsWith(base)) return null;
        if (base.startsWith("Chol") || base.startsWith("Erev") || base.startsWith("Ta'anit") || base.startsWith("Shiva")
                || base.startsWith("Asara") || base.startsWith("Tisha") || base.startsWith("Tu ") || base.startsWith("Lag")
                || base.startsWith("Shushan") || base.startsWith("Hoshana")) return null;
        return "Erev " + base;
    }
}
