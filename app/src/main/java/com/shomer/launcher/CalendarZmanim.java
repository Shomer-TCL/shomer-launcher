package com.shomer.launcher;

import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The zmanim the Calendar app shows (its place, the zmanim it has turned on, their names and its time format), read
 * from its provider content://com.shomer.calendar.zmanim. The launcher keeps no zmanim settings of its own.
 * Reading needs com.shomer.calendar.permission.READ_ZMANIM, a signature permission: both apps carry the same key.
 */
final class CalendarZmanim {
    static final String PKG = AppRules.CALENDAR;
    static final String AUTHORITY = "com.shomer.calendar.zmanim";
    static final String PERMISSION = "com.shomer.calendar.permission.READ_ZMANIM";
    /** Opens the Calendar's zmanim screen; extra "date" = the day (epoch day, long). */
    static final String ACTION_ZMANIM = "com.shomer.calendar.action.ZMANIM";
    static final String EXTRA_DATE = "date";
    static final Uri BASE = Uri.parse("content://" + AUTHORITY);

    static final int OK = 0, NO_APP = 1, OLD_APP = 2, NO_ACCESS = 3, NO_PLACE = 4, NONE_CHOSEN = 5;

    /** One zman as the Calendar lists it. */
    static final class Zman {
        final String key, label, text;
        final long at;

        Zman(String key, String label, long at, String text) {
            this.key = key; this.label = label; this.at = at; this.text = text;
        }
    }

    final int status;
    final String place, date;
    final List<Zman> list;
    /** The Calendar's zman names are in Hebrew letters (its Zmanim settings), so the whole card is too. */
    final boolean hebrew;

    private CalendarZmanim(int status, String place, String date, List<Zman> list, boolean hebrew) {
        this.status = status; this.place = place; this.date = date; this.list = list; this.hebrew = hebrew;
    }

    private static CalendarZmanim fail(int status, String date) {
        return new CalendarZmanim(status, "", date, Collections.<Zman>emptyList(), false);
    }

    /** The one line the card shows when it has no zmanim; null when it has them. */
    String message() {
        switch (status) {
            case OK: return null;
            case NO_APP: return "Calendar app is not installed";
            case OLD_APP: return "Update Calendar to show zmanim";
            case NO_ACCESS: return "Can't read zmanim from Calendar";
            case NO_PLACE: return hebrew ? "קלייב א שטאט אין קאלענדאר, זמנים" : "Set a location in Calendar > Zmanim";
            default: return hebrew ? "קיין זמנים אויסגעקליבן אין קאלענדאר" : "No zmanim chosen in Calendar";
        }
    }

    /** The Calendar's zmanim for the civil day [date] ("2026-12-04"). Never throws. */
    static CalendarZmanim read(Context c, String date) {
        try {
            String place;
            int names; // 1 Hebrew, 0 English, -1 a Calendar before 0.1.3, which does not say
            try (Cursor p = c.getContentResolver().query(BASE.buildUpon().appendPath("place").build(), null, null, null, null)) {
                if (p == null) return fail(installed(c) ? OLD_APP : NO_APP, date);
                if (!p.moveToFirst()) return fail(OLD_APP, date);
                if (p.getInt(p.getColumnIndexOrThrow("place_set")) == 0) {
                    return new CalendarZmanim(NO_PLACE, "", date, Collections.<Zman>emptyList(), names(p) == 1);
                }
                names = names(p);
                place = p.getString(p.getColumnIndexOrThrow("place_name"));
            }
            List<Zman> out = new ArrayList<>();
            try (Cursor z = c.getContentResolver().query(BASE.buildUpon().appendPath("date").appendPath(date).build(),
                    null, null, null, null)) {
                if (z == null) return fail(OLD_APP, date);
                int key = z.getColumnIndexOrThrow("key"), label = z.getColumnIndexOrThrow("label"),
                        at = z.getColumnIndexOrThrow("time_millis"), text = z.getColumnIndexOrThrow("time_text");
                while (z.moveToNext()) out.add(new Zman(z.getString(key), z.getString(label), z.getLong(at), z.getString(text)));
            }
            boolean hebrew = names >= 0 ? names == 1 : !out.isEmpty() && hebrewLetters(out.get(0).label);
            return new CalendarZmanim(out.isEmpty() ? NONE_CHOSEN : OK, place == null ? "" : place, date, out, hebrew);
        } catch (SecurityException e) {
            return fail(NO_ACCESS, date);
        } catch (RuntimeException e) {
            // An older or different calendar (missing columns, bad rows): say so rather than crash Home.
            return fail(OLD_APP, date);
        }
    }

    private static int names(Cursor place) {
        int i = place.getColumnIndex("names_he");
        return i < 0 ? -1 : place.getInt(i);
    }

    static boolean hebrewLetters(String s) {
        for (int i = 0; s != null && i < s.length(); i++) {
            if (s.charAt(i) >= '\u05D0' && s.charAt(i) <= '\u05F2') return true;
        }
        return false;
    }

    private static boolean installed(Context c) {
        try {
            c.getPackageManager().getApplicationInfo(PKG, 0);
            return true;
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return false;
        }
    }

    /** The zman after [now] (by time), or -1 if all have passed. */
    int next(long now) {
        int best = -1;
        for (int i = 0; i < list.size(); i++) {
            long t = list.get(i).at;
            if (t > now && (best < 0 || t < list.get(best).at)) best = i;
        }
        return best;
    }
}
