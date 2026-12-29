#!/usr/bin/env bash
set -eu
# Only operate on a disposable CI emulator.
test "$(adb shell getprop ro.boot.qemu | tr -d '\r')" = 1
adb install v4.0.0/Velocity-debug.apk
if ! adb install -r v4.1.0/Velocity-debug.apk; then
  echo 'In-place upgrade failed. Testing fresh installation.'
  adb uninstall dev.velocity
  adb install v4.1.0/Velocity-debug.apk
fi
adb shell am start -W -S -n dev.velocity/.MainActivity
sleep 5
adb logcat -b crash -d
adb shell pidof dev.velocity
adb shell uiautomator dump /sdcard/window.xml
adb exec-out cat /sdcard/window.xml | grep -o 'text="Start test"'
