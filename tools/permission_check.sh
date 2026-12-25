#!/bin/bash
# permission_check.sh [serial] [picture dir]: each permission taken away while the launcher runs, and refused from the start (task 011 T15),
# and the agenda while the device is locked with a PIN (T16b). Prints crashes; the pictures are for a person to look at.
S=${1:-emulator-5554}; D=${2:-/tmp/perm}; A="adb -s $S"; P=dev.cleanroom.launcher; H=$(dirname "$0"); mkdir -p "$D"; bad=0
shot() { $A exec-out screencap -p > "$D/$1.png"; }
home() { $A shell "am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 0.8; input keyevent HOME; sleep ${1:-2.5}"; }
look() { n=$($A shell "logcat -d -b events | grep -E 'am_crash|am_anr' | grep -c $P" | tr -d '\r'); [ "$n" = 0 ] && echo "$1: ok" || { echo "$1: CRASH"; bad=$((bad + 1)); }; $A shell logcat -b events -c; }
$A shell "for p in READ WRITE; do pm grant dev.cleanroom.notifier android.permission.\${p}_CALENDAR; done; am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver --es cmd cal_setup >/dev/null; sleep 1"
"$H/state.py" -s $S everything fav=9 weather_where=device search_messages=true dot.swipe_left=open_agenda
$A shell "cmd notification allow_listener $P/$P.notif.LauncherNotificationListener; appops set $P GET_USAGE_STATS allow; logcat -b events -c"; home 6; shot 0-all-given
for p in READ_CALENDAR READ_CONTACTS ACCESS_COARSE_LOCATION READ_SMS CALL_PHONE ACTIVITY_RECOGNITION; do
  $A shell "pm grant $P android.permission.$p" 2>/dev/null; home 2
  $A shell "pm revoke $P android.permission.$p"; home 3; shot "revoked-$p"
  $A shell "input swipe 540 700 540 1300 120; sleep 1; input text ann; sleep 2"; shot "revoked-$p-search"; $A shell "input keyevent BACK; input keyevent BACK; input keyevent BACK"
  look "$p taken away while running"
done
$A shell "appops set $P GET_USAGE_STATS ignore; cmd notification disallow_listener $P/$P.notif.LauncherNotificationListener"; home 3; shot revoked-usage-and-notifications; look "usage and notification access taken away"
for p in READ_CALENDAR READ_CONTACTS ACCESS_COARSE_LOCATION READ_SMS CALL_PHONE ACTIVITY_RECOGNITION; do $A shell "pm set-permission-flags $P android.permission.$p user-set user-fixed" 2>/dev/null; done
$A shell "am force-stop $P"; home 5; shot nothing-given; $A shell "input swipe 975 2296 475 2296 120; sleep 2"; shot nothing-given-agenda; look "a start with every permission refused for good"
for p in READ_CALENDAR READ_CONTACTS ACCESS_COARSE_LOCATION READ_SMS CALL_PHONE ACTIVITY_RECOGNITION; do $A shell "pm clear-permission-flags $P android.permission.$p user-set user-fixed; pm grant $P android.permission.$p" 2>/dev/null; done
$A shell "appops set $P GET_USAGE_STATS allow"
echo "== agenda on a locked device"
home 5; $A shell "locksettings set-pin 1234 >/dev/null; input keyevent SLEEP; sleep 1.5; input keyevent WAKEUP; sleep 1; (screenrecord --time-limit 7 --size 540x1200 /data/local/tmp/lock.mp4 &) ; sleep 1; input swipe 540 1800 540 600 200; sleep 1.2; input text 1234; input keyevent ENTER; sleep 6.5"
$A pull /data/local/tmp/lock.mp4 "$D/lock.mp4" >/dev/null; $A shell "input keyevent SLEEP; sleep 1; input keyevent WAKEUP; sleep 1; am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null; sleep 1; uiautomator dump /data/local/tmp/l.xml >/dev/null; grep -c 'Dentist\|Holiday\|Evening call' /data/local/tmp/l.xml" | sed 's/^/agenda entries a reader finds while locked: /'
$A shell "input swipe 540 1800 540 600 200; sleep 1; input text 1234; input keyevent ENTER; sleep 1; locksettings clear --old 1234 >/dev/null; rm /data/local/tmp/lock.mp4"; look "lock and unlock"
echo "$bad failed"
