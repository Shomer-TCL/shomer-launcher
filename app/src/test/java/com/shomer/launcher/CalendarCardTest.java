package com.shomer.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.view.KeyEvent;
import android.view.View;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.time.LocalDate;
import java.util.ArrayList;

/** 0.1.3: the home zmanim card shows the Calendar app's zmanim, place and names; Home controls visibility and presentation, not Calendar data. */
@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "w240dp-h320dp-mdpi")
public class CalendarCardTest {
    HomeActivity a;
    static final int UP = KeyEvent.KEYCODE_DPAD_UP, DOWN = KeyEvent.KEYCODE_DPAD_DOWN,
            LEFT = KeyEvent.KEYCODE_DPAD_LEFT, RIGHT = KeyEvent.KEYCODE_DPAD_RIGHT, OK = KeyEvent.KEYCODE_DPAD_CENTER;

    @After
    public void tearDown() {
        HomeScreen.fixedNow = 0;
        NotifListener.fake = null;
    }

    HomeScreen home() { return (HomeScreen) a.top(); }

    void key(int c) { Fixture.key(a, c); }

    /** The mockup's phone and moment (Friday Dec 4 2026, 11:24 AM, New York) with the Calendar's zmanim. */
    HomeScreen startWithCalendar() {
        Fixture.installAll();
        Fixture.mockupScene();
        a = Fixture.start().get();
        return home();
    }

    /** The same phone without the Calendar's zmanim provider. */
    HomeScreen startWithoutProvider() {
        Fixture.installAll();
        Fixture.mockupTime();
        a = Fixture.start().get();
        return home();
    }

    static void installCalendarPackage() {
        PackageInfo p = new PackageInfo();
        p.packageName = AppRules.CALENDAR;
        p.applicationInfo = new ApplicationInfo();
        p.applicationInfo.packageName = AppRules.CALENDAR;
        shadowOf(RuntimeEnvironment.getApplication().getPackageManager()).installPackage(p);
    }

    String title(HomeScreen h) { return h.cardTitle.getText().toString(); }

    @Test
    public void cardShowsTheCalendarsNextZmanItsPlaceAndItsTimeText() {
        HomeScreen h = startWithCalendar();
        assertEquals(View.VISIBLE, h.card.getVisibility());
        assertEquals("Candle lighting", title(h));
        assertEquals("Brooklyn (Boro Park)", h.cardSub.getText().toString());
        assertEquals("4:12 PM", h.cardAt.getText().toString());
        assertEquals("in 4h 48m", h.cardIn.getText().toString());
        assertEquals(View.GONE, h.cardMsg.getVisibility());
        assertEquals(String.valueOf(Icon.LOCAL_FIRE_DEPARTMENT), h.cardIcon.getText().toString());
        assertTrue(FakeCalendarZmanim.asked.contains("/date/2026-12-04"));
        assertTrue(h.card.getContentDescription().toString().startsWith("Candle lighting, 4:12 PM"));
    }

    @Test
    public void leftRightOnTheCardStepThroughAllTheCalendarsZmanim() {
        HomeScreen h = startWithCalendar();
        key(UP);
        assertSame(h.card, Fixture.focused(a));
        key(RIGHT);
        assertEquals("Sunset (Shkiah)", title(h));
        assertEquals("Brooklyn (Boro Park)", h.cardSub.getText().toString());
        assertFalse(h.card.getContentDescription().toString().contains("3/4"));
        key(RIGHT);
        assertEquals("Nightfall 72 min", title(h));
        key(RIGHT); // the last: stays, and does not leave Home
        assertEquals("Nightfall 72 min", title(h));
        assertSame(h, a.top());
        for (int i = 0; i < 3; i++) key(LEFT);
        assertEquals("Sunrise (Netz)", title(h));
        assertEquals("earlier", h.cardIn.getText().toString());
        key(LEFT); // the first: stays on Home (no Alerts)
        assertSame(h, a.top());
        assertEquals("Sunrise (Netz)", title(h));
        key(DOWN); // leaving the card goes back to the next zman
        assertSame(h.dockItems.get(0), Fixture.focused(a));
        assertEquals("Candle lighting", title(h));
        assertEquals("Brooklyn (Boro Park)", h.cardSub.getText().toString());
    }

