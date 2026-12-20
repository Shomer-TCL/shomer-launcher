package com.shomer.launcher;

import org.junit.Test;
import static org.junit.Assert.*;

public class KeyReleasesTest {
    private static final int OK = 23, BACK = 4;
    private static final long DOWN = 100L;
    private final KeyReleases keys = new KeyReleases();
    private final Object screen = new Object();

    @Test public void unrelatedReleaseCannotLaunchOrConsumePhysicalDown() {
        keys.down(OK, 3, DOWN, screen, "clock");
        assertFalse(keys.up(OK, 4, DOWN, screen, "clock", false));
        assertFalse(keys.up(OK, 3, DOWN + 1, screen, "clock", false));
        assertTrue(keys.up(OK, 3, DOWN, screen, new String("clock"), false));
        assertFalse(keys.up(OK, 3, DOWN, screen, "clock", false));
    }

    @Test public void anotherScreenOrAppCannotUseTheRelease() {
        keys.down(OK, 3, DOWN, screen, "clock");
        assertFalse(keys.up(OK, 3, DOWN, new Object(), "clock", false));
        keys.down(OK, 3, DOWN, screen, "clock");
        assertFalse(keys.up(OK, 3, DOWN, screen, "camera", false));
        keys.down(BACK, 3, DOWN, screen, null);
        keys.clear();
        assertFalse(keys.up(BACK, 3, DOWN, screen, null, false));
    }

    @Test public void ownedHoldWinsOnceAndCanceledReleaseNeverActs() {
        keys.down(OK, 3, DOWN, screen, "clock");
        assertNull(keys.longPress(OK, 4, DOWN, screen, "clock"));
        KeyReleases.Press hold = keys.longPress(OK, 3, DOWN, screen, "clock");
        assertNotNull(hold);
        assertNull(keys.longPress(OK, 3, DOWN, screen, "clock"));
        hold.handledHold(true);
        assertFalse(keys.up(OK, 3, DOWN, screen, "clock", false));
        keys.down(BACK, 3, DOWN, screen, null);
        keys.longPress(BACK, 3, DOWN, screen, null).handledHold(false);
        assertTrue(keys.up(BACK, 3, DOWN, screen, null, false));
        keys.down(OK, 3, DOWN, screen, "clock");
        assertFalse(keys.up(OK, 3, DOWN, screen, "clock", true));
    }

    @Test public void appListInvalidationDoesNotStealAnIndependentBackPress() {
        keys.down(OK, 3, DOWN, screen, "clock");
        keys.down(BACK, 3, DOWN, screen, null);
        keys.invalidate(screen, code -> code == OK);
        assertFalse(keys.up(OK, 3, DOWN, screen, "clock", false));
        assertTrue(keys.up(BACK, 3, DOWN, screen, null, false));
    }
}
