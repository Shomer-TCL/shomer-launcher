package com.shomer.launcher;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The installed, allowed apps and where they sit. Reloads whenever a package is added, removed, enabled or
 * disabled (the agent switches apps off by disabling them: they vanish at once), and on every resume.
 */
final class Model {
    interface Listener { void changed(); }

    private final Context c;
    final Prefs prefs;
    final Arrange arrange = new Arrange();
    final Map<String, App> apps = new LinkedHashMap<>();
    private final List<Listener> listeners = new ArrayList<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean started;
    private final Runnable refreshPackages = () -> {
        if (started) refresh();
    };
    private final Runnable refreshAlerts = () -> {
        if (started) alertsChanged();
    };
    private final Runnable notificationChanges = () -> main.post(refreshAlerts);

    Model(Context c, Prefs prefs) {
        this.c = c;
        this.prefs = prefs;
        prefs.load(arrange);
        load();
    }

    void listen(Listener l) { if (!listeners.contains(l)) listeners.add(l); }

    /** Screens that show notifications (Alerts); told on the main thread whenever the list changes. */
    private final List<Runnable> alertWatchers = new ArrayList<>();
    void watchAlerts(Runnable r) { if (!alertWatchers.contains(r)) alertWatchers.add(r); }
    void unwatchAlerts(Runnable r) { alertWatchers.remove(r); }

    private void alertsChanged() {
        badges();
        for (Runnable r : new ArrayList<>(alertWatchers)) r.run();
    }
    void unlisten(Listener l) { listeners.remove(l); }

    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (started) refresh();
        }
    };

    private final LauncherApps.Callback launcherCb = new LauncherApps.Callback() {
        @Override public void onPackageRemoved(String p, UserHandle u) { post(); }
        @Override public void onPackageAdded(String p, UserHandle u) { post(); }
        @Override public void onPackageChanged(String p, UserHandle u) { post(); }
        @Override public void onPackagesAvailable(String[] p, UserHandle u, boolean r) { post(); }
        @Override public void onPackagesUnavailable(String[] p, UserHandle u, boolean r) { post(); }
        @Override public void onPackagesSuspended(String[] p, UserHandle u) { post(); }
        @Override public void onPackagesUnsuspended(String[] p, UserHandle u) { post(); }
    };

    private void post() {
        if (started) main.post(refreshPackages);
    }

    void start() {
        if (started) return;
        started = true;
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addAction(Intent.ACTION_PACKAGE_REPLACED);
        f.addDataScheme("package");
        c.registerReceiver(packages, f);
        LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        if (la != null) try { la.registerCallback(launcherCb, main); } catch (RuntimeException ignored) {}
        NotifListener.onChange = notificationChanges;
        NotifListener.rebind(c);
    }

    void stop() {
        if (!started) return;
        started = false;
        main.removeCallbacksAndMessages(null);
        try { c.unregisterReceiver(packages); } catch (IllegalArgumentException ignored) {}
        LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        if (la != null) try { la.unregisterCallback(launcherCb); } catch (RuntimeException ignored) {}
        if (NotifListener.onChange == notificationChanges) NotifListener.onChange = null;
    }

    void refresh() {
        load();
        notifyChanged();
    }

    void notifyChanged() {
        for (Listener l : new ArrayList<>(listeners)) l.changed();
    }

    private Set<String> browsers(PackageManager pm) {
        Set<String> s = new HashSet<>();
        Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com")).addCategory(Intent.CATEGORY_BROWSABLE);
        for (ResolveInfo r : pm.queryIntentActivities(web, PackageManager.MATCH_ALL)) {
            // Only real browsers: ones that take any web address, not apps that open their own links.
            if (r.filter == null || r.filter.countDataAuthorities() == 0) s.add(r.activityInfo.packageName);
        }
        return s;
    }

    private void load() {
        PackageManager pm = c.getPackageManager();
        Set<String> browsers = browsers(pm);
        Map<String, String> names = prefs.names();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Map<String, App> found = new LinkedHashMap<>();
        for (ResolveInfo r : pm.queryIntentActivities(q, 0)) {
            String pkg = r.activityInfo.packageName;
            if (!AppRules.allowed(pkg, browsers.contains(pkg))) continue;
            if (!r.activityInfo.enabled || !r.activityInfo.applicationInfo.enabled) continue;
            ComponentName cn = new ComponentName(pkg, r.activityInfo.name);
            CharSequence lbl = r.loadLabel(pm);
            Brand.Mark m = Brand.of(pkg);
            String real = lbl == null || lbl.length() == 0 ? (m != null ? m.name : pkg) : lbl.toString();
            App a = m != null ? new App(cn, real, m.glyph, m.color) : new App(cn, real, (char) 0, Look.CARD2);
            if (m == null) {
                try { a.icon = r.loadIcon(pm); } catch (RuntimeException ignored) {}
            }
            String own = names.get(a.key);
            if (own != null) a.label = own;
            App old = apps.get(a.key);
            if (old != null) a.badge = old.badge;
            found.put(a.key, a);
        }
        apps.clear();
        apps.putAll(found);
        arrange.sync(apps.keySet(), labels());
        prefs.save(arrange);
        badges(false);
    }

    Map<String, String> labels() {
        Map<String, String> m = new HashMap<>();
        for (App a : apps.values()) m.put(a.key, a.label);
        return m;
    }

    void badges() {
        badges(true);
    }

    private void badges(boolean tell) {
        Map<String, Integer> n = new HashMap<>();
        for (StatusBarNotification s : NotifListener.current()) {
            if (!s.isClearable()) continue;
            n.merge(s.getPackageName(), 1, Integer::sum);
        }
        boolean diff = false;
        for (App a : apps.values()) {
            int b = n.getOrDefault(a.pkg, 0);
            if (a.badge != b) { a.badge = b; diff = true; }
        }
        if (tell && diff) notifyChanged();
    }

    // ---- views of the layout ----

    private List<App> of(Collection<String> keys) {
        List<App> out = new ArrayList<>();
        for (String k : keys) { App a = apps.get(k); if (a != null) out.add(a); }
        return out;
    }

    List<App> dock() { return of(arrange.dockShown(apps.keySet())); }
    List<App> pages() { return of(arrange.pages(apps.keySet())); }
    List<App> reachable() { return of(arrange.reachable(apps.keySet())); }
    List<App> hidden() { return of(arrange.hiddenShownNowhere(apps.keySet())); }

    App byPkg(String pkg) {
        for (App a : apps.values()) if (a.pkg.equals(pkg)) return a;
        return null;
    }

    void save() {
        prefs.save(arrange);
        notifyChanged();
    }

    boolean removeFromDock(String key) {
        if (!apps.containsKey(key) || !arrange.dockHas(key) || dock().size() <= 1) return false;
        arrange.unpin(key);
        save();
        return true;
    }

    void rename(App a, String name) {
        String label = prefs.rename(a.key, name);
        App current = apps.get(a.key);
        if (current != null) current.label = label.isEmpty() ? current.realLabel : label;
        notifyChanged();
    }
}
