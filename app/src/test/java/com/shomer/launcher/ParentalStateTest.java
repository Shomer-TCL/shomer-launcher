package com.shomer.launcher;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.database.MatrixCursor;
import android.view.KeyEvent;
import org.json.JSONException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "w240dp-h320dp-mdpi")
public class ParentalStateTest {
    static MatrixCursor row(Object enabled, Object packages, Object revision) {
        MatrixCursor c = new MatrixCursor(ParentalState.COLUMNS);
        c.addRow(new Object[]{enabled, packages, revision});
        return c;
    }
    static ParentalState.Read state(int enabled, String packages, long revision) throws JSONException {
        try (MatrixCursor c = row(enabled, packages, revision)) { return ParentalState.decode(c); }
    }

    @Test public void exactTypedSchemaAndEssentials() throws Exception {
        ParentalState.Read r = state(1, "[\"com.example.app\",\"com.shomer.phone\",\"com.shomer.store\",\"com.shomer.settings\",\"com.shomer.messages\",\"com.shomer.launcher\"]", 12);
        assertEquals(ParentalState.Status.READY, r.status);
        assertEquals("Messages can be blocked", java.util.Set.of("com.example.app", "com.shomer.messages"), r.blocked);
        assertEquals(12L, r.revision);
        assertEquals(ParentalState.Status.UNAVAILABLE, ParentalState.decode(null).status);
        assertEquals(ParentalState.Status.UNAVAILABLE, ParentalState.decode(row(2, "[]", 3)).status);
        assertEquals(ParentalState.Status.UNAVAILABLE, ParentalState.decode(row("1", "[]", 3)).status);
        assertEquals(ParentalState.Status.UNAVAILABLE, ParentalState.decode(row(1, "[]", -1)).status);
        assertEquals(ParentalState.Status.UNAVAILABLE, ParentalState.decode(row(1, null, 3)).status);
        try {
            state(1, "[\"not a package\"]", 13);
            fail("malformed package accepted");
        } catch (JSONException expected) {}
        assertTrue(state(0, "[\"com.example.app\"]", 14).blocked.isEmpty());
    }

