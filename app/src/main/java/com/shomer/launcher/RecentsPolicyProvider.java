package com.shomer.launcher;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import java.util.HashSet;
import java.util.Set;

/** Read-only decision for the built-in, system-signed task switcher. No task data is retained. */
public final class RecentsPolicyProvider extends ContentProvider {
    static final String SYSTEM_UI = "com.android.systemui";
    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String sort) { throw new UnsupportedOperationException(); }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String s, String[] a) { throw new UnsupportedOperationException(); }

    @Override public Bundle call(String method, String arg, Bundle in) {
        Context c = getContext();
        if (c == null) throw new SecurityException();
        c.enforceCallingPermission("android.permission.STATUS_BAR_SERVICE", "Recent apps");
        PackageManager pm = c.getPackageManager();
        try {
            if (!SYSTEM_UI.equals(getCallingPackage()) || Binder.getCallingUid() != pm.getPackageUid(SYSTEM_UI, 0)
                    || pm.checkSignatures(c.getPackageName(), SYSTEM_UI) != PackageManager.SIGNATURE_MATCH)
                throw new SecurityException("Untrusted Recents caller");
        } catch (PackageManager.NameNotFoundException e) { throw new SecurityException("Untrusted Recents caller"); }
        Bundle result = new Bundle();
        if (!"allowed".equals(method) || arg != null || in == null) return result;
        long identity = Binder.clearCallingIdentity();
        try {
            String[] packages = in.getStringArray("packages");
            if (packages == null || packages.length < 1 || packages.length > 3) return result;
            ParentalState.Read policy = ParentalState.read(c);
            Set<String> browsers = new HashSet<>();
            Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com")).addCategory(Intent.CATEGORY_BROWSABLE);
            for (ResolveInfo r : pm.queryIntentActivities(web, PackageManager.MATCH_ALL))
                if (r.filter == null || r.filter.countDataAuthorities() == 0) browsers.add(r.activityInfo.packageName);
            Set<String> launchable = new HashSet<>();
            Intent launch = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            for (ResolveInfo r : pm.queryIntentActivities(launch, 0))
                if (r.activityInfo.enabled && r.activityInfo.applicationInfo.enabled) launchable.add(r.activityInfo.packageName);
            result.putBoolean("allowed", allowed(packages, policy, browsers, launchable));
        } catch (RuntimeException ignored) {
            // Refused, missing, malformed or unavailable state never opens a task.
        } finally { Binder.restoreCallingIdentity(identity); }
        return result;
    }

    static boolean allowed(String[] packages, ParentalState.Read policy, Set<String> browsers, Set<String> launchable) {
        if (policy == null || policy.status != ParentalState.Status.READY || packages == null ||
                packages.length < 1 || packages.length > 3) return false;
        for (String pkg : packages) {
            if (!AppRules.allowed(pkg, browsers.contains(pkg)) || !launchable.contains(pkg)
                    || policy.blocked.contains(pkg) || SYSTEM_UI.equals(pkg) || "com.tcl.android.launcher".equals(pkg)) return false;
        }
        return true;
    }
}