    @Test
    public void okOnTheCardOpensTheCalendarsZmanimScreenOnThatDay() {
        HomeScreen h = startWithCalendar();
        key(UP);
        assertSame(h.card, Fixture.focused(a));
        key(OK);
        Intent i = shadowOf(a).getNextStartedActivity();
        if (i == null) i = shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity();
        assertNotNull(i);
        assertEquals(CalendarZmanim.ACTION_ZMANIM, i.getAction());
        assertEquals(AppRules.CALENDAR, i.getPackage());
        assertEquals(LocalDate.of(2026, 12, 4).toEpochDay(), i.getLongExtra(CalendarZmanim.EXTRA_DATE, -1));
    }

    @Test
    public void afterTheLastZmanTheCardShowsTomorrowsFirst() {
        Fixture.installAll();
        Fixture.mockupScene();
        HomeScreen.fixedNow += (11 * 60 + 36) * 60_000L; // 11 PM
        a = Fixture.start().get();
        HomeScreen h = home();
        assertEquals("Sunrise (Netz)", title(h));
        assertEquals("Tomorrow · Brooklyn (Boro Park)", h.cardSub.getText().toString());
        assertEquals("in 8h 4m", h.cardIn.getText().toString());
        assertTrue(FakeCalendarZmanim.asked.contains("/date/2026-12-05"));
    }

    @Test
    public void aChangeInTheCalendarsZmanimSettingsShowsAtOnce() {
        HomeScreen h = startWithCalendar();
        assertEquals("Candle lighting", title(h));
        FakeCalendarZmanim.zmanim.remove(1); // candle lighting turned off in the Calendar
        FakeCalendarZmanim.place = "Lakewood, NJ";
        a.getContentResolver().notifyChange(CalendarZmanim.BASE, null);
        Fixture.idle();
        assertEquals("Sunset (Shkiah)", title(h));
        assertEquals("Lakewood, NJ", h.cardSub.getText().toString());
    }

    @Test
    public void theWholeCardFollowsTheZmanimLanguageOfTheCalendar() throws Exception {
        HomeScreen h = startWithCalendar();
        Fixture.shot(a, "card-english");
        assertEquals(View.LAYOUT_DIRECTION_LTR, h.card.getLayoutDirection());
        FakeCalendarZmanim.hebrewNames();
        a.getContentResolver().notifyChange(CalendarZmanim.BASE, null);
        Fixture.idle();
        assertEquals("הדלקת נרות", title(h));
        assertEquals("4:12 PM", h.cardAt.getText().toString());
        assertEquals("אין 4 ש׳ 48 מ׳", h.cardIn.getText().toString());
        assertEquals("\u2068Brooklyn (Boro Park)\u2069", h.cardSub.getText().toString());
        assertEquals(View.LAYOUT_DIRECTION_RTL, h.card.getLayoutDirection());
        Fixture.shot(a, "card-hebrew");
        assertTrue("time at the left end", h.cardAt.getRight() <= h.cardIn.getLeft());
        assertTrue("time not cut", h.cardIn.getLayout().getEllipsisCount(0) == 0);
        key(UP);
        for (int i = 0; i < 3; i++) key(LEFT);
        assertEquals("פריער", h.cardIn.getText().toString());
        // English chosen for zmanim: back to English, whatever else the Calendar is in.
        FakeCalendarZmanim.install();
        a.getContentResolver().notifyChange(CalendarZmanim.BASE, null);
        Fixture.idle();
        assertEquals(View.LAYOUT_DIRECTION_LTR, h.card.getLayoutDirection());
        assertEquals("earlier", h.cardIn.getText().toString());
    }

    private void assertEntireLabel(android.widget.TextView label) {
        android.text.Layout layout = label.getLayout();
        assertNotNull(layout);
        assertTrue(label.getText().toString(), layout.getLineCount() > 0);
        for (int line = 0; line < layout.getLineCount(); line++) {
            assertEquals(label.getText().toString(), 0, layout.getEllipsisCount(line));
            assertTrue(label.getText().toString(), layout.getLineWidth(line) <= label.getWidth() + 1);
        }
        assertEquals(label.getText().toString(), label.length(),
                layout.getLineEnd(layout.getLineCount() - 1));
        assertTrue(label.getText().toString(), layout.getHeight() <= label.getHeight());
    }

