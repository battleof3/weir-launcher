#!/usr/bin/env python3
"""Cold starts of Home in the states of task 011 A1, on any build (release too), on a rooted emulator with nothing else running.

    tools/start_bench.py [-s serial] [-n runs] [-o out.json] apk [state ...]      (no state: all; "list" prints them)

A run: another app is in front, then one shell command stops the launcher and asks for Home. A run counts only if the process started
after Home was asked for; others are repeated and their number is printed. "Displayed" is the system's time for the first frame. "Home"
is the time from the launch until the launcher drew Home's content (its own log marker revealDraw): where that is later than the first
frame, the first frame was not Home yet. Two starts after a change of state are not counted, but for the states that are about them.
The widget state needs a widget chosen once by hand (settings, Home, Top area, Widget: the Clock app's Digital one) and its id from
settings.xml in /data/local/tmp/widget_id. Needs the sample apps, the test packs, and the notifier with its copies n1 to n4 (docs/BUILDING.md, "Start-up and memory").
"""
import json, os, re, statistics as st, subprocess, sys, time
HERE = os.path.dirname(os.path.abspath(__file__))
P = "dev.cleanroom.launcher"; D = f"/data/data/{P}"
LINE = "dev.cleanroom.testpack.light"; HUGE = "dev.cleanroom.testpack.huge"; BIG = "dev.cleanroom.testpack.big"
args = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); runs = 5; out = None
while args and args[0] in ("-s", "-n", "-o"):
    k, v, args = args[0], args[1], args[2:]
    if k == "-s": serial = v
    elif k == "-n": runs = int(v)
    else: out = v

def sh(c, t=60): return subprocess.run(["adb", "-s", serial, "shell", c], capture_output=True, text=True, timeout=t).stdout
def state(*a):
    if not any(x.startswith("swipe_down_v2=") for x in a): a = (*a, "swipe_down_v2=search")  # the scripts open search with a swipe down
    r = subprocess.run([HERE + "/state.py", "-s", serial, *a], capture_output=True, text=True)
    if r.returncode or r.stdout.strip(): print("  state:", r.stdout.strip(), r.stderr.strip()[-300:])
def notifier(c, sfx=""): sh(f"am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier{sfx}/dev.cleanroom.notifier.CmdReceiver {c} >/dev/null")
wall = [None]
def wallpaper(kind):
    if wall[0] == kind: return
    wall[0] = kind
    if ":" not in kind: notifier(f"--es cmd wallpaper --es kind {kind}"); time.sleep(2); return
    # A matching wallpaper as the launcher sets it: its rendered picture (files kept in /data/local/tmp/walls) and the launcher's own record.
    theme, name = kind.split(":")
    N = "/data/data/dev.cleanroom.notifier"
    sh(f"mkdir -p {N}/files; cp /data/local/tmp/walls/{theme}-{name}.png {N}/files/wallpaper.png; chown -R $(stat -c %u:%g {N}) {N}/files; restorecon -R {N}/files")
    notifier("--es cmd wallpaper --ez file true"); time.sleep(3)
    wid = re.search(r"User 0: id=(\d+)", sh("dumpsys wallpaper"))[1]
    f = f"{D}/shared_prefs/wallpaper_own.xml"
    sh(f"""echo '<map><string name="theme">{theme}</string><string name="wallpaper">{name}</string><int name="id" value="{wid}" /><int name="width" value="1080" /><int name="height" value="2400" /><int name="density" value="400" /></map>' > {f}; chown $(stat -c %u:%g {D}) {f}; chmod 660 {f}; restorecon {f}""")
def media(on):
    if on: sh("am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd play --es title Song --es artist Band --es art red --ez prevnext true")
    else: sh("am stopservice -n dev.cleanroom.notifier/.MediaService")
def previews(on):
    for s in ("", ".n1", ".n2", ".n3", ".n4"): notifier("--es cmd post --ei id 1 --es title Preview --es text Some_text" if on else "--es cmd cancelall", s)
