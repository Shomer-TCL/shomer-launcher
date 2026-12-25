#!/usr/bin/env python3
"""Disposable unprivileged Android-11 Store + Home UI compatibility check."""
import os
import pathlib
import re
import subprocess
import time
import xml.etree.ElementTree as ET

STORE = "com.shomer.store"
HOME = "com.shomer.launcher"
BLOCK = "com.shomer.cifixture.pairblocked"
ALLOW = "com.shomer.cifixture.pairallowed"
BLOCK_LABEL = "Pair blocked dummy"
ALLOW_LABEL = "Pair allowed dummy"
PAIR = pathlib.Path(os.environ["PAIR_APKS"])
OUT = pathlib.Path(os.environ.get("SHOTS", "pair-shots"))
UI = "/sdcard/ordinary-pair-window.xml"
URI = "content://com.shomer.store.parental/state"
PERM = "com.shomer.store.permission.READ_PARENTAL_STATE"
EXPECTED = {STORE, HOME, BLOCK, ALLOW}
# Synthetic only. Never log or capture a password screen.
PIN = "2468"


def adb(*args, check=True):
    return subprocess.run(["adb", *args], check=check, timeout=45, stdout=subprocess.PIPE,
                          stderr=subprocess.STDOUT, text=True).stdout.strip()


def until(message, observe, seconds=45):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        try:
            found = observe()
            if found:
                return found
        except (subprocess.CalledProcessError, ET.ParseError):
            pass
        time.sleep(0.5)
    raise AssertionError("Timed out: " + message)


def ui():
    adb("shell", "rm", "-f", UI)
    adb("shell", "uiautomator", "dump", UI, check=False)
    try:
        return ET.fromstring(adb("exec-out", "cat", UI, check=False))
    except ET.ParseError:
        return ET.Element("hierarchy")


def shown(root, label):
    return any(n.get("text") == label or n.get("content-desc") == label for n in root.iter("node"))


def contains(root, prefix):
    return any((n.get("text") or "").startswith(prefix) or
               (n.get("content-desc") or "").startswith(prefix) for n in root.iter("node"))


def focused_store_row(root, label):
    return next((n for n in root.iter("node") if n.get("focused") == "true" and
                 n.get("package") == STORE and any(
                     x.get("resource-id", "").endswith("/row_title") and x.get("text") == label
                     for x in n.iter("node"))), None)


def row_has(root, label, badge, package):
    for n in root.iter("node"):
        children = list(n.iter("node"))
        titles = [x.get("text") for x in children if x.get("resource-id", "").endswith("/row_title")]
        if n.get("package") == STORE and titles == [label]:
            if any(x.get("resource-id", "").endswith("/row_badge") and x.get("text") == badge
                   for x in children) and any(x.get("text") == package for x in children):
                return True
    return False


def key(name):
    adb("shell", "input", "keyevent", "KEYCODE_" + name)


def active(component):
    def check():
        return any(component in line and "ResumedActivity" in line
                   for line in adb("shell", "dumpsys", "activity", "activities").splitlines())
    until(component, check)


def launch(component):
    result = adb("shell", "am", "start", "-W", "-a", "android.intent.action.MAIN", "-n", component)
    assert re.search(r"(?m)^Status:\s+ok\s*$", result), "Activity did not open"
    active(component)


def packages():
    return {x.removeprefix("package:").strip() for x in adb("shell", "pm", "list", "packages", "-3").splitlines()}


def offline():
    return re.search(r"(?mi)^\s*Active default network:\s*none\s*$", adb("shell", "dumpsys", "connectivity"))


def no_guard_action():
    guard = adb("logcat", "-d", "-s", "ShomerGuard:W")
    if re.search(r"removing\s+\S+|uninstall\s+\S+\s+refused", guard, re.I):
        raise AssertionError("Unexpected Guard removal branch; refusing to continue the pair test")


def safe_inventory(wanted):
    no_guard_action()
    assert packages() == wanted, "Unexpected emulator app inventory"
    assert offline(), "Emulator network must stay offline"
    assert adb("shell", "id", "-u") == "2000", "Refusing privileged shell"


def install(path):
    assert "Success" in adb("install", "-t", str(path)), "Fixture installation failed"


