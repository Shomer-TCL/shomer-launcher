package com.shomer.calendar;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * CI only: Shomer Calendar's zmanim provider as the launcher reads it (the same URIs and columns), with fixed rows
 * around the moment asked: one an hour ago, one in two hours, one in three. The place is "CI Test City".
 */
public final class ZmanimProvider extends ContentProvider {
    static final String PLACE = "CI Test City, Long Location (Boro Park)";

    @Override
    public boolean onCreate() { return true; }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        List<String> seg = uri.getPathSegments();
        if (seg.size() == 1 && seg.get(0).equals("place")) {
            MatrixCursor c = new MatrixCursor(new String[]{"place_name", "place_set", "lat", "lon", "tz", "elevation", "source", "names_he"});
            c.addRow(new Object[]{mock() ? "Brooklyn, NY (Boro Park)" : PLACE, 1, 40.6331, -73.9967, java.util.TimeZone.getDefault().getID(), 0.0, 0, hebrew() ? 1 : 0});
            return c;
        }
        String date;
        if (seg.size() == 1 && seg.get(0).equals("today")) date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        else if (seg.size() == 2 && seg.get(0).equals("date")) date = seg.get(1);
        else throw new IllegalArgumentException("Unknown zmanim URI: " + uri);
        MatrixCursor c = new MatrixCursor(new String[]{"key", "label", "time_millis", "time_text", "late", "grp", "date", "place_name"});
        long now = System.currentTimeMillis();
        row(c, "sunrise", hebrew() ? "הנץ החמה" : "CI Early zman", now - 3_600_000L, date);
        if (mock()) c.addRow(new Object[]{"mincha2", "מנחה קטנה: מג״א 72׳", now + 105 * 60_000L, "3:24:10 אחה״צ", 0, 0, date, "Brooklyn, NY (Boro Park)"});
        else row(c, "candles", hebrew() ? "הדלקת נרות לפני כניסת שבת" : "CI Next zman with a longer name", now + 2 * 3_600_000L, date);
        row(c, "tzeis72", hebrew() ? "צאת 72 דקות" : "CI Late zman", now + 3 * 3_600_000L, date);
        return c;
    }

    /** The e2e script switches the zman names' language with `settings put global ci_names_he 1`. */
    private boolean hebrew() {
        return android.provider.Settings.Global.getInt(getContext().getContentResolver(), "ci_names_he", 0) != 0;
    }

    private boolean mock() {
        return android.provider.Settings.Global.getInt(getContext().getContentResolver(), "ci_names_he", 0) == 2;
    }

    private static void row(MatrixCursor c, String key, String label, long at, String date) {
        String text = new SimpleDateFormat("h:mm a", Locale.US).format(new Date(at));
        c.addRow(new Object[]{key, label, at, text, 0, 0, date, PLACE});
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
