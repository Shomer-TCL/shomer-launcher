#!/usr/bin/env python3
"""Retained optimized Launcher: real synthetic status/Alerts rows and exact Phone badge exclusion.
Runs only in an isolated stock Android 11 emulator. No telephone or carrier operations."""
import importlib.util
import os
from pathlib import Path
import subprocess
import time

spec = importlib.util.spec_from_file_location("launcher_e2e", Path(__file__).with_name("launcher-e2e.py"))
qa = importlib.util.module_from_spec(spec)
spec.loader.exec_module(qa)

assert qa.adb("shell", "getprop", "ro.kernel.qemu") == "1"
assert qa.adb("shell", "getprop", "ro.build.version.sdk") == "30"
assert "package:com.shomer.phone" not in qa.adb("shell", "pm", "list", "packages").split(), "Not a clean synthetic guest"
qa.adb("shell", "svc", "wifi", "disable")
qa.adb("shell", "svc", "data", "disable")

# Synthetic production-package identity only inside the wiped emulator. No real telephony account or call.
qa.install_fixture("""<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.shomer.phone">
  <uses-sdk android:minSdkVersion="30" android:targetSdkVersion="30" />
  <application android:label="Phone" android:allowBackup="false">
    <receiver android:name=".BadgeReceiver" android:exported="true" android:permission="android.permission.DUMP"/>
    <activity android:name="android.app.Activity" android:exported="false"/>
    <activity-alias android:name=".Launcher" android:targetActivity="android.app.Activity" android:label="Phone" android:exported="true">
      <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
    </activity-alias>
  </application>
</manifest>""", """
package com.shomer.phone;
import android.app.*;
import android.content.*;
public class BadgeReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        NotificationChannel voicemail = new NotificationChannel("carrier_voicemail", "Synthetic carrier voicemail", NotificationManager.IMPORTANCE_DEFAULT);
        voicemail.setShowBadge(false);
        m.createNotificationChannel(voicemail);
        m.createNotificationChannel(new NotificationChannel("missed_calls", "Synthetic missed calls", NotificationManager.IMPORTANCE_DEFAULT));
        String mode=i.getStringExtra("mode");
        if ("voicemail".equals(mode)) m.notify("synthetic-sim",47,new Notification.Builder(c,"carrier_voicemail")
            .setSmallIcon(android.R.drawable.stat_notify_voicemail).setContentTitle("Synthetic carrier voicemail")
            .setContentText("Four synthetic messages").setNumber(4).setAutoCancel(false).build());
        else if ("missed".equals(mode)) m.notify(43,new Notification.Builder(c,"missed_calls")
            .setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle("Synthetic missed calls")
            .setNumber(2).build());
        else if ("clear-voicemail".equals(mode)) m.cancel("synthetic-sim",47);
        else if ("clear".equals(mode)) m.cancelAll();
    }
}
""")
qa.install("app/build/outputs/apk/debug", qa.PACKAGE)
qa.start_home()
qa.wait_text("Phone")
listener = qa.PACKAGE + "/.NotifListener"
receiver = "com.shomer.phone/.BadgeReceiver"
shots = Path(os.environ["SHOTS"]); shots.mkdir(parents=True,exist_ok=True)
def shot(name):
    (shots / (name+".png")).write_bytes(subprocess.check_output(["adb","exec-out","screencap","-p"],timeout=20))
def post(mode):
    qa.adb("shell","am","broadcast","-n",receiver,"--es","mode",mode)
    time.sleep(.7)
def alerts_text(text):
    for direction in ("DOWN", "UP"):
        for _ in range(12):
            if qa.contains(qa.tree(),text): return
            qa.key("KEYCODE_DPAD_" + direction)
    raise AssertionError("Notification absent from Launcher Alerts: "+text)
qa.adb("shell", "cmd", "notification", "allow_listener", listener)
try:
    post("voicemail")
    # Platform has a real active status-producing NotificationRecord, not a custom launcher dot.
    diag=qa.eventually("actual carrier voicemail record",
            lambda:qa.adb("shell","dumpsys","notification"),
            lambda s:"com.shomer.phone" in s and "carrier_voicemail" in s and "synthetic-sim" in s)
    shot("voicemail-statusbar-no-phone-dot")
    # If AOSP's status icon has an accessibility label it is captured; the notification shade below
    # is the device-level proof, not a claim of KEKA cover-panel rendering.
    print("Platform notification exists with real default-importance voicemail channel and status icon; screenshot retained")
    assert qa.has_text(qa.tree(),"Phone") and not qa.contains(qa.tree(),"Phone, "), "Voicemail added a Phone badge"
    qa.adb("shell","cmd","statusbar","expand-notifications")
    qa.wait_contains("Synthetic carrier voicemail",seconds=20)
    shot("android-notification-center-voicemail")
    qa.adb("shell","cmd","statusbar","collapse")
    qa.start_home()
    qa.key("KEYCODE_SOFT_LEFT")
    alerts_text("Synthetic carrier voicemail")
    shot("shomer-alerts-voicemail")
    qa.key("KEYCODE_BACK")
    qa.wait_text("Phone")
    post("missed")
    qa.wait_text("Phone, 2 notifications")
    shot("missed-call-badge-only")
    qa.key("KEYCODE_SOFT_LEFT")
    alerts_text("Synthetic carrier voicemail")
    alerts_text("Synthetic missed calls")
    qa.key("KEYCODE_BACK")
    qa.wait_text("Phone, 2 notifications")
    post("clear-voicemail")
    qa.wait_text("Phone, 2 notifications")
    post("clear")
    qa.eventually("no badge after both cleared",qa.tree,lambda n:qa.has_text(n,"Phone") and not qa.contains(n,"Phone, "))
    print("PASS: platform shade + Launcher Alerts show voicemail; Phone badge remains zero for voicemail; missed-call count independently 2; clear works")
finally:
    post("clear")
    qa.adb("shell","cmd","notification","disallow_listener",listener)
