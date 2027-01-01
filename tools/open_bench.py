#!/usr/bin/env python3
"""Task 031 E, T7: the swipe that opens search, on release builds, two builds interleaved: how soon search can be used, and missed frames.

    tools/open_bench.py [-s serial] [-w times|frames] [-b blocks] [-n openings per block] [-o out.json] [-l] [-a arm,arm] [-d up|down] old.apk new.apk [setup ...]

Setups: default, everything. The old build has the field at the bottom; the new one is measured with the field at the top and at the bottom.
Touches and a letter come from tools/inject/Swipe.java with their own times. The clock starts when the swipe is decided: in the old build at the first
event 16 dp from the start (its rule: that far and faster than 50 dp/s, or 1/8 of the screen; these swipes are always faster), in the new one when the finger lifts. Each number: the first frame begun after that and done
(dumpsys gfxinfo framestats), the letter (sent 20 ms after the decision) handled, and the test keyboard's window shown; the platform's animation
to its full height takes the same time in both builds and is not in the number. The same from the finger's first touch.
Frames: the platform's share that missed the deadline in the opening and, in the old build, at a list's springy end; in the new one also in the pull and the spring.
-l: the old build decides at the lift too (bd8a13a and later): its clock starts there, and its field is at the top. -a: only these of the arms old, top
and bottom. -d: only swipes in this direction.
Needs the notifier module (its keyboard is selected and stays so), a rooted emulator, and builds signed with the same key.
"""
import importlib.util, json, os, re, statistics as st, subprocess, sys, tempfile, time
HERE = os.path.dirname(os.path.abspath(__file__))
args = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); what = "times"; blocks = 3; count = 10; out = None; lifts = False; only = None; ways = ("up", "down")
while args and args[0] in ("-s", "-w", "-b", "-n", "-o", "-l", "-a", "-d"):
    if args[0] == "-l": lifts, args = True, args[1:]; continue
    k, v, args = args[0], args[1], args[2:]
    if k == "-s": serial = v
    elif k == "-w": what = v
    elif k == "-b": blocks = int(v)
    elif k == "-n": count = int(v)
    elif k == "-a": only = v.split(",")
    elif k == "-d": ways = (v,)
    else: out = v
old, new, setups = args[0], args[1], args[2:] or ["default", "everything"]
sys.argv = ["start_bench.py", "-s", serial]; sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location("start_bench", HERE + "/start_bench.py"); B = importlib.util.module_from_spec(spec); spec.loader.exec_module(B)
P, sh = B.P, B.sh
HOME = "cmd activity start-activity -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null"
JAR = "/data/local/tmp/swipe.jar"; SWIPE = f"CLASSPATH={JAR} app_process /system/bin Swipe"
KBD = "am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver --es cmd kbd"

def build():
    sdk = os.environ.get("ANDROID_HOME", "/opt/android-sdk")
    jar = max((os.path.join(sdk, "platforms", p, "android.jar") for p in os.listdir(sdk + "/platforms")), key=str)
    d8 = os.path.join(sdk, "build-tools", max(os.listdir(sdk + "/build-tools")), "d8")
    with tempfile.TemporaryDirectory() as d:
        subprocess.run(["javac", "-nowarn", "--release", "11", "-cp", jar, "-d", d, HERE + "/inject/Swipe.java"], check=True, capture_output=True)
        subprocess.run([d8, "--min-api", "26", "--lib", jar, "--output", d + "/swipe.jar"] + [os.path.join(d, f) for f in os.listdir(d) if f.endswith(".class")], check=True, capture_output=True)
        subprocess.run(["adb", "-s", serial, "push", d + "/swipe.jar", JAR], check=True, capture_output=True)

def frames(x):
    done = []
    for block in re.findall(r"---PROFILEDATA---\s*\n(.*?)---PROFILEDATA---", x, re.S):
        rows = [r.split(",") for r in block.strip().splitlines()]
        if not rows or "IntendedVsync" not in rows[0]: continue
        h = rows[0]; iv, fc = h.index("IntendedVsync"), h.index("FrameCompleted")
        done += [(int(r[iv]) / 1e6, int(r[fc]) / 1e6) for r in rows[1:] if len(r) >= len(h) - 1]
    return sorted(done)
def shares(x):
    n = re.search(r"Total frames rendered: (\d+)", x); j = re.search(r"Janky frames: (\d+)", x)
    return (int(n[1]), int(j[1])) if n and j else (0, 0)

W, H, SLOP = 0, 0, 40
def path(way, ms, far=None):
    a, b = (.62, .37) if way == "up" else (.37, .62)
    return f"{far or H / 8:.0f} {W // 2} {H * a:.0f} {ms},{H * b:.0f}"
CLOSE = "input keyevent 4; sleep 0.25; input keyevent 4; sleep 0.45; "  # the keyboard, then search; on Home the last one does nothing
def early(arm): return arm == "old" and not lifts
def opening(arm, way, ms, first):
    before = f"am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 0.5; am force-stop {P}; {HOME}; sleep 2.6; " if first else ""
    x = sh(f"{before}logcat -c; dumpsys gfxinfo {P} reset >/dev/null; {SWIPE} {path(way, ms, SLOP)} letter={'far' if early(arm) else 'up'}; sleep 0.9; logcat -d -s TestKeyboard:I; dumpsys gfxinfo {P} framestats; {CLOSE}")
    t = {k: int(v) for k, v in re.findall(r"^(down|far|up|sent|typed) (-?\d+)", x, re.M)}
    shown = re.search(r"shown at (\d+)", x)
    if len(t) < 5 or t["typed"] < 0 or not shown or not t["far"]: return None
    zero = t["far"] if early(arm) else t["up"]
    f = [d for v, d in frames(x) if v > zero and d > v]
    if not f or min(f) - zero > 1500: return None
    return {"frame": min(f) - zero, "letter": t["typed"] - zero, "keyboard": int(shown[1]) - zero, "frame, touch": min(f) - t["down"], "letter, touch": t["typed"] - t["down"], "keyboard, touch": int(shown[1]) - t["down"]}

