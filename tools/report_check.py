#!/usr/bin/env python3
"""Task 035: the report page on a device with a debug build made with -PprojectUrl=https://github.com/example/project.

  tools/report_check.py -s emulator-5554 text|marker|crash|line|keep|browsers ...    (root adb; `browsers` installs and removes the stand-ins)

Each part changes what the launcher has stored; it is meant for a test device. The address is checked by its text only, nothing is opened on the web.
"""
import argparse, os, re, subprocess, sys, time
from urllib.parse import unquote

P = "dev.cleanroom.launcher"; D = f"/data/data/{P}"; PAGE = ".report.ReportActivity"
REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BASE = "https://github.com/example/project/issues/new?"
bad = 0

def sh(c): return subprocess.run(["adb", "-s", S, "shell", c], capture_output=True, text=True, errors="replace").stdout
def report(op, more=""): sh(f"am broadcast -n {P}/{P}.report.ReportDebugReceiver --es op {op} {more} >/dev/null")
def settings(op, more=""): sh(f"am broadcast -n {P}/{P}.settings.SettingsDebugReceiver --es op {op} {more} >/dev/null")
def read(name): return subprocess.run(["adb", "-s", S, "exec-out", f"cat {D}/files/{name} 2>/dev/null"], capture_output=True).stdout.decode("utf-8", "replace")
def check(what, ok, more=""):
    global bad
    print(("ok    " if ok else "WRONG ") + what + (f"  {more}" if more else ""), flush=True); bad += not ok
def dump():
    x = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml"); out = []
    for m in re.finditer(r"<node ([^>]*?)/?>", x):
        a = dict(re.findall(r'([\w-]+)="([^"]*)"', m[1])); a["b"] = tuple(map(int, re.findall(r"-?\d+", a["bounds"]))); out.append(a)
    return out
def find(name, tries=9):
    """The view called [name], scrolled to where a finger reaches it."""
    for n in range(tries):
        for a in dump():
            if name in (a["text"], a["content-desc"]) or a["content-desc"].endswith(", " + name):
                if a["b"][3] - a["b"][1] > 40 and a["b"][3] < 2330: return a
        sh("input swipe 1040 1900 1040 700 180; sleep .5" if n < tries - 1 else "true")
    return None
def tap(name):
    a = find(name)
    if a is None: check(f"{name} is there", False); return None
    b = a["b"]; sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}; sleep .6"); return a
def top(): sh("input swipe 1040 500 1040 2300 90; input swipe 1040 500 1040 2300 90; input swipe 1040 500 1040 2300 90; sleep .5")
def front(): return (re.search(r"topResumedActivity=ActivityRecord\{\S+ \S+ (\S+)", sh("dumpsys activity activities")) or [0, ""])[1]
def press(name):
    sh("logcat -c -b main"); report("press", "--es name '" + name.replace("'", "\u2019").replace("\u2019", "’") + "'"); time.sleep(.25)
    return "press true" in sh("logcat -d -b main -s WeirReport")
def about(): sh(f"am start -n {P}/.SettingsActivity --es {P}.SETTINGS_CATEGORY about >/dev/null; sleep 1.2")
def page():
    """The page as About opens it, without the way there ([part_line] and [part_keep] go by touch)."""
    about(); sh(f"am start -n {P}/{PAGE} >/dev/null; sleep .8")
def words(s):
    t = "/tmp/report-words.txt"; open(t, "w").write(s); subprocess.run(["adb", "-s", S, "push", t, f"{D}/files/report-words.txt"], capture_output=True)
    sh(f"chmod 666 {D}/files/report-words.txt"); report("words"); time.sleep(.6)
def shown(): report("text"); time.sleep(.3); return read("report-shown.txt")
def address():
    sh(f"rm -f {D}/files/report-address.txt"); report("address", "--ez on true"); press("Open on GitHub"); return read("report-address.txt")
