#!/usr/bin/env python3
"""Exercise the built Android APK on a disposable emulator."""
import os
import subprocess
import tempfile
import zipfile
import re
import time
from datetime import date
import xml.etree.ElementTree as ET
from pathlib import Path


def adb(*args):
    return subprocess.check_output(["adb", *args], text=True, timeout=45).strip()


def eventually(description, get, expected, seconds=30):
    last = None
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        try:
            last = get()
            if expected(last):
                return last
        except (subprocess.CalledProcessError, ET.ParseError):
            pass
        time.sleep(0.25)
    raise AssertionError(f"Did not observe {description}")


def key(code):
    adb("shell", "input", "keyevent", code)


def tree():
    adb("shell", "uiautomator", "dump", "/sdcard/shomer-e2e.xml")
    return list(ET.fromstring(adb("shell", "cat", "/sdcard/shomer-e2e.xml")).iter("node"))


def has_text(nodes, text):
    return any(n.get("text") == text or n.get("content-desc") == text for n in nodes)


def wait_text(text):
    return eventually(text, tree, lambda nodes: has_text(nodes, text))


def active(component):
    return eventually(
        component,
        lambda: adb("shell", "dumpsys", "activity", "activities"),
        lambda state: any(component in line and "ResumedActivity" in line for line in state.splitlines()),
    )


def install(apk_root, package):
    apks = list(Path(apk_root).glob("*.apk"))
    if len(apks) != 1:
        raise AssertionError(f"Expected one emulator APK, found {apks}")
    assert "Success" in adb("install", "-t", str(apks[0]))
    assert "Success" in adb("shell", "pm", "clear", package)
    adb("shell", "wm", "dismiss-keyguard")
    adb("shell", "wm", "size", "240x320")
    adb("shell", "wm", "density", "160")



PACKAGE = "com.shomer.launcher"
ENTRY = PACKAGE + "/.HomeActivity"
LABELS = {"Smoke Fixture A", "Smoke Fixture B"}


def install_fixture(manifest_xml, java_source=None):
    # Disposable fixture; optional Java receiver posts only synthetic notifications.
    root = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    tools = root / "build-tools" / "34.0.0"
    with tempfile.TemporaryDirectory() as scratch:
        tmp = Path(scratch)
        manifest = tmp / "AndroidManifest.xml"
        manifest.write_text(manifest_xml)
        source, fixture = tmp / "fixture-raw.apk", tmp / "fixture.apk"
        def run(tool, *args):
            subprocess.run([str(tools / tool), *map(str, args)], check=True, timeout=30)
        run("aapt", "package", "-f", "-M", manifest, "-I",
            root / "platforms" / "android-34" / "android.jar", "-F", source)
        if java_source:
            java = tmp / "BadgeReceiver.java"
            java.write_text(java_source)
            classes = tmp / "classes"
            classes.mkdir()
            android_jar = root / "platforms" / "android-34" / "android.jar"
            subprocess.run(["javac", "-source", "8", "-target", "8", "-classpath",
                            str(android_jar), "-d", str(classes), str(java)], check=True, timeout=30)
            dex = tmp / "dex"
            dex.mkdir()
            run("d8", "--min-api", "30", "--lib", android_jar, "--output", dex,
                *classes.rglob("*.class"))
            with zipfile.ZipFile(source, "a") as apk:
                apk.write(dex / "classes.dex", "classes.dex")
        run("zipalign", "-f", "4", source, fixture)
        # A throwaway key made here for this fixture only. Gradle's debug keystore is not
        # used: its folder depends on the runner (with XDG_CONFIG_HOME set, Android Gradle
        # Plugin writes it to $XDG_CONFIG_HOME/.android, not ~/.android).
        keystore = tmp / "fixture.keystore"
        java_home = os.environ.get("JAVA_HOME")
        keytool = str(Path(java_home) / "bin" / "keytool") if java_home else "keytool"
        subprocess.run([keytool, "-genkeypair", "-keystore", str(keystore), "-storetype", "PKCS12",
                        "-storepass", "fixture", "-alias", "fixture", "-keyalg", "RSA",
                        "-keysize", "2048", "-validity", "1", "-dname", "CN=Shomer CI fixture"],
                       check=True, timeout=60, stdout=subprocess.DEVNULL)
        run("apksigner", "sign", "--ks", keystore, "--ks-pass", "pass:fixture", fixture)
        assert "Success" in adb("install", "-t", str(fixture))


