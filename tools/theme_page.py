#!/usr/bin/env python3
"""Task 025 T28 to T35 on a rooted emulator with a debug build as the home app: the theme page, its wallpapers, photos and the companion's card.
  theme_page.py -s emulator-5554 [-p DIR] [name ...]    names: themes, offer, ask, targets, photos, more, card, memory
photos needs tools/sample_photos.py DIR (--photos DIR, /tmp/photos); more needs the helper app :helpers wallpapers."""
import argparse, io, os, re, subprocess, sys, time
from PIL import Image
P = "dev.cleanroom.launcher"; R = f"{P}/{P}.settings.SettingsDebugReceiver"; D = f"/data/data/{P}"
ap = argparse.ArgumentParser(); ap.add_argument("-s", default="emulator-5554"); ap.add_argument("-p"); ap.add_argument("--photos", default="/tmp/photos"); ap.add_argument("names", nargs="*"); o = ap.parse_args()
def sh(c): return subprocess.run(["adb", "-s", o.s, "shell", c], capture_output=True, text=True).stdout
def cmd(*a): sh(f"am broadcast -n {R} " + " ".join(a) + " >/dev/null")
def shot(name=None):
    b = subprocess.run(["adb", "-s", o.s, "exec-out", "screencap", "-p"], capture_output=True).stdout; im = Image.open(io.BytesIO(b)).convert("RGB")
    if o.p and name: os.makedirs(o.p, exist_ok=True); im.save(f"{o.p}/{name}.png")
    return im
def ui(): return [(m[1], m[2], tuple(map(int, m.groups()[2:]))) for m in re.finditer(r'<node [^>]*? text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"',
    sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml").replace("&apos;", "'"))]
def find(name, n=None): return next((b for t, d, b in (n or ui()) if t == name or d == name or d.startswith(name + ", ")), None)
def tap(name, n=None):
    b = find(name, n)
    if b: sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}")
    return bool(b)
def ids():
    d = sh("dumpsys wallpaper"); return [int(m[1]) if (m := re.search(rf"{k} wallpaper state:.*?id=(\d+)", d, re.S)) else None for k in ("System", "Lock")]
def theme(): m = re.search(r'name="theme">([^<]*)<', sh(f"cat {D}/shared_prefs/settings.xml")); return m[1] if m else ""
def log(): return [l.split("WeirPreview: ")[1] for l in sh("logcat -d -s WeirPreview:I").splitlines() if "WeirPreview: " in l]
def shown(): l = [x for x in log() if x.startswith(("transparent", "opaque"))]; return bool(l) and l[-1].startswith("transparent")
def page(wall=False, t=1.6): cmd("--es op theme_page", f"--ez wallpapers {str(wall).lower()}"); time.sleep(t)
def leave(): sh("input keyevent 3"); time.sleep(.6)
def close():
    sh(f"am force-stop {P}"); sh("input keyevent 3"); time.sleep(1.2)
def setup(**k):
    a = {"fav": "7", "top_content": "clock", "theme": "night", "light_dark": "night=dark", "companion_offered": "true"}; a.update(k)
    subprocess.run(["python3", os.path.join(os.path.dirname(__file__), "state.py"), "-s", o.s, *[f"{x}={y}" for x, y in a.items() if y is not None]], capture_output=True); sh(f"am start -n {P}/.HomeActivity >/dev/null"); time.sleep(1.5)
bad = 0
def check(name, ok, more=""):
    global bad; bad += not ok; print(f"{'ok   ' if ok else 'WRONG'} {name} {more}", flush=True)
NAMES = ["Default", "Daylight", "Night", "Pure black", "Wallpaper tint", "Paper", "Frosted glass", "Glass", "Aero", "Skeuomorphic", "Hive", "Cat café"]
def scroll_to(name):
    for _ in range(9):
        b = find(name)
        if b and b[3] - b[1] > 640 and b[1] >= 130 and b[3] <= 1520: return b
        if b and b[1] < 130: sh("input swipe 540 700 540 900 250"); time.sleep(.5); continue
        sh("input swipe 540 1100 540 800 250"); time.sleep(.5)
def themes():
    setup(); page(); seen = []; shot("grid1")
    was = ids()
    for n in NAMES:
        b = scroll_to(n); ok = bool(b)
        if not b: check(n, False, "no tile"); continue
        seen.append(n)
        if n == "Night": continue
        sh("logcat -c"); sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}"); time.sleep(.7); a = shown()
        if o.p: shot("chosen_" + n.replace(" ", "_"))
        time.sleep(1.5); c = find(n)
        check(f"{n}: seen on Home, back at the same place", a and not shown() and c and (c == b or b[3] - b[1] < c[3] - c[1] and c[3] == b[3]), f"{b} {c}")  # one that was partly under the bottom part comes clear of it (G4)
        m = [x for x in log() if x.startswith("transparent")]; print("      ", m[:1])
    check("twelve tiles", seen == NAMES); check("no wallpaper was set", ids() == was, f"{was} {ids()}"); leave()
