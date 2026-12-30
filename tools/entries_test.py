#!/usr/bin/env python3
"""Answer 021 on a rooted emulator: favorites, chosen icons and dot button actions while entries of their app aren't listed.

    tools/entries_test.py [-s serial] [part ...]     parts: running stopped days loan switch uninstall restarts=10 reboots=3

Needs the launcher as the home app and the "multi" samples (docs/BUILDING.md, "Test helpers"). It writes the launcher's stored favorites, dot
button and chosen icons, then compares them with what is stored after each step. Prints one line per check; the exit code counts the failures.
"""
import os, re, subprocess, sys, time

P, D = "dev.cleanroom.launcher", "/data/data/dev.cleanroom.launcher"
M = "dev.cleanroom.sample.multi"
ONE, TWO, THREE = (f"{M}/dev.cleanroom.sample.{n}" for n in ("One", "Two", "Three"))
APKS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../samples/build/outputs/apk")
S = os.environ.get("ANDROID_SERIAL", "emulator-5554")
fails = 0

def adb(*a, t=120): return subprocess.run(["adb", "-s", S, *a], capture_output=True, text=True, timeout=t).stdout
def su(c, t=120): return adb("shell", "su", "0", "sh", "-c", "'" + c.replace("'", "'\\''") + "'", t=t)
def sql(db, q): return su(f'sqlite3 -cmd ".timeout 3000" {D}/databases/{db} "{q}"').split()
def install(v): out = adb("install", "-r", f"{APKS}/{v}/debug/samples-{v}-debug.apk"); assert "Success" in out, out
def entry(c, on): su(f"pm {'enable' if on else 'disable'} {c}")
def home(): adb("shell", "am start -a android.intent.action.MAIN -c android.intent.category.HOME")
def stop(): adb("shell", f"am start -a android.settings.SETTINGS >/dev/null; sleep 0.7; am force-stop {P}")

def stored():
    """The favorites in order (a '?' marks one that isn't listed), the dot button's apps, the chosen icons without those lent."""
    short = lambda c: c.replace(f"{M}/dev.cleanroom.sample.", "").replace("dev.cleanroom.sample.", "").replace("/android.app.Activity", "")
    f = [short(x) for x in sql("launcher.db", "SELECT component || CASE WHEN missing_since IS NULL THEN '' ELSE '?' END FROM favourites ORDER BY pos")]
    d = [short(x) for x in sql("dot.db", "SELECT gesture || '=' || component || CASE WHEN missing_since IS NULL THEN '' ELSE '?' END FROM assignments WHERE kind='app' ORDER BY gesture")]
    lines = [l.split("\t") for l in su(f"cat {D}/files/chosen-icons.tsv").splitlines()]
    lent = {l[1] for l in lines if len(l) == 5 and l[4] == "1"}
    return f, d, sorted(f"{short(l[0][2:])}:{l[2] or 'own'}" for l in lines if len(l) == 4 and l[0] not in lent), sorted(short(x[2:]) for x in lent)

def check(name, want, limit=10):
    """Waits until what is stored is [want] (None in it: not looked at) and still is a moment later."""
    global fails
    end, t0 = time.time() + limit, time.time()
    fits = lambda g: all(w is None or w == x for w, x in zip(want, g))
    while True:
        got = stored()
        if fits(got):
            took = time.time() - t0; time.sleep(0.4); got = stored()
            if fits(got): print(f"ok    {name} ({took:.1f} s)", flush=True); return
        if time.time() > end: break
        time.sleep(0.2)
    fails += 1; print(f"FAIL  {name}\n      want {want}\n      got  {got}", flush=True)

FIRST = (["s01", "One", "s02", "Two", "s03"], ["swipe_up=Two", "tap=One"], ["One:ic_mail", "Two:own"], [])
def setup():
    install("multi"); [entry(c, True) for c in (ONE, TWO, THREE)]; stop()
    a = "/android.app.Activity"
    rows = [(f"dev.cleanroom.sample.s0{i}{a}" if i else c) for i, c in ((1, 0), (0, ONE), (2, 0), (0, TWO), (3, 0))]
    su(f'for t in favorite_ways; do sqlite3 {D}/databases/launcher.db "DELETE FROM $t"; done; sqlite3 {D}/databases/dot.db "DELETE FROM assignment_ways"')
    sql("launcher.db", "BEGIN;DELETE FROM favourites;" + "".join(f"INSERT INTO favourites VALUES({i},'{c}',0,'{c.split('/')[0]}',NULL);" for i, c in enumerate(rows)) + "COMMIT;")
    sql("dot.db", "BEGIN;DELETE FROM assignments;" + "".join(f"INSERT INTO assignments(gesture,kind,component,pkg,serial) VALUES('{g}','app','{c}','{M}',0);" for g, c in (("tap", ONE), ("swipe_up", TWO))) + "COMMIT;")
    su(f"printf '0/{ONE}\\tdev.cleanroom.testpack.light\\tic_mail\\td\\n0/{TWO}\\t\\t\\td\\n' > {D}/files/chosen-icons.tsv; chown $(stat -c %u:%g {D}) {D}/files/chosen-icons.tsv; restorecon {D}/files/chosen-icons.tsv")
    home(); check("set up", FIRST)

def step(change, live):
    """[live]: with the launcher running, else while it is stopped."""
    if not live: stop()
    change()
    if not live: home()

