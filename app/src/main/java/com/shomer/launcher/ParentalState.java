package com.shomer.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** The ordinary Store's read-only parental state. Failure never means controls are off. */
final class ParentalState {
    static final String AUTHORITY = "com.shomer.store.parental";
    static final String PERMISSION = "com.shomer.store.permission.READ_PARENTAL_STATE";
    static final Uri URI = Uri.parse("content://" + AUTHORITY + "/state");
    static final String[] COLUMNS = {"enabled", "blocked_packages", "revision"};
    static final int FIRST_PROVIDER_VERSION = 5;

    enum Status { LEGACY, READY, UNAVAILABLE }

    static final class Read {
        final Status status;
        final boolean enabled;
        final Set<String> blocked;
        final long revision;
        final boolean seenProducer;
        Read(Status status, boolean enabled, Set<String> blocked, long revision, boolean seenProducer) {
            this.status = status;
            this.enabled = enabled;
            this.blocked = Collections.unmodifiableSet(new HashSet<>(blocked));
            this.revision = revision;
            this.seenProducer = seenProducer;
        }
    }

    static Read unavailable() { return new Read(Status.UNAVAILABLE, false, Collections.emptySet(), -1, false); }
    static Read modernUnavailable() { return new Read(Status.UNAVAILABLE, false, Collections.emptySet(), -1, true); }
    static Read legacy() { return new Read(Status.LEGACY, false, Collections.emptySet(), -1, false); }

    private final SharedPreferences cache;
    private Read current = unavailable();
    private boolean knownProducer;
    private Set<String> lastBlocked = Collections.emptySet();
    private boolean hasKnown;
    private long lastRevision = -1;

    ParentalState(Context c) {
        cache = c.getSharedPreferences("ordinary_parental_state", Context.MODE_PRIVATE);
        try {
            knownProducer = cache.getBoolean("known_producer", false);
            if (cache.contains("blocked") && cache.contains("revision")) {
                long cachedRevision = cache.getLong("revision", -1);
                if (cachedRevision < 0) throw new JSONException("Invalid cached revision");
                lastBlocked = packages(cache.getString("blocked", ""));
                lastRevision = cachedRevision;
                hasKnown = true;
                knownProducer = true;
            }
        } catch (RuntimeException | JSONException e) {
            // Retain the producer marker, but a malformed cache is not proof of disabled controls.
            knownProducer = true;
        }
        Read availability = availability(c);
        if (availability.status == Status.LEGACY && !knownProducer) current = availability;
        else if (availability.seenProducer && !knownProducer) {
            knownProducer = true;
            cache.edit().putBoolean("known_producer", true).commit();
        }
    }

    /** Metadata-only check: no provider or IPC query on the startup UI thread. */
    static Read availability(Context c) {
        try {
            PackageManager pm = c.getPackageManager();
            ProviderInfo provider = pm.resolveContentProvider(AUTHORITY, PackageManager.MATCH_DISABLED_COMPONENTS);
            if (provider != null) return modernUnavailable(); // declared, not yet queried
            PackageInfo info;
            try { info = pm.getPackageInfo(AppRules.STORE, PackageManager.GET_PROVIDERS | PackageManager.MATCH_DISABLED_COMPONENTS); }
            catch (PackageManager.NameNotFoundException e) { return legacy(); }
            if (info.providers != null) for (ProviderInfo declared : info.providers) {
                if (declared.authority != null && java.util.Arrays.asList(declared.authority.split(";")).contains(AUTHORITY))
                    return modernUnavailable(); // disabled/unresolved declared provider
            }
            return info.getLongVersionCode() < FIRST_PROVIDER_VERSION ? legacy() : modernUnavailable();
        } catch (RuntimeException e) { return unavailable(); }
    }

