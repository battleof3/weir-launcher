#!/bin/bash
# First strip touch after a cold start (docs/history/worker-notes/r4-core.md). Usage: tools/firsttouch.sh <serial> <runs> <wait_s> [y=1030]
# Per run: force-stop, Home, wait, touch the strip (G) for 700 ms. Prints ms from the touch marker to the first list draw and
# the first bulge draw (LauncherPerf markers stripTouch, listDrawn, bulgeDrawn), then median/range.
S=$1; RUNS=${2:-10}; W=${3:-4}; Y=${4:-1030}
export ANDROID_SERIAL=$S
for r in $(seq 1 $RUNS); do
  adb shell am force-stop dev.cleanroom.launcher; adb logcat -c
  adb shell input keyevent HOME; sleep $W
  adb shell input swipe 1035 $Y 1035 $Y 700; sleep 1
  adb logcat -d -v epoch | python3 -I -c '
import sys,re
m={}
for l in sys.stdin:
    g=re.match(r"\s*(\d+\.\d+).*LauncherPerf\s*:\s*(\w+)",l)
    if g and g.group(2) not in m: m[g.group(2)]=float(g.group(1))*1000
if "stripTouch" in m: print(round(m.get("listDrawn",0)-m["stripTouch"]), round(m.get("bulgeDrawn",0)-m["stripTouch"]))
else: print("none")'
done | tee /tmp/firsttouch.$$ | awk '{print}'
python3 -I - /tmp/firsttouch.$$ <<'PY'
import sys,statistics
rows=[l.split() for l in open(sys.argv[1]) if l.strip() and l.strip()!="none"]
for i,n in enumerate(("touch->listDrawn","touch->bulgeDrawn")):
    v=[int(r[i]) for r in rows]
    if v: print(n,"median",statistics.median(v),"range",min(v),"-",max(v),"n",len(v))
PY
