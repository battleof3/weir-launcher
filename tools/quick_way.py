#!/usr/bin/env python3
"""The way to the quick settings (answer 022, criteria 1 to 6), on a debug build and a rooted emulator with the launcher as its home app.

    tools/quick_way.py [-s serial] [--by swipe|dot] [--side right|left] [part ...]
    tools/quick_way.py [-s serial] [--by swipe|dot] [--side right|left] swipes [N]      N plain requests, and what each opened

Parts: slow busy silent error access back day clock still wait again settings (no part: all but swipes; about four minutes, less when given in
two halves to two emulators). A request is a real swipe at the screen's edge, or a tap on the dot button. What is open is asked from the
system 4 s after the request; the times are those of the launcher's own log (WeirQuick). 'access' switches the accessibility service on and off
again, 'clock' sets the device's clock back and right again. The launcher's settings are put to their defaults first.
"""
import os, re, subprocess, sys, time
HERE = os.path.dirname(os.path.abspath(__file__))
P = 'dev.cleanroom.launcher'
args = sys.argv[1:]; serial = os.environ.get('ANDROID_SERIAL', 'emulator-5554'); by = 'swipe'; side = 'right'
while args and args[0].startswith('-'):
    k, v, args = args[0], args[1], args[2:]
    if k == '-s': serial = v
    elif k == '--by': by = v
    elif k == '--side': side = v
SERVICE = f'{P}/{P}.dot.LockService'
wrong = 0


def sh(c, t=60): return subprocess.run(['adb', '-s', serial, 'shell', c], capture_output=True, text=True, timeout=t).stdout


def check(name, ok, seen=''):
    global wrong
    wrong += not ok
    print(('PASS ' if ok else 'FAIL ') + name + (f'  {seen}' if seen or not ok else ''), flush=True)


def aid(*a):
    """The debug command, with everything it can set back to nothing first."""
    line = a if a[:1] == ('quick_forget',) else ('quick', '--es fails no', '--ei late 0', '--ei fallback_late 0', *a)
    sh(f'am broadcast -a {P}.DEBUG_TOUCH -n {P}/.ui.TouchDebugReceiver --es op {" ".join(line)} >/dev/null')


def panel():
    d = sh("dumpsys activity service com.android.systemui/.SystemUIService | grep -E '^ *(panelExpanded|mQsExpanded): '")
    return 'none' if 'panelExpanded: true' not in d else 'quick' if 'mQsExpanded: true' in d else 'shade'


def home():
    sh('cmd statusbar collapse')
    for _ in range(20):
        if f'{P}/' in sh('dumpsys window | grep mCurrentFocus') and panel() == 'none': break
        time.sleep(.2)
    time.sleep(1)  # the panel takes touches while it closes


def start():
    sh(f'am start -a android.settings.SETTINGS >/dev/null; sleep 0.7; am force-stop {P}; am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null')
    time.sleep(2.5); home()


W, H = map(int, re.findall(r'(\d+)x(\d+)', sh('wm size'))[-1])
DP = int(re.findall(r'\d+', sh('wm density'))[-1]) / 160
dot = None


def gesture():
    if by == 'swipe':
        x = W - int(12 * DP) if side == 'right' else int(12 * DP)
        return f'input swipe {x} 600 {x} 1000 150'
    return f'input tap {dot[0]} {dot[1]}'


def ask(extra='', wait=4.0):
    """One request; [extra]: shell commands after it. What is open 4 s later, how long after the request the fallback was asked, and the log."""
    sh('logcat -c')
    sh(gesture() + (f'; {extra}' if extra else ''))
    time.sleep(wait)
    return look()


def look():
    p = panel()
    log = [(float(m[1]), m[2]) for m in re.finditer(r'(?m)^\s*(\d+\.\d+).*WeirQuick\s*: (.*?)\s*$', sh('logcat -d -v epoch -s WeirQuick:I'))]
    fall = [t for t, x in log if x.startswith('fallback:')]
    return p, (round(fall[0] - log[0][0], 2) if fall else None), len(fall), [x for _, x in log]