def access(on): sh(f"cmd notification {'allow' if on else 'disallow'}_listener {P}/{P}.notif.LauncherNotificationListener")  # with it, the system restarts the process by itself: only where the state asks for it
NOTIFIERS = "dev.cleanroom.notifier,dev.cleanroom.notifier.n1,dev.cleanroom.notifier.n2,dev.cleanroom.notifier.n3,dev.cleanroom.notifier.n4"
def hours(dark):
    h = int(sh("date +%H")); a, b = (h - 2) % 24 * 60, (h + 6) % 24 * 60
    return (f"dark_from={a}", f"light_from={b}") if dark else (f"light_from={a}", f"dark_from={b}")
PLACE = ("weather_on=true", "weather_where=place", "weather_place=52.5200;13.4000;Berlin", "weather=1")
def look(theme, mode, *a, wp="busy", fav="9"): return lambda: (wallpaper(wp), state(f"theme={theme}", f"light_dark={theme}={mode}", f"fav={fav}", "top_content=clock", *a))
LP = (f"icons.pack={LINE}", "icons.match_theme=true")
samples = [f"dev.cleanroom.sample.s{i:02d}" for i in range(20, 30)]
def picks(n, pack=LINE): 
    names = ["ic_alarm", "ic_browser", "ic_clock", "ic_gallery", "ic_gear", "ic_mail", "ic_notes", "ic_phone", "ic_taxi", "ic_alarm"]
    return [f"pick.{samples[i]}={pack}:{names[i]}" for i in range(n)]
def everything(): wallpaper("clear_glass:beam-dark"); state("everything", "fav=9", *hours(True), *PLACE); media(True); previews(True)
S = {
    "1 default, untouched": lambda: (wallpaper("busy"), state()),
    "2 20 favorites": lambda: state("fav=20", "top_content=clock"),
    "3 nothing on top": lambda: state("fav=9", "top_content=nothing"),
    "3 clock, weather, agenda": lambda: state("fav=9", "top_content=clock_agenda", *PLACE),
    "3 widget": lambda: state("fav=9", "top_content=widget", "top_widget_provider=com.google.android.deskclock/com.android.alarmclock.DigitalAppWidgetProvider", f"top_widget_id={sh('cat /data/local/tmp/widget_id').strip() or -1}"),
    "4 previews and media": lambda: (state("notifications_on=true", "media_on_home=true", "top_content=clock", "fav=" + NOTIFIERS + ",com.android.settings,com.android.chrome"), media(True), previews(True)),
    **{f"5 clock {c}": (lambda c=c: state("light_dark=daylight_night=dark;default=dark", "fav=9", "top_content=clock", f"clock_layout={c}")) for c in ("standard", "big", "one_line", "analog", "glance")},
    **{f"5 size step {i}": (lambda i=i: state("light_dark=default=dark", "fav=9", "top_content=clock", f"size_step={i}")) for i in (0, 1, 3, 4)},
    **{f"5a large pack, {n}": (lambda m=m: state("top_content=clock", f"icons.pack={HUGE}", f"icons.match_theme={m}", "icons.uncovered=category",
        "fav=com.android.settings,com.android.chrome," + ",".join(samples[:5]) + ",dev.cleanroom.notifier.n1,dev.cleanroom.notifier.n2", *picks(2))) for n, m in (("matched", "true"), ("as drawn", "false"))},
    "5b Default light": look("default", "light", wp="white"),
    "5b Glass dark, everything on": everything,
    "5b Aero light": look("aero", "light", *LP, "accent=wallpaper1"),
    "5b Skeuomorphic dark": look("skeuomorphic", "dark", *LP, "clock_layout=big"),
    "5b Cat cafe light": look("cat_cafe", "light", *LP),
    "5b Paper light": look("paper", "light", "icon_plate=note", "note_color=mixed", "notes_random=true"),
    "5b Wallpaper tint dark": lambda: (wallpaper("busy"), state("theme=wallpaper_tint", "light_dark=wallpaper_tint=day_night", "day_times=sun", "fav=9", "top_content=clock", "weather_on=true",
        "weather_where=device", "device_place=" + ("0.00;%d.00" % ((12 - int(sh("date -u +%H")) + 12) % 24 * 15 - 180 if (12 - int(sh("date -u +%H")) + 12) % 24 * 15 - 180 >= -180 else 0)), "weather=1")),
    "5b Night, borrowed plate": lambda: (wallpaper("busy"), state("theme=night", "icon_plate=lens_ring", "top_content=clock", "fav=com.android.settings,com.android.chrome,dev.cleanroom.notifier," + ",".join(samples[:6]), *picks(10))),
    "5c look changed while away": None, "6 after a restart": None, "7 after an update": None,
}
OTHERS = {f"other {t} {m}": look(t, m, *LP) for t, m in (("aero", "dark"), ("clear_glass", "light"), ("glass", "dark"), ("glass", "light"), ("skeuomorphic", "light"),
    ("cat_cafe", "dark"), ("paper", "dark"), ("hive", "dark"), ("hive", "light"), ("wallpaper_tint", "light"), ("daylight", "light"), ("night", "dark"), ("pure_black", "dark"))}
