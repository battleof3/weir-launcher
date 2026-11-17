#!/bin/bash
# usage: tap.sh "text" [tries]   (serial from ANDROID_SERIAL)
for i in $(seq 1 ${2:-6}); do
  xy=$(adb shell uiautomator dump /dev/stdout 2>/dev/null | python3 -I /work/app/tools/r12_ui.py "$1") && { adb shell input tap $xy; echo "tapped $1 at $xy"; exit 0; }
  sleep 1
done
echo "NOT FOUND: $1"; exit 1
