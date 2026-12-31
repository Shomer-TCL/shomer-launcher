package com.shomer.launcher;

import android.view.KeyEvent;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowToast;
import java.util.Collections;
import java.util.Set;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
public class RecentsShortcutTest {
    @Test public void unavailableOrUnverifiedSystemUiConsumesHoldAndShortLeftStillOpensAlerts() {
        Fixture.installAll();
        try (var controller = Fixture.start()) {
            HomeActivity home = controller.get();
            Fixture.hold(home, KeyEvent.KEYCODE_SOFT_LEFT);
            assertTrue(home.top() instanceof HomeScreen);
            assertEquals("Update System UI for Recent Apps", ShadowToast.getTextOfLatestToast());
            Fixture.key(home, KeyEvent.KEYCODE_SOFT_LEFT);
            assertTrue(home.top() instanceof AlertsScreen);
        }
    }
    @Test public void allComponentsMustBeAllowedAndPolicyFresh() {
        String good = "com.shomer.clock", other = "com.shomer.music", browser = "com.example.browser";
        Set<String> apps = Set.of(good, other, browser, "com.android.settings", "com.shomer.launcher");
        Set<String> browsers = Set.of(browser);
        ParentalState.Read off = new ParentalState.Read(ParentalState.Status.READY, false, Collections.emptySet(), 1, true);
        ParentalState.Read blocked = new ParentalState.Read(ParentalState.Status.READY, true, Set.of(other), 2, true);
        assertTrue(RecentsPolicyProvider.allowed(new String[]{good,other}, off, browsers,apps));
        assertFalse(RecentsPolicyProvider.allowed(new String[]{good,other}, blocked,browsers,apps));
        assertFalse(RecentsPolicyProvider.allowed(new String[]{good,browser},off,browsers,apps));
        assertFalse(RecentsPolicyProvider.allowed(new String[]{good,"com.android.settings"},off,browsers,apps));
        assertFalse(RecentsPolicyProvider.allowed(new String[]{good,"com.shomer.launcher"},off,browsers,apps));
        assertFalse(RecentsPolicyProvider.allowed(new String[]{good,"com.example.missing"},off,browsers,apps));
        assertFalse(RecentsPolicyProvider.allowed(new String[]{good},ParentalState.unavailable(),browsers,apps));
        assertFalse(RecentsPolicyProvider.allowed(new String[]{good},ParentalState.legacy(),browsers,apps));
    }
}
