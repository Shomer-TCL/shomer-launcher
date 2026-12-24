package com.shomer.launcher;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.Arrays;

/** Apps kept off the phone by the Store's parental controls are nowhere in the launcher. */
@RunWith(RobolectricTestRunner.class)
public class BlockedTest {
    @Before public void setUp() { Fixture.installAll(); }
    @After public void tearDown() { Blocked.set(null); }

    static Bundle list(boolean on, String blocked, String car) {
        Bundle b = new Bundle();
        b.putBoolean("on", on);
        b.putStringArrayList("blocked", new ArrayList<>(Arrays.asList(blocked)));
        b.putStringArrayList("car", new ArrayList<>(Arrays.asList(car)));
        return b;
    }

    static Model model() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        return new Model(c, new Prefs(c));
    }

    @Test
    public void blockedAndOnlyCarAppsAreLeftOut() {
        assertTrue(Blocked.set(list(true, "com.shomer.music", "com.shomer.email")));
        Model m = model();
        assertNull(m.byPkg("com.shomer.music"));
        assertNull(m.byPkg("com.shomer.email"));
        assertNotNull(m.byPkg("com.shomer.gallery"));
        for (App a : m.hidden()) assertFalse(Blocked.has(a.pkg));
    }

    @Test
    public void offOrAnOldStoreBlocksNothing() {
        Blocked.set(list(false, "com.shomer.music", "com.shomer.email"));
        assertNotNull(model().byPkg("com.shomer.music"));
        // No such provider on this phone: the same as Store 0.1.3.
        Blocked.refresh(RuntimeEnvironment.getApplication());
        assertNotNull(model().byPkg("com.shomer.email"));
    }
}
