#!/usr/bin/env bash
set -euo pipefail
mkdir -p runtime-evidence
trap 'adb logcat -d -t 2000 > runtime-evidence/logcat.txt || true' EXIT
adb shell dumpsys webviewupdate > runtime-evidence/webview-provider.txt
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm clear com.socialnative.app
adb shell am start -W -n com.socialnative.app/.MainActivity
sleep 40
snapshot() {
  adb exec-out screencap -p > "runtime-evidence/$1.png"
  adb shell uiautomator dump /sdcard/window.xml >/dev/null
  adb pull /sdcard/window.xml "runtime-evidence/$1.xml" >/dev/null
}
tap_label() {
  local label="$1" xml="$2" xy
  xy="$(python3 - "$label" "$xml" <<'PY'
import sys, re, xml.etree.ElementTree as ET
label, path = sys.argv[1:]
for node in ET.parse(path).iter("node"):
    if label in (node.get("text"), node.get("content-desc")):
        a = list(map(int, re.findall(r"\d+", node.get("bounds", ""))))
        if len(a) == 4 and a[2] > a[0] and a[3] > a[1]:
            print((a[0]+a[2])//2, (a[1]+a[3])//2)
            break
else:
    sys.exit("UI element not found: " + label)
PY
)"
  adb shell input tap $xy
}
snapshot facebook
tap_label 'ตั้งค่าแอป' runtime-evidence/facebook.xml
sleep 2
snapshot settings
tap_label 'ทดสอบ WebView และอินเทอร์เน็ต' runtime-evidence/settings.xml
sleep 5
snapshot local-render
tap_label 'ทดสอบอินเทอร์เน็ต (example.com)' runtime-evidence/local-render.xml
sleep 12
snapshot network-render
# Accessibility and screenshots are evidence only; a human must assess actual pixels.
# Do not report compatibility as passed merely because the app process survives.
adb shell pidof com.socialnative.app
