#!/usr/bin/env python3
"""Task 025 T19 on a rooted emulator with a debug build: changes every setting of the table once on its page and compares what then stands
behind the page (the log's scene, or "opaque") with the table's mark. With -p it keeps a picture of each in a folder, held still.

  preview_check.py -s emulator-5554 [-p /tmp/pictures] [id ...]

The launcher is the home app and has a setup with a clock, weather, favorites and notification access (tools/state.py)."""
import argparse, re, subprocess, sys, time
P = "dev.cleanroom.launcher"; R = f"{P}/{P}.settings.SettingsDebugReceiver"
ap = argparse.ArgumentParser(); ap.add_argument("-s", default="emulator-5554"); ap.add_argument("-p"); ap.add_argument("ids", nargs="*"); o = ap.parse_args()
def sh(c): return subprocess.run(["adb", "-s", o.s, "shell", c], capture_output=True, text=True).stdout
def cmd(*a): sh(f"am broadcast -n {R} " + " ".join(a) + " >/dev/null")
def ui(): return [(m[1], m[2], tuple(map(int, m.groups()[2:]))) for m in re.finditer(r'<node [^>]*? text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',
    sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml"))]
def tap(x, y): sh(f"input tap {x} {y}")
def log(): return sh("logcat -d -s WeirPreview:I").splitlines()
# id, page, what to do on the open row: a text to tap, "row" (the switch), ("slide", from, to in parts of the slider's width); then the scene.
HOME, LIST, END, STRIP, LINE, SEARCH, NOTE, NLIST = "HOME", "LIST", "LIST_END", "STRIP", "STRIP_LINE", "SEARCH", "NOTICE", "NOTICE_LIST"
CASES = [
 ("light_dark", "appearance", "Light", HOME), ("accent", "appearance", "Rust", HOME), ("size", "appearance", "Large", HOME), ("companion", "appearance", "row", HOME),
 ("companion_animate", "appearance", "row", HOME), ("parallax_scroll", "appearance", "row", LIST), ("parallax_tilt", "appearance", "row", HOME), ("springy_ends", "appearance", "row", LIST), ("companion_follow", "appearance", "row", None),
 ("icons_updates", "icons", "row", None), ("show_arcticons", "icons", "row", LIST), ("icon_plate", "icons", "Disc", HOME), ("plate_shape", "icons", "Square", HOME),
 ("clock_layout", "clock", "Big", HOME), ("clock_show", "clock", "Next alarm", HOME), ("clock_size", "clock", ("slide", .5, .8), HOME), ("clock_align", "clock", "Center", HOME),
 ("clock_weight", "clock", "Bold", HOME), ("clock_date_weight", "clock", "Bold", HOME), ("weather_unit", "clock", "Celsius (°C)", HOME), ("weather_every", "clock", ("slide", .5, .8), None), ("weather_show", "clock", "row", HOME),
 ("top_height", "home", "In one block with the clock", HOME), ("top_content", "home", "Nothing", HOME), ("swipe_down", "home", "Open search", None), ("quick_side", "home", "row", None), ("home_search", "home", "row", None),
 ("recent_apps", "applist", "row", END), ("order", "applist", "Most-used first", LIST), ("strip_side", "applist", "Left", LIST), ("strip", "applist", "Hidden (still works by touch)", HOME), ("strip_size", "applist", "Larger", STRIP),
 ("strip_both", "applist", "row", None), ("strip_scrub", "applist", "row", STRIP), ("letter_travel", "applist", ("slide", .3, .6), STRIP), ("letter_distance", "applist", ("slide", .3, .6), LINE), ("letter_tilt", "applist", ("slide", .3, .6), STRIP),
 ("dot_position", "dot", "Left corner", HOME), ("dot_icon", "dot", 3, HOME), ("dot_show", "dot", "row", HOME),
 ("search_what", "search", "The web", SEARCH), ("result_order", "search", "At the bottom", SEARCH), ("density", "search", "Most", SEARCH),
 ("notif_hide", "notifications", "row", NOTE), ("applist_preview", "notifications", "Only a mark", NLIST), ("applist_swipes", "notifications", "row", None), ("notif_group", "notifications", "The newest message", NOTE), ("notif_last", "notifications", "row", None), ("notif_call", "notifications", "row", NOTE),
]
cmd("--es mode advanced"); wrong = 0
for id, page, what, scene in CASES:
    if o.ids and id not in o.ids: continue
    toggle = what == "row"
    cmd("--es op open", f"--es page {page}", f"--es target {id}", "" if toggle else "--ez expand true"); time.sleep(1.6)
    if o.p: cmd("--es op hold --ez on true")
    n = ui(); sh("logcat -c")
    if toggle:  # the row the link leads to stands a third down the page; its switch is found by the debug list's name
        name = NAMES.get(id) if (NAMES := globals().get("NAMES")) else None
        if NAMES is None:
            cmd("--es op list --ez all true"); time.sleep(.5)
            NAMES = {l.split("\t")[2]: l.split("\t")[3] for l in sh(f"cat /data/data/{P}/files/settings-rows.tsv").splitlines() if l.count("\t") > 3}; name = NAMES[id]
        hit = [b for t, d, b in n if t == name or d == name]
        if hit: sh(f"input tap 300 {(hit[-1][1] + hit[-1][3]) // 2}")
    elif isinstance(what, tuple):
        hit = [b for t, d, b in n if re.search(r'^\d+%?$|', d) and b[2] - b[0] > 300 and 100 <= b[3] - b[1] <= 130 and not t and d]
        if hit: b = hit[-1]; w = b[2] - b[0]; y = (b[1] + b[3]) // 2; sh(f"input swipe {int(b[0] + w * what[1])} {y} {int(b[0] + w * what[2])} {y} 250")
    else:
        hit = [b for t, d, b in n if t == what or d == what or d.endswith(", " + str(what))] if isinstance(what, str) else [b for t, d, b in n if b[2] - b[0] > 500 and t][-what:]
        if hit: sh(f"input tap {(hit[-1][0] + hit[-1][2]) // 2} {(hit[-1][1] + hit[-1][3]) // 2}")
    time.sleep(.7)
    seen = [m[1] for l in log() if (m := re.search(r"transparent \S+ (\S+) after", l))]
    got = seen[-1] if seen else None
    ms = [m[1] for l in log() if (m := re.search(r"after (\d+) ms", l))]
    ok = got == scene and hit; wrong += not ok
    print(f"{'ok   ' if ok else 'WRONG'} {id:18} {got or 'opaque':12} {(ms or ['-'])[-1]:>5} ms" + ("" if hit else "   control not found"), flush=True)
    if o.p: subprocess.run(f"adb -s {o.s} exec-out screencap -p > {o.p}/{id}.png", shell=True); sh("input keyevent 4"); time.sleep(.4)
print(f"{wrong} wrong"); sys.exit(wrong > 0)