def twice(u): return sum(1 if re.match(r"[A-Za-z0-9._~-]", c) else 3 for c in u)
def fields(u): return {f.split("=", 1)[0]: unquote(f.split("=", 1)[1]) for f in u.split("?", 1)[1].split("&")}
def fits(u): return len(u) <= 5000 and twice(u) <= 6000
def size(): return f"{len(read('report-address.txt'))} characters, {twice(read('report-address.txt'))} encoded again"
def crashed(op="crash", more=""): report(op, more); time.sleep(1.5)
def stored(): return sh(f"cat {D}/no_backup/last-crash.txt 2>/dev/null")
def start(): sh(f"am start -n {P}/.HomeActivity >/dev/null; sleep 1.5")

def part_text():
    crashed("crash", "--ei causes 1"); start()
    for name, s in {"English": "The clock & the date #1 are 100% too small + \"odd\"\nSecond line", "Hebrew": "השעון קטן מדי & לא ברור\nשורה 2", "Chinese and emoji": "时钟太小了 \U0001F600 \U0001F468‍\U0001F469‍\U0001F467 e\u0301"}.items():
        page(); words(s); w = shown(); u = address(); f = fields(u)
        check(f"{name}: what comes back is what was written", f["what"] == s and u.startswith(BASE) and u.isascii())
        check(f"{name}: nothing in it that isn't shown", all(v in w or v.startswith("Shortened by Weir.") for k, v in f.items() if k != "template"), size())
        check(f"{name}: both limits", fits(u)); sh("input keyevent 4")
    page(); w = shown(); press("Copy"); report("text"); time.sleep(.3)
    check("Copy gives what is shown, letter for letter", read("report-clip.txt") == w and len(w) > 500, f"{len(w)} characters")
    press("Theme and changed settings"); press("Last crash"); w = shown(); f = fields(address())
    check("switched off: gone from the page and the address", "Theme:" not in w and "Last crash" not in w and "crash" not in f and "Theme:" not in f["details"])
    press("Idea or wish"); w = shown()
    check("Idea or wish: only the version goes along", w.startswith("Idea or wish") and "Android" not in w and "Weir 0." in w)
    f = fields(address()); check("Idea or wish: its form", f["template"] == "idea.yml" and "crash" not in f)
    press("Something’s wrong"); w = shown()
    check("the changed switches stay with the other kind", "Android" in w and "Theme:" not in w and "Last crash" not in w)

def part_long():
    settings("fill"); crashed("crash", "--ei causes 6"); start()
    for name, s in {"emoji": "a" + "\U0001F600" * 1499, "English": ("some words in a row " * 75)[:1500], "Hebrew": "מילים בשורה " * 125, "Chinese": "中" * 1500}.items():
        page(); words(s); w = shown(); n = read("report-notice.txt"); u = address(); f = fields(u)
        check(f"1,500 {name}: both limits", fits(u), size())
        check(f"1,500 {name}: both notices", f["details"].startswith("Shortened by Weir.") and "Copy gives you everything" in n, n)
        check(f"1,500 {name}: nothing broken, everything in the page", s.startswith(f["what"]) and "\ufffd" not in f["what"] and s in w and "Caused by" in w); sh("input keyevent 4")
    page(); words("中" * 1501); check("no more than 1,500 characters", shown().count("中") == 1500); settings("reset")

def part_marker():
    M = "Zqmarker"
    subprocess.run([sys.executable, f"{REPO}/tools/state.py", "-s", S, "top_content=clock", "fav=3", "weather_on=true", f"weather_place=39.8;-89.6;{M}", "weather=1", "themes=paper"], capture_output=True)
    x = sh(f"cat {D}/shared_prefs/settings.xml"); check("the place is stored with the marker", M in x)
    sh("logcat -c"); crashed("crash", f"--es message {M} --ei causes 3"); start(); page(); words("words"); w = shown(); u = address()
    check("the marker is in neither report, address nor stored crash", M not in w + u + stored() and "Weather for › Place: a place" in w)
    check("the marker is in no line the launcher logged", not [l for l in sh("logcat -d -b main,system").splitlines() if M in l and "AndroidRuntime" not in l and "ActivityTaskManager" not in l and "am_crash" not in l and "broadcast" not in l.lower()])

