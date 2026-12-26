#!/usr/bin/env python3
"""Frame by frame, where a dragged companion is drawn (task 018 B4, T5): the change of side round the finger, and picking up.

    tools/companion_path.py [-s serial] [-r out.mp4] bee|cat|pencil side|rest|free [speed dp/s]     (debug build; speed: 60 for side, else 300)

side: snapped to the strip, the finger goes up past the strip's top and back down, three times. rest, free: picked up at its resting
place, or from a free spot, and dragged off. For every place drawn it takes the step since the last one, less the finger's own movement
while snapped, and prints the longest steps up or down and sideways, and how near it came to the finger later than 200 ms after it
attached. The strip is on the right; with LEFT=1 the paths are mirrored for a strip on the left (432 dp wide screen). -r records the screen too.
"""
import os, re, subprocess, sys, time
a = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); rec = None
while a and a[0] in ("-s", "-r"):
    if a[0] == "-s": serial = a[1]
    else: rec = a[1]
    a = a[2:]
kind, what = a[0], a[1]; speed = float(a[2]) if len(a) > 2 else 60 if what == "side" else 300
def sh(c): return subprocess.run(["adb", "-s", serial, "shell", c], capture_output=True, text=True).stdout
P = "dev.cleanroom.launcher"
def cast(cls, act, x): sh(f"am broadcast -n {P}/.{cls} -a {P}.{act} {x} >/dev/null")
def comp(x): cast("companion.CompanionDebugReceiver", "DEBUG_COMPANION", x)
def touch(x, wait=None):
    if wait: sh("logcat -c")
    cast("ui.TouchDebugReceiver", "DEBUG_TOUCH", x)
    for _ in range(200 if wait else 0):
        if wait in sh("logcat -d -s WeirTouch:I"): return
        time.sleep(0.1)
def mirror(path): return " ".join(f"{432 - float(p.split(',')[0]):g},{p.split(',')[1]}" for p in path.split()) if os.environ.get("LEFT") else path
def center():
    sh("logcat -c"); comp("--es op state"); time.sleep(0.5)
    m = re.search(r" at=([\d.]+),([\d.]+)", sh("logcat -d -s WeirCompanion:I")); return float(m[1]), float(m[2])
comp("--es set off"); time.sleep(0.4)
comp(f"--es set {kind} --es animate on --es follow on --es random off"); time.sleep(1.2)
if what == "side":
    comp("--es at 200,450"); time.sleep(1.5); x, y = center()
    touch(f"--es op down --es at {x},{y}"); touch(f"--es op move --es path '{mirror('370,560')}' --ef speed 300", "moved"); time.sleep(1)
    path = mirror("370,370 370,530 370,370 370,530 370,370 370,530")
elif what == "free": comp("--es at 200,450"); time.sleep(1.5); x, y = center(); path = f"{x},{y+30} {x-60},{y+120}"
else: x, y = center(); path = f"{x},{y+60} {x-150},{y+160}" if y < 600 else f"{x},{y-60} {x-150},{y-160}"
r = subprocess.Popen(["adb", "-s", serial, "shell", "screenrecord --bit-rate 12000000 --time-limit 25 /sdcard/path.mp4"]) if rec else None
if rec: time.sleep(1.2)
if what != "side": touch(f"--es op down --es at {x},{y}"); time.sleep(0.3)
sh("logcat -c"); comp("--es trace on"); time.sleep(0.3)

cast("ui.TouchDebugReceiver", "DEBUG_TOUCH", f"--es op move --es path '{path}' --ef speed {speed}")
for _ in range(400):
    log = sh("logcat -d -s WeirCompanion:I WeirTouch:I")
    if "moved" in log: break
    time.sleep(0.1)
time.sleep(0.8); log = sh("logcat -d -s WeirCompanion:I"); comp("--es trace off"); cast("ui.TouchDebugReceiver", "DEBUG_TOUCH", "--es op up")
if rec: sh("pkill -INT screenrecord"); r.wait(); time.sleep(0.5); subprocess.run(["adb", "-s", serial, "pull", "/sdcard/path.mp4", rec], capture_output=True)
rows = []
for m in re.finditer(r"path t=(\d+) at=([-\d.]+),([-\d.]+) finger=([-\d.]+),([-\d.]+) since=(\d+) clear=([-\d.]+) attached=(\w+) side=([-\d.]+)", log):
    t, cx, cy, fx, fy, since, clear = int(m[1]), *map(float, m.groups()[1:7]); row = (t, cx, cy, fx, fy, since, clear, m[8] == "true", float(m[9]))
    # Several touches can come before one frame: the last place in 12 ms is the one drawn.
    if rows and t - rows[-1][0] < 12: rows[-1] = row
    else: rows.append(row)
steps = []
for p, q in zip(rows, rows[1:]):
    steps.append((q[0] - rows[0][0], q[0] - p[0], q[1] - p[1], q[2] - p[2], q[2] - p[2] - (q[4] - p[4] if q[7] and p[7] and kind != "cat" else 0), q))
gap = sorted(s[1] for s in steps)
print(f"{kind} {what} {speed:.0f} dp/s: {len(rows)} places, {gap[len(gap)//2] if gap else 0} ms apart (median)")
for name, i in (("up or down", 4), ("sideways", 2)):
    print(f"  longest {name}: " + ", ".join(f"{s[i]:+.0f} dp in {s[1]} ms at {s[0]}" for s in sorted(steps, key=lambda s: -abs(s[i]))[:4]))
near = [q for q in rows if q[7] and q[5] >= 200]
print("  nearest to the finger from 200 ms on: " + (f"{min(q[6] for q in near):.1f} dp" if near else "-") + (f"; changes of side {sum(1 for p, q in zip(rows, rows[1:]) if (q[8] in (0, 1)) and p[8] not in (0, 1))}"))
if os.environ.get("ALL"): [print("   ", *s[:5], s[5][6:], sep="\t") for s in steps]
