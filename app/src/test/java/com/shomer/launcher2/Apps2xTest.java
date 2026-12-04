package com.shomer.launcher2;

import android.view.KeyEvent;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Mockups 2 and 3 at their own 480×640 scale, for side-by-side checks. */
@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "w240dp-h320dp-xhdpi")
public class Apps2xTest {
    @After
    public void tearDown() { HomeScreen.fixedNow = 0; NotifListener.fake = null; }

    @Test
    public void shots() throws Exception {
        Fixture.installAll();
        Fixture.appsScene();
        HomeActivity a = Fixture.start().get();
        Fixture.key(a, KeyEvent.KEYCODE_SOFT_RIGHT);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        Fixture.key(a, KeyEvent.KEYCODE_DPAD_RIGHT);
        Fixture.shot(a, "apps-grid-2x");
        Fixture.key(a, KeyEvent.KEYCODE_SOFT_LEFT); // Home
        a.prefs.putInt(AppsScreen.VIEW_KEY, AppsScreen.LIST);
        Fixture.key(a, KeyEvent.KEYCODE_SOFT_RIGHT);
        Fixture.key(a, KeyEvent.KEYCODE_2);
        Fixture.key(a, KeyEvent.KEYCODE_2);
        Fixture.shot(a, "apps-list-2x");
        Fixture.key(a, KeyEvent.KEYCODE_SOFT_RIGHT); // Clear
        Fixture.shot(a, "apps-list-all-2x");
        Fixture.key(a, KeyEvent.KEYCODE_SOFT_LEFT);
        a.prefs.putInt(AppsScreen.VIEW_KEY, AppsScreen.BIG);
        Fixture.key(a, KeyEvent.KEYCODE_SOFT_RIGHT);
        Fixture.shot(a, "apps-big-2x");
    }
}
