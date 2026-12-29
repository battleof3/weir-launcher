#!/usr/bin/env python3
"""The scripted session of task 011 B1 and T5 (answer 019): every surface of the launcher in one process, on any build (release too).

    tools/session.py [-s serial] [-m minutes] [-w warm-up rounds] [-r seed] [-l logfile] [-c file.json] [-x extra rounds] default|everything|catcafe|keep [only-step ...]

default: the untouched settings with nine favorites, weather off, the Icons screen left out. everything: the setup of task 011 with media,
notifications and a moving sensor. catcafe: Cat cafe light, strip on the left, right-to-left forced. keep: the settings as they are.
A round has every step once, shuffled by the seed. What has more choices than a round has steps (themes, companions, top area, clock layouts,
plates, plate shapes, note colors) takes turns and is counted only when the launcher stored the choice.

Without -m the session is the one of T5: a warm-up of at least four whole rounds that goes on until everything of B1's list was done, then five
more rounds. After the warm-up's last round and after each later one, every setting is put back in the running process as it was at the start,
with the wallpaper, media and notifications; the phone lies still for a minute on Home; then memory is read. Between 5 and 10 % growth there are
three more rounds. The state is kept after every round in the log file's name plus .json: where the script itself
stopped, -c with that file goes on in the same process of the launcher. With -m it runs for that many minutes and reads memory after every round.
-x adds rounds with readings after the end; they do not change the result.
-n makes a session of that many rounds, with memory read after every one. -t true: music plays all the time, and every four seconds the track
changes, with its texts and a picture of another shape (task 019).
After every step the script looks for a crash, an "isn't responding" report or window, a missing focused window and a process that is gone or new
(then the system's exit record is printed). All of them are printed with the step they came in. The launcher's own log goes to the log file, for
the privacy check. Needs a rooted emulator with what tools/start_bench.py needs; nothing is installed or removed.
"""
import glob, html, json, os, random, re, statistics as st, subprocess, sys, time
import importlib.util
HERE = os.path.dirname(os.path.abspath(__file__))
args = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); minutes = None; warm_rounds = 4; seed = 1; more = 0; fixed = 0; tracks = False; logname = resume = None
while args and args[0] in ("-s", "-m", "-w", "-r", "-l", "-c", "-x", "-n", "-t"):
    k, v, args = args[0], args[1], args[2:]
    if k == "-s": serial = v
    elif k == "-m": minutes = float(v)
    elif k == "-w": warm_rounds = int(v)
    elif k == "-r": seed = int(v)
    elif k == "-c": resume = v
    elif k == "-x": more = int(v)
    elif k == "-n": fixed = int(v)
    elif k == "-t": tracks = v == "true"
    else: logname = v
setup, only = (args or ["default"])[0], args[1:]; logname = logname or f"/tmp/session-{setup}.log"
sys.argv = ["start_bench.py", "-s", serial]; sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location("start_bench", HERE + "/start_bench.py"); B = importlib.util.module_from_spec(spec); spec.loader.exec_module(B)
P, sh = B.P, B.sh
if tracks:
    plain = B.media
    def playing(on):
        plain(True); sh("am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd play --ez cycle true")
    B.media = playing  # the steps that turn it off leave it on
    def changing(): return subprocess.Popen(["adb", "-s", serial, "shell", "while true; do am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd next >/dev/null 2>&1; sleep 4; done"], stdout=subprocess.DEVNULL)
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
    return [(html.unescape(m[1] or m[3]), m[2], [int(v) for v in m.groups()[3:]]) for m in re.finditer(r'text="([^"]*)"[^>]*?package="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', x)]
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
# What opens other apps or the network, and what no later step could put back (hours, calendars, favorites).
AVOID = re.compile(r"(?i)earlier|later|fixed hours|sunrise|favou?rite|calendar|agenda range|gestures|download|install|f-droid|uninstall|app info|github|http|remove all|clear|call|open settings|open system|allow|system settings|source code|licen[sc]e|privacy|place\b|height")
def front(): return sh("dumpsys window displays | grep mCurrentFocus")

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

# What the launcher has stored, and where each setting is on the screens: the steps choose by it, and the readings start from it.
def texts(where): return {m[1]: re.sub(r"\\u([0-9a-fA-F]{4})", lambda u: chr(int(u[1], 16)), html.unescape(m[2])).replace("\\'", "'").replace('\\"', '"') for f in sorted(glob.glob(HERE + f"/../app/src/main/res/{where}/strings*.xml")) for m in re.finditer(r'<string name="(\w+)"[^>]*>([^<]*)</string>', open(f, encoding="utf-8").read())}
LOCALE = (sh("settings get system system_locales").strip().split(",")[0].replace("null", "") or sh("getprop persist.sys.locale").strip() or "en-US").split("-")
RES = texts("values") | (texts("values-en-rGB") if LOCALE[0] == "en" and LOCALE[-1] != "US" else {})  # as the phone shows them: English outside the US takes the British ones
def prefs(name):
    x = sh(f"cat /data/data/{P}/shared_prefs/{name}.xml 2>/dev/null")
    return {m[1]: html.unescape(m[2] if m[2] is not None else m[3] or "") for m in re.finditer(r'<\w+ name="([^"]+)"(?: value="([^"]*)" ?/>|>([^<]*)</string>)', x)}
