#!/usr/bin/env python3
"""Task 021 T20: typing in search on release builds, three ways interleaved: the build before from the top, this one from the top and from the bottom.

    tools/type_bench.py [-s serial] [-b blocks] [-w all|frames] old.apk new.apk

Ten queries a block, typed letter by letter and deleted again. Times: from a letter's key event, as the system's input queue dates it, to the end of the first
frame drawn after it (the app rows are found in the same pass as the letter). Frames: the platform's share that missed the deadline, over typing and deleting,
and over opening search with its keyboard. With -w frames only those, in more frames and with each block's share. The builds must be signed with the same key.
"""
import os, re, statistics as st, subprocess, sys
args = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); blocks = 4; what = "all"
while args and args[0] in ("-s", "-b", "-w"):
    k, v, args = args[0], args[1], args[2:]
    if k == "-s": serial = v
    elif k == "-w": what = v
    else: blocks = int(v)
old, new = args
P = "dev.cleanroom.launcher"; HERE = os.path.dirname(os.path.abspath(__file__))
HOME = "cmd activity start-activity -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null"
QUERIES = ["alar", "cale", "gall", "twin", "juni", "opal", "koal", "sett", "blue", "wall"]
def sh(c, t=90): return subprocess.run(["adb", "-s", serial, "shell", c], capture_output=True, text=True, timeout=t).stdout
def shares(x): return int(re.search(r"Total frames rendered: (\d+)", x)[1]), int(re.search(r"Janky frames: (\d+)", x)[1])
def letters(x):
    """ms from each letter to the first frame finished after it, and whose drawing began after it."""
    ev, _, fr = x.partition("====")
    down = sorted({int(m) for m in re.findall(r"KeyEvent\([^\n]*?eventTime=(\d+)[^\n]*?action=(?:DOWN|0)[,)]", ev)})
    done = []
    for block in re.findall(r"---PROFILEDATA---\s*\n(.*?)---PROFILEDATA---", fr, re.S):
        rows = [r.split(",") for r in block.strip().splitlines()]
        if not rows or "IntendedVsync" not in rows[0]: continue
        iv, fc = rows[0].index("IntendedVsync"), rows[0].index("FrameCompleted")
        done += [(int(r[iv]), int(r[fc])) for r in rows[1:] if len(r) > fc]
    out = []
    for t in down:
        c = [f for v, f in done if f > t and v > t - 16_700_000]
        if c and (min(c) - t) / 1e6 < 400: out.append((min(c) - t) / 1e6)
    return out
ARMS = {"before": (old, None), "top": (new, "false"), "bottom": (new, "true")}
got = {a: {"ms": [], "typing": [0, 0], "opening": [0, 0], "blocks": []} for a in ARMS}
names = list(ARMS)
for b in range(blocks):
    for a in names[b % 3:] + names[:b % 3]:
        apk, order = ARMS[a]; g = got[a]
        r = subprocess.run(["adb", "-s", serial, "install", "-r", "-d", "-g", apk], capture_output=True, text=True)
        if "Success" not in r.stdout: sys.exit(r.stdout + r.stderr)
        subprocess.run([HERE + "/state.py", "-s", serial, "fav=5", "top_content=clock", "search_messages=true", "swipe_down_v2=search"] + (["results_from_bottom=" + order] if order else []), capture_output=True)
        sh(f"{HOME}; sleep 4; input swipe 540 700 540 1300 120; sleep 1.2; input text al; sleep 1; input keyevent 67 67; sleep 0.5; input keyevent 4; input keyevent 4; sleep 1")
        if what == "frames":
            words = " ".join(QUERIES)
            n, j = shares(sh(f"{HOME}; sleep 0.8; input swipe 540 700 540 1300 120; sleep 1.2; dumpsys gfxinfo {P} reset >/dev/null; for q in {words}; do for i in 0 1 2 3; do input text $(echo $q | cut -c$((i + 1))); sleep 0.1; done; input keyevent 67; sleep 0.1; input keyevent 67; sleep 0.1; input keyevent 67; sleep 0.1; input keyevent 67; sleep 0.1; done; dumpsys gfxinfo {P}"))
            g["typing"][0] += n; g["typing"][1] += j; g["blocks"].append(100 * j / n)
            for _ in range(4):
                n, j = shares(sh(f"input keyevent 4; input keyevent 4; sleep 0.8; dumpsys gfxinfo {P} reset >/dev/null; input swipe 540 700 540 1300 120; sleep 1; dumpsys gfxinfo {P}"))
                g["opening"][0] += n; g["opening"][1] += j
            print(f"block {b + 1} {a}: {g['blocks'][-1]:.1f} %", file=sys.stderr, flush=True); continue
        for i, q in enumerate(QUERIES):
            if i % 5 == 0:
                n, j = shares(sh(f"{HOME}; input keyevent 4; sleep 0.5; dumpsys gfxinfo {P} reset >/dev/null; input swipe 540 700 540 1300 120; sleep 1; dumpsys gfxinfo {P}"))
                g["opening"][0] += n; g["opening"][1] += j
            x = sh(f"dumpsys gfxinfo {P} reset >/dev/null; for c in {' '.join(q)}; do input text $c; sleep 0.4; done; dumpsys input; echo ====; dumpsys gfxinfo {P} framestats")
            ms = letters(x); g["ms"] += ms[-len(q):]
            y = sh(f"for c in {' '.join(q)}; do input keyevent 67; sleep 0.15; done; sleep 0.2; dumpsys gfxinfo {P}")
            n, j = shares(y); g["typing"][0] += n; g["typing"][1] += j
        print(f"block {b + 1} {a}: {len(g['ms'])} letters, median {st.median(g['ms']) if g['ms'] else 0:.1f} ms", file=sys.stderr, flush=True)
for a, g in got.items():
    s = lambda k: f"{100 * g[k][1] / max(1, g[k][0]):5.1f} % of {g[k][0]}"
    if what == "frames": print(f"{a:7} missed while typing {s('typing')} (blocks: {' '.join(f'{v:.1f}' for v in sorted(g['blocks']))}; median {st.median(g['blocks']):.1f})   while opening {s('opening')}"); continue
    print(f"{a:7} letter to its rows {st.median(g['ms']):5.1f} ms (n={len(g['ms'])}, middle half {st.quantiles(g['ms'], n=4)[0]:.1f}-{st.quantiles(g['ms'], n=4)[2]:.1f})   missed while typing {s('typing')}   while opening {s('opening')}")
