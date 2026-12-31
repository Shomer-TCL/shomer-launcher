package com.shomer.launcher;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AppOpsManager;
import android.app.Application;
import android.app.Notification;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Intent;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

/** Milestone 3: the keypad on Home, options and move, Alerts (real notifications), Settings and its lists. */
@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "w240dp-h320dp-mdpi")
public class M3Test {
    HomeActivity a;
    ActivityController<HomeActivity> controller;
    static final int UP = KeyEvent.KEYCODE_DPAD_UP, DOWN = KeyEvent.KEYCODE_DPAD_DOWN,
            LEFT = KeyEvent.KEYCODE_DPAD_LEFT, RIGHT = KeyEvent.KEYCODE_DPAD_RIGHT, OK = KeyEvent.KEYCODE_DPAD_CENTER;

    @Before
    public void setUp() {
        Fixture.installAll();
        Fixture.mockupScene();
        NotifListener.fakeAccess = true;
        controller = Fixture.start();
        a = controller.get();
        // Home starts on the first favorite (Phone); these tests work from Messages, the second dock place.
        key(RIGHT);
        assertSame(((HomeScreen) a.top()).dockItems.get(1), focus());
    }

    @After
    public void tearDown() {
        HomeScreen.fixedNow = 0;
        NotifListener.fake = null;
        NotifListener.fakeAccess = null;
        HomeActivity.reopenSettings = -1;
    }

    Application ctx() { return RuntimeEnvironment.getApplication(); }

    void key(int c) { Fixture.key(a, c); }

    View focus() { return Fixture.focused(a); }

    Intent started() {
        Intent i = shadowOf(a).getNextStartedActivity();
        if (i == null) i = shadowOf(ctx()).getNextStartedActivity();
        return i;
    }

