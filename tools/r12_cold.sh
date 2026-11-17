#!/bin/bash
# Round 12: first swipe after a launcher cold start. Usage: r12_cold.sh <reps> <right|left> <ms> [outfile] [y=190]
# Needs tools/r12_setup.sh done. Logs one line per rep: result (open/dismiss/none) taken from the launcher's logcat (tag R12T)
# in debug builds with the temporary logging, or from the notification shade / panel (uiautomator) otherwise.
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5554}
N=/work/app/.worktrees/r12-rows/tools/r8_nc.sh
REPS=${1:-10}; DIR=${2:-right}; MS=${3:-200}; OUT=${4:-/tmp/cold.txt}; Y=${5:-190}
ok=0; : > $OUT
for r in $(seq 1 $REPS); do
  $N cancelall; sleep 0.5; $N post 1 Alpha; sleep 0.5
  adb shell am force-stop dev.cleanroom.launcher; adb shell input keyevent HOME
  w=${W:-$((3 + RANDOM % 8))}; sleep $w
  adb logcat -c
  if [ $DIR = right ]; then adb shell input swipe 250 $Y 900 $Y $MS; else adb shell input swipe 850 $Y 200 $Y $MS; fi
  sleep 1.5
  res=$(adb shell dumpsys notification --noredact | grep -c "pkg=dev.cleanroom.notifier")
  if [ $DIR = right ]; then
    got=0; for k in 1 2 3; do got=$(adb logcat -d -s R12T | grep -c "RESULT open"); [ "$got" -ge 1 ] && break; sleep 0.7; done
  else
    got=0; for k in 1 2 3; do got=$(adb logcat -d -s R12T | grep -c "RESULT dismiss"); [ "$got" -ge 1 ] && break; sleep 0.7; done
  fi
  [ "$got" -ge 1 ] && ok=$((ok+1))
  echo "rep $r wait=$w ${DIR} ${MS}ms result=$got shade=$res" | tee -a $OUT
  if [ -n "$KEEPLOG" ]; then adb logcat -d -s R12T >> $OUT; fi
  [ $DIR = right ] && { adb shell input keyevent BACK; sleep 0.5; }
done
echo "SUMMARY $DIR ${MS}ms pass=$ok of $REPS" | tee -a $OUT
