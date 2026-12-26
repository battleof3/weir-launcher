#!/usr/bin/env python3
"""The scripted session of task 011 B1: every surface of the launcher, for half an hour or longer, on any build (release too).

    tools/session.py [-s serial] [-m minutes] [-r seed] [-l logfile] default|everything|catcafe|keep [only-step ...]

default: the untouched settings with nine favorites, weather off, the Icons screen left out. everything: the setup of task 011 with media,
notifications and a moving sensor. catcafe: Cat cafe light, strip on the left, right-to-left forced. keep: the settings as they are.
Steps run in rounds, shuffled by the seed; each round has every step once. After every step the script looks for a crash, an "isn't
responding" report or window, a missing focused window and a launcher that is gone, and it stops the count of none of them silently: they
are printed with the step they came in. The launcher's own log goes to the log file, for the privacy check. Memory is read at the start and
after a minute of rest on Home at the end, in the look the session ended in and once more in the look it began with. Needs a rooted emulator with what tools/start_bench.py needs; nothing is installed or removed.
"""
import os, random, re, statistics as st, subprocess, sys, time
import importlib.util
HERE = os.path.dirname(os.path.abspath(__file__))
args = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); minutes = 32.0; seed = 1; logname = "/tmp/session.log"
while args and args[0] in ("-s", "-m", "-r", "-l"):
    k, v, args = args[0], args[1], args[2:]
    if k == "-s": serial = v
    elif k == "-m": minutes = float(v)
    elif k == "-r": seed = int(v)
    else: logname = v
setup, only = (args or ["default"])[0], args[1:]
sys.argv = ["start_bench.py", "-s", serial]; sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location("start_bench", HERE + "/start_bench.py"); B = importlib.util.module_from_spec(spec); spec.loader.exec_module(B)
P, sh = B.P, B.sh
R = random.Random(seed)
left = setup == "catcafe"
STRIP = 40 if left else 1040; DOT = (975, 2296)
found = []; missed = {}; done = {}; now = ["start"]
def note(what): found.append((time.strftime("%H:%M:%S"), now[0], what)); print("  !!", *found[-1], flush=True)

HOMECMD = "cmd activity start-activity -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1"
def tap(x, y, w=0.6): sh(f"input tap {x} {y}"); time.sleep(w)
def swipe(x0, y0, x1, y1, ms=200, w=0.6): sh(f"input swipe {x0} {y0} {x1} {y1} {ms}"); time.sleep(w)
def key(k, w=0.4): sh(f"input keyevent {k}"); time.sleep(w)
def home(): sh(f"am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 0.4; {HOMECMD}"); time.sleep(0.8)
def nodes():
    x = sh("rm -f /data/local/tmp/se.xml; uiautomator dump /data/local/tmp/se.xml >/dev/null 2>&1; cat /data/local/tmp/se.xml 2>/dev/null", 40)
    return [(m[1] or m[3], m[2], [int(v) for v in m.groups()[3:]]) for m in re.finditer(r'text="([^"]*)"[^>]*?package="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', x)]
def mid(b): return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2
def press(name, scrolls=5, w=0.7):
    """Taps the row with this text (the last one of the same name: headings come first), scrolling down for it."""
    for _ in range(scrolls + 3):
        hit = [b for t, p, b in nodes() if t == name and mid(b)[1] < 2380]
        if hit and setup == "default":  # a list still unfolding: the tap must not land on the row that was there (the Icons screen asks the network)
            again = [b for t, p, b in nodes() if t == name and mid(b)[1] < 2380]
            if again != hit: continue
        if hit: tap(*mid(hit[-1]), w); return True
        swipe(540, 1800, 540, 1000, 250, 0.4)
    missed[(now[0], name)] = missed.get((now[0], name), 0) + 1
    return False
AVOID = re.compile(r"(?i)download|install|f-droid|uninstall|app info|github|http|remove all|clear|call|open settings|open system|allow|system settings|source code|licen[sc]e")
def front(): return sh("dumpsys window | grep mCurrentFocus")

def settings(cat=None):
    sh(f"am start -n {P}/.SettingsActivity >/dev/null 2>&1"); time.sleep(0.8)
    for _ in range(3):
        if any(t == "About" for t, _, _ in nodes()): break
        key(4)
    return press(cat, 1) if cat else True
