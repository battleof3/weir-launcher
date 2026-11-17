#!/usr/bin/env python3
"""Round 14 helper: tools/r14_ui.py find <text-substring> -> prints "x y" of the first matching node's centre (uiautomator dump from stdin)."""
import re, sys
x = sys.stdin.read()
key = sys.argv[2].lower()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x):
    t, d, a, b, c, e = m.groups()
    if key in t.lower() or key in d.lower():
        print((int(a) + int(c)) // 2, (int(b) + int(e)) // 2); break
