#!/bin/bash
# Round 14: records the snap of the top area height (answer 007 U5): clock chosen, Settings > Top area height, untick Automatic,
# then a slow raw-touch drag of the slider across the clock's full height and on. Usage: tools/r14_snap.sh <out.mp4>
export ANDROID_SERIAL=${SER:-emulator-5554}
HERE=$(cd "$(dirname "$0")" && pwd)
tap() { adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb shell cat /sdcard/u.xml | python3 -I "$HERE/r14_ui.py" find "$1"; }
"$HERE/r14_setup.sh" 3 clock >/dev/null 2>&1
adb shell am start -n dev.cleanroom.launcher/.SettingsActivity -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null; sleep 2
adb shell input swipe 540 1500 540 700 300; sleep 1
read x y < <(tap "Top area height"); adb shell input tap $x $y; sleep 1.5
read x y < <(tap "Automatic (fav"); adb shell input tap 167 $y; sleep 1
adb shell "screenrecord --time-limit 40 /sdcard/snap.mp4" & RP=$!
sleep 1
Y=1285
adb shell input motionevent DOWN 220 $Y
for x in $(seq 220 5 380); do adb shell input motionevent MOVE $x $Y; sleep 0.25; done
adb shell input motionevent UP 380 $Y
sleep 1
adb exec-out screencap -p > "${1%.mp4}-past.png"
wait $RP
adb pull /sdcard/snap.mp4 "$1" >/dev/null 2>&1
