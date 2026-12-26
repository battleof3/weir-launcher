#!/usr/bin/env python3
"""What the launcher does while nothing happens (task 011 A3; T6, T6a), on any build, on a rooted emulator with nothing else running.

    tools/idle.py [-s serial] [-m minutes] default|everything on|off [apk]

Puts the launcher into the state, goes Home, leaves it alone for two minutes (longer with everything on: the companion's last acts), then
watches it for the minutes given (5): frames drawn, processor time per thread, wake locks and alarms, sensors in use, and the packets of
its uid. With "off" the screen is off meanwhile. Nothing plays and no notification is posted; the phone lies still.
"""
import os, re, subprocess, sys, time
import importlib.util
HERE = os.path.dirname(os.path.abspath(__file__))
args = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); minutes = 5.0
while args and args[0] in ("-s", "-m"):
    if args[0] == "-s": serial = args[1]
    else: minutes = float(args[1])
    args = args[2:]
setup, screen = args[0], args[1]
sys.argv = ["start_bench.py", "-s", serial]; sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location("start_bench", HERE + "/start_bench.py"); B = importlib.util.module_from_spec(spec); spec.loader.exec_module(B)
P, sh = B.P, B.sh
if len(args) > 2: subprocess.run(["adb", "-s", serial, "install", "-r", "-d", "-g", args[2]], capture_output=True)
sh("settings put system screen_off_timeout 1800000; svc power stayon true; input keyevent WAKEUP; wm dismiss-keyguard")
B.access(setup == "everything")
B.everything() if setup == "everything" else (B.wallpaper("busy"), B.state())
B.media(False); B.previews(False); B.warm(1)
sh("input motionevent DOWN 540 500; input motionevent CANCEL 540 500")
if screen == "off": sh("svc power stayon false; input keyevent SLEEP")
time.sleep(150 if setup == "everything" else 60)
pid = sh(f"pidof {P}").strip(); uid = sh(f"stat -c %u /data/data/{P}").strip()
def threads(): return {m[1]: (m[2], int(m[3]) + int(m[4])) for m in re.finditer(r"^(\d+) \((.*?)\) \S(?: \S+){10} (\d+) (\d+)", sh(f"cat /proc/{pid}/task/*/stat"), re.M)}
def frames(): m = re.search(r"Total frames rendered: (\d+)", sh(f"dumpsys gfxinfo {P}")); return int(m[1]) if m else 0
def packets(): return [l.strip() for l in sh("dumpsys netstats detail | sed -n '/UID stats/,/UID tag/p'").splitlines() if f"uid={uid} " in l]
frames(); a = threads(); f0 = frames(); sh("logcat -c"); t = time.time(); time.sleep(minutes * 60); b = threads(); f1 = frames(); n = time.time() - t
hz = int(sh("getconf CLK_TCK") or 100)
used = sorted(((v[1] - a.get(k, ("", 0))[1]) * 1000 // hz, v[0]) for k, v in b.items())
total = sum(u for u, _ in used)
print(f"{setup}, screen {screen}, {n / 60:.1f} min: {f1 - f0} frames, {total} ms of processor time: " + ", ".join(f"{n} {u} ms" for u, n in reversed(used) if u))
told = [l.strip() for l in sh("dumpsys sensorservice").splitlines() if P in l]
now_ = [l for l in told if not re.match(r"\d\d:\d\d:\d\d [+-]", l)]; last = next((l[:10] for l in told if re.match(r"\d\d:\d\d:\d\d [+-]", l)), "never")  # newest first
print(f"  sensors: {' | '.join(now_) or 'none of the launcher'}; last one registered (+) or let go (-): {last}; now {sh('date +%H:%M:%S').strip()}")
print("  wake locks: " + (" | ".join(l.strip()[:100] for l in sh("dumpsys power | grep -E 'WAKE_LOCK'").splitlines() if P in l or f"uid={uid}" in l) or "none"))
print("  alarms: " + str(sum(P in l for l in sh("dumpsys alarm | grep -E 'RTC|ELAPSED'").splitlines())))
print("  its log: " + (" | ".join(sorted({l[33:130].strip() for l in sh(f"logcat -d --pid {pid}").splitlines() if not l.startswith('---')}))[:900] or "nothing"))
if screen == "off": sh("input keyevent WAKEUP; wm dismiss-keyguard; svc power stayon true")
