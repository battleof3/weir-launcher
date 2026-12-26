#!/usr/bin/env python3
"""Contrast of the keyboard focus mark (task 016 E): the same place with and without the focus.

    tools/focus_ratio.py [-s serial] [-o picture-dir] [theme=variant ...]

For each theme and variant over a white and a black wallpaper: Home, the app list, an options sheet and settings, two pictures each, the
focus one step further in the second. Printed: the contrast ratio of the mark's fully covered pixels (the 90th percentile of the changed
ones) and how many pixels reach 3:1. The pictures are kept. ONLY=list limits it to one surface.
"""
import io, os, subprocess, sys, time
import importlib.util
import numpy as np
from PIL import Image
HERE = os.path.dirname(os.path.abspath(__file__)); args = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); pics = "/tmp/focus"
while args and args[0] in ("-s", "-o"):
    if args[0] == "-s": serial = args[1]
    else: pics = args[1]
    args = args[2:]
sys.argv = ["session.py", "-s", serial, "default"]; sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location("session", HERE + "/session.py"); S = importlib.util.module_from_spec(spec); spec.loader.exec_module(S)
sh, B = S.sh, S.B; os.makedirs(pics, exist_ok=True)
def shot(name):
    im = Image.open(io.BytesIO(subprocess.run(["adb", "-s", serial, "exec-out", "screencap", "-p"], capture_output=True).stdout)).convert("RGB"); im.save(f"{pics}/{name}.png"); return np.asarray(im).astype(float) / 255
def lum(a): c = np.where(a <= 0.04045, a / 12.92, ((a + 0.055) / 1.055) ** 2.4); return c @ np.array([0.2126, 0.7152, 0.0722])
def ratio(a, b): x, y = lum(a) + 0.05, lum(b) + 0.05; return np.maximum(x, y) / np.minimum(x, y)
def tab(n=1): sh("; ".join(["input keyevent TAB"] * n)); time.sleep(0.9)
def surfaces():
    yield "home", lambda: S.home(), 4
    yield "list", lambda: (S.home(), S.tap(S.STRIP, 1300, 0.9)), 3
    yield "sheet", lambda: (S.home(), S.swipe(400, 1700, 400, 1700, 900, 0.9)), 2
    yield "settings", lambda: (S.home(), S.settings(), time.sleep(0.6)), 4
ONLY = os.environ.get("ONLY")
for a in args or ["clear_glass=dark", "clear_glass=light", "aero=dark", "aero=light", "skeuomorphic=dark", "skeuomorphic=light", "hive=dark", "hive=light", "cat_cafe=dark", "cat_cafe=light"]:
    theme, mode = a.split("=")
    for wp in ("white", "black"):
        B.wallpaper(wp); B.state("fav=9", "top_content=nothing", f"theme={theme}", f"light_dark={theme}={mode}"); S.home(); time.sleep(3); out = []
        for name, go, n in [x for x in surfaces() if not ONLY or x[0] == ONLY]:
            go(); tab(n); one = shot(f"{theme}-{mode}-{wp}-{name}-1"); tab(); two = shot(f"{theme}-{mode}-{wp}-{name}-2")
            r = ratio(one, two)[120:2330]; ch = r[r > 1.15]
            out.append(f"{name} {np.percentile(ch, 90):.1f} ({int((ch >= 3).sum())} px)" if len(ch) > 200 else f"{name} no change")
        print(f"{theme} {mode}, {wp} wallpaper: " + ", ".join(out), flush=True)
