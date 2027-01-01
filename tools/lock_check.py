#!/usr/bin/env python3
"""Task 032: the lock animation on a rooted emulator with the debug build, a lock screen without a PIN and the launcher's accessibility access on.

    tools/lock_check.py SERIAL NAME...     fails block access refused silent keys power shade app call random timeout still none killed ended
    tools/lock_check.py SERIAL unlock N [pin] [quick]     N locks and unlocks from recordings; pin: with a PIN; quick: woken again at once
    tools/lock_check.py SERIAL times N MS [SCALE]         first frame, request and frames of N locks, medians

(540, 800) has to be empty on Home. Needs ffmpeg for `unlock`.
"""
import os, re, statistics, subprocess, sys, tempfile, time

S, P = sys.argv[1], 'dev.cleanroom.launcher'
STYLES = 'crt crt_sideways fade shrink iris shutter tiles blinds'.split()
bad = 0


def sh(c, **k): return subprocess.run(['adb', '-s', S, 'shell', c], capture_output=True, text=True, **k).stdout
def L(a): sh(f'am broadcast -a {P}.DEBUG_LOCK -n {P}/.lock.LockDebugReceiver {a}')
def log(): return [l.split(': ', 1)[1] for l in sh("logcat -d -s WeirLock:I WeirTap:I AndroidRuntime:E").splitlines() if ': ' in l]
def asleep(): return 'Awake' not in sh('dumpsys power | grep mWakefulness=')
def locked(): return 'mDreamingLockscreen=true' in sh('dumpsys window | grep mDreamingLockscreen') or 'isKeyguardShowing=true' in sh('dumpsys window | grep isKeyguardShowing')
def front(): return sh('dumpsys activity activities | grep -m1 topResumedActivity')


def check(what, ok, more=''):
    global bad
    bad += not ok
    print(('ok    ' if ok else 'WRONG ') + what + ('' if ok else f'   {more}'), flush=True)


def wake(pin=False):
    sh('input keyevent WAKEUP; sleep .4; wm dismiss-keyguard' + ('; sleep .7; input text 1234; input keyevent 66' if pin else '')); time.sleep(1.1)


def home(): sh(f'am start -n {P}/.HomeActivity'); time.sleep(.9)
def shot(): return subprocess.run(['adb', '-s', S, 'exec-out', 'screencap'], capture_output=True).stdout


def lock(then=''):
    """Two taps, then [then] in the same shell, so that it comes in time."""
    sh('logcat -c; input tap 540 800; input tap 540 800' + ('; ' + then if then else ''))


def asked(): return [l for l in log() if l.startswith('asked')]
def ms(l): return int(re.search(r'after (\d+) ms', l)[1])


def put_right():
    L('--es style crt --ei ms 300 --ez anyway false --ef stop -1 --el block 0 --es fails no')
    sh('settings put global animator_duration_scale 1'); wake(); home()


def block():
    L('--el block 2000'); lock(); time.sleep(2.8); a = asked()
    check('main thread blocked: asked once, in time', len(a) == 1 and ms(a[0]) <= 505 and asleep(), a)


def failing(kind):
    L(f'--es fails {kind}'); before = shot(); lock(); time.sleep(.3 + (1.3 if kind == 'silent' else .4)); a = asked(); w = [l for l in log() if l.startswith('whole')]
    d = ms(w[0]) - ms(a[0]) if a and w else -1
    check(f'{kind}: whole {d} ms after the request', len(a) == 1 and 0 <= d <= 1200 and not asleep(), log())
    texts = sh('uiautomator dump /data/local/tmp/l.xml >/dev/null; cat /data/local/tmp/l.xml')
    check(f'{kind}: the message', "couldn't be locked" in texts.replace('&#39;', "'").replace('’', "'"))


def refused(): failing('refused')
def silent(): failing('silent')


def access():
    was = sh('settings get secure enabled_accessibility_services').strip()
    sh('settings put secure enabled_accessibility_services \'""\''); time.sleep(1.2); lock(); time.sleep(.8)
    check('no access: nothing plays', not [l for l in log() if 'first frame' in l] and not asleep(), log())
    sh(f'settings put secure enabled_accessibility_services {was}'); time.sleep(1.2)