    /** Called on the Model's worker. Verify exact owner package and same signing identity. */
    static Read read(Context c) {
        boolean seen = false;
        try {
            PackageManager pm = c.getPackageManager();
            ProviderInfo provider = pm.resolveContentProvider(AUTHORITY, 0);
            if (provider == null) return availability(c);
            seen = true;
            if (!AppRules.STORE.equals(provider.packageName)
                    || !provider.exported || !provider.enabled
                    || !PERMISSION.equals(provider.readPermission)
                    || pm.checkSignatures(c.getPackageName(), provider.packageName) != PackageManager.SIGNATURE_MATCH)
                return modernUnavailable();
            try (Cursor cursor = c.getContentResolver().query(URI, COLUMNS, null, null, null)) {
                Read read = decode(cursor);
                return read.status == Status.READY ? read : modernUnavailable();
            }
        } catch (RuntimeException | JSONException e) { return seen ? modernUnavailable() : unavailable(); }
    }

    static Read decode(Cursor cursor) throws JSONException {
        if (cursor == null || cursor.getCount() != 1 || !cursor.moveToFirst()) return unavailable();
        int e = cursor.getColumnIndex("enabled"), b = cursor.getColumnIndex("blocked_packages"),
                r = cursor.getColumnIndex("revision");
        if (e < 0 || b < 0 || r < 0 || cursor.getType(e) != Cursor.FIELD_TYPE_INTEGER
                || cursor.getType(b) != Cursor.FIELD_TYPE_STRING || cursor.getType(r) != Cursor.FIELD_TYPE_INTEGER)
            return unavailable();
        long enabled = cursor.getLong(e), revision = cursor.getLong(r);
        if ((enabled != 0 && enabled != 1) || revision < 0) return unavailable();
        Set<String> list = packages(cursor.getString(b));
        return new Read(Status.READY, enabled == 1, enabled == 1 ? list : Collections.emptySet(), revision, true);
    }

    private static Set<String> packages(String json) throws JSONException {
        if (json == null || json.length() > 512_000) throw new JSONException("Invalid blocked package array size");
        JSONArray list = new JSONArray(json);
        if (list.length() > 10_000) throw new JSONException("Too many blocked package IDs");
        Set<String> result = new HashSet<>();
        for (int i = 0; i < list.length(); i++) {
            Object value = list.get(i);
            if (!(value instanceof String) || !((String) value).matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))
                throw new JSONException("Invalid package ID");
            String pkg = (String) value;
            if (!essential(pkg)) result.add(pkg);
        }
        return Collections.unmodifiableSet(result);
    }

    static boolean essential(String pkg) {
        return BuildInfo.SELF.equals(pkg) || AppRules.STORE.equals(pkg) || AppRules.SETTINGS.equals(pkg)
                || AppRules.PHONE.equals(pkg) || AppRules.MESSAGES.equals(pkg);
    }

    /** Main-thread publication; explicit successful off clears the block set. */
    boolean accept(Read read) {
        Status before = current.status;
        Set<String> old = lastBlocked;
        if (read.status == Status.READY) {
            knownProducer = true;
            hasKnown = true;
            lastBlocked = read.blocked;
            // Cache the last successful policy atomically, independently of launcher arrangement reset.
            if (lastRevision != read.revision || !old.equals(lastBlocked)) {
                if (cache.edit().putBoolean("known_producer", true)
                        .putString("blocked", new JSONArray(lastBlocked).toString())
                        .putLong("revision", read.revision).commit()) lastRevision = read.revision;
                else android.util.Log.w("ShomerLauncher", "Could not retain parental state cache");
            }
            current = read;
        } else if (read.status == Status.LEGACY && !knownProducer) {
            current = read;
        } else {
            if (!knownProducer && read.seenProducer) {
                // A modern/unavailable producer must not subsequently be mistaken for an old absent one.
                knownProducer = true;
                cache.edit().putBoolean("known_producer", true).commit();
            }
            current = unavailable();
        }
        return before != current.status || !old.equals(lastBlocked);
    }

    boolean blocked(String pkg) { return pkg != null && !essential(pkg) && lastBlocked.contains(pkg); }
    boolean unavailableState() { return current.status == Status.UNAVAILABLE; }
    boolean knownState() { return hasKnown; }
}
