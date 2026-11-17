#!/bin/bash
# Round 12: long-running-process stress for the row custom actions. Usage: r12_a11y_stress.sh <reps> [outfile]
# One launcher process for the whole run (never force-stopped). Per rep: a random sequence of app-list opens/closes, notification
# posts/cancels/updates and toggles of the three settings (Hide notification text, Use the favorites' swipes, App-list preview
# style); THEN the probe service is switched on, the app list is opened and every preview row's actions are read.
# A rep is bad when a row with a preview lacks "Open notifications" (or, for a dismissable one, "Dismiss notification").
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5554}
HERE=$(cd "$(dirname "$0")" && pwd)
NC=$HERE/r8_nc.sh
SVC=dev.cleanroom.a11yprobe/dev.cleanroom.a11yprobe.ProbeService
REPS=${1:-10}; OUT=${2:-/tmp/a11y_stress.txt}; : > $OUT
tapt() { # tap the node containing text $1 (from a fresh uiautomator dump)
  local xy; xy=$(adb shell uiautomator dump /dev/stdout 2>/dev/null | python3 -I $HERE/r12_ui.py "$1") || return 1
  adb shell input tap $xy; sleep 0.6
}
settings_toggle() { # $1 = row text
  adb shell am start -n dev.cleanroom.launcher/.SettingsActivity >/dev/null; sleep 1.2
  local k; for k in 1 2 3 4 5 6 7; do tapt "$1" && break; adb shell input swipe 540 1900 540 900 200; sleep 0.5; done
  if [ "$1" = "App-list preview style" ]; then # dialog: pick another entry each time
    if [ $((RANDOM % 2)) = 0 ]; then tapt "Indicator" || true; else tapt "Full text" || true; fi
  fi
  adb shell input keyevent BACK; sleep 0.6
}
open_list() { adb shell input tap 1040 1640; sleep 1.0; }   # a letter of the strip
# Back out of list / search / settings to plain Home (HOME on Home would open search, so never used)
bk3() { adb shell input keyevent BACK; sleep 0.5; adb shell input keyevent BACK; sleep 0.5; adb shell input keyevent BACK; sleep 0.6; }
a11y_off() { adb shell settings delete secure enabled_accessibility_services; adb shell settings put secure accessibility_enabled 0; }
bad=0; total=0
for r in $(seq 1 $REPS); do
  a11y_off
  $NC cancelall; sleep 0.3; $NC post 1 Alpha; $NC post 2 Beta; sleep 1
  steps=$((4 + RANDOM % 8)); seq=""
  for s in $(seq 1 $steps); do
    case $((RANDOM % 9)) in
      0) open_list; seq="$seq L";;
      1) bk3; seq="$seq H";;
      2) $NC post $((3 + RANDOM % 3)) N$RANDOM; sleep 0.4; seq="$seq P";;
      3) $NC cancel $((3 + RANDOM % 3)); sleep 0.4; seq="$seq C";;
      4) settings_toggle "Hide notification text"; seq="$seq sH";;
      5) settings_toggle "Use the favorites"; seq="$seq sS";;
      6) settings_toggle "App-list preview style"; seq="$seq sP";;
      7) open_list; adb shell input swipe 600 900 600 1500 200; sleep 0.5; adb shell input swipe 600 1500 600 900 200; sleep 0.5; seq="$seq Sc";;
      8) bk3; open_list; bk3; seq="$seq LH";;
    esac
  done
  $NC post 1 Alpha; $NC post 2 Beta; sleep 1
  bk3
  adb shell settings put secure enabled_accessibility_services $SVC; adb shell settings put secure accessibility_enabled 1; sleep 3
  open_list; sleep 1.5
  adb logcat -c -s A11YP; adb shell am broadcast -a dev.cleanroom.a11yprobe.CMD --es cmd dump >/dev/null; sleep 2
  rows=$(adb logcat -d -s A11YP | grep "NODE" | grep -E "desc='(Notifier|Twin Alpha|Twin Beta)" | grep -E "Alpha|notifications|N[0-9]+|Beta|Body")
  n=$(echo "$rows" | grep -c .); open=$(echo "$rows" | grep -c "Open notifications"); dis=$(echo "$rows" | grep -c "Dismiss notification")
  total=$((total + 1)); st=ok; [ "$n" -lt 1 -o "$open" != "$n" ] && { st=BAD; bad=$((bad + 1)); }
  echo "rep $r [$seq ] rows=$n open=$open dismiss=$dis $st" | tee -a $OUT
  [ $st = BAD ] && echo "$rows" | cut -c1-260 >> $OUT
  bk3
done
a11y_off
echo "SUMMARY reps=$total bad=$bad" | tee -a $OUT
