#!/usr/bin/env python3
"""Puts Home, a stand-in Calendar and empty stand-ins for the Shomer apps on a disposable emulator, for pictures."""
import os
import subprocess
import sys
import tempfile
import time
from pathlib import Path

HOME = "com.shomer.launcher"
APPS = "phone messages contacts clock gallery music files recorder calculator camera store settings".split()
APPS += [f"extra{i}" for i in range(int(sys.argv[1]) if len(sys.argv) > 1 else 0)]   # more pages


def adb(*args):
    out = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=120)
    print("$", *args, (out.stdout + out.stderr).strip()[-200:])
    return out.stdout


tools = Path(os.environ["ANDROID_HOME"]) / "build-tools" / "34.0.0"
android = Path(os.environ["ANDROID_HOME"]) / "platforms" / "android-34" / "android.jar"


def run(tool, *args):
    subprocess.run([str(tools / tool), *map(str, args)], check=True, timeout=60)


with tempfile.TemporaryDirectory() as scratch:
    tmp = Path(scratch)
    ks = tmp / "fixture.keystore"   # a throwaway key, for these stand-ins only
    subprocess.run([str(Path(os.environ["JAVA_HOME"]) / "bin" / "keytool"), "-genkeypair", "-keystore", str(ks),
                    "-storetype", "PKCS12", "-storepass", "fixture", "-alias", "fixture", "-keyalg", "RSA", "-keysize",
                    "2048", "-validity", "1", "-dname", "CN=Shomer CI fixture"], check=True, timeout=60)
    for app in APPS:
        manifest = tmp / "AndroidManifest.xml"
        manifest.write_text(f"""<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.shomer.{app}">
    <uses-sdk android:minSdkVersion="30" android:targetSdkVersion="30" />
    <application android:label="{app.title()}" android:hasCode="false" android:allowBackup="false">
        <activity android:name="android.app.Activity" android:exported="true">
            <intent-filter><action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" /></intent-filter>
        </activity>
    </application>
</manifest>
""")
        raw, apk = tmp / "raw.apk", tmp / f"{app}.apk"
        run("aapt", "package", "-f", "-M", manifest, "-I", android, "-F", raw)
        run("zipalign", "-f", "4", raw, apk)
        run("apksigner", "sign", "--ks", ks, "--ks-pass", "pass:fixture", apk)
        adb("install", "-t", str(apk))

adb("install", "-t", str(next(Path("fakecalendar/build/outputs/apk/debug").glob("*.apk"))))
assert "Success" in adb("install", "-t", str(next(Path("app/build/outputs/apk/debug").glob("*.apk"))))
adb("shell", "wm", "dismiss-keyguard")
adb("shell", "wm", "size", "240x320")
adb("shell", "wm", "density", "160")
adb("shell", "svc", "wifi", "enable")
adb("shell", "cmd", "notification", "allow_listener", f"{HOME}/{HOME}.NotifListener")
adb("shell", "appops", "set", HOME, "WRITE_SETTINGS", "allow")
adb("shell", "cmd notification post -t 'Dovid' one 'Running 10 min late'")
adb("shell", "cmd notification post -t 'Bank' two 'Your code is 482913'")
time.sleep(3)