OTHERS["other pure_black dark"] = look("pure_black", "dark", *LP)
ALL = {**S, **OTHERS}

def ms(t):
    m = re.fullmatch(r"(?:(\d+)s)?(\d+)ms", t); return int(m[1] or 0) * 1000 + int(m[2])
def parse(log, home=True):
    """(Displayed, Home drawn, process started after the request?) of the last launch in a log with epoch times."""
    asked = proc = shown = drawn = None
    for l in log.splitlines():
        m = re.match(r"\s*(\d+\.\d+)", l)
        if not m: continue
        t = float(m[1]) * 1000
        if "START u0" in l and "category.HOME" in l: asked = asked or t
        elif "Start proc" in l and f":{P}/" in l: proc = t
        elif "Displayed" in l and P + "/.HomeActivity" in l: shown = shown or (t, ms(re.search(r"\+((?:\d+s)?\d+ms)", l)[1]))
        elif "LauncherPerf" in l and l.rstrip().endswith("revealDraw"): drawn = drawn or t
    if not (proc and shown): return None
    begin = shown[0] - shown[1]
    if home and (asked is None or proc < asked): return None
    return shown[1], (drawn - begin) if drawn else None
START = f"am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 0.8; logcat -b all -c; cmd activity force-stop {P}; cmd activity start-activity -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null; for i in 1 2 3 4 5 6 7 8 9 10; do sleep 0.3; logcat -d -s ActivityTaskManager:I | grep -q 'Displayed {P}' && break; done; sleep 0.9; logcat -d -v epoch -b main,system -s ActivityTaskManager:I ActivityManager:I LauncherPerf:I"
waited = 0.0
def pressure():
    """How much of the last 10 s something on the host waited for a processor, in percent."""
    try: return float(re.search(r"some avg10=([\d.]+)", open("/proc/pressure/cpu").read())[1])
    except OSError: return 0.0
def quiet(limit=12, wait=6):
    """Other work on the host slows every start: wait for a quiet moment, but not forever."""
    global waited
    t = time.time()
    while pressure() > limit and time.time() - t < wait: time.sleep(1)
    waited += time.time() - t
    noise.append(pressure())
noise = []
def warm(n=2):
    for i in range(n): sh(START); time.sleep(3.0 if i == 0 else 1.5)