def add_drawer_fixture():
    # Alias entries let the drawer prove movement
    # even when the emulator's stock apps are intentionally hidden by Shomer.
    install_fixture("""<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="com.shomer.cifixture.launcher">
    <uses-sdk android:minSdkVersion="30" android:targetSdkVersion="30" />
    <application android:label="Smoke Fixture" android:hasCode="true" android:allowBackup="false">
        <receiver android:name=".BadgeReceiver" android:exported="true" />
        <activity android:name="android.app.Activity" android:exported="false" />
        <activity-alias android:name=".First" android:targetActivity="android.app.Activity"
            android:label="Smoke Fixture A" android:exported="true">
            <intent-filter><action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" /></intent-filter>
        </activity-alias>
        <activity-alias android:name=".Second" android:targetActivity="android.app.Activity"
            android:label="Smoke Fixture B" android:exported="true">
            <intent-filter><action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" /></intent-filter>
        </activity-alias>
    </application>
</manifest>
""", """
package com.shomer.cifixture.launcher;
import android.app.*;
import android.content.*;
public class BadgeReceiver extends BroadcastReceiver {
    public void onReceive(Context c, Intent i) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel("fixture", "Synthetic", NotificationManager.IMPORTANCE_LOW));
        String mode = i.getStringExtra("mode");
        if ("clear".equals(mode)) { m.cancelAll(); return; }
        if ("group".equals(mode) || "replace".equals(mode)) {
            m.notify(1, base(c).setGroup("mail").setGroupSummary(true)
                    .setNumber("group".equals(mode) ? 7 : 3).build());
            m.notify(2, base(c).setGroup("mail").build());
            m.notify(3, base(c).setGroup("mail").build());
        } else if ("inbox".equals(mode)) {
            m.notify(4, base(c).setStyle(new Notification.InboxStyle()
                .addLine("Synthetic 1").addLine("Synthetic 2").addLine("Synthetic 3").addLine("Synthetic 4")).build());
        }
    }
    private Notification.Builder base(Context c) {
        return new Notification.Builder(c, "fixture").setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle("Synthetic fixture").setContentText("No real data");
    }
}
""")


def drawer(nodes):
    return has_text(nodes, "Apps") and all(has_text(nodes, label) for label in LABELS)


def focused_label(nodes):
    return next((n.get("content-desc") for n in nodes
                 if n.get("focused") == "true" and n.get("content-desc")), None)


# ---- the home zmanim card: it shows what the Calendar app's zmanim provider gives ----------------------
CALENDAR = "com.shomer.calendar"
READ_ZMANIM = CALENDAR + ".permission.READ_ZMANIM"


def contains(nodes, part):
    return any(part in (n.get("text") or "") or part in (n.get("content-desc") or "") for n in nodes)


def wait_contains(part, seconds=30):
    return eventually(part, tree, lambda nodes: contains(nodes, part), seconds)


def start_home():
    output = adb("shell", "am", "start", "-W", "-n", ENTRY)
    assert "Status: ok" in output, output
    active(ENTRY)


def card_without_calendar():
    # The emulator has no Shomer Calendar: the card says so in one line, and Home works.
    assert "package:" + CALENDAR not in adb("shell", "pm", "list", "packages").split(), "emulator has a Calendar"
    wait_contains("Calendar app is not installed")
    print("Home zmanim card without the Calendar: one-line message passed")


