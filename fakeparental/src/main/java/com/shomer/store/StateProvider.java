package com.shomer.store;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/** CI fixture only, not Store implementation. */
public final class StateProvider extends ContentProvider {
    static final Uri URI = Uri.parse("content://com.shomer.store.parental/state");
    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        if (!URI.equals(uri)) throw new IllegalArgumentException();
        SharedPreferences p = getContext().getSharedPreferences("fixture", 0);
        if ("error".equals(p.getString("mode", ""))) throw new IllegalStateException("Fixture read error");
        MatrixCursor row = new MatrixCursor(new String[]{"enabled", "blocked_packages", "revision"});
        row.addRow(new Object[]{p.getBoolean("on", false) ? 1 : 0,
                p.getString("blocked", "[]"), p.getLong("revision", 0)});
        return row;
    }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