A, H, C, L, DOTS, N, S_ = "Appearance", "Home", "Clock, weather and agenda", "App list and letter strip", "Dot button", "Notifications", "Search"
def ids(**k): return {i: RES[r] for i, r in k.items()}
PLATE = {"": "The theme's own", **{i: RES["plate_" + r] for i, r in dict(none="none", disc="disc", outline="outline", frosted="frosted", note="note", lens_ring="lens", gloss_orb="orb", beveled_tile="tile", hexagon_cell="cell", eared_tile="eared").items()}}
SHAPE = {"": "The theme's own", **{i: RES["shape_" + i] for i in ("circle", "squircle", "square", "hexagon")}}
NOTE = {"": RES["note_paper"], "yellow": RES["note_yellow"], "mixed": RES["note_mixed"]}
COMP = {"": "Off", "own": "The theme's own", **{i: RES["companion_" + i] for i in ("bee", "pencil", "bubble", "needle", "paw", "sun", "cat", "moon", "kite", "spark")}}
CHOICE = {  # stored name: (file, category, row, {stored value: option}, the value while nothing is stored)
    "accent": ("settings", A, "Accent color", {"": "The theme's own", **{r[7:]: v for r, v in RES.items() if re.fullmatch(r"accent_(blue|teal|green|amber|orange|red|pink|purple|terracotta|rust|ochre|wheat|olive|moss|clay|umber|white|silver|gray|graphite|black)", r)}}, ""),
    "size_step": ("settings", A, "Size", {str(i): RES[f"setting_size_{i}"] for i in range(5)}, "2"),
    "icon_plate": ("settings", A, "Icon plate", PLATE, ""), "icon_plate_shape": ("settings", A, "Icon plate shape", SHAPE, ""),
    "note_color": ("settings", A, "Note color", NOTE, ""),
    "parallax_tilt_full": ("settings", A, "Tilt strength", {"false": "Subtle", "true": "Full"}, "false"),
    "top_content": ("settings", H, "Top area", ids(nothing="setting_top_nothing", clock="setting_top_clock", clock_agenda="setting_top_clock_agenda", widget="setting_top_widget"), "nothing"),
    "swipe_down_v2": ("settings", H, "Swipe down on Home", ids(search="setting_swipe_search", shade="setting_swipe_shade"), "shade"),
    "clock_layout": ("settings", C, "Clock layout", dict(standard="Standard", big="Big", one_line="One line", analog="Analog", glance="Glance"), "standard"),
    "clock_align": ("settings", C, RES["setting_clock_look"], ids(own="clock_align_own", left="clock_align_left", center="clock_align_center", right="clock_align_right"), "own"),
    "weather_where": ("settings", C, "Weather location", ids(place="weather_where_place", device="weather_where_device"), "place"),
    "weather_tap": ("settings", C, "Tapping the weather", ids(auto="weather_tap_auto", app="weather_tap_app", card="weather_tap_card"), "auto"),
    "temp_unit": ("settings", C, "Temperature unit", ids(auto="weather_unit_auto", c="weather_unit_c", f="weather_unit_f"), "auto"),
    "most_used_first": ("settings", L, RES["setting_order"], {"false": RES["setting_order_alpha"], "true": RES["setting_order_used"]}, "false"),
    "applist_preview": ("settings", L, RES["setting_applist_preview"], ids(full="setting_applist_preview_full", indicator="setting_applist_preview_indicator"), "full"),
    "strip_shown_on_home": ("settings", L, "Letter strip on Home", {"true": RES["setting_strip_shown"], "false": RES["setting_strip_hidden"]}, "true"),
    "strip_left": ("settings", L, "Letter strip side", {"false": "Right", "true": "Left"}, "false"),
    "strip_companion": ("settings", L, "Strip companion", COMP, ""),
    "dot_position": ("settings", DOTS, "Dot button position", ids(right="setting_dot_position_right", left="setting_dot_position_left", strip="setting_dot_position_strip"), "right"),
    "group_preview": ("settings", N, RES["setting_group_preview"], ids(summary="setting_group_preview_summary", newest="setting_group_preview_newest", oldest="setting_group_preview_oldest"), "summary"),
    "web_target": ("settings", S_, "Web searches go to", ids(browser="setting_web_target_browser", google="setting_web_target_google"), "browser"),
    "result_density": ("settings", S_, "Result density", ids(fewest="setting_density_fewest", standard="setting_density_standard", most="setting_density_most"), "standard"),
    "match_theme": ("icons", A, "Icon color", {"false": RES["setting_icon_color_pack"], "true": RES["setting_icon_color_theme"]}, "false"),
    "uncovered": ("icons", A, RES["setting_uncovered"], ids(own="setting_uncovered_own", mono="setting_uncovered_mono", gray="setting_uncovered_gray", category="setting_uncovered_category"), "category"),
}
SWITCH = {  # stored name: (file, category, row, the value while nothing is stored); a tap turns it over
    "home_opens_search": (H, "setting_home_search", "true"), "media_on_home": (H, "setting_media", "true"),
    "weather_on": (C, "weather_show", "false"), "clock_show_alarm": (C, "setting_show_alarm", "false"), "clock_show_battery": (C, "setting_show_battery", "false"),
    "clock_show_steps": (C, "setting_show_steps", "false"), "clock_show_screen_time": (C, "setting_show_screen_time", "false"),
    "applist_swipes": (L, "setting_applist_swipes", "false"), "springy_list_ends": (L, "setting_springy", "true"), "strip_both_edges": (L, "setting_both_edges", "true"),
    "scrub_only_section": (L, "setting_scrub_only", "true"), "strip_companion_animate": (L, "setting_companion_animate", "true"), "strip_companion_follow": (L, "setting_companion_follow", "true"),
    "dot_shown": (DOTS, "setting_dot_show", "true"), "notifications_on": (N, "setting_notif", "false"), "notifications_hide_text": (N, "setting_notif_hide", "false"),
    "notif_last_messages": (N, "setting_notif_last", "false"), "notif_call_progress": (N, "setting_call_progress", "false"),
    "search_contacts_v2": (S_, "setting_contacts", "true"), "search_settings": (S_, "setting_device_settings", "true"), "search_messages": (S_, "setting_messages", "false"),
    "web_search_row": (S_, "setting_web", "true"), "store_row": (S_, "setting_store_row", "true"), "parallax_tilt": (A, "setting_parallax_tilt", "false"),
}
MODES = {"light": "Light", "dark": "Dark", "system": "Follow the system", "day_night": "Day and night"}
covered = set()
def value(k):
    if k in SWITCH: return prefs("settings").get(k, SWITCH[k][2])
    return prefs(CHOICE[k][0]).get(k, CHOICE[k][4])
