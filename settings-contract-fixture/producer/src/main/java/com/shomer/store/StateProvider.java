package com.shomer.store;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

public final class StateProvider extends ContentProvider {
    static final Uri URI = Uri.parse("content://com.shomer.store.parental/state");
    static final String RESTRICTED = "[\"com.example.one\",\"com.example.two\"]";
    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        if (!URI.equals(uri)) throw new IllegalArgumentException("Unexpected fixture URI");
        SharedPreferences p = getContext().getSharedPreferences("fixture", 0);
        String mode = p.getString("mode", "default");
        if ("error".equals(mode)) throw new IllegalStateException("Fixture read failure");
        if ("null".equals(mode)) return null;
        MatrixCursor row = new MatrixCursor(new String[]{"enabled", "blocked_packages", "revision"});
        long rev = p.getLong("revision", 0L);
        Object enabled = "default".equals(mode) || "off".equals(mode) ? 0 : 1;
        String blocked = "default".equals(mode) ? "[]" : RESTRICTED;
        if ("malformed".equals(mode)) blocked = "not-json";
        if ("duplicate".equals(mode)) blocked = "[\"com.example.one\",\"com.example.one\"]";
        if ("wrongtype".equals(mode)) enabled = "1";
        if ("stale".equals(mode)) rev = 0;
        if ("same-revision-conflict".equals(mode)) { rev = 1; blocked = "[]"; }
        row.addRow(new Object[]{enabled, blocked, rev});
        if ("multiple".equals(mode)) row.addRow(new Object[]{enabled, blocked, rev});
        return row;
    }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
