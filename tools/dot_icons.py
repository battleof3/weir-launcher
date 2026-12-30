#!/usr/bin/env python3
"""Task 027 T1 to T3: the size of the dot button's icons as drawn (debug build, samples "shapes" installed, Home in front).

    tools/dot_icons.py SERIAL             every icon at rest and in the previews in the theme in use; prints one line per picture and the count of wrong ones
    tools/dot_icons.py SERIAL --kinds     one of each kind; prints only what is wrong, and the count

The drawn pixels are those that differ from the same button without an icon. Samples are magenta; what doesn't count is cyan.
"""
import re, subprocess, sys, time
import numpy as np

S = sys.argv[1]
P = 'dev.cleanroom.launcher'
SH = 'dev.cleanroom.sample.shapes'
M = np.array([0xE6, 0x00, 0x7E], float); C = np.array([0x00, 0xB8, 0xD4], float)


def adb(*a, raw=False):
    r = subprocess.run(['adb', '-s', S, *a], capture_output=True).stdout
    return r if raw else r.decode(errors='replace')


def dot(*a, wait='.'):
    adb('shell', 'logcat', '-c')
    adb('shell', 'am', 'broadcast', '-a', P + '.DEBUG_DOT', '-n', P + '/.dot.DotDebugReceiver', *a)
    for _ in range(60):
        m = re.findall(r'WeirDot *: (.*)', adb('shell', 'logcat', '-d', '-s', 'WeirDot:I'))
        if m: return m[-1]
        time.sleep(.05)


def screen():
    b = adb('exec-out', 'screencap', raw=True)
    w, h = np.frombuffer(b[:8], '<u4')
    return np.frombuffer(b[len(b) - w * h * 4:], np.uint8).reshape(h, w, 4)[:, :, :3].astype(float)


def place(tries=4):
    x = adb('exec-out', 'uiautomator', 'dump', '/dev/tty')
    d = int(re.findall(r'density: (\d+)', adb('shell', 'wm', 'density'))[-1]) / 160
    for n in re.findall(r'<node [^>]*>', x):
        b = list(map(int, re.findall(r'\d+', re.search(r'bounds="([^"]*)"', n)[1])))
        if abs(b[2] - b[0] - 56 * d) < 2 and abs(b[3] - b[1] - 56 * d) < 2 and 'android.widget.Button' in n: return b, d
    if tries: time.sleep(.4); return place(tries - 1)  # the dump misses a screen that still moves
    sys.exit('no button on the screen')


def measure(box, d, blank, img, kind):
    """long side, width, height, middle's offset, cyan's bounds; all in dp"""
    a = blank[box[1]:box[3], box[0]:box[2]]; b = img[box[1]:box[3], box[0]:box[2]]
    diff = np.linalg.norm(b - a, axis=2)
    if kind == 'mono':
        top = diff.max()
        on = diff > top * .4; second = np.zeros_like(on)
    else:
        near = lambda c: np.linalg.norm(b - c, axis=2)
        v = M - a; share = ((b - a) * v).sum(2) / np.maximum((v * v).sum(2), 1)
        on = (share > .4) & (near(M) < near(C)) & (diff > 20)
        second = (diff > 12) & ~on & ((b - a)[:, :, 2] - (b - a)[:, :, 0] > 12)  # turned toward cyan, on a button of any color
    if not on.any(): return None
    ys, xs = np.where(on)
    w, h = (xs.max() - xs.min() + 1) / d, (ys.max() - ys.min() + 1) / d
    m = ((xs.max() + xs.min() + 1) / 2 / d - 28, (ys.max() + ys.min() + 1) / 2 / d - 28)
    sec = None
    if second.any(): y2, x2 = np.where(second); sec = tuple(round(float(v), 1) for v in (x2.min() / d - 28, y2.min() / d - 28, (x2.max() + 1) / d - 28, (y2.max() + 1) / d - 28))
    return max(w, h), w, h, m, sec


G = ['swipe_up', 'swipe_down', 'swipe_left', 'swipe_right', 'double_tap', 'long_press', 'tap']
ALIAS = lambda n: f"app:{SH}/dev.cleanroom.sample.{n}"
COLOR = [('Margins', 23), ('Disc', 23), ('Square', 23), ('Mid', 25.5), ('Two', 25.5), ('Part', 24.33), ('Stray', 23), ('Shadow', 23), ('Line', 25.5), ('Ring', 25.5),
         ('Bar', 25.5), ('Tall', 25.5), ('Open', 25.5), ('Star', 25.5)]
