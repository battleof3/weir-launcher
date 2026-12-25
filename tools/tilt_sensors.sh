#!/bin/sh
# Task 017 E: the moving-sensor script. Turns the emulator by setting its accelerometer: the phone rolls between -20 and 20
# degrees and pitches about upright, at least 5 degrees every second, so real readings keep changing.
# tools/tilt_sensors.sh [seconds]   ANDROID_SERIAL chooses the emulator. Leaves it leaning back.
end=$(($(date +%s) + ${1:-60}))
i=0
while [ "$(date +%s)" -lt "$end" ]; do
  # The phone is held leaning back 30 degrees: nearly upright, gravity says nothing of a roll. roll: -20 -10 0 10 20 10 0 -10 ...
  # pitch: a quarter period behind, half as far.
  set -- $(awk -v i=$i 'BEGIN { split("-20 -10 0 10 20 10 0 -10", a, " "); r = a[i % 8 + 1] * 3.14159265 / 180; p = (30 + a[(i + 2) % 8 + 1] * 0.5) * 3.14159265 / 180;
    printf "%.3f %.3f %.3f", 9.81 * sin(r), 9.81 * cos(r) * sin(p), 9.81 * cos(r) * cos(p) }')
  adb emu sensor set acceleration "$1:$2:$3" >/dev/null
  i=$((i + 1))
  sleep 0.5
done
adb emu sensor set acceleration 0:4.905:8.496 >/dev/null