def accent_name(v):
    """An accent from the wallpaper is named by its place and their number ("From the wallpaper, 1 of 3"), so it is read from the screen."""
    begins = RES["accent_wallpaper_n"].split("%")[0] + v[-1]
    for _ in range(4):
        hit = [t for t, _, _ in nodes() if t.startswith(begins)]
        if hit: return hit[0]
        swipe(540, 1800, 540, 1300, 250, 0.4)
    return begins
def choose(k, v):
    """Chooses [v] for the setting [k] on its screen, unless it is stored already; True when the launcher stored it."""
    if value(k) != v:
        if k in SWITCH: settings(SWITCH[k][0]); press(RES[SWITCH[k][1]], 6)
        else: settings(CHOICE[k][1]); press(CHOICE[k][2], 6); press(CHOICE[k][3].get(v) or accent_name(v), 6)
        time.sleep(0.4)
    ok = value(k) == v
    if ok: covered.add(f"{k}={v}")
    else: missed[(now[0], f"{k}={v}")] = missed.get((now[0], f"{k}={v}"), 0) + 1
    return ok
turns = {}
def following(name, values):
    """The next of [values]: the turn goes on from round to round."""
    turns[name] = turns.get(name, -1) + 1; return values[turns[name] % len(values)]
def mode_of(p, t): return dict(x.split("=") for x in p.get("light_dark", "").split(";") if "=" in x).get(KEYS.get(t, t), "dark" if t == "default" else "")
KEYS = {"daylight": "daylight_night", "night": "daylight_night"}
THEME = {"default": "Default", "daylight": "Daylight", "night": "Night", "pure_black": "Pure black", "wallpaper_tint": "Wallpaper tint", "paper": "Paper", "glass": "Frosted glass", "clear_glass": "Glass", "aero": "Aero", "skeuomorphic": "Skeuomorphic", "hive": "Hive", "cat_cafe": "Cat café"}
def set_theme(t):
    settings("Appearance"); press("Theme"); press(THEME[t]); time.sleep(0.4)