def counted(log): return any(x.startswith('counted') for x in log)
def many(n, **k):
    out = []
    for _ in range(n): out.append(ask(**k)); home()
    return out


def show(r): return ' | '.join(f'{p} {t if t is not None else "-"}' for p, t, _, _ in r)


def mark(): aid('quick_forget'); aid('--es fails error'); many(2, wait=1.0); aid()


def slow():
    aid('quick_forget'); aid('--ei late 1000'); r = many(5)
    check('1 slow: the quick settings each time, nothing counted', all(p == 'quick' and n == 0 and not counted(l) for p, _, n, l in r), show(r))


def busy():
    aid('quick_forget'); aid('--es fails silent', '--ei fallback_late 800'); r = many(5)
    check('2 busy: one panel, nothing counted', all(p == 'shade' and n == 1 and not counted(l) for p, _, n, l in r), show(r))


def failing(kind, want='shade'):
    aid('quick_forget'); aid(f'--es fails {kind}'); r = many(3)
    first = all(1.5 <= t <= 1.8 for _, t, _, _ in r[:2]) if kind == 'silent' else all(t < .1 for _, t, _, _ in r[:2])
    check(f'3 {kind}, fallback {want}', first and r[2][1] < .1 and all(p == want and n == 1 for p, _, n, _ in r) and all(counted(l) for *_, l in r[:2]) and not counted(r[2][3]), show(r))


def access():
    # A force stop takes the access away, so it is given after the start.
    sh(f'settings put secure enabled_accessibility_services {SERVICE}; settings put secure accessibility_enabled 1'); time.sleep(3)
    failing('silent', 'quick'); failing('error', 'quick')
    mark()
    sh(f'kill $(pidof {P})'); time.sleep(4); home()
    r = many(2)
    check('4 access on: no retry after a start', all(p == 'quick' and n == 1 and not any('a retry' in x.replace('not a retry', '') for x in l) for p, _, n, l in r), show(r))
    sh('settings delete secure enabled_accessibility_services; settings put secure accessibility_enabled 0'); time.sleep(1)


def way_back(name, prepare, n, before=True):
    mark()
    if before:
        r = many(1); check(f'4 {name}: before, the fallback at once', r[0][0] == 'shade' and r[0][1] < .1, show(r))
    prepare(); r = many(n)
    check(f'4 {name}: {n} open the quick settings, the first clears the mark', all(p == 'quick' and k == 0 for p, _, k, _ in r) and any('worked; a retry; counted 0, no mark' in x for x in r[0][3]), show(r))


def back(): way_back('force stop and start', start, 6)
def day(): way_back('mark 25 hours older', lambda: aid('--ei older 25'), 2, before=False)


def clock():
    auto = sh('settings get global auto_time').strip()
    try: way_back('clock two days back', lambda: (sh('settings put global auto_time 0; date $(date -d "@$(($(date +%s) - 172800))" +%m%d%H%M%Y.%S) >/dev/null'), time.sleep(1)), 2, before=False)
    finally: sh(f'date $(date -d "@{int(time.time())}" +%m%d%H%M%Y.%S) >/dev/null; settings put global auto_time {auto}')


def still():
    mark(); start(); aid('--es fails silent'); r = many(2)
    check('4 still silent after a start: the first waits, the second doesn\'t', 1.5 <= r[0][1] <= 1.8 and r[1][1] < .1 and all(p == 'shade' for p, *_ in r), show(r))


def wait():
    aid('quick_forget'); aid('--es fails silent')
    x = W // 2
    # A letter on the strip opens the list. The strip's place is where the debug command says it is.
    strip = (W - int(20 * DP), int(H * .62)) if side == 'right' else (int(20 * DP), int(H * .62))
    p, t, n, l = ask(f'sleep 0.4; input swipe {strip[0]} {strip[1]} {strip[0]} {strip[1] + 5} 120', wait=4.5)
    check('5 the app list opened during the wait: no panel, nothing counted', p == 'none' and n == 0 and any('something else' in x for x in l) and not counted(l), f'{p} {l}')
    sh('input keyevent BACK'); time.sleep(1); home()


