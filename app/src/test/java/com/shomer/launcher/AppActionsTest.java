package com.shomer.launcher;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.provider.Settings;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
public class AppActionsTest {
    @Test public void packageActionIntentsAreExplicitAndSeparate() {
        for (String action : new String[]{null,AppActions.DISABLE,AppActions.UNINSTALL}) {
            Intent i = AppActions.details("com.example.fixture",action);
            assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,i.getAction());
            assertEquals(AppRules.SETTINGS,i.getPackage());
            assertEquals("package:com.example.fixture",i.getDataString());
            assertEquals(action,i.getStringExtra(AppActions.EXTRA_ACTION));
        }
    }
    @Test public void protectedSystemAndDisabledCannotBeManaged() {
        for (String pkg : new String[]{AppRules.SETTINGS,AppRules.PHONE,AppRules.STORE,BuildInfo.SELF,
                "com.android.packageinstaller","com.netspark.fixture","org.shomer.fixture"})
            assertFalse(AppActions.flagsAllow(pkg,0,true,false));
        assertFalse(AppActions.flagsAllow("com.example.fixture",ApplicationInfo.FLAG_SYSTEM,true,false));
        assertFalse(AppActions.flagsAllow("com.shomer.calendar",ApplicationInfo.FLAG_SYSTEM,true,true));
        assertTrue(AppActions.flagsAllow("com.shomer.calendar",ApplicationInfo.FLAG_SYSTEM,true,false));
        assertFalse(AppActions.flagsAllow("com.example.fixture",ApplicationInfo.FLAG_PERSISTENT,true,true));
        assertFalse(AppActions.flagsAllow("com.example.fixture",0,false,false));
        assertTrue(AppActions.flagsAllow("com.example.fixture",0,true,true));
        assertTrue(AppActions.flagsAllow("com.example.fixture",0,true,false));
    }
}
