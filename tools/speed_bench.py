#!/usr/bin/env python3
"""Reaction times and missed frames of task 011 A2 on release builds, two builds interleaved.

    tools/speed_bench.py [-s serial] [-n repeats] [-o out.json] [-w times|frames] [-b blocks] [-p regex of names] old.apk new.apk [setup ...]

Setups: default, skeuomorphic (with a line-icon pack; frames only), everything (with the moving-sensor script for the frames).
Times: from the touch (or the end of it, where the lift opens something), as the system's input queue dates it, to the end of the first
frame drawn after it, from the platform's own frame records (dumpsys gfxinfo framestats). Nothing inside the launcher is asked.
Frames: the platform's share of frames that missed their deadline while scrubbing, scrolling, pulling past the end and typing.
Builds alternate; both must be signed with the same key. Needs what start_bench.py needs.
"""
import json, os, re, statistics as st, subprocess, sys, time
import importlib.util
HERE = os.path.dirname(os.path.abspath(__file__))
args = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); reps = 5; out = None; what = "times frames"; blocks = 2; pick = ""
while args and args[0] in ("-s", "-n", "-o", "-w", "-b", "-p"):
    k, v, args = args[0], args[1], args[2:]
    if k == "-s": serial = v
    elif k == "-n": reps = int(v)
    elif k == "-w": what = v
    elif k == "-b": blocks = int(v)
    elif k == "-p": pick = v
    else: out = v
old, new, setups = args[0], args[1], args[2:] or ["default", "skeuomorphic", "everything"]
sys.argv = ["start_bench.py", "-s", serial]; sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location("start_bench", HERE + "/start_bench.py"); B = importlib.util.module_from_spec(spec); spec.loader.exec_module(B)
P, sh = B.P, B.sh
HOME = "cmd activity start-activity -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null"
STRIP = 1040  # x of the letter strip

def nodes():
    for _ in range(4):
        x = sh("rm -f /data/local/tmp/sb.xml; uiautomator dump /data/local/tmp/sb.xml >/dev/null 2>&1; cat /data/local/tmp/sb.xml 2>/dev/null")
        if P in x: break
        time.sleep(1)
    return [(m[1] or m[2], [int(v) for v in m.groups()[2:]]) for m in re.finditer(r'text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', x)]
def at(name, tries=6):
    """The middle of the row called [name], scrolled to when it is further down."""
    for _ in range(tries):
        for t, b in nodes():
            if t == name and b[3] < 2250: return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2
        sh("input swipe 540 1700 540 1000 250"); time.sleep(0.5)
    raise SystemExit(f"{name} is not on the screen")

def react(cmd, act, wait=0.9, after=0, begun=False):
    """ms from the last [act] event (DOWN or UP) of [cmd] to the end of the next frame of the launcher ([after] ms later at the earliest: the wait for a long press; [begun]: only frames begun after the event, not one already on its way)."""
    log = sh(f"dumpsys gfxinfo {P} reset >/dev/null; {cmd}; sleep {wait}; dumpsys input | grep -E 'action=({act}|{'0' if act == 'DOWN' else '1'})[,)]' ; echo ====; dumpsys gfxinfo {P} framestats")
    ev, _, fr = log.partition("====")
    t = [int(m) for m in re.findall(r"eventTime=(\d+)", ev)]
    if not t: return None
    t = max(t); t0 = t; t += int(after * 1e6); best = None
    for block in re.findall(r"---PROFILEDATA---\s*\n(.*?)---PROFILEDATA---", fr, re.S):
        rows = [r.split(",") for r in block.strip().splitlines()]
        if not rows or "IntendedVsync" not in rows[0]: continue
        h = rows[0]; iv, done = h.index("IntendedVsync"), h.index("FrameCompleted")
        for r in rows[1:]:
            if len(r) >= len(h) - 1 and int(r[done]) > t and int(r[iv]) > t - (0 if begun else 16_700_000): best = min(best or 1 << 62, int(r[done]))
    return (best - t0) / 1e6 if best else None

