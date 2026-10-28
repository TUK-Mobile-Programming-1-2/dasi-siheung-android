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
    hide_ime()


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
    # BACK closes the screen on this emulator even with the keyboard up, so tap Gboard's collapse chevron instead,
    # and only when the keyboard is really drawn (its lavender background at the bottom-left corner).
    import io
    from PIL import Image
    px = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", out=True))).convert("RGB").getpixel((30, 2267))
    if px == (241, 240, 247):
        adb("shell", "input", "tap", "132", "2267")
        time.sleep(0.8)


def shot(name):
    hide_ime()
    time.sleep(0.8)
    data = adb("exec-out", "screencap", "-p", out=True)
    open(os.path.join(OUT, name + ".png"), "wb").write(data)
    print("captured", name)


def start(activity):
    adb("shell", "am", "start", "-W", "-S", "-n", f"{PKG}/{activity}")
    time.sleep(3)


def scroll_down():
    adb("shell", "input", "swipe", "540", "1800", "540", "600", "400")
    time.sleep(1)


# Auth
adb("shell", "pm", "clear", PKG)
start(".MainActivity")
shot("auth-role")
tap("공간 제공자")
shot("auth-role-provider")
tap("공간 제공자로 시작하기", wait=2)
type_into("휴대폰 번호", "01012345678")
tap("인증요청", wait=2)
type_into("인증번호 6자리", "123456")
hide_ime()
shot("auth")
tap("아이디", wait=1.5)
shot("auth-id")

# Provider
start(".ProviderPreviewActivity")
time.sleep(2)
shot("provider")
for _ in range(3):
    scroll_down()
tap("새 공간 등록하기", wait=1.5)
type_into("공간명 (최대 50자)", "Baegot Popup Store 1F")
type_into("도로명 주소", "Baegot-4ro 32-27")
type_into("전용 면적", "80")
type_into("최대 수용 인원", "20")
hide_ime()
shot("provider-registration")
tap("다음", wait=1.5)
type_into("포함", "Table 2, Chair 8, Wi-Fi")
type_into("추가 비용", "Projector 10000")
type_into("직접 준비", "Display stand")
hide_ime()
shot("provider-reg2")
tap("다음", wait=1.5)
type_into("기본 요금 (1일)", "50000")
type_into("이용 가능 기간", "2026.11.01 ~ 11.30")
hide_ime()
shot("provider-reg3")
tap("다음", wait=1.5)
tap("파일 추가 (모의)")
tap("파일 추가 (모의)")
shot("provider-reg4")
tap("다음", wait=1.5)
shot("provider-reg5")

start(".ProviderPreviewActivity")
time.sleep(2)
tap("받은 신청 검토", wait=1.5)
tap("· 창작자", wait=1.5)
shot("provider-review")
