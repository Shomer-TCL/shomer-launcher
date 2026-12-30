package com.shomer.launcher;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Intent;
import android.view.KeyEvent;
import android.view.View;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The Apps screen (mockups 2 and 3): every app reachable by D-pad in each layout, keys as the plan says. */
@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "w240dp-h320dp-mdpi")
public class AppsTest {
    HomeActivity a;

    static final int[] DIRS = {KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT};

    @Before
    public void setUp() {
        Fixture.installAll();
        Fixture.appsScene();
    }

    @After
    public void tearDown() {
        HomeScreen.fixedNow = 0;
        NotifListener.fake = null;
    }

    AppsScreen open(int mode) {
        a = Fixture.start().get();
        a.prefs.putInt(AppsScreen.VIEW_KEY, mode);
        Fixture.key(a, KeyEvent.KEYCODE_SOFT_RIGHT);
        assertTrue(a.top() instanceof AppsScreen);
        return (AppsScreen) a.top();
    }

    /** The focus is on the stop for the screen's focused app, it is visible, and the ring shows. */
    void assertFocusOnIndex(AppsScreen s) {
        View f = Fixture.focused(a);
        assertNotNull("focus lost", f);
        assertSame(s.items.get(s.index - s.page * s.perPage()), f);
        assertTrue(f.isShown());
        assertTrue(f.isFocused());
        assertEquals(s.shown.get(s.index).accessibilityLabel(), f.getContentDescription());
    }

    /** From every app, every D-pad key lands on an app; together they reach all of them. */
    Set<Integer> walkAll(AppsScreen s) {
        Set<Integer> reached = new HashSet<>();
        reached.add(s.index);
        for (int i = 0; i < s.shown.size(); i++) {
            for (int d : DIRS) {
                if (d == KeyEvent.KEYCODE_DPAD_LEFT && i == 0) {
                    continue; // goes home: leftOnTheFirst... below
                }
                s.go(i);
                Fixture.idle();
                assertFocusOnIndex(s);
                Fixture.key(a, d);
                assertFocusOnIndex(s);
                reached.add(s.index);
            }
        }
        assertEquals(0, a.focusRescues);
        return reached;
    }

    @Test
    public void anOldDrawerGridViewCannotLaunchAnAppAtItsReusedIndex() {
        AppsScreen s = open(AppsScreen.GRID);
        View old = s.items.get(1);
        Fixture.key(a, KeyEvent.KEYCODE_POUND);
        assertEquals(AppsScreen.LIST, s.mode);
        assertTrue(s.items.get(1) != old);
        old.performClick();
        Fixture.idle();
        assertTrue(shadowOf(a).getNextStartedActivity() == null);
        assertSame(s, a.top());
    }

    @Test
    public void grid_opensFromHome_onFirstApp_withMockupKeysAndPages() {
        AppsScreen s = open(AppsScreen.GRID);
        assertEquals(12, s.shown.size());
        assertEquals("Clock", s.shown.get(0).label);
        assertEquals("Email", s.shown.get(1).label);
        assertEquals("Calendar", s.shown.get(2).label);
        assertEquals(9, s.items.size());
        assertFocusOnIndex(s);
        assertEquals("1 of 2", s.meta.getText().toString());
        assertEquals(2, s.dots.getChildCount());
        assertArrayEquals(new String[]{"Home", "Open", "Next"}, a.softKeyLabels());
        View badge = s.items.get(1).findViewWithTag("badge");
        assertEquals(View.VISIBLE, badge.getVisibility());
        assertEquals("4", ((TextView) badge).getText().toString());
    }

    @Test
    public void drawerBadgeIsDescribedInGridAndListWithoutExposingAnExactCappedCount() {
        AppsScreen s = open(AppsScreen.GRID);
        App email = s.shown.get(1);
        assertEquals("Email", email.label);
        assertEquals("Email, 4 notifications", s.items.get(1).getContentDescription());
        Fixture.key(a, KeyEvent.KEYCODE_POUND);
        assertEquals(AppsScreen.LIST, s.mode);
        assertEquals("Email, 4 notifications", s.items.get(1).getContentDescription());
        email.badge = 100;
        assertEquals("Email, more than 99 notifications", email.accessibilityLabel());
    }

    @Test
    public void grid_everyAppReachable_noTraps() {
        AppsScreen s = open(AppsScreen.GRID);
        assertEquals(12, walkAll(s).size());
    }

