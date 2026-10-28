"""Drive the debug app on the emulator and capture screens matching the Figma reference states."""
import os, re, subprocess, sys, time

ADB = os.path.expanduser("~/Library/Android/sdk/platform-tools/adb")
OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)
PKG = "com.dasisiheung.android"


def adb(*a, out=False):
    r = subprocess.run([ADB, *a], capture_output=True)
    return r.stdout if out else None


def nodes():
    xml = adb("exec-out", "uiautomator", "dump", "/dev/tty", out=True).decode("utf-8", "replace")
    return re.findall(r'<node [^>]*?text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)


def tap(label, nth=0, wait=1.0):
    hits = [n for n in nodes() if label in (n[0], n[1]) or (label in n[0] and len(label) > 3)]
    if len(hits) <= nth:
        raise SystemExit(f"not found: {label}")
    _, _, x1, y1, x2, y2 = hits[nth]
    adb("shell", "input", "tap", str((int(x1) + int(x2)) // 2), str((int(y1) + int(y2)) // 2))
    time.sleep(wait)


def type_into(label, text):
    hide_ime()
    hits = [n for n in nodes() if n[1] == label]  # the input itself carries the label as content-desc
    if not hits:
        raise SystemExit(f"input not found: {label}")
    _, _, x1, y1, x2, y2 = hits[0]
    adb("shell", "input", "tap", str((int(x1) + int(x2)) // 2), str((int(y1) + int(y2)) // 2))
    time.sleep(0.5)
    adb("shell", "input", "text", text.replace(" ", "%s"))
    time.sleep(0.6)


def hide_ime():
    adb("shell", "input", "keyevent", "111")  # ESCAPE closes the IME without leaving the screen
    time.sleep(0.6)


def shot(name):
    time.sleep(0.8)
    data = adb("exec-out", "screencap", "-p", out=True)
    open(os.path.join(OUT, name + ".png"), "wb").write(data)
    print("captured", name)


def start(activity):
    adb("shell", "am", "start", "-W", "-S", "-n", f"{PKG}/{activity}")
    time.sleep(2)


def scroll_down():
    adb("shell", "input", "swipe", "540", "1800", "540", "600", "400")
    time.sleep(1)


start(".ProviderPreviewActivity")
time.sleep(2)
tap("받은 신청 검토", wait=1.5)
tap("· 창작자", wait=1.5)
shot("provider-review")