def theme():
    """The next theme, in both variants, looked at on Home and in the list."""
    t = following("theme", list(THEME)); set_theme(t)
    for v in ("light", "dark"):
        light_dark(MODES[v]); p = prefs("settings"); got = p.get("theme", "default")
        if KEYS.get(got, got) == KEYS.get(t, t) and mode_of(p, t) == v: covered.add(f"theme={t}, {v}")
        else: missed[(now[0], f"theme={t}, {v}")] = missed.get((now[0], f"theme={t}, {v}"), 0) + 1
        home(); swipe(STRIP, 1100, STRIP, 1900, 700); swipe(540, 1700, 540, 700, 120)
def flips():
    def mode(): p = prefs("settings"); return mode_of(p, p.get("theme", "default"))
    home(); a = mode(); swipe(DOT[0], DOT[1], DOT[0], DOT[1] - 500, 120, 1.0); b = mode(); swipe(DOT[0], DOT[1], DOT[0], DOT[1] - 500, 120)
    if a != b: covered.add("flip by the dot button")
    a = mode()
    sh("cmd statusbar expand-settings"); time.sleep(0.8); sh(f"cmd statusbar click-tile {P}/.tile.FlipTileService"); time.sleep(1.2); sh("cmd statusbar collapse"); time.sleep(0.4)
    if mode() != a: covered.add("flip by the tile")
    sh(f"cmd statusbar click-tile {P}/.tile.FlipTileService")
def by_time(): light_dark("Day and night"); home(); sh("cmd alarm set-time $(( ($(date +%s) + 43200) * 1000 ))"); time.sleep(1.5); sh("cmd alarm set-time $(( ($(date +%s) - 43200) * 1000 ))"); time.sleep(1)
def strip(): home(); [swipe(STRIP, R.randint(1100, 1950), STRIP + R.choice((-60, 0, 0)), R.randint(450, 1950), R.randint(100, 1500), 0.3) for _ in range(6)]
def app_list():
    home(); tap(STRIP, R.randint(1150, 1950)); [swipe(540, 1800, 540, 500, R.choice((80, 150, 300)), 0.4) for _ in range(5)]; swipe(540, 1700, 540, 700, 500); [swipe(540, 700, 540, 1900, 100, 0.4) for _ in range(3)]
def launch(): home(); tap(STRIP, R.randint(1150, 1950)); tap(400, R.randint(600, 1600), 1.0); home(); tap(400, R.randint(1400, 2000), 1.0)
def typed(w):
    sh(f"input text {w}"); time.sleep(1.0); t = [x for x, p, _ in nodes() if p == P]; swipe(540, 1100, 540, 500, 200, 0.3); swipe(540, 500, 540, 900, 200, 0.3)
    sh("input keyevent 67 67 67 67 67 67 67 67 67 67"); return t
SOURCES = {"contacts": (RES["search_section_contacts"], ("ann", "ma")), "device settings": (RES["search_section_settings"], ("display", "wifi")),
    "messages": (RES["search_section_messages"], ("berlin", "ma")), "web": ("Search the web for", ("wifi", "zzz")), "app store": ("Search the app store", ("zzz", "qqxx"))}
def search():
    choose("swipe_down_v2", "search"); home(); swipe(540, 700, 540, 1300, 120)
    for w in R.sample(["alarm", "wifi", "ma", "no%stes", "zzz", "display", "1", "ann", "berlin"], 3): typed(w)
    key(4); key(4)
def sources():
    """Every search source on, and a word that finds something in each."""
    for k in ("search_contacts_v2", "search_settings", "search_messages", "web_search_row", "store_row"): choose(k, "true")
    choose("swipe_down_v2", "search"); home(); swipe(540, 700, 540, 1300, 120)
    for name, (heading, words) in SOURCES.items():
        if any(heading.lower() in x.lower() for w in words for x in typed(w)): covered.add("source " + name)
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
WIDGET = ("Digital", "Digital clock")
def widget():
    """The widget as top area content: a stored one, or the Clock app's digital one from the list."""
    if value("top_content") == "widget": return True
    sh(f"cmd appwidget grantbind --package {P} --user 0"); settings(H); press("Top area"); press("Widget"); time.sleep(1); press("Clock", 4, 1.5)  # apps first, their widgets below
    if value("top_content") != "widget":
        for w in WIDGET:
            if any(t == w for t, _, _ in nodes()): press(w, 3, 1.5)
            if "AllowBind" in front(): press("Create", 1, 1.5)  # the system's own question
            if "WidgetConfig" in front(): press("Solid", 1, 1.5)  # the clock's own one
            if value("top_content") == "widget": break
    ok = value("top_content") == "widget"
    if ok: covered.add("top_content=widget")
    else: missed[(now[0], "top_content=widget")] = missed.get((now[0], "top_content=widget"), 0) + 1
    return ok