    @Test
    public void longCalendarLabelsAndThirteenEntriesHaveNoCountOrClipping() throws Exception {
        HomeScreen h = startWithCalendar();
        FakeCalendarZmanim.place = "Brooklyn, New York (Boro Park)";
        FakeCalendarZmanim.namesHe = 1;
        FakeCalendarZmanim.zmanim.clear();
        for (int i = 0; i < 13; i++) {
            FakeCalendarZmanim.zmanim.add(new String[]{"z" + i, "סוף זמן קריאת שמע למגן אברהם " + (i + 1),
                    String.format(java.util.Locale.US, "12:%02d", i)});
        }
        a.getContentResolver().notifyChange(CalendarZmanim.BASE, null);
        Fixture.idle();
        key(UP);
        for (int i = 0; i < 13; i++) {
            assertEquals("סוף זמן קריאת שמע למגן אברהם " + (i + 1), title(h));
            assertEquals("\u2068Brooklyn, New York (Boro Park)\u2069", h.cardSub.getText().toString());
            assertFalse(h.card.getContentDescription().toString().contains("/13"));
            Fixture.shot(a, "card-long-" + i);
            for (android.widget.TextView label : new android.widget.TextView[]{h.cardTitle, h.cardAt, h.cardIn, h.cardSub})
                assertEntireLabel(label);
            assertTrue("card bottom " + h.card.getBottom() + " must not cover dock top " + h.dock.getTop(), h.card.getBottom() <= h.dock.getTop());
            key(RIGHT);
        }
        for (int i = 12; i >= 0; i--) {
            assertEquals("סוף זמן קריאת שמע למגן אברהם " + (i + 1), title(h));
            key(LEFT);
        }
        key(DOWN);
        assertSame(h.dockItems.get(0), Fixture.focused(a));
    }

    @Test
    @Config(qualifiers = "w240dp-h320dp-night-mdpi")
    public void cardUsesSystemDarkThemeAndRetainsFullLabelsAtLargeText() throws Exception {
        Fixture.installAll();
        Fixture.mockupScene();
        FakeCalendarZmanim.place = "Brooklyn, New York (Boro Park)";
        FakeCalendarZmanim.zmanim.get(1)[1] = "Candle lighting before Shabbat";
        Context ctx = RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("home", Context.MODE_PRIVATE).edit()
                .putInt(SettingsScreen.THEME, Look.FOLLOW).putInt("textSize", 2).commit();
        a = Fixture.start().get();
        HomeScreen h = home();
        assertEquals(Look.DARK, Look.look);
        assertEquals("Candle lighting before Shabbat", title(h));
        Fixture.shot(a, "card-dark-large");
        for (android.widget.TextView label : new android.widget.TextView[]{h.cardTitle, h.cardAt, h.cardIn, h.cardSub})
            assertEntireLabel(label);
        assertTrue("large text card bottom " + h.card.getBottom() + " must not cover dock top " + h.dock.getTop() + ", card height " + h.card.getHeight() + ", title font " + h.cardTitle.getTextSize(), h.card.getBottom() <= h.dock.getTop());
    }