wrong = 0


def main():
    global wrong
    box, d = place()
    jobs = []
    for n, want in COLOR: jobs.append((ALIAS(n), 'color', want, n))
    jobs.append((ALIAS('Halo'), 'color', None, 'Halo (faint disc, exception)'))
    jobs.append((f'shortcut:{SH}/bar', 'color', 23, 'a shortcut'))
    jobs += [(ALIAS('Layered'), 'mono', 25.5, 'single-color layer')]
    kinds = '--kinds' in sys.argv
    if not kinds: jobs += [(b, 'mono', 25.5, b) for b in ('open_search', 'open_agenda', 'open_settings')]
    jobs += [(ALIAS('Empty'), 'mono', 25.5, 'empty picture: the neutral symbol')]
    if kinds: jobs = [(ALIAS('Disc'), 'color', 23, 'Disc'), (ALIAS('Square'), 'color', 23, 'Square'), (ALIAS('Bar'), 'color', 25.5, 'Bar'), (ALIAS('Halo'), 'color', None, 'Halo'),
                      (f'shortcut:{SH}/bar', 'color', 23, 'a shortcut'), (ALIAS('Layered'), 'mono', 25.5, 'layer'), ('open_search', 'mono', 25.5, 'search')]
    adb('shell', 'cmd', 'statusbar', 'collapse')

    def report(name, where, kind, want, blank, img, press):
        global wrong
        r = measure(box, d, blank, img, kind)
        if r is None: wrong += 1; print(f'WRONG {where:12} {name}: nothing drawn'); return
        k = .94 if press else 1
        long, w, h, m, sec = r
        ok = (want is None or abs(long / k - want) <= 1) and max(abs(m[0]), abs(m[1])) <= .5
        if want is None: ok = ok and sec is not None and max(map(abs, sec)) / k <= 16.6 and max(map(abs, sec)) / k > 15
        wrong += not ok
        if not ok or not kinds: print(f"{'ok   ' if ok else 'WRONG'} {where:12} {name}: {w / k:.1f} x {h / k:.1f} dp" + (f' (rule {want})' if want else '') + f', middle {m[0]:+.1f} {m[1]:+.1f}' + (f', cyan {sec}' if sec else ''))

    # Previews: seven at a time, on the pressed button.
    for i in range(0, len(jobs), 7):
        part = jobs[i:i + 7]
        dot('--es', 'op', 'symbol', '--es', 'to', 'none')
        for g, j in zip(G, part): dot('--es', 'op', 'set', '--es', 'gesture', g, '--es', 'to', j[0])
        time.sleep(1.2)
        dot('--es', 'op', 'hold', '--es', 'gesture', G[0]); dot('--es', 'op', 'blank'); time.sleep(.3); blank = screen()
        for g, (to, kind, want, name) in zip(G, part):
            if dot('--es', 'op', 'hold', '--es', 'gesture', g) != 'held': wrong += 1; print('WRONG no icon', name); continue
            time.sleep(.12); report(name, g, kind, want, blank, screen(), True)
    # At rest: the ten symbols, then icons of apps.
    dot('--es', 'op', 'hold', '--es', 'gesture', 'rest'); time.sleep(.2); dot('--es', 'op', 'blank'); time.sleep(.25); blank = screen()
    syms = 'dot ring plus star heart bolt diamond moon sun drop'.split()
    for s in syms[3:5] if kinds else syms:
        dot('--es', 'op', 'symbol', '--es', 'to', s); time.sleep(.1); dot('--es', 'op', 'hold', '--es', 'gesture', 'rest'); time.sleep(.12)
        report('symbol ' + s, 'rest', 'mono', 25.5, blank, screen(), False)
    dot('--es', 'op', 'symbol', '--es', 'to', 'none')
    for n, want in [('Square', 23), ('Tall', 25.5)] if kinds else COLOR:
        dot('--es', 'op', 'set', '--es', 'gesture', 'tap', '--es', 'to', ALIAS(n)); time.sleep(.7); dot('--es', 'op', 'hold', '--es', 'gesture', 'rest'); time.sleep(.15)
        report(n, 'rest', 'color', want, blank, screen(), False)
    print('wrong:', wrong)


if __name__ == '__main__': main()
