#!/usr/bin/env python3
"""Task 011 B4 on a device: puts each kind of broken data in place on a rooted emulator, starts Home and settings and looks
whether the launcher is still alive and usable. Prints one line per case.

    tools/bad_data.py [-s serial] [--list] [name ...]      name: run only the cases whose name contains one of these

The launcher's shared_prefs, files and databases are saved first, every case starts from that copy, and it is put back at the
end (also after Ctrl-C); the launcher's caches that a case damaged are removed. Install the launcher first; the test icon pack
(testpacks) is needed by the pack cases to mean anything, else the pack counts as missing, which is a case of its own.
"""
import os, subprocess, sys, tempfile, time
from xml.sax.saxutils import escape, quoteattr

P = "dev.cleanroom.launcher"
D = f"/data/data/{P}"
TMP = "/data/local/tmp"
BACKUP = f"{TMP}/bad_data_backup.tar"
PACK = "dev.cleanroom.testpack.light"
LISTENER = f"{P}/{P}.notif.LauncherNotificationListener"
GARBAGE = bytes((i * 31 + 7) % 256 for i in range(4096))
serial = os.environ.get("ANDROID_SERIAL", "emulator-5554")


def adb(*a):
    return subprocess.run(["adb", "-s", serial, *a], capture_output=True, text=True, errors="replace").stdout


def sh(cmd):
    return adb("shell", cmd)


def put(path, data):
    """Writes [data] to the launcher's [path] (below its data directory) with its owner and label."""
    with tempfile.NamedTemporaryFile() as f:
        f.write(data.encode() if isinstance(data, str) else data)
        f.flush()
        adb("push", f.name, f"{TMP}/bad_data_file")
    full = f"{D}/{path}"
    parent = os.path.dirname(full)
    sh(f"mkdir -p {parent}; rm -rf {full}; cp {TMP}/bad_data_file {full}; chown $(stat -c %u:%g {D}) {parent} {full}; "
       f"chmod 660 {full}; restorecon -R {parent}")


def sql(db, statements):
    with tempfile.NamedTemporaryFile("w") as f:
        f.write(statements)
        f.flush()
        adb("push", f.name, f"{TMP}/bad_data.sql")
    sh(f"sqlite3 {D}/databases/{db} < {TMP}/bad_data.sql; chown $(stat -c %u:%g {D}) {D}/databases/*")


def xml(values):
    rows = []
    for k, v in values.items():
        n = quoteattr(k)
        if isinstance(v, bool):
            rows.append(f'<boolean name={n} value="{str(v).lower()}" />')
        elif isinstance(v, int):
            tag = "int" if -2**31 <= v < 2**31 else "long"
            rows.append(f'<{tag} name={n} value="{v}" />')
        elif isinstance(v, float):
            rows.append(f'<float name={n} value="{v}" />')
        else:
            rows.append(f'<string name={n}>{escape(v)}</string>')
    return "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n" + "\n".join(rows) + "\n</map>\n"


def prefs(name, values):
    put(f"shared_prefs/{name}.xml", xml(values))


BOOLS = """most_used_first scrub_only_section strip_shown_on_home strip_left home_prompt_shown dot_shown notifications_on
notifications_hint_done notifications_hide_text search_contacts_v2 contacts_permission_asked dot_with_strip applist_swipes
notif_call_progress web_search_row store_row search_settings search_messages notif_last_messages strip_both_edges
home_opens_search weather_on media_on_home clock_show_alarm clock_show_battery clock_show_steps clock_show_screen_time
notes_random springy_list_ends parallax_tilt parallax_tilt_full strip_companion_animate strip_companion_follow quick_settings_side double_tap_empty double_tap_strip
double_tap_edge""".split()
INTS = "top_height_dp top_widget_id size_step agenda_range_days light_from dark_from note_seed clock_weight clock_date_weight clock_size".split()
STRINGS = """swipe_down_v2 dot_position applist_preview group_preview web_target result_density top_content top_widget_provider
weather_where weather_place weather_tap weather_tap_app temp_unit calendars_shown theme accent accent_custom clock_layout light_dark day_times device_place
wallpaper_colors color_memo icon_plate icon_plate_shape note_color parallax_scroll_themes strip_companion
clock_align""".split()
BASE = {"home_prompt_shown": True, "notifications_hint_done": True}


