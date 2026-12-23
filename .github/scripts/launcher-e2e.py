#!/usr/bin/env python3
"""Exercise the built Android APK on a disposable emulator."""
import os
import subprocess
import tempfile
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


def add_drawer_fixture():
    # Disposable no-code package. Alias entries let the drawer prove movement
    # even when the emulator's stock apps are intentionally hidden by Shomer.
    root = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    tools = root / "build-tools" / "34.0.0"
    with tempfile.TemporaryDirectory() as scratch:
        tmp = Path(scratch)
        manifest = tmp / "AndroidManifest.xml"
        manifest.write_text("""<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="com.shomer.cifixture.launcher">
    <uses-sdk android:minSdkVersion="30" android:targetSdkVersion="30" />
    <application android:label="Smoke Fixture" android:hasCode="false" android:allowBackup="false">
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
""")
        source, fixture = tmp / "fixture-raw.apk", tmp / "fixture.apk"
        def run(tool, *args):
            subprocess.run([str(tools / tool), *map(str, args)], check=True, timeout=30)
        run("aapt", "package", "-f", "-M", manifest, "-I",
            root / "platforms" / "android-34" / "android.jar", "-F", source)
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
    wait_contains("3/3 · CI Test City")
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


def main():
    add_drawer_fixture()
    install("app/build/outputs/apk/debug", PACKAGE)
    start_home()
    wait_text("Alerts")  # The Home soft key caption, not a listener operation.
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
    key("KEYCODE_BACK")
    active(ENTRY)
    eventually("return to Home", tree, lambda nodes: has_text(nodes, "Alerts") and not drawer(nodes))
    print("Launcher Android 11 Home/drawer/physical-key-event focus flow passed")
    card_from_calendar()


if __name__ == "__main__":
    main()
