#!/bin/bash
# Round 14: cold start before/after, interleaved. Usage: tools/r14_cold.sh <base.apk> <new.apk> <outdir> [runs=5] [cycles=2]
export ANDROID_SERIAL=${SER:-emulator-5554}
HERE=$(cd "$(dirname "$0")" && pwd)
B=$1; N=$2; O=$3; R=${4:-5}; C=${5:-2}
mkdir -p "$O"
for c in $(seq 1 $C); do
  for which in base new; do
    apk=$B; [ $which = new ] && apk=$N
    adb install -r "$apk" >/dev/null
    "$HERE/coldstart.sh" $ANDROID_SERIAL $R "$O/$which-c$c" 7 > "$O/$which-c$c.txt" 2>&1
  done
done