    @Test
    public void allThreeNewStylesAreKeypadSelectableAndKeepCompleteData() throws Exception {
        HomeScreen h = startWithCalendar();
        FakeCalendarZmanim.namesHe = 1;
        FakeCalendarZmanim.place = "Brooklyn, NY (Boro Park)";
        FakeCalendarZmanim.zmanim.set(1,
                new String[]{"candles", "מנחה קטנה: מג״א 72׳", "16:12", "3:24:10 אחה״צ"});
        a.getContentResolver().notifyChange(CalendarZmanim.BASE, null);
        Fixture.idle();
        assertEquals(HomeScreen.MINIMAL, h.cardStyle);
        assertEquals(View.GONE, h.cardTile.getVisibility());
        View stop = h.card;
        for (int style : new int[]{HomeScreen.MOCK_BALANCED, HomeScreen.MOCK_TIME, HomeScreen.MOCK_MINIMAL, HomeScreen.BALANCED, HomeScreen.TIME_FIRST, HomeScreen.MINIMAL}) {
            Fixture.hold(a, KeyEvent.KEYCODE_SOFT_RIGHT);
            SettingsScreen settings = (SettingsScreen) a.top();
            key(DOWN);
            key(DOWN);
            assertEquals("Zmanim style", settings.focused().label);
            key(RIGHT);
            assertEquals(style, a.prefs.getInt(HomeScreen.CARD_STYLE_KEY, -1));
            assertEquals("Zmanim style, " + HomeScreen.CARD_STYLES[style],
                    settings.view.findFocus().getContentDescription().toString());
            key(KeyEvent.KEYCODE_BACK);
            assertSame(h, a.top());
            assertSame(stop, h.card);
            assertEquals(style, h.cardStyle);
            assertEquals(style == HomeScreen.BALANCED || style == HomeScreen.MOCK_BALANCED ? View.VISIBLE : View.GONE, h.cardTile.getVisibility());
            assertEquals("3:24:10 אחה״צ", h.cardAt.getText().toString());
            assertEquals("מנחה קטנה: מג״א 72׳", title(h).replace("\n", " "));
            assertEquals("אין 4 ש׳ 48 מ׳", h.cardIn.getText().toString());
            Fixture.shot(a, "card-style-" + style);
            for (android.widget.TextView label : new android.widget.TextView[]{h.cardTitle, h.cardAt, h.cardIn, h.cardSub})
                assertEntireLabel(label);
            if (style >= HomeScreen.MOCK_BALANCED) {
                int[] px = {62, 66, 58};
                assertTrue("mockup card height: " + h.card.getHeight(), Math.abs(Look.px(px[style - HomeScreen.MOCK_BALANCED]) - h.card.getHeight()) <= Look.px(4));
            }
            assertTrue("normal width card should be compact: " + h.card.getHeight(), h.card.getHeight() <= Look.px(80));
            assertTrue(h.card.getBottom() <= h.dock.getTop());
            key(UP);
            assertSame(stop, Fixture.focused(a));
            key(RIGHT);
            key(LEFT);
            assertEquals("מנחה קטנה: מג״א 72׳", title(h).replace("\n", " "));
            key(DOWN);
        }
        assertEquals(HomeScreen.MINIMAL, HomeScreen.cardStyle(new Prefs(a)));
        a.prefs.putInt(HomeScreen.CARD_STYLE_KEY, 99);
        h.paintCard(HomeScreen.now());
        assertEquals(HomeScreen.MINIMAL, h.cardStyle);
    }

    @Test
    public void settingsProviderScalarUsesSameSixStyleIdsAndRejectsInvalidValues() throws Exception {
        startWithCalendar();
        java.lang.reflect.Method act = HomeSettingsProvider.class.getDeclaredMethod(
                "act", Context.class, String.class, android.os.Bundle.class, ParentalState.Read.class);
        act.setAccessible(true);
        android.os.Bundle input = new android.os.Bundle();
        input.putString("key", "zmanimStyle");
        android.os.Bundle empty = new android.os.Bundle();
        assertEquals(2, ((android.os.Bundle) act.invoke(null, a, "snapshot", empty, null)).getInt("zmanimStyle"));
        for (int i = 0; i < 6; i++) {
            input.putInt("value", i);
            int rev = a.prefs.getInt(HomeSettingsProvider.REV, 0);
            assertTrue(((android.os.Bundle) act.invoke(null, a, "scalar", input, null)).getBoolean("ok"));
            assertEquals(rev + 1, a.prefs.getInt(HomeSettingsProvider.REV, 0));
            assertEquals(i, HomeScreen.cardStyle(a.prefs));
            android.os.Bundle snapshot = (android.os.Bundle) act.invoke(null, a, "snapshot", empty, null);
            assertEquals(i, snapshot.getInt("zmanimStyle"));
            assertEquals(0, snapshot.getInt("card"));
        }
        for (int invalid : new int[]{-1, 6, 999}) {
            input.putInt("value", invalid);
            assertFalse(((android.os.Bundle) act.invoke(null, a, "scalar", input, null)).getBoolean("ok"));
            assertEquals(5, HomeScreen.cardStyle(a.prefs));
        }
    }

