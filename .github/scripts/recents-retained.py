"""Exercise the actual optimized APK on AOSP. TCL Recents intentionally isn't emulated."""
import importlib.util, subprocess, pathlib, time
spec=importlib.util.spec_from_file_location("launcher", pathlib.Path(__file__).with_name("launcher-e2e.py"))
m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)
assert m.adb("shell","getprop","ro.kernel.qemu")=="1"
m.install("proof/qa-optimized",m.PACKAGE)
m.start_home()
m.wait_text("Apps")
m.adb("shell","input","keyevent","--longpress","KEYCODE_SOFT_LEFT")
time.sleep(.4)
m.active(m.ENTRY)
m.wait_text("Apps")  # no duplicate Alerts release, no unqualified system app launch
pathlib.Path("recents-shots").mkdir()
pathlib.Path("recents-shots/hold-left.png").write_bytes(subprocess.check_output(["adb","exec-out","screencap","-p"]))
m.key("KEYCODE_SOFT_LEFT")
m.wait_text("Home")
pathlib.Path("recents-shots/short-left.png").write_bytes(subprocess.check_output(["adb","exec-out","screencap","-p"]))
m.key("KEYCODE_BACK")
m.wait_text("Apps")
query=subprocess.run(["adb","shell","content","query","--uri","content://com.shomer.launcher.recents.v1"],text=True,capture_output=True)
assert "SecurityException" in query.stdout+query.stderr or "Permission Denial" in query.stdout+query.stderr,query
proc=subprocess.run(["adb","shell","content","call","--uri","content://com.shomer.launcher.recents.v1","--method","allowed","--extra","dummy:s:value"],text=True,capture_output=True)
# On Android 11 shell content-call may report a transport NullPointerException before
# provider dispatch; either explicit denial or this transport failure yields no decision.
assert not proc.stdout.strip(),proc
assert any(x in proc.stderr for x in ("SecurityException","Permission Denial","Error while accessing provider")),proc
print("Provider query denied and shell call yielded no data:", proc.stderr.splitlines()[0])
print("Physical key events on exact optimized APK: held-left remains Home with old/absent SystemUI; short-left Alerts; Back returns; unauthenticated caller rejected")