def shares(cmd):
    r = sh(f"dumpsys gfxinfo {P} reset >/dev/null; {cmd}; dumpsys gfxinfo {P}", 90)
    n = re.search(r"Total frames rendered: (\d+)", r); j = re.search(r"Janky frames: (\d+)", r); return (int(n[1]), int(j[1])) if n and j else (0, 0)

def front(): sh(f"am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 0.6; {HOME}; sleep 1.1")
def times(setup, spot):
    x, y = spot["row"]; dx, dy = spot["dot"]
    return {
        "return to Home": lambda: (sh("am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 0.9"), react("input keyevent HOME", "UP"))[1],
        "app list from the strip": lambda: (front(), react(f"input motionevent DOWN {STRIP} 1030", "DOWN"), sh(f"input motionevent UP {STRIP} 1030"))[1],
        "search": lambda: (front(), react("input swipe 540 700 540 1300 120", "DOWN"))[1],  # it opens during the pull
        "options sheet": lambda: (front(), react(f"input motionevent DOWN {x} {y}", "DOWN", 1.3, 390), sh(f"input motionevent UP {x} {y}"))[1],
        "action picker": lambda: (front(), react(f"input tap {dx} {dy}", "UP"))[1],
        "notification panel": lambda: (front(), react(f"input swipe 200 {spot['note'][1]} 800 {spot['note'][1]} 120", "DOWN"))[1] if spot.get("note") else None,
        "variant flip": lambda: (front(), react(f"input swipe {dx} {dy} {dx} {dy - 500} 120", "UP", begun=True))[1],
        "settings category": lambda: (sh(f"am force-stop com.android.settings; {HOME}; sleep 0.8"), open_settings(), react(f"input tap {spot['cat'][0]} {spot['cat'][1]}", "UP"))[2],
        "section in a category": lambda: react(f"input tap {spot['sec'][0]} {spot['sec'][1]}", "UP"),
    }
def open_settings(): sh(f"am start -n {P}/.SettingsActivity >/dev/null 2>&1; sleep 1")

def put(setup):
    B.access(True)
    if setup == "everything": B.everything(); B.sh(f"true")
    elif setup == "skeuomorphic": B.wallpaper("busy"); B.state("theme=skeuomorphic", "light_dark=skeuomorphic=dark", "fav=9", "top_content=clock", "notifications_on=true", *B.LP); B.previews(True)
    else: B.wallpaper("busy"); B.state("notifications_on=true", "fav=9", "top_content=clock"); B.previews(True)
    B.state("keep=1", "dot.swipe_up=flip_light_dark"); B.warm(1)

FRAMES = {
    "scrubbing": lambda: (front(), shares(f"for i in 1 2 3; do input swipe {STRIP} 1100 {STRIP} 1900 1500; input swipe {STRIP} 1900 {STRIP} 1100 1500; done"))[1],
    "scrolling the app list": lambda: (sh(f"{HOME}; sleep 0.6; input tap {STRIP} 1150; sleep 0.8"), shares("for i in 1 2 3 4 5; do input swipe 540 1900 540 500 150; sleep 0.7; done; for i in 1 2 3 4 5; do input swipe 540 700 540 1900 150; sleep 0.7; done"))[1],
    "past the end": lambda: (sh(f"{HOME}; sleep 0.6; input tap {STRIP} 1950; sleep 0.6; for i in 1 2 3 4 5 6; do input swipe 540 1900 540 300 250; sleep 0.4; done; sleep 1"), shares("for i in 1 2 3 4 5; do input swipe 540 1700 540 900 400; sleep 0.8; done"))[1],
    "typing in search": lambda: (sh(f"{HOME}; sleep 0.6; input swipe 540 700 540 1300 120; sleep 1"), shares("for c in a l a r m; do input text $c; sleep 0.15; done; for i in 1 2 3 4 5; do input keyevent 67; sleep 0.15; done"), sh("input keyevent BACK; input keyevent BACK"))[1],
}