def keys():
    L('--ei ms 1500')
    for name, c in (('tap', 'input tap 300 1400'), ('swipe', 'input swipe 540 1700 540 700 60'), ('Back', 'input keyevent BACK'), ('Home', 'input keyevent HOME'), ('a letter', 'input text m')):
        home(); lock('sleep .4; ' + c); time.sleep(1.2); a = asked()
        check(f'{name} at half time: nothing opens, it locks', len(a) == 1 and ms(a[0]) >= 1480 and asleep(), a)
        time.sleep(.6); wake(); check(f'{name}: plain Home after it', 'HomeActivity' in front() and same_home(), front())


PLAIN = None
def same_home():
    """Home as it was, by its views' names (the clock aside)."""
    t = sh('uiautomator dump /data/local/tmp/l.xml >/dev/null; cat /data/local/tmp/l.xml')
    t = re.sub(r'\d+:\d+', '', ' '.join(re.findall(r'(?:text|content-desc)="([^"]+)"', t)))
    global PLAIN
    PLAIN = PLAIN or t
    return t == PLAIN


def power():
    sh('settings put secure lock_screen_lock_after_timeout 600000; settings put secure lockscreen.power_button_instantly_locks 0'); L('--ei ms 1500'); home()
    lock('sleep .3; input keyevent POWER'); time.sleep(.8); a = asked()
    check('power button: off and asked at once', len(a) == 1 and ms(a[0]) < 1200 and asleep(), log())
    time.sleep(.7); check('power button: locked', locked()); wake(); check('power button: Home is whole', same_home() and not asleep())


def over(name, c, want):
    L('--ei ms 1500'); home(); lock('sleep .3; ' + c); time.sleep(1.5); a = asked()
    check(f'{name}: asked at once, locked', len(a) == 1 and ms(a[0]) < 1400 and asleep() and locked(), log()); time.sleep(.5); wake(); sh('cmd statusbar collapse'); home(); check(f'{name}: Home is whole after it', same_home())


def shade(): over('notification shade', 'cmd statusbar expand-notifications', '')
def app(): over('another app', 'am start -n com.android.settings/.Settings', '')
def call(): over('a call', 'am start -a android.intent.action.DIAL', '')


def random():
    L('--es style random --ef stop .5'); home(); seen = []
    for _ in range(50):
        lock(); time.sleep(.12); seen += [l.split()[-1] for l in log() if l.startswith('style')]; L('--ez whole true')
    check(f'random: {len(seen)} locks, {len(set(seen))} styles, none twice in a row', len(seen) == 50 and len(set(seen)) == 8 and all(a != b for a, b in zip(seen, seen[1:])), seen)


def timeout():
    home(); sh('logcat -c; input keyevent POWER'); time.sleep(1.2); check('the power button alone plays nothing', not log() and asleep(), log()); wake()
    t = sh('settings get system screen_off_timeout').strip(); on = sh('settings get global stay_on_while_plugged_in').strip()
    sh('settings put global stay_on_while_plugged_in 0; settings put system screen_off_timeout 3000; logcat -c; input tap 540 800'); time.sleep(13)
    check('the timeout plays nothing', not [l for l in log() if 'first frame' in l] and asleep(), log()); sh(f'settings put system screen_off_timeout {t}; settings put global stay_on_while_plugged_in {on}')


def still():
    sh('settings put global animator_duration_scale 0'); home(); lock(); time.sleep(.7); check('animations off: locks at once, nothing plays', asleep() and not [l for l in log() if 'first frame' in l], log())
def none():
    L('--es style none'); home(); lock(); time.sleep(.7); check('None: locks at once, nothing plays', asleep() and not [l for l in log() if 'first frame' in l], log())


def killed():
    L('--ei ms 1500'); home(); pid = sh(f'pidof {P}').strip(); lock(f'sleep .3; kill -9 {pid}'); ok = False
    for n in range(40):
        time.sleep(.25)
        if asleep(): ok = True; break
    check(f'process ended halfway: locked after about {(n + 1) * .25:.1f} s', ok and locked(), log()); time.sleep(1); wake(); home(); time.sleep(1); check('process ended halfway: Home is whole', same_home())


def ended():
    home(); lock(); time.sleep(1.6); sh(f'kill -9 $(pidof {P})'); time.sleep(.6); wake(); time.sleep(1); check('process ended while the screen was off: Home is whole', same_home())