def card_from_calendar():
    # A stand-in Calendar (fakecalendar module: same package, signature permission and provider), built in the
    # same Gradle run, so it carries the launcher's debug key. The Calendar defines the permission, so it goes
    # first and the launcher is installed again after it.
    adb("uninstall", PACKAGE)
    fakes = list(Path("fakecalendar/build/outputs/apk/debug").glob("*.apk"))
    if len(fakes) != 1:
        raise AssertionError(f"Expected one fake Calendar APK, found {fakes}")
    assert "Success" in adb("install", "-t", str(fakes[0]))
    install("app/build/outputs/apk/debug", PACKAGE)
    perms = adb("shell", "dumpsys", "package", PACKAGE)
    assert re.search(re.escape(READ_ZMANIM) + r": granted=true", perms), "launcher was not granted " + READ_ZMANIM
    start_home()
    nodes = wait_contains("CI Next zman")
    assert contains(nodes, "CI Test City"), "card does not show the Calendar's place"
    assert not contains(nodes, "Calendar app is not installed")
    key("KEYCODE_DPAD_UP")
    eventually("card focus", tree, lambda n: (focused_label(n) or "").startswith("CI Next zman"))
    key("KEYCODE_DPAD_RIGHT")  # the Calendar's next zman after it
    wait_contains("CI Late zman")
    nodes = wait_contains("CI Test City")
    assert not contains(nodes, "3/3"), "numeric carousel counter leaked into card"
    key("KEYCODE_DPAD_LEFT")
    eventually("card back on the next zman", tree, lambda n: (focused_label(n) or "").startswith("CI Next zman"))
    key("KEYCODE_DPAD_CENTER")  # OK: the Calendar's zmanim screen, on the card's day
    active(CALENDAR + "/.ZmanimActivity")
    shown = wait_contains("CI zmanim day ")
    day = next(int(m.group(1)) for n in shown for m in [re.search(r"CI zmanim day (-?\d+)", n.get("text") or "")] if m)
    y, mo, d = map(int, adb("shell", "date", "+%Y-%m-%d").split("-"))
    today = date(y, mo, d).toordinal() - date(1970, 1, 1).toordinal()
    assert abs(day - today) <= 1, f"zmanim screen opened for day {day}, expected about {today}"
    key("KEYCODE_BACK")
    print("Home zmanim card from the Calendar's provider (place, zmanim, Left/Right, OK opens zmanim) passed")


def shot(name):
    out = Path(os.environ.get("SHOTS", "shots"))
    out.mkdir(parents=True, exist_ok=True)
    data = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=45).stdout
    (out / f"{name}.png").write_bytes(data)


def card_in_the_zmanim_language():
    # The Calendar's zmanim switched to Hebrew names, then back to English: the whole card follows.
    active(ENTRY)
    shot("card-english-light")
    adb("shell", "settings", "put", "global", "ci_names_he", "1")
    adb("shell", "am", "force-stop", PACKAGE)
    start_home()
    wait_contains("הדלקת נרות")
    nodes = wait_contains("אין ")
    assert contains(nodes, "CI Test City")
    shot("card-hebrew-light")
    adb("shell", "cmd", "uimode", "night", "yes")
    wait_contains("הדלקת נרות")
    shot("card-hebrew-dark")
    adb("shell", "cmd", "uimode", "night", "no")
    wait_contains("הדלקת נרות")
    key("KEYCODE_DPAD_UP")
    key("KEYCODE_DPAD_LEFT")
    wait_contains("פריער")
    shot("card-hebrew-earlier")
    adb("shell", "settings", "put", "global", "ci_names_he", "0")
    adb("shell", "am", "force-stop", PACKAGE)
    start_home()
    wait_contains("CI Next zman")
    print("Home zmanim card follows the Calendar's zmanim language passed")


def card_styles():
    # Switch all three from the physical Home settings, never by writing preferences directly.
    active(ENTRY)
    for style in ("Mockup 1", "Mockup 2", "Mockup 3", "Balanced", "Time first", "Minimal"):
        adb("shell", "input", "keyevent", "--longpress", "KEYCODE_SOFT_RIGHT")
        wait_text("Home settings")
        key("KEYCODE_DPAD_DOWN")
        key("KEYCODE_DPAD_DOWN")
        key("KEYCODE_DPAD_RIGHT")
        wait_text("Zmanim style, " + style)
        shot("settings-style-" + style.replace(" ", "-"))
        key("KEYCODE_BACK")
        wait_contains("CI Next zman")
        shot("style-" + style.replace(" ", "-") + "-english")
        adb("shell", "settings", "put", "global", "ci_names_he", "1")
        adb("shell", "am", "force-stop", PACKAGE)
        start_home()
        wait_contains("הדלקת נרות")
        shot("style-" + style.replace(" ", "-") + "-hebrew-light")
        adb("shell", "cmd", "uimode", "night", "yes")
        wait_contains("הדלקת נרות")
        shot("style-" + style.replace(" ", "-") + "-hebrew-dark")
        if style.startswith("Mockup"):
            adb("shell", "settings", "put", "global", "ci_names_he", "2")
            adb("shell", "am", "force-stop", PACKAGE)
            start_home()
            wait_contains("מנחה קטנה:")
            shot("exact-" + style.replace(" ", "-") + "-dark")
            adb("shell", "cmd", "uimode", "night", "no")
            wait_contains("מנחה קטנה:")
            shot("exact-" + style.replace(" ", "-") + "-light")
            adb("shell", "settings", "put", "global", "ci_names_he", "1")
            adb("shell", "am", "force-stop", PACKAGE)
            start_home()
            wait_contains("הדלקת נרות")
        adb("shell", "cmd", "uimode", "night", "no")
        wait_contains("הדלקת נרות")
        key("KEYCODE_DPAD_UP")
        key("KEYCODE_DPAD_RIGHT")
        wait_contains("צאת 72 דקות")
        key("KEYCODE_DPAD_LEFT")
        wait_contains("הדלקת נרות")
        key("KEYCODE_DPAD_CENTER")
        active(CALENDAR + "/.ZmanimActivity")
        key("KEYCODE_BACK")
        adb("shell", "settings", "put", "global", "ci_names_he", "0")
        adb("shell", "am", "force-stop", PACKAGE)
        start_home()
        wait_contains("CI Next zman")
    print("Six persisted Zmanim card styles, Hebrew/English and light/dark, D-pad and Calendar passed")


