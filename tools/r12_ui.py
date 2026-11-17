#!/usr/bin/env python3
"""Round 12 helper: print the centre of the first node whose text/content-desc contains the argument, from a uiautomator dump on stdin.
Usage: adb shell uiautomator dump /dev/stdout | python3 -I tools/r12_ui.py "Hide notification text" -> "x y" (exit 1 if absent)."""
import re, sys
xml = sys.stdin.read()
want = sys.argv[1].lower()
for m in re.finditer(r'<node [^>]*?text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
    t, d, x1, y1, x2, y2 = m.groups()
    if want in t.lower() or want in d.lower():
        print((int(x1) + int(x2)) // 2, (int(y1) + int(y2)) // 2)
        sys.exit(0)
sys.exit(1)
