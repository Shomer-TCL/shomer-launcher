package com.shomer.launcher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.provider.Settings;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowToast;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
public class ShortcutUnavailableTest {
    public static class UnavailableActivity extends Activity {
        final List<Intent> attempts = new ArrayList<>();

        @Override public void startActivity(Intent intent) {
            attempts.add(new Intent(intent));
            throw new ActivityNotFoundException("Companion unavailable");
        }
    }

    @Test
    public void missingShomerSettingsShowsAToastWithoutTryingStockSettings() {
        Fixture.install("com.android.settings", "Android Settings");
        try (var controller = Robolectric.buildActivity(UnavailableActivity.class).setup()) {
            UnavailableActivity activity = controller.get();
            assertFalse(Launch.settingsPage(activity, Settings.ACTION_WIFI_SETTINGS));
            assertFalse(activity.attempts.isEmpty());
            assertEquals(Settings.ACTION_WIFI_SETTINGS, activity.attempts.get(0).getAction());
            for (Intent attempt : activity.attempts) {
                assertEquals(AppRules.SETTINGS, attempt.getPackage());
            }
            assertEquals("Shomer Settings isn’t available", ShadowToast.getTextOfLatestToast());
        }
    }

    @Test
    public void callKeyWithoutThePhonesCallButtonFallsBackToItsDialer() {
        try (var controller = Robolectric.buildActivity(UnavailableActivity.class).setup()) {
            UnavailableActivity activity = controller.get();
            assertFalse(Launch.callButton(activity));
            assertTrue(activity.attempts.size() >= 2);
            assertEquals(Intent.ACTION_CALL_BUTTON, activity.attempts.get(0).getAction());
            assertEquals(Intent.ACTION_DIAL, activity.attempts.get(1).getAction());
            for (Intent attempt : activity.attempts) {
                assertEquals(AppRules.PHONE, attempt.getPackage());
            }
            assertEquals("Shomer Phone isn’t available", ShadowToast.getTextOfLatestToast());
        }
    }

    @Test
    public void missingNumberShortcutIsNotSilentlyRedirected() {
        try (var controller = Robolectric.buildActivity(UnavailableActivity.class).setup()) {
            UnavailableActivity activity = controller.get();
            assertFalse(Launch.dialer(activity, "5"));
            assertEquals(1, activity.attempts.size());
            Intent attempt = activity.attempts.get(0);
            assertEquals(AppRules.PHONE, attempt.getPackage());
            assertEquals("5", attempt.getData().getSchemeSpecificPart());
            assertEquals("Shomer Phone isn’t available", ShadowToast.getTextOfLatestToast());
        }
    }
}
