#!/usr/bin/env python3
"""Counts the unit tests of the last run and names the failed ones."""
import glob, os, xml.etree.ElementTree as ET
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); n = 0; bad = []
for p in glob.glob(root + "/*/build/test-results/testDebugUnitTest/*.xml"):
    for c in ET.parse(p).getroot().iter("testcase"):
        n += 1
        if c.find("failure") is not None or c.find("error") is not None: bad.append(c.get("classname") + "." + c.get("name"))
print(n, "tests,", len(bad), "failed", *bad, sep="\n  " if bad else " ")
