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

    static boolean app(Activity a, App app) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(app.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return start(a, i);
    }

    /** The Shomer phone app, with `number` on its dial pad if given. */
    static boolean dialer(Activity a, String number) {
        Intent i = new Intent(Intent.ACTION_DIAL, number == null ? null : Uri.fromParts("tel", number, null))
                .setPackage(AppRules.PHONE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (start(a, i)) return true;
        Intent m = a.getPackageManager().getLaunchIntentForPackage(AppRules.PHONE);
        return m != null && start(a, m);
    }

    static boolean call(Activity a, String number) {
        Intent i = new Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return start(a, i) || dialer(a, number);
    }

    static boolean message(Activity a, String number) {
        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
                .setPackage(AppRules.MESSAGES).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return start(a, i) || pkg(a, AppRules.MESSAGES);
    }

    static boolean saveContact(Activity a, String number) {
        Intent i = new Intent(Intent.ACTION_INSERT).setType("vnd.android.cursor.dir/contact")
                .putExtra("phone", number).setPackage(AppRules.CONTACTS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return start(a, i) || pkg(a, AppRules.CONTACTS);
    }

    static boolean contact(Activity a, long id) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.contacts/contacts/" + id))
                .setPackage(AppRules.CONTACTS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return start(a, i) || pkg(a, AppRules.CONTACTS);
    }

    static boolean settings(Activity a) {
        return pkg(a, AppRules.SETTINGS);
    }

    /** One page of Shomer Settings by its android.settings.* action (it answers those), or its
     *  main page. Always Shomer Settings, never the stock app. */
    static boolean settingsPage(Activity a, String action) {
        Intent i = new Intent(action).setPackage(AppRules.SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return start(a, i) || settings(a);
    }

    /** Shomer Settings' Wi-Fi page: on/off, networks, joining. (Not the stock Wi-Fi panel, whose
     *  "See more" leads into the stock Settings.) */
    static boolean wifiPanel(Activity a) {
        return settingsPage(a, Settings.ACTION_WIFI_SETTINGS);
    }

    static boolean pkg(Activity a, String pkg) {
        Intent i = a.getPackageManager().getLaunchIntentForPackage(pkg);
        return i != null && start(a, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    static boolean start(Activity a, Intent i) {
        try {
            a.startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    static void toast(Activity a, String s) {
        Toast.makeText(a, s, Toast.LENGTH_SHORT).show();
    }
}
