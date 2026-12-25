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


def fresh_process():
    adb("shell", "am", "force-stop", CONSUMER)
    assert not adb("shell", "pidof", CONSUMER, check=False), "consumer process survived force-stop"


def set_fixture(mode):
    result = adb("shell", "am", "broadcast", "--include-stopped-packages", "-n", STORE + "/.FixtureStateReceiver",
                 "-a", "com.shomer.ci.SETTINGS_CONTRACT_FIXTURE", "--es", "mode", mode)
    assert "Broadcast completed" in result, "synthetic fixture state update failed"


def expect_restarted(mode, phase):
    fresh_process()
    print("Checking fresh Settings fixture process: " + phase, flush=True)
    result = test(mode)
    assert re.search(r"PROCESS_PID=\d+", result), "missing fresh process evidence"
    return result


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
    expect_restarted("seedactive", "write a confirmed active checkpoint")
    fresh_process()
    set_fixture("error")
    expect_restarted("retained", "provider error after confirmed active")
    fresh_process()
    assert "Success" in adb("uninstall", STORE), "failed to remove synthetic provider"
    assert packages() == {CONSUMER}
    expect_restarted("retained", "actual provider/package absent after confirmed active")
    fresh_process()
    install("legacy")
    expect_restarted("retained", "actual v4 legacy after confirmed modern active")
    fresh_process()
    install("producer", replace=True)
    # Updating the same synthetic consumer refreshes permission grant, never
    # clears its data. The previous trusted cache remains in place.
    install("consumer", replace=True)
    assert re.search(r"com\.shomer\.store\.permission\.READ_PARENTAL_STATE: granted=true",
                     adb("shell", "dumpsys", "package", CONSUMER))
    set_fixture("error")
    expect_restarted("retained", "new modern producer read failure before valid response")
    fresh_process()
    set_fixture("off")
    expect_restarted("off-after-restart", "explicit valid off from reinstalled producer")
    fresh_process()
    set_fixture("error")
    expect_restarted("retained-off", "provider error after confirmed off")
    fresh_process()
    assert "Success" in adb("uninstall", STORE)
    expect_restarted("retained-off", "actual provider absent after confirmed off")
    expect_restarted("corrupt", "stage invalid UTF-8 in synthetic app-private checkpoint")
    expect_restarted("cold-corrupt", "invalid UTF-8 cache after process restart")
    expect_restarted("oversize", "stage oversized synthetic app-private checkpoint")
    expect_restarted("cold-corrupt", "oversized cache after process restart")
    print("PASS checkpoint persisted across real force-stop/restart, actual fixture absence/downgrade/error, explicit off and malformed/cache bounds", flush=True)

    fresh_process()
    assert "Success" in adb("uninstall", CONSUMER)
    install("producer")
    install("consumer-wrong-signer")
    assert packages() == {CONSUMER, STORE}
    test("denied")
    assert adb("shell", "id", "-u") == "2000" and packages() == {CONSUMER, STORE}
    print("PASS actual Android11 resolver, signature, observer and malformed/error/revision fixtures", flush=True)
    for evidence in ("PASS known modern active -> Absent retains restrictions",
                     "PASS known modern active -> Legacy retains restrictions",
                     "PASS modern producer seen before valid read never becomes legacy; explicit off alone clears effective set"):
        assert evidence in provider, "missing native policy-parity evidence: " + evidence


if __name__ == "__main__":
    main()
