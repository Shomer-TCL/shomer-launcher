package com.shomer.launcher;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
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
            "com.shomer.keyboard", "com.mediatek.gnss.nonframeworklbs", BuildInfo.SELF));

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

    static boolean allowed(String pkg, boolean isBrowser) {
        return pkg != null && !isBrowser && !NEVER.contains(pkg);
    }

    static boolean canHide(String pkg) {
        return !SETTINGS.equals(pkg);
    }
}