    @Test
    public void big_everyAppReachable_noTraps() {
        AppsScreen s = open(AppsScreen.BIG);
        assertEquals(6, s.items.size());
        assertEquals(12, walkAll(s).size());
    }

    @Test
    public void list_everyAppReachable_noTraps() {
        AppsScreen s = open(AppsScreen.LIST);
        assertEquals(a.model.reachable().size(), s.shown.size());
        assertEquals(AppsScreen.LIST_ROWS, s.items.size());
        assertEquals(s.shown.size(), walkAll(s).size());
    }

    @Test
    public void grid_rightFlowsOntoNextPage_softKeysTurnPages() {
        AppsScreen s = open(AppsScreen.GRID);
        for (int i = 1; i <= 8; i++) {
            Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
            assertEquals(i, s.index);
            assertEquals(0, s.page);
        }
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(1, s.page);
        assertEquals(9, s.index);
        assertFocusOnIndex(s);
        assertEquals("2 of 2", s.meta.getText().toString());
        assertArrayEquals(new String[]{"Prev", "Open", "Next"}, a.softKeyLabels());
        Fixture.key(a, KeyEvent.KEYCODE_SOFT_LEFT);
        assertEquals(0, s.page);
        assertFocusOnIndex(s);
        Fixture.key(a, KeyEvent.KEYCODE_SOFT_RIGHT);
        assertEquals(1, s.page);
        Fixture.key(a, KeyEvent.KEYCODE_SOFT_RIGHT); // after the last page comes the first
        assertEquals(0, s.page);
        assertFocusOnIndex(s);
        Fixture.key(a, KeyEvent.KEYCODE_SOFT_LEFT); // page 1: Home
        assertTrue(a.top() instanceof HomeScreen);
        assertEquals(0, a.focusRescues);
    }

    private void repeat(int code) {
        a.dispatchKeyEvent(new KeyEvent(0, 1, KeyEvent.ACTION_DOWN, code, 1));
        Fixture.idle();
    }

    @Test
    public void grid_downWalksTheColumns_upWalksBack() {
        AppsScreen s = open(AppsScreen.GRID);
        for (int want : new int[]{3, 6, 1, 4, 7, 2, 5, 8, 9}) {
            Fixture.key(a, KeyEvent.KEYCODE_DPAD_DOWN);
            assertEquals(want, s.index);
        }
        assertEquals(1, s.page);
        for (int want : new int[]{8, 5, 2, 7, 4, 1, 6, 3, 0, 0}) {
            Fixture.key(a, KeyEvent.KEYCODE_DPAD_UP);
            assertEquals(want, s.index);
        }
        assertFocusOnIndex(s);
    }

    @Test
    public void loopBoundaryOffAndOnInEveryLayout() {
        for (int mode : new int[]{AppsScreen.GRID, AppsScreen.BIG, AppsScreen.LIST}) {
            for (boolean loop : new boolean[]{false, true}) {
                for (int dir : new int[]{KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN}) {
                    AppsScreen s = open(mode);
                    a.prefs.putBool(AppsScreen.LOOP_KEY, loop);
                    int target = 0;
                    if (dir == KeyEvent.KEYCODE_DPAD_RIGHT || dir == KeyEvent.KEYCODE_DPAD_DOWN) {
                        target = s.shown.size() - 1;
                        if (mode != AppsScreen.LIST && dir == KeyEvent.KEYCODE_DPAD_DOWN) {
                            target = 0;
                            int next;
                            while ((next = GridNav.move(target,s.shown.size(),s.cols(),s.perPage(),GridNav.DOWN)) != target)
                                target = next;
                        }
                    }
                    s.go(target);
                    Fixture.idle();
                    repeat(dir);
                    assertSame("held key cannot exit", s, a.top());
                    Fixture.key(a, dir);
                    boolean exits = dir == KeyEvent.KEYCODE_DPAD_LEFT || loop;
                    if (exits) assertTrue(a.top() instanceof HomeScreen);
                    else {
                        assertSame(s,a.top());
                        assertEquals(target,s.index);
                        assertFocusOnIndex(s);
                    }
                    assertEquals(0,a.focusRescues);
                }
            }
        }
    }