def crawl(cat, taps=7):
    """A category: some of its rows tapped wherever they lead, back when it left the launcher."""
    if not settings(cat): return note(f"category {cat} not found")
    for _ in range(taps):
        rows = [(t, b) for t, p, b in nodes() if p == P and t and b[1] > 220 and b[3] < 2330 and not AVOID.search(t)]
        if not rows: key(4); rows = []
        if R.random() < 0.3: swipe(540, 1800, 540, 800, 200, 0.3)
        if rows:
            tap(*mid(R.choice(rows)[1]), 0.5)
            f = front()
            if P not in f: key(4)
            if "SettingsActivity" not in front(): settings(cat)
def light_dark(name): settings("Appearance"); press("Light or dark"); press(name)
THEMES = ["Default", "Daylight", "Night", "Pure black", "Wallpaper tint", "Paper", "Frosted glass", "Glass", "Aero", "Skeuomorphic", "Hive", "Cat café"]
turn = [0]
def theme():
    """The next theme, in both variants, looked at on Home and in the list."""
    n = THEMES[turn[0] % len(THEMES)]; turn[0] += 1
    settings("Appearance"); press("Theme"); press(n)
    for v in ("Light", "Dark"): light_dark(v); home(); swipe(STRIP, 1100, STRIP, 1900, 700); swipe(540, 1700, 540, 700, 120)
def flips():
    home(); swipe(DOT[0], DOT[1], DOT[0], DOT[1] - 500, 120); swipe(DOT[0], DOT[1], DOT[0], DOT[1] - 500, 120)
    sh("cmd statusbar expand-settings"); time.sleep(0.8); sh(f"cmd statusbar click-tile {P}/.tile.FlipTileService"); time.sleep(0.8); sh("cmd statusbar collapse"); time.sleep(0.4)
    sh(f"cmd statusbar click-tile {P}/.tile.FlipTileService")
def by_time(): light_dark("Day and night"); home(); sh("cmd alarm set-time $(( ($(date +%s) + 43200) * 1000 ))"); time.sleep(1.5); sh("cmd alarm set-time $(( ($(date +%s) - 43200) * 1000 ))"); time.sleep(1)
def strip(): home(); [swipe(STRIP, R.randint(1100, 1950), STRIP + R.choice((-60, 0, 0)), R.randint(450, 1950), R.randint(100, 1500), 0.3) for _ in range(6)]
def app_list():
    home(); tap(STRIP, R.randint(1150, 1950)); [swipe(540, 1800, 540, 500, R.choice((80, 150, 300)), 0.4) for _ in range(5)]; swipe(540, 1700, 540, 700, 500); [swipe(540, 700, 540, 1900, 100, 0.4) for _ in range(3)]
def launch(): home(); tap(STRIP, R.randint(1150, 1950)); tap(400, R.randint(600, 1600), 1.0); home(); tap(400, R.randint(1400, 2000), 1.0)
def search():
    home(); swipe(540, 700, 540, 1300, 120)
    for w in R.sample(["alarm", "wifi", "ma", "no%stes", "zzz", "display", "1", "ann", "berlin"], 3):
        sh(f"input text {w}"); time.sleep(0.8); swipe(540, 1100, 540, 500, 200, 0.3); swipe(540, 500, 540, 900, 200, 0.3); [sh("input keyevent 67 67 67 67 67 67 67 67 67 67") for _ in range(1)]
    key(4); key(4)
def panel():
    B.previews(True); time.sleep(0.8); home()
    rows = [b for t, _, b in nodes() if "Preview" in t or "Some_text" in t]; y = mid(rows[0])[1] if rows else 1700
    swipe(200, y, 800, y, 120, 0.8); tap(500, 900); key(4); swipe(200, y, 800, y, 120); key(4); swipe(800, y, 200, y, 120); B.previews(False)
def sheets():
    home(); swipe(400, 1800, 400, 1800, 900, 0.6); swipe(540, 1200, 540, 1900, 200); key(4)
    tap(STRIP, 1300); swipe(400, 1000, 400, 1000, 900, 0.6); key(4); key(4)
