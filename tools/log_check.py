#!/usr/bin/env python3
"""Looks through the launcher's own log of a session (task 011 T16) for what may never be in it.

    tools/log_check.py session.log ...

First the words the test data holds (notification texts, calendar entries, contacts, the test place, what is playing, what the session
types into search), then the shapes of every line the launcher itself wrote, numbers as #, for a person to read.
"""
import re, sys, collections
WORDS = r"some_text|\bpreview\b|dentist|holiday|evening call|berlin|52\.52?\b|13\.40?\b|\bsong\b|\bband\b|\bann\b|zzz|no tes|notes\b|query=|battery|steps|screen.?time|sunrise|sunset|latitude|longitude|https?://\S+[/?]|u10[: ]|tilt|\bdp\b.*finger|Test (one|two)"
OURS = re.compile(r" [VDIWEF] (Launcher\w*|Weir\w*|dev\.clean\w*|AndroidRuntime|System\.err|Arct\w*) *: (.*)")
for f in sys.argv[1:]:
    lines = open(f, errors="replace").read().splitlines(); shapes = collections.Counter(); hits = []
    for l in lines:
        body = l.split(": ", 1)[-1]
        if re.search(WORDS, body, re.I) and "schemas.android.com" not in body and not re.match(r"\s*at ", body): hits.append(l[:220])
        m = OURS.search(l)
        if m: shapes[m[1] + ": " + re.sub(r"\d+", "#", m[2])[:140]] += 1
    print(f"== {f}: {len(lines)} lines, {len(hits)} with a word to look for"); [print("  !", h) for h in hits[:20]]
    for s, n in shapes.most_common(60): print(f"  {n:4} {s}")
