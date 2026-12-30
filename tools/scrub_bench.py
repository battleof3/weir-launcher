#!/usr/bin/env python3
"""Task 020 T24 and T25: 20 s of scrubbing on release builds, two builds interleaved: frame times, missed frames, and memory (total PSS) 10 s after.

    tools/scrub_bench.py [-s serial] [-n blocks] [-w only the ways with this word] old.apk new.apk

Ways: each build in Default and in Glass ("clear_glass"), and the new one in Default with the letters' tilt at its top end. Both builds must be signed with the same key.
"""
import os, re, statistics as st, subprocess, sys
args = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); blocks = 5; word = ""
while args and args[0] in ("-s", "-n", "-w"):
    k, v, args = args[0], args[1], args[2:]
    if k == "-s": serial = v
    elif k == "-w": word = v
    else: blocks = int(v)
old, new = args
P = "dev.cleanroom.launcher"; HERE = os.path.dirname(os.path.abspath(__file__))
HOME = "cmd activity start-activity -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null"
def sh(c): return subprocess.run(["adb", "-s", serial, "shell", c], capture_output=True, text=True, timeout=120).stdout
WAYS = {"old Default": (old, []), "new Default": (new, []), "new Default 36°": (new, ["letter_lean=36"]), "old Glass": (old, ["theme=clear_glass"]), "new Glass": (new, ["theme=clear_glass"])}
WAYS = {w: v for w, v in WAYS.items() if word in w}
SMALL = ["strip_larger=false", "strip_letters_larger=false"]  # Compact in both: the name before 026 C and the one since
got = {w: {"p90": [], "janky": [], "pss": []} for w in WAYS}; names = list(WAYS); last = None
for b in range(blocks):
    turn = names[b % len(names):] + names[:b % len(names)]
    for w in turn:
        apk, keys = WAYS[w]
        if apk != last:
            r = subprocess.run(["adb", "-s", serial, "install", "-r", "-d", "-g", apk], capture_output=True, text=True)
            if "Success" not in r.stdout: sys.exit(r.stdout + r.stderr)
            last = apk
        subprocess.run([HERE + "/state.py", "-s", serial, "fav=9", "top_content=clock", *SMALL, *keys], capture_output=True)
        x = sh(f"{HOME}; sleep 4; input swipe 1040 1100 1040 1900 1500; sleep 0.5; dumpsys gfxinfo {P} reset >/dev/null; for i in 1 2 3 4 5; do input swipe 1040 1100 1040 1900 2000; input swipe 1040 1900 1040 1100 2000; done; dumpsys gfxinfo {P}; {HOME}; sleep 10; dumpsys meminfo {P} | grep -E 'TOTAL PSS'")
        n = int(re.search(r"Total frames rendered: (\d+)", x)[1]); g = got[w]
        g["janky"].append(100 * int(re.search(r"Janky frames: (\d+)", x)[1]) / n); g["p90"].append(int(re.search(r"90th percentile: (\d+)ms", x)[1]))
        g["pss"].append(int(re.search(r"TOTAL PSS:\s+(\d+)", x)[1]) / 1024)
        print(f"block {b + 1} {w}: {n} frames, 90 % within {g['p90'][-1]} ms, {g['janky'][-1]:.1f} % missed, {g['pss'][-1]:.1f} MB", file=sys.stderr, flush=True)
for w, g in got.items():
    m = lambda k, f: f"{st.median(g[k]):{f}} ({min(g[k]):{f}}-{max(g[k]):{f}})"
    print(f"{w:16} 90 % of frames within {m('p90', '.0f')} ms   missed {m('janky', '.1f')} %   PSS {m('pss', '.1f')} MB   n={len(g['pss'])}")
