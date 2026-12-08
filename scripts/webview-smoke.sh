#!/usr/bin/env bash
set -euo pipefail
mkdir -p runtime-evidence
trap 'adb logcat -d -t 3000 > runtime-evidence/logcat.txt || true' EXIT
adb shell dumpsys webviewupdate > runtime-evidence/webview-provider.txt
adb install -r app/build/outputs/apk/debug/app-debug.apk
snapshot() {
  adb exec-out screencap -p > "runtime-evidence/$1.png"
  if adb shell uiautomator dump /sdcard/window.xml >/dev/null; then
    adb pull /sdcard/window.xml "runtime-evidence/$1.xml" >/dev/null || true
  fi
}
for mode in auto mobile desktop login; do
  adb shell am force-stop com.socialnative.app
  adb shell pm clear com.socialnative.app
  adb shell am start -W -n com.socialnative.app/.MainActivity --es smoke_mode "$mode"
  sleep 42
  snapshot "$mode"
  adb shell pidof com.socialnative.app
done
# A completed run is evidence collection, not proof of Facebook compatibility.