def measure(name, apk):
    access(name.startswith(("4", "5b Glass")))
    got, bad = [], 0
    def one(log):
        nonlocal bad
        r = parse(log)
        if r: got.append(r)
        else: bad += 1
    if name.startswith("5c"):
        wallpaper("busy"); state("theme=wallpaper_tint", "light_dark=wallpaper_tint=dark", "fav=9", "top_content=clock", *LP); warm()
        while len(got) < runs and bad < runs:
            state("keep=1", "light_dark=wallpaper_tint=" + ("light" if (len(got) + bad) % 2 == 0 else "dark")); (quiet(), one(sh(START))); time.sleep(2.5)
    elif name.startswith("7"):
        state("fav=9", "top_content=clock"); warm()
        while len(got) < runs and bad < runs:
            sh("am start -a android.settings.SETTINGS"); subprocess.run(["adb", "-s", serial, "install", "-r", "-d", "-g", apk], capture_output=True); time.sleep(1); (quiet(), one(sh(START))); time.sleep(2.5)
    elif name.startswith("6"):
        state("fav=9", "top_content=clock"); warm()
        while len(got) < runs and bad < runs:
            subprocess.run(["adb", "-s", serial, "reboot"]); time.sleep(8)
            for _ in range(120):
                try:
                    if subprocess.run(["adb", "-s", serial, "shell", "getprop sys.boot_completed"], capture_output=True, text=True, timeout=4).stdout.strip() == "1": break
                except subprocess.TimeoutExpired: pass
                time.sleep(0.5)
            time.sleep(12); log = subprocess.run(["adb", "-s", serial, "shell", "logcat -d -v epoch -b main,system -s ActivityTaskManager:I ActivityManager:I LauncherPerf:I"], capture_output=True, text=True).stdout
            subprocess.run(["adb", "-s", serial, "root"], capture_output=True); time.sleep(2)
            # Timed from the process's own start: with a lock screen or a setup step in front, the launch waited for that.
            t0 = d = None
            for l in log.splitlines():
                m = re.match(r"\s*(\d+\.\d+)", l)
                if m and "Start proc" in l and f":{P}/" in l and t0 is None: t0 = float(m[1]) * 1000
                if m and "Displayed" in l and P + "/.HomeActivity" in l and d is None: d = float(m[1]) * 1000
            draw = next((float(re.match(r"\s*(\d+\.\d+)", l)[1]) * 1000 for l in log.splitlines() if "LauncherPerf" in l and l.rstrip().endswith("revealDraw")), None)
            if t0 and d: got.append((d - t0, draw - t0 if draw else None))
            else: bad += 1
    else:
        ALL[name](); warm()
        while len(got) < runs and bad < 2 * runs: (quiet(), one(sh(START)))
        if name.startswith(("4", "5b Glass")): media(False); previews(False)
    return got, bad

if args[:1] == ["list"] and __name__ == "__main__": print("\n".join(ALL)); sys.exit()
def main():
    apk = args[0]; want = args[1:]
    names = [n for n in (S if not want else ALL) if not want or any(n.startswith(w) for w in want)]
    if apk != "-":
        r = subprocess.run(["adb", "-s", serial, "install", "-r", "-d", "-g", apk], capture_output=True, text=True)
        if "Success" not in r.stdout: sys.exit(r.stdout + r.stderr)
    sh(f"settings put system screen_off_timeout 1800000; svc power stayon true; cmd role add-role-holder android.app.role.HOME {P}; appops set {P} GET_USAGE_STATS allow; am start -n {P}/.HomeActivity >/dev/null; sleep 2")
    res = json.load(open(out)) if out and os.path.exists(out) else {}
    print(f"host load {os.getloadavg()[0]:.1f}, {sh('getprop ro.boot.hardware.egl').strip() or 'software GPU'}", flush=True)
    for n in names:
        noise.clear(); got, bad = measure(n, apk); busy = st.median(noise) if noise else 0
        d = [g[0] for g in got]; h = [g[1] for g in got if g[1] is not None]
        if d: print(f"{n:32} Displayed {st.median(d):6.0f} ({min(d):.0f}-{max(d):.0f})   Home {st.median(h) if h else float('nan'):6.0f} ({min(h, default=0):.0f}-{max(h, default=0):.0f})   n={len(d)} repeated {bad} load {os.getloadavg()[0]:.1f} pressure {busy:.0f} %", flush=True)
        else: print(f"{n:32} no valid run, {bad} tried", flush=True)
        res[n] = {"displayed": d, "home": h, "repeated": bad, "load": os.getloadavg()[0], "pressure": busy}
        if out: json.dump(res, open(out, "w"))

if __name__ == "__main__": main()