def sheet_action():
    home(); swipe(400, 1700, 400, 1700, 900, 0.6); rows = [(t, b) for t, p, b in nodes() if p == P and t and b[1] > 900 and not AVOID.search(t)]
    if rows: tap(*mid(R.choice(rows)[1]))
    key(4); key(4)
def dot():
    home(); x, y = DOT; tap(x, y, 0.8); swipe(540, 1600, 540, 800); key(4)
    for d in ((0, -500), (-500, 0), (0, 0)): home(); swipe(x, y, x + d[0], y + d[1], 900 if d == (0, 0) else 120, 0.7); key(4)
    home(); sh(f"input tap {x} {y}; input tap {x} {y}"); time.sleep(0.7); key(4)
def picker():
    home(); tap(*DOT, 0.8); swipe(540, 1700, 540, 700, 150); sh("input swipe 1040 700 1040 1500 500"); rows = [(t, b) for t, p, b in nodes() if p == P and t and 500 < b[1] < 2100]
    if rows: tap(*mid(R.choice(rows)[1]))
    key(4); key(4); settings("Dot button"); swipe(540, 1700, 540, 700)
CLOCKS = ["Standard", "Big", "One line", "Analog", "Glance"]; TOPS = ["Nothing", "Clock and date", "Clock, date and agenda"]
def top():
    settings("Home"); press("Top area"); press(R.choice(TOPS)); home(); settings("Clock, weather and agenda"); press("Clock layout"); press(R.choice(CLOCKS)); home(); tap(300, 300, 1.0); home(); swipe(540, 350, 540, 350, 900, 1.0)
def sizes(): settings("Appearance"); press("Size"); press(R.choice(["Smaller", "Large", "Largest"])); home(); strip(); settings("Appearance"); press("Size"); press("Default"); home()
def agenda(): home(); tap(300, 620, 0.8); swipe(540, 1700, 540, 700); swipe(540, 700, 540, 1900, 150); key(4)
def media(): B.media(True); time.sleep(1); home(); [tap(x, 700, 0.3) for x in (600, 750, 900)]; swipe(300, 700, 900, 700); home(); B.media(False)
def notes(): crawl("Appearance", 10)
def wallpaper():
    settings("Appearance"); press("Matching wallpaper"); time.sleep(1); tap(300, 800, 1.0); key(4)
    B.wall[0] = None; B.wallpaper(R.choice(("busy", "white", "black"))); home()
def shuffle(): settings("Appearance"); press("Icon plate"); press("Sticky note"); press("Note color"); press("Mixed"); [press("Shuffle", 2, 0.3) for _ in range(3)]; home()
def icons():
    settings("Appearance"); press("Icons"); time.sleep(1); swipe(540, 1700, 540, 700); swipe(540, 700, 540, 1700)
    rows = [(t, b) for t, p, b in nodes() if t.startswith("Test ") or t == "System icons"]
    if rows: tap(*mid(R.choice(rows)[1]), 1.0)
    home()
def chooser(): home(); swipe(400, 1800, 400, 1800, 900, 0.6); press("Change icon", 1); time.sleep(1); [swipe(540, 1800, 540, 600, 100, 0.3) for _ in range(4)]; tap(540, 1000); key(4); key(4)
def motion():
    settings("Appearance"); press(R.choice(("Parallax while scrolling", "Parallax with tilt"))); app_list()
COMP = ["Bee", "Pencil", "Bubble", "Cat", "The theme's own", "Off"]; comp = [0]
def companion():
    n = COMP[comp[0] % len(COMP)]; comp[0] += 1
    settings("App list and letter strip"); press("Strip companion"); press(n); home(); time.sleep(1.5)
    swipe(70 if left else 1010, 975, 400, 1300, 900); tap(400, 1300); swipe(400, 1300, 700, 700, 700)  # a new one waits at the strip's top
    swipe(STRIP, 1100, STRIP, 1950, 1200); tap(STRIP, 1200); swipe(STRIP, 1200, 540, 900, 900); swipe(540, 900, 300, 1200, 600); tap(STRIP, 1300); key(4)
