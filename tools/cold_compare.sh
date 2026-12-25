#!/bin/bash
# Cold start "Displayed" of several states, interleaved, block order rotated, the first start after each change left out.
# Usage: tools/cold_compare.sh <blocks> <starts per block> <label=apk[=settings.xml]>...
# apk: a file, or - to keep what is installed. settings.xml: a copy of the launcher's settings to put in place first (adb root).
# Set up a state with tools/look.sh on the debug build, pull its settings.xml, then measure the release build with it.
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5554}
P=dev.cleanroom.launcher; D=/data/data/$P; B=$1; R=$2; shift 2; S=("$@"); n=${#S[@]}
OUT=$(mktemp -d); LAST=
prefs(){ adb shell "cp /data/local/tmp/s.xml $D/shared_prefs/settings.xml && chown \$(stat -c %u:%g $D) $D/shared_prefs/settings.xml && chmod 660 $D/shared_prefs/settings.xml && restorecon $D/shared_prefs/settings.xml" 2>/dev/null; }
# Settings in front: with Home in front the system would restart the launcher by itself before the key press.
start(){ adb shell "am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 0.7; am force-stop $P; sleep 0.4; logcat -c; input keyevent HOME; sleep 1.7; logcat -d -s ActivityTaskManager:I" |
  tr -d '\r' | sed -n "s/.*Displayed $P[^:]*: +//p" | head -1 | awk '{s=$1; t=0; if (match(s,/^[0-9]+s/)) {t=1000*substr(s,1,RLENGTH-1); s=substr(s,RLENGTH+1)} sub(/ms/,"",s); print t+s}'; }
adb root >/dev/null 2>&1; adb wait-for-device
for b in $(seq 0 $((B-1))); do for k in $(seq 0 $((n-1))); do
  IFS== read -r l a x <<<"${S[$(((b+k)%n))]}"
  adb shell am force-stop $P
  [ "$a" != - ] && [ "$a" != "$LAST" ] && { adb install -r -d "$a" >/dev/null || exit 1; LAST=$a; }
  [ -n "$x" ] && { adb push "$x" /data/local/tmp/s.xml >/dev/null 2>&1; prefs; }
  start >/dev/null; sleep 1.5
  for r in $(seq 1 $R); do start >>"$OUT/$l"; done
done; done
python3 -I - "$OUT" "${S[@]%%=*}" <<'P'
import sys,statistics as s
for l in sys.argv[2:]:
    v=[float(x) for x in open(sys.argv[1]+'/'+l) if x.strip()]
    print(f"{l}: median {s.median(v):.1f} ms, range {min(v):.0f}-{max(v):.0f}, n={len(v)}")
P
rm -r "$OUT"