    void typeLater(int... digits) {
        for (int d : digits) key(KeyEvent.KEYCODE_0 + d);
        ShadowLooper.idleMainLooper(TextEntry.COMMIT_MS + 50, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    private void requestPackageRefresh() {
        ReflectionHelpers.callInstanceMethod(a.model, "post");
        awaitQueuedPackageRefresh(a.model);
    }

    private static void awaitQueuedPackageRefresh(Model model) {
        // Let the debounced main callback submit discovery, wait for its worker, then deliver its snapshot.
        ShadowLooper.idleMainLooper(250, TimeUnit.MILLISECONDS);
        ExecutorService discovery = ReflectionHelpers.getField(model, "discovery");
        try {
            discovery.submit(() -> {}).get(5, TimeUnit.SECONDS);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while awaiting launcher package discovery", failure);
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException failure) {
            throw new AssertionError("Launcher package discovery did not drain", failure);
        }
        Fixture.idle();
    }

    // ---- Home keypad -------------------------------------------------------------------------------------------

    @Test
    public void stoppedModelDropsQueuedPackageAndAlertUpdates() {
        Model model = a.model;
        int[] packageRefreshes = {0};
        int[] alertRefreshes = {0};
        model.listen(() -> packageRefreshes[0]++);
        model.watchAlerts(() -> alertRefreshes[0]++);
        Runnable retainedNotificationCallback = NotifListener.onChange;
        assertNotNull(retainedNotificationCallback);

        ReflectionHelpers.callInstanceMethod(model, "post");
        ReflectionHelpers.callInstanceMethod(model, "post");
        retainedNotificationCallback.run();
        retainedNotificationCallback.run();
        awaitQueuedPackageRefresh(model);
        assertEquals(1, packageRefreshes[0]);
        assertEquals(1, alertRefreshes[0]);

        packageRefreshes[0] = 0;
        alertRefreshes[0] = 0;
        ReflectionHelpers.callInstanceMethod(model, "post");
        retainedNotificationCallback.run();
        model.stop();

        a.prefs.putString("order", "synthetic/saved");
        retainedNotificationCallback.run();
        ReflectionHelpers.callInstanceMethod(model, "post");
        ShadowLooper.idleMainLooper(250, TimeUnit.MILLISECONDS);
        assertEquals(0, packageRefreshes[0]);
        assertEquals(0, alertRefreshes[0]);
        assertEquals("synthetic/saved", a.prefs.getString("order", ""));
    }

    @Test
    public void confirmedRemovalFlushesDebouncedPostsOnceWithoutAdvancingTime() {
        Model model = a.model;
        int[] refreshes = {0};
        model.watchAlerts(() -> refreshes[0]++);
        Runnable posted = NotifListener.onChange;
        Runnable removed = NotifListener.onRemoval;
        assertNotNull(posted);
        assertNotNull(removed);

        posted.run();
        posted.run();
        Fixture.idle();
        assertEquals(0, refreshes[0]);

        removed.run();
        removed.run();
        Fixture.idle();
        assertEquals(1, refreshes[0]);
        ShadowLooper.idleMainLooper(250, TimeUnit.MILLISECONDS);
        assertEquals(1, refreshes[0]);

        model.stop();
        removed.run(); // a framework callback retained before stop
        Fixture.idle();
        assertEquals(1, refreshes[0]);
    }

    @Test
    public void oldModelStopDoesNotClearASuccessorNotificationCallback() {
        Runnable successor = () -> {};
        NotifListener.onChange = successor;
        NotifListener.onRemoval = successor;
        try {
            a.model.stop();
            assertSame(successor, NotifListener.onChange);
            assertSame(successor, NotifListener.onRemoval);
        } finally {
            if (NotifListener.onChange == successor) NotifListener.onChange = null;
            if (NotifListener.onRemoval == successor) NotifListener.onRemoval = null;
        }
    }

    @Test
    public void emptyHomeWithoutACardDoesNotAdvertiseOpen() {
        HomeScreen home = (HomeScreen) a.top();
        a.prefs.putInt(HomeScreen.CARD_KEY, 1);
        home.tick();
        var saved = new java.util.LinkedHashMap<>(a.model.apps);
        try {
            a.model.apps.clear();
            a.model.notifyChanged();
            Fixture.idle();

            assertNull(home.first());
            assertArrayEquals(new String[]{"Alerts", "", "Apps"}, a.softKeyLabels());
            key(OK);
            assertNull(started());
        } finally {
            a.model.apps.putAll(saved);
            a.model.notifyChanged();
            Fixture.idle();
        }
        assertArrayEquals(new String[]{"Alerts", "Open", "Apps"}, a.softKeyLabels());
    }

    @Test
    public void home_holdDigitAsksThePhoneForThatSpeedDial_withoutOpeningTheDialer() {
        for (int d = 1; d <= 9; d++) {
            Fixture.hold(a, KeyEvent.KEYCODE_0 + d);
            Intent in = started();
            assertNotNull("hold " + d, in);
            assertEquals(Launch.ACTION_SPEED_DIAL, in.getAction());
            assertEquals(AppRules.PHONE, in.getPackage());
            assertEquals(d, in.getIntExtra(Launch.EXTRA_DIGIT, -1));
            assertNull("the release after a hold opens nothing more", started());
            assertTrue(a.top() instanceof HomeScreen);
        }
        // hold 0 has no speed dial: its release opens the dialer with 0, as a short press does
        Fixture.hold(a, KeyEvent.KEYCODE_0);
        Intent zero = started();
        assertNotNull(zero);
        assertEquals(Intent.ACTION_DIAL, zero.getAction());
        assertEquals("0", zero.getData().getSchemeSpecificPart());
        assertEquals(0, a.focusRescues);
    }

    @Test
    public void messagesKeyOpensShomerMessages() {
        for (int code : new int[]{HomeActivity.KEYCODE_MESSENGER, KeyEvent.KEYCODE_ENVELOPE}) {
            key(code);
            Intent in = started();
            assertNotNull("key " + code, in);
            assertEquals(Intent.ACTION_MAIN, in.getAction());
            assertTrue(in.hasCategory(Intent.CATEGORY_LAUNCHER));
            assertEquals(AppRules.MESSAGES, in.getPackage());
            assertNull("only the one intent", started());
            assertTrue(a.top() instanceof HomeScreen);
        }
    }

    @Test
    public void messagesKeyOpensNothingWhileMessagesIsBlocked() throws Exception {
        a.model.parental.accept(ParentalStateTest.state(1, "[\"com.shomer.messages\"]", 5));
        for (int code : new int[]{HomeActivity.KEYCODE_MESSENGER, KeyEvent.KEYCODE_ENVELOPE}) {
            key(code);
            assertNull("key " + code, started());
        }
        assertFalse(Launch.message(a, "5551234"));
        assertNull("a text to a number", started());
        a.model.parental.accept(ParentalStateTest.state(1, "[]", 6));
        key(KeyEvent.KEYCODE_ENVELOPE);
        assertEquals(AppRules.MESSAGES, started().getPackage());
    }

    @Test
    public void callKeySendsThePhonesCallButton_notItsDialer() {
        key(KeyEvent.KEYCODE_CALL);
        Intent in = started();
        assertNotNull(in);
        assertEquals(Intent.ACTION_CALL_BUTTON, in.getAction());
        assertEquals(AppRules.PHONE, in.getPackage());
        assertNull(in.getData());
        assertNull("only the one intent", started());
        assertTrue(a.top() instanceof HomeScreen);
    }

    @Test
    public void home_holdPoundAsksThePhoneToToggleVibrate() {
        Fixture.hold(a, KeyEvent.KEYCODE_POUND);
        Intent in = started();
        assertNotNull(in);
        assertEquals(Launch.ACTION_TOGGLE_VIBRATE, in.getAction());
        assertEquals(AppRules.PHONE, in.getPackage());
        assertNull(started());
        // a short # still opens the dialer with #
        key(KeyEvent.KEYCODE_POUND);
        assertEquals(Intent.ACTION_DIAL, started().getAction());
    }

    @Test
    public void endGoesBackToTheFirstFavorite() {
        HomeScreen home = (HomeScreen) a.top();
        key(RIGHT);
        assertSame(home.dockItems.get(2), focus());
        key(KeyEvent.KEYCODE_ENDCALL);
        assertSame(home.dockItems.get(0), focus());
        key(KeyEvent.KEYCODE_SOFT_RIGHT);
        assertTrue(a.top() instanceof AppsScreen);
        key(KeyEvent.KEYCODE_ENDCALL);
        assertSame(home, a.top());
        assertSame(home.dockItems.get(0), focus());
        assertEquals(0, a.focusRescues);
    }

    @Test
    public void home_digitsStarAndPoundOpenTheDialerWithThatKey() {
        int[] codes = {KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_STAR, KeyEvent.KEYCODE_POUND};
        String[] want = {"5", "0", "*", "#"};
        for (int i = 0; i < codes.length; i++) {
            key(codes[i]);
            Intent in = started();
            assertNotNull(want[i], in);
            assertEquals(Intent.ACTION_DIAL, in.getAction());
            assertEquals("tel", in.getData().getScheme());
            assertEquals(want[i], in.getData().getSchemeSpecificPart());
            assertTrue(a.top() instanceof HomeScreen);
        }
        assertEquals(0, a.focusRescues);
    }

    // ---- options, rename, move ---------------------------------------------------------------------------------

    @Test
    public void home_holdOkOnDock_optionsMoveSwapsAndSaves() {
        HomeScreen h = (HomeScreen) a.top();
        Fixture.hold(a, OK); // on Messages
        assertTrue(a.top() instanceof OptionsSheet);
        OptionsSheet o = (OptionsSheet) a.top();
        assertEquals("Move", o.rows.get(0).text);
        assertSame(o.items.get(0), focus());
        walk(o.items);
        key(OK); // Move
        assertTrue(a.top() instanceof HomeScreen);
        key(RIGHT);
        key(OK); // place
        assertEquals(AppRules.CONTACTS, h.dockApps.get(1).pkg);
        assertEquals(AppRules.MESSAGES, h.dockApps.get(2).pkg);
        assertEquals(List.of(h.dockApps.get(0).key, h.dockApps.get(1).key, h.dockApps.get(2).key, h.dockApps.get(3).key),
                new ArrayList<>(a.model.arrange.dock));
        // a move cancelled with Back puts it back
        Fixture.hold(a, OK);
        key(OK);
        key(RIGHT);
        key(KeyEvent.KEYCODE_BACK);
        assertEquals(AppRules.MESSAGES, h.dockApps.get(2).pkg);
        assertEquals(0, a.focusRescues);
    }

    @Test
    public void homeMovePreviewSurvivesRefreshWithoutSavingUntilPlace() {
        HomeScreen home = (HomeScreen) a.top();
        List<String> before = new ArrayList<>(a.model.arrange.dock);
        Fixture.hold(a, OK);
        key(OK);
        key(RIGHT);
        assertEquals(AppRules.MESSAGES, home.dockApps.get(2).pkg);
        assertEquals(before, a.model.arrange.dock);

        // Package discovery saves the durable layout before notifying screens.
        requestPackageRefresh();
        Arrange persisted = new Arrange();
        a.prefs.load(persisted);
        assertEquals(before, persisted.dock);
        assertEquals(AppRules.MESSAGES, home.dockApps.get(2).pkg);
        assertSame(home.dockItems.get(2), focus());

        key(KeyEvent.KEYCODE_BACK);
        assertEquals(before, a.model.arrange.dock);
        assertEquals(AppRules.MESSAGES, home.dockApps.get(1).pkg);
        assertSame(home.dockItems.get(1), focus());
    }

    @Test
    public void homeRefreshKeepsSameDockAppWhenAnotherAppDisappears() {
        HomeScreen home = (HomeScreen) a.top();
        assertSame(home.dockItems.get(1), focus());
        App phone = home.dockApps.get(0);
        a.model.apps.remove(phone.key);
        a.model.notifyChanged();
        assertEquals(AppRules.MESSAGES, home.dockApps.get(0).pkg);
        assertSame(home.dockItems.get(0), focus());
    }

    @Test
    public void downFromHomeCardReturnsToSameAppAfterAnEarlierOneDisappears() {
        HomeScreen home = (HomeScreen) a.top();
        assertEquals(AppRules.MESSAGES, home.dockApps.get(1).pkg);
        assertSame(home.dockItems.get(1), focus());
        key(UP);
        assertSame(home.card, focus());
        a.model.apps.remove(home.dockApps.get(0).key);
        a.model.notifyChanged();
        assertSame(home.card, focus());
        key(DOWN);
        assertEquals(AppRules.MESSAGES, home.dockApps.get(0).pkg);
        assertSame(home.dockItems.get(0), focus());
    }

    @Test
    public void downFromHomeCardKeepsFallbackWhenPreviousAppDisappears() {
        HomeScreen home = (HomeScreen) a.top();
        assertEquals(AppRules.MESSAGES, home.dockApps.get(1).pkg);
        assertSame(home.dockItems.get(1), focus());
        key(UP);
        assertSame(home.card, focus());
        a.model.apps.remove(home.dockApps.get(1).key);
        a.model.notifyChanged();
        assertSame(home.card, focus());
        key(DOWN);
        assertEquals(AppRules.CONTACTS, home.dockApps.get(1).pkg);
        assertSame(home.dockItems.get(1), focus());
    }

    @Test
    public void onlyTheVisibleSheetCanSelectARow() {
        List<String> selections = new ArrayList<>();
        HomeScreen home = (HomeScreen) a.top();
        Sheet first = new Sheet().add('1', "First", () -> selections.add("First"));
        Sheet second = new Sheet().add('2', "Second", () -> selections.add("Second"));
        a.open(first);
        View firstRow = first.items.get(0);
        a.open(second);

        firstRow.performClick();
        assertSame(second, a.top());
        assertTrue(selections.isEmpty());

        second.items.get(0).performClick();
        assertSame(first, a.top());
        assertEquals(java.util.Collections.singletonList("Second"), selections);
        assertSame(firstRow, focus());

        a.close();
        firstRow.performClick();
        assertSame(home, a.top());
        assertEquals(java.util.Collections.singletonList("Second"), selections);
    }

    @Test
    public void oldHomeOptionsCannotMoveAnotherAppAfterAnUninstall() {
        HomeScreen home = (HomeScreen) a.top();
        Fixture.hold(a, OK); // Messages options
        App messages = home.dockApps.get(1);
        a.model.apps.remove(messages.key);
        a.model.notifyChanged();
        key(OK); // Move from the now-stale sheet
        assertSame(home, a.top());
        assertEquals(-1, home.moving);
        assertTrue(a.model.arrange.dockHas(messages.key)); // transient absence is not unpin
    }

    @Test
    public void renameBackRemovesAnEntireSupplementaryCharacter() {
        String[] saved = new String[1];
        TextEntry t = new TextEntry("Rename", "Maps \uD83D\uDCCD", "Save", value -> saved[0] = value);
        a.open(t);
        key(KeyEvent.KEYCODE_BACK);
        assertEquals("Maps ", t.value());
        key(OK);
        assertEquals("Maps ", saved[0]);
    }

    @Test
    public void renameBackDeletesWholeDisplayedCharacterBeforeSaving() {
        for (String tail : new String[]{"e\u0301", "\u05E9\u05B8", "\uD83D\uDC69\u200D\uD83D\uDCBB"}) {
            String[] saved = new String[1];
            TextEntry t = new TextEntry("Rename", "Caf" + tail, "Save", value -> saved[0] = value);
            a.open(t);
            key(KeyEvent.KEYCODE_BACK);
            assertEquals("Caf", t.value());
            key(OK);
            assertEquals("Caf", saved[0]);
        }
    }

    @Test
    public void deletingPendingLetterAndBackingOutDoesNotSave() {
        String[] saved = new String[1];
        TextEntry t = new TextEntry("Rename", "", "Save", value -> saved[0] = value);
        a.open(t);
        key(KeyEvent.KEYCODE_2);
        assertEquals("A", t.value());
        key(KeyEvent.KEYCODE_BACK);
        ShadowLooper.idleMainLooper(TextEntry.COMMIT_MS + 50, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals("", t.value());
        key(KeyEvent.KEYCODE_BACK);
        assertTrue(a.top() instanceof HomeScreen);
        assertNull(saved[0]);
    }

    @Test
    public void options_renameThroughTheKeypad() {
        Fixture.hold(a, OK); // Messages
        OptionsSheet o = (OptionsSheet) a.top();
        int r = rowOf(o, "Rename");
        for (int i = 0; i < r; i++) key(DOWN);
        key(OK);
        assertTrue(a.top() instanceof TextEntry);
        TextEntry t = (TextEntry) a.top();
        assertEquals("Messages", t.text.toString());
        Fixture.hold(a, KeyEvent.KEYCODE_BACK); // clears
        typeLater(7, 7, 7, 7); // S
        typeLater(4, 4, 4); // i
        typeLater(7, 7, 7, 7); // s
        assertEquals("Sis", t.text.toString());
        App old = a.model.byPkg(AppRules.MESSAGES);
        requestPackageRefresh();
        assertNotSame(old, a.model.byPkg(AppRules.MESSAGES));
        key(OK);
        assertTrue(a.top() instanceof HomeScreen);
        HomeScreen h = (HomeScreen) a.top();
        assertEquals("Sis", h.dockApps.get(1).label);
        assertEquals("Sis", a.prefs.names().get(old.key));
        assertEquals(0, a.focusRescues);
    }

    @Test
    public void renameNormalizesTheCurrentComponentAndResetRestoresItsRealLabel() {
        App old = a.model.byPkg(AppRules.MESSAGES);
        requestPackageRefresh();
        App current = a.model.byPkg(AppRules.MESSAGES);
        assertNotSame(old, current);

        a.model.rename(old, "  Work\tPhone\nDesk  ");
        assertEquals("Work Phone Desk", current.label);
        assertEquals("Work Phone Desk", a.prefs.names().get(old.key));
        requestPackageRefresh();
        assertEquals("Work Phone Desk", a.model.byPkg(AppRules.MESSAGES).label);

        a.model.rename(old, "  ");
        current = a.model.byPkg(AppRules.MESSAGES);
        assertEquals(current.realLabel, current.label);
        assertNull(a.prefs.names().get(old.key));
    }

    @Test
    public void nestedSheetsHideUnderlyingAccessibilityAndRestorePriorModes() {
        Screen home = a.top();
        home.view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        View homeFocus = focus();

        TextEntry first = new TextEntry("First", "", "Save", ignored -> {});
        a.open(first);
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,
                home.view.getImportantForAccessibility());
        first.view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        TextEntry second = new TextEntry("Second", "", "Save", ignored -> {});
        a.open(second);
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,
                home.view.getImportantForAccessibility());
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,
                first.view.getImportantForAccessibility());

        a.close();
        assertSame(first, a.top());
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, first.view.getImportantForAccessibility());
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,
                home.view.getImportantForAccessibility());

        a.close();
        assertSame(home, a.top());
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_YES, home.view.getImportantForAccessibility());
        assertSame(homeFocus, focus());
    }

    @Test
    public void textEntry_caseSoftkeyAdvancesOneModeWhileInitialLetterIsPending() {
        TextEntry t = new TextEntry("Rename", "", "Save", ignored -> {});
        a.open(t);
        key(KeyEvent.KEYCODE_2);
        assertEquals("A", t.value());
        assertEquals("Abc", a.softKeyLabels()[2]);

        key(KeyEvent.KEYCODE_SOFT_RIGHT);
        assertEquals("abc", a.softKeyLabels()[2]);
        key(KeyEvent.KEYCODE_2);
        assertEquals("Aa", t.value());

        key(KeyEvent.KEYCODE_STAR);
        assertEquals("ABC", a.softKeyLabels()[2]);
        key(KeyEvent.KEYCODE_2);
        assertEquals("AaA", t.value());
    }

    @Test
    public void apps_singlePageMoveDoesNotAdvertiseDeadPageKeys() {
        List<App> available = a.model.pages();
        assertTrue(available.size() > 3);
        for (App item : available.subList(3, available.size())) a.model.arrange.hide(item.key);
        a.model.save();
        a.prefs.putInt(AppsScreen.VIEW_KEY, AppsScreen.GRID);
        key(KeyEvent.KEYCODE_SOFT_RIGHT);
        AppsScreen grid = (AppsScreen) a.top();
        assertTrue(grid.shown.size() > 1 && grid.shown.size() <= grid.perPage());
        Fixture.hold(a, OK);
        OptionsSheet options = (OptionsSheet) a.top();
        assertEquals("Move", options.rows.get(0).text);
        key(OK);
        assertTrue(grid.moving());
        assertArrayEquals(new String[]{"", "Place", ""}, a.softKeyLabels());

        int slot = grid.index;
        key(KeyEvent.KEYCODE_SOFT_LEFT);
        key(KeyEvent.KEYCODE_SOFT_RIGHT);
        assertEquals(slot, grid.index);
        key(RIGHT);
        assertEquals(slot + 1, grid.index);
        key(OK);
        assertFalse(grid.moving());
    }

    @Test
    public void apps_optionsPinHideAndMove() {
        a.prefs.putInt(AppsScreen.VIEW_KEY, AppsScreen.GRID);
        key(KeyEvent.KEYCODE_SOFT_RIGHT);
        AppsScreen s = (AppsScreen) a.top();
        key(DOWN); // Calculator
        App calc = s.shown.get(s.index);
        assertEquals("Calculator", calc.label);
        Fixture.hold(a, OK);
        OptionsSheet o = (OptionsSheet) a.top();
        assertTrue(rowOf(o, "Move") >= 0);
        assertTrue(rowOf(o, "Pin to home") >= 0);
        int hide = rowOf(o, "Hide from Apps");
        for (int i = 0; i < hide; i++) key(DOWN);
        key(OK);
        assertSame(s, a.top());
        for (App x : s.shown) assertFalse(x.label.equals("Calculator"));
        assertTrue(a.model.hidden().stream().anyMatch(x -> x.key.equals(calc.key)));
        // Move: the lifted app goes one place right, OK places it
        App first = s.shown.get(0), second = s.shown.get(1);
        key(UP);
        while (s.index != 0) key(LEFT);
        Fixture.hold(a, OK);
        key(OK); // Move is the first row
        assertTrue(s.moving());
        assertArrayEquals(new String[]{"Prev", "Place", "Next"}, a.softKeyLabels());
        key(RIGHT);
        key(OK);
        assertFalse(s.moving());
        assertEquals(second.key, s.shown.get(0).key);
        assertEquals(first.key, s.shown.get(1).key);
        assertEquals(0, a.focusRescues);
    }

    static int rowOf(Sheet o, String text) {
        for (int i = 0; i < o.rows.size(); i++) if (o.rows.get(i).text.equals(text)) return i;
        return -1;
    }

    /** Down then Up through a wrapping list of stops, each one focused in turn: no traps, nothing skipped. */
    void walk(List<View> items) {
        View start = focus();
        int i0 = items.indexOf(start);
        assertTrue(i0 >= 0);
        for (int k = 1; k <= items.size(); k++) {
            key(DOWN);
            assertSame(items.get((i0 + k) % items.size()), focus());
        }
        for (int k = 1; k <= items.size(); k++) {
            key(UP);
            assertSame(items.get(((i0 - k) % items.size() + items.size()) % items.size()), focus());
        }
    }

    // ---- Alerts ------------------------------------------------------------------------------------------------

    AlertsScreen openAlerts() {
        key(KeyEvent.KEYCODE_SOFT_LEFT);
        assertTrue(a.top() instanceof AlertsScreen);
        return (AlertsScreen) a.top();
    }

    @Test
    public void alertsFormerSettingsKeyIsBlankAndNoOp() {
        AlertsScreen s = openAlerts();
        assertEquals("", a.softKeyLabels()[0]);
        key(KeyEvent.KEYCODE_SOFT_LEFT);
        assertSame(s, a.top());
        key(KeyEvent.KEYCODE_MENU);
        assertSame(s, a.top());
        assertNull(started());
        Fixture.hold(a, KeyEvent.KEYCODE_SOFT_LEFT);
        assertSame(s, a.top());
        Fixture.hold(a, KeyEvent.KEYCODE_MENU);
        assertSame(s, a.top());
        assertEquals("", a.softKeyLabels()[0]);
        assertNull(started());
    }

    @Test
    public void dndClassifiesOnlyKnownInterruptionFilters() {
        assertFalse(AlertsScreen.dndKnown(android.app.NotificationManager.INTERRUPTION_FILTER_UNKNOWN));
        assertFalse(AlertsScreen.dndOn(android.app.NotificationManager.INTERRUPTION_FILTER_UNKNOWN));
        assertTrue(AlertsScreen.dndKnown(android.app.NotificationManager.INTERRUPTION_FILTER_ALL));
        assertFalse(AlertsScreen.dndOn(android.app.NotificationManager.INTERRUPTION_FILTER_ALL));
        assertTrue(AlertsScreen.dndOn(android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY));
        assertTrue(AlertsScreen.dndOn(android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS));
        assertTrue(AlertsScreen.dndOn(android.app.NotificationManager.INTERRUPTION_FILTER_NONE));
    }

    @Test
    public void dndToggleDoesNotWriteRingerModeAndTileReadsCurrentState() {
        android.app.NotificationManager nm = (android.app.NotificationManager) a.getSystemService(android.content.Context.NOTIFICATION_SERVICE);
        android.media.AudioManager am = (android.media.AudioManager) a.getSystemService(android.content.Context.AUDIO_SERVICE);
        shadowOf(nm).setNotificationPolicyAccessGranted(true);
        nm.setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_ALL);
        am.setRingerMode(android.media.AudioManager.RINGER_MODE_VIBRATE);
        AlertsScreen s = openAlerts();
        assertTrue(s.isOn(AlertsScreen.VIBRATE));
        assertFalse(s.isOn(AlertsScreen.DND));
        s.tile(AlertsScreen.DND);
        assertEquals(android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY, nm.getCurrentInterruptionFilter());
        assertEquals(android.media.AudioManager.RINGER_MODE_VIBRATE, am.getRingerMode());
        assertTrue(s.isOn(AlertsScreen.DND));
        s.tile(AlertsScreen.DND);
        assertEquals(android.app.NotificationManager.INTERRUPTION_FILTER_ALL, nm.getCurrentInterruptionFilter());
        assertTrue(s.isOn(AlertsScreen.VIBRATE));
        nm.setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS);
        s.refreshSoundTiles();
        assertTrue(s.isOn(AlertsScreen.DND));
    }

    @Test
    public void alerts_everyStopReachable_upDownWrap_leftRightWrapTheTiles() {
        AlertsScreen s = openAlerts();
        assertSame(s.tiles.get(0), focus());
        assertEquals(3, s.alerts.size());
        assertNotNull(s.last);
        assertArrayEquals(new String[]{"", "Off", "Home"}, a.softKeyLabels());
        assertEquals(4, s.tiles.size());
        for (int i = 1; i <= 4; i++) {
            key(RIGHT);
            assertSame(s.tiles.get(i % 4), focus());
        }
        key(LEFT);
        assertSame(s.tiles.get(3), focus());
        key(RIGHT);
        List<View> col = new ArrayList<>();
        col.add(s.tiles.get(0));
        col.add(s.bright);
        col.addAll(s.alerts);
        col.add(s.last);
        walk(col);
        key(DOWN);
        key(DOWN);
        assertSame(s.alerts.get(0), focus());
        assertArrayEquals(new String[]{"", "Open", "Home"}, a.softKeyLabels());
        key(KeyEvent.KEYCODE_5); // digits do nothing here
        assertSame(s, a.top());
        key(KeyEvent.KEYCODE_BACK);
        assertTrue(a.top() instanceof HomeScreen);
        openAlerts();
        key(KeyEvent.KEYCODE_ENDCALL);
        assertTrue(a.top() instanceof HomeScreen);
        assertEquals(0, a.focusRescues);
    }

    @Test
    public void alerts_verticalRoundTripsReturnToTheSameQuickTile() {
        AlertsScreen s = openAlerts();
        key(RIGHT);
        key(RIGHT);
        View tile = s.tiles.get(2);
        assertSame(tile, focus());

        key(DOWN);
        assertSame(s.bright, focus());
        key(UP);
        assertSame(tile, focus());

        key(UP); // wrap to the bottom of the alerts column
        assertSame(s.last, focus());
        key(DOWN);
        assertSame(tile, focus());
    }

    @Test
    public void alerts_openWithoutAnIntentOrLaunchableAppExplainsTheFailure() {
        NotifListener.fake = List.of(Fixture.notif("com.example.backgroundonly", 50,
                "Background alert", "No launch target", 1));
        AlertsScreen s = openAlerts();
        assertEquals(1, s.alerts.size());
        key(DOWN);
        key(DOWN);
        assertSame(s.alerts.get(0), focus());

        key(OK);
        assertEquals("This alert can’t be opened",
                org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        assertSame(s, a.top());
        assertSame(s.alerts.get(0), focus());
        assertEquals(null, started());
    }

    @Test
    public void alerts_okRunsTheContentIntent_andGoesHome() {
        Intent target = new Intent("com.shomer.test.OPEN").setPackage(AppRules.MESSAGES);
        PendingIntent pi = PendingIntent.getActivity(ctx(), 7, target, PendingIntent.FLAG_IMMUTABLE);
        NotifListener.fake.add(0, sbn(AppRules.MESSAGES, 40, new Notification.Builder(ctx(), "c")
                .setContentTitle("Rivka").setContentText("Call me").setContentIntent(pi)
                .setSmallIcon(android.R.drawable.sym_def_app_icon).build(), 0));
        AlertsScreen s = openAlerts();
        key(DOWN);
        key(DOWN);
        assertEquals("Rivka", AlertsScreen.title(s.list.get(0)).toString());
        key(OK);
        Intent in = started();
        assertNotNull(in);
        assertEquals("com.shomer.test.OPEN", in.getAction());
        assertTrue(a.top() instanceof HomeScreen);
    }

    @Test
    public void alerts_dismissOne_thenClearAll_focusStaysOnScreen() {
        AlertsScreen s = openAlerts();
        key(DOWN);
        key(DOWN);
        key(DOWN); // second alert
        String gone = s.list.get(1).getKey();
        key(KeyEvent.KEYCODE_SOFT_LEFT);
        assertEquals(3, s.list.size());
        Fixture.hold(a, OK);
        assertTrue(a.top() instanceof Sheet);
        Sheet dismissSheet = (Sheet) a.top();
        assertEquals("Dismiss", dismissSheet.rows.get(dismissSheet.rows.size() - 1).text);
        // Use the real D-pad path; Fixture.key also drains the posted notification refresh.
        key(UP); // first row wraps to the final Dismiss row
        assertSame(dismissSheet.items.get(dismissSheet.items.size() - 1), focus());
        key(OK);
        assertEquals(2, NotifListener.fake.size());
        assertEquals(2, s.list.size());
        for (StatusBarNotification x : s.list) assertFalse(x.getKey().equals(gone));
        assertSame(s.alerts.get(1), focus());
        key(DOWN);
        assertSame(s.last, focus());
        assertArrayEquals(new String[]{"", "Clear", "Home"}, a.softKeyLabels());
        key(OK);
        assertEquals(0, s.list.size());
        assertNull(s.last);
        assertSame(s.bright, focus());
        walkUpDownStays(s);
        assertEquals(0, a.focusRescues);
    }

    @Test
    public void alerts_refreshDoesNotDismissAReplacementOnSoftLeftRelease() {
        assertAlertReplacementSurvivesRelease(KeyEvent.KEYCODE_SOFT_LEFT);
    }

    @Test
    public void alerts_menuAliasAlsoCannotDismissAReplacementOnRelease() {
        assertAlertReplacementSurvivesRelease(KeyEvent.KEYCODE_MENU);
    }

    private void assertAlertReplacementSurvivesRelease(int softLeft) {
        StatusBarNotification old = Fixture.notif("fixture.alert", 51, "Old fixture", "", 5);
        StatusBarNotification replacement = Fixture.notif("fixture.alert", 51, "New fixture", "", 1);
        assertEquals(old.getKey(), replacement.getKey());
        NotifListener.fake = new ArrayList<>(List.of(old));
        AlertsScreen s = openAlerts();
        key(DOWN);
        key(DOWN);
        assertSame(s.alerts.get(0), focus());

        a.dispatchKeyEvent(new KeyEvent(100, 100, KeyEvent.ACTION_DOWN, softLeft, 0));
        NotifListener.fake.set(0, replacement);
        s.reload();
        a.dispatchKeyEvent(new KeyEvent(100, 150, KeyEvent.ACTION_UP, softLeft, 0));
        Fixture.idle();
        assertEquals(1, NotifListener.fake.size());
        assertSame(replacement, NotifListener.fake.get(0));

        key(softLeft);
        assertEquals(1, NotifListener.fake.size());
        // A new explicit Dismiss action still works through hold-OK.
        Fixture.hold(a, OK);
        Sheet dismissSheet = (Sheet) a.top();
        assertEquals("Dismiss", dismissSheet.rows.get(dismissSheet.rows.size() - 1).text);
        dismissSheet.run(dismissSheet.rows.size() - 1);
        assertTrue(NotifListener.fake.isEmpty());
    }

    @Test
    public void alerts_staleSheetCannotSnoozeANewerPostUsingTheSameKey() {
        StatusBarNotification old = Fixture.notif("fixture.alert", 52, "Old fixture", "", 5);
        StatusBarNotification replacement = Fixture.notif("fixture.alert", 52, "New fixture", "", 1);
        assertEquals(old.getKey(), replacement.getKey());
        NotifListener.fake = new ArrayList<>(List.of(old));
        AlertsScreen s = openAlerts();
        s.actions(old);
        assertTrue(a.top() instanceof Sheet);
        Sheet sheet = (Sheet) a.top();
        assertEquals("Snooze 1 hour", sheet.rows.get(0).text);

        NotifListener.fake.set(0, replacement);
        sheet.run(0);
        assertSame(s, a.top());
        assertEquals(1, NotifListener.fake.size());
        assertSame(replacement, NotifListener.fake.get(0));
    }

    void walkUpDownStays(AlertsScreen s) {
        key(DOWN);
        assertSame(s.tiles.get(0), focus());
        key(UP);
        assertSame(s.bright, focus());
    }

    @Test
    public void alerts_holdOk_actionsSheet_replyGoesThroughRemoteInput() {
        Intent replyIntent = new Intent("com.shomer.test.REPLY");
        PendingIntent rpi = PendingIntent.getBroadcast(ctx(), 9, replyIntent, PendingIntent.FLAG_MUTABLE);
        RemoteInput ri = new RemoteInput.Builder("reply_text").setLabel("Reply").build();
        Notification.Action reply = new Notification.Action.Builder(null, "Reply", rpi).addRemoteInput(ri).build();
        PendingIntent mpi = PendingIntent.getBroadcast(ctx(), 10, new Intent("com.shomer.test.READ"), PendingIntent.FLAG_IMMUTABLE);
        Notification.Action read = new Notification.Action.Builder(null, "Mark as read", mpi).build();
        NotifListener.fake.add(0, sbn(AppRules.MESSAGES, 41, new Notification.Builder(ctx(), "c")
                .setContentTitle("Dovid").setContentText("Coming?").addAction(reply).addAction(read)
                .setSmallIcon(android.R.drawable.sym_def_app_icon).build(), 0));
        openAlerts();
        key(DOWN);
        key(DOWN);
        Fixture.hold(a, OK);
        assertTrue(a.top() instanceof Sheet);
        Sheet sh = (Sheet) a.top();
        assertEquals("Reply", sh.rows.get(0).text);
        assertEquals("Mark as read", sh.rows.get(1).text);
        assertEquals("Snooze 1 hour", sh.rows.get(2).text);
        assertEquals("Dismiss", sh.rows.get(3).text);
        walk(sh.items);
        key(OK); // Reply
        assertTrue(a.top() instanceof TextEntry);
        typeLater(9, 9, 9); // Y
        typeLater(3, 3); // e
        typeLater(7, 7, 7, 7); // s
        key(OK); // Send
        assertTrue(a.top() instanceof AlertsScreen);
        List<Intent> sent = shadowOf(ctx()).getBroadcastIntents();
        Intent got = null;
        for (Intent i : sent) if ("com.shomer.test.REPLY".equals(i.getAction())) got = i;
        assertNotNull("reply not sent", got);
        Bundle res = RemoteInput.getResultsFromIntent(got);
        assertNotNull(res);
        assertEquals("Yes", res.getCharSequence("reply_text").toString());
        assertEquals(0, a.focusRescues);
    }

    @Test
    public void alerts_withoutAccess_offerShomerSettings_neverStockSettings() {
        NotifListener.fakeAccess = false;
        AlertsScreen s = openAlerts();
        assertFalse(s.access);
        assertEquals(0, s.alerts.size());
        assertNotNull(s.last);
        key(DOWN);
        key(DOWN);
        assertSame(s.last, focus());
        assertArrayEquals(new String[]{"", "Open", "Home"}, a.softKeyLabels());
        key(OK);
        Intent in = started();
        assertNotNull(in);
        assertEquals(AppRules.SETTINGS, in.getComponent() != null ? in.getComponent().getPackageName() : in.getPackage());
        assertEquals(0, a.focusRescues);
    }

    @Test
    public void alerts_accessChangeDoesNotFocusClearAllInPlaceOfSettings() {
        NotifListener.fakeAccess = false;
        AlertsScreen s = openAlerts();
        key(DOWN);
        key(DOWN);
        assertSame(s.last, focus());

        NotifListener.fakeAccess = true;
        s.reload();
        assertFalse(s.list.isEmpty());
        assertNotNull(s.last);
        assertSame(s.bright, focus());
        int count = s.list.size();
        key(OK);
        assertEquals(count, s.list.size());
        assertSame(s, a.top());
    }

    @Test
    public void alerts_codeDetection() {
        assertEquals("482 913", AlertsScreen.code("Bank", "Your verification code is 482913"));
        assertEquals("482 913", AlertsScreen.code("Your code", "482-913 expires in 5 min"));
        assertEquals("7731", AlertsScreen.code("Login code", "7731"));
        assertNull(AlertsScreen.code("Dovid", "See you at 1830"));
        assertNull(AlertsScreen.code("Code review", "no numbers here"));
    }

    @Test
    public void badges_followTheAlerts() {
        HomeScreen h = (HomeScreen) a.top();
        App messages = h.dockApps.get(1);
        assertEquals(2, messages.badge);
        assertEquals(messages.label + ", 2 notifications", h.dockItems.get(1).getContentDescription());
        NotifListener.dismiss(NotifListener.fake.get(1).getKey());
        Fixture.idle();
        assertEquals(1, messages.badge);
        assertEquals(messages.label + ", 1 notification", h.dockItems.get(1).getContentDescription());
        NotifListener.fake.clear();
        a.model.badges();
        Fixture.idle();
        assertEquals(0, messages.badge);
        assertEquals(messages.label, h.dockItems.get(1).getContentDescription());
    }

    @Test
    public void brightnessNeverWritesFromAnUnknownLevelButStillStepsFromAValidRead() {
        AppOpsManager permissions = a.getSystemService(AppOpsManager.class);
        shadowOf(permissions).setMode(AppOpsManager.OPSTR_WRITE_SETTINGS, Process.myUid(),
                a.getPackageName(), AppOpsManager.MODE_ALLOWED);
        assertTrue("synthetic write grant required to test the read gate", Settings.System.canWrite(a));
        Settings.System.putInt(a.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC);
        Settings.System.putString(a.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, null);

        AlertsScreen alerts = openAlerts();
        assertTrue(Float.isNaN(alerts.brightness()));
        assertEquals("Brightness unavailable", alerts.bright.getContentDescription());
        alerts.stepBrightness(1);
        assertNull(Settings.System.getString(a.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS));
        assertEquals(Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
                Settings.System.getInt(a.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, -1));

        Settings.System.putInt(a.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 100);
        a.close();
        alerts = openAlerts();
        assertEquals("Brightness, 39%", alerts.bright.getContentDescription());
        alerts.stepBrightness(1);
        assertEquals(126, Settings.System.getInt(a.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1));
        assertEquals(Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
                Settings.System.getInt(a.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, -1));
        assertEquals("Brightness, 49%", alerts.bright.getContentDescription());
    }

    @Test
    public void alerts_haveNoFlashlightTile() {
        AlertsScreen alerts = openAlerts();
        List<String> names = new ArrayList<>();
        for (View tile : alerts.tiles) names.add(String.valueOf(tile.getContentDescription()).split(",")[0]);
        assertEquals(List.of("Wi-Fi", "Bluetooth", "Vibrate", "DND"), names);
    }

    @Test
    public void wifiTile_okSwitchesIt_holdOkOpensItsPage() {
        android.net.wifi.WifiManager wifi = (android.net.wifi.WifiManager) a.getApplicationContext()
                .getSystemService(android.content.Context.WIFI_SERVICE);
        wifi.setWifiEnabled(true);
        AlertsScreen alerts = openAlerts();
        assertSame(alerts.tiles.get(AlertsScreen.WIFI), focus());
        while (shadowOf(a).getNextStartedActivity() != null) { /* only what the tile starts */ }
        assertTrue(alerts.isOn(AlertsScreen.WIFI));
        assertEquals("Off", alerts.keys()[1]);

        key(OK);
        assertFalse(wifi.isWifiEnabled());
        assertFalse(alerts.isOn(AlertsScreen.WIFI));
        assertEquals("Wi-Fi, Off", alerts.tiles.get(AlertsScreen.WIFI).getContentDescription());
        assertEquals("On", alerts.keys()[1]);
        key(OK);
        assertTrue(wifi.isWifiEnabled());
        assertTrue(alerts.isOn(AlertsScreen.WIFI));
        assertNull("a press opens nothing", shadowOf(a).getNextStartedActivity());

        Fixture.hold(a, OK);
        assertTrue("a hold does not switch it", wifi.isWifiEnabled());
        Intent page = shadowOf(a).getNextStartedActivity();
        assertNotNull(page);
        assertEquals(Settings.ACTION_WIFI_SETTINGS, page.getAction());
        assertEquals(AppRules.SETTINGS, page.getPackage());
        assertNull("one page only", shadowOf(a).getNextStartedActivity());
    }

    @Test
    public void alertsDistinguishUnavailableFromSuccessfulEmptyAndRecover() {
        List<StatusBarNotification> original = NotifListener.fake;
        NotifListener originalLive = NotifListener.live;
        try {
            NotifListener.fake = null;
            NotifListener.live = null;
            AlertsScreen screen = openAlerts();
            assertEquals(0, screen.alerts.size());
            assertNull(screen.last);
            ArrayList<View> text = new ArrayList<>();
            screen.view.findViewsWithText(text, "Alerts are unavailable", View.FIND_VIEWS_WITH_TEXT);
            assertEquals(1, text.size());
            text.clear();
            screen.view.findViewsWithText(text, "No alerts", View.FIND_VIEWS_WITH_TEXT);
            assertTrue(text.isEmpty());

            NotifListener.fake = new ArrayList<>();
            screen.reload();
            assertEquals(0, screen.alerts.size());
            assertNull(screen.last);
            screen.view.findViewsWithText(text, "No alerts", View.FIND_VIEWS_WITH_TEXT);
            assertEquals(1, text.size());

            NotifListener.fake = original;
            screen.reload();
            assertEquals(original.size(), screen.alerts.size());
        } finally {
            NotifListener.fake = original;
            NotifListener.live = originalLive;
        }
    }

    static StatusBarNotification sbn(String pkg, int id, Notification n, int minutesAgo) {
        long t = HomeScreen.fixedNow - minutesAgo * 60_000L;
        return new StatusBarNotification(pkg, pkg, id, null, 10000 + id, 0, 0, n, Process.myUserHandle(), t);
    }

    // ---- Settings ----------------------------------------------------------------------------------------------

    SettingsScreen openSettings() {
        Fixture.hold(a, KeyEvent.KEYCODE_SOFT_RIGHT);
        assertTrue(a.top() instanceof SettingsScreen);
        return (SettingsScreen) a.top();
    }

    @Test
    public void settings_walkCrossesBothPagesAndWraps() {
        SettingsScreen s = openSettings();
        assertEquals(0, s.page);
        assertSame(s.items.get(0), focus());
        assertArrayEquals(new String[]{"Close", "Change", ""}, a.softKeyLabels());
        int p0 = s.items.size();
        assertEquals(8, p0); // three selectable card styles; no location setting
        for (int i = 1; i < p0; i++) {
            key(DOWN);
            assertSame(s.items.get(i), focus());
        }
        key(DOWN);
        assertEquals(1, s.page);
        assertEquals(4, s.items.size());
        assertSame(s.items.get(0), focus());
        for (int i = 1; i < 4; i++) key(DOWN);
        assertSame(s.items.get(3), focus());
        key(DOWN);
        assertEquals(0, s.page);
        assertSame(s.items.get(0), focus());
        key(UP);
        assertEquals(1, s.page);
        assertSame(s.items.get(3), focus());
        key(KeyEvent.KEYCODE_BACK);
        assertTrue(a.top() instanceof HomeScreen);
        assertEquals(0, a.focusRescues);
    }

    @Test
    public void settings_directActivationChangesClickedRowAndUpdatesItsSpokenValue() {
        SettingsScreen s = openSettings();
        assertSame(s.items.get(0), focus());
        View card = s.items.get(1);
        assertEquals("Home card, Next zman", card.getContentDescription().toString());

        card.performClick();
        assertEquals(1, a.prefs.getInt(HomeScreen.CARD_KEY, 0));
        assertFalse(a.prefs.getBool(SettingsScreen.CLOCK_BOLD, false));
        assertEquals("Home card, Off", card.getContentDescription().toString());
    }

    @Test
    public void settings_clickingAnotherSettingCannotConfirmTheFocusedReset() {
        SettingsScreen s = openSettings();
        a.prefs.putString("review-synthetic-sentinel", "kept");
        key(UP);
        assertEquals("Reset Home", s.focused().label);
        key(OK);
        assertTrue(s.resetArmed);

        s.items.get(2).performClick(); // Soft keys, not the still D-pad-focused Reset.
        assertFalse(s.resetArmed);
        assertEquals("kept", a.prefs.getString("review-synthetic-sentinel", ""));
        assertTrue(a.prefs.getBool(SettingsScreen.SOFT_KEYS, false));
        assertSame(s, a.top());
    }

    @Test
    public void leavingTheLauncherCancelsAnArmedReset() {
        SettingsScreen settings = openSettings();
        a.prefs.putString("review-synthetic-sentinel", "kept");
        key(UP);
        assertEquals("Reset Home", settings.focused().label);
        key(OK);
        assertTrue(settings.resetArmed);

        controller.pause().stop().start().resume();
        Fixture.idle();

        assertSame(settings, a.top());
        assertFalse(settings.resetArmed);
        assertEquals("Reset Home", settings.focused().label);
        key(OK);
        assertTrue(settings.resetArmed);
        assertEquals("kept", a.prefs.getString("review-synthetic-sentinel", ""));
    }

    @Test
    public void alertsRefreshUpdatesCivilAndHebrewHeadersAcrossSyntheticMidnight() {
        TimeZone previous = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        try {
            AlertsScreen alerts = openAlerts();
            LinearLayout header = (LinearLayout) ((LinearLayout) alerts.view).getChildAt(0);
            TextView civil = (TextView) header.getChildAt(0);
            TextView hebrew = (TextView) header.getChildAt(1);

            alerts.refreshHeader(java.time.Instant.parse("2026-12-02T23:59:00Z").toEpochMilli());
            assertEquals("Wed, Dec 2", civil.getText().toString());
            String yesterday = hebrew.getText().toString();

            alerts.refreshHeader(java.time.Instant.parse("2026-12-03T00:00:00Z").toEpochMilli());
            assertEquals("Thu, Dec 3", civil.getText().toString());
            assertFalse(yesterday.equals(hebrew.getText().toString()));
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    @Test
    public void settings_leftRightAndOkChangeValues() {
        SettingsScreen s = openSettings();
        key(RIGHT); // Clock style: Bold
        assertTrue(a.prefs.getBool(SettingsScreen.CLOCK_BOLD, false));
        key(LEFT);
        assertFalse(a.prefs.getBool(SettingsScreen.CLOCK_BOLD, false));
        key(OK);
        assertTrue(a.prefs.getBool(SettingsScreen.CLOCK_BOLD, false));
        key(DOWN); // Home card
        key(RIGHT);
        assertEquals(1, a.prefs.getInt(HomeScreen.CARD_KEY, 0));
        key(RIGHT);
        assertEquals(0, a.prefs.getInt(HomeScreen.CARD_KEY, 0));
        key(DOWN); // Zmanim style
        key(DOWN); // Home apps
        key(DOWN); // App pages
        key(RIGHT);
        assertEquals(AppsScreen.BIG, a.prefs.getInt(AppsScreen.VIEW_KEY, 0));
        key(LEFT);
        key(LEFT);
        assertEquals(AppsScreen.LIST, a.prefs.getInt(AppsScreen.VIEW_KEY, 0));
        // page 2: Soft keys hide the bar at once
        for (int i = 0; i < 6; i++) key(DOWN);
        assertEquals(1, s.page);
        assertEquals("Soft keys", s.focused().label);
        key(RIGHT);
        assertEquals(View.GONE, a.skBar.getVisibility());
        key(RIGHT);
        assertEquals(View.VISIBLE, a.skBar.getVisibility());
        // Reset asks once
        key(DOWN);
        assertEquals("Reset Home", s.focused().label);
        assertArrayEquals(new String[]{"Close", "Reset", ""}, a.softKeyLabels());
        key(OK);
        assertTrue(s.resetArmed);
        key(UP); // walking away disarms it
        assertFalse(s.resetArmed);
        assertEquals(0, a.focusRescues);
    }

    @Test
    public void staleHomeOptionsCannotRemoveTheLastAvailableShortcut() {
        Fixture.hold(a, OK);
        assertTrue(a.top() instanceof OptionsSheet);
        assertStaleRemoveKeepsLastVisibleShortcut((Sheet) a.top());
    }

    @Test
    public void staleSettingsHomeOptionsCannotRemoveTheLastAvailableShortcut() {
        a.open(new ListScreen.Dock());
        key(OK);
        assertTrue(a.top() instanceof Sheet);
        assertStaleRemoveKeepsLastVisibleShortcut((Sheet) a.top());
    }

    private void assertStaleRemoveKeepsLastVisibleShortcut(Sheet sheet) {
        App keep = sheet.icon;
        assertNotNull(keep);
        int remove = rowOf(sheet, "Remove from home");
        assertTrue(remove >= 0);
        List<String> before = new ArrayList<>(a.model.arrange.dock);
        Arrange savedBefore = new Arrange();
        a.prefs.load(savedBefore);

        for (App current : a.model.dock()) {
            if (!current.key.equals(keep.key)) a.model.apps.remove(current.key);
        }
        a.model.notifyChanged();
        assertEquals(List.of(keep), a.model.dock());
        assertSame(sheet, a.top());

        sheet.items.get(remove).performClick();
        Fixture.idle();

        assertEquals(List.of(keep), a.model.dock());
        assertEquals(before, a.model.arrange.dock);
        Arrange savedAfter = new Arrange();
        a.prefs.load(savedAfter);
        assertEquals(savedBefore.dock, savedAfter.dock);
        assertNull(started());
    }

    @Test
    public void returningShortcutDoesNotStealFocusFromAddWhileItStillExists() {
        List<App> original = new ArrayList<>(a.model.dock());
        assertEquals(4, original.size());
        App third = original.get(2), fourth = original.get(3);
        a.model.apps.remove(third.key);
        a.model.apps.remove(fourth.key);
        a.model.notifyChanged();
        ListScreen.Dock dock = new ListScreen.Dock();
        a.open(dock);
        key(DOWN);
        key(DOWN);
        View oldAdd = focus();
        assertEquals("Add an app", oldAdd.getContentDescription());

        a.model.apps.put(third.key, third);
        a.model.notifyChanged();
        Fixture.idle();

        View newAdd = dock.items.get(dock.items.size() - 1);
        assertNotSame(oldAdd, newAdd);
        assertSame(newAdd, focus());
        assertEquals("Add an app", newAdd.getContentDescription());
        assertNull(dock.rows.get(dock.rows.size() - 1).app);
        key(OK);
        assertTrue(a.top() instanceof ListScreen.Pick);
        assertNull(started());
    }

    @Test
    public void fullDockFallsBackToAnAppWhenAddIsNoLongerAvailable() {
        List<App> original = new ArrayList<>(a.model.dock());
        assertEquals(4, original.size());
        App fourth = original.get(3);
        a.model.apps.remove(fourth.key);
        a.model.notifyChanged();
        ListScreen.Dock dock = new ListScreen.Dock();
        a.open(dock);
        for (int i = 0; i < 3; i++) key(DOWN);
        assertEquals("Add an app", focus().getContentDescription());

        a.model.apps.put(fourth.key, fourth);
        a.model.notifyChanged();
        Fixture.idle();

        assertEquals(4, dock.items.size());
        assertSame(dock.items.get(3), focus());
        assertSame(fourth, dock.rows.get(3).app);
        assertNull(started());
    }

    @Test
    public void settings_homeApps_moveRemoveAndAddBack() {
        openSettings();
        for (int i = 0; i < 3; i++) key(DOWN); // Home apps
        key(OK);
        assertTrue(a.top() instanceof ListScreen.Dock);
        ListScreen.Dock d = (ListScreen.Dock) a.top();
        assertEquals(4, d.items.size()); // full: no Add row
        assertEquals("4 of 4", d.meta());
        walk(d.items);
        key(OK); // Phone
        Sheet sh = (Sheet) a.top();
        assertEquals(rowOf(sh, "Move up"), -1);
        key(OK); // Move down
        assertEquals(AppRules.MESSAGES, a.model.dock().get(0).pkg);
        assertEquals(AppRules.PHONE, a.model.dock().get(1).pkg);
        assertSame(d, a.top());
        // The options sheet closes before the move is saved. Focus must follow Phone
        // after the resulting refill instead of remaining on the old index (Messages).
        assertSame(d.items.get(1), focus());
        key(OK);
        Sheet reopened = (Sheet) a.top();
        assertEquals(AppRules.PHONE, reopened.icon.pkg);
        key(KeyEvent.KEYCODE_BACK);
        assertSame(d.items.get(1), focus());
        // remove Calendar
        key(UP); key(UP);
        Sheet r = (Sheet) (open(OK));
        int rm = rowOf(r, "Remove from home");
        for (int i = 0; i < rm; i++) key(DOWN);
        key(OK);
        assertEquals(3, a.model.dock().size());
        assertEquals(4, d.items.size()); // three apps + Add an app
        assertEquals("Add an app", d.rows.get(3).text);
        // add it back through the picker
        key(UP); key(DOWN);
        while (d.items.indexOf(focus()) != 3) key(DOWN);
        key(OK);
        assertTrue(a.top() instanceof ListScreen.Pick);
        ListScreen.Pick p = (ListScreen.Pick) a.top();
        walk(p.items);
        int cal = -1;
        for (int i = 0; i < p.rows.size(); i++) if (p.rows.get(i).app.pkg.equals(AppRules.CALENDAR)) cal = i;
        for (int i = 0; i < cal; i++) key(DOWN);
        key(OK);
        assertSame(d, a.top());
        assertEquals(4, a.model.dock().size());
        assertEquals(AppRules.CALENDAR, a.model.dock().get(3).pkg);
        assertEquals(0, a.focusRescues);
    }

    Screen open(int code) {
        key(code);
        return a.top();
    }

    @Test
    public void settings_hiddenApps_showBringsItBack() {
        App calc = null;
        for (App x : a.model.reachable()) if (x.label.equals("Calculator")) calc = x;
        assertTrue(a.model.arrange.hide(calc.key));
        a.model.save();
        openSettings();
        for (int i = 0; i < 5; i++) key(DOWN); // Hidden apps
        assertEquals("1 hidden", ((android.widget.TextView) ((android.view.ViewGroup) focus()).getChildAt(3)).getText().toString());
        key(OK);
        ListScreen.Hidden h = (ListScreen.Hidden) a.top();
        assertEquals(1, h.items.size());
        assertArrayEquals(new String[]{"Back", "Show", ""}, a.softKeyLabels());
        key(OK);
        assertEquals(0, a.model.hidden().size());
        assertEquals(0, h.items.size());
        assertArrayEquals(new String[]{"Back", "", ""}, a.softKeyLabels());
        for (int d : new int[]{UP, DOWN, LEFT, RIGHT}) key(d);
        key(KeyEvent.KEYCODE_BACK);
        assertTrue(a.top() instanceof SettingsScreen);
        assertEquals(0, a.focusRescues);
    }

    // ---- shots ---------------------------------------------------------------------------------------------------

    @Test
    public void shots() throws Exception {
        openAlerts();
        Fixture.shot(a, "alerts-1x");
        assertEquals("after alerts-1x", 0, a.focusRescues);
        key(DOWN);
        key(DOWN);
        Fixture.hold(a, OK);
        Fixture.shot(a, "alert-actions-1x");
        assertEquals("after alert-actions-1x", 0, a.focusRescues);
        key(KeyEvent.KEYCODE_SOFT_LEFT);
        assertEquals("after closing actions", 0, a.focusRescues);
        a.home();
        Fixture.idle();
        assertEquals("after home", 0, a.focusRescues);
        Fixture.hold(a, OK);
        Fixture.shot(a, "dock-options-1x");
        assertEquals("after dock-options-1x", 0, a.focusRescues);
        key(OK);
        key(RIGHT);
        Fixture.shot(a, "dock-move-1x");
        assertEquals("after dock-move-1x", 0, a.focusRescues);
        key(KeyEvent.KEYCODE_BACK);
        Fixture.hold(a, OK);
        for (int i = 0; i < rowOf((Sheet) a.top(), "Rename"); i++) key(DOWN);
        key(OK);
        Fixture.shot(a, "rename-1x");
        assertEquals("after rename-1x", 0, a.focusRescues);
        key(KeyEvent.KEYCODE_SOFT_LEFT);
        a.prefs.putInt(AppsScreen.VIEW_KEY, AppsScreen.GRID);
        key(KeyEvent.KEYCODE_SOFT_RIGHT);
        Fixture.hold(a, OK);
        key(OK);
        key(RIGHT);
        Fixture.shot(a, "apps-move-1x");
        assertEquals("after apps-move-1x", 0, a.focusRescues);
        a.home();
        Fixture.idle();
        openSettings();
        Fixture.shot(a, "settings-1x");
        assertEquals("after settings-1x", 0, a.focusRescues);
        for (int i = 0; i < 7; i++) key(DOWN);
        Fixture.shot(a, "settings-p2-1x");
        assertEquals("after settings-p2-1x", 0, a.focusRescues);
        a.home();
        Fixture.idle();
        openSettings();
        for (int i = 0; i < 2; i++) key(DOWN);
        key(OK);
        Fixture.shot(a, "home-apps-1x");
        assertEquals("after home-apps-1x", 0, a.focusRescues);
        a.home();
        Fixture.idle();
        NotifListener.fakeAccess = false;
        openAlerts();
        Fixture.shot(a, "alerts-off-1x");
        assertEquals("after alerts-off-1x", 0, a.focusRescues);
        assertEquals(0, a.focusRescues);
    }
}
