package com.shomer.launcher;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

import org.robolectric.shadows.ShadowContentResolver;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Stands in for Shomer Calendar's zmanim provider (content://com.shomer.calendar.zmanim) in tests: the same URIs and
 * columns. Zmanim are given as clock times; each day asked for gets them on that day, in the phone's zone.
 */
public final class FakeCalendarZmanim extends ContentProvider {
    static boolean placeSet;
    static String place;
    /** The names_he column: 1 Hebrew, 0 English, null a Calendar before 0.1.3 (no such column). */
    static Integer namesHe;
    /** key, label, "H:mm" (24h). */
    static List<String[]> zmanim;
    /** Thrown by every query when set (e.g. a SecurityException: no permission). */
    static RuntimeException fail;
    static final List<String> asked = new ArrayList<>();

    /** The Calendar of the mockup's moment: Brooklyn, four zmanim on (Friday: candle lighting among them). */
    static void install() {
        placeSet = true;
        place = "Brooklyn (Boro Park)";
        namesHe = 0;
        zmanim = new ArrayList<>();
        zmanim.add(new String[]{"sunrise", "Sunrise (Netz)", "7:04"});
        zmanim.add(new String[]{"candles", "Candle lighting", "16:12"});
        zmanim.add(new String[]{"sunset", "Sunset (Shkiah)", "16:30"});
        zmanim.add(new String[]{"tzeis72", "Nightfall 72 min", "17:42"});
        fail = null;
        asked.clear();
        ShadowContentResolver.registerProviderInternal(CalendarZmanim.AUTHORITY, new FakeCalendarZmanim());
    }

    /** The Calendar's Zmanim settings switched to Hebrew names. */
    static void hebrewNames() {
        namesHe = 1;
        String[] he = {"הנץ החמה", "הדלקת נרות", "שקיעה", "צאת 72 דקות"};
        for (int i = 0; i < he.length; i++) zmanim.get(i)[1] = he[i];
    }

    @Override
    public boolean onCreate() { return true; }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        asked.add(uri.getPath());
        if (fail != null) throw fail;
        List<String> seg = uri.getPathSegments();
        if (seg.size() == 1 && seg.get(0).equals("place")) {
            List<String> cols = new ArrayList<>(List.of("place_name", "place_set", "lat", "lon", "tz", "elevation", "source"));
            List<Object> row = new ArrayList<>(List.of(place, placeSet ? 1 : 0, 40.6331, -73.9967, "America/New_York", 0.0, 0));
            if (namesHe != null) { cols.add("names_he"); row.add(namesHe); }
            MatrixCursor c = new MatrixCursor(cols.toArray(new String[0]));
            c.addRow(row);
            return c;
        }
        if (seg.size() == 2 && seg.get(0).equals("date")) {
            String[] ymd = seg.get(1).split("-");
            MatrixCursor c = new MatrixCursor(new String[]{"key", "label", "time_millis", "time_text", "late", "grp", "date", "place_name"});
            for (String[] z : zmanim) {
                String[] hm = z[2].split(":");
                Calendar cal = Calendar.getInstance();
                cal.clear();
                cal.set(Integer.parseInt(ymd[0]), Integer.parseInt(ymd[1]) - 1, Integer.parseInt(ymd[2]),
                        Integer.parseInt(hm[0]), Integer.parseInt(hm[1]));
                SimpleDateFormat f = new SimpleDateFormat("h:mm a", Locale.US);
                c.addRow(new Object[]{z[0], z[1], cal.getTimeInMillis(), z.length > 3 ? z[3] : f.format(cal.getTime()), 0, 0, seg.get(1), place});
            }
            return c;
        }
        throw new IllegalArgumentException("Unknown zmanim URI: " + uri);
    }

    @Override
    public String getType(Uri uri) { return null; }

    @Override
    public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }

    @Override
    public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
