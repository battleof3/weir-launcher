#!/usr/bin/env python3
"""What the first frame after a process start spends its time on (task 011, the "isn't responding" item), on any build (release too).

    tools/first_frame.py [-s serial] [-n starts] [-b busy loops on the device] [state ...]      (default: "1 default" and "5b Glass")

States are those of start_bench.py; the installed build is measured. Each cold start is traced by the system (atrace: view, gfx, am, wm, dalvik, res
and the scheduler). From the trace come, for the main thread and the render thread, from the process's first instruction to the end of its first
drawn frame: how long the thread ran, was ready but got no processor, and slept (disk, locks, answers of other processes); and the platform's
own sections on it. The launcher's own marks (LauncherPerf) divide the main thread's time into steps. Medians of all starts are printed.
-b starts that many endless loops on the device, to see which part grows when the machine is busy.
"""
import os, re, statistics as st, subprocess, sys, time
import importlib.util
HERE = os.path.dirname(os.path.abspath(__file__))
args = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); starts = 10; busy = 0
while args and args[0] in ("-s", "-n", "-b"):
    if args[0] == "-s": serial = args[1]
    elif args[0] == "-n": starts = int(args[1])
    else: busy = int(args[1])
    args = args[2:]
want = args or ["1 default", "5b Glass"]
sys.argv = ["start_bench.py", "-s", serial, "lib"]; sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location("start_bench", HERE + "/start_bench.py"); B = importlib.util.module_from_spec(spec); spec.loader.exec_module(B)
P, sh = B.P, B.sh
LINE = re.compile(r"^\s*(.+?)-(\d+)\s+(?:\(\s*[\d-]+\)\s+)?\[\d+\]\s+\S+\s+(\d+\.\d+): (\w+): (.*)$")
MARKS = ["appCreate", "appCreated", "activityCreate", "viewsBuilt", "revealPreDraw", "revealDraw"]

def one():
    sh(f"am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 1; logcat -b all -c")
    sh("atrace --async_start -c -b 65536 view gfx am wm dalvik res input sched >/dev/null 2>&1")
    # the launcher's marks are in the log with the wall clock, the trace has the time since the start of the device: both are read once here
    a = sh("cat /proc/uptime; date +%s.%N").split(); off = float(a[2]) - float(a[0])
    # stopped only now: with notification access the system starts the process again by itself, and that belongs into the trace
    sh(f"cmd activity force-stop {P}; cmd activity start-activity -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null; sleep 3")
    pid = sh(f"pidof {P}").strip()
    trace = sh("atrace --async_stop 2>/dev/null", 120); log = sh(f"logcat -d -v epoch --pid {pid} -s LauncherPerf:I")
    return parse(trace, int(pid), {m[2]: float(m[1]) - off for m in re.finditer(r"^\s*(\d+\.\d+).*LauncherPerf\s*: (\w+)\s*$", log, re.M)})

def parse(trace, pid, marks):
    ev = []; names = {}
    for l in trace.splitlines():
        m = LINE.match(l)
        if m: ev.append((m[1], int(m[2]), float(m[3]), m[4], m[5]))
    begin = next((t for n, tid, t, k, r in ev if tid == pid or k == "sched_wakeup_new" and re.search(rf"\bpid={pid}\b", r)), None)
    # threads: where each began to run, waited or slept
    runs, ready = {}, {}
    state = {}
    stack, slices = {}, {}
    render = None
    for n, tid, t, k, r in ev:
        if k == "tracing_mark_write" and r[:2] in ("B|", "E|", "E"):
            if r.startswith("B|"):
                q = r.split("|", 2)
                if int(q[1]) != pid: continue
                stack.setdefault(tid, []).append((q[2], t))
                if q[2].startswith("DrawFrame") and render is None: render = tid
            elif stack.get(tid):
                name, t0 = stack[tid].pop(); slices.setdefault(tid, []).append((name, t0, t, len(stack[tid])))
    if begin is None or render is None: return None
    frame = min((b for n, a, b, d in slices.get(render, []) if n.startswith("DrawFrame")), default=None)
    if frame is None: return None
    out = {"first frame": (frame - begin) * 1000}
    for label, tid in (("main", pid), ("render", render)):
        run = wait = 0.0; since = None; what = None
        for n, _, t, k, r in ev:
            if k == "sched_switch":
                p = int(re.search(r"prev_pid=(\d+)", r)[1]); q = int(re.search(r"next_pid=(\d+)", r)[1]); s = re.search(r"prev_state=(\S+)", r)[1]
                if q == tid: new = "run"
                elif p == tid: new = "ready" if s.startswith("R") else "sleep"
                else: continue
            elif k in ("sched_wakeup", "sched_waking", "sched_wakeup_new") and re.search(rf"\bpid={tid}\b", r):
                if what == "run": continue
                new = "ready"
            else: continue
            t1, t2 = max(since or t, begin), min(t, frame)
            if what and t2 > t1: run += (t2 - t1) * (what == "run"); wait += (t2 - t1) * (what == "ready")
            since, what = t, new
        out[f"{label}: ran"] = run * 1000; out[f"{label}: ready, no processor"] = wait * 1000
        if label == "main": out["main: slept"] = (frame - begin - run - wait) * 1000
        tops = {}
        for n, a, b, d in slices.get(tid, []):
            if a < begin or a > frame: continue
            n = re.sub(r"[\d#@:].*", "", n.split("(")[0]).strip() or n
            if d <= 2: tops[(d, n)] = tops.get((d, n), 0) + (min(b, frame) - a) * 1000
        for (d, n), v in tops.items():
            if v >= 3: out[f"{label} section {'  ' * d}{n}"] = v
    last = begin; prev = "process start"
    for m in MARKS:
        if m in marks: out[f"step {prev} -> {m}"] = (marks[m] - last) * 1000; last = marks[m]; prev = m
    out[f"step {prev} -> first frame drawn"] = (frame - last) * 1000
    return out

def main():
    for name in [n for n in B.ALL if B.ALL[n] and any(n.startswith(w) for w in want)]:
        B.access(name.startswith(("4", "5b Glass"))); B.ALL[name](); B.warm()
        loops = [subprocess.Popen(["adb", "-s", serial, "shell", "while :; do :; done"]) for _ in range(busy)]
        got = [r for r in (one() for _ in range(starts)) if r]
        for l in loops: l.kill()
        if busy: sh("pkill -f 'while :; do :; done'")
        print(f"== {name}: {len(got)} of {starts} starts, {busy} busy loops; ms, median (least to most)")
        keys = []; [keys.append(k) for r in got for k in r if k not in keys]
        for k in keys:
            v = [r.get(k, 0.0) for r in got]
            if st.median(v) >= 1: print(f"  {k:58s} {st.median(v):7.1f}  ({min(v):.1f} to {max(v):.1f})")
        B.media(False); B.previews(False)
main()
