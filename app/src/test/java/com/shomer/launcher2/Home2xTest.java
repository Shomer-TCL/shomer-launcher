package com.shomer.launcher2;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "w240dp-h320dp-xhdpi")
public class Home2xTest {
    @After
    public void tearDown() { HomeScreen.fixedNow = 0; }

    @Test
    public void shot() throws Exception {
        Fixture.installAll();
        Fixture.mockupScene();
        HomeActivity a = Fixture.start().get();
        Fixture.shot(a, "home-2x");
    }
}
