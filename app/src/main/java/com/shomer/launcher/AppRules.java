package com.shomer.launcher;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The launcher's fence. The list of packages is the Shomer policy (as kept by the shipping launcher's
 * AppRules in Shomer-TCL/shomer-rom); this class is new code. Pure Java, unit-tested.
 */
final class AppRules {
    private AppRules() {}

    /** Never shown anywhere: not in Apps, not on the dock, not in search. */
    static final Set<String> NEVER = new HashSet<>(Arrays.asList(
            "com.android.settings", "com.android.browser", "com.android.chrome", "org.chromium.chrome",
            "org.chromium.webview_shell", "com.android.webview", "com.google.android.webview", "com.android.vending",
            "com.google.android.googlequicksearchbox", "com.android.quicksearchbox", "com.android.documentsui",
            "com.google.android.documentsui", "com.android.shell", "com.android.development", "com.android.traceur",
            "com.android.launcher3", "com.android.stk", "com.mediatek.engineermode", "com.android.dialer",
            "com.android.contacts", "com.android.messaging", "com.android.mms", "com.google.android.apps.messaging",
            "com.android.gallery3d", "com.android.camera2", "com.android.deskclock", "com.android.calendar",
            "com.android.calculator2", "com.android.music", "com.android.soundrecorder", "com.android.email",
            "com.shomer.keyboard", BuildInfo.SELF));

    static final String PHONE = "com.shomer.phone", MESSAGES = "com.shomer.messages", CONTACTS = "com.shomer.contacts";
    static final String SETTINGS = "com.shomer.settings", CALENDAR = "com.shomer.calendar", STORE = "com.shomer.store";

    /** Phone, Messages, Contacts: on the dock by default, in this order. */
    static final List<String> DOCK = Arrays.asList(PHONE, MESSAGES, CONTACTS);

    /** First-run order of the app pages. */
    static final List<String> DEFAULT_ORDER = Arrays.asList(
            "com.shomer.clock", "com.shomer.email", CALENDAR, "com.shomer.calculator", "com.shomer.camera",
            "com.shomer.gallery", "com.shomer.music", "com.shomer.recorder", "com.shomer.files",
            "com.shomer.authenticator", STORE, SETTINGS);

    /** The 4th dock place, pinned on first run (the mockup's Calendar). */
    static final String DEFAULT_PIN = CALENDAR;

    /**
     * Stock apps that come back only while their Shomer app isn't installed at all (a missing or broken flash),
     * so the phone keeps a way into settings, calls, contacts, messages and files. A Shomer app that is merely
     * switched off still counts as installed.
     */
    static final Map<String, String> STAND_INS = new HashMap<>();
    static {
        STAND_INS.put("com.android.settings", SETTINGS);
        STAND_INS.put("com.android.dialer", PHONE);
        STAND_INS.put("com.android.contacts", CONTACTS);
        STAND_INS.put("com.android.messaging", MESSAGES);
        STAND_INS.put("com.android.mms", MESSAGES);
        STAND_INS.put("com.google.android.apps.messaging", MESSAGES);
        STAND_INS.put("com.android.documentsui", "com.shomer.files");
        STAND_INS.put("com.google.android.documentsui", "com.shomer.files");
    }

    static boolean allowed(String pkg, boolean isBrowser) {
        return pkg != null && !isBrowser && !NEVER.contains(pkg);
    }

    /** As above, but a stock stand-in is allowed when `installed` lacks its Shomer app. */
    static boolean allowed(String pkg, boolean isBrowser, Set<String> installed) {
        if (allowed(pkg, isBrowser)) return true;
        String shomer = pkg == null || isBrowser ? null : STAND_INS.get(pkg);
        return shomer != null && !installed.contains(shomer);
    }

    static boolean canHide(String pkg) {
        return !SETTINGS.equals(pkg);
    }
}
