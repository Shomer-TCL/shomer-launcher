package com.shomer.launcher;

import java.util.List;
import java.util.ArrayList;
import android.service.notification.StatusBarNotification;
import android.os.Process;
import android.graphics.Typeface;
import android.graphics.Paint;
import android.content.Context;
import android.app.PendingIntent;
import android.app.Notification;
import android.app.AlarmManager;
import static org.robolectric.Shadows.shadowOf;

import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;

import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Calendar;
import java.util.TimeZone;

/** Test helpers: a phone with the Shomer apps installed, key presses, and screenshots. */
final class Fixture {
    private Fixture() {}

    static final String[][] SHOMER = {
            {AppRules.PHONE, "Phone"}, {AppRules.MESSAGES, "Messages"}, {AppRules.CONTACTS, "Contacts"},
            {"com.shomer.clock", "Clock"}, {"com.shomer.email", "Email"}, {AppRules.CALENDAR, "Calendar"},
            {"com.shomer.calculator", "Calculator"}, {"com.shomer.camera", "Camera"}, {"com.shomer.gallery", "Gallery"},
            {"com.shomer.music", "Music"}, {"com.shomer.recorder", "Recorder"}, {"com.shomer.files", "Files"},
            {"com.shomer.authenticator", "Authenticator"}, {AppRules.STORE, "Store"}, {AppRules.SETTINGS, "Settings"},
            {"com.android.settings", "Android Settings"}, {"com.android.chrome", "Chrome"},
    };

    static void install(String pkg, String label) {
        PackageManager pm = RuntimeEnvironment.getApplication().getPackageManager();
        ResolveInfo r = new ResolveInfo();
        ActivityInfo ai = new ActivityInfo();
        ai.packageName = pkg;
        ai.name = pkg + ".Main";
        ai.enabled = true;
        ai.nonLocalizedLabel = label;
        ApplicationInfo app = new ApplicationInfo();
        app.packageName = pkg;
        app.enabled = true;
        ai.applicationInfo = app;
        r.activityInfo = ai;
        r.nonLocalizedLabel = label;
        shadowOf(pm).addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), r);
        // so getLaunchIntentForPackage(pkg) finds it too
        shadowOf(pm).addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg), r);
    }

    static void installAll() {
        for (String[] a : SHOMER) install(a[0], a[1]);
    }

    /** Friday Dec 4 2026, 11:24 AM in New York (the mockup's moment). */
    static void mockupTime() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(2026, Calendar.DECEMBER, 4, 11, 24);
        HomeScreen.fixedNow = c.getTimeInMillis();
    }

    /** The mockup's scene: its moment, a 6:15 alarm tomorrow, a missed call and two texts; the Calendar's zmanim. */
    static void mockupScene() {
        mockupTime();
        FakeCalendarZmanim.install();
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        long alarm = HomeScreen.fixedNow + (18 * 60 + 51) * 60_000L; // Sat 6:15 AM
        PendingIntent pi = PendingIntent.getBroadcast(ctx, 0, new Intent("x"), PendingIntent.FLAG_IMMUTABLE);
        am.setAlarmClock(new AlarmManager.AlarmClockInfo(alarm, pi), pi);
        List<StatusBarNotification> n = new ArrayList<>();
        n.add(notif(AppRules.PHONE, 1, "Missed call", "Mom", 3));
        n.add(notif(AppRules.MESSAGES, 2, "Dovid", "Running 10 min late", 1));
        n.add(notif(AppRules.MESSAGES, 3, "Sarah", "Shabbat dinner at 7?", 2));
        NotifListener.fake = n;
    }

    /** Mockup 2's scene: the home scene plus four unread mails (Email shows a badge of 4). */
    static void appsScene() {
        mockupScene();
        for (int i = 0; i < 4; i++) NotifListener.fake.add(notif("com.shomer.email", 20 + i, "Mail " + i, "", 5 + i));
    }

    static StatusBarNotification notif(String pkg, int id, String title, String text, int minutesAgo) {
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        Notification no = new Notification.Builder(ctx, "c").setContentTitle(title).setContentText(text)
                .setSmallIcon(android.R.drawable.sym_def_app_icon).build();
        long t = HomeScreen.fixedNow - minutesAgo * 60_000L;
        return new StatusBarNotification(pkg, pkg, id, null, 10000 + id, 0, 0, no, Process.myUserHandle(), t);
    }

    static ActivityController<HomeActivity> start() {
        ActivityController<HomeActivity> c = Robolectric.buildActivity(HomeActivity.class).setup();
        idle();
        return c;
    }

    static void idle() {
        ShadowLooper.idleMainLooper();
    }

    static void key(HomeActivity a, int code) {
        long t = SystemClock.uptimeMillis();
        a.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0));
        a.dispatchKeyEvent(new KeyEvent(t, t + 50, KeyEvent.ACTION_UP, code, 0));
        idle();
    }

    static void hold(HomeActivity a, int code) {
        long t = SystemClock.uptimeMillis();
        a.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0));
        a.dispatchKeyEvent(new KeyEvent(t, t + 600, KeyEvent.ACTION_DOWN, code, 1, 0, -1, 0,
                KeyEvent.FLAG_LONG_PRESS));
        a.dispatchKeyEvent(new KeyEvent(t, t + 700, KeyEvent.ACTION_UP, code, 0));
        idle();
    }

    static View focused(HomeActivity a) {
        return a.getWindow().getDecorView().findFocus();
    }

    /** Draws the whole window to shots/<name>.png. */
    static File shot(HomeActivity a, String name) throws Exception {
        View root = a.getWindow().getDecorView();
        int w = a.getResources().getDisplayMetrics().widthPixels, h = a.getResources().getDisplayMetrics().heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        root.draw(cv);
        statusStrip(cv, w, a.getResources().getDisplayMetrics().density);
        File dir = new File(System.getProperty("shots.dir", "shots"));
        dir.mkdirs();
        File f = new File(dir, name + ".png");
        try (FileOutputStream o = new FileOutputStream(f)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
        return f;
    }

    /** Paints a stand-in for the phone's own status bar (20 mock px), so shots read like the mockups. */
    static void statusStrip(Canvas cv, int w, float d) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFF2F4F7);
        Typeface icons = Typeface.createFromAsset(org.robolectric.RuntimeEnvironment.getApplication().getAssets(), "icons.ttf");
        float base = 14.5f * d, x = 7 * d;
        p.setTypeface(icons); p.setTextSize(12 * d);
        cv.drawText("\uE7F4", x, base + d, p);                       // notifications
        p.setTypeface(Typeface.DEFAULT); p.setTextSize(11 * d);
        cv.drawText(String.valueOf(NotifListener.fake == null ? 0 : NotifListener.fake.size()), x + 15 * d, base, p);
        p.setTextAlign(Paint.Align.RIGHT);
        float r = w - 7 * d;
        p.setTypeface(icons); p.setTextSize(12 * d);
        cv.drawText("\uE1A4", r, base + d, p); r -= 13 * d;          // battery
        p.setTypeface(Typeface.DEFAULT); p.setTextSize(11 * d);
        cv.drawText("82%", r, base, p); r -= 22 * d;
        p.setTypeface(icons); p.setTextSize(12 * d);
        cv.drawText("\uE1C8", r, base + d, p); r -= 15 * d;          // signal
        cv.drawText("\uE63E", r, base + d, p);                       // wifi
    }
}