def settings(values):
    prefs("settings", {**BASE, **values})


def weather(body):
    settings({"weather_on": True, "weather_place": "1.0;2.0;Here", "top_content": "clock", "light_dark": "default=day_night"})
    put("files/weather.json", body)


def pack(files):
    prefs("icons", {"pack": PACK, "uncovered_converted": True})
    for name, data in files.items():
        put(f"files/iconpacks/{name}", data)


def notification_long():
    was = sh("settings get secure enabled_notification_listeners")
    settings({"notifications_on": True})
    sh(f"cmd notification allow_listener {LISTENER}")
    long = "word " * 12000
    with tempfile.NamedTemporaryFile("w") as f:
        f.write(f"cmd notification post -t '{long}' bad_data_1 '{long}'\n"
                f"cmd notification post -S bigtext -t ' ' bad_data_2 '{long}'\n"
                f"cmd notification post -S messaging --conversation '{long}' --message 'a:{long}' bad_data_3 x\n")
        f.flush()
        adb("push", f.name, f"{TMP}/bad_data_notify.sh")
    sh(f"su 2000 sh {TMP}/bad_data_notify.sh")

    def undo():
        if LISTENER not in was and f"{P}/.notif.LauncherNotificationListener" not in was:
            sh(f"cmd notification disallow_listener {LISTENER}")
    return undo


