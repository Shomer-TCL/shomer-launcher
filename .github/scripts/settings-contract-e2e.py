#!/usr/bin/env python3
"""Only synthetic packages on a disposable emulator; no Settings app or privileged calls."""
import os
import pathlib
import re
import subprocess

OUT = pathlib.Path(os.environ["CONTRACT_APKS"])
CONSUMER = "com.shomer.settings.cifixture"
STORE = "com.shomer.store"
INSTRUMENT = CONSUMER + "/com.shomer.settings.ReaderInstrumentation"


def adb(*args, check=True):
    return subprocess.run(["adb", *args], check=check, text=True, timeout=120,
                          stdout=subprocess.PIPE, stderr=subprocess.STDOUT).stdout.strip()


def packages():
    return {line.removeprefix("package:").strip() for line in adb("shell", "pm", "list", "packages", "-3").splitlines()}


def install(name, replace=False):
    args = ["install", "-t"] + (["-r"] if replace else []) + [str(OUT / (name + ".apk"))]
    assert "Success" in adb(*args), "synthetic fixture install failed"


def test(mode):
    log = adb("shell", "am", "instrument", "-w", "-r", "-e", "mode", mode, INSTRUMENT)
    print(log, flush=True)
    assert "INSTRUMENTATION_CODE: -1" in log and "PASS " in log and "FAIL ordinary Settings" not in log, mode + " failed"
    return log


def main():
    lines = [x.split() for x in adb("devices").splitlines()[1:] if x.strip()]
    assert len(lines) == 1 and re.fullmatch(r"emulator-\d+", lines[0][0]) and lines[0][1] == "device"
    assert adb("shell", "id", "-u") == "2000" and not packages(), "fresh unprivileged emulator only"

    install("consumer")
    assert packages() == {CONSUMER}
    test("absent")
    install("legacy")
    assert packages() == {CONSUMER, STORE}
    test("legacy")
    install("modernmissing", replace=True)
    test("modernmissing")

    # Same-signed fixture producer must be installed before consumer requests
    # its permission. No actual Store/Settings APK or user data in this emulator.
    assert "Success" in adb("uninstall", CONSUMER)
    install("producer", replace=True)
    install("consumer")
    assert packages() == {CONSUMER, STORE}
    granted = adb("shell", "dumpsys", "package", CONSUMER)
    assert re.search(r"com\.shomer\.store\.permission\.READ_PARENTAL_STATE: granted=true", granted)
    shell = adb("shell", "content", "query", "--uri", "content://com.shomer.store.parental/state", check=False)
    assert "Permission Denial" in shell or "SecurityException" in shell, "untrusted shell was not denied"
    print("PASS untrusted shell denied read", flush=True)

    provider = test("provider")
    assert "Success" in adb("uninstall", CONSUMER)
    install("consumer-wrong-signer")
    assert packages() == {CONSUMER, STORE}
    test("denied")
    assert adb("shell", "id", "-u") == "2000" and packages() == {CONSUMER, STORE}
    print("PASS actual Android11 resolver, signature, observer and malformed/error/revision fixtures", flush=True)
    # The exact Settings memory class intentionally treats Absent/Legacy as off.
    # Show that behavior explicitly; do not advertise this as a fully safe policy
    # until the owner-scoped consumer behavior matches the retained-known rule.
    if "POLICY_GAP " in provider:
        raise AssertionError("Known active Settings restrictions are cleared by later absent/legacy states; policy parity gap confirmed")


if __name__ == "__main__":
    main()
