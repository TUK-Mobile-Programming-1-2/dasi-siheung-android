"""Walk the signup flow on the emulator (360dp) and capture each Figma-matched state."""
import os, re, subprocess, sys, time

ADB = os.path.expanduser("~/Library/Android/sdk/platform-tools/adb")
OUT = sys.argv[1]
ROLE = sys.argv[2]  # creator | provider
os.makedirs(OUT, exist_ok=True)
PKG = "com.dasisiheung.android"


def adb(*a, out=False):
    r = subprocess.run([ADB, *a], capture_output=True, timeout=60)
    return r.stdout if out else None


def nodes():
    xml = adb("exec-out", "uiautomator", "dump", "/dev/tty", out=True).decode("utf-8", "replace")
    return re.findall(r'<node [^>]*?text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)


def tap(label, desc=False, wait=1.0):
    hits = [n for n in nodes() if (n[1] == label if desc else n[0] == label)]
    if not hits:
        raise SystemExit(f"not found: {label}")
    _, _, x1, y1, x2, y2 = hits[0]
    adb("shell", "input", "tap", str((int(x1) + int(x2)) // 2), str((int(y1) + int(y2)) // 2))
    time.sleep(wait)


def type_into(label, text):
    hide_ime()
    tap(label, desc=True, wait=0.5)
    adb("shell", "input", "text", text)
    time.sleep(0.6)


def hide_ime():
    # Gboard collapse chevron (BACK would leave the screen on this emulator).
    import io
    from PIL import Image
    px = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", out=True))).convert("RGB").getpixel((30, 2267))
    if px == (241, 240, 247):
        adb("shell", "input", "tap", "132", "2267")
        time.sleep(0.8)


def shot(name):
    hide_ime()
    time.sleep(0.8)
    open(os.path.join(OUT, name + ".png"), "wb").write(adb("exec-out", "screencap", "-p", out=True))
    print("captured", name)


adb("shell", "pm", "clear", PKG)
adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")
time.sleep(3)
if ROLE == "provider":
    tap("공간 제공자")
tap("공간 제공자로 시작하기" if ROLE == "provider" else "창작자로 시작하기", wait=2)
tap("아직 회원이 아니신가요?  회원가입", wait=1.5)
shot("c-terms-empty")
tap("전체 약관에 모두 동의합니다")
shot("c-terms")
tap("다음", wait=1.5)
type_into("휴대폰 번호", "01087654321")
tap("인증요청", wait=2)
type_into("인증번호 6자리", "582914")
shot("d-phone")
hide_ime(); tap("인증 완료", wait=1.5)
type_into("아이디", "creator_siheung" if ROLE == "creator" else "baegot_avenue")
type_into("비밀번호", "creator_siheung" if ROLE == "creator" else "baegot_avenue")
type_into("비밀번호 확인", "mismatch1")
shot("e-invalid")
hide_ime(); tap("비밀번호", desc=True, wait=0.5)
adb("shell", "input", "keyevent", "KEYCODE_MOVE_END")
for _ in range(20):
    adb("shell", "input", "keyevent", "67")
adb("shell", "input", "text", "siheung2026!")
hide_ime(); tap("비밀번호 확인", desc=True, wait=0.5)
adb("shell", "input", "keyevent", "KEYCODE_MOVE_END")
for _ in range(12):
    adb("shell", "input", "keyevent", "67")
adb("shell", "input", "text", "siheung2026!")
shot("e-account")
hide_ime(); tap("회원가입 완료", wait=2.5)
shot("f-done")
