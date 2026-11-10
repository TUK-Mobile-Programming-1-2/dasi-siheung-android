#!/bin/bash
# Drives the connected emulator or phone for a manual check: adb-ui.sh shot NAME | dump | tap X Y | text STR | key CODE
# shot saves NAME.png in ./qa-shots (not committed). dump prints each visible text or clickable node with its bounds,
# so a tap can use the centre of [x1,y1][x2,y2].
set -euo pipefail
ADB="${ADB:-$HOME/Library/Android/sdk/platform-tools/adb}"
OUT="${QA_SHOTS:-qa-shots}"
case "${1:-}" in
  shot) mkdir -p "$OUT"; "$ADB" exec-out screencap -p > "$OUT/$2.png"; echo "$OUT/$2.png" ;;
  dump) "$ADB" shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
        "$ADB" exec-out cat /sdcard/ui.xml | python3 -I -c '
import sys, xml.etree.ElementTree as E
for n in E.fromstring(sys.stdin.read()).iter("node"):
    t = n.get("text") or n.get("content-desc")
    if t or n.get("clickable") == "true":
        print(repr(t)[:60], n.get("bounds"), "C" if n.get("clickable") == "true" else "")' ;;
  tap) "$ADB" shell input tap "$2" "$3" ;;
  text) "$ADB" shell input text "$2" ;;
  key) "$ADB" shell input keyevent "$2" ;;
  *) echo "usage: $0 shot NAME | dump | tap X Y | text STR | key CODE" >&2; exit 2 ;;
esac
