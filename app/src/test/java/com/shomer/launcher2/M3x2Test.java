package com.shomer.launcher2;

import android.view.KeyEvent;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Milestone 3 screens at 2x, for review. */
@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "w240dp-h320dp-xhdpi")
public class M3x2Test {
    @After
    public void tearDown() {
        HomeScreen.fixedNow = 0;
        NotifListener.fake = null;
        NotifListener.fakeAccess = null;
        HomeActivity.reopenSettings = -1;
    }

    @Test
    public void shots() throws Exception {
        Fixture.installAll();
        Fixture.mockupScene();
        NotifListener.fakeAccess = true;
        HomeActivity a = Fixture.start().get();
        Fixture.key(a, KeyEvent.KEYCODE_SOFT_LEFT);
        Fixture.shot(a, "alerts-2x");
        a.home();
        Fixture.idle();
        Fixture.hold(a, KeyEvent.KEYCODE_SOFT_RIGHT);
        Fixture.shot(a, "settings-2x");
        a.home();
        Fixture.idle();
        Fixture.hold(a, KeyEvent.KEYCODE_DPAD_CENTER);
        Fixture.shot(a, "dock-options-2x");
    }
}