def again():
    aid('quick_forget'); aid('--es fails silent')
    p, t, n, l = ask(f'sleep 0.4; {gesture()}')
    check('5 asked again: the fallback once, 1.5 to 1.8 s after the first', p == 'shade' and n == 1 and 1.5 <= t <= 1.8 and any('asked again' in x for x in l), f'{p} {t} {l}')
    home()


def settings():
    S = f'am broadcast -a {P}.DEBUG_SETTINGS -n {P}/.settings.SettingsDebugReceiver'
    OLD = ('allow opening the quick settings', 'this phone opens the quick settings only with accessibility access')

    def state():
        sh(f'{S} --es op open --es page home >/dev/null'); time.sleep(1.5)
        sh(f'{S} --es op list --ez all true >/dev/null'); time.sleep(1)
        t = sh(f'cat /data/data/{P}/files/settings-rows.tsv')
        row = 'quick_access' in t; note = "didn’t open lately" in t
        sh(f"printf '{OLD[0]}\\n{OLD[1]}\\n' > /data/data/{P}/files/settings-queries.txt; {S} --es op search >/dev/null"); time.sleep(1)
        hits = sh(f'cat /data/data/{P}/files/settings-hits.tsv').splitlines()
        sh('am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null'); time.sleep(1); home()
        return row, note, hits
    mark(); a = state()
    check('6 the note and the row with the mark', a[0] and a[1], a[:2])
    check('6 both found by the old words', len(a[2]) >= 2 and all('quick_side' in h or 'quick_access' in h for h in a[2]), a[2])
    start(); a = state(); check('6 also after a start', a[0] and a[1], a[:2])
    aid('--ei older 25'); a = state(); check('6 gone with the mark 25 hours old', not a[0] and not a[1], a[:2])
    mark(); start(); many(1); a = state(); check('6 gone after a success', not a[0] and not a[1], a[:2])
    check('6 without the row only the setting is found', 'quick_side' in a[2][1] and not any('quick_access' in h for h in a[2]), a[2])


subprocess.run([HERE + '/state.py', '-s', serial, 'fav=5', 'dot.tap=open_quick_settings', 'strip_left=' + ('true' if side == 'left' else 'false')], capture_output=True)
start()
if by == 'dot':
    sh('uiautomator dump /sdcard/u.xml >/dev/null'); x = sh('cat /sdcard/u.xml')
    m = [b for n, b in re.findall(r'content-desc="([^"]*)"[^>]*?bounds="(\[[^"]*)"', x) if 'quick settings' in n.lower()]
    if not m: sys.exit('no dot button found: ' + ', '.join(re.findall(r'content-desc="([^"]+)"', x)))
    a = list(map(int, re.findall(r'\d+', m[-1]))); dot = ((a[0] + a[2]) // 2, (a[1] + a[3]) // 2)
if args[:1] == ['swipes']:
    r = many(int(args[1]) if len(args) > 1 else 10)
    print(f'{by}, {side}: ' + ', '.join(f'{sum(p == k for p, *_ in r)} {k}' for k in ('quick', 'shade', 'none')) + f'; counted {sum(counted(l) for *_, l in r)}; asked {sum(bool(l) for *_, l in r)}', flush=True)
    sys.exit()
PARTS = dict(slow=slow, busy=busy, silent=lambda: failing('silent'), error=lambda: failing('error'), access=access, back=back, day=day, clock=clock, still=still, wait=wait, again=again, settings=settings)
for a in args or PARTS: PARTS[a]()
aid('quick_forget'); aid(); home()
print(f'{by}: {wrong} wrong')
sys.exit(bool(wrong))
