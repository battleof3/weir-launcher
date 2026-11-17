#!/bin/bash
# Round 8: repeat "new notification arrives while the panel is open". Usage: r8_panel_stress.sh <tries> [log]
# Needs the launcher with a Notifier favourite as first row, notification access on, ANDROID_SERIAL set.
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5556}
N=${1:-30}; LOG=${2:-/tmp/stress.log}; : > $LOG
NC=/tmp/nc.sh
pid0=$(adb shell pidof dev.cleanroom.launcher)
fail=0
for t in $(seq 1 $N); do
  case $((t % 6)) in 0) n=2; sw=0; wait=1.2;; 1) n=3; sw=0; wait=1.2;; 2) n=4; sw=0; wait=1.2;; 3) n=3; sw=1; wait=1.2;; 4) n=2; sw=0; wait=0;; 5) n=5; sw=2; wait=0.15;; esac
  $NC cancelall; sleep 0.8
  for i in $(seq 1 $n); do $NC post $i "Entry_$i"; done
  sleep 1.2
  adb shell input swipe 200 220 800 220 120    # open the panel from the first favourite row
  sleep $wait
  for k in $(seq 1 $sw); do adb shell input swipe 900 500 100 500 100; sleep 0.8; done
  [ $sw -gt 0 ] && wait=0
  $NC post $((100+t)) "Fresh_$t"
  sleep 1.5
  pid=$(adb shell pidof dev.cleanroom.launcher)
  crash=$(adb logcat -d -b crash | grep -c "Called attach\|AndroidRuntime")
  ok=OK; if [ "$pid" != "$pid0" ] || [ "$crash" != 0 ]; then ok=FAIL; fail=$((fail+1)); fi
  echo "try $t entries=$n swipes=$sw wait=$wait pid=$pid crashlines=$crash $ok" | tee -a $LOG
  adb shell input keyevent KEYCODE_BACK; sleep 0.5
  [ "$ok" = FAIL ] && { adb logcat -d -b crash | head -5 >> $LOG; adb logcat -c; adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null; sleep 2; pid0=$(adb shell pidof dev.cleanroom.launcher); }
done
echo "SUMMARY tries=$N failures=$fail" | tee -a $LOG