def system(): sh("cmd uimode night yes"); time.sleep(1); sh("cmd uimode night no"); home(); sh("cmd power set-mode 1"); time.sleep(0.7); swipe(STRIP, 1100, STRIP, 1900, 600); sh("cmd power set-mode 0; settings put global animator_duration_scale 0"); strip(); sh("settings put global animator_duration_scale 1")
def lock(): key(223, 1.0); key(224, 0.6); sh("wm dismiss-keyguard"); time.sleep(0.8)
CATS = ["Appearance", "Home", "Clock, weather and agenda", "App list and letter strip", "Dot button", "Notifications", "Search", "About"]
STEPS = {"strip": strip, "app list": app_list, "launch": launch, "search": search, "panel": panel, "sheets": sheets, "sheet action": sheet_action, "dot": dot, "picker": picker, "top area": top,
    "size": sizes, "agenda": agenda, "media": media, "theme": theme, "theme 2": theme, "theme 3": theme, "flips": flips, "by the time": by_time, "wallpaper": wallpaper, "notes": shuffle, "icons": icons, "chooser": chooser,
    "movement": motion, "companion": companion, "companion 2": companion, "system": system, "lock": lock, **{f"settings: {c}": (lambda c=c: crawl(c)) for c in CATS}}
if setup == "default":  # T17 with weather off: no Icons screen in this run, and Search's web row and weather stay alone
    for k in ("icons", "chooser", "settings: Appearance", "settings: Clock, weather and agenda"): STEPS.pop(k)
    AVOID = re.compile(AVOID.pattern + "|icon|arcticons|weather")  # each of these leads to a screen that may ask the network
if only: STEPS = {k: v for k, v in STEPS.items() if any(k.startswith(o) for o in only)}

def pid(): return sh(f"pidof {P}").strip()
def pss():
    m = re.search(r"TOTAL PSS:\s*(\d+)", sh(f"dumpsys meminfo {P}")); return int(m[1]) / 1024 if m else 0
seen_pid = [None]; bad = re.compile(r"am_crash|am_anr")
def check():
    ev = sh("logcat -d -b events -v time; logcat -b events -c")
    for l in ev.splitlines():
        if bad.search(l) and (P in l): note(l[-220:])
    p = pid()
    if not p: time.sleep(1); p = pid()
    if not p: note("the launcher's process is gone")
    elif seen_pid[0] and p != seen_pid[0]: note(f"the process changed ({'; '.join(l[-120:] for l in ev.splitlines() if ('am_kill' in l or 'am_proc_died' in l) and P in l) or 'no reason in the log'})")
    seen_pid[0] = p or seen_pid[0]
    f = front()
    if "Resolver" in f: note("the system asks which Home app to use (it does after a crash)"); sh(f"input keyevent 4; cmd role add-role-holder android.app.role.HOME {P}")
    if "Not Responding" in f: note("isn't responding: " + f.strip()[-120:]); key(4)
    elif "mCurrentFocus=null" in f:
        time.sleep(1.5)
        if "mCurrentFocus=null" in front(): note("no focused window for 1.5 s")

LOOK = {"default": ("Default", None, "Nothing", "Standard", "Off", "busy"), "everything": ("Glass", "Day and night", "Clock, date and agenda", "Glance", "Cat", "clear_glass:beam"), "catcafe": ("Cat café", "Light", "Clock and date", "Standard", "Off", "busy")}
def stored():  # what decides how much memory a look takes
    x = sh(f"cat /data/data/{P}/shared_prefs/settings.xml")
    return {k: (re.search(rf'name="{k}"(?: value="|>)([^<"]*)', x) or ["", "-"])[1] for k in ("theme", "size_step", "top_content", "clock_layout", "strip_companion", "parallax_tilt", "parallax_scroll_themes")}
