#!/usr/bin/env python3
"""Puts the launcher into a named or spelled-out state on a rooted emulator, on any build (release too): settings, favorites, dot button.

    tools/state.py [-s serial] [preset ...] [key=value ...]

Keys are the launcher's own setting names (data/Stores.kt); a key not given keeps its default. Special keys:
    fav=9 | fav=pkg,pkg    favorites: a number of installed apps, or these packages
    dot.<gesture>=<id>     a built-in action on the dot button (long_press=agenda, swipe_up=search, ...)
    icons.<key>=<value>    the icon pack file (icons.pack=dev.cleanroom.testpack.light, icons.match_theme=true)
    pick.<pkg>=pack:name   an icon chosen for that app (pick.<pkg>=own: its own icon)
    weather=1              a current stored reading for weather_place (or the device's place)
    keep=1                 start from the stored settings instead of the defaults
The launcher is stopped, with the system's settings in front. Presets are at the top of this file.
"""
import os, re, subprocess, sys
from xml.sax.saxutils import escape

P = "dev.cleanroom.launcher"
D = f"/data/data/{P}"
LINE = "dev.cleanroom.testpack.light"
PRESETS = {
    "default": {},
    "everything": {"theme": "clear_glass", "light_dark": "clear_glass=day_night", "accent": "wallpaper1", "icons.pack": LINE, "icons.match_theme": "true",
                   "parallax_scroll_themes": "clear_glass", "parallax_tilt": "true", "parallax_tilt_full": "true", "springy_list_ends": "true",
                   "strip_companion": "cat", "strip_companion_animate": "true", "strip_companion_follow": "true",
                   "top_content": "clock_agenda", "clock_layout": "glance", "clock_show_alarm": "true", "clock_show_battery": "true",
                   "clock_show_steps": "true", "clock_show_screen_time": "true", "weather_on": "true", "notifications_on": "true",
                   "media_on_home": "true"},
}

