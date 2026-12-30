package com.shomer.launcher;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "w240dp-h320dp-mdpi")
public class HomeTest {
    HomeActivity a;

    @Before
    public void setUp() {
        Fixture.installAll();
        Fixture.mockupScene();
        a = Fixture.start().get();
    }

    @After
    public void tearDown() {
        HomeScreen.fixedNow = 0;
    }

    @Test
    public void openedLikeAnApp_goesToTheRealHomeInsteadOfASecondOne() {
        android.content.Intent asApp = new android.content.Intent(android.content.Intent.ACTION_MAIN)
            .addCategory(android.content.Intent.CATEGORY_LAUNCHER);
        org.robolectric.android.controller.ActivityController<HomeActivity> c =
            org.robolectric.Robolectric.buildActivity(HomeActivity.class, asApp).create();
        assertTrue(c.get().isFinishing());
        android.content.Intent next = org.robolectric.Shadows.shadowOf(c.get()).getNextStartedActivity();
        assertTrue(next.hasCategory(android.content.Intent.CATEGORY_HOME));
        assertEquals(c.get().getPackageName(), next.getPackage());
        c.destroy();
    }

    @Test
    public void dockHoldsTheTrioAndThePin_policyAppsNeverShow() {
        HomeScreen h = (HomeScreen) a.top();
        assertEquals(4, h.dockApps.size());
        assertEquals(AppRules.PHONE, h.dockApps.get(0).pkg);
        assertEquals(AppRules.MESSAGES, h.dockApps.get(1).pkg);
        assertEquals(AppRules.CONTACTS, h.dockApps.get(2).pkg);
        assertEquals(AppRules.CALENDAR, h.dockApps.get(3).pkg);
        for (App x : a.model.reachable()) {
            assertFalse(x.pkg, AppRules.NEVER.contains(x.pkg));
        }
        assertEquals(15, a.model.reachable().size());
    }

    @Test
    public void startsOnTheFirstFavorite_dpadWalksTheDockAndCard() {
        HomeScreen h = (HomeScreen) a.top();
        assertSame(h.dockItems.get(0), Fixture.focused(a));
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertSame(h.dockItems.get(1), Fixture.focused(a));
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertSame(h.dockItems.get(2), Fixture.focused(a));
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertSame(h.dockItems.get(3), Fixture.focused(a));
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertSame(h, a.top());
        assertSame(h.dockItems.get(3), Fixture.focused(a));
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_UP);
        assertSame(h.card, Fixture.focused(a));
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_UP);
        assertSame(h.card, Fixture.focused(a));
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_DOWN);
        assertSame(h.dockItems.get(3), Fixture.focused(a));
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_LEFT);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_LEFT);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_LEFT);
        assertSame(h.dockItems.get(0), Fixture.focused(a));
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_LEFT);
        assertSame(h, a.top());
        assertSame(h.dockItems.get(0), Fixture.focused(a));
        Fixture.key(a, KeyEvent.KEYCODE_BACK);
        assertSame(h.dockItems.get(0), Fixture.focused(a));
        assertEquals(0, a.focusRescues);
        assertArrayEquals(new String[]{"Alerts", "Open", "Apps"}, a.softKeyLabels());
    }

    @Test
    public void backFromAppsRestoresThePreviouslyFocusedHomeDockItem() {
        HomeScreen h = (HomeScreen) a.top();
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertSame(h.dockItems.get(2), Fixture.focused(a));

        Fixture.key(a, KeyEvent.KEYCODE_SOFT_RIGHT);
        assertTrue(a.top() instanceof AppsScreen);
        assertFalse(h.view.isAttachedToWindow());

        Fixture.key(a, KeyEvent.KEYCODE_BACK);
        assertSame(h, a.top());
        assertSame(h.dockItems.get(2), Fixture.focused(a));
    }

    @Test
    public void mockupMoment_showsCandleLightingErevChanukah() {
        HomeScreen h = (HomeScreen) a.top();
        assertEquals("11:24", h.time.getText().toString());
        assertEquals("AM", h.ampm.getText().toString());
        assertEquals("Friday, December 4", h.date.getText().toString());
        assertEquals("24 Kislev 5787", h.hdEn.getText().toString());
        assertEquals("כ״ד כסלו תשפ״ז", h.hdHe.getText().toString());
        assertEquals("Candle lighting", h.cardTitle.getText().toString());
        assertEquals("Brooklyn (Boro Park)", h.cardSub.getText().toString()); // the Calendar's place
        assertTrue(h.cardAt.getText().toString(), h.cardAt.getText().toString().matches("4:1\\d PM"));
    }

    @Test
    public void shots() throws Exception {
        Fixture.shot(a, "home-1x");
    }
}