def wifi_on():
    return adb("shell", "settings", "get", "global", "wifi_on").strip()


def wifi_box():
    # On the phone Home is a system app, and Android 11 lets only those switch Wi-Fi. Put it among the emulator's
    # system apps: a small in-memory folder over a stock app's one, then a restart of the Android framework.
    out = subprocess.run(["adb", "root"], capture_output=True, text=True, timeout=45)
    assert "cannot run as root" not in out.stdout + out.stderr, "no root on this image"
    adb("wait-for-device")
    adb("uninstall", PACKAGE)
    apk = next(Path("app/build/outputs/apk/debug").glob("*.apk"))
    folder = next(f for f in adb("shell", "ls", "-d", "/system/app/*").split() if "EasterEgg" in f or "BasicDreams" in f)
    adb("push", str(apk), "/data/local/tmp/home.apk")
    adb("shell", f"mount -t tmpfs -o mode=0755 tmpfs {folder} && cp /data/local/tmp/home.apk {folder}/{Path(folder).name}.apk"
                 f" && chmod 644 {folder}/*.apk && chcon -R u:object_r:system_file:s0 {folder}")
    adb("shell", "stop")
    time.sleep(3)
    adb("shell", "setprop", "sys.boot_completed", "0")
    adb("shell", "start")
    eventually("framework restart", lambda: adb("shell", "getprop", "sys.boot_completed"), lambda v: v == "1", 180)
    eventually("Home among the system apps", lambda: adb("shell", "pm", "list", "packages", "-s"),
               lambda v: "package:" + PACKAGE in v.split(), 60)
    time.sleep(5)
    adb("shell", "wm", "dismiss-keyguard")
    install_fixture("""<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="com.shomer.settings">
    <uses-sdk android:minSdkVersion="30" android:targetSdkVersion="30" />
    <application android:label="Wi-Fi page fixture" android:hasCode="false" android:allowBackup="false">
        <activity android:name="android.app.Activity" android:exported="true">
            <intent-filter><action android:name="android.settings.WIFI_SETTINGS" />
                <category android:name="android.intent.category.DEFAULT" /></intent-filter>
        </activity>
    </application>
</manifest>
""")
    adb("shell", "svc", "wifi", "enable")
    eventually("Wi-Fi on", wifi_on, lambda v: v == "1")
    start_home()
    wait_text("Alerts")
    key("KEYCODE_SOFT_LEFT")
    eventually("Wi-Fi box, on", tree, lambda n: focused_label(n) == "Wi-Fi, On")
    shot("wifi-on")
    key("KEYCODE_DPAD_CENTER")
    eventually("Wi-Fi off after OK", wifi_on, lambda v: v == "0")
    eventually("Wi-Fi box, off", tree, lambda n: focused_label(n) == "Wi-Fi, Off")
    shot("wifi-off")
    active(ENTRY)
    key("KEYCODE_DPAD_CENTER")
    eventually("Wi-Fi on after OK", wifi_on, lambda v: v == "1")
    eventually("Wi-Fi box, on again", tree, lambda n: focused_label(n) == "Wi-Fi, On")
    adb("shell", "input", "keyevent", "--longpress", "KEYCODE_DPAD_CENTER")
    active("com.shomer.settings/android.app.Activity")
    time.sleep(2)
    assert wifi_on() == "1", "a long press switched Wi-Fi"
    key("KEYCODE_BACK")
    active(ENTRY)
    adb("shell", "settings", "put", "global", "airplane_mode_on", "1")
    adb("shell", "am", "broadcast", "-a", "android.intent.action.AIRPLANE_MODE", "--ez", "state", "true")
    eventually("Wi-Fi box in airplane mode", tree, lambda n: focused_label(n) == "Wi-Fi, Off")
    key("KEYCODE_DPAD_CENTER")
    time.sleep(1)
    shot("wifi-airplane")
    print("airplane mode: after OK the box says", focused_label(tree()), "and wifi_on is", wifi_on())
    print("Wi-Fi box: OK switches Wi-Fi off and on, a held OK opens the Wi-Fi page passed")



