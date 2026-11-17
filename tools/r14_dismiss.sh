#!/bin/bash
# Round 14 (QA r10 visual 1): records a committed left swipe on a favourite that has two notifications. Usage: tools/r14_dismiss.sh <out.mp4>
export ANDROID_SERIAL=${SER:-emulator-5554}
HERE=$(cd "$(dirname "$0")" && pwd)
adb shell am force-stop dev.cleanroom.launcher
adb shell cmd notification allow_listener dev.cleanroom.launcher/dev.cleanroom.launcher.notif.LauncherNotificationListener >/dev/null
sql="delete from favourites; insert into favourites values(0,'dev.cleanroom.notifier/dev.cleanroom.notifier.MainActivity',0,'dev.cleanroom.notifier',NULL);"; i=1
for p in $(adb shell pm list packages dev.cleanroom.sample | sed 's/package://' | tr -d '\r' | sort | head -4); do
  sql="$sql insert into favourites values($i,'$p/android.app.Activity',0,'$p',NULL);"; i=$((i+1)); done
adb shell "run-as dev.cleanroom.launcher sqlite3 databases/launcher.db \"$sql\""
adb shell "run-as dev.cleanroom.launcher sh -c 'cat > shared_prefs/settings.xml'" <<< "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><boolean name=\"home_prompt_shown\" value=\"true\" /><boolean name=\"notifications_hint_done\" value=\"true\" /><boolean name=\"notifications_on\" value=\"true\" /></map>"
N="adb shell am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver"
$N --es cmd cancelall >/dev/null
$N --es cmd post --ei id 11 --es title "First" --es text "First notification text" --es channel default >/dev/null
sleep 0.5
$N --es cmd post --ei id 12 --es title "Second" --es text "Second notification text" --es channel default >/dev/null
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 1.5
adb shell input keyevent HOME; sleep 5
adb exec-out screencap -p > "${1%.mp4}-before.png"
adb shell "screenrecord --time-limit 6 /sdcard/d.mp4" & RP=$!
sleep 1
Y=$(adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb shell cat /sdcard/u.xml | python3 -I "$HERE/r14_ui.py" find "Notifier" | cut -d' ' -f2)
adb shell input swipe 800 ${Y:-330} 60 ${Y:-330} 160
wait $RP
adb pull /sdcard/d.mp4 "$1" >/dev/null 2>&1