def focus_and_select(label, *, limit=65):
    # Move only and inspect exact row ownership; never activate any unrelated row.
    for direction in ("DPAD_DOWN", "DPAD_UP", "DPAD_DOWN"):
        for _ in range(limit):
            no_guard_action()
            root = ui()
            if focused_store_row(root, label) is not None:
                key("DPAD_CENTER")
                return
            key(direction)
    raise AssertionError("Refusing to activate without exact focus: " + label)


def menu(label):
    key("MENU")
    focus_and_select(label, limit=12)


def owner_no():
    for n in ui().iter("node"):
        children = list(n.iter("node"))
        if [x.get("text") for x in children if x.get("resource-id", "").endswith("/row_title")] == ["Device owner"]:
            if any(x.get("text") == "No" for x in children):
                return True
    return False


def credential(heading):
    until(heading, lambda: shown(ui(), heading))
    adb("shell", "input", "text", PIN)
    key("DPAD_CENTER")


def open_parental(*, initial=False):
    launch(STORE + "/.MainActivity")
    menu("Parental controls")
    active(STORE + "/.OrdinaryParentalActivity")
    if initial:
        credential("New password")
        credential("Repeat password")
    else:
        credential("Parental controls password")
    until("authorized parental rows", lambda: shown(ui(), "Controls off") or shown(ui(), "Controls on"))
    no_guard_action()
    print("PASS Store owner UI authorized" + (" (new synthetic PIN)" if initial else ""))


def select_control(previous, after):
    until(previous, lambda: shown(ui(), previous))
    focus_and_select(previous)
    until(after, lambda: shown(ui(), after))
    print("PASS Store control row: " + after)


def select_block():
    # Row itself identifies the exact package, not just a user-visible name.
    for direction in ("DPAD_DOWN", "DPAD_UP", "DPAD_DOWN"):
        for _ in range(65):
            no_guard_action()
            root = ui()
            n = focused_store_row(root, BLOCK_LABEL)
            if n is not None:
                assert any(x.get("text") == BLOCK for x in n.iter("node")), "wrong fixture package"
                assert row_has(n, BLOCK_LABEL, "Allowed", BLOCK), "unexpected initial policy"
                key("DPAD_CENTER")
                until("dummy is blocked", lambda: row_has(ui(), BLOCK_LABEL, "Blocked", BLOCK))
                print("PASS Store blocked exact synthetic package")
                return
            key(direction)
    raise AssertionError("No exactly focused blockable dummy row")


def expected_choice_remains():
    # Reauthentication starts at the first row; scroll to the dummy without making any change.
    for direction in ("DPAD_DOWN", "DPAD_UP", "DPAD_DOWN"):
        for _ in range(65):
            root = ui()
            n = focused_store_row(root, BLOCK_LABEL)
            if n is not None:
                assert row_has(n, BLOCK_LABEL, "Blocked", BLOCK), "Block preference was lost"
                return
            key(direction)
    raise AssertionError("Could not confirm remembered dummy choice")


def shot(name):
    OUT.mkdir(parents=True, exist_ok=True)
    data = subprocess.run(["adb", "exec-out", "screencap", "-p"], check=True,
                          capture_output=True, timeout=30).stdout
    assert data.startswith(b"\x89PNG"), "Screenshot failed"
    (OUT / (name + ".png")).write_bytes(data)


def focused_launcher(root):
    meta = next((n.get("text") for n in root.iter("node")
                 if (n.get("text") or "").startswith("List ·")), "")
    return next(((n.get("content-desc"), n.get("bounds"), meta) for n in root.iter("node")
                 if n.get("package") == HOME and n.get("focused") == "true" and n.get("content-desc")), None)


def drawer_list():
    launch(HOME + "/.HomeActivity")
    until("Home Alerts caption", lambda: shown(ui(), "Alerts"))
    key("SOFT_RIGHT")
    until("Apps", lambda: shown(ui(), "Apps"))
    root = ui()
    if not contains(root, "List ·") and not shown(root, "List"):
        key("POUND")
    until("Apps list", lambda: contains(ui(), "List ·") or shown(ui(), "List"))


def traverse_drawer():
    root = ui()
    first = focused_launcher(root)
    assert first, "No initial focus in Launcher Apps list"
    seen = {first}
    for _ in range(80):
        key("DPAD_DOWN")
        # The real list wraps at the end. A repeated non-first label is ambiguous.
        label = until("moving D-pad focus", lambda: focused_launcher(ui()))
        if label == first:
            return {identity[0] for identity in seen}
        assert label not in seen, "Apps list repeated an unexpected label"
        seen.add(label)
    raise AssertionError("Apps list did not wrap safely")