res = {}
for setup in setups:
    got = {"old": {}, "new": {}}
    for block in range(blocks):
        for which, apk in (("old", old), ("new", new)) if block % 2 == 0 else (("new", new), ("old", old)):
            r = subprocess.run(["adb", "-s", serial, "install", "-r", "-d", "-g", apk], capture_output=True, text=True)
            if "Success" not in r.stdout: sys.exit(r.stdout + r.stderr)
            put(setup); g = got[which]
            if "times" in what and setup != "skeuomorphic":
                front(); size = [t for t in nodes()]
                rows = [(t, b) for t, b in size if t and b[0] < 500 and b[2] - b[0] > 60 and 900 < b[1] < 2100]
                dot = next(((b[0] + b[2]) // 2, (b[1] + b[3]) // 2) for t, b in size if b[1] > 2000 and b[0] > 800 and t)
                note = next((((b[0] + b[2]) // 2, (b[1] + b[3]) // 2) for t, b in size if "Preview" in t), None)
                spot = {"row": ((rows[0][1][0] + rows[0][1][2]) // 2, (rows[0][1][1] + rows[0][1][3]) // 2), "dot": dot, "note": note}
                open_settings(); spot["cat"] = at("Home"); sh(f"input tap {spot['cat'][0]} {spot['cat'][1]}; sleep 1"); spot["sec"] = at("Top of Home" if any(t == "Top of Home" for t, _ in nodes()) else "Top area")
                for name, f in times(setup, spot).items():
                    if not re.search(pick, name): continue
                    for _ in range(reps):
                        B.quiet(); t0 = time.time(); v = f(); print(f"   {which} {name}: {v and round(v)} ms ({time.time() - t0:.1f} s)", file=sys.stderr, flush=True)
                        if v is not None: g.setdefault(name, []).append(v)
            if "frames" in what:
                tilt = subprocess.Popen([HERE + "/tilt_sensors.sh", "900"], env={**os.environ, "ANDROID_SERIAL": serial}) if setup == "everything" else None
                for name, f in list(FRAMES.items()) * (reps if what == "frames" else 1):
                    if not re.search(pick, name): continue
                    
                    for _ in range(3):  # a swipe injected while the emulator stalls can arrive as a tap and open an app: such a run doesn't count
                        B.quiet(); n, j = f()
                        if P in sh("dumpsys window displays | grep mCurrentFocus") and n > 20: break
                        print(f"   {which} {name}: discarded ({n} frames)", file=sys.stderr, flush=True)
                    else: continue
                    print(f"   {which} {name}: {j} of {n} frames", file=sys.stderr, flush=True)
                    a = g.setdefault("frames: " + name, [0, 0]); a[0] += n; a[1] += j
                if tilt: tilt.terminate(); tilt.wait()
            B.previews(False); B.media(False)
    print(f"== {setup} (load {os.getloadavg()[0]:.1f})", flush=True)
    for name in got["old"]:
        a, b = got["old"][name], got["new"].get(name)
        if name.startswith("frames"): print(f"{name:32} old {100 * a[1] / max(1, a[0]):5.1f} % of {a[0]}   new {100 * b[1] / max(1, b[0]):5.1f} % of {b[0]}   {100 * b[1] / max(1, b[0]) - 100 * a[1] / max(1, a[0]):+5.1f} points")
        elif b: print(f"{name:32} old {st.median(a):6.1f} ms ({min(a):.0f}-{max(a):.0f})   new {st.median(b):6.1f} ms ({min(b):.0f}-{max(b):.0f})   {100 * (st.median(b) / st.median(a) - 1):+5.1f} %  n={len(a)}, {len(b)}")
    sys.stdout.flush(); res[setup] = got
    if out: json.dump(res, open(out, "w"))
