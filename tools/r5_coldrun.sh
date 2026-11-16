#!/bin/bash
# Usage: tools/r5_coldrun.sh <serial> <runs> <outdir> [mode]   mode: cold (default) | unlock (PIN 1234 set on the device)
# Each run: record the screen, force-stop + Home (cold) or lock/wake/unlock (unlock); analyse row growth (r5_rowgrowth.py)
# and check the crash buffer. Prints one line per run and a summary.
S=$1; RUNS=${2:-10}; OUT=${3:-/tmp/r5run}; MODE=${4:-cold}
A="adb -s $S"; HERE=$(cd "$(dirname "$0")" && pwd); mkdir -p "$OUT"; : > "$OUT/summary.txt"
crashes=0
for r in $(seq 1 $RUNS); do
  $A logcat -b crash -c
  if [ "$MODE" = cold ]; then
    $A shell am start -a android.settings.SETTINGS >/dev/null; sleep 1.5
    $A shell am force-stop dev.cleanroom.launcher; sleep 0.5
    $A shell "screenrecord --bit-rate 6000000 --time-limit 6 /sdcard/r.mp4" & RP=$!
    sleep 1.2; $A shell input keyevent HOME
  else
    $A shell input keyevent HOME; sleep 1; $A shell input keyevent 26; sleep 1.5
    $A shell input keyevent 224; sleep 1.5   # screen on, keyguard showing
    $A shell "screenrecord --bit-rate 6000000 --time-limit 6 /sdcard/r.mp4" & RP=$!
    sleep 0.7; $A shell input swipe 540 1800 540 600 200; sleep 0.8
    $A shell input text 1234; $A shell input keyevent 66
  fi
  wait $RP
  $A pull /sdcard/r.mp4 "$OUT/rec$r.mp4" >/dev/null 2>&1
  n=$($A logcat -b crash -d | grep -c "FATAL EXCEPTION")
  front=$($A shell dumpsys activity activities | grep -m1 topResumedActivity | grep -c "dev.cleanroom.launcher/.HomeActivity")
  res=$(python3 -I "$HERE/r5_rowgrowth.py" "$OUT/rec$r.mp4")
  echo "run $r: $res crashes=$n front=$front" | tee -a "$OUT/summary.txt"
done
echo "SUMMARY: $(grep -c 'ready\|smooth' $OUT/summary.txt) ok, $(grep -c JUMP $OUT/summary.txt) jump, $(grep -c 'crashes=[1-9]' $OUT/summary.txt) crash runs of $RUNS" | tee -a "$OUT/summary.txt"