    @Test public void lastKnownRestrictionsSurviveFailureAndProcessRecreation() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        ParentalState a = new ParentalState(c);
        assertFalse(a.unavailableState());
        assertFalse(a.knownState()); // legacy installation; not proof of an enabled/disabled provider
        a.accept(state(1, "[\"com.example.app\"]", 1));
        assertTrue(a.blocked("com.example.app"));
        a.accept(ParentalState.unavailable());
        assertTrue(a.unavailableState());
        assertTrue(a.blocked("com.example.app"));
        a.accept(ParentalState.legacy()); // a previously known provider's disappearance isn't an off response
        assertTrue(a.blocked("com.example.app"));
        ParentalState recreated = new ParentalState(c);
        assertTrue(recreated.unavailableState());
        assertTrue(recreated.blocked("com.example.app"));
        recreated.accept(state(0, "[]", 2));
        assertFalse(recreated.unavailableState());
        assertFalse(recreated.blocked("com.example.app"));
    }

    @Test public void installedModernStoreWithoutItsAuthorityIsNotLegacy() {
        Context c = RuntimeEnvironment.getApplication();
        android.content.pm.PackageInfo info = new android.content.pm.PackageInfo();
        info.packageName = AppRules.STORE;
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.applicationInfo.packageName = AppRules.STORE;
        info.setLongVersionCode(4);
        shadowOf(c.getPackageManager()).installPackage(info);
        assertEquals(ParentalState.Status.LEGACY, ParentalState.availability(c).status);
        info.setLongVersionCode(5);
        shadowOf(c.getPackageManager()).installPackage(info);
        assertEquals(ParentalState.Status.UNAVAILABLE, ParentalState.availability(c).status);
    }

    @Test public void coldUnknownIsLabelledWithoutInventingBlockAll() {
        ParentalState a = new ParentalState(RuntimeEnvironment.getApplication());
        a.accept(ParentalState.unavailable());
        assertTrue(a.unavailableState());
        assertFalse(a.knownState());
        assertFalse(a.blocked("com.example.app"));
        a.accept(ParentalState.legacy()); // confirmed genuine old/absent after generic temporary failure
        assertFalse(a.unavailableState());
        a.accept(ParentalState.modernUnavailable());
        a.accept(ParentalState.legacy()); // observed modern producer disappeared: not off
        assertTrue(a.unavailableState());
    }

    /** Store 0.1.5 puts blocked and only-in-the-car apps in the one list this reads; Home needs no difference. */
    @Test public void blockedAndOnlyCarAppsAreNowhereNotEvenAmongTheHiddenOnes() throws Exception {
        Fixture.installAll();
        Context c = RuntimeEnvironment.getApplication();
        Model m = new Model(c, new Prefs(c));
        assertNotNull(m.byPkg("com.shomer.music"));
        m.applyParental(state(1, "[\"com.shomer.email\",\"com.shomer.music\"]", 7));
        assertNull(m.byPkg("com.shomer.music"));
        assertNull(m.byPkg("com.shomer.email"));
        assertNotNull(m.byPkg("com.shomer.gallery"));
        for (App a : m.hidden()) assertFalse(m.blocked(a.pkg));
        m.applyParental(state(0, "[]", 8));
        assertNotNull(m.byPkg("com.shomer.music"));
        assertNotNull(m.byPkg("com.shomer.email"));
    }

    @Test public void parentalRefreshRemovesExactAppAndRestoresSavedDockAndDrawer() throws Exception {
        Fixture.installAll();
        Fixture.mockupTime();
        org.robolectric.android.controller.ActivityController<HomeActivity> controller = Fixture.start();
        HomeActivity a = controller.get();
        try {
            App calendar = a.model.byPkg(AppRules.CALENDAR);
            App email = a.model.byPkg("com.shomer.email");
            assertNotNull(calendar);
            assertNotNull(email);
            assertTrue(a.model.dock().contains(calendar));
            HomeScreen h = (HomeScreen) a.top();
            Fixture.key(a, KeyEvent.KEYCODE_SOFT_RIGHT);
            AppsScreen drawer = (AppsScreen) a.top();
            int emailIndex = drawer.shown.indexOf(email);
            assertTrue(emailIndex >= 0);
            drawer.go(emailIndex);
            Fixture.hold(a, KeyEvent.KEYCODE_DPAD_CENTER);
            assertTrue(a.top() instanceof OptionsSheet);
            a.model.applyParental(state(1, "[\"com.shomer.calendar\",\"com.shomer.email\",\"com.shomer.phone\"]", 1));
            assertSame(drawer, a.top()); // an options sheet for a newly blocked app closes
            assertNull(a.model.byPkg(AppRules.CALENDAR));
            assertNull(a.model.byPkg("com.shomer.email"));
            assertNotNull(a.model.byPkg(AppRules.PHONE));
            assertFalse(a.model.dock().contains(calendar));
            assertTrue(a.model.arrange.dock.contains(calendar.key)); // never delete the saved layout
            assertFalse(drawer.shown.contains(email));
            assertNotNull(Fixture.focused(a));
            assertFalse(Launch.app(a, email)); // stale retained App instance must not launch
            assertNull(shadowOf(a).getNextStartedActivity());
            a.model.applyParental(ParentalState.unavailable());
            assertFalse(drawer.shown.contains(email));
            a.model.applyParental(state(0, "[]", 2));
            assertTrue(a.model.dock().contains(calendar));
            assertTrue(drawer.shown.contains(email));
            assertNotNull(Fixture.focused(a));
            Fixture.key(a, KeyEvent.KEYCODE_BACK);
            assertSame(h, a.top());
        } finally {
            controller.pause().stop().destroy();
            HomeScreen.fixedNow = 0;
        }
    }
}