# ---- DND and vibrate: real Android 11 service state, not just the tile's own state -------------------
def zen_mode():
    # The framework maintains this readback; do not write the setting to simulate DND.
    mode = adb("shell", "settings", "get", "global", "zen_mode")
    assert mode in {"0", "1", "2", "3"}, "unexpected Android zen mode: " + mode
    return int(mode)


def audio_state():
    dump = adb("shell", "dumpsys", "audio")
    mode = re.search(r"mode \(external\)\s*=\s*(SILENT|VIBRATE|NORMAL)\b", dump)
    assert mode, "Android audio service did not report the external ringer mode"
    return mode.group(1), "mHasVibrator=true" in dump and "mIsSingleVolume=true" not in dump and "mUseFixedVolume=true" not in dump


def sound_tiles(nodes, zen, ringer):
    return (has_text(nodes, "DND, " + ("On" if zen else "Off"))
            and has_text(nodes, "Vibrate, " + ("On" if ringer == "VIBRATE" else "Off")))


def read_sound(description, expected_zen, focused_tile):
    eventually(description + " framework filter", zen_mode, lambda mode: mode == expected_zen)

    def sample():
        return zen_mode(), audio_state()[0], tree()

    zen, ringer, nodes = eventually(
        description + " visible tiles and focus", sample,
        lambda state: state[0] == expected_zen and sound_tiles(state[2], state[0], state[1])
        and (focused_label(state[2]) or "").startswith(focused_tile + ", "))
    print(f"{description}: zen_mode={zen}, external ringer={ringer}, focus={focused_label(nodes)}")
    return ringer


def assert_alerts_left_blank(tile):
    nodes = tree()
    assert (focused_label(nodes) or "").startswith(tile + ", "), "not on the expected Alerts tile"
    assert has_text(nodes, "Home"), "Alerts softkey bar missing"
    assert not any(has_text(nodes, label) for label in ("Settings", "Dismiss", "Recent Apps")), "unexpected left action or Recents surface"
    for code in ("KEYCODE_SOFT_LEFT", "KEYCODE_MENU"):
        for args in ((code,), ("--longpress", code)):
            adb("shell", "input", "keyevent", *args)
            active(ENTRY)
            nodes = tree()
            assert (focused_label(nodes) or "").startswith(tile + ", "), "left key changed notification-center focus or screen"
            assert has_text(nodes, "Home")
            assert not any(has_text(nodes, label) for label in ("Settings", "Dismiss", "Recent Apps")), "left key exposed an unavailable action"


