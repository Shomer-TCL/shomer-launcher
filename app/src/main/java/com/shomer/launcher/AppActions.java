package com.shomer.launcher;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.UserManager;
import android.provider.Settings;
import java.util.Set;

/** A conservative copy of Settings Protect's visibility checks. Settings rechecks every action. */
final class AppActions {
    static final String EXTRA_ACTION = "com.shomer.settings.extra.APP_ACTION";
    static final String DISABLE = "disable", UNINSTALL = "uninstall";
    private static final String[] KEEP = {"org.shomer.", "com.xp3.", "android", "com.android.",
            "com.google.android.", "com.tcl.", "com.jrdcom.", "com.qualcomm.", "org.codeaurora.",
            "com.mdm.", "com.kosher.", "com.netspark.", "com.techloq.", "com.koshercell.", "com.jtechforums."};
    private static final Set<String> CORE = Set.of("com.shomer.store", "com.shomer.settings", "com.shomer.aare",
            "com.shomer.phone", "com.shomer.messages", "com.shomer.contacts", "com.shomer.launcher",
            "com.shomer.keyboard", "com.shomer.camera", "com.shomer.clock", "com.shomer.romsetup");

    static Intent details(String pkg, String action) {
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null))
                .setPackage(AppRules.SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (DISABLE.equals(action) || UNINSTALL.equals(action)) i.putExtra(EXTRA_ACTION, action);
        return i;
    }

    static boolean namedProtected(String pkg) {
        if (pkg == null || pkg.isEmpty() || CORE.contains(pkg)) return true;
        for (String name : KEEP) if (name.endsWith(".") ? pkg.startsWith(name) : pkg.equals(name)) return true;
        return false;
    }

    static boolean flagsAllow(String pkg, int flags, boolean enabled, boolean uninstall) {
        if (!enabled || namedProtected(pkg) || (flags & ApplicationInfo.FLAG_PERSISTENT) != 0) return false;
        boolean system = (flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
        return !system || !uninstall && pkg.startsWith("com.shomer.");
    }

    static boolean available(Context c, String pkg, String action) {
        try {
            PackageManager pm = c.getPackageManager();
            pm.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS);
            if (details(pkg, action).resolveActivity(pm) == null) return false;
            if (action == null) return true;
            if (!DISABLE.equals(action) && !UNINSTALL.equals(action)) return false;
            // Older Settings builds can display App info but do not implement confirmation shortcuts.
            if (pm.getPackageInfo(AppRules.SETTINGS, 0).getLongVersionCode() < 15) return false;
            PackageInfo p = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS | PackageManager.GET_SERVICES
                    | PackageManager.MATCH_DISABLED_COMPONENTS);
            boolean uninstall = UNINSTALL.equals(action);
            ApplicationInfo app = p.applicationInfo;
            if (app == null || pkg.equals(c.getPackageName()) || !flagsAllow(pkg, app.flags, app.enabled, uninstall))
                return false;
            UserManager u = c.getSystemService(UserManager.class);
            if (u == null || u.hasUserRestriction(UserManager.DISALLOW_APPS_CONTROL)
                    || uninstall && u.hasUserRestriction(UserManager.DISALLOW_UNINSTALL_APPS)) return false;
            DevicePolicyManager d = c.getSystemService(DevicePolicyManager.class);
            if (d == null || d.isDeviceOwnerApp(pkg) || d.isProfileOwnerApp(pkg)
                    || d.isUninstallBlocked(null,pkg)) return false;
            if (d.getActiveAdmins() != null)
                for (android.content.ComponentName admin : d.getActiveAdmins())
                    if (pkg.equals(admin.getPackageName())) return false;
            if (!pm.queryBroadcastReceivers(new Intent(DeviceAdminReceiver.ACTION_DEVICE_ADMIN_ENABLED).setPackage(pkg),
                    PackageManager.MATCH_DISABLED_COMPONENTS).isEmpty()) return false;
            ResolveInfo home = pm.resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                    PackageManager.MATCH_DEFAULT_ONLY);
            if (home != null && home.activityInfo != null && pkg.equals(home.activityInfo.packageName)) return false;
            if (p.services != null) for (ServiceInfo service : p.services)
                if ("android.permission.BIND_VPN_SERVICE".equals(service.permission)
                        || "android.permission.BIND_ACCESSIBILITY_SERVICE".equals(service.permission)
                        || "android.permission.BIND_DEVICE_ADMIN".equals(service.permission)) return false;
            if (p.requestedPermissions != null) for (String perm : p.requestedPermissions)
                if ("android.permission.REQUEST_INSTALL_PACKAGES".equals(perm)
                        || "android.permission.INSTALL_PACKAGES".equals(perm)) return false;
            return true;
        } catch (RuntimeException | PackageManager.NameNotFoundException unavailable) { return false; }
    }

    static void open(HomeActivity home, App a, String action) {
        if (!home.model.apps.containsKey(a.key) || !Launch.permitted(home, a.pkg)
                || !Launch.permitted(home,AppRules.SETTINGS) || !available(home,a.pkg,action)) {
            Launch.toast(home,"App action is no longer available"); return;
        }
        try { home.startActivity(details(a.pkg,action)); }
        catch (RuntimeException e) { Launch.toast(home,"Shomer Settings isn’t available"); }
    }
}