def offer():
    setup(); page(); was = ids()
    tap("Daylight"); time.sleep(2.3); n = ui(); check("Daylight offers Sand", find("Use Sand as your wallpaper?", n) is not None); shot("offer")
    sh("input keyevent 4"); time.sleep(.7); check("one Back leaves the page; the wallpaper stays", "ThemeActivity" not in sh("dumpsys window | grep mCurrentFocus") and ids() == was)
    page(); tap("Default"); time.sleep(2.3); check("Default offers nothing", not any(t.startswith("Use ") for t, d, b in ui())); leave()
    setup(); page(); tap("Pure black"); time.sleep(2.3); n = ui(); check("Pure black says that it hides the wallpaper", any("Pure black hides the wallpaper" in t for t, d, b in n)); shot("offer_black")
    tap("Set wallpaper", n); time.sleep(2.5); now = ids(); check("one tap sets it on the lock screen only", now[0] == was[0] and now[1] not in (None, was[1]), f"{was} {now}"); leave()
def ask():
    setup(); page(); was = ids(); sh("logcat -c"); tap("Dusk"); time.sleep(1.2); check("a wallpaper shows behind Home", shown()); a = shot("ask")
    sh("input tap 400 1000; sleep .3; input tap 980 1900; sleep .3; input swipe 500 1200 500 600 200"); time.sleep(.5); check("a touch beside it does nothing", shown() and ids() == was)
    tap("Lock screen"); time.sleep(.3); check("the place can be chosen meanwhile", shown()); tap("Cancel"); time.sleep(.8); check("Cancel: back, nothing set", not shown() and ids() == was and find("Dusk") is not None)
    tap("Dusk"); time.sleep(1); sh("input keyevent 4"); time.sleep(.8); check("Back: back, nothing set", not shown() and ids() == was and "ThemeActivity" in sh("dumpsys window | grep mCurrentFocus")); leave()
    setup(theme="paper", light_dark=""); page(); tap("Paper, Light") or tap("Paper"); leave()
    setup(theme="pure_black", light_dark="pure_black=dark"); page(); tap("Teal"); time.sleep(1.2); shot("ask_black"); sh("input keyevent 4"); leave()
def targets():
    setup(); page(); marks = []
    for name, where in (("Ember", "Home screen"), ("Dusk", "Lock screen"), ("Pine", "Both")):
        was = ids(); tap(name); time.sleep(1.2); tap(where); time.sleep(.2); tap("Set wallpaper"); time.sleep(.9); n = ui(); said = find("Wallpaper set", n) is not None; time.sleep(1.5); now = ids()
        want = {"Home screen": now[0] != was[0], "Lock screen": now[0] == was[0] and now[1] != was[1], "Both": now[0] != was[0] and now[1] in (None, now[0]) or now[0] != was[0] and now[1] != was[1]}[where]
        mark = [d for t, d, b in ui() if "on Home" in d]; marks.append(mark); check(f"{name} on {where}", want, f"{was} {now} said {said} marked {mark}")
    shot("marked"); check("the mark follows what is behind Home", [m[0].split(",")[0] if m else None for m in marks] == ["Ember", "Ember", "Pine"], str(marks))
    tap("Daylight"); time.sleep(2.3); tap("Night"); time.sleep(2.4); check("another theme offers its first one", any("Use Ember" in t for t, d, b in ui())); leave()
    cmd("--es op open --es page appearance"); time.sleep(1.2); check("the row in settings names it", find("Pine") is not None); shot("row"); leave()
