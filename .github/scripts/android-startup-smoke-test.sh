#!/usr/bin/env bash
set -euo pipefail

adb install app/build/outputs/apk/debug/app-debug.apk
adb logcat -c
adb shell am start -W -n com.littleredbigstudio/.MainActivity
sleep 10

crash_log="$(adb logcat -d -b crash)"
if grep -q "FATAL EXCEPTION" <<< "$crash_log"; then
  printf '%s\n' "$crash_log"
  exit 1
fi

if ! adb shell pidof com.littleredbigstudio >/dev/null; then
  adb logcat -d
  exit 1
fi
