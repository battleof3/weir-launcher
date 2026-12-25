#!/usr/bin/env python3
"""Tries again for the faults earlier rounds saw once or twice (task 011 T8a), on any build, on a rooted emulator.

    tools/fault_tries.py [-s serial] [-n tries] [-o picture-dir] start|look|switch|focus ...

start:  cold starts, recorded: Home without its favorites, an empty frame after Home came, a late change of the icons.
look:   the same on the first start after a change of look (another theme, icon pack or plate each time): placeholders, the old icons.
switch: another theme chosen in the running launcher, Home a second later compared with Home seven seconds later: the previous theme's icons.
focus:  the list left by a swipe and Back at once, and settings opened from the options sheet: a focused window within two seconds each time.
Every frame from the first one with Home on is compared with the last in the favorites' part of the screen; a frame that differs in more
than 1.5 % of it is a hit, and is kept in the picture directory for a person to look at. The load of the machine is printed with the count.
"""
import glob, os, re, shutil, subprocess, sys, time
import importlib.util
from PIL import Image
import numpy as np
HERE = os.path.dirname(os.path.abspath(__file__))
args = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); tries = 30; pics = "/tmp/fault_tries"
while args and args[0] in ("-s", "-n", "-o"):
    if args[0] == "-s": serial = args[1]
    elif args[0] == "-n": tries = int(args[1])
    else: pics = args[1]
    args = args[2:]
sys.argv = ["session.py", "-s", serial, "default"]; sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location("session", HERE + "/session.py"); S = importlib.util.module_from_spec(spec); spec.loader.exec_module(S)
sh, P, B = S.sh, S.P, S.B
os.makedirs(pics, exist_ok=True)
FAVS = (0, 480, 480, 1080)  # of a 540x1200 frame: left of the strip, below the clock, above the dot button
def differs(a, b): return float((np.abs(a - b).max(2) > 48).mean() * 100)
def part(m): return np.asarray(m.convert("RGB").resize((540, 1200)).crop(FAVS)).astype(int)

def recorded(name):
    """A cold start as a recording: the biggest difference of a frame with Home on from the last one, in percent."""
    d = f"{pics}/{name}.d"; shutil.rmtree(d, ignore_errors=True); os.makedirs(d); far = "/data/local/tmp/ft.mp4"
    sh(f"am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 1; cmd activity force-stop {P}; (screenrecord --time-limit 5 --size 540x1200 --bit-rate 12000000 {far} &) ; sleep 0.8; {S.HOMECMD}; sleep 3; while pidof screenrecord >/dev/null; do sleep 0.2; done")
    subprocess.run(["adb", "-s", serial, "pull", far, d + "/r.mp4"], capture_output=True)
    subprocess.run(["ffmpeg", "-v", "error", "-i", d + "/r.mp4", "-fps_mode", "passthrough", "-frame_pts", "1", d + "/%06d.png"], capture_output=True)
    fs = sorted(glob.glob(d + "/*.png"))
    if len(fs) < 3: shutil.rmtree(d); return None
    ps = [part(Image.open(f)) for f in fs]; end = ps[-1]; diff = [differs(p, end) for p in ps]
    # The system's own way from settings to Home comes first (its page, a cross-fade); Home is on from the first frame that shows the end's
    # favorites at all: nearly equal, or, if a fault is there, from the first frame that is no longer settings or a fade of it.
    first = next((i for i, x in enumerate(diff) if x < 1.5), len(ps) - 1)
    worst = max(diff[first:]); late = diff[first - 1] if first else 0
    moving = [i for i in range(1, first) if differs(ps[i], ps[i - 1]) > 0.3]
    held = first > 1 and len(moving) > 1 and 1.5 <= late < 25  # a picture close to the end but not equal, just before it
    if worst < 1.5 and not held and end.std() > 6: shutil.rmtree(d); return 0.0
    ks = [i for i in range(len(ps)) if i == 0 or differs(ps[i], ps[i - 1]) > 0.3][-9:]
    w = Image.new("RGB", (306 * len(ks), 667), "red")
    for n, i in enumerate(ks): w.paste(Image.open(fs[i]).convert("RGB").resize((300, 667)), (306 * n, 0))
    w.save(f"{pics}/{name}.png"); shutil.rmtree(d)
    return max(worst, late if held else 0) or 100.0

def screen(): 
    import io
    return Image.open(io.BytesIO(subprocess.run(["adb", "-s", serial, "exec-out", "screencap", "-p"], capture_output=True).stdout)).convert("RGB")
LOOKS = [("theme=default", "light_dark=default=dark"), ("theme=paper", "light_dark=paper=light", *B.LP), ("theme=hive", "light_dark=hive=dark", *B.LP), ("theme=skeuomorphic", "light_dark=skeuomorphic=light"),
         ("theme=clear_glass", "light_dark=clear_glass=dark", *B.LP), ("theme=cat_cafe", "light_dark=cat_cafe=light", *B.LP)]
def setup(): sh(f"settings put system screen_off_timeout 1800000; svc power stayon true; input keyevent WAKEUP; wm dismiss-keyguard; cmd role add-role-holder android.app.role.HOME {P}"); B.access(False); B.wallpaper("busy")
def start(i):
    if i == 0: B.state("fav=9", "top_content=clock", *LOOKS[1]); B.warm(2)
    return recorded(f"start-{i:02d}")
def look(i): B.state("fav=9", "top_content=clock", *LOOKS[i % len(LOOKS)]); return recorded(f"look-{i:02d}")
NAMES = ["Paper", "Hive", "Default", "Cat café", "Glass", "Skeuomorphic"]
def switch(i):
    if i == 0: B.state("fav=9", "top_content=clock", *LOOKS[1]); B.warm(1)
    S.settings("Appearance"); S.press("Theme"); S.press(NAMES[(i + 1) % len(NAMES)], w=0.2); sh(S.HOMECMD); time.sleep(1.2); a = screen(); time.sleep(6); b = screen()
    d = differs(part(a), part(b))
    if d >= 1.5:
        w = Image.new("RGB", (1090, 1200)); w.paste(a.resize((540, 1200)), (0, 0)); w.paste(b.resize((540, 1200)), (550, 0)); w.save(f"{pics}/switch-{i:02d}.png")
    return d
def focused():
    t = time.time()
    while time.time() - t < 2:
        if "mCurrentFocus=null" not in S.front(): return True
    return False
def focus(i):
    if i == 0: B.state("fav=9", "top_content=clock"); B.warm(1)
    S.home(); sh(f"input tap {S.STRIP} 1000; sleep 0.4; input swipe 540 700 540 1500 90; input keyevent BACK"); a = focused()
    sh(f"am start -n {P}/.SettingsActivity >/dev/null 2>&1"); b = focused(); sh("input keyevent BACK; input keyevent HOME"); c = focused()
    return 0.0 if a and b and c else 100.0

setup(); S.seen_pid[0] = None
for what in args or ["start", "look", "switch", "focus"]:
    hits = []; ran = 0; load = []
    for i in range(tries):
        r = globals()[what](i)
        if r is None: r = globals()[what](i)
        if r is None: continue
        ran += 1; load.append(os.getloadavg()[0]); S.now[0] = f"{what} {i}"; S.seen_pid[0] = None; S.check()
        if r >= 1.5: hits.append((i, round(r, 1)))
    print(f"{what}: {ran} tries, {len(hits)} to look at {hits}, load {min(load, default=0):.0f} to {max(load, default=0):.0f}, crashes and other faults {len(S.found)}", flush=True)