    @Test
    public void aCalendarThatDoesNotSayTheLanguageIsReadFromItsNames() {
        Fixture.installAll();
        Fixture.mockupScene();
        FakeCalendarZmanim.hebrewNames();
        FakeCalendarZmanim.namesHe = null;
        a = Fixture.start().get();
        assertEquals("אין 4 ש׳ 48 מ׳", home().cardIn.getText().toString());
        FakeCalendarZmanim.zmanim.clear();
        a.getContentResolver().notifyChange(CalendarZmanim.BASE, null);
        Fixture.idle();
        assertEquals("No zmanim chosen in Calendar", home().cardMsg.getText().toString());
        FakeCalendarZmanim.namesHe = 1;
        a.getContentResolver().notifyChange(CalendarZmanim.BASE, null);
        Fixture.idle();
        assertEquals("קיין זמנים אויסגעקליבן אין קאלענדאר", home().cardMsg.getText().toString());
    }

    @Test
    public void withoutTheCalendarTheCardShowsOneLineAndHomeWorks() {
        HomeScreen h = startWithoutProvider();
        assertEquals(View.VISIBLE, h.card.getVisibility());
        assertEquals(View.VISIBLE, h.cardMsg.getVisibility());
        assertEquals("Calendar app is not installed", h.cardMsg.getText().toString());
        assertEquals(View.GONE, h.cardTitle.getVisibility());
        assertEquals(View.GONE, h.cardRight.getVisibility()); // no time, no countdown
        key(UP);
        assertSame(h.card, Fixture.focused(a));
        key(LEFT); // no zmanim to step through: Left opens Alerts as before
        assertTrue(a.top() instanceof AlertsScreen);
    }

    @Test
    public void anOlderCalendarWithoutZmanimAsksForAnUpdate() {
        installCalendarPackage();
        HomeScreen h = startWithoutProvider();
        assertEquals("Update Calendar to show zmanim", h.cardMsg.getText().toString());
    }

    @Test
    public void noPlaceChosenInTheCalendarAsksForOne() {
        Fixture.installAll();
        Fixture.mockupScene();
        FakeCalendarZmanim.placeSet = false;
        a = Fixture.start().get();
        HomeScreen h = home();
        assertEquals("Set a location in Calendar > Zmanim", h.cardMsg.getText().toString());
        assertEquals(View.GONE, h.cardTitle.getVisibility());
        FakeCalendarZmanim.placeSet = true; // the person sets one in the Calendar
        a.getContentResolver().notifyChange(CalendarZmanim.BASE, null);
        Fixture.idle();
        assertEquals(View.GONE, h.cardMsg.getVisibility());
        assertEquals("Candle lighting", title(h));
    }

    @Test
    public void noPermissionOrNoZmanimChosenAreOneLineToo() {
        Fixture.installAll();
        Fixture.mockupScene();
        FakeCalendarZmanim.fail = new SecurityException("Permission Denial");
        a = Fixture.start().get();
        HomeScreen h = home();
        assertEquals("Can't read zmanim from Calendar", h.cardMsg.getText().toString());
        FakeCalendarZmanim.fail = null;
        FakeCalendarZmanim.zmanim = new ArrayList<>();
        a.getContentResolver().notifyChange(CalendarZmanim.BASE, null);
        Fixture.idle();
        assertEquals("No zmanim chosen in Calendar", h.cardMsg.getText().toString());
    }

    @Test
    public void homeSettingsKeepOnlyTheCardOnOff_andTheOldCityIsDropped() {
        Context ctx = RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putInt("city", 3).commit();
        HomeScreen h = startWithCalendar();
        assertFalse(ctx.getSharedPreferences("home", Context.MODE_PRIVATE).contains("city"));
        Fixture.hold(a, KeyEvent.KEYCODE_SOFT_RIGHT);
        SettingsScreen s = (SettingsScreen) a.top();
        for (SettingsScreen.Item it : s.all) {
            assertFalse(it.label, it.label.toLowerCase(java.util.Locale.US).contains("city"));
            assertFalse(it.label, it.label.toLowerCase(java.util.Locale.US).contains("location"));
        }
        key(DOWN); // Home card
        assertEquals("Home card", s.focused().label);
        key(RIGHT);
        assertEquals(1, a.prefs.getInt(HomeScreen.CARD_KEY, 0));
        key(KeyEvent.KEYCODE_BACK);
        assertSame(h, a.top());
        assertEquals(View.GONE, h.card.getVisibility());
    }
}