def put(setup, arm, way):
    B.access(True)
    more = [f"swipe_down_v2={'search' if way == 'down' else 'notifications'}"] + ([] if early(arm) else [f"results_from_bottom={'true' if arm == 'bottom' else 'false'}"])
    if setup == "everything": B.wallpaper("clear_glass:beam-dark"); B.state("everything", "fav=9", *B.hours(True), *B.PLACE, *more); B.media(True); B.previews(True)
    else: B.wallpaper("busy"); B.state("fav=9", "top_content=clock", *more)
    B.warm(1)
    sh(CLOSE)

def install(apk):
    r = subprocess.run(["adb", "-s", serial, "install", "-r", "-d", "-g", apk], capture_output=True, text=True)
    if "Success" not in r.stdout: sys.exit(r.stdout + r.stderr)

ARMS = {k: v for k, v in {"old": old, "top": new, "bottom": new}.items() if not only or k in only}
def order(b): n = list(ARMS); return n[b % len(n):] + n[:b % len(n)]

def times(setup, got):
    for b in range(blocks):
        for arm in order(b):
            install(ARMS[arm])
            for way in ways:
                put(setup, arm, way)
                for i in range(count):
                    for ms in (80, 300):
                        for first in (True, False):
                            for _ in range(3):
                                B.quiet(); r = opening(arm, way, ms, first)
                                if r: break
                                sh(CLOSE)
                            else: print(f"   {arm} {way} {ms} {'first' if first else 'later'}: no valid opening", file=sys.stderr, flush=True); continue
                            g = got.setdefault(f"{setup}, {way}, {ms} ms, {'first' if first else 'later'}", {}).setdefault(arm, {})
                            for k, v in r.items(): g.setdefault(k, []).append(v)
                print(f"   {setup} block {b + 1} {arm} {way} done (load {os.getloadavg()[0]:.1f})", file=sys.stderr, flush=True)
            B.previews(False); B.media(False)
        if out: json.dump(got, open(out, "w"))

def motions(setup, got):
    reset = f"dumpsys gfxinfo {P} reset >/dev/null; "
    end = f"dumpsys gfxinfo {P}"
    for b in range(blocks):
        for arm in order(b):
            install(ARMS[arm])
            for way in ways:
                put(setup, arm, way)
                a, z = (.62, .37) if way == "up" else (.37, .62); L = f"{H / 8:.0f} {W // 2} {H * a:.0f}"
                todo = {"opening": f"{reset}{SWIPE} {path(way, 80)}; sleep 0.8; {end}; {CLOSE}"}
                if not early(arm):
                    todo["pull"] = f"({SWIPE} {L} 900,{H * z:.0f} 1500,{H * z:.0f} 1900,{H * a:.0f}) & sleep 0.45; {reset}sleep 0.75; {end}; wait; sleep 0.5"
                    todo["spring"] = f"{SWIPE} {L} 300,{H * z:.0f} 420,{H * (.7 * a + .3 * z):.0f}; {reset}sleep 0.6; {end}"
                else:
                    todo["list end"] = f"input tap {W - 40} {int(H * .81)}; sleep 0.7; for i in 1 2 3; do input swipe {W // 2} {int(H * .8)} {W // 2} {int(H * .15)} 200; sleep 0.4; done; sleep 0.8; {reset}{SWIPE} 9999 {W // 2} {H * .7:.0f} 400,{H * .4:.0f}; sleep 0.7; {end}; {HOME}; sleep 0.6"
                for name, c in todo.items():
                    for _ in range(count):
                        B.quiet(); n, j = shares(sh(c)); g = got.setdefault(f"{setup}: {name}", {}).setdefault(arm, [0, 0]); g[0] += n; g[1] += j
            print(f"   {setup} block {b + 1} {arm} done (load {os.getloadavg()[0]:.1f})", file=sys.stderr, flush=True)
            B.previews(False); B.media(False)
        if out: json.dump(got, open(out, "w"))

build()
W, H = [int(v) for v in re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1]]
install(old) # the Home role needs the launcher to be there
SLOP = int(re.findall(r"density: (\d+)", sh("wm density"))[-1]) / 160 * 16 - 1
sh(f"settings put system screen_off_timeout 1800000; svc power stayon true; cmd role add-role-holder android.app.role.HOME {P}; settings put secure show_ime_with_hard_keyboard 1; ime enable dev.cleanroom.notifier/.TestKeyboard; ime set dev.cleanroom.notifier/.TestKeyboard; {KBD} --ez reset true")
got = {}
for setup in setups: (times if what == "times" else motions)(setup, got)
if what == "times":
    for case, arms in got.items():
        print(case)
        for k in ("frame", "letter", "keyboard", "frame, touch", "letter, touch", "keyboard, touch"):
            base = arms.get("old") or next(iter(arms.values())); o = st.median(base[k]); s = f"  {k:16} before {o:6.0f} ms (n={len(base[k])})"
            for a in [a for a in arms if a != "old"]: m = st.median(arms[a][k]); s += f"   {a} {m:6.0f} ms {100 * (m / o - 1):+6.1f} % (n={len(arms[a][k])})"
            print(s)
else:
    for case, arms in got.items(): print(f"{case:28}" + "   ".join(f"{a} {100 * v[1] / max(1, v[0]):5.1f} % of {v[0]}" for a, v in arms.items()))
