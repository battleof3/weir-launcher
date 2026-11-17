#!/bin/bash
# Round 12: staged left drag on the first favourite across the commit point (a third of the row, 283 px) several times, then release
# below the commit point (springs back). Records the screen. Usage: r12_drag.sh <outfile.mp4> [dir=left]
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5554}
OUT=${1:-/tmp/drag.mp4}; Y=190
M() { adb shell input motionevent $1 $2 $Y; }
adb shell "screenrecord --bit-rate 8000000 --time-limit 9 /sdcard/drag.mp4" & RP=$!
sleep 1
M DOWN 850; M MOVE 800; M MOVE 700; M MOVE 600; M MOVE 520   # before the commit point
M MOVE 450; M MOVE 400; M MOVE 350                          # past it (dx -400 .. -500)
M MOVE 520; M MOVE 600                                       # back (second approach)
M MOVE 450; M MOVE 380; M MOVE 330                           # across again
M MOVE 560; M MOVE 650; M MOVE 700                           # back, below the commit point
M UP 700
wait $RP
adb pull /sdcard/drag.mp4 "$OUT" >/dev/null
