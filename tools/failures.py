#!/usr/bin/env python3
"""Lists the failed unit tests of the app module with their messages (python3 tools/failures.py)."""
import glob, html, os, re
root = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "build", "test-results", "testDebugUnitTest")
n = 0
for f in sorted(glob.glob(root + "/*.xml")):
    s = open(f, encoding="utf-8").read()
    n += len(re.findall("<testcase ", s))
    for m in re.finditer(r'<testcase name="([^"]+)"[^>]*>\s*<failure message="([^"]*)', s):
        print(f.split(".")[-2], m.group(1), "::", html.unescape(m.group(2))[:1500], "\n")
print(n, "tests")
