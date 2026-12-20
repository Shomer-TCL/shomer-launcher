package com.shomer.launcher;

import org.junit.Test;

import static org.junit.Assert.*;

public class AlertTargetTest {
    private static final int LEFT_SOFT = 1;

    @Test public void aRedrawnRowForTheSameAlertCanFinishTheOriginalPress() {
        KeyReleases keys = new KeyReleases();
        Object screen = new Object();
        AlertTarget original = new AlertTarget("fixture", 200);
        keys.down(LEFT_SOFT, 2, 100, screen, original);
        assertTrue(keys.up(LEFT_SOFT, 2, 100, screen, new AlertTarget("fixture", 200), false));
    }

    @Test public void aDifferentAlertCannotInheritDismiss() {
        KeyReleases keys = new KeyReleases();
        Object screen = new Object();
        keys.down(LEFT_SOFT, 2, 100, screen, new AlertTarget("fixture", 200));
        assertFalse(keys.up(LEFT_SOFT, 2, 100, screen, new AlertTarget("other", 200), false));
        keys.down(LEFT_SOFT, 2, 110, screen, new AlertTarget("fixture", 200));
        assertFalse(keys.up(LEFT_SOFT, 2, 110, screen, new AlertTarget("fixture", 201), false));
    }

    @Test public void aDismissPressDoesNotBecomeSettingsIfTheAlertGoesAway() {
        KeyReleases keys = new KeyReleases();
        Object screen = new Object();
        keys.down(LEFT_SOFT, 2, 100, screen, new AlertTarget("fixture", 200));
        assertFalse(keys.up(LEFT_SOFT, 2, 100, screen, null, false));
        keys.down(LEFT_SOFT, 2, 110, screen, null);
        assertFalse(keys.up(LEFT_SOFT, 2, 110, screen, new AlertTarget("fixture", 200), false));
    }
}