def unlock():
    """Recorded from before the lock to after the unlock, as the mean brightness of each frame: no light one after the black, and none dark once the screen woke."""
    n, pin, quick = int(sys.argv[3]), 'pin' in sys.argv, 'quick' in sys.argv
    if pin: sh('locksettings set-pin 1234')
    home(); ref = None; wrong = 0; lows = []; d = tempfile.mkdtemp(); f = d + '/u.mp4'
    for i in range(n):
        st = STYLES[i % 8]; L(f'--es style {st}'); sh('logcat -c')
        spot = '1035 1500' if i % 4 == 3 else '540 800'
        sh(f'screenrecord --size 270x600 --time-limit {6 if pin else 5} /data/local/tmp/ul.mp4 & sleep .9; input tap {spot}; input tap {spot}; sleep {.62 if quick else 1.7}; input keyevent WAKEUP; sleep .5; wm dismiss-keyguard; '
           + ('sleep .7; input text 1234; input keyevent 66; ' if pin else '') + 'wait')
        a = asked(); awake = not asleep()
        subprocess.run(['adb', '-s', S, 'pull', '-q', '/data/local/tmp/ul.mp4', f], capture_output=True)
        b = subprocess.run(['ffmpeg', '-v', 'quiet', '-i', f, '-fps_mode', 'passthrough', '-vf', 'scale=45:100', '-f', 'rawvideo', '-pix_fmt', 'gray', '-'], capture_output=True).stdout
        m = [sum(b[k:k + 4500]) / 4500 for k in range(0, len(b) - 4499, 4500)]
        black = next((k for k, v in enumerate(m) if v < 2), len(m)); lit = next((k for k in range(black, len(m)) if m[k] >= 8), len(m))
        flash = lit < len(m) and m[lit] > 120
        low = min(m[lit:] or [0]); last = b[-4500:]; ref = ref or b[:4500]
        diff = sum(abs(x - y) > 24 for x, y in zip(ref, last)) / 4500
        ok = len(a) == 1 and low > 8 and diff < .03 and awake and not flash and len(m) > 20
        lows.append(low); wrong += not ok
        if not ok: print(f'  {i} {st}: asked {len(a)}, light frame {flash}, lowest {low:.0f}, differs {diff:.3f}, {[round(v) for v in m[black:]]}', flush=True); subprocess.run(['cp', f, f'/tmp/unlock_wrong_{i}.mp4'])
        if not awake or diff >= .03: wake(pin); home()
    if pin: sh('locksettings clear --old 1234')
    check(f'unlock: {n - wrong} of {n} whole from the first frame' + (' with a PIN' if pin else '') + (', woken at once' if quick else '') + f', lowest brightness {min(lows):.0f}', wrong == 0)


def times():
    n, length = int(sys.argv[3]), int(sys.argv[4]); scale = float(sys.argv[5]) if len(sys.argv) > 5 else 1
    want = min(length * scale, 3000); L(f'--ei ms {length}'); sh(f'settings put global animator_duration_scale {scale}')
    for st in STYLES if n >= 8 else ['crt']:
        L(f'--es style {st}'); f, r, fr = [], [], []
        for _ in range(n if n < 8 else max(n // 8, 4)):
            lock(); time.sleep(want / 1000 + 1.1); g = ' '.join(log())
            x = re.search(r'first frame after (\d+) ms', g); y = re.search(r'asked by the \w+ after (\d+) ms', g)
            z = re.search(r'whole after \d+ ms, (\d+) frames', g)
            if z: fr.append(int(z[1]))
            if x and y: f.append(int(x[1])); r.append(int(y[1]) - want)
            wake()
        if f: print(f'{st:13} {length} ms x {scale}: first frame {statistics.median(f):.0f} ms (most {max(f)}), request {statistics.median(r):.0f} ms after the end (most {max(r):.0f}), frames {statistics.median(fr or [0]):.0f} of {want * 60 / 1000:.0f}', flush=True)
    sh('settings put global animator_duration_scale 1')


if sys.argv[2] in ('unlock', 'times'): put_right(); globals()[sys.argv[2]]()
else:
    for name in sys.argv[2:]:
        put_right(); same_home(); globals()[name]()
put_right()
print(f'{bad} wrong')
sys.exit(bad > 0)
