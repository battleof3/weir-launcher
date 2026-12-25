#!/usr/bin/env python3
"""Task 011 B2: every surface open while the process is killed in the background, and while the system changes under it.

    tools/kill_check.py [-s serial] [-o picture-dir] kill|change|busy [surface ...]

kill: opens the surface, puts another app in front, kills the process, comes back with Home (settings screens: from the recent apps as
well) and looks for a crash, a new process and a focused window. change: font size, display size, language of the app, light and dark by
the system and by the tile, each with the surface open. busy: with everything on, the wallpaper, battery saver and animations change on
Home, in the app list, during a scrub and while the companion is dragged. A picture of every end state goes to the directory: whether the
surface is right is for a person to see (tools print crashes only). Needs what tools/session.py needs; leaves the state it set.
"""
import os, re, subprocess, sys, threading, time
import importlib.util
HERE = os.path.dirname(os.path.abspath(__file__))
args = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); pics = "/tmp/kill_check"
while args and args[0] in ("-s", "-o"):
    if args[0] == "-s": serial = args[1]
    else: pics = args[1]
    args = args[2:]
mode, only = args[0], args[1:]
sys.argv = ["session.py", "-s", serial, "everything"]; sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location("session", HERE + "/session.py"); S = importlib.util.module_from_spec(spec); spec.loader.exec_module(S)
sh, P, B = S.sh, S.P, S.B
os.makedirs(pics, exist_ok=True); bad = 0
def shot(name): open(f"{pics}/{name.replace(' ', '_')}.png", "wb").write(subprocess.run(["adb", "-s", serial, "exec-out", "screencap", "-p"], capture_output=True).stdout)
def pid(): return sh(f"pidof {P}").strip()
def look(name, killed=None):
    global bad
    n = len(S.found); S.now[0] = name; S.seen_pid[0] = None; S.check(); shot(name)
    ok = len(S.found) == n and (killed is None or (pid() and pid() != killed))
    bad += not ok; print(f"{name:44} {'ok' if ok else 'FAIL'}  in front: {(re.search(r'[a-z.]+/[A-Za-z.]+', S.front()) or [''])[0]}", flush=True)

def lst(): S.home(); S.tap(S.STRIP, 1200, 1.0)
def srch(): S.home(); S.swipe(540, 700, 540, 1300, 120, 1.0); sh("input text ma"); time.sleep(1.0)
def pan():
    S.home(); rows = [b for t, _, b in S.nodes() if "Preview" in t or "Some_text" in t]; y = S.mid(rows[0])[1] if rows else 1700
    S.swipe(200, y, 800, y, 120, 1.0)
def sheet(): S.home(); S.swipe(400, 1800, 400, 1800, 900, 0.8)
def agenda(): S.home(); S.swipe(S.DOT[0], S.DOT[1], S.DOT[0] - 500, S.DOT[1], 120, 1.0)
def picker(): S.home(); S.tap(*S.DOT, 1.0)
def sett(): S.settings("Appearance"); S.press("Theme"); time.sleep(0.5)
def icons(): S.settings("Appearance"); S.press("Icons"); time.sleep(1.0)
def chooser(): sheet(); S.press("Change icon", 1); time.sleep(1.5)
def wall(): S.settings("Appearance"); S.press("Matching wallpaper"); time.sleep(1.5)
SURF = {"home": S.home, "app list": lst, "search": srch, "panel": pan, "options sheet": sheet, "agenda sheet": agenda, "dot button menu": picker, "settings section": sett, "Icons screen": icons, "icon chooser": chooser, "wallpaper screen": wall}
if only and mode != "busy": SURF = {k: v for k, v in SURF.items() if any(k.startswith(o) for o in only)}

sh(f"settings put system screen_off_timeout 1800000; svc power stayon true; input keyevent WAKEUP; wm dismiss-keyguard; cmd role add-role-holder android.app.role.HOME {P}")
B.access(True); B.everything(); B.state("keep=1", "dot.swipe_left=open_agenda", "dot.swipe_up=flip_light_dark"); S.home(); time.sleep(4); sh(f"cmd statusbar add-tile {P}/.tile.FlipTileService; logcat -b events -c")

if mode == "kill":
    for n, f in SURF.items():
        time.sleep(4); f(); shot(f"{n} 0 open"); sh("am start -n com.android.settings/.Settings >/dev/null 2>&1"); time.sleep(1.2)
        p = pid(); sh(f"kill -9 {p}"); time.sleep(0.6); sh(S.HOMECMD); time.sleep(2.5); look(f"{n} 1 home after", p)
        if n in ("settings section", "Icons screen", "wallpaper screen"):
            f(); sh("am start -n com.android.settings/.Settings >/dev/null 2>&1"); time.sleep(1.2); p = pid(); sh(f"kill -9 {p}"); time.sleep(0.6)
            t = re.search(r"taskId=(\d+)[^\n]*\n?(?:(?!taskId=).)*?" + re.escape(P) + r"/\S*(?:Settings|Icons|Wallpaper)Activity", sh("am stack list"), re.S)
            sh("input keyevent 187; sleep 1.5; input swipe 100 1100 800 1100 400; sleep 1.2; input tap 540 1000"); time.sleep(2.5); look(f"{n} 2 from recents", p)
elif mode == "change":
    def tile(): sh(f"cmd statusbar click-tile {P}/.tile.FlipTileService"); time.sleep(1.2)
    CH = {"font": ("settings put system font_scale 1.3", "settings put system font_scale 1.0"), "display": ("wm density 480", "wm density reset"),
          "language": (f"cmd locale set-app-locales {P} --user 0 --locales he", f"cmd locale set-app-locales {P} --user 0 --locales ''"), "system dark": ("cmd uimode night yes", "cmd uimode night no"), "tile": (None, None)}
    for c, (a, b) in CH.items():
        B.state("keep=1", "light_dark=clear_glass=" + ("system" if c == "system dark" else "light")); S.home(); time.sleep(2)
        for n, f in SURF.items():
            f(); sh(a) if a else tile(); time.sleep(2.2); look(f"{n} {c}"); sh(b) if b else tile(); time.sleep(1.5); S.now[0] = f"{n} {c} back"; S.check()
else:
    things = {"wallpaper": lambda: (B.wall.__setitem__(0, None), B.wallpaper("white"), B.wall.__setitem__(0, None), B.wallpaper("busy")), "battery saver": lambda: sh("cmd power set-mode 1; sleep 1; cmd power set-mode 0"),
              "animations": lambda: sh("settings put global animator_duration_scale 0; sleep 1; settings put global animator_duration_scale 1")}
    B.state("keep=1", "strip_companion=cat"); S.home(); time.sleep(3)
    where = {k: v for k, v in {"home": S.home, "app list": lst, "scrub": S.home, "companion drag": S.home}.items() if not only or any(k.startswith(o) for o in only)}
    for t, go in things.items():
        for n, f in where.items():
            f(); time.sleep(0.8); w = None
            if n == "scrub": w = threading.Thread(target=lambda: sh(f"input swipe {S.STRIP} 1000 {S.STRIP} 1900 5000"))
            if n == "companion drag": sh(f"am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 0.8; am force-stop {P}; {S.HOMECMD}"); time.sleep(6); w = threading.Thread(target=lambda: sh("input swipe 1010 975 400 1300 5000"))
            if w: w.start(); time.sleep(1.0)
            go()
            if w: w.join()
            time.sleep(1.0); look(f"{n} {t}"); S.key(4)
print(f"{bad} failed; {len(S.found)} faults"); sys.exit(bool(bad))