def dnd_box():
    # Normal sideload, before the separate Wi-Fi fixture installs Home as a system app.
    # Android 11's official test-shell commands grant/revoke Notification Policy Access
    # for this disposable package; no device production settings or package manifest changes.
    start_home()
    wait_text("Alerts")
    adb("shell", "cmd", "notification", "set_dnd", "off")
    adb("shell", "cmd", "notification", "disallow_dnd", PACKAGE)
    eventually("denied fixture DND off", zen_mode, lambda mode: mode == 0)
    key("KEYCODE_SOFT_LEFT")
    eventually("Alerts initial Wi-Fi focus", tree, lambda n: (focused_label(n) or "").startswith("Wi-Fi, "))
    assert_alerts_left_blank("Wi-Fi")
    # Back still returns Home; its regular left key still opens Alerts.
    key("KEYCODE_BACK")
    eventually("Home after Back", tree, lambda n: has_text(n, "Alerts") and not has_text(n, "DND, Off"))
    key("KEYCODE_SOFT_LEFT")
    eventually("Alerts after Home left", tree, lambda n: (focused_label(n) or "").startswith("Wi-Fi, "))
    for _ in range(3):
        key("KEYCODE_DPAD_RIGHT")
    read_sound("Denied DND before OK", 0, "DND")
    # Shomer Settings is absent at this point; denied access may show its unavailable
    # message but cannot silently toggle DND or launch Android Settings.
    key("KEYCODE_DPAD_CENTER")
    active(ENTRY)
    read_sound("Denied DND remains off", 0, "DND")
    assert_alerts_left_blank("DND")
    shot("dnd-denied-left-blank")

    adb("shell", "cmd", "notification", "allow_dnd", PACKAGE)
    try:
        def cycle(label):
            before = read_sound(label + " before", 0, "DND")
            key("KEYCODE_DPAD_CENTER")
            on = read_sound(label + " DND on", 1, "DND")
            shot("dnd-" + label + "-on")
            key("KEYCODE_DPAD_CENTER")
            after = read_sound(label + " DND off", 0, "DND")
            shot("dnd-" + label + "-off")
            print(f"{label} observed external ringer before/on/off: {before}/{on}/{after}")

        # First run from the actual platform-selected mode. When supported, use
        # only the app's Vibrate tile to select each starting mode, not shell writes.
        cycle("initial")
        _, supports_vibrator = audio_state()
        if supports_vibrator:
            for desired in ("NORMAL", "VIBRATE"):
                key("KEYCODE_DPAD_LEFT")
                read_sound(desired + " preparation", 0, "Vibrate")
                for _ in range(2):
                    current = audio_state()[0]
                    if current == desired:
                        break
                    key("KEYCODE_DPAD_CENTER")
                    requested = "NORMAL" if current == "VIBRATE" else "VIBRATE"
                    eventually("Vibrate toggle changes external ringer", lambda: audio_state()[0],
                               lambda mode: mode == requested)
                    read_sound(requested + " after Vibrate tile", 0, "Vibrate")
                assert audio_state()[0] == desired, "could not select the intended ringer mode using the real tile"
                key("KEYCODE_DPAD_RIGHT")
                cycle(desired.lower())
        else:
            print("Additional ring/vibrate transitions unavailable on this emulator audio configuration")

        # Other legitimate interruption filters must be read as On and turn Off
        # through the DND tile. Android itself may impose/restore silent ringer mode.
        for command, mode in (("alarms", 3), ("none", 2)):
            adb("shell", "cmd", "notification", "set_dnd", command)
            actual = read_sound(command + " externally selected", mode, "DND")
            if actual == "SILENT":
                key("KEYCODE_DPAD_LEFT")
                read_sound(command + " silent vibrate focus", mode, "Vibrate")
                key("KEYCODE_DPAD_CENTER")
                read_sound(command + " silent vibrate stays guarded", mode, "Vibrate")
                assert audio_state()[0] == "SILENT", "Vibrate altered DND-imposed silent ringer"
                key("KEYCODE_DPAD_RIGHT")
            else:
                print(f"{command} did not impose external SILENT on this Android image")
            read_sound(command + " DND focus", mode, "DND")
            shot("dnd-" + command)
            key("KEYCODE_DPAD_CENTER")
            read_sound(command + " disabled from tile", 0, "DND")
    finally:
        adb("shell", "cmd", "notification", "set_dnd", "off")
        adb("shell", "cmd", "notification", "disallow_dnd", PACKAGE)
    key("KEYCODE_BACK")
    eventually("Home restored after DND tests", tree, lambda n: has_text(n, "Alerts") and not has_text(n, "DND, Off"))
    print("Android 11 DND actual filter/readback and Alerts left/Back routing passed")


def parental_fixture_state(mode):
    adb("shell", "am", "broadcast", "-n", "com.shomer.store/.FixtureStateReceiver",
        "-a", "com.shomer.ci.PARENTAL_FIXTURE", "--es", "mode", mode)