def top():
    for _ in range(2):
        t = following("top", ["clock", "widget", "nothing", "clock_agenda"])
        widget() if t == "widget" else choose("top_content", t)
        home(); time.sleep(0.5); tap(300, 300, 1.0); home(); swipe(540, 350, 540, 350, 900, 1.0)
    choose("top_content", R.choice(("clock", "clock_agenda")))
    for _ in range(2): choose("clock_layout", following("clock", list(CHOICE["clock_layout"][3]))); home(); tap(300, 300, 1.0); home()
    if value("clock_layout") != "glance": choose("clock_align", following("align", ["center", "right", "left", "own"])); home()
def sizes(): choose("size_step", following("size", ["0", "3", "4", "1"])); home(); strip(); choose("size_step", "2"); home()
def agenda(): home(); tap(300, 620, 0.8); swipe(540, 1700, 540, 700); swipe(540, 700, 540, 1900, 150); key(4)
def media(): B.media(True); time.sleep(1); home(); [tap(x, 700, 0.3) for x in (600, 750, 900)]; swipe(300, 700, 900, 700); home(); B.media(False)
def wallpaper():
    settings("Appearance")
    if not any(t == "Matching wallpaper" for t, _, _ in nodes()): set_theme("hive"); settings("Appearance")  # not every theme has one
    press("Matching wallpaper"); time.sleep(1.5); tap(540, 1200, 1.5); was = prefs("wallpaper_own").get("id")
    if press(RES["wallpaper_home"], 1) and press(RES["wallpaper_set"], 1, 4.0) and prefs("wallpaper_own").get("id") != was: covered.add("matching wallpaper set")
    key(4)
    B.wall[0] = None; B.wallpaper(R.choice(("busy", "white", "black"))); home()
def look_twice(): home(); swipe(STRIP, 1100, STRIP, 1900, 500); swipe(540, 1700, 540, 700, 120)
def notes():
    choose("icon_plate", "note")
    for c in ("yellow", "", "mixed"): choose("note_color", c); look_twice()
    settings(A); press("Note color", 6); press("Random", 2); [press("Shuffle", 2, 0.3) and covered.add("shuffle") for _ in range(3)]; home()
    settings(A); press("Note color", 6); press("Patterned", 2); home()
def plates():
    for _ in range(3): choose("icon_plate", following("plate", [k for k in PLATE if k != "note"])); look_twice()
    choose("icon_plate", R.choice(("disc", "outline", "frosted")))
    for _ in range(2): choose("icon_plate_shape", following("shape", list(SHAPE))); look_twice()
def icons():
    settings("Appearance"); press("Icons"); time.sleep(1); swipe(540, 1700, 540, 700); swipe(540, 700, 540, 1700)
    rows = [(t, b) for t, p, b in nodes() if t.startswith("Test ") or t == "System icons"]
    if rows: tap(*mid(R.choice(rows)[1]), 1.0)
    home()
def picked(): return sh(f"cat /data/data/{P}/files/chosen-icons.tsv 2>/dev/null").strip()
def chooser():
    """The icon chooser with a catalog: scrolled, an icon chosen for a favorite, and taken back."""
    was = picked(); home(); swipe(400, 1800, 400, 1800, 900, 0.6)
    if press("Change icon", 1):
        time.sleep(1); hit = [b for t, _, b in nodes() if re.match("Browse (Test Huge|Test Lines Light)", t)]
        if hit: tap(*mid(hit[0]), 1.5)
        [swipe(540, 1800, 540, 600, 100, 0.3) for _ in range(4)]; tap(540, 1000, 1.0)
        if picked() != was: covered.add("icon chosen")
    key(4); key(4); clear_picks(was)
def clear_picks(was):
    if picked() == was: return
    home(); swipe(400, 1800, 400, 1800, 900, 0.6); press("Change icon", 1); time.sleep(1); press(RES["chooser_clear"], 1, 1.0); key(4); key(4)
def motion():
    row = following("parallax", ("Parallax while scrolling", "Parallax with tilt")); kept = lambda: (prefs("settings").get("parallax_scroll_themes"), value("parallax_tilt")); was = kept()
    def turn():
        settings(A); press(row, 6); time.sleep(0.4); app_list()
        if kept() != was: covered.add(row.lower())
    movable(turn)
def movable(what):
    """Does [what] with something on the screen that can move: the parallax rows are off without (sticky notes always can)."""
    plate = value("icon_plate"); choose("icon_plate", "note"); what(); choose("icon_plate", plate)
def companion():
    choose("strip_companion", following("companion", [k for k in COMP if k] + [""])); home(); time.sleep(1.5)
    swipe(70 if left else 1010, 975, 400, 1300, 900); tap(400, 1300); swipe(400, 1300, 700, 700, 700)  # a new one waits at the strip's top
    swipe(STRIP, 1100, STRIP, 1950, 1200); tap(STRIP, 1200); swipe(STRIP, 1200, 540, 900, 900); swipe(540, 900, 300, 1200, 600); tap(STRIP, 1300); key(4)