def photos():
    before = sh(f"find {D} -type f | sort"); perms = sh(f"dumpsys package {P} | grep -c 'granted=true'"); setup(); page()
    for f in sorted(os.listdir(o.photos)):
        subprocess.run(["adb", "-s", o.s, "push", f"{o.photos}/{f}", "/data/local/tmp/ph"], capture_output=True); sh(f"cp /data/local/tmp/ph {D}/files/photo; chmod 644 {D}/files/photo; chown $(stat -c %U {D}/files) {D}/files/photo")
        sh("logcat -c"); cmd("--es op photo --es file photo"); time.sleep(2.2 if "large" in f else 1.2); good = f[0] in "1235"
        if not good: check(f"{f}: a message, nothing else", not shown() and find("This picture couldn't be opened") is not None); continue
        a = shown(); mid = shot("photo_" + f[:-4]); sh("input swipe 700 700 300 700 300" if f[0] in "123" else "input swipe 500 900 500 500 300"); time.sleep(.3); end = shot("photo_" + f[:-4] + "_dragged"); moved = mid.crop((0, 200, 1080, 900)).tobytes() != end.crop((0, 200, 1080, 900)).tobytes()
        want = a if f[0] == "5" else a and moved
        if f[0] == "2":
            was = ids(); tap("Set wallpaper"); time.sleep(2.5); check("the wide one is set behind Home", ids()[0] != was[0]); leave(); time.sleep(.5); shot("photo_set"); page()
        else: tap("Cancel"); time.sleep(.6)
        check(f"{f}: shown, and follows a finger where there is a part to choose", want, f"{a} {moved}")
    sh(f"rm {D}/files/photo"); leave(); after = sh(f"find {D} -type f | sort"); new = [x for x in after.splitlines() if x not in before.splitlines() and "icon-cache" not in x]
    check("no copy of a photo is kept", not any(k in x for x in new for k in ("photo", "jpg", "gif", "png")), str(new)); check("the permissions are as before", sh(f"dumpsys package {P} | grep -c 'granted=true'") == perms)
def more():
    was = sh("pm list packages dev.cleanroom.wallpapers").strip(); setup(); page(); n = ui(); sh("input swipe 900 1950 100 1950 200; input swipe 900 1950 100 1950 200"); time.sleep(.6); shot("row_end"); check("More on this phone is there", find("More on this phone") is not None); leave()
def card():
    for how in ("No thanks", "back", "swipe"): ends(how)
def card2():
    for how in ("another", "leave", "stop"): ends(how)
    setup(companion_offered=None, strip_companion="own"); page(); tap("Daylight"); time.sleep(2.6); check("no card with the companion on", not any("goes with" in t for t, d, b in ui())); leave()
    setup(companion_offered=None); page(); tap("Daylight"); time.sleep(2.6); sh("logcat -c"); tap("Turn on"); time.sleep(.9); a = shown(); shot("card_on"); time.sleep(1.5); check("Turn on shows it on Home", a and not shown() and not any("goes with" in t for t, d, b in ui())); leave()
def ends(how):
    if True:
        setup(companion_offered=None); page(); tap("Daylight"); time.sleep(2.6); n = ui(); up = find("Kite goes with this theme", n) is not None
        if how == "No thanks": shot("card"); tap(how, n)
        elif how == "back": sh("input keyevent 4")
        elif how == "swipe": b = find("Kite goes with this theme", n); sh(f"input swipe 300 {b[1]} 1050 {b[1]} 120") if b else None
        elif how == "another": tap("Default", n)
        elif how == "leave": leave(); page()
        else: close(); page()
        time.sleep(.5 if how != "another" else 2.6); gone = not any("goes with this theme" in t for t, d, b in ui()); tap("Night"); time.sleep(2.6); again = any("goes with this theme" in t for t, d, b in ui())
        check(f"the card came once and ended by: {how}", up and gone and not again, f"{up} {gone} {again}"); leave()
def memory():
    setup(); pss = lambda: (time.sleep(2.5), int(re.search(r"TOTAL PSS:\s+(\d+)", sh(f"am force-stop none; dumpsys meminfo {P}"))[1]))[1]
    v = []
    for i in range(20):
        page(t=.9); tap_xy = "300 800" if i % 2 else "780 800"; sh(f"input tap {tap_xy}"); time.sleep(.8); leave()
        if i in (0, 19): v.append(pss())
    check("memory after twenty visits is within 3 MB of the first", v[1] - v[0] < 3000, f"{v} kB")
for n in o.names or ["themes", "offer", "ask", "targets", "photos", "more", "card", "card2"]: globals()[n]()
print(f"{bad} wrong"); sys.exit(bad > 0)
