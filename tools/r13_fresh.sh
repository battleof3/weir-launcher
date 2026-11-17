#!/bin/bash
# fresh.sh apk outdir  : uninstall, install, role, open settings, home, record 8s ; collects LauncherPerf
export ANDROID_SERIAL=${SER:-emulator-5554}
APK=$1; OUT=$2; mkdir -p $OUT
adb uninstall dev.cleanroom.launcher >/dev/null
adb install -r $APK >/dev/null
adb shell cmd role add-role-holder --user 0 android.app.role.HOME dev.cleanroom.launcher >/dev/null
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 2
adb shell am force-stop dev.cleanroom.launcher
adb logcat -c
adb shell "screenrecord --bit-rate 6000000 --time-limit 8 /sdcard/r.mp4" & RP=$!
sleep 1.2
if [ -n "$TAPS" ]; then
  adb shell 'for i in $(seq 1 50); do input tap 1040 1600 & sleep 0.08; done' &
fi
adb shell input keyevent HOME
wait $RP
adb pull /sdcard/r.mp4 $OUT/rec.mp4 >/dev/null 2>&1
adb logcat -d -v epoch > $OUT/full.txt; grep LauncherPerf $OUT/full.txt > $OUT/log.txt
python3 -I "$(dirname "$0")/r13_gap.py" $OUT/rec.mp4
cat $OUT/log.txt | sed 's/.*LauncherPerf//' | tr '\n' ' '
