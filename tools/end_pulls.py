#!/usr/bin/env python3
"""Pulls that start while a list is still springing back from its end must stay pulls: counts how often one opens an app or a sheet.

    tools/end_pulls.py [-s serial] [-n tries] [-p pause in ms]

Works with the installed launcher as it is set up. Each try opens the app list at its end and pulls on six times; every
finger comes down 100 ms (-p) after the last one left (a monkey script, because the `input` command is too slow for that). Afterward the app list must still be in front.
"""
import re, subprocess, sys
a = sys.argv[1:]; serial = "emulator-5554"; n = 20; pause = 100
while a:
    if a[0] == "-s": serial = a[1]
    elif a[0] == "-p": pause = int(a[1])
    else: n = int(a[1])
    a = a[2:]
def sh(c): return subprocess.run(["adb", "-s", serial, "shell", c], capture_output=True, text=True).stdout
def pull(y0, y1, steps=10):
    out = [f"DispatchPointer(0,0,0,540,{y0},1,1,0,1,1,0,0)"]
    for i in range(1, steps + 1): out += ["UserWait(16)", f"DispatchPointer(0,0,2,540,{y0 + (y1 - y0) * i // steps},1,1,0,1,1,0,0)"]
    for _ in range(8): out += ["UserWait(16)", f"DispatchPointer(0,0,2,540,{y1},1,1,0,1,1,0,0)"]  # stops before it leaves: no fling
    return out + [f"DispatchPointer(0,0,1,540,{y1},1,1,0,1,1,0,0)", f"UserWait({pause})"]
script = "\n".join(["type= raw events", "count= 1", "speed= 1.0", "start data >>"] + pull(1800, 900) * 6) + "\n"
subprocess.run(["adb", "-s", serial, "shell", "cat > /data/local/tmp/pulls.txt"], input=script, text=True)
bad = 0
for i in range(n):
    sh("am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 0.8; cmd activity start-activity -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null; sleep 1; input tap 1040 2090; sleep 0.8; for i in 1 2 3 4; do input swipe 540 1900 540 300 200; done; sleep 1; "
       "monkey -f /data/local/tmp/pulls.txt 1 >/dev/null 2>&1; sleep 1.5")
    front = sh("dumpsys window displays | grep mCurrentFocus")
    ok = "dev.cleanroom.launcher/" in front
    if not ok: bad += 1; m = re.search(r"(\S+)/\S+}", front); print(f"try {i + 1}: opened {m[1] if m else 'nothing in front'}", flush=True)
print(f"{bad} of {n} tries opened something")