def parental_consumer():
    # A CI-only dummy Store built with the same ephemeral debug signer as Launcher.
    adb("uninstall", PACKAGE)
    fixtures = list(Path("fakeparental/build/outputs/apk/debug").glob("*.apk"))
    assert len(fixtures) == 1, "Expected one dummy Store APK"
    assert "Success" in adb("install", "-t", str(fixtures[0]))
    install("app/build/outputs/apk/debug", PACKAGE)
    granted = adb("shell", "dumpsys", "package", PACKAGE)
    assert re.search(r"com\.shomer\.store\.permission\.READ_PARENTAL_STATE: granted=true", granted), "signature permission absent"
    start_home()
    wait_text("Alerts")
    key("KEYCODE_SOFT_RIGHT")
    eventually("ordinary Apps before restrictions", tree, drawer)
    parental_fixture_state("blocked")

    def blocked(nodes):
        return (has_text(nodes, "Apps") and has_text(nodes, "CI Store")
                and not any(has_text(nodes, label) for label in LABELS))

    nodes = eventually("ordinary apps blocked, essential Store visible", tree, blocked)
    assert focused_label(nodes), "focus missing after policy observer refresh"
    key("KEYCODE_DPAD_RIGHT")
    assert blocked(tree()), "D-pad changed restricted app visibility"
    shot("parental-blocked")
    parental_fixture_state("error")

    def unavailable(nodes):
        return blocked(nodes) and contains(nodes, "Parental controls unavailable")

    eventually("provider error retains exact restrictions and warns", tree, unavailable)
    shot("parental-unavailable")
    # Restart with provider still failing: the private cache preserves last restrictions.
    adb("shell", "am", "force-stop", PACKAGE)
    start_home()
    wait_text("Alerts")
    key("KEYCODE_SOFT_RIGHT")
    eventually("cached restrictions survive Launcher restart", tree, unavailable)
    parental_fixture_state("malformed")
    eventually("malformed state retains restrictions", tree, unavailable)
    parental_fixture_state("off")
    eventually("explicit off restores both apps and clears warning", tree,
               lambda n: drawer(n) and not contains(n, "Parental controls unavailable"))
    shot("parental-disabled")
    print("Ordinary parental consumer: signature grant, live update, essentials, error/cache, recovery and focus passed")
    # Remove the test producer and its consumer cache before the preexisting Wi-Fi fixture.
    adb("uninstall", PACKAGE)
    adb("uninstall", "com.shomer.store")
    install("app/build/outputs/apk/debug", PACKAGE)
    start_home()



def synthetic_badges():
    listener = PACKAGE + "/.NotifListener"
    receiver = "com.shomer.cifixture.launcher/.BadgeReceiver"
    def post(mode):
        adb("shell", "am", "broadcast", "-n", receiver, "--es", "mode", mode)
    def badge(n):
        wait_text("Smoke Fixture A, " + str(n) + " notifications")
        wait_text("Smoke Fixture B, " + str(n) + " notifications")
    adb("shell", "cmd", "notification", "allow_listener", listener)
    try:
        post("group")
        badge(7)
        post("replace")
        badge(3)
        post("clear")
        eventually("all synthetic badges cleared", tree, lambda nodes:
                   has_text(nodes, "Smoke Fixture A") and not contains(nodes, "Smoke Fixture A, 3 notifications"))
        post("inbox")
        badge(4)
        post("clear")
        eventually("inbox badge cleared", tree, lambda nodes: not contains(nodes, "Smoke Fixture A, 4 notifications"))
    finally:
        post("clear")
        adb("shell", "cmd", "notification", "disallow_listener", listener)


def app_actions():
    # A harmless Settings receiver with the same exported app-info contract and candidate capability.
    # The actual Settings confirmation UI is separately tested on its exact candidate.
    install_fixture("""<manifest xmlns:android="http://schemas.android.com/apk/res/android"
        package="com.shomer.settings" android:versionCode="15">
        <uses-sdk android:minSdkVersion="30" android:targetSdkVersion="30" />
        <application android:label="App info fixture" android:hasCode="false" android:allowBackup="false">
          <activity android:name="android.app.Activity" android:exported="true">
            <intent-filter><action android:name="android.settings.APPLICATION_DETAILS_SETTINGS" />
              <category android:name="android.intent.category.DEFAULT" />
              <data android:scheme="package" />
            </intent-filter>
          </activity>
        </application>
    </manifest>""")
    key("KEYCODE_SOFT_RIGHT")
    eventually("drawer app fixture", tree, drawer)
    adb("shell", "input", "keyevent", "--longpress", "KEYCODE_DPAD_CENTER")
    wait_text("Uninstall")
    wait_text("Disable")
    wait_text("App info")
    for _ in range(10):
        if focused_label(tree()) == "App info": break
        key("KEYCODE_DPAD_DOWN")
    else: raise AssertionError("App info option not D-pad reachable")
    key("KEYCODE_DPAD_CENTER")
    active("com.shomer.settings/android.app.Activity")
    key("KEYCODE_BACK")
    active(ENTRY)
    eventually("drawer after app info", tree, drawer)
    key("KEYCODE_BACK")
    print("App icon long press includes eligible management choices, App info opens explicit Settings fixture.")