CASES = {
    "settings-garbage": lambda: put("shared_prefs/settings.xml", GARBAGE),
    "settings-cut": lambda: put("shared_prefs/settings.xml", xml({"theme": "paper", "size_step": 1})[:90]),
    "settings-empty-file": lambda: put("shared_prefs/settings.xml", ""),
    "settings-all-strings": lambda: settings({k: "x" for k in BOOLS + INTS}),
    "settings-all-booleans": lambda: put("shared_prefs/settings.xml", xml({k: True for k in INTS + STRINGS})),
    "settings-all-floats": lambda: put("shared_prefs/settings.xml", xml({k: 1.5 for k in BOOLS + INTS + STRINGS})),
    "settings-out-of-range": lambda: settings({"top_height_dp": 2**31 - 1, "top_widget_id": -500, "size_step": 99, "agenda_range_days": -3,
                                               "light_from": 5000, "dark_from": -1, "note_seed": -2**31, "top_content": "clock"}),
    "settings-unknown-ids": lambda: settings({k: "no-such-value" for k in STRINGS}),
    "settings-long-strings": lambda: settings({k: "a;" * 20000 for k in STRINGS}),
    "settings-equal-hours": lambda: settings({"light_from": 600, "dark_from": 600, "light_dark": "default=day_night", "day_times": "fixed"}),
    "settings-bad-place": lambda: settings({"weather_on": True, "weather_place": "200;NaN;x", "weather_where": "device",
                                            "device_place": "200;200", "day_times": "sun", "light_dark": "default=day_night"}),
    "settings-before-012": lambda: settings({"dot_with_strip": True, "strip_left": True}),
    "settings-before-014": lambda: settings({"theme": "night"}),
    "settings-before-016": lambda: settings({"theme": "glass", "light_dark": "glass=light", "accent": "wallpaper1"}),
    "icons-before-013": lambda: prefs("icons", {"pack": PACK, "uncovered": "own"}),
    "icons-garbage": lambda: put("shared_prefs/icons.xml", GARBAGE),
    "icons-wrong-types": lambda: prefs("icons", {"uncovered_converted": "x", "pack": 3, "match_theme": "x", "uncovered": True,
                                                  "check_updates": 4, "show_arcticons": "x", "notices": 7, "lost_for": True}),
    "other-prefs-wrong-types": lambda: [prefs("agenda", {"asked_refused": "x"}), prefs("steps", {"steps_base": 5}),
                                        prefs("wallpaper_own", {"theme": "default", "id": "x", "width": True, "wallpaper": 4}),
                                        prefs("search_permissions", {"asked/android.permission.READ_CONTACTS": "x", "permission_change_seen": "x"}),
                                        prefs("pack_installer", {"open_session": "x", "last_check": "x", "listing_keys": 3, "listing_version": 3}),
                                        settings({"top_content": "clock", "clock_layout": "glance", "clock_show_steps": True})],
    "chosen-icons-garbage": lambda: put("files/chosen-icons.tsv", GARBAGE),
    "label-cache-garbage": lambda: put("files/label-cache.tsv", GARBAGE),
    "install-times-garbage": lambda: [put("files/install-times.tsv", GARBAGE), put("files/profile-packages.tsv", GARBAGE)],
    "work-entries-garbage": lambda: put("files/work-entries.tsv", GARBAGE),
    "strip-letters-huge": lambda: put("files/strip-letters.txt", "AB?" * 200000),
    "home-garbage": lambda: put("files/home.bin", GARBAGE),
    "home-cut": lambda: sh(f"dd if={D}/files/home.bin of={TMP}/h bs=1 count=300 2>/dev/null; cat {TMP}/h > {D}/files/home.bin"),
    "home-flipped": lambda: sh(f"printf '\\377\\377\\377' | dd of={D}/files/home.bin bs=1 seek=40 conv=notrunc 2>/dev/null"),
    "top-height-nonsense": lambda: put("files/top-height.txt", "x\t99999999999999"),
    "top-height-huge": lambda: put("files/top-height.txt", "9" * 3_000_000),
    "favorite-icons-garbage": lambda: sh(f"for f in {D}/files/fav-icons/*; do head -c 100 /dev/urandom > $f; done"),
    "dot-faces-garbage": lambda: sh(f"for f in {D}/cache/dot-faces/*; do printf '\\000\\001a\\000\\001b\\000\\000\\177\\377\\377\\377' > $f; done"),
    "icon-cache-garbage": lambda: sh(f"for f in {D}/cache/icon-cache/*; do head -c 100 /dev/urandom > $f; done"),
    "pack-index-garbage": lambda: pack({f"{PACK}.idx": GARBAGE, f"{PACK}.sel": GARBAGE, f"{PACK}.art": "1;x;NaN;zz;zz"}),
    "pack-missing": lambda: prefs("icons", {"pack": "no.such.pack", "uncovered_converted": True}),
    "installer-record-garbage": lambda: put("cache/packdl/job.json", "[" * 100000),
    "weather-empty": lambda: weather(""),
    "weather-cut": lambda: weather('{"last":1,"obs":{"t":'),
    "weather-nonsense": lambda: weather("[" * 200000),
    "weather-absurd": lambda: weather('{"last":9223372036854775807,"key":"p:1.0000,2.0000","dev":{"lat":200,"lon":"NaN"},'
                                      '"obs":{"t":1e300,"c":"SLIME","at":-5,"src":"?","hi":"NaN"},"met":{"expires":"x"}}'),
    "weather-huge": lambda: weather('{"key":"' + "k" * 3_000_000 + '"}'),
    "weather-is-directory": lambda: [weather(""), sh(f"rm -f {D}/files/weather.json; mkdir {D}/files/weather.json")],
    "db-garbage": lambda: [put("databases/launcher.db", GARBAGE), sh(f"rm -f {D}/databases/launcher.db-*")],
    "db-dot-garbage": lambda: [put("databases/dot.db", GARBAGE), sh(f"rm -f {D}/databases/dot.db-*")],
    "db-tables-missing": lambda: [sql("launcher.db", "DROP TABLE IF EXISTS favourites; DROP TABLE IF EXISTS launches;"),
                                  sql("dot.db", "DROP TABLE IF EXISTS meta; DROP TABLE IF EXISTS assignments;")],
    "db-later-version": lambda: [sql("launcher.db", "PRAGMA user_version=99;"), sql("dot.db", "PRAGMA user_version=99;")],
    "db-later-schema": lambda: [
        sql("launcher.db", "DROP TABLE favourites; CREATE TABLE favourites (id TEXT, extra TEXT NOT NULL); PRAGMA user_version=99;"),
        sql("dot.db", "ALTER TABLE assignments RENAME COLUMN kind TO sort; PRAGMA user_version=99;")],
    "db-bad-rows": lambda: [
        sql("launcher.db", "DROP TABLE favourites; CREATE TABLE favourites (pos, component, serial, pkg, missing_since);"
                           "INSERT INTO favourites VALUES(0,NULL,0,NULL,NULL),(1,x'00ff','x',x'01','y');"),
        sql("dot.db", "DELETE FROM assignments; INSERT INTO assignments(gesture,kind,component) VALUES('long_press','app',NULL);"
                      "INSERT INTO assignments(gesture,kind,builtin) VALUES('swipe_up','builtin','no_such'),('nowhere','builtin','search');"
                      "INSERT OR REPLACE INTO meta VALUES('icon', x'00ff');")],
    "favorite-app-gone": lambda: sql("launcher.db", "INSERT INTO favourites VALUES(0,'no.such.app/no.such.app.Main',0,'no.such.app',NULL);"),
    "widget-provider-gone": lambda: settings({"top_content": "widget", "top_widget_id": 9999, "top_widget_provider": "no.such.app/.Widget"}),
    "notification-very-long": notification_long,
}


