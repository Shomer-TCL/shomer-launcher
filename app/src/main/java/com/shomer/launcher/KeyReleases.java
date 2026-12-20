package com.shomer.launcher;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.IntPredicate;

/** A delayed key action belongs to one physical press, screen and action target. */
final class KeyReleases {
    private final Map<Integer, Press> active = new HashMap<>();

    static final class Press {
        final int device;
        final long downTime;
        final Object screen, target;
        private boolean triedHold;
        private boolean handledHold;

        Press(int device, long downTime, Object screen, Object target) {
            this.device = device;
            this.downTime = downTime;
            this.screen = screen;
            this.target = target;
        }

        boolean matches(int device, long downTime) {
            return this.device == device && this.downTime == downTime;
        }

        boolean owns(Object screen, Object target) {
            return this.screen == screen && Objects.equals(this.target, target);
        }

        void handledHold(boolean handled) { handledHold = handled; }
    }

    void down(int code, int device, long downTime, Object screen, Object target) {
        active.put(code, new Press(device, downTime, screen, target));
    }

    Press longPress(int code, int device, long downTime, Object screen, Object target) {
        Press p = active.get(code);
        if (p == null || !p.matches(device, downTime)) return null;
        if (!p.owns(screen, target)) {
            active.remove(code);
            return null;
        }
        if (p.triedHold) return null;
        p.triedHold = true;
        return p;
    }

    boolean up(int code, int device, long downTime, Object screen, Object target, boolean canceled) {
        Press p = active.get(code);
        if (p == null || !p.matches(device, downTime)) return false;
        active.remove(code);
        return !canceled && !p.handledHold && p.owns(screen, target);
    }

    void discard(int code, int device, long downTime) {
        Press p = active.get(code);
        if (p != null && p.matches(device, downTime)) active.remove(code);
    }

    void invalidate(Object screen, IntPredicate keys) {
        active.entrySet().removeIf(e -> e.getValue().screen == screen && keys.test(e.getKey()));
    }

    void clear() { active.clear(); }
}
