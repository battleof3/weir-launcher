#!/bin/bash
# Round 12: first fast swipe on a panel entry / an app-list row after a cold start. Usage: r12_cold2.sh <panel|list|listleft> <reps> <ms> [outfile]
# panel: slow swipe right opens the panel, then a 200 ms (arg) swipe left on the entry; list/listleft: tap letter N, swipe right/left on the Notifier row
# (app-list rows without the favourites' swipes: either direction dismisses). Pass = the notification is gone from the shade afterwards.
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5554}
N=/work/app/.worktrees/r12-rows/tools/r8_nc.sh
MODE=$1; REPS=${2:-10}; MS=${3:-200}; OUT=${4:-/tmp/cold2.txt}; ok=0; : > $OUT
for r in $(seq 1 $REPS); do
  $N cancelall; sleep 0.5; $N post 1 Alpha; sleep 0.5
  adb shell am force-stop dev.cleanroom.launcher; adb shell input keyevent HOME
  w=${W:-$((3 + RANDOM % 8))}; sleep $w
  case $MODE in
    panel) adb shell input swipe 250 190 900 190 900; sleep 1.3; adb shell input swipe 850 500 200 500 $MS;;
    list) adb shell input tap 1040 1620; sleep 1.5; adb exec-out screencap -p > /tmp/c2_pre_$r.png; adb shell input swipe 250 2300 900 2300 $MS;;
    listleft) adb shell input tap 1040 1620; sleep 1.5; adb exec-out screencap -p > /tmp/c2_pre_$r.png; adb shell input swipe 850 2300 200 2300 $MS;;
  esac
  sleep 1.5
  left=$(adb shell dumpsys notification --noredact | grep -c "pkg=dev.cleanroom.notifier")
  got=0; [ "$left" = 0 ] && { got=1; ok=$((ok+1)); }
  echo "rep $r wait=$w $MODE ${MS}ms dismissed=$got (shade lines left=$left)" | tee -a $OUT
  adb shell input keyevent BACK; sleep 0.5; adb shell input keyevent BACK; sleep 0.5
done
echo "SUMMARY $MODE ${MS}ms pass=$ok of $REPS" | tee -a $OUT