def expect_home(blocked, name):
    drawer_list()
    wanted = {ALLOW_LABEL, "Store"} | (set() if blocked else {BLOCK_LABEL})
    # Wait for an async Store read, checking the full focus cycle on each observation.
    def attempt():
        labels = traverse_drawer()
        return labels if wanted <= labels and (BLOCK_LABEL not in labels if blocked else True) else None
    labels = until("expected ordinary Launcher Apps after policy refresh", attempt, seconds=60)
    assert not contains(ui(), "Parental controls unavailable"), "compatible producer became unavailable"
    safe_inventory(EXPECTED)
    shot(name)
    print(f"PASS {name}: exact blocked visibility={blocked}, allowed dummy and essential Store visible, D-pad cycle {len(labels)} rows")


def main():
    lines = [x.split() for x in adb("devices").splitlines()[1:] if x.strip()]
    assert len(lines) == 1 and re.fullmatch(r"emulator-\d+", lines[0][0]) and lines[0][1] == "device", "fresh emulator only"
    assert adb("shell", "id", "-u") == "2000", "Refusing privileged shell"
    assert not packages(), "Refusing non-empty user-app partition"
    adb("shell", "wm", "size", "240x320")
    adb("shell", "wm", "density", "160")
    adb("shell", "wm", "dismiss-keyguard")
    adb("shell", "svc", "data", "disable")
    adb("shell", "svc", "wifi", "disable")
    until("offline before Store startup", offline)
    baseline_adb = adb("shell", "settings", "get", "global", "adb_enabled")
    adb("logcat", "-c")
    # Existing Store standalone safety rule: its first startup must be the sole
    # ordinary user app. Any removal branch stops this independent pair test.
    install(PAIR / "store.apk")
    assert "/data/app/" in adb("shell", "pm", "path", STORE)
    launch(STORE + "/.MainActivity")
    until("offline Store catalog", lambda: contains(ui(), "Offline:"))
    menu("About")
    until("Store reports Device owner No", owner_no)
    key("BACK")
    safe_inventory({STORE})
    print("PASS Store initially offline, ordinary user app, device owner No, idle guard")
    for name in ("home.apk", "blocked.apk", "allowed.apk"):
        install(PAIR / name)
        no_guard_action()
    safe_inventory(EXPECTED)
    assert "/data/app/" in adb("shell", "pm", "path", HOME)
    granted = adb("shell", "dumpsys", "package", HOME)
    assert re.search(re.escape(PERM) + r": granted=true", granted), "signature permission not granted"
    denied = adb("shell", "content", "query", "--uri", URI, check=False)
    assert "Permission Denial" in denied or "SecurityException" in denied, "untrusted shell was not denied"
    print("PASS actual Store provider permission granted to same-fixture-signed Home; untrusted shell denied")

    expect_home(False, "initial")
    open_parental(initial=True)
    select_control("Controls off", "Controls on")
    select_block()
    shot("store-dummy-blocked")
    expect_home(True, "blocked")
    adb("shell", "am", "force-stop", HOME)
    expect_home(True, "blocked-after-restart")
    open_parental()
    select_control("Controls on", "Controls off")
    expected_choice_remains()
    shot("store-off-retains-choice")
    expect_home(False, "off-restored")
    open_parental()
    select_control("Controls off", "Controls on")
    expected_choice_remains()
    expect_home(True, "reenabled")
    # End in off state for the disposable data only.
    open_parental()
    select_control("Controls on", "Controls off")
    expect_home(False, "final-off")
    safe_inventory(EXPECTED)
    assert baseline_adb == adb("shell", "settings", "get", "global", "adb_enabled"), "ADB setting changed"
    crash = adb("logcat", "-b", "crash", "-d")
    assert not re.search(r"Process:\s+(?:com\.shomer\.store|com\.shomer\.launcher)(?:\W|$)", crash), "app crash detected"
    print("PASS actual two-app ordinary policy: owner UI/PIN, exact block, essentials, off/re-enable, restart/resume, no installer operation")


if __name__ == "__main__":
    main()
