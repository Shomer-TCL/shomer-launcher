package com.shomer.launcher;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Narrow Settings-to-Home bridge. This is not a raw preference or app-management provider. */
public final class HomeSettingsProvider extends ContentProvider {
    static final String AUTHORITY = "com.shomer.launcher.home.v2";
    static final String PERMISSION = "com.shomer.launcher.permission.HOME_SETTINGS";
    static final String REV = "settingsExternalRevision";
    private static final String SETTINGS = "com.shomer.settings";
    private static final List<String> METHODS = Arrays.asList("snapshot", "scalar", "pin", "unpin", "swap", "rename", "unhide", "sort", "reset");
    private static WeakReference<Model> live = new WeakReference<>(null);
    static void attach(Model model) { live = new WeakReference<>(model); }
    static void detach(Model model) { if (live.get() == model) live.clear(); }

    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String sort) { throw new UnsupportedOperationException(); }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String s, String[] a) { throw new UnsupportedOperationException(); }

    private void authenticate() {
        Context c = getContext();
        if (c == null) throw new SecurityException();
        c.enforceCallingPermission(PERMISSION, "Home settings");
        PackageManager pm = c.getPackageManager();
        try {
            if (!SETTINGS.equals(getCallingPackage()) || Binder.getCallingUid() != pm.getPackageUid(SETTINGS, 0)
                    || pm.checkSignatures(c.getPackageName(), SETTINGS) != PackageManager.SIGNATURE_MATCH)
                throw new SecurityException("Untrusted Home settings caller");
        } catch (PackageManager.NameNotFoundException e) { throw new SecurityException("Untrusted Home settings caller"); }
    }
    @Override public Bundle call(String method, String arg, Bundle input) {
        authenticate();
        if (!METHODS.contains(method) || arg != null) return answer(false);
        Context c = getContext().getApplicationContext();
        final long identity = Binder.clearCallingIdentity();
        try {
            // Query the existing authenticated Store policy off the main thread, never expose a blocked app.
            final ParentalState.Read policy = method.equals("scalar") ? null : ParentalState.read(c);
            FutureTask<Bundle> task = new FutureTask<>(() -> act(c, method, input == null ? Bundle.EMPTY : input, policy));
            if (Looper.myLooper() == Looper.getMainLooper()) task.run();
            else new Handler(Looper.getMainLooper()).post(task);
            try { return task.get(5, TimeUnit.SECONDS); }
            catch (Exception e) { task.cancel(false); Bundle result = answer(false); result.putBoolean("uncertain", true); return result; }
        } finally { Binder.restoreCallingIdentity(identity); }
    }

    private static Bundle answer(boolean ok) { Bundle b = new Bundle(); b.putBoolean("ok", ok); return b; }
    private static void revision(Prefs p) { p.putInt(REV, p.getInt(REV, 0) + 1); }
    private static Bundle act(Context c, String method, Bundle in, ParentalState.Read policy) {
        Prefs prefs = new Prefs(c);
        if (method.equals("scalar")) {
            String key = in.getString("key");
            if (key == null || !in.containsKey("value")) return answer(false);
            int value = in.getInt("value", -1);
            switch (key) {
                case "clock": if (value < 0 || value > 1) return answer(false); prefs.putBool(SettingsScreen.CLOCK_BOLD, value == 1); break;
                case "card": if (value < 0 || value > 1) return answer(false); prefs.putInt(HomeScreen.CARD_KEY, value); break;
                case "zmanimStyle": if (value < 0 || value >= HomeScreen.CARD_STYLES.length) return answer(false); prefs.putInt(HomeScreen.CARD_STYLE_KEY, value); break;
                case "apps": if (value < 0 || value > 2) return answer(false); prefs.putInt(AppsScreen.VIEW_KEY, value); break;
                case "theme": if (value < 0 || value >= SettingsScreen.THEME_STORED.length) return answer(false); prefs.putInt(SettingsScreen.THEME, SettingsScreen.THEME_STORED[value]); break;
                case "text": if (value < 0 || value > 2) return answer(false); prefs.putInt("textSize", value); break;
                case "soft": if (value < 0 || value > 1) return answer(false); prefs.putBool(SettingsScreen.SOFT_KEYS, value == 1); break;
                default: return answer(false);
            }
            revision(prefs); return answer(true);
        }
        Model m = live.get();
        if (m == null) m = new Model(c, prefs);
        if (policy != null) m.applyParental(policy);
        final boolean layoutAvailable = !m.parental.unavailableState();
        if (method.equals("snapshot")) {
            Bundle b = answer(true);
            b.putBoolean("layoutAvailable", layoutAvailable);
            b.putInt("clock", prefs.getBool(SettingsScreen.CLOCK_BOLD, false) ? 1 : 0);
            b.putInt("card", prefs.getInt(HomeScreen.CARD_KEY, 0) == 0 ? 0 : 1);
            b.putInt("zmanimStyle", HomeScreen.cardStyle(prefs));
            b.putInt("apps", Math.max(0, Math.min(2, prefs.getInt(AppsScreen.VIEW_KEY, AppsScreen.GRID))));
            int theme = prefs.getInt(SettingsScreen.THEME, Look.FOLLOW), at = 0;
            for (int i = 0; i < SettingsScreen.THEME_STORED.length; i++) if (SettingsScreen.THEME_STORED[i] == theme) at = i;
            b.putInt("theme", at); b.putInt("text", Math.max(0, Math.min(2, prefs.getInt("textSize", 0))));
            b.putInt("soft", prefs.getBool(SettingsScreen.SOFT_KEYS, false) ? 1 : 0);
            if (layoutAvailable) {
                List<App> picks = new ArrayList<>();
                for (App app : m.reachable()) if (!m.arrange.dockHas(app.key)) picks.add(app);
                if (m.dock().size() > 512 || m.hidden().size() > 512 || picks.size() > 512) return answer(false);
                list(b, "dock", m.dock()); list(b, "hidden", m.hidden()); list(b, "pick", picks);
            }
            return b;
        }
        if (!layoutAvailable) return answer(false);
        String key = in.getString("key");
        if (key != null && key.length() > 300) return answer(false);
        List<App> dock = m.dock();
        switch (method) {
            case "pin":
                if (m.arrange.dock.size() >= Arrange.DOCK_MAX || find(m.reachable(), key) == null || !m.arrange.pin(key)) return answer(false);
                break;
            case "unpin":
                if (find(dock, key) == null || !m.removeFromDock(key)) return answer(false);
                revision(prefs); return answer(true);
            case "swap":
                String neighbor = in.getString("neighbor");
                int x = index(dock, key), y = index(dock, neighbor);
                int direction = in.getInt("direction",0);
                if (!validMove(x,y,direction)) return answer(false);
                int a = m.arrange.dock.indexOf(key), b = m.arrange.dock.indexOf(neighbor);
                if (a < 0 || b < 0) return answer(false);
                m.arrange.dock.set(a, neighbor); m.arrange.dock.set(b, key); break;
            case "rename":
                App app = find(dock, key); String name = in.getString("name");
                if (app == null || name == null || name.length() > 80) return answer(false);
                m.rename(app, name); revision(prefs); return answer(true);
            case "unhide":
                if (find(m.hidden(), key) == null) return answer(false);
                m.arrange.unhide(key); break;
            case "sort":
                List<String> keys = new ArrayList<>(); for (App item : m.pages()) keys.add(item.key);
                m.arrange.sortAz(keys, m.labels()); break;
            case "reset":
                int before = prefs.getInt(REV, 0);
                prefs.reset(); prefs.putInt(REV, before + 1); prefs.load(m.arrange);
                for (App item : m.apps.values()) item.label = item.realLabel;
                m.arrange.sync(m.apps.keySet(), m.labels()); m.save(); return answer(true);
            default: return answer(false);
        }
        m.save(); revision(prefs); return answer(true);
    }
    static boolean validMove(int from,int neighbor,int direction) { return from>=0 && neighbor>=0 && (direction==-1 || direction==1) && neighbor-from==direction; }
    private static int index(List<App> apps, String key) { if (key != null) for (int i=0;i<apps.size();i++) if (key.equals(apps.get(i).key)) return i; return -1; }
    private static App find(List<App> apps, String key) { int at = index(apps,key); return at < 0 ? null : apps.get(at); }
    private static void list(Bundle b, String name, List<App> apps) {
        ArrayList<String> keys = new ArrayList<>(), labels = new ArrayList<>();
        for (App app : apps) { keys.add(app.key); labels.add(app.label.length() > 100 ? app.label.substring(0,100) : app.label); }
        b.putStringArrayList(name+"Keys", keys); b.putStringArrayList(name+"Labels", labels);
    }
}
