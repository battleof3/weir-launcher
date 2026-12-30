#!/usr/bin/env python3
"""Task 025 J on release builds, builds interleaved: opening the settings and each page, the mode switch, search letter by letter.

    tools/settings_bench.py [-s serial] [-n rounds] old.apk new.apk

Everything in use and many sample apps (tools/start_bench.py's "everything"). Times: from the touch or key event, as the system's input queue dates it, to the end of
the third frame begun after it, which surely holds what the touch changed (the first may show the pressed row only); opening the settings by the system's own time for a cold screen of a running launcher (am start -W). Needs a rooted emulator with nothing
else running, and builds signed with the same key.
"""
import os, re, runpy, statistics as st, subprocess, sys, time
args = sys.argv[1:]; serial = "emulator-5554"; rounds = 2
while args and args[0] in ("-s", "-n"):
    k, v, args = args[0], args[1], args[2:]
    if k == "-s": serial = v
    else: rounds = int(v)
HERE = os.path.dirname(os.path.abspath(__file__))
# speed_bench's helpers without its run: no setups are given.
sys.argv = ["speed_bench.py", "-s", serial, args[0], args[1], "none"]; sys.path.insert(0, HERE); sys.dont_write_bytecode = True
src = open(HERE + "/speed_bench.py").read().split("\nres = {}")[0]
G = {"__file__": HERE + "/speed_bench.py", "__name__": "lib"}; exec(compile(src, "speed_bench", "exec"), G)
sh, nodes, P = G["sh"], G["nodes"], G["P"]
def react(cmd, act, wait):
    """ms from the last UP of [cmd] to the end of the third frame begun after it (fewer were drawn: of the last one)."""
    log = sh(f"dumpsys gfxinfo {P} reset >/dev/null; {cmd}; sleep {wait}; dumpsys input | grep -E 'action=({act}|1)[,)]' ; echo ====; dumpsys gfxinfo {P} framestats")
    ev, _, fr = log.partition("====")
    t = [int(m) for m in re.findall(r"eventTime=(\d+)", ev)]
    if not t: return None
    ends = []
    for block in re.findall(r"---PROFILEDATA---\s*\n(.*?)---PROFILEDATA---", fr, re.S):
        rows = [r.split(",") for r in block.strip().splitlines()]
        if not rows or "IntendedVsync" not in rows[0]: continue
        iv, done = rows[0].index("IntendedVsync"), rows[0].index("FrameCompleted")
        ends += [int(r[done]) for r in rows[1:] if len(r) >= len(rows[0]) - 1 and int(r[iv]) > max(t)]
    ends.sort()
    return (ends[:3][-1] - max(t)) / 1e6 if ends else None
got = {"old": {}, "new": {}}
def add(w, name, v):
    if v is not None: got[w].setdefault(name, []).append(v)
def open_settings(): sh(f"am start -n {P}/.SettingsActivity >/dev/null 2>&1; sleep 0.8")
def spots(): return {t: ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2) for t, b in nodes() if t}
for r in range(rounds):
    for w in ("old", "new") if r % 2 == 0 else ("new", "old"):
        x = subprocess.run(["adb", "-s", serial, "install", "-r", "-d", "-g", args[0 if w == "old" else 1]], capture_output=True, text=True)
        if "Success" not in x.stdout: sys.exit(x.stdout + x.stderr)
        G["put"]("everything"); G["B"].quiet()
        for _ in range(4):
            sh(G["HOME"] + "; sleep 1"); add(w, "settings open", int(re.search(r"TotalTime: (\d+)", sh(f"am start -W -n {P}/.SettingsActivity"))[1])); sh("sleep 0.6; input keyevent BACK; sleep 0.5")
        open_settings(); s = spots()
        for page in ("Appearance", "Icons", "Clock and weather", "Clock, weather and agenda", "Home", "App list and letters", "App list and letter strip", "Dot button", "Search", "Notifications", "About"):
            if page not in s: continue
            for _ in range(2):
                add(w, "page " + page, react(f"input tap {s[page][0]} {s[page][1]}", "UP", 0.6)); sh("input keyevent BACK; sleep 0.5")
        if "Advanced" in s:
            for m in ("Simple", "Advanced") * 3: add(w, "mode", react(f"input tap {s[m][0]} {s[m][1]}", "UP", 0.5))
        f = s.get("Search settings")
        sh(f"input tap {f[0]} {f[1]}; sleep 1")
        for i, c in enumerate("letter"): add(w, "search, first letter" if i == 0 else "search, next letters", react(f"input text {c}", "UP", 0.4))
        sh("input keyevent BACK; input keyevent BACK; input keyevent BACK")
        G["B"].previews(False); G["B"].media(False)
for name in dict.fromkeys(list(got["old"]) + list(got["new"])):
    print(f"{name:32}" + "   ".join(f"{w} {st.median(got[w][name]):5.0f} ms ({min(got[w][name]):.0f}-{max(got[w][name]):.0f}, n={len(got[w][name])})" for w in ("old", "new") if name in got[w]))
