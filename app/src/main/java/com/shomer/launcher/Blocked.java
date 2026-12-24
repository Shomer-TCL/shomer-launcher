package com.shomer.launcher;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * The apps the Store's parental controls keep off the phone. Android itself hides them; this matters while
 * one that is allowed only in the car is let out for the car's screen: it must not turn up here meanwhile,
 * nor its notifications. A Store without parental controls (0.1.3 and older) answers nothing: no such apps.
 */
final class Blocked {
    private Blocked() {}

    private static final Uri STORE = Uri.parse("content://com.shomer.store.parental");
    private static volatile Set<String> packages = Collections.emptySet();

    static boolean has(String pkg) { return packages.contains(pkg); }

    /** Asks the Store again. Not on the main thread: the Store may have to start. True if the list changed. */
    static boolean refresh(Context c) {
        Bundle b;
        try {
            b = c.getContentResolver().call(STORE, "list", null, null);
        } catch (IllegalArgumentException e) {
            b = null;
        } catch (RuntimeException e) {
            android.util.Log.w("ShomerLauncher", "Could not read parental controls", e);
            return false; // keep what was known
        }
        return set(b);
    }

    static boolean set(Bundle b) {
        Set<String> now = new HashSet<>();
        if (b != null && b.getBoolean("on")) {
            add(now, b.getStringArrayList("blocked"));
            add(now, b.getStringArrayList("car"));
        }
        if (now.equals(packages)) return false;
        packages = Collections.unmodifiableSet(now);
        return true;
    }

    private static void add(Set<String> to, Collection<String> from) {
        if (from != null) to.addAll(from);
    }
}