def restore():
    sh(f"am force-stop {P}; rm -rf {D}/shared_prefs {D}/files {D}/databases {D}/cache/dot-faces {D}/cache/icon-cache "
       f"{D}/cache/packdl {D}/cache/work-icons; tar -C {D} -xf {BACKUP}; restorecon -R {D}")


def trouble():
    """Why the launcher is not well, or None."""
    log = adb("logcat", "-d", "-b", "main,system,crash")
    lines = log.splitlines()
    for i, l in enumerate(lines):
        if "FATAL EXCEPTION" in l and any(f"Process: {P}," in x for x in lines[i + 1:i + 4]):
            return "crash"
        if f"ANR in {P}" in l:
            return "not responding"
    if not sh(f"pidof {P}").strip():
        return "process gone"
    return None


def focus():
    return "".join(l for l in sh("dumpsys window").splitlines() if "mCurrentFocus" in l)


def run(case):
    restore()
    undo = case()
    try:
        adb("logcat", "-c")
        sh(f"am start -W -n {P}/.HomeActivity")
        time.sleep(3)
        why = trouble()
        if why: return why
        if "HomeActivity" not in focus(): return "Home has no focus"
        sh(f"am start -W -n {P}/.SettingsActivity")
        time.sleep(2)
        why = trouble()
        if why: return f"settings: {why}"
        if "SettingsActivity" not in focus(): return "settings did not open"
        sh("input keyevent BACK")
        time.sleep(1)
        why = trouble()
        if why: return f"back from settings: {why}"
        if "HomeActivity" not in focus(): return "Home has no focus after settings"
        return None
    finally:
        if callable(undo): undo()


def main():
    global serial
    args = sys.argv[1:]
    if args[:1] == ["-s"]: serial, args = args[1], args[2:]
    if "--list" in args:
        print("\n".join(CASES))
        return
    names = [n for n in CASES if not args or any(a in n for a in args)]
    if not names: sys.exit("no such case")
    adb("root")
    adb("wait-for-device")
    if sh("id -u").strip() != "0": sys.exit("needs a rooted emulator")
    if not sh(f"pm path {P}").strip(): sys.exit("the launcher is not installed")
    # One start first, so that the databases and caches the cases damage exist.
    sh(f"am start -W -n {P}/.HomeActivity"); time.sleep(3); sh(f"am force-stop {P}")
    sh(f"cd {D}; mkdir -p shared_prefs files databases; tar -cf {BACKUP} shared_prefs files databases")
    if not sh(f"ls {BACKUP}").strip(): sys.exit("backup failed")
    failed = 0
    try:
        for n in names:
            why = run(CASES[n])
            failed += why is not None
            print(f"{n:28} {'ok' if why is None else 'FAIL: ' + why}", flush=True)
    finally:
        restore()
        sh(f"rm -f {BACKUP} {TMP}/bad_data_file {TMP}/bad_data.sql {TMP}/bad_data_notify.sh")
        sh(f"am start -n {P}/.HomeActivity")
    print(f"{len(names) - failed}/{len(names)} ok")
    sys.exit(1 if failed else 0)


main()