    @Test
    public void leftOnTheFirstAppGoesHome_aHeldLeftStopsThere() {
        for (int mode : new int[]{AppsScreen.GRID, AppsScreen.BIG}) {
            AppsScreen s = open(mode);
            Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
            for (int i = 0; i < 4; i++) repeat(KeyEvent.KEYCODE_DPAD_LEFT);
            assertSame(s, a.top());
            assertEquals(0, s.index);
            Fixture.key(a, KeyEvent.KEYCODE_DPAD_LEFT);
            assertTrue(a.top() instanceof HomeScreen);
            assertEquals(0, a.focusRescues);
        }
    }

    @Test
    public void list_leftTurnsBack_andOnlyFirstAppGoesHome() {
        AppsScreen s = open(AppsScreen.LIST);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_DOWN);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(1, s.page);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals(1, s.index);
        repeat(KeyEvent.KEYCODE_DPAD_LEFT);
        assertSame(s, a.top());
        assertEquals(1, s.index);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_LEFT);
        assertSame(s, a.top()); // first page, second row: do not leave
        assertEquals(1, s.index);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_UP);
        assertEquals(0, s.index);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_LEFT);
        assertTrue(a.top() instanceof HomeScreen);
    }

    @Test
    public void leftOnTheFirstSlotKeepsTheMove() {
        AppsScreen s = open(AppsScreen.GRID);
        String moved = s.shown.get(0).key;
        s.startMove();
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_LEFT);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_UP);
        assertSame(s, a.top());
        assertTrue(s.moving());
        assertEquals(0, s.index);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(1, s.index);
        assertEquals(moved, s.shown.get(1).key);
    }

    @Test
    @Config(qualifiers = "+iw-ldrtl")
    public void rightToLeft_theKeysFollowTheMirroredPage() {
        AppsScreen s = open(AppsScreen.GRID);
        AppsTest.settle();
        assertEquals(View.LAYOUT_DIRECTION_RTL, s.view.getLayoutDirection());
        assertTrue(s.items.get(0).getLeft() > s.items.get(1).getLeft());
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals(1, s.index);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(0, s.index);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertTrue(a.top() instanceof HomeScreen);
    }

    @Test
    public void grid_digitStartsTheSearchInTheList_backReturnsToTheGrid() {
        AppsScreen s = open(AppsScreen.GRID);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_DOWN); // Calculator
        String was = s.shown.get(s.index).key;
        Fixture.key(a, KeyEvent.KEYCODE_2);
        assertEquals(null, shadowOf(a).getNextStartedActivity()); // no tile numbers: nothing opens
        assertEquals(AppsScreen.LIST, s.mode);
        assertEquals("2", s.filter);
        assertEquals(AppsScreen.GRID, a.prefs.getInt(AppsScreen.VIEW_KEY, -1)); // saved layout untouched
        for (App x : s.shown) assertNotNull(x.label, T9.match(x.label, "2"));
        assertFocusOnIndex(s);
        Fixture.key(a, KeyEvent.KEYCODE_2);
        assertEquals("22", s.filter);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_CENTER);
        Intent i = shadowOf(a).getNextStartedActivity();
        assertNotNull(i);
        Fixture.key(a, KeyEvent.KEYCODE_BACK);
        Fixture.key(a, KeyEvent.KEYCODE_BACK); // last digit gone: back to the grid, on the same app
        assertEquals(AppsScreen.GRID, s.mode);
        assertEquals(was, s.shown.get(s.index).key);
        assertFocusOnIndex(s);
        // 0 and 1 carry no letters: nothing happens.
        Fixture.key(a, KeyEvent.KEYCODE_1);
        Fixture.key(a, KeyEvent.KEYCODE_0);
        assertEquals(AppsScreen.GRID, s.mode);
        assertEquals(0, a.focusRescues);
    }

    @Test
    public void gridTilesFitTheRealBodyHeight() {
        for (int mode : new int[]{AppsScreen.GRID, AppsScreen.BIG}) {
            AppsScreen s = open(mode);
            settle();
            int bodyHeight = s.body.getHeight();
            assertTrue("body laid out", bodyHeight > 0);
            int rows = s.perPage() / s.cols();
            int want = Math.min(Look.px(74), (bodyHeight - Look.px(4) * (rows - 1)) / rows);
            assertEquals(want, s.tileHeight(rows));
            for (View tile : s.items) {
                View line = (View) tile.getParent();
                assertEquals(want, tile.getHeight());
                assertTrue("tile bottom " + (line.getTop() + tile.getBottom()) + " > body " + bodyHeight,
                        line.getTop() + tile.getBottom() <= bodyHeight);
            }
        }
    }

    /** Lets the layout, the posted tile fit and the layout after it run. */
    static void settle() {
        for (int i = 0; i < 3; i++) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS);
        }
    }

    @Test
    public void tileHeightIsTheFullTileWhenThereIsRoom() {
        AppsScreen s = open(AppsScreen.GRID);
        settle();
        s.body.layout(0, 0, s.body.getWidth(), Look.px(74) * 3 + Look.px(4) * 2 + 40);
        assertEquals(Look.px(74), s.tileHeight(3));
        s.body.layout(0, 0, s.body.getWidth(), 200);
        assertEquals(Math.min(Look.px(74), (200 - Look.px(4) * 2) / 3), s.tileHeight(3));
    }

    @Test
    public void backAndEndGoHome_withFocusOnHomesStart() {
        open(AppsScreen.GRID);
        Fixture.key(a, KeyEvent.KEYCODE_BACK);
        assertTrue(a.top() instanceof HomeScreen);
        HomeScreen h = (HomeScreen) a.top();
        assertSame(h.dockItems.get(0), Fixture.focused(a));
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        Fixture.key(a, KeyEvent.KEYCODE_SOFT_RIGHT);
        Fixture.key(a, KeyEvent.KEYCODE_ENDCALL);
        assertTrue(a.top() instanceof HomeScreen);
        // End lands on the first favorite, whatever was focused before.
        assertSame(h.dockItems.get(0), Fixture.focused(a));
        // Right past the dock's last app opens Apps too.
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertTrue(a.top() instanceof AppsScreen);
        assertEquals(0, a.focusRescues);
    }

    @Test
    public void list_t9FilterBackDeletesHoldClears() {
        AppsScreen s = open(AppsScreen.LIST);
        assertArrayEquals(new String[]{"Home", "Open", ""}, a.softKeyLabels());
        Fixture.key(a, KeyEvent.KEYCODE_2);
        Fixture.key(a, KeyEvent.KEYCODE_2);
        assertEquals("22", s.filter);
        List<String> names = new ArrayList<>();
        for (App x : s.shown) names.add(x.label);
        assertEquals(List.of("Calculator", "Calendar", "Camera"), names);
        assertEquals("List · 3 match", s.meta.getText().toString());
        assertFocusOnIndex(s);
        assertArrayEquals(new String[]{"Home", "Open", "Clear"}, a.softKeyLabels());
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals(1, s.index);
        Fixture.key(a, KeyEvent.KEYCODE_BACK); // deletes one digit, stays
        assertTrue(a.top() == s);
        assertEquals("2", s.filter);
        Fixture.key(a, KeyEvent.KEYCODE_3);
        Fixture.hold(a, KeyEvent.KEYCODE_BACK); // clears
        assertTrue(a.top() == s);
        assertEquals("", s.filter);
        Fixture.key(a, KeyEvent.KEYCODE_2);
        Fixture.key(a, KeyEvent.KEYCODE_SOFT_RIGHT); // Clear
        assertEquals("", s.filter);
        assertEquals(a.model.reachable().size(), s.shown.size());
        assertFocusOnIndex(s);
        Fixture.key(a, KeyEvent.KEYCODE_BACK); // empty filter: Home
        assertTrue(a.top() instanceof HomeScreen);
        assertEquals(0, a.focusRescues);
    }

    @Test
    public void emptyGridAndBigHaveAKeypadStopAndRecoverWhenAppsReturn() {
        for (int mode : new int[]{AppsScreen.GRID, AppsScreen.BIG}) {
            AppsScreen s = open(mode);
            var saved = new java.util.LinkedHashMap<>(a.model.apps);
            try {
                a.model.apps.clear();
                a.model.notifyChanged();
                Fixture.idle();

                assertEquals("No apps available", s.emptyMessage.getText().toString());
                assertSame(s.emptyMessage, Fixture.focused(a));
                assertTrue(s.items.isEmpty());
                assertArrayEquals(new String[]{"Home", "", ""}, a.softKeyLabels());
                Fixture.key(a, KeyEvent.KEYCODE_DPAD_DOWN);
                assertSame(s.emptyMessage, Fixture.focused(a));
                Fixture.key(a, KeyEvent.KEYCODE_DPAD_CENTER);
                assertEquals(null, shadowOf(a).getNextStartedActivity());
            } finally {
                a.model.apps.putAll(saved);
                a.model.notifyChanged();
                Fixture.idle();
            }
            assertEquals(null, s.emptyMessage);
            assertFocusOnIndex(s);
        }
    }

    @Test
    public void emptyUnfilteredListKeepsItsFilterFocusAndExplainsTheEmptyState() {
        AppsScreen s = open(AppsScreen.LIST);
        var saved = new java.util.LinkedHashMap<>(a.model.apps);
        try {
            a.model.apps.clear();
            a.model.notifyChanged();
            Fixture.idle();

            assertSame(s.filterBar, Fixture.focused(a));
            assertEquals("No apps available", s.emptyMessage.getText().toString());
            assertTrue(!s.emptyMessage.isFocusable());
            assertEquals("No apps available", s.filterBar.getContentDescription());
        } finally {
            a.model.apps.putAll(saved);
            a.model.notifyChanged();
            Fixture.idle();
        }
        assertEquals(null, s.emptyMessage);
        assertFocusOnIndex(s);
    }

    @Test
    public void list_noMatch_focusStaysOnTheFilterBar() {
        AppsScreen s = open(AppsScreen.LIST);
        for (int i = 0; i < 5; i++) Fixture.key(a, KeyEvent.KEYCODE_9);
        assertEquals(0, s.shown.size());
        assertEquals("No matching apps", s.emptyMessage.getText().toString());
        assertEquals("No matching apps, 99999", s.filterBar.getContentDescription());
        assertSame(s.filterBar, Fixture.focused(a));
        for (int d : DIRS) {
            Fixture.key(a, d);
            assertSame(s.filterBar, Fixture.focused(a));
        }
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals(null, shadowOf(a).getNextStartedActivity());
        assertArrayEquals(new String[]{"Home", "", "Clear"}, a.softKeyLabels());
        Fixture.key(a, KeyEvent.KEYCODE_BACK);
        assertEquals(4, s.filter.length());
        assertEquals(0, a.focusRescues);
        Fixture.key(a, KeyEvent.KEYCODE_SOFT_RIGHT);
        assertEquals(AppsScreen.LIST, s.mode);
        assertEquals("", s.filter);
        assertEquals(null, s.emptyMessage);
        assertFocusOnIndex(s);
    }

    @Test
    public void pound_switchesGridAndList_keepingTheFocusedApp() {
        AppsScreen s = open(AppsScreen.GRID);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_DOWN); // Calculator
        String was = s.shown.get(s.index).key;
        Fixture.key(a, KeyEvent.KEYCODE_POUND);
        assertEquals(AppsScreen.LIST, s.mode);
        assertEquals(was, s.shown.get(s.index).key);
        assertFocusOnIndex(s);
        assertEquals(AppsScreen.LIST, a.prefs.getInt(AppsScreen.VIEW_KEY, 0));
        Fixture.key(a, KeyEvent.KEYCODE_POUND);
        assertEquals(AppsScreen.GRID, s.mode);
        assertEquals(was, s.shown.get(s.index).key);
        assertFocusOnIndex(s);
        assertEquals(0, a.focusRescues);
    }

    @Test
    public void okHeldAcrossPackageRemovalNeverLaunchesTheFallbackApp() {
        AppsScreen s = open(AppsScreen.GRID);
        App gone = s.focusedApp();
        long t = android.os.SystemClock.uptimeMillis();
        a.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0));
        a.model.apps.remove(gone.key);
        a.model.notifyChanged();
        assertTrue(!gone.key.equals(s.focusedApp().key));
        assertFocusOnIndex(s);

        a.dispatchKeyEvent(new KeyEvent(t, t + 50, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0));
        assertEquals(null, shadowOf(a).getNextStartedActivity());
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_CENTER);
        assertNotNull("fresh OK still opens the focused app", shadowOf(a).getNextStartedActivity());
    }

    @Test
    public void moveFromOpenOptionsDoesNotPickTheFallbackAfterPackageRemoval() {
        AppsScreen s = open(AppsScreen.GRID);
        App gone = s.focusedApp();
        Fixture.hold(a, KeyEvent.KEYCODE_DPAD_CENTER);
        assertTrue(a.top() instanceof OptionsSheet);
        a.model.apps.remove(gone.key);
        a.model.notifyChanged();
        assertTrue(!gone.key.equals(s.focusedApp().key));

        Fixture.key(a, KeyEvent.KEYCODE_DPAD_CENTER); // Move on the original app's sheet
        assertSame(s, a.top());
        assertTrue(!s.moving());
        assertEquals(null, shadowOf(a).getNextStartedActivity());
    }

    @Test
    public void stalePinFromOpenOptionsCannotReplaceAnAvailableHomeApp() {
        AppsScreen s = open(AppsScreen.GRID);
        App gone = s.focusedApp();
        assertTrue(!a.model.arrange.dockHas(gone.key));
        assertEquals(4, a.model.arrange.dock.size());
        List<String> before = new ArrayList<>(a.model.arrange.dock);
        Arrange beforeSaved = new Arrange();
        a.prefs.load(beforeSaved);

        Fixture.hold(a, KeyEvent.KEYCODE_DPAD_CENTER);
        OptionsSheet sheet = (OptionsSheet) a.top();
        a.model.apps.remove(gone.key);
        a.model.notifyChanged();
        assertSame(sheet, a.top());

        int pin = -1;
        for (int i = 0; i < sheet.rows.size(); i++) {
            if ("Pin to home".equals(sheet.rows.get(i).text)) pin = i;
        }
        assertTrue(pin >= 0);
        sheet.items.get(pin).performClick();
        Fixture.idle();

        assertEquals(before, a.model.arrange.dock);
        Arrange afterSaved = new Arrange();
        a.prefs.load(afterSaved);
        assertEquals(beforeSaved.dock, afterSaved.dock);
        assertEquals(null, shadowOf(a).getNextStartedActivity());
    }

    @Test
    public void incomingBadgeKeepsTheMovePreviewAndPlaceDoesNotOpenTheApp() {
        AppsScreen s = open(AppsScreen.GRID);
        App movingApp = s.focusedApp();
        Fixture.hold(a, KeyEvent.KEYCODE_DPAD_CENTER);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_CENTER); // Move
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        int destination = s.index;
        assertTrue(s.moving());
        assertEquals(movingApp.key, s.focusedApp().key);

        int oldBadge = movingApp.badge;
        NotifListener.fake.add(Fixture.notif(movingApp.pkg, 80, "Synthetic update", "", 1));
        a.model.badges();
        assertEquals(oldBadge + 1, movingApp.badge);
        assertTrue(s.moving());
        assertEquals(destination, s.index);
        assertEquals(movingApp.key, s.focusedApp().key);
        assertFocusOnIndex(s);
        assertEquals("Place", a.softKeyLabels()[1]);

        Fixture.key(a, KeyEvent.KEYCODE_DPAD_CENTER);
        assertTrue(!s.moving());
        assertEquals(movingApp.key, a.model.pages().get(destination).key);
        assertEquals(null, shadowOf(a).getNextStartedActivity());
    }

    @Test
    public void okHeldAcrossSameComponentRebuildStillOpensIt() {
        AppsScreen s = open(AppsScreen.GRID);
        String wanted = s.focusedApp().key;
        View before = Fixture.focused(a);
        long t = android.os.SystemClock.uptimeMillis();
        a.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0));
        a.model.notifyChanged(); // badge repaint, same component
        assertEquals(wanted, s.focusedApp().key);
        assertTrue(before != Fixture.focused(a));
        assertFocusOnIndex(s);

        a.dispatchKeyEvent(new KeyEvent(t, t + 50, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0));
        Intent launch = shadowOf(a).getNextStartedActivity();
        assertNotNull(launch);
        assertEquals(wanted, launch.getComponent().flattenToShortString());
    }

    @Test
    public void staleBackReleaseDoesNotCloseAReplacementScreen() {
        open(AppsScreen.GRID);
        long t = android.os.SystemClock.uptimeMillis();
        a.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK, 0));
        AppsScreen next = new AppsScreen(AppsScreen.BIG);
        a.replace(next);
        a.dispatchKeyEvent(new KeyEvent(t, t + 50, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK, 0));
        assertSame(next, a.top());
        assertFocusOnIndex(next);
        Fixture.key(a, KeyEvent.KEYCODE_BACK);
        assertTrue(a.top() instanceof HomeScreen);
    }

    @Test
    public void shots() throws Exception {
        AppsScreen s = open(AppsScreen.GRID);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        Fixture.shot(a, "apps-grid-1x");
        Fixture.key(a, KeyEvent.KEYCODE_POUND);
        Fixture.key(a, KeyEvent.KEYCODE_2);
        Fixture.key(a, KeyEvent.KEYCODE_2);
        Fixture.shot(a, "apps-list-1x");
        assertEquals(0, a.focusRescues);
    }
}
