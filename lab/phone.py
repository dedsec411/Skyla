"""Interactive USB checks. Only the user performs unlocks, calls and orbit gestures."""
import argparse
from datetime import datetime
from pathlib import Path
import re
import shutil
import subprocess
import time

ROOT = Path(__file__).resolve().parent
PKG = "com.skyla.assistant"
ADB = shutil.which("adb") or str(Path.home() / "AppData/Local/Android/Sdk/platform-tools/adb.exe")

def adb(*args, timeout=20):
    proc = subprocess.run([ADB, "-d", *args], capture_output=True, timeout=timeout)
    if proc.returncode:
        raise RuntimeError((proc.stderr + proc.stdout).decode(errors="replace").strip())
    return proc.stdout.decode(errors="replace").strip()

def shell(cmd):
    return adb("shell", cmd)

def version():
    m = re.search(r"\bversionCode=(\d+)", shell("dumpsys package " + PKG))
    return int(m[1]) if m else 0

def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--apk", type=Path, help="Optional verified lab APK for an older installation")
    ap.add_argument("--check", action="store_true", help="Only report model and version")
    args = ap.parse_args()
    if adb("get-state") != "device":
        raise RuntimeError("Connect one authorized USB phone.")
    model = shell("getprop ro.product.model")
    code = version()
    print(model, "Skyla version code", code)
    if args.check:
        return
    if code < 11 and args.apk and args.apk.is_file():
        if input("Install the provided 1.3.1 lab APK without wiping data? [y/N] ").lower() == "y":
            print(adb("install", "-r", str(args.apk.resolve()), timeout=180))
            code = version()
    if code < 11:
        raise RuntimeError("Install Skyla build 11 or newer and finish setup first.")
    out = ROOT / ("results_" + datetime.now().strftime("%Y%m%d_%H%M%S_%f"))
    out.mkdir()
    print("Results:", out)
    def record(s):
        print(s)
        with (out / "observations.txt").open("a", encoding="utf8") as f:
            print(s, file=f)
    record(f"{model} build {code}")
    input("Open Skyla, enable its lock screen and wake word, then press Enter. No PINs here. ")
    def observe(task):
        answer = input(task + " [y/n/Enter to skip] ").lower().strip()
        record({"y":"OBSERVED YES", "n":"OBSERVED NO"}.get(answer,"UNTESTED") + " | " + task)
    marker = "SKYLALAB_" + out.name
    shell("log -t Skyla " + marker)
    try:
        for mode in ("swipe up", "tap UNLOCK", "use fingerprint directly"):
            input("Ready to sleep and wake the phone? Press Enter, then " + mode + ". ")
            shell("input keyevent 223")
            time.sleep(5)
            shell("input keyevent 224")
            time.sleep(1)
            focus = shell("dumpsys window | grep -m1 mCurrentFocus")
            record("UnlockActivity in focus at sample: " + str("UnlockActivity" in focus))
            observe("Did Skyla appear without a Samsung lock screen flash?")
            observe("Did " + mode + " work with Samsung security intact?")
            input("Finish unlocking on the phone. Press Enter when ready. ")
        observe("Lock again and say 'Skyla, what time is it?' Did she reply while locked?")
        observe("If you received a normal call, did Skyla stay out of the way?")
        observe("If you received a WhatsApp call, did Skyla stay out of the way?")
        input("Unlock and return to Skyla Home. Press Enter. ")
        for gesture in ("tap a grey icon", "tap a plate rim", "tap another dot"):
            shell("log -t Skyla GESTURE_" + gesture.replace(" ", "_"))
            observe("Now " + gesture + ". Did the intended layer move to the front?")
        observe("Spin with your finger. Did the ring follow and coast after release?")
        observe("Are the rear icons legible?")
    finally:
        log = adb("logcat", "-d", "-v", "threadtime", "Skyla:I", "*:S")
        if marker in log:
            events = [s for s in log.split(marker,1)[1].splitlines()
                      if re.search(r"Skyla\s*:\s*(?:LOCK \||LAYER \||GESTURE_|WAKE \||CMD \| Status\(what=time)",s)]
            (out / "events.txt").write_text("\n".join(events), encoding="utf8")
        else:
            record("Run marker missing. No events attributed to this session.")
        print("Local results:", out)

if __name__ == "__main__":
    try:
        main()
    except (RuntimeError, OSError, subprocess.TimeoutExpired) as e:
        raise SystemExit(str(e))
