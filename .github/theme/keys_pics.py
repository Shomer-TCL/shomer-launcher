#!/usr/bin/env python3
"""The Apps grid's key order, explicit Home softkey, and Battery saver, on a running 240x320 Android 11 emulator with setup.py done."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

OUT = Path(sys.argv[1]); OUT.mkdir(exist_ok=True)
bad = []


def sh(c):
    return subprocess.run(["adb", "shell", c], capture_output=True, text=True, timeout=90).stdout


def key(k, wait=.5):
    sh(f"input keyevent {k}"); time.sleep(wait)


def pic(name):
    time.sleep(1)
    (OUT / f"{name}.png").write_bytes(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout)


def look():
    """(page text, focused item's description, all texts) on the screen now."""
    for _ in range(4):
        x = sh("uiautomator dump /data/local/tmp/w.xml >/dev/null 2>&1; cat /data/local/tmp/w.xml")
        try:
            nodes = list(ET.fromstring(x[x.index("<?xml"):]).iter("node"))
        except (ValueError, ET.ParseError):
            time.sleep(1); continue
        texts = [n.get("text") for n in nodes]
        page = next((t for t in texts if re.fullmatch(r"(List · )?\d+ of \d+", t or "")), "")
        focus = next((n.get("content-desc") or n.get("text") for n in nodes if n.get("focused") == "true"), None)
        return page, focus, texts
    return "", None, []


def check(what, ok, got=""):
    print("ok  " if ok else "BAD ", what, got, flush=True)
    if not ok:
        bad.append(f"{what} {got}")


def in_apps(l): return bool(l[0])   # only Apps names a page; "Apps" is also a soft key on Home


def home():
    sh("am start -W -a android.intent.action.MAIN -c android.intent.category.HOME -n com.shomer.launcher/.HomeActivity"); time.sleep(2)


def columns(n, COLS, PER):
    order = []
    for start in range(0, n, PER):
        page = range(start, min(n, start + PER))
        order += [i for c in range(COLS) for i in page if (i - start) % COLS == c]
    return order


def walk(view, COLS, PER):
    home(); key("SOFT_RIGHT", 2)
    first = look()
    check(view + ": Apps opened", in_apps(first), first[:2])
    # Reopening remembers the selection: explicitly move to the start before walking.
    for _ in range(60):
        key("DPAD_LEFT", .03)
    first = look()
    apps = [first[:2]]
    while len(apps) < 60:                       # Right, until the bounded last app
        if len(apps) in (COLS, COLS + 1, PER, PER + 1):
            pic(view + f"-right-{len(apps) - 1}")
        key("DPAD_RIGHT"); now = look()[:2]
        if now == apps[-1]:
            break
        apps.append(now)
    pic(view + "-right-stops-on-the-last")
    n = len(apps)
    print(n, "apps by Right:", apps)
    check(view + ": more than two pages, the last one short", n > 2 * PER and n % PER, n)
    check(view + ": Right passes each app once and stops", len(set(apps)) == n and n < 60)
    check(view + ": Right fills each page before the next", [a[0].split()[0] for a in apps if a[0]] == [str(i // PER + 1) for i in range(n)])
    for _ in range(n - 1):
        key("DPAD_LEFT", .03)
    want = columns(n, COLS, PER)
    for step, i in enumerate(want[1:] + [want[-1]], 1):   # Down walks columns, stops on last
        key("DPAD_DOWN"); now = look()[:2]
        if step in (1, PER // COLS, PER - 1, PER):
            pic(view + f"-down-{step}")
        check(view + f": Down {step} is app {i}", now == apps[i], now)
    for _ in range(n - 1):
        key("DPAD_UP", .03)
    key("DPAD_UP"); now = look()[:2]
    check(view + ": Up on the very first app does nothing", now == apps[0], now)
    for i in range(n - 1):                      # Right to the last app, then all the way back
        key("DPAD_RIGHT", .25)
    time.sleep(1); now = look()[:2]
    check(view + ": on the last app", now == apps[-1], now); pic(view + "-last-page")
    for i in range(n - 2, 0, -1):
        key("DPAD_LEFT"); now = look()[:2]
        if i in (PER, PER - 1):
            pic(view + f"-left-back-to-{i}")
        check(view + f": Left to app {i}", now == apps[i], now)
    sh("input keyevent --longpress KEYCODE_DPAD_LEFT"); time.sleep(1)   # one press and one repeat, from the second app
    now = look()
    check(view + ": a held Left stops on the first app", in_apps(now) and now[:2] == apps[0], now[:2]); pic(view + "-held-left-stops-on-first")
    key("DPAD_LEFT", 1.5); now = look()
    check(view + ": a fresh Left stays in Apps", in_apps(now) and now[:2] == apps[0], now[:2])
    key("SOFT_LEFT"); now = look()
    check(view + ": explicit Home softkey", not in_apps(now), now[1]); pic(view + "-softkey-went-home")

    key("SOFT_RIGHT", 1.5)                      # Up, from the last column's last app back to the first
    for i in range(n - 1):
        key("DPAD_DOWN", .25)
    time.sleep(1); now = look()[:2]
    check(view + ": Down's last app", now == apps[want[-1]], now)
    for i in reversed(want[:-1]):
        key("DPAD_UP"); now = look()[:2]
        check(view + f": Up to app {i}", now == apps[i], now)


walk("grid", 3, 9)
key("POUND", 1.5); pic("list")              # the list: Left turns back and stays at first page
key("DPAD_RIGHT", 1); now = look()
check("list: Right is page 2", now[0].startswith("List · 2 of"), now[:2])
key("DPAD_LEFT", 1); now = look()
check("list: Left from page 2 is page 1", now[0].startswith("List · 1 of"), now[:2])
key("DPAD_LEFT", 1.5); now = look()
check("list: Left on page 1 stays in Apps", in_apps(now), now[1])
key("SOFT_LEFT", 1); now = look()
check("list: Home softkey exits", not in_apps(now), now[1])

sh("am force-stop com.shomer.launcher")       # the big grid, as Home settings stores it
sh("""run-as com.shomer.launcher sh -c 'sed -i -e "/appsView/d" -e "s#</map>#<int name=\\"appsView\\" value=\\"1\\" /></map>#" shared_prefs/home.xml'""")
walk("big", 2, 6)

night = lambda: "-night-" in sh("am get-config").replace("-notnight-", "-light-")
sh("cmd battery unplug; cmd battery set level 50")
for mode, yn in (("light", "no"), ("dark", "yes")):
    sh("cmd uimode night " + yn); time.sleep(2); home()
    check(mode + " chosen", night() == (mode == "dark")); pic(f"saver-{mode}-1-before")
    print(sh("cmd power set-mode 1")); time.sleep(3)
    check(mode + ": saver on is dark", night() and "1" in sh("settings get global low_power")); pic(f"saver-{mode}-2-on")
    sh("cmd power set-mode 0"); time.sleep(3)
    check(mode + ": saver off is " + mode, night() == (mode == "dark")); pic(f"saver-{mode}-3-off")
# A restart in the middle of the saver. The emulator's own battery, so that it's still low and off the charger after it.
subprocess.run(["adb", "emu", "power", "ac", "off"]); subprocess.run(["adb", "emu", "power", "status", "discharging"])
subprocess.run(["adb", "emu", "power", "capacity", "40"])
sh("cmd battery reset; cmd uimode night no"); time.sleep(2); sh("cmd power set-mode 1"); time.sleep(3)
check("restart: saver on is dark before it", night())
subprocess.run(["adb", "reboot"]); time.sleep(15); subprocess.run(["adb", "wait-for-device"], timeout=300)
for _ in range(90):
    if sh("getprop sys.boot_completed").strip() == "1":
        break
    time.sleep(3)
time.sleep(20); sh("wm dismiss-keyguard"); home()
low = sh("settings get global low_power").strip()
check("restart: the saver is on again", low == "1", low); check("restart: dark while it's on", night() == (low == "1")); pic("saver-restart-1-still-on")
sh("cmd power set-mode 0"); time.sleep(3)
check("restart: saver off is light", not night()); pic("saver-restart-2-off")
crash = sh("logcat -d -b crash")
check("no crash", "com.shomer.launcher" not in crash, crash[-2000:] if "com.shomer.launcher" in crash else "")
print("PROBLEMS:" if bad else "ALL AS WANTED", *bad, sep="\n")
sys.exit(bool(bad))