def entries(live):
    how = "running" if live else "stopped"
    off = lambda *c: (lambda: [entry(x, False) for x in c]); on = lambda *c: (lambda: [entry(x, True) for x in c])
    step(off(ONE), live); check(f"{how}: One off", (["s01", "One?", "s02", "Two", "s03"], ["swipe_up=Two", "tap=One?"], FIRST[2], []))
    step(on(ONE), live); check(f"{how}: One back", FIRST)
    step(off(ONE, TWO), live); check(f"{how}: only Three left", (["s01", "Three", "s02", "Two?", "s03"], ["swipe_up=Three", "tap=Three"], FIRST[2], ["Three"]))
    step(on(TWO, ONE), live); check(f"{how}: both back", FIRST)
    step(lambda: install("multiWithoutOne"), live); check(f"{how}: update without One", (["s01", "One?", "s02", "Two", "s03"], ["swipe_up=Two", "tap=One?"], FIRST[2], []))
    step(lambda: install("multiOnlyThree"), live); check(f"{how}: update with Three alone", (["s01", "Three", "s02", "Two?", "s03"], ["swipe_up=Three", "tap=Three"], FIRST[2], ["Three"]))
    step(lambda: install("multi"), live); check(f"{how}: update with all three", FIRST)

def days():
    entry(ONE, False); entry(TWO, False)
    check("days: moved to Three", (["s01", "Three", "s02", "Two?", "s03"], None, None, None))
    stop(); back = 15 * 86400000
    sql("launcher.db", f"UPDATE favorite_ways SET since = since - {back}"); sql("dot.db", f"UPDATE assignment_ways SET since = since - {back}")
    home(); entry(ONE, True)
    check("days: 15 days later One is back, the favorite stays on Three", (["s01", "Three", "s02", "Two?", "s03"], ["swipe_up=Three", "tap=Three"], None, None))
    entry(TWO, True); check("days: Two, remembered for a moment only, is back", (["s01", "Three", "s02", "Two", "s03"], None, None, None))

def loan():
    """025 M2: the icon that One lends to Three goes back with One, however long it was away; the device's own date moves on meanwhile."""
    own = FIRST[2]; now = int(adb("shell", "date +%s"))
    try:
        for how in ("running", "restarted"):
            for n in (1, 13, 15, 75):
                [entry(c, False) for c in (ONE, TWO)]; check(f"loan, {n} days, {how}: Three has it, not counted", (None, None, own, ["Three"]))
                su(f"date @{now + n * 86400}")
                if how == "restarted": stop(); home(); check(f"loan, {n} days, {how}: still so after the start", (None, None, own, ["Three"]))
                entry(ONE, True); check(f"loan, {n} days, {how}: One is back, Three gave it back", (None, None, own, []))
                su(f"date @{now}"); entry(TWO, True); check(f"loan, {n} days, {how}: Two too", (None, None, own, []))
        # A choice of Three's own stays, whatever One does.
        stop(); su(f"printf '0/{THREE}\\tdev.cleanroom.testpack.light\\tic_phone\\td\\n' >> {D}/files/chosen-icons.tsv"); home()
        both = sorted(own + ["Three:ic_phone"]); check("loan: Three has an icon of its own", (None, None, both, []))
        [entry(c, False) for c in (ONE, TWO)]; check("loan: nothing is lent to it", (None, None, both, []))
        su(f"date @{now + 15 * 86400}"); entry(ONE, True); entry(TWO, True); check("loan: all keep theirs", (None, None, both, []))
    finally: su(f"date @{now}")

def switch():
    entry(TWO, False); check("switch: One and Three", (["s01", "One", "s02", "Two?", "s03"], None, None, None))
    for i in range(5):
        entry(ONE, False); check(f"switch {i + 1}: Three alone", (["s01", "Three", "s02", "Two?", "s03"], ["swipe_up=Three", "tap=Three"], FIRST[2], ["Three"]))
        su(f"pm enable {ONE}; pm disable {THREE}"); check(f"switch {i + 1}: One alone", (["s01", "One", "s02", "Two?", "s03"], ["swipe_up=One", "tap=One"], FIRST[2], []))
        entry(THREE, True)
    entry(TWO, True); check("switch: all back", FIRST)

def uninstall():
    adb("uninstall", M); check("uninstalled: gone at once", (["s01", "s02", "s03"], [], [], []), limit=5)

def boot(n, reboot):
    what = "reboot" if reboot else "framework restart"
    for i in range(n):
        if reboot: adb("reboot"); adb("wait-for-device")
        else: su("setprop sys.boot_completed 0; stop; start")
        end = time.time() + 150
        while adb("shell", "getprop sys.boot_completed").strip() != "1" and time.time() < end: time.sleep(0.5)
        while not adb("shell", "pidof", P).strip() and time.time() < end: time.sleep(0.3)
        seen = set()
        for _ in range(12): seen.add(str(stored())); time.sleep(0.4)
        check(f"{what} {i + 1}, {len(seen)} state(s) seen in the first seconds", FIRST)

args = sys.argv[1:]
if args[:1] == ["-s"]: S, args = args[1], args[2:]
for a in args or ["running", "stopped", "days", "loan", "switch", "uninstall"]:
    n = int(a.split("=")[1]) if "=" in a else 0
    setup()
    {"running": lambda: entries(True), "stopped": lambda: entries(False), "days": days, "loan": loan, "switch": switch, "uninstall": uninstall,
     "restarts": lambda: boot(n, False), "reboots": lambda: boot(n, True)}[a.split("=")[0]]()
print(f"{fails} failed"); sys.exit(min(fails, 99))
