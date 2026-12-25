package com.shomer.launcher;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.ContentObserver;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The installed, allowed apps and where they sit. Reloads whenever a package is added, removed, enabled or
 * disabled. Discovery runs off the UI thread after initial layout; the main thread owns visible state.
 */
final class Model {
    interface Listener { void changed(); }

    private final Context c;
    final Prefs prefs;
    final Arrange arrange = new Arrange();
    final ParentalState parental;
    final Map<String, App> apps = new LinkedHashMap<>();
    private final List<Listener> listeners = new ArrayList<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private static final long REFRESH_DELAY_MS = 120;
    private final ExecutorService discovery = Executors.newSingleThreadExecutor();
    private boolean started;
    private boolean discovering;
    private int packageRevision;
    private boolean alertsPending;
    private final ExecutorService policyWorker = Executors.newSingleThreadExecutor();
    private boolean policyReading;
    private int policyGeneration;
    private boolean policyObserverRegistered;
    // A stuck provider leaves the last confirmed block set in force and exposes the warning.
    private final Runnable policyTimeout = () -> {
        if (started && policyReading) applyParental(ParentalState.unavailable());
    };
    private final ContentObserver policyObserver = new ContentObserver(main) {
        @Override public void onChange(boolean selfChange) { refreshParental(); }
    };
    /** False while Home is in the background: notification changes are only noted, and counted on return. */
    private boolean shown = true;
    private boolean alertsMissed;
    private final Runnable refreshPackages = this::discover;
    private final Runnable refreshAlerts = () -> {
        alertsPending = false;
        if (!started) return;
        if (!shown) {
            alertsMissed = true;
            return;
        }
        alertsChanged();
    };
    private final Runnable notificationChanges = () -> main.post(() -> {
        if (!started || alertsPending) return;
        alertsPending = true;
        main.postDelayed(refreshAlerts, REFRESH_DELAY_MS);
    });
    private final AtomicBoolean removalQueued = new AtomicBoolean();
    private final Runnable publishRemovals = () -> {
        removalQueued.set(false);
        if (!started) return;
        // A confirmed removal moves selection and badges on the next main turn, not after a debounce.
        // Clear all can emit several callbacks; none needs an additional delayed redraw.
        main.removeCallbacks(refreshAlerts);
        refreshAlerts.run();
    };
    private final Runnable notificationRemovals = () -> {
        if (removalQueued.compareAndSet(false, true)) main.post(publishRemovals);
    };

    Model(Context c, Prefs prefs) {
        this.c = c;
        this.prefs = prefs;
        parental = new ParentalState(c);
        prefs.load(arrange);
        publish(scanPackages());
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
            post();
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
        if (!started) return;
        packageRevision++;
        refreshParental();
        main.removeCallbacks(refreshPackages);
        main.postDelayed(refreshPackages, REFRESH_DELAY_MS);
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
        NotifListener.onRemoval = notificationRemovals;
        NotifListener.rebind(c);
        try {
            c.getContentResolver().registerContentObserver(ParentalState.URI, false, policyObserver);
            policyObserverRegistered = true;
        } catch (RuntimeException ignored) { /* Resume and package changes still refresh. */ }
        refreshParental();
    }

    void stop() {
        if (!started) return;
        started = false;
        main.removeCallbacksAndMessages(null);
        alertsPending = false;
        removalQueued.set(false);
        discovery.shutdownNow();
        policyWorker.shutdownNow();
        if (policyObserverRegistered) {
            try { c.getContentResolver().unregisterContentObserver(policyObserver); }
            catch (RuntimeException ignored) {}
            policyObserverRegistered = false;
        }
        try { c.unregisterReceiver(packages); } catch (IllegalArgumentException ignored) {}
        LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        if (la != null) try { la.unregisterCallback(launcherCb); } catch (RuntimeException ignored) {}
        if (NotifListener.onChange == notificationChanges) NotifListener.onChange = null;
        if (NotifListener.onRemoval == notificationRemovals) NotifListener.onRemoval = null;
    }

    /** One active policy query; a newer observer/resume event invalidates older results. */
    void refreshParental() {
        if (!started) return;
        policyGeneration++;
        readParental();
    }

    private void readParental() {
        if (!started || policyReading) return;
        policyReading = true;
        main.postDelayed(policyTimeout, 5000);
        final int generation = policyGeneration;
        policyWorker.execute(() -> {
            ParentalState.Read read = ParentalState.read(c);
            main.post(() -> {
                policyReading = false;
                main.removeCallbacks(policyTimeout);
                if (!started) return;
                if (generation != policyGeneration) { readParental(); return; }
                applyParental(read);
            });
        });
    }

    void applyParental(ParentalState.Read read) {
        if (!parental.accept(read)) return;
        badges(false);
        notifyChanged();
        for (Runnable r : new ArrayList<>(alertWatchers)) r.run();
    }

    boolean blocked(String pkg) { return parental.blocked(pkg); }

    private void discover() {
        if (!started || discovering) return;
        discovering = true;
        final int revision = packageRevision;
        discovery.execute(() -> {
            Map<String, App> found = null;
            try {
                found = scanPackages();
            } catch (RuntimeException e) {
                android.util.Log.w("ShomerLauncher", "Could not refresh installed apps", e);
            }
            Map<String, App> snapshot = found;
            main.post(() -> acceptSnapshot(revision, snapshot));
        });
    }

    private void acceptSnapshot(int revision, Map<String, App> found) {
        discovering = false;
        if (!started) return;
        if (revision != packageRevision) {
            // An event arrived during discovery: publish only the newest package snapshot.
            main.removeCallbacks(refreshPackages);
            main.post(refreshPackages);
            return;
        }
        if (found == null) return;
        publish(found);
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

    private Map<String, App> scanPackages() {
        PackageManager pm = c.getPackageManager();
        Set<String> browsers = browsers(pm);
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
            found.put(a.key, a);
        }
        return found;
    }

    private void publish(Map<String, App> found) {
        // Read names at publication, not when discovery begins: a rename can race the scan.
        Map<String, String> names = prefs.names();
        for (App app : found.values()) {
            String own = names.get(app.key);
            if (own != null) app.label = own;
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

    /** Home went to the background (another app, or the screen off). */
    void homeHidden() {
        shown = false;
    }

    /** Home is back: count badges, and tell the alert screens if anything changed while away. */
    void homeShown() {
        shown = true;
        refreshParental();
        if (alertsMissed) {
            alertsMissed = false;
            alertsChanged();
        } else {
            badges();
        }
    }

    private void badges(boolean tell) {
        Map<String, Integer> n = new HashMap<>();
        for (StatusBarNotification s : NotifListener.current()) {
            if (!s.isClearable() || blocked(s.getPackageName())) continue;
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
        for (String k : keys) { App a = apps.get(k); if (a != null && !blocked(a.pkg)) out.add(a); }
        return out;
    }

    List<App> dock() { return of(arrange.dockShown(apps.keySet())); }
    List<App> pages() { return of(arrange.pages(apps.keySet())); }
    List<App> reachable() { return of(arrange.reachable(apps.keySet())); }
    List<App> hidden() { return of(arrange.hiddenShownNowhere(apps.keySet())); }

    App byPkg(String pkg) {
        for (App a : apps.values()) if (a.pkg.equals(pkg) && !blocked(pkg)) return a;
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
