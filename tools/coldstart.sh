#!/bin/bash
# Cold-start measurement (docs/history/worker-notes/r4-core.md). Usage: tools/coldstart.sh <serial> <runs> <outdir> [favourites=7]
# Seeds N favourites (sample apps), then per run: open Settings, force-stop the launcher, start a screen recording, press Home,
# wait 6 s. Collects LauncherPerf markers (ms after the system's Home START line) and analyses the recording
# (tools/coldstart_analyze.py: frame times of strip / favourites / dot button, same-frame check).
S=$1; RUNS=${2:-10}; OUT=${3:-/tmp/coldstart}; NF=${4:-7}
export ANDROID_SERIAL=$S
HERE=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$OUT"
adb shell am force-stop dev.cleanroom.launcher
sql="delete from favourites;"; i=0
for p in $(adb shell pm list packages dev.cleanroom.sample | sed 's/package://' | tr -d '\r' | sort | head -$NF); do
  sql="$sql insert into favourites values($i,'$p/android.app.Activity',0,'$p',NULL);"; i=$((i+1)); done
adb shell "run-as dev.cleanroom.launcher sqlite3 databases/launcher.db \"$sql\""
: > "$OUT/summary.txt"
for r in $(seq 1 $RUNS); do
  adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 1.5
  adb shell am force-stop dev.cleanroom.launcher; sleep 0.5
  adb logcat -c
  adb shell "screenrecord --bit-rate 6000000 --time-limit 6 /sdcard/r.mp4" & RP=$!
  sleep 1.2
  adb shell input keyevent HOME
  wait $RP
  adb logcat -d -v epoch > "$OUT/log$r.txt"
  adb pull /sdcard/r.mp4 "$OUT/rec$r.mp4" >/dev/null 2>&1
  python3 -I "$HERE/coldstart_analyze.py" "$OUT/log$r.txt" "$OUT/rec$r.mp4" >> "$OUT/summary.txt"
done
python3 -I "$HERE/coldstart_analyze.py" --summary "$OUT/summary.txt"