def as_at_start(was):
    """The look of the start again, by the settings screens in the running process: memory is compared like with like."""
    theme_, mode, top_, clock, comp_, wp = LOOK[setup]
    settings("Appearance"); press("Theme"); press(theme_)
    if mode: light_dark(mode)
    settings("Appearance"); press("Size"); press("Default")
    if setup == "default": top_ = {"clock": "Clock and date", "nothing": "Nothing"}.get(was["top_content"], "Clock and date")
    settings("Home"); press("Top area"); press("Clock and date"); settings("Clock, weather and agenda"); press("Clock layout"); press(clock); settings("Home"); press("Top area"); press(top_)
    settings("App list and letter strip"); press("Strip companion"); press(comp_)
    for k, row in (("parallax_tilt", "Parallax with tilt"), ("parallax_scroll_themes", "Parallax while scrolling")):
        if stored()[k] != was[k]: settings("Appearance"); press(row)
    B.wall[0] = None; B.wallpaper(wp); B.media(setup == "everything"); B.previews(setup == "everything"); key(4); key(4)
    now_ = stored(); return {k: (was[k], now_[k]) for k in was if was[k] != now_[k] and "-" not in (was[k], now_[k])}

def main():
    sh(f"settings put system screen_off_timeout 1800000; svc power stayon true; input keyevent WAKEUP; wm dismiss-keyguard; cmd role add-role-holder android.app.role.HOME {P}")
    if setup == "default": B.access(False); B.wallpaper("busy"); B.state("fav=9", "dot.swipe_up=flip_light_dark")
    elif setup == "everything": B.access(True); B.everything(); B.state("keep=1", "dot.swipe_up=flip_light_dark", "dot.long_press=open_agenda")
    elif setup == "catcafe":
        B.access(True); B.wallpaper("busy"); B.state("theme=cat_cafe", "light_dark=cat_cafe=light", "strip_left=true", "notifications_on=true", "top_content=clock", "fav=9", "dot.swipe_up=flip_light_dark", *B.LP)
        sh(f"settings put global debug.force_rtl 1; setprop debug.force_rtl 1; am force-stop {P}")
    home(); time.sleep(5)
    uid = sh(f"stat -c %u /data/data/{P}").strip()
    sh("logcat -b all -c"); log = open(logname, "w"); reader = subprocess.Popen(["adb", "-s", serial, "logcat", "-v", "threadtime", "--uid", uid], stdout=log)
    tilt = subprocess.Popen([HERE + "/tilt_sensors.sh", str(int(minutes * 60))], env={**os.environ, "ANDROID_SERIAL": serial}) if setup == "everything" else None
    sh(f"cmd statusbar add-tile {P}/.tile.FlipTileService")
    B.warm(2); home(); time.sleep(60); first = pss(); was = stored(); begin = time.time(); seen_pid[0] = pid(); rounds = 0; per_round = []
    while not rounds or time.time() - begin < minutes * 60:
        order = list(STEPS); R.shuffle(order); rounds += 1
        for s in order:
            if time.time() - begin > minutes * 60 and rounds > 1: break
            now[0] = s; t = time.time()
            try: STEPS[s]()
            except subprocess.TimeoutExpired: note("the device did not answer for a minute")
            check(); done.setdefault(s, []).append(time.time() - t)
        else:  # after a whole round: the look of the start again, a minute at rest
            now[0] = "after round"; as_at_start(was); home(); time.sleep(60); per_round.append(pss()); check()
    if tilt: tilt.terminate()
    home(); time.sleep(60); any_look = pss(); now[0] = "end"; check()
    other = as_at_start(was) if setup in LOOK else {}; home(); time.sleep(60); last = pss(); check()
    reader.terminate(); log.close()
    if setup == "catcafe": sh(f"settings put global debug.force_rtl 0; setprop debug.force_rtl 0; am force-stop {P}")
    print(f"{setup}: {(time.time() - begin) / 60:.1f} min, {rounds} rounds, {sum(map(len, done.values()))} steps, seed {seed}; memory {first:.1f} MB at the start, {last:.1f} MB after a minute at rest in the look of the start ({100 * (last / first - 1) if first else 0:+.1f} %); {any_look:.1f} MB in the look it ended in{f'; settings that still differ: {other}' if other else ''}")
    print("memory after each whole round, same look, a minute at rest:", ", ".join(f"{m:.1f}" for m in per_round), "MB")
    print("steps:", ", ".join(f"{k} {len(v)}x" for k, v in sorted(done.items())))
    if missed: print("rows not found:", ", ".join(f"{a}: {b} {n}x" for (a, b), n in sorted(missed.items())))
    print("found:", len(found)); [print("  ", *f) for f in found]
if __name__ == "__main__": main()
