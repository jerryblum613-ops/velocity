#!/usr/bin/env bash
set -eu
# Only operate on a disposable CI emulator.
test "$(adb shell getprop ro.boot.qemu | tr -d '\r')" = 1
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
check_launch() {
  adb shell am start -W -S -n "$1/dev.velocity.MainActivity"
  sleep 5
  adb logcat -b crash -d
  adb shell pidof "$1"
  adb exec-out screencap -p > "$1.png"
  adb shell uiautomator dump /sdcard/window.xml
  adb exec-out cat /sdcard/window.xml > "$1.xml"
  grep -oE 'text="[^"]+"' "$1.xml" | head -35
  grep -q 'text="Speed"' "$1.xml"
  grep -q 'text="Start test"' "$1.xml"
}
adb install v4.0.0/Velocity-debug.apk
adb install v4.1.0/Velocity-parallel.apk
adb shell pm list packages dev.velocity
check_launch dev.velocity.parallel
adb shell dumpsys package dev.velocity | grep 'versionName=4.0.0'
if ! adb install -r v4.1.0/Velocity-debug.apk; then
  echo 'Original release has a different certificate. Testing fresh installation.'
  adb uninstall dev.velocity
  adb install v4.1.0/Velocity-debug.apk
fi
check_launch dev.velocity
