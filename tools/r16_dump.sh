#!/bin/bash
# prints text nodes with bounds from a uiautomator dump
adb shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; adb shell cat /sdcard/d.xml | python3 -I -c '
import sys,re
for m in re.finditer(r"<node[^>]*?text=\"([^\"]*)\"[^>]*?bounds=\"([^\"]*)\"", sys.stdin.read()):
    if m.group(1): print(m.group(1), m.group(2))'
