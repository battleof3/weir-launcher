#!/usr/bin/env python3
"""Plates and contrast in every theme and variant, with each parallax switch on and off (017 T4, T24).

    tools/parallax_matrix.py [-s serial] [-o folder] [part/parts] [theme-variant ...]      (debug build, rooted emulator)

For each look, with its first matching wallpaper: Home with clock, date and agenda, with the switches off, scrolling alone, tilt alone and
both (screenshots), then the app list with both. With a switch on the contrast helper reads the drawn picture: at rest with one switch,
in all 13 states of 017 T24 with both, on Home and in the list. Prints every reading below its target.
"""
import os, re, subprocess, sys, time, io
from PIL import Image, ImageChops
a = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); out = "/tmp/matrix"; part, parts = 0, 1
while a and (a[0] in ("-s", "-o") or re.fullmatch(r"\d+/\d+", a[0])):
    if a[0] == "-s": serial = a[1]; a = a[2:]
    elif a[0] == "-o": out = a[1]; a = a[2:]
    else: part, parts = map(int, a[0].split("/")); part -= 1; a = a[1:]
os.makedirs(out, exist_ok=True)
HERE = os.path.dirname(os.path.abspath(__file__)); P = "dev.cleanroom.launcher"
LOOKS = ["daylight-light", "night-dark"] + [f"{t}-{v}" for t in ("pure_black", "wallpaper_tint", "paper", "glass", "clear_glass", "aero", "skeuomorphic", "hive", "cat_cafe") for v in ("dark", "light")] + ["default-dark", "default-light"]
def sh(c): return subprocess.run(["adb", "-s", serial, "shell", c], capture_output=True, text=True).stdout
def par(x, until, t=15):
    sh("logcat -c"); sh(f"am broadcast -n {P}/.motion.ParallaxDebugReceiver -a {P}.DEBUG_PARALLAX {x} >/dev/null")
    for _ in range(int(t / 0.15)):
        l = re.findall(r"WeirParallax: (.*)", sh("logcat -d -s WeirParallax:I"))
        if any(until in s for s in l): return l
        time.sleep(0.15)
    return l
def shot(name):
    b = subprocess.run(["adb", "-s", serial, "exec-out", "screencap", "-p"], capture_output=True).stdout
    open(f"{out}/{name}.png", "wb").write(b); return Image.open(io.BytesIO(b)).convert("RGB")
HOLD = [(0, 0, 0), (0.5, 0, 0), (1, 0, 0)] + [(p, r, q) for p in (0, 1) for r in (-1, 1) for q in (-1, 1)]
todo = a or LOOKS[part::parts]
for look in todo:
    theme, v = look.rsplit("-", 1); key = "daylight_night" if theme in ("daylight", "night") else theme
    mode = f"{key}={v}" if theme not in ("daylight", "night") else f"daylight_night={v}"
    subprocess.run([HERE + "/state.py", "-s", serial, f"theme={theme}", f"light_dark={mode}", "fav=5", "top_content=clock_agenda", "parallax_tilt_full=true", *os.environ.get("STATE", "").split()], capture_output=True)
    sh("am start -W -a android.intent.action.MAIN -c android.intent.category.HOME"); time.sleep(2)
    w = par("--es op matching" + (f" --es id {os.environ['WALL']}" if "WALL" in os.environ else ""), "setting"); time.sleep(2.5)
    n = 0
    def read(where, p, s, r, q):
        global n
        l = par(f"--es op contrast --ef p {p} --ef s {s} --ef r {r} --ef q {q}", "contrast done")
        n += int(re.search(r"done: (\d+)", l[-1])[1]) if l and "done" in l[-1] else 0
        for x in l:
            if x.startswith("FAIL"): fails.setdefault(re.sub(r"[\d.]+ on lightest.*?target|/?\w+\) at .*", "", x)[:60], []).append((where, p, s, r, q, re.search(r": ([\d.]+) on lightest, ([\d.]+)", x).groups()))
    off = shot(f"{look}-off"); fails = {}
    if theme == "default": w = [""]
    for name, scroll, tilt in (("scroll", 1, 0), ("tilt", 0, 1), ("both", 1, 1)):
        par(f"--es op set --ez scroll {'true' if scroll else 'false'} --ez tilt {'true' if tilt else 'false'}", "set for"); time.sleep(1.8)
        on = shot(f"{look}-{name}")
        for p, r, q in (HOLD if name == "both" else [HOLD[0]]): read(name, p, 0, r, q)
        if name != "both": continue
        read(name, 0, 48, 0, 0); read(name, 1, -48, 0, 0)
        par("--es op hold --ef p 1 --ef s 0 --ef r 1 --ef q 1", "held"); time.sleep(0.4); shot(f"{look}-held"); par("--es op release", "released")
        sh("input swipe 1035 1500 1035 1380 250"); time.sleep(1.2); shot(f"{look}-list")
        for p, r, q in HOLD: read("list", p, 0, r, q)
        read("list", 0, 48, 0, 0); read("list", 1, -48, 0, 0)
    par("--es op set --ez scroll false --ez tilt false", "set for")
    print(look, w[-1:] , n, "readings,", "all at target" if not fails else ""); [print("   ", k, len(x), "states, e.g.", x[0]) for k, x in fails.items()]; sys.stdout.flush()