def part_crash():
    for op, more, need in [("crash", "--es message Zqmarker --ei causes 2", ["main thread", "java.lang.IllegalStateException", "Caused by: java.lang.IllegalArgumentException", "ReportDebugReceiver"]),
                           ("thread", "--es message Zqmarker", ["another thread", "java.lang.IllegalArgumentException"]), ("memory", "", ["java.lang.OutOfMemoryError"]), ("deep", "", ["java.lang.StackOverflowError"]),
                           ("crash", "--ei causes 9", ["IllegalStateException"])]:
        start(); sh("logcat -c -b crash"); crashed(op, more); time.sleep(6 if op == "memory" else .5); t = stored(); name = op + " " + more
        check(f"{name}: stored", all(n in t for n in need) and t.rstrip().endswith("end") and len(t) <= 8192 and "Zqmarker" not in t, f"{len(t)} bytes, {t.count('Caused by')} causes")
        check(f"{name}: the system handled it as before", "FATAL EXCEPTION" in sh("logcat -d -b crash"))
    start(); report("start", "--es message Zqmarker"); time.sleep(.3); sh(f"am force-stop {P}; am start -n {P}/.HomeActivity >/dev/null; sleep 2")
    t = stored(); check("before Home is there: stored", "attachBaseContext" in t and "Zqmarker" not in t, t.splitlines()[2] if t else "")
    sh(f"am force-stop {P}"); raw = stored(); cut = raw[:len(raw) // 2]
    open("/tmp/cut.txt", "w").write(cut); subprocess.run(["adb", "-s", S, "push", "/tmp/cut.txt", f"{D}/no_backup/last-crash.txt"], capture_output=True); sh(f"chmod 666 {D}/no_backup/last-crash.txt")
    start(); about(); check("a cut-off file: no line, and the settings open", front().endswith(".SettingsActivity") and not [a for a in dump() if "closed unexpectedly" in a["text"]])

def line(): return [a for a in dump() if "closed unexpectedly" in a["text"]]
def part_line():
    crashed(); start(); about(); l = line(); check("the line is there", len(l) == 1, l[0]["text"] if l else "")
    if not l: return
    b = l[0]["b"]; sh(f"input tap {b[0] + 200} {(b[1] + b[3]) // 2}; sleep 1"); check("it opens the page with the crash", front().endswith(PAGE) and "Last crash" in shown())
    tap("Copy"); sh("input keyevent 4; sleep 1"); check("gone from About after a copy with the crash", not line()); tap("Report a problem"); check("still on the page", "Last crash" in shown())
    tap("Remove the stored crash"); check("removed there: gone", "Last crash" not in shown() and not stored())
    crashed(); start(); about(); tap("Remove the stored crash"); check("removed in About: gone", not line() and not stored())
    crashed(); start(); auto = sh("settings get global auto_time").strip(); sh("settings put global auto_time 0; date $(date -d @$(($(date +%s)+2505600)) +%m%d%H%M%Y.%S) >/dev/null")
    about(); check("29 days later: there", len(line()) == 1); sh("input keyevent 4; date $(date -d @$(($(date +%s)+172800)) +%m%d%H%M%Y.%S) >/dev/null")
    about(); check("31 days later: gone", not line() and not stored()); sh(f"date $(date -d @$(($(date +%s)-2678400)) +%m%d%H%M%Y.%S) >/dev/null; settings put global auto_time {auto}")

def part_keep():
    start(); page(); words("kept words"); tap("Phone and screen")
    def still(when):
        w = shown(); check(f"kept after {when}", "kept words" in w and "Android" not in w and "Access that is on" in w)
    sh("input keyevent 4; sleep .8")
    if front().endswith(PAGE): sh("input keyevent 4; sleep .8")
    check("Back leads to About", front().endswith(".SettingsActivity") and any(a["text"] == "About" for a in dump())); tap("Report a problem"); still("Back and return")
    sh("settings put system font_scale 1.3; sleep 1.5"); still("another font size"); sh("settings put system font_scale 1.0; sleep 1.5")
    sh(f"am broadcast -n {P}/{P}.theme.LookDebugReceiver --es theme paper >/dev/null"); sh("cmd uimode night yes; sleep 1; cmd uimode night no; sleep 1"); still("light and dark")
    sh(f"input keyevent 3; sleep 1; am kill {P}; sleep .5"); gone = not sh(f"pidof {P}").strip()
    if not gone: sh(f"kill -9 $(pidof {P}); sleep 1")
    task = re.search(r"Task\{\w+ #(\d+)[^\n]*launcher\.settings", sh("dumpsys activity recents")); sh(f"am start -n {P}/.HomeActivity >/dev/null; sleep 1.5; am task lock stop >/dev/null 2>&1; input keyevent 187; sleep 1.5")
    sh("input tap 540 1100; sleep 2"); still("the end of the process in the background")
    sh("input keyevent 4; sleep .8; input keyevent 4; input keyevent 4; input keyevent 4; sleep 1"); page(); check("gone with the settings' task", "kept words" not in shown())

def part_browsers():
    apk = lambda n: f"{REPO}/samples/build/outputs/apk/{n}/debug/samples-{n}-debug.apk"
    def put(*on):
        for n in ("webA", "webB", "hub"):
            subprocess.run(["adb", "-s", S, *(["install", "-r", apk(n)] if n in on else ["uninstall", f"dev.cleanroom.sample.{n}"])], capture_output=True)
        time.sleep(1)
    others = [p for p in re.findall(r"packageName=(\S+)", sh("cmd package query-activities -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d https://any-address.invalid/")) if "sample" not in p]
    others = list(dict.fromkeys(others)); print("browsers of the image:", others)
    for p in others: sh(f"pm disable-user {p}")
    report("address", "--ez on false")
    try:
        put("webA", "webB", "hub"); start(); page(); words("words"); tap("Open on GitHub"); n = [a["text"] for a in dump()]
        rows = n[n.index("Open with") + 1:] if "Open with" in n else []; check("two browsers, no default: only these two are offered", [r for r in rows if r] == ["Test Browser A", "Test Browser B"], str(rows))
        tap("Test Browser B"); time.sleep(.8); check("the chosen one opens", "sample.webB" in front(), front()); sh("input keyevent 4")
        sh("cmd role add-role-holder android.app.role.BROWSER dev.cleanroom.sample.webA; sleep .5"); page(); tap("Open on GitHub"); time.sleep(.8); check("the default one opens at once", "sample.webA" in front(), front()); sh("input keyevent 4")
        put("webB", "hub"); page(); tap("Open on GitHub"); time.sleep(.8); check("one browser beside the app that takes GitHub's addresses: the browser", "sample.webB" in front(), front()); sh("input keyevent 4")
        put("hub"); page(); a = find("Open on GitHub"); check("no browser: dimmed, with a reason", a is not None and a["enabled"] == "false" and find("No browser can open it. Share the report another way or copy it.") is not None)
    finally:
        put()
        for p in others: sh(f"pm enable {p}")

ap = argparse.ArgumentParser(); ap.add_argument("-s", default="emulator-5554"); ap.add_argument("parts", nargs="+"); o = ap.parse_args(); S = o.s
sh("input keyevent 224; settings put global stay_on_while_plugged_in 7; settings put global hide_error_dialogs 1")
for p in o.parts: print("--", p); globals()[f"part_{p}"]()
print(f"{bad} wrong"); sys.exit(bad > 0)
