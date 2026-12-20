package com.shomer.launcher;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where every app sits: the page order, hidden apps, and the home dock. Pure Java (keys are component
 * strings "package/.Class"), unit-tested. Hiding is cosmetic: it only takes keys off a list, never adds one,
 * so nothing outside the installed-and-allowed set can appear through it.
 */
final class Arrange {
    static final int DOCK_MAX = 4;

    final List<String> order = new ArrayList<>();
    final Set<String> hidden = new LinkedHashSet<>();
    final List<String> dock = new ArrayList<>();
    boolean seeded;

    static String pkgOf(String key) {
        int i = key.indexOf('/');
        return i < 0 ? key : key.substring(0, i);
    }

    static boolean trio(String key) {
        return AppRules.DOCK.contains(pkgOf(key));
    }

    /**
     * Adds newly available components to the saved layout (first run: Shomer order, then A-Z).
     * Component availability is transient: policy, app updates, or reinstall can make it disappear.
     * Keep page order, hidden state, and dock slots until the user changes or resets their layout;
     * the live page, dock, search, and hidden-app views all filter against available components.
     */
    void sync(Collection<String> installed, Map<String, String> labels) {
        Set<String> now = new LinkedHashSet<>(installed);
        List<String> fresh = new ArrayList<>();
        for (String k : now) if (!order.contains(k)) fresh.add(k);
        fresh.sort(Comparator.<String>comparingInt(k -> rank(k)).thenComparing(k -> lower(labels.get(k), k)));
        order.addAll(fresh);
        if (!seeded) {
            seeded = true;
            dock.clear();
            for (String p : AppRules.DOCK) {
                String k = byPkg(now, p);
                if (k != null) dock.add(k); else dock.add(p);
            }
            String pin = byPkg(now, AppRules.DEFAULT_PIN);
            if (pin != null) dock.add(pin);
        }
        // A dock entry saved as a bare package (app missing at first run) takes the real key once it appears.
        for (int i = 0; i < dock.size(); i++) {
            String d = dock.get(i);
            if (d.indexOf('/') < 0) {
                String k = byPkg(now, d);
                if (k != null) dock.set(i, k);
            }
        }
    }

    private static String byPkg(Collection<String> keys, String pkg) {
        for (String k : keys) if (pkgOf(k).equals(pkg)) return k;
        return null;
    }

    private static int rank(String key) {
        int i = AppRules.DEFAULT_ORDER.indexOf(pkgOf(key));
        return i < 0 ? 1000 : i;
    }

    private static String lower(String label, String key) {
        return (label == null ? key : label).toLowerCase();
    }

    /** Dock apps present now, in order. */
    List<String> dockShown(Collection<String> installed) {
        List<String> out = new ArrayList<>();
        for (String k : dock) if (installed.contains(k)) out.add(k);
        return out;
    }

    /**
     * The app pages: installed, not hidden, and not Phone/Messages/Contacts while those sit on the dock
     * (taken off the dock, they come to the pages so they stay reachable). A pinned app stays on the pages too.
     */
    List<String> pages(Collection<String> installed) {
        List<String> out = new ArrayList<>();
        for (String k : order) {
            if (!installed.contains(k) || hidden.contains(k)) continue;
            if (trio(k) && dock.contains(k)) continue;
            out.add(k);
        }
        return out;
    }

    /** Every app the person can reach (search uses this): dock + pages. */
    List<String> reachable(Collection<String> installed) {
        LinkedHashSet<String> s = new LinkedHashSet<>(dockShown(installed));
        s.addAll(pages(installed));
        return new ArrayList<>(s);
    }

    boolean hide(String key) {
        if (!AppRules.canHide(pkgOf(key))) return false;
        if (trio(key) && dock.contains(key)) return false;
        return hidden.add(key);
    }

    void unhide(String key) {
        hidden.remove(key);
    }

    /** Swaps two apps of the visible page list `shown` (the move preview: the app at `to` takes `from`'s slot). */
    void swap(List<String> shown, int from, int to) {
        if (from == to || from < 0 || to < 0 || from >= shown.size() || to >= shown.size()) return;
        String a = shown.get(from), b = shown.get(to);
        int ia = order.indexOf(a), ib = order.indexOf(b);
        if (ia < 0 || ib < 0) return;
        order.set(ia, b);
        order.set(ib, a);
    }

    /** Sorts the shown apps A-Z; hidden and dock-only apps keep their places. */
    void sortAz(List<String> shown, Map<String, String> labels) {
        List<String> sorted = new ArrayList<>(shown);
        sorted.sort(Comparator.comparing(k -> lower(labels.get(k), k)));
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < order.size(); i++) if (shown.contains(order.get(i))) slots.add(i);
        for (int i = 0; i < slots.size(); i++) order.set(slots.get(i), sorted.get(i));
    }

    /** The Shomer order, then A-Z; nothing hidden is shown again (hiding stays as set). */
    void resetOrder(Map<String, String> labels) {
        order.sort(Comparator.<String>comparingInt(Arrange::rank).thenComparing(k -> lower(labels.get(k), k)));
    }

    /** Pins an app to the dock: a free place if there is one, else in place of the last pinned (non-trio) app. */
    boolean pin(String key) {
        if (dock.contains(key)) return false;
        if (dock.size() < DOCK_MAX) {
            dock.add(key);
            return true;
        }
        for (int i = dock.size() - 1; i >= 0; i--) {
            if (!trio(dock.get(i))) {
                dock.set(i, key);
                return true;
            }
        }
        return false;
    }

    void unpin(String key) {
        dock.remove(key);
    }

    /**
     * A Home move is a preview. Package callbacks save the live layout even while the preview
     * is open, so never put the temporary order in that layout before Place.
     */
    static final class DockPreview {
        private final List<String> original;
        private final List<String> originalShown;
        private final List<String> preview;
        final String key;

        DockPreview(List<String> dock, List<String> shown, String key) {
            original = new ArrayList<>(dock);
            originalShown = new ArrayList<>(shown);
            preview = new ArrayList<>(dock);
            this.key = key;
        }

        boolean stillMatches(List<String> dock, List<String> shown) {
            return original.equals(dock) && originalShown.equals(shown);
        }

        List<String> shown() {
            List<String> out = new ArrayList<>(preview);
            out.retainAll(originalShown);
            return out;
        }

        void step(int delta) {
            List<String> visible = shown();
            int from = visible.indexOf(key), to = from + delta;
            if (from < 0 || to < 0 || to >= visible.size()) return;
            int i = preview.indexOf(key), j = preview.indexOf(visible.get(to));
            preview.set(i, visible.get(to));
            preview.set(j, key);
        }

        boolean place(List<String> dock, List<String> shown) {
            if (!stillMatches(dock, shown)) return false;
            dock.clear();
            dock.addAll(preview);
            return true;
        }
    }

    /** Moves a dock app one place left (-1) or right (+1) among the dock entries. */
    void dockMove(int index, int delta) {
        int to = index + delta;
        if (index < 0 || index >= dock.size() || to < 0 || to >= dock.size()) return;
        String a = dock.get(index);
        dock.set(index, dock.get(to));
        dock.set(to, a);
    }

    boolean dockHas(String key) {
        return dock.contains(key);
    }

    Set<String> hiddenShownNowhere(Collection<String> installed) {
        Set<String> s = new HashSet<>(hidden);
        s.retainAll(installed);
        return s;
    }
}
