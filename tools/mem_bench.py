#!/usr/bin/env python3
"""Memory (total PSS) 15 s after Home appears, two builds interleaved (task 011 A3).

    tools/mem_bench.py [-s serial] [-n blocks] [-o out.json] old.apk new.apk [state-prefix ...]     (default: states 1 and 4)

Both APKs must be release builds signed with the same key. A block: one build is installed and put into the state, started twice (the
first samples after an install and after a change of look are left out), then sampled twice. Blocks alternate between the builds.
States are those of start_bench.py. The process is started by asking for Home, after the launcher was stopped.
"""
import json, os, re, statistics as st, subprocess, sys, time
import importlib.util
HERE = os.path.dirname(os.path.abspath(__file__))
args = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); blocks = 3; out = None
while args and args[0] in ("-s", "-n", "-o"):
    k, v, args = args[0], args[1], args[2:]
    if k == "-s": serial = v
    elif k == "-n": blocks = int(v)
    else: out = v
old, new, want = args[0], args[1], args[2:] or ["1", "4"]
sys.argv = ["start_bench.py", "-s", serial, "lib"]; sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location("start_bench", HERE + "/start_bench.py"); B = importlib.util.module_from_spec(spec); spec.loader.exec_module(B)
P = B.P
def start(): B.sh(f"am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 0.8; cmd activity force-stop {P}; cmd activity start-activity -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null")
def pss():
    m = re.search(r"TOTAL PSS:\s*(\d+)", B.sh(f"dumpsys meminfo {P}")); return int(m[1]) / 1024 if m else None
res = {}
for name in [n for n in B.ALL if B.ALL[n] and any(n.startswith(w) for w in want)]:
    got = {"old": [], "new": []}
    for b in range(blocks):
        for which, apk in (("old", old), ("new", new)) if b % 2 == 0 else (("new", new), ("old", old)):
            r = subprocess.run(["adb", "-s", serial, "install", "-r", "-d", "-g", apk], capture_output=True, text=True)
            if "Success" not in r.stdout: sys.exit(r.stdout + r.stderr)
            B.access(name.startswith(("4", "5b Glass"))); B.ALL[name]()
            for i in range(4):
                start(); time.sleep(6 if i < 2 else 15)
                if i >= 2: got[which].append(pss())
            if name.startswith(("4", "5b Glass")): B.media(False); B.previews(False)
    m = {w: st.median(v) for w, v in got.items()}
    print(f"{name:32} old {m['old']:6.1f} MB ({min(got['old']):.1f}-{max(got['old']):.1f})  new {m['new']:6.1f} MB ({min(got['new']):.1f}-{max(got['new']):.1f})  {100 * (m['new'] / m['old'] - 1):+5.1f} %  n={len(got['old'])} each, load {os.getloadavg()[0]:.1f}", flush=True)
    res[name] = got
    if out: json.dump(res, open(out, "w"))
