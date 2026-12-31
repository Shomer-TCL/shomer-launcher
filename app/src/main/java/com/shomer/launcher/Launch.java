package com.shomer.launcher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;

/** Opening things. Never stock Settings: anything settings-like goes to Shomer Settings. */
final class Launch {
    private Launch() {}

    /** Guard the exact package at the last Launcher-owned dispatch point. */
    static boolean permitted(android.content.Context c, String pkg) {
        if (!(c instanceof HomeActivity)) return true;
        HomeActivity home = (HomeActivity) c;
        if (!home.model.blocked(pkg)) return true;
        toast(home, "This app is blocked by parental controls");
        home.model.refreshParental();
        return false;
    }

    static boolean app(Activity a, App app) {
        if (!permitted(a, app.pkg)) return false;
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(app.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return openedOrUnavailable(a, start(a, i), app.label);
    }

    /** The Shomer phone app, with `number` on its dial pad if given. */
    static boolean dialer(Activity a, String number) {
        Intent i = new Intent(Intent.ACTION_DIAL, number == null ? null : Uri.fromParts("tel", number, null));
        boolean opened = startCompanion(a, i, AppRules.PHONE);
        // Only fall back to its main screen if there was no number to preserve.
        if (!opened && number == null) opened = openPackage(a, AppRules.PHONE);
        return openedOrUnavailable(a, opened, "Shomer Phone");
    }

    /**
     * The green Call key: Shomer Phone's CALL_BUTTON (the call screen during a call, else its call history). A ringing
     * call is answered by Android before the key gets here. A phone that can't take it opens its dialer.
     */
    static boolean callButton(Activity a) {
        return startCompanion(a, new Intent(Intent.ACTION_CALL_BUTTON), AppRules.PHONE) || dialer(a, null);
    }

    static boolean call(Activity a, String number) {
        Intent i = new Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null));
        return startCompanion(a, i, AppRules.PHONE) || dialer(a, number);
    }

    /** Shomer Phone's Home shortcuts (its HomeShortcutActivity, guarded by its CALL_SETTINGS permission). */
    static final String ACTION_SPEED_DIAL = "com.shomer.phone.action.SPEED_DIAL";
    static final String ACTION_TOGGLE_VIBRATE = "com.shomer.phone.action.TOGGLE_VIBRATE";
    static final String EXTRA_DIGIT = "com.shomer.phone.extra.DIGIT";

    /**
     * Held digit 1-9 on Home: the same as holding it alone in the phone's dialer (1 voicemail, 2-9 the speed dial
     * saved there; an empty slot asks "Speed dial N is empty. Set it now?"). A phone without the shortcut opens its
     * dialer with the digit typed, as a short press does.
     */
    static boolean speedDial(Activity a, int digit) {
        Intent i = new Intent(ACTION_SPEED_DIAL).putExtra(EXTRA_DIGIT, digit);
        return startCompanion(a, i, AppRules.PHONE) || dialer(a, String.valueOf(digit));
    }

    /** Held # on Home: the dialer's ring/vibrate switch, with its toast. */
    static boolean toggleVibrate(Activity a) {
        Intent i = new Intent(ACTION_TOGGLE_VIBRATE);
        return openedOrUnavailable(a, startCompanion(a, i, AppRules.PHONE), "Shomer Phone");
    }

    /** The Messages key: Shomer Messages' conversation list. */
    static boolean messages(Activity a) {
        if (!permitted(a, AppRules.MESSAGES)) return false;
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        return openedOrUnavailable(a, startCompanion(a, i, AppRules.MESSAGES) || openPackage(a, AppRules.MESSAGES),
                "Shomer Messages");
    }

    static boolean message(Activity a, String number) {
        if (!permitted(a, AppRules.MESSAGES)) return false;
        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null));
        return openedOrUnavailable(a, startCompanion(a, i, AppRules.MESSAGES), "Shomer Messages");
    }

    static boolean saveContact(Activity a, String number) {
        if (!permitted(a, AppRules.CONTACTS)) return false;
        Intent i = new Intent(Intent.ACTION_INSERT).setType("vnd.android.cursor.dir/contact")
                .putExtra("phone", number);
        return openedOrUnavailable(a, startCompanion(a, i, AppRules.CONTACTS), "Shomer Contacts");
    }

    static boolean contact(Activity a, long id) {
        if (!permitted(a, AppRules.CONTACTS)) return false;
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.contacts/contacts/" + id));
        return openedOrUnavailable(a, startCompanion(a, i, AppRules.CONTACTS), "Shomer Contacts");
    }

    /** The policy-aware TCL task switcher, shipped only in the matching SystemUI update. */
    static boolean recents(Activity a) {
        android.content.pm.PackageManager pm = a.getPackageManager();
        try {
            android.content.pm.PackageInfo system = pm.getPackageInfo("com.android.systemui", 0);
            if (system.getLongVersionCode() >= 202202290L &&
                    system.applicationInfo != null &&
                    (system.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    pm.checkSignatures(a.getPackageName(), system.packageName) == android.content.pm.PackageManager.SIGNATURE_MATCH) {
                Intent i = new Intent("com.android.systemui.recents.TOGGLE_RECENTS")
                        .setComponent(new android.content.ComponentName(system.packageName, "com.tcl.recents.RecentsListActivity"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (start(a, i)) return true;
            }
        } catch (android.content.pm.PackageManager.NameNotFoundException | RuntimeException ignored) {}
        toast(a, "Update System UI for Recent Apps");
        return false;
    }

    static boolean homeSettings(Activity a) {
        try {
            if (a.getPackageManager().checkSignatures(a.getPackageName(), AppRules.SETTINGS) != android.content.pm.PackageManager.SIGNATURE_MATCH
                    || a.getPackageManager().checkPermission(HomeSettingsProvider.PERMISSION,AppRules.SETTINGS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return false;
            return startCompanion(a, new Intent("com.shomer.settings.HOME_SETTINGS"), AppRules.SETTINGS);
        } catch (RuntimeException e) { return false; }
    }

    static boolean settings(Activity a) {
        return openedOrUnavailable(a, openPackage(a, AppRules.SETTINGS), "Shomer Settings");
    }

    /** Open a Shomer Settings page or its own main screen. Never fall back to Android Settings. */
    /** A page of Shomer Settings; never a stock page or panel (the Wi-Fi panel's "See more" leads into stock Settings). */
    static boolean settingsPage(Activity a, String action) {
        return startCompanion(a, new Intent(action), AppRules.SETTINGS) || settings(a);
    }

    static boolean calendar(Activity a) {
        if (!permitted(a, AppRules.CALENDAR)) return false;
        return openedOrUnavailable(a, openPackage(a, AppRules.CALENDAR), "Shomer Calendar");
    }

    /** The Calendar's zmanim screen on [epochDay] (the home card's OK); an older Calendar opens its main screen. */
    static boolean zmanim(Activity a, long epochDay) {
        if (!permitted(a, AppRules.CALENDAR)) return false;
        Intent i = new Intent(CalendarZmanim.ACTION_ZMANIM).putExtra(CalendarZmanim.EXTRA_DATE, epochDay);
        return startCompanion(a, i, AppRules.CALENDAR) || calendar(a);
    }

    private static boolean openPackage(Activity a, String pkg) {
        try {
            Intent launch = a.getPackageManager().getLaunchIntentForPackage(pkg);
            return launch != null && startCompanion(a, launch, pkg);
        } catch (SecurityException e) {
            return false;
        }
    }

    private static boolean startCompanion(Activity a, Intent i, String pkg) {
        if (i.getComponent() != null && !pkg.equals(i.getComponent().getPackageName())) return false;
        if (!permitted(a, pkg)) return false;
        return start(a, i.setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private static boolean start(Activity a, Intent i) {
        try {
            a.startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    private static boolean openedOrUnavailable(Activity a, boolean opened, String name) {
        if (!opened) toast(a, name + " isn’t available");
        return opened;
    }

    static void toast(Activity a, String s) {
        Toast.makeText(a, s, Toast.LENGTH_SHORT).show();
    }
}
