#!/usr/bin/env python3
"""Task 025 T20 to T25 on a rooted emulator with a debug build: what ends the transparent state, what it never does, and when there is none.
  preview_rules.py -s emulator-5554 [name ...]      names: touch, home, quick, times, longer, keys, still, quiet, reader, split, other"""
import argparse, re, subprocess, sys, time
P = "dev.cleanroom.launcher"; R = f"{P}/{P}.settings.SettingsDebugReceiver"
ap = argparse.ArgumentParser(); ap.add_argument("-s", default="emulator-5554"); ap.add_argument("names", nargs="*"); o = ap.parse_args()
def sh(c): return subprocess.run(["adb", "-s", o.s, "shell", c], capture_output=True, text=True).stdout
def cmd(*a): sh(f"am broadcast -n {R} " + " ".join(a) + " >/dev/null")
def ui(): return [(m[1], m[2], tuple(map(int, m.groups()[2:]))) for m in re.finditer(r'<node [^>]*? text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',
    sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml"))]
def at(name, n=None): b = [b for t, d, b in (n or ui()) if name in (t, d)][-1]; return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2
def page(p, t, x=True): cmd("--es op open", f"--es page {p}", f"--es target {t}", "--ez expand true" if x else ""); time.sleep(1.4)
def hold(on): cmd(f"--es op hold --ez on {str(on).lower()}")
def log(): return [l.split("WeirPreview: ")[1] for l in sh("logcat -d -v epoch -s WeirPreview:I").splitlines() if "WeirPreview: " in l]
def stamps(): return [(float(l.split()[0]), l.split("WeirPreview: ")[1]) for l in sh("logcat -d -v epoch -s WeirPreview:I").splitlines() if "WeirPreview: " in l]
def clear(): sh("logcat -c")
def front(): return sh("dumpsys window | grep mCurrentFocus")
def stored(k): m = re.search(rf'name="{k}"[^>]*?(?: value="([^"]*)"|>([^<]*)<)', sh(f"cat /data/data/{P}/shared_prefs/settings.xml")); return m and (m[1] or m[2])
bad = 0
def check(name, ok, more=""):
    global bad; bad += not ok; print(f"{'ok   ' if ok else 'WRONG'} {name} {more}", flush=True)
def see():
    """The clock's size changed by a tap on its slider: the page is transparent and stays so."""
    page("clock", "clock_size"); hold(True); clear()
    see.x = 1180 - see.x; sh(f"input tap {see.x} 1530"); time.sleep(.5)
    if not shown(): see.x = 1180 - see.x; sh(f"input tap {see.x} 1530"); time.sleep(.5)  # it stood there already
see.x = 400
def shown(): l = [x for x in log() if x.startswith(("transparent", "opaque"))]; return bool(l) and l[-1].startswith("transparent")

def touch():
    for what, x, y in (("over a favorite", 300, 1800), ("over the dot button", 982, 2290), ("over a hidden row", 300, 950), ("over the clock", 400, 300)):
        see(); was = shown(); sh(f"input tap {x} {y}"); time.sleep(.6)
        check(f"a touch {what} only brings the page back", was and not shown() and "SettingsActivity" in front() and any(d == "Clock size" for t, d, b in ui()))
    see(); was = shown(); sh("input keyevent 4"); time.sleep(.6)
    check("Back only brings the page back", was and not shown() and "SettingsActivity" in front() and any(d == "Clock size" for t, d, b in ui()))
    sh("input keyevent 4"); time.sleep(.5); check("the next Back closes the section", not any(d == "Clock size" for t, d, b in ui()) and "SettingsActivity" in front())
def home():
    see(); was = shown(); sh("input keyevent 3"); time.sleep(1); check("Home goes to Home", was and "HomeActivity" in front())
    hold(False); see(); sh("input keyevent 223"); time.sleep(.5); sh("input keyevent 224; wm dismiss-keyguard"); time.sleep(.8)
    check("opaque after the screen went off", not shown() and "SettingsActivity" in front())
def quick():
    page("applist", "recent_apps", False); n = ui(); x, y = at("Recently installed apps at the end", n); first = stored("recent_apps_at_end"); clear()
    sh("; ".join([f"input tap {x} {y}"] * 10)); mid = shown(); time.sleep(2.9)
    l = [x.split()[0] for x in log()]
    check("ten quick switches end as they began, opaque, without a flicker", mid and not shown() and l.count("transparent") == 1 and stored("recent_apps_at_end") == first, f"{l} {mid} {first} {stored('recent_apps')}")
def times():
    page("applist", "recent_apps", False); x, y = at("Recently installed apps at the end"); clear(); sh(f"input tap {x} {y}"); time.sleep(2.5); s = stamps()
    check("a switch: back after 1500 ms and the fade", abs(s[-1][0] - s[0][0] - 1.7) < .15, f"{s[-1][0] - s[0][0]:.2f} s")
    page("clock", "clock_size"); clear(); sh("input swipe 560 1530 800 1530 400; echo"); time.sleep(1.6); s = stamps()
    check("a slider: back 600 ms after the finger lifts and the fade", .8 < s[-1][0] - s[0][0] < 1.35, f"{s[-1][0] - s[0][0]:.2f} s from the first transparent frame, the drag took 0.4 s")
def longer():
    sh("settings put secure accessibility_interactive_ui_timeout_ms 4000"); time.sleep(.5)
    page("applist", "recent_apps", False); x, y = at("Recently installed apps at the end"); clear(); sh(f"input tap {x} {y}"); time.sleep(5); s = stamps()
    sh("settings delete secure accessibility_interactive_ui_timeout_ms")
    check("a longer time to take action counts", abs(s[-1][0] - s[0][0] - 4.2) < .3, f"{s[-1][0] - s[0][0]:.2f} s")
def keys():
    page("clock", "clock_size"); sh("input keyevent 61; input keyevent 20 20 20 20"); time.sleep(.3); clear()
    sh("input keyevent 21; sleep .7; input keyevent 21; sleep .7; input keyevent 22"); mid = shown(); time.sleep(2.4); s = stamps()
    check("keyboard steps keep it until 1500 ms after the last", mid and not shown() and [x[1].split()[0] for x in s].count("transparent") == 1, f"{s[-1][0] - s[0][0]:.2f} s" if s else "")
    sh("input keyevent 21"); time.sleep(.5); a = shown(); sh("input keyevent 20"); time.sleep(.7); check("the focus on another control brings the page back", a and not shown())
def still():
    sh("settings put global animator_duration_scale 0"); time.sleep(.5)
    page("applist", "recent_apps", False); x, y = at("Recently installed apps at the end"); clear(); sh(f"input tap {x} {y}"); time.sleep(.6); a = shown(); time.sleep(1.6); s = stamps()
    check("animations off: transparent without a fade, the same time", a and abs(s[-1][0] - s[0][0] - 1.5) < .15, f"{s[-1][0] - s[0][0]:.2f} s")
    page("appearance", "springy_ends", False); n = ui(); hit = [d for t, d, b in n if "Springy list ends" in (t, d)]
    if hit: x, y = at("Springy list ends", n); clear(); sh(f"input tap {x} {y}"); time.sleep(.7)
    check("animations off: a setting that only moves something stays opaque", not shown()); sh("settings put global animator_duration_scale 1")
def quiet():
    def facts(): return (sh(f"sqlite3 /data/data/{P}/databases/launcher.db 'select count(*) from launches'").strip(), len(re.findall(r"NotificationRecord\(", sh("dumpsys notification --noredact"))), len(re.findall("granted=true", sh(f"dumpsys package {P}"))))
    was = facts()
    page("notifications", "notif_group"); hold(True); clear(); n = ui(); sh("input tap %d %d" % at("The newest message", n)); time.sleep(.8); a = shown()
    sh("input keyevent 4"); time.sleep(.5); page("search", "density"); hold(True); sh("input tap %d %d" % at("Most")); time.sleep(.8); b = shown(); sh("input keyevent 4")
    check("nothing counted, posted or granted", a and b and facts() == was, f"{was} {facts()}")
def reader():
    sh("settings put secure enabled_accessibility_services dev.cleanroom.a11yprobe/.ProbeService; settings put secure accessibility_enabled 1; settings put secure touch_exploration_enabled 1"); time.sleep(1.5)
    on = "touchExplorationEnabled=true" in sh("dumpsys accessibility") or "isTouchExplorationEnabled=true" in sh("dumpsys accessibility")
    page("clock", "clock_size"); clear(); sh("input tap 700 1530; sleep .1; input tap 700 1530"); time.sleep(.3); v = stored("clock_look"); page("applist", "recent_apps", False); x, y = at("Recently installed apps at the end"); sh(f"input tap {x} {y}; sleep .05; input tap {x} {y}"); time.sleep(.8)
    check("touch exploration: always opaque", on and not any(l.startswith("transparent") for l in log()), f"touch exploration {on}")
    sh("settings delete secure enabled_accessibility_services; settings put secure accessibility_enabled 0; settings put secure touch_exploration_enabled 0")
def split():
    """Settings in a floating window, which doesn't fill the screen."""
    sh("am force-stop " + P + "; settings put global enable_freeform_support 1; settings put global force_resizable_activities 1")
    sh(f"am start -W --windowingMode 5 -n {P}/.SettingsActivity >/dev/null"); time.sleep(1.5)
    small = "mWindowingMode=freeform" in sh("dumpsys activity activities") or "mode=freeform" in sh("dumpsys activity activities")
    page("applist", "recent_apps", False); clear(); x, y = at("Recently installed apps at the end"); sh(f"input tap {x} {y}"); time.sleep(.8)
    check("a window that doesn't fill the screen: opaque", small and not any(l.startswith("transparent") for l in log()), f"floating {small}")
    sh("am force-stop " + P + "; settings delete global enable_freeform_support; settings delete global force_resizable_activities"); sh("input keyevent 3"); time.sleep(1.5)
def other():
    """Settings opened with another launcher as the default one, from the recent apps and after the process ended: this launcher's Home stands behind."""
    was = sh("cmd role get-role-holders android.app.role.HOME").strip(); o2 = [x.split("/")[0].strip() for x in sh("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME").splitlines() if "/" in x and P not in x and "settings" not in x.lower()]
    for how in ("default", "another", "ended"):
        if how == "another" and o2: sh(f"cmd role add-role-holder android.app.role.HOME {o2[0]}"); sh("input keyevent 3"); time.sleep(1)
        if how == "ended": sh(f"am force-stop {P}")
        sh(f"am start -W -n {P}/.SettingsActivity >/dev/null"); time.sleep(.8)
        page("clock", "clock_size"); hold(True); clear(); sh("input tap 400 1530"); time.sleep(.5)
        if not shown(): sh("input tap 780 1530"); time.sleep(.6)
        time.sleep(.6); print(" ", stamps()[-2:])
        subprocess.run(f"adb -s {o.s} exec-out screencap -p > /tmp/behind-{how}.png", shell=True)
        check(f"behind settings, launcher {how}", shown(), f"/tmp/behind-{how}.png"); hold(False); sh("input keyevent 4")
    sh(f"cmd role add-role-holder android.app.role.HOME {was or P}"); sh("input keyevent 3"); time.sleep(1)
names = o.names or ["touch", "home", "quick", "times", "longer", "keys", "still", "quiet"]
cmd("--es mode advanced")
for n in names: cmd("--es op open --es page clock"); time.sleep(1); hold(False); globals()[n](); hold(False)
print(f"{bad} wrong"); sys.exit(bad > 0)