def system(): sh("cmd uimode night yes"); time.sleep(1); sh("cmd uimode night no"); home(); sh("cmd power set-mode 1"); time.sleep(0.7); swipe(STRIP, 1100, STRIP, 1900, 600); sh("cmd power set-mode 0; settings put global animator_duration_scale 0"); strip(); sh("settings put global animator_duration_scale 1")
def lock(): key(223, 1.0); key(224, 0.6); sh("wm dismiss-keyguard"); time.sleep(0.8)
CATS = ["Appearance", "Home", "Clock, weather and agenda", "App list and letter strip", "Dot button", "Notifications", "Search", "About"]
STEPS = {"strip": strip, "app list": app_list, "launch": launch, "search": search, "panel": panel, "sheets": sheets, "sheet action": sheet_action, "dot": dot, "picker": picker, "top area": top,
    "size": sizes, "agenda": agenda, "media": media, "theme": theme, "theme 2": theme, "theme 3": theme, "flips": flips, "by the time": by_time, "wallpaper": wallpaper, "notes": notes, "plates": plates, "search sources": sources, "icons": icons, "chooser": chooser,
    "movement": motion, "companion": companion, "companion 2": companion, "companion 3": companion, "system": system, "lock": lock, **{f"settings: {c}": (lambda c=c: crawl(c)) for c in CATS}}
if setup == "default":  # T17 with weather off: no Icons screen in this run, and Search's web row and weather stay alone
    for k in ("icons", "settings: Appearance", "settings: Clock, weather and agenda"): STEPS.pop(k)
    AVOID = re.compile(AVOID.pattern + "|icon|arcticons|weather")  # each of these leads to a screen that may ask the network
if only: STEPS = {k: v for k, v in STEPS.items() if any(k.startswith(o) for o in only)}

WANT = {f"theme={t}, {v}" for t in THEME for v in ("light", "dark")} | {f"strip_companion={k}" for k in COMP if k} | {f"top_content={k}" for k in CHOICE["top_content"][3]} \
    | {f"clock_layout={k}" for k in CHOICE["clock_layout"][3]} | {f"icon_plate={k}" for k in PLATE if k} | {f"icon_plate_shape={k}" for k in SHAPE if k} | {f"note_color={k}" for k in ("yellow", "mixed")} \
    | {f"source {k}" for k in SOURCES} | {f"size_step={i}" for i in "0134"} | {"shuffle", "icon chosen", "parallax while scrolling", "parallax with tilt", "matching wallpaper set", "flip by the dot button", "flip by the tile"}
def pid(): return sh(f"pidof {P}").strip()
def pss(whole=False):
    x = sh(f"dumpsys meminfo {P}"); m = re.search(r"TOTAL PSS:\s*(\d+)", x)
    if not whole: return int(m[1]) / 1024 if m else 0
    part = {k: int((re.search(rf"^\s*{k}:\s*(\d+)", x, re.M) or [0, 0])[1]) / 1024 for k in ("Java Heap", "Native Heap", "Graphics")}
    n = re.search(r"^\s*Native Heap\s+((?:\d+\s+)+)", x, re.M)  # last three columns: size of the heap, in use, free
    if n: part["native in use"] = int(n[1].split()[-2]) / 1024
    return (int(m[1]) / 1024 if m else 0), part
seen_pid = [None]; bad = re.compile(r"am_crash|am_anr")
def exit_record(): return " ".join(sh(f"dumpsys activity exit-info {P}").split("ApplicationExitInfo #1")[0].split())[-420:]
def check():
    ev = sh("logcat -d -b events -v time; logcat -b events -c")
    for l in ev.splitlines():
        if bad.search(l) and (P in l): note(l[-220:])
    p = pid()
    if not p: time.sleep(1); p = pid()
    if not p: note("the launcher's process is gone")
    elif seen_pid[0] and p != seen_pid[0]: note(f"the process changed ({'; '.join(l[-120:] for l in ev.splitlines() if ('am_kill' in l or 'am_proc_died' in l) and P in l) or 'no reason in the log'}); {exit_record()}")
    seen_pid[0] = p or seen_pid[0]
    f = front()
    if "Resolver" in f: note("the system asks which Home app to use (it does after a crash)"); sh(f"input keyevent 4; cmd role add-role-holder android.app.role.HOME {P}")
    if "Not Responding" in f: note("isn't responding: " + f.strip()[-120:]); key(4)
    elif "mCurrentFocus=null" in f:
        time.sleep(1.5)
        if "mCurrentFocus=null" in front(): note("no focused window for 1.5 s")