def main():
    args = sys.argv[1:]
    serial = os.environ.get("ANDROID_SERIAL", "emulator-5554")
    if args[:1] == ["-s"]: serial, args = args[1], args[2:]
    adb = lambda *a, **k: subprocess.run(["adb", "-s", serial, *a], capture_output=True, text=True, **k).stdout
    want = {}
    for a in args:
        if a in PRESETS: want.update(PRESETS[a])
        elif "=" in a: k, v = a.split("=", 1); want[k] = v
        else: sys.exit(f"unknown preset {a}")
    want.setdefault("home_prompt_shown", "true"); want.setdefault("notifications_hint_done", "true")
    keep = want.pop("keep", None)
    fav = want.pop("fav", None)
    picks = {k[5:]: want.pop(k) for k in [k for k in want if k.startswith("pick.")]}
    weather = want.pop("weather", None)
    # With Home in front the system would start it again at once, with the old state in its memory: another app goes in front first.
    adb("shell", f"am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 0.7; am force-stop {P}")
    sh = [f"am force-stop {P}"]

    def xml(values, old=""):
        rows = dict(re.findall(r'(?s)\n\s*(?=<\w+ name="([^"]+)")(<.*?(?:/>|</\w+>))', old))
        for k, v in values.items():
            n = escape(k, {'"': "&quot;"})
            rows[k] = (f'<boolean name="{n}" value="{v}" />' if v in ("true", "false") else
                       f'<int name="{n}" value="{v}" />' if re.fullmatch(r"-?\d+", v) else f'<string name="{n}">{escape(v)}</string>')
        return "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n" + "\n".join("    " + r for r in rows.values()) + "\n</map>\n"

    def put(name, text):
        subprocess.run(["adb", "-s", serial, "shell", f"cat > /data/local/tmp/{name}"], input=text, text=True)
        f = f"{D}/shared_prefs/{name}"
        sh.append(f"mkdir -p {D}/shared_prefs; cp /data/local/tmp/{name} {f}; chown $(stat -c %u:%g {D}) {D}/shared_prefs {f}; chmod 660 {f}; restorecon -R {D}/shared_prefs")

    adb("shell", f"am force-stop {P}")
    icons = {k[6:]: v for k, v in want.items() if k.startswith("icons.")}
    dots = {k[4:]: v for k, v in want.items() if k.startswith("dot.")}
    plain = {k: v for k, v in want.items() if not k.startswith(("icons.", "dot."))}
    put("settings.xml", xml(plain, adb("shell", f"cat {D}/shared_prefs/settings.xml") if keep else ""))
    if not keep or icons: put("icons.xml", xml(icons, adb("shell", f"cat {D}/shared_prefs/icons.xml") if keep else ""))
    comps = {}
    if fav is not None or picks:
        out = adb("shell", "cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER")
        for l in out.splitlines():
            m = re.fullmatch(r"\s+([\w.]+)/([\w.$]+)", l)
            if m: comps.setdefault(m[1], f"{m[1]}/{m[1] + m[2] if m[2].startswith('.') else m[2]}")
    if fav is not None:
        first = ["com.android.settings", "com.android.chrome", "com.google.android.apps.messaging", "dev.cleanroom.notifier"]
        order = [p for p in first if p in comps] + sorted(p for p in comps if p not in first)
        names = order[:int(fav)] if fav.isdigit() else fav.split(",")
        miss = [n for n in names if n not in comps]
        if miss: sys.exit(f"not installed: {miss}")
        q = "BEGIN IMMEDIATE;DELETE FROM favourites;" + "".join(f"INSERT INTO favourites VALUES({i},'{comps[n]}',0,'{n}',NULL);" for i, n in enumerate(names)) + "COMMIT;"
        sh.append(f'sqlite3 -cmd ".timeout 3000" {D}/databases/launcher.db "DELETE FROM favorite_ways" 2>/dev/null') # builds before answer 021 have no such table
        # The system may start the launcher again by itself meanwhile (notification access): it must see all of the favorites or none, and is stopped once more.
        sh.append(f'sqlite3 -cmd ".timeout 3000" {D}/databases/launcher.db "{q}"')
    def file(name, text):
        subprocess.run(["adb", "-s", serial, "shell", f"cat > /data/local/tmp/{name}"], input=text, text=True)
        sh.append(f"cp /data/local/tmp/{name} {D}/files/{name}; chown $(stat -c %u:%g {D}) {D}/files/{name}; chmod 600 {D}/files/{name}; restorecon {D}/files/{name}")
    if picks:
        file("chosen-icons.tsv", "".join(f"0/{comps[p]}\t{'' if v == 'own' else v.split(':')[0]}\t{'' if v == 'own' else v.split(':')[1]}\td\n" for p, v in picks.items()))
    elif not keep: sh.append(f"rm -f {D}/files/chosen-icons.tsv")
    if weather:
        now = int(adb("shell", "date +%s")) * 1000
        lat, lon = want.get("weather_place", "0;0;").split(";")[:2]
        near = lambda v: f"{float(v):.4f}".rstrip("0").rstrip(".") # as WeatherApi.coord writes it
        key = "device" if want.get("weather_where") == "device" else f"p:{near(lat)},{near(lon)}"
        file("weather.json", '{"last":%d,"manual":0,"key":"%s","obs":{"t":12.4,"c":"RAIN","d":true,"at":%d,"src":"OPEN_METEO","hi":15.8,"lo":7.3}}' % (now, key, now))
    if dots or not keep:
        q = "DELETE FROM assignments;" + "".join(f"INSERT INTO assignments(gesture,kind,builtin) VALUES('{g}','builtin','{v}');" for g, v in dots.items() if v)
        sh.append(f'sqlite3 {D}/databases/dot.db "{q}"')
    sys.stdout.write(adb("shell", "; ".join(sh + [f"am force-stop {P}"])))

main()
