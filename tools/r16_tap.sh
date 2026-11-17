#!/bin/bash
# tools/r16_tap.sh "<text substring>"  taps the first node whose text/desc contains it
adb shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1
xy=$(adb shell cat /sdcard/d.xml | python3 -I -c '
import sys,re
t=sys.argv[1].lower()
for m in re.finditer(r"<node[^>]*?text=\"([^\"]*)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"", sys.stdin.read()):
    if t in m.group(1).lower():
        a=[int(x) for x in m.groups()[1:]]; print((a[0]+a[2])//2,(a[1]+a[3])//2); break' "$1")
[ -n "$xy" ] && adb shell input tap $xy && echo tapped $xy || echo "not found: $1"