WALL = {"everything": "clear_glass:beam-dark"}
SKIP = {"default": ("match_theme", "uncovered")}.get(setup, ())  # rows beside the Icons row, never touched in that session
def stored():
    """Every setting that a step or a random tap can change."""
    a, i = prefs("settings"), prefs("icons"); t = a.get("theme", "default")
    v = {k: (a if c[0] == "settings" else i).get(k, c[4]) for k, c in CHOICE.items() if k not in SKIP} | {k: a.get(k, c[2]) for k, c in SWITCH.items()}
    return v | {"theme": t, "mode": mode_of(a, t) or "system", "parallax here": str(KEYS.get(t, t) in a.get("parallax_scroll_themes", "").split(",")).lower(), "pack": i.get("pack", ""), "chosen icons": picked(),
        "favorites": sh(f"sqlite3 /data/data/{P}/databases/launcher.db 'SELECT * FROM favourites'").strip(), "height": a.get("top_height_dp", "-1")}
def differ(was): n = stored(); return {k: (was[k], n[k]) for k in was if was[k] != n[k]}
def as_at_start(was):
    """Every setting as at the start, by the settings screens in the running process: memory is compared like with like. What still differs is returned."""
    B.wall[0] = None; B.wallpaper(WALL.get(setup, "busy")); time.sleep(1)  # first: accents may come from it
    for attempt in range(3):
        d = differ(was)
        if not d: break
        if "theme" in d or "mode" in d:
            set_theme(was["theme"]); light_dark(MODES[was["mode"] or "system"])
        if "pack" in d and setup != "default":
            settings(A); press("Icons", 6); time.sleep(1); press({"": "System icons", B.LINE: "Test Lines Light"}.get(was["pack"], was["pack"]), 3, 1.5)
        d = differ(was)
        if d.get("icon_plate") or "note_color" in d:  # the color's row is there only with notes in use
            if "note_color" in d: choose("icon_plate", "note"); choose("note_color", was["note_color"])
            choose("icon_plate", was["icon_plate"])
        if "icon_plate_shape" in d and value("icon_plate") in ("none", ""): choose("icon_plate", "disc"); choose("icon_plate_shape", was["icon_plate_shape"]); choose("icon_plate", was["icon_plate"])
        if "parallax_tilt_full" in d: choose("parallax_tilt", "true"); choose("parallax_tilt_full", was["parallax_tilt_full"])
        if any(k in d for k in ("strip_companion_animate", "strip_companion_follow")) and not value("strip_companion"): choose("strip_companion", "cat")
        for k in [k for k in d if k in SWITCH] + [k for k in d if k in CHOICE and k not in ("icon_plate", "note_color", "icon_plate_shape", "parallax_tilt_full")]:
            if k == "top_content" and was[k] == "widget": widget()
            elif value(k) != was[k]: choose(k, was[k])
        if value("parallax_tilt") != was["parallax_tilt"]: movable(lambda: choose("parallax_tilt", was["parallax_tilt"]))
        for k in ("strip_companion", "icon_plate"):
            if value(k) != was[k]: choose(k, was[k])
        if stored()["parallax here"] != was["parallax here"]: movable(lambda: (settings(A), press("Parallax while scrolling", 6)))
        if "chosen icons" in d: clear_picks(was["chosen icons"])
    B.media(False); B.previews(False)
    if setup == "everything": B.media(True); B.previews(True)
    key(4); key(4); return differ(was)

