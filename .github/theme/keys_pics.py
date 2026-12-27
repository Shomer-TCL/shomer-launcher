#!/usr/bin/env python3
"""The Apps grid's key order, Left to Home, and Battery saver, on a running 240x320 Android 11 emulator with setup.py done."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

OUT = Path(sys.argv[1]); OUT.mkdir(exist_ok=True)
COLS, PER = 3, 9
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
        page = next((t for t in texts if re.fullmatch(r"\d+ of \d+", t or "")), "")
        focus = next((n.get("content-desc") or n.get("text") for n in nodes if n.get("focused") == "true"), None)
        return page, focus, texts
    return "", None, []


def check(what, ok, got=""):
    print("ok  " if ok else "BAD ", what, got, flush=True)
    if not ok:
        bad.append(f"{what} {got}")


def in_apps(l): return "Apps" in l[2]


def home():
    sh("am start -W -a android.intent.action.MAIN -c android.intent.category.HOME -n com.shomer.launcher/.HomeActivity"); time.sleep(2)


def columns(n):
    order = []
    for start in range(0, n, PER):
        page = range(start, min(n, start + PER))
        order += [i for c in range(COLS) for i in page if (i - start) % COLS == c]
    return order


home(); key("SOFT_RIGHT", 2)
first = look()
check("Apps opened", in_apps(first), first[:2])
apps = [first[:2]]
while len(apps) < 60:                       # Right, until it comes round to the first
    if len(apps) in (3, 4, 9, 10):
        pic(f"right-{len(apps) - 1}")
    key("DPAD_RIGHT"); now = look()[:2]
    if now == apps[0]:
        break
    apps.append(now)
pic("right-past-the-last-is-the-first")
n = len(apps)
print(n, "apps by Right:", apps)
check("Right passes each app once and comes round", len(set(apps)) == n and n < 60)
check("Right stays 9 apps on a page", [a[0].split()[0] for a in apps if a[0]] == [str(i // PER + 1) for i in range(n)])
want = columns(n)
for step, i in enumerate(want[1:] + [0], 1):   # Down: by columns, on over the pages, round to the first
    key("DPAD_DOWN"); now = look()[:2]
    if step in (1, 2, 3, 9):
        pic(f"down-{step}")
    check(f"Down {step} is app {i}", now == apps[i], now)
key("DPAD_UP"); now = look()[:2]
check("Up on the very first app does nothing", now == apps[0], now)
for i in range(n - 1):                      # Right to the last app, then all the way back
    key("DPAD_RIGHT", .25)
time.sleep(1); now = look()[:2]
check("on the last app", now == apps[-1], now); pic("last-page")
for i in range(n - 2, 0, -1):
    key("DPAD_LEFT"); now = look()[:2]
    if i in (9, 8, 3, 2):
        pic(f"left-back-to-{i}")
    check(f"Left to app {i}", now == apps[i], now)
sh("input keyevent --longpress KEYCODE_DPAD_LEFT"); time.sleep(1)   # one press and one repeat, from the second app
now = look()
check("a held Left stops on the first app", in_apps(now) and now[:2] == apps[0], now[:2]); pic("held-left-stops-on-first")
key("DPAD_LEFT", 1.5); now = look()
check("a fresh Left goes home", not in_apps(now), now[1]); pic("left-went-home")

key("SOFT_RIGHT", 1.5)                      # Up, from the last column's last app back to the first
for i in range(n - 1):
    key("DPAD_DOWN", .25)
time.sleep(1); now = look()[:2]
check("Down's last app", now == apps[want[-1]], now)
for i in reversed(want[:-1]):
    key("DPAD_UP"); now = look()[:2]
    check(f"Up to app {i}", now == apps[i], now)

key("POUND", 1.5); pic("list")              # the list: Left turns back, on its first page it goes home
key("DPAD_RIGHT", 1); key("DPAD_LEFT", 1); now = look()
check("list: Left from page 2 is page 1", in_apps(now), now[1])
key("DPAD_LEFT", 1.5); now = look()
check("list: Left on page 1 goes home", not in_apps(now), now[1])

night = lambda: "-night-" in sh("am get-config").replace("-notnight-", "-light-")
sh("cmd battery unplug; cmd battery set level 50")
for mode, yn in (("light", "no"), ("dark", "yes")):
    sh("cmd uimode night " + yn); time.sleep(2); home()
    check(mode + " chosen", night() == (mode == "dark")); pic(f"saver-{mode}-1-before")
    print(sh("cmd power set-mode 1")); time.sleep(3)
    check(mode + ": saver on is dark", night() and "1" in sh("settings get global low_power")); pic(f"saver-{mode}-2-on")
    sh("cmd power set-mode 0"); time.sleep(3)
    check(mode + ": saver off is " + mode, night() == (mode == "dark")); pic(f"saver-{mode}-3-off")
crash = sh("logcat -d -b crash")
check("no crash", "com.shomer.launcher" not in crash, crash[-2000:] if "com.shomer.launcher" in crash else "")
print("PROBLEMS:" if bad else "ALL AS WANTED", *bad, sep="\n")
sys.exit(bool(bad))
