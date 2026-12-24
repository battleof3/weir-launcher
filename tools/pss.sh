#!/bin/bash
# Memory (PSS, MB) 20 s after a cold start of Home. Usage: tools/pss.sh [settings.xml]. Settings in front first: with Home in front the
# system restarts the launcher by itself and the Home key then opens search.
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5554}; P=dev.cleanroom.launcher; F=/data/data/$P/shared_prefs/settings.xml
adb shell "am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 1; am force-stop $P"
[ -n "$1" ] && { adb push "$1" /data/local/tmp/s.xml >/dev/null 2>&1; adb shell "cp /data/local/tmp/s.xml $F; chown \$(stat -c %u:%g /data/data/$P) $F"; }
adb shell "input keyevent HOME; sleep 20; dumpsys meminfo $P" | awk '/TOTAL PSS/ {printf "%.1f\n", $3/1024}'