def main():
    sh(f"settings put system screen_off_timeout 1800000; svc power stayon true; input keyevent WAKEUP; wm dismiss-keyguard; cmd role add-role-holder android.app.role.HOME {P}")
    if not resume: home(); time.sleep(3)  # a fresh install makes its databases at its first start; the favorites are written into them
    if resume: pass
    elif setup == "default": B.access(False); B.wallpaper("busy"); B.state("fav=9", "dot.swipe_up=flip_light_dark")
    elif setup == "everything": B.access(True); B.everything(); B.state("keep=1", "dot.swipe_up=flip_light_dark", "dot.long_press=open_agenda")
    elif setup == "catcafe":
        B.access(True); B.wallpaper("busy"); B.state("theme=cat_cafe", "light_dark=cat_cafe=light", "strip_left=true", "notifications_on=true", "top_content=clock", "fav=9", "dot.swipe_up=flip_light_dark", *B.LP)
        sh(f"settings put global debug.force_rtl 1; setprop debug.force_rtl 1; am force-stop {P}")
    home(); time.sleep(5)
    uid = sh(f"stat -c %u /data/data/{P}").strip()
    sh("logcat -b all -c"); log = open(logname, "a" if resume else "w"); reader = subprocess.Popen(["adb", "-s", serial, "logcat", "-v", "threadtime", "--uid", uid], stdout=log)
    def turning(): return subprocess.Popen([HERE + "/tilt_sensors.sh", "3600"], env={**os.environ, "ANDROID_SERIAL": serial}, stdout=subprocess.DEVNULL) if setup == "everything" else None
    sh(f"cmd statusbar add-tile {P}/.tile.FlipTileService"); sh("settings put global animator_duration_scale 1")
    if resume:
        k = json.load(open(resume)); was, begin, rounds, lengths, readings = k["was"], k["begin"], k["rounds"], k["lengths"], [tuple(x) for x in k["readings"]]
        covered.update(k["covered"]); turns.update(k["turns"]); seen_pid[0] = readings[0][2]; print(f"  goes on after round {rounds}, process {pid()}", flush=True); check()
    else:
        B.warm(2); home(); time.sleep(60); was = stored(); begin = time.time(); seen_pid[0] = pid(); rounds = 0; readings = []; lengths = []
        print(f"  {len(was['favorites'].splitlines())} favorites, theme {was['theme']} {was['mode']}, top area {was['top_content']}", flush=True)
        assert setup == "keep" or len(was["favorites"].splitlines()) == 9, "nine favorites expected"
    def keep(): json.dump(dict(was=was, begin=begin, rounds=rounds, lengths=lengths, readings=readings, covered=sorted(covered), turns=turns), open(logname + ".json", "w"))
    def read(what):
        now[0] = "reading"; left_over = as_at_start(was) if what != "start" else {}; home(); time.sleep(60); total, part = pss(True); check()
        readings.append((what, total, seen_pid[0])); keep()
        print(f"  {time.strftime('%H:%M:%S')} {what}: {total:.1f} MB, process {seen_pid[0]}; " + ", ".join(f"{k} {v:.1f}" for k, v in part.items()) + (f"; still different: {left_over}" if left_over else ""), flush=True)
    def one_round():
        nonlocal rounds
        order = list(STEPS); R.shuffle(order); rounds += 1; t0 = time.time(); tilt = turning()
        for s in order:
            if minutes and rounds > 1 and time.time() - begin > minutes * 60: break
            now[0] = s; t = time.time()
            try: STEPS[s]()
            except subprocess.TimeoutExpired: note("the device did not answer for a minute")
            check(); done.setdefault(s, []).append(time.time() - t)
        if tilt: subprocess.run(["pkill", "-P", str(tilt.pid)]); tilt.terminate(); tilt.wait(); subprocess.run(["adb", "-s", serial, "emu", "sensor", "set", "acceleration", "0:4.905:8.496"], capture_output=True)  # the phone lies still for the reading
        lengths.append((time.time() - t0) / 60); print(f"  {time.strftime('%H:%M:%S')} round {rounds}: {lengths[-1]:.1f} min, {len(WANT & covered)} of {len(WANT)} on the list done", flush=True); keep()
    turner = changing() if tracks else None
    if not readings: read("start")
    growth = None
    if fixed:
        while rounds < fixed: one_round(); read(f"round {rounds}")
    elif minutes:
        while not rounds or time.time() - begin < minutes * 60: one_round(); read(f"round {rounds}")
    else:
        while rounds < warm_rounds or (WANT - covered and rounds < 2 * warm_rounds): one_round()
        if len(readings) == 1: read(f"warm-up, round {rounds}")
        while len(readings) < 7: one_round(); read(f"round {rounds}")
        v = [r[1] for r in readings[1:]]; growth = [st.median(v[3:6]) / st.median(v[:3]) - 1]
        if 0.05 < growth[0] <= 0.10:
            for _ in range(3): one_round(); read(f"round {rounds}")
            v = [r[1] for r in readings[1:]]; growth.append(st.median(v[6:9]) / st.median(v[3:6]) - 1)
    for _ in range(more): one_round(); read(f"round {rounds}, after the end")
    reader.terminate(); log.close()
    if turner: turner.terminate(); sh("am stopservice -n dev.cleanroom.notifier/.MediaService")
    if setup == "catcafe": sh(f"settings put global debug.force_rtl 0; setprop debug.force_rtl 0; am force-stop {P}")
    print(f"{setup}: {(time.time() - begin) / 60:.1f} min, {rounds} rounds (longest {max(lengths):.1f} min), {sum(map(len, done.values()))} steps, seed {seed}")
    print("readings (MB):", ", ".join(f"{w} {m:.1f} (process {p})" for w, m, p in readings))
    if growth: print("T5:", ", ".join(f"{100 * g:+.1f} %" for g in growth), "->", "met" if growth[-1] <= 0.05 and growth[0] <= 0.10 and len({p for _, _, p in readings}) == 1 else "NOT met")
    print("on B1's list, not done:", ", ".join(sorted(WANT - covered)) or "nothing")
    print("steps:", ", ".join(f"{k} {len(v)}x" for k, v in sorted(done.items())))
    if missed: print("rows not found:", ", ".join(f"{a}: {b} {n}x" for (a, b), n in sorted(missed.items())))
    print("found:", len(found)); [print("  ", *f) for f in found]
if __name__ == "__main__": main()