def main():
    assert adb("shell", "getprop", "ro.kernel.qemu") == "1", "Disposable emulator only"
    part = os.environ.get("PART", "all")
    assert part in ("all", "home-calendar", "dnd", "parental", "wifi"), part
    add_drawer_fixture()
    install("app/build/outputs/apk/debug", PACKAGE)
    start_home()
    wait_text("Alerts")  # The Home soft key caption, not a listener operation.
    if part == "dnd":
        dnd_box()
        return
    if part == "parental":
        parental_consumer()
        return
    if part == "wifi":
        wifi_box()
        return
    card_without_calendar()
    key("KEYCODE_SOFT_RIGHT")
    before = eventually("Apps drawer and fixture aliases", tree, drawer)
    start = focused_label(before)
    assert start, "Drawer did not focus an app"
    for direction in ("RIGHT", "LEFT", "DOWN", "UP"):
        key("KEYCODE_DPAD_" + direction)
        moved = focused_label(tree())
        if moved and moved != start:
            break
    else:
        raise AssertionError("D-pad did not move drawer focus")
    # Restore original Home navigation plus optional drawer boundaries.
    key("KEYCODE_BACK")
    eventually("return to Home", tree, lambda nodes: has_text(nodes, "Alerts") and not drawer(nodes))
    key("KEYCODE_SOFT_RIGHT")
    first = focused_label(eventually("drawer first", tree, drawer))
    key("KEYCODE_DPAD_UP")
    assert focused_label(tree()) == first, "Default Up must stop at first"
    synthetic_badges()
    key("KEYCODE_DPAD_LEFT")
    eventually("first Left returns Home", tree, lambda nodes: has_text(nodes, "Alerts") and not drawer(nodes))
    key("KEYCODE_SOFT_RIGHT")
    last = focused_label(eventually("drawer reopened", tree, drawer))
    for _ in range(60):
        key("KEYCODE_DPAD_RIGHT")
        next_label = focused_label(tree())
        assert next_label, "Drawer lost focus"
        if next_label == last: break
        last = next_label
    else: raise AssertionError("Right did not stop at last app")
    assert last != first, "Fixture should have multiple apps"
    key("KEYCODE_BACK")
    eventually("Home before settings", tree, lambda nodes: has_text(nodes, "Alerts") and not drawer(nodes))
    adb("shell", "input", "keyevent", "--longpress", "KEYCODE_SOFT_RIGHT")
    wait_text("Home settings")
    wait_text("Loop to Home")
    for _ in range(7): key("KEYCODE_DPAD_DOWN")
    key("KEYCODE_DPAD_RIGHT")
    wait_text("Loop to Home, On")
    key("KEYCODE_BACK")
    for direction in ("UP","RIGHT","DOWN"):
        key("KEYCODE_SOFT_RIGHT")
        initial = focused_label(eventually("open drawer with loop", tree, drawer))
        for _ in range(60):
            key("KEYCODE_DPAD_" + direction)
            nodes = tree()
            if has_text(nodes,"Alerts") and not drawer(nodes): break
            assert focused_label(nodes) != initial, "Loop stayed or wrapped to first instead of Home"
        else: raise AssertionError("Loop did not return Home")
    key("KEYCODE_SOFT_RIGHT")
    eventually("open restored drawer", tree, drawer)
    key("KEYCODE_SOFT_LEFT")
    eventually("original Home softkey", tree, lambda nodes: has_text(nodes, "Alerts") and not drawer(nodes))
    print("Launcher Android 11 Home/drawer/physical-key-event focus flow passed")
    # Use the 240x320 Flip 2 viewport when exercising long Calendar labels.
    adb("shell", "wm", "size", "240x320")
    adb("shell", "wm", "density", "160")
    adb("shell", "cmd", "uimode", "night", "no")
    card_from_calendar()
    card_in_the_zmanim_language()
    card_styles()
    adb("shell", "wm", "size", "reset")
    adb("shell", "wm", "density", "reset")
    if part == "home-calendar":
        start_home()
        app_actions()
    if part == "home-calendar":
        return
    dnd_box()
    parental_consumer()
    wifi_box()


if __name__ == "__main__":
    main()
