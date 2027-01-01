#!/usr/bin/env python3
"""Task 025, T1, T10, T11, T13: the built settings pages against the table (debug build on an emulator).

    tools/settings_check.py SERIAL [TABLE]      TABLE: docs/DECISIONS.md (default) or the task's own text

Sets the launcher's settings through DEBUG_SETTINGS and leaves them at their defaults. Prints one line per check and the counts.
"""
import os, re, subprocess, sys, time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
S = sys.argv[1]
P = 'dev.cleanroom.launcher'
bad = 0


def sh(*a):
    return subprocess.run(['adb', '-s', S, 'shell', *a], capture_output=True, text=True).stdout


def dbg(*a):
    sh('logcat', '-c')
    sh('am', 'broadcast', '-a', P + '.DEBUG_SETTINGS', '-n', P + '/.settings.SettingsDebugReceiver', *a)
    for _ in range(60):
        out = sh('logcat', '-d', '-s', 'WeirSettings:I')
        if 'WeirSettings:' in out:
            return out.strip().splitlines()[-1].split('WeirSettings: ')[-1]
        time.sleep(.1)
    return ''


def check(what, ok, more=''):
    global bad
    bad += not ok
    print(('ok    ' if ok else 'WRONG ') + what + ('' if ok else '  ' + str(more)[:1500]))


def table(path):
    """[no, id, row, page, card, name, was, mode]"""
    kt = open(ROOT + '/app/src/main/kotlin/dev/cleanroom/launcher/settings/SettingsTable.kt').read()
    ids = {m[0]: m[1:] for m in re.findall(r'e\("([^"]+)", "([^"]+)", "([^"]+)"', kt)}
    text, out, page, card = open(path).read(), [], None, ''
    if '| # | Id | Row |' in text:
        for l in text[text.index('| # | Id | Row |'):].splitlines()[2:]:
            if not l.startswith('|'):
                break
            c = [x.strip() for x in l.strip('|').split('|')]
            out.append(c[:6] + [c[7], c[8]])
        return out
    for l in text[text.index('## Every setting'):text.index('### What a row depends on')].splitlines():
        if l.startswith('### '):
            page, card = l[4:].strip(), ''
        elif l.startswith('|') and l[2] not in '#-':
            c = [x.strip() for x in l.strip('|').split('|')]
            card = c[1] or card
            no = c[0] or '9b'
            out.append([no, *ids[no], page, card, c[2], c[4], c[5]])
    return out


def rows(extra=()):
    said = dbg('--es', 'op', 'list', *extra)
    text = subprocess.run(['adb', '-s', S, 'exec-out', 'run-as', P, 'cat', 'files/settings-rows.tsv'], capture_output=True, text=True).stdout.splitlines()
    more = {l.split('\t')[1]: int(l.split('\t')[2]) for l in text if l.startswith('#more')}
    head = text[0].split('\t')
    return [dict(zip(head, l.split('\t'))) for l in text[1:] if not l.startswith('#more')], more, said


T = table(sys.argv[2] if len(sys.argv) > 2 else ROOT + '/docs/DECISIONS.md')
PAGES = list(dict.fromkeys(t[3] for t in T))
KNOWN = {t[2] for t in T}
first = {}
for t in T:
    first.setdefault(t[2], t)
UNCOUNTED = ('lock_preview', 'lock_help', 'lock_why', 'lock_own')  # 032 D1, D2, E
norm = lambda s: s.replace('’', "'")

for p in ('READ_CALENDAR', 'READ_CONTACTS', 'READ_SMS', 'ACTIVITY_RECOGNITION'):
    sh('pm', 'grant', P, 'android.permission.' + p)
sh('cmd', 'notification', 'allow_listener', P + "/" + P + ".notif.LauncherNotificationListener")


def want(mode):
    out = []
    for t in first.values():
        merged = [x for x in T if x[2] == t[2]]
        adv = all(x[7] == 'Advanced' for x in merged) if t[1] == t[2] else t[7] == 'Advanced'
        if t[1] == t[2]:
            adv = t[7] == 'Advanced'
        name = t[5].split(' › ')[0]
        if mode == 'advanced' or not adv:
            out.append((t[3], t[4], t[2], name))
    return out


# T1: everything in effect.
dbg('--es', 'op', 'reset')
dbg('--es', 'op', 'effect', '--es', 'pack', 'dev.cleanroom.testpack.light')
time.sleep(2)
dbg('--es', 'op', 'open')
time.sleep(1.5)
for _ in range(20):  # until the pack is read
    if not any(r['id'] == 'icon_color' and r['dimmed'] for r in rows(('--ez', 'all', 'true'))[0]):
        break
    time.sleep(.5)
counts = {}
for mode in ('simple', 'advanced'):
    dbg('--es', 'mode', mode)
    got, _, _ = rows()
    here = [(r['page'], r['card'], r['id'], norm(r['name'])) for r in got if r['page'] != 'About' and r['id'] not in UNCOUNTED]
    w = [(a, b, c, norm(d)) for a, b, c, d in want(mode)]
    counts[mode] = len(here)
    check(f'T1 {mode}: pages, cards, rows, names and order, {len(here)} rows', here == w, [x for x in zip(here, w) if x[0] != x[1]][:3] or (len(here), len(w), set(w) ^ set(here)))
    check(f'T1 {mode}: none dimmed', not any(r['dimmed'] for r in got), [(r['id'], r['line']) for r in got if r['dimmed']])
full, _, _ = rows(('--ez', 'all', 'true'))
check('T1 the settings inside rows', {t[1] for t in T} == {r['id'] for r in full if r['id'] in KNOWN and first[r['id']][1] == r['id']} | {x.split('=')[0] for r in full for x in r['inside'].split('; ') if x},
      {t[1] for t in T} ^ ({r['id'] for r in full} | {x.split('=')[0] for r in full for x in r['inside'].split('; ') if x}))
inside = {x.split('=')[0]: norm(x.split('=', 1)[1]) for r in full for x in r['inside'].split('; ') if x}
for t in T:
    if t[1] in inside and ' › ' in t[5] and t[1] not in ('weather_where',):
        if inside[t[1]] != norm(t[5].split(' › ')[1]):
            check('T1 name inside ' + t[1], False, (inside[t[1]], t[5]))
check('counts 32 and 70', counts == {'simple': 32, 'advanced': 70}, counts)

# T10: the numbers of "More in Advanced".
NO_COUNT = {'companion_same', 'picks_reset'}
every = {p: sum(t[3] == p and t[7] == 'Advanced' and t[1] not in NO_COUNT for t in T) for p in PAGES}
for name, op, expect in (('none', 'reset', {p: 0 for p in PAGES}), ('one', 'one', {p: 1 for p in PAGES}), ('all', 'fill', every)):
    dbg('--es', 'op', op)
    time.sleep(1)
    _, more, _ = rows(('--ez', 'all', 'true'))
    check(f'T10 {name} changed: {more}', more == expect, expect)
dbg('--es', 'op', 'nothing')
time.sleep(1)
_, more, _ = rows(('--ez', 'all', 'true'))
# Another theme and no background: the depth is kept per theme, and the background is one of the numbers.
check(f'T10 with rows without effect left out: {more}', more == {**every, 'Appearance': every['Appearance'] - 1, 'Icons': every['Icons'] - 1}, every)

# T11: nothing in effect.
dbg('--es', 'op', 'reset')
dbg('--es', 'op', 'nothing')
time.sleep(1)
dbg('--es', 'mode', 'advanced')
a, _, _ = rows()
dim = {r['id'] for r in a if r['dimmed']}
expect = set('lock_speed lock_length lock_preview companion_animate companion_follow parallax_scroll parallax_tilt icons_uncovered icon_color plate_shape note_color clock_layout clock_size clock_align clock_weight clock_date_weight clock_show '
             'weather_where weather_tap weather_every weather_unit agenda_calendars agenda_range dot_position dot_gestures dot_icon notif_hide applist_preview applist_swipes notif_group notif_last notif_call'.split())
check(f'T11 advanced: {len(dim)} dimmed', dim == expect, dim ^ expect)
check('T11 each with its reason', all(r['line'] for r in a if r['dimmed']))
dbg('--es', 'mode', 'simple')
s, _, _ = rows()
left = {t[2] for t in first.values() if t[7] == 'both'} - {r['id'] for r in s}
check(f'T11 simple: left out {sorted(left)}', left == {i for i in expect if i in first and first[i][7] == 'both'}, left ^ expect)
check('T11 the clock\'s line stands in both', all(any(r['id'] == 'clock_off' for r in x) for x in (a, s)))

# T13: search.
queries = []
for t in T:
    name = t[5].split(' › ')[-1]
    if t[1] == 'weather_where':
        name = 'Weather for'
    if t[1] == 'companion_same':
        name = 'Always use the same one'
    queries.append((norm(name), t[1]))
    if t[6] not in ('–', '-', ''):
        for n in t[6].split(','):
            queries.append((n.strip(), t[1]))
for q, i in (('how the clock is drawn', 'clock_size'), ('how the clock is drawn', 'clock_align'), ('how the clock is drawn', 'clock_weight'), ('how the clock is drawn', 'clock_date_weight'),
             ('top area height', 'top_height'), ('parallax', 'parallax_scroll'), ('parallax', 'parallax_tilt'), ('plate', 'icon_plate'), ('plate', 'plate_shape'), ('density', 'density'),
             ('category', 'icons_uncovered'), ('travel', 'letter_travel'), ('spread', 'letter_distance'), ('night mode', 'light_dark'), ('gyroscope', 'parallax_tilt'), ('music', 'media'),
             ('thumb', 'letter_distance'), ('sleep', 'lock_taps'), ('lock', 'lock_anim'), ('screen off', 'lock_anim'), ('turn off', 'lock_anim'), ('TV', 'lock_anim'), ('television', 'lock_anim'), ('duration', 'lock_speed'),
             ('duration', 'lock_length'), ('speed', 'lock_speed'), ('lock animation', 'lock_anim'), ('CRT sideways', 'lock_anim'), ('Relaxed', 'lock_speed'), ('iris', 'lock_anim')):
    queries.append((q, i))
# QA r40 part B: the row's whole name in the table, its ten everyday words, and those of settings/EverydayWords.kt.
for q, i in (("weather for this phone's location or a place", 'weather_where'), ('font', 'size'), ('font size', 'size'), ('bigger', 'size'), ('photo', 'wallpaper'), ('shake', 'parallax_tilt'), ('left handed', 'strip_side'),
             ('play store', 'store'), ('badge', 'notif'), ('badge', 'applist_preview'), ('privacy', 'notif_hide'), ('hide', 'notif_hide'), ('hide', 'strip')):
    queries.append((q, i))
for i, words in re.findall(r'"(\w+)" to "([^"]*)"', open(ROOT + '/app/src/main/kotlin/dev/cleanroom/launcher/settings/EverydayWords.kt').read()):
    queries += [(w, i) for w in words.split()]
gone = {'clock_look': ['clock_size', 'clock_align', 'clock_weight', 'clock_date_weight']}
row_of = {t[1]: t[2] for t in T}
for l in open(ROOT + '/app/src/test/resources/settings-0.9.0.tsv'):
    c = l.rstrip('\n').split('\t')
    if c[0] in ('notif_broken', 'quick_access', 'about_source'):  # not in every build
        continue
    for word in {w for x in c[1:] for w in re.findall(r"\w+", x)}:
        for i in gone.get(c[0], [c[0]]):
            queries.append((word, i))
uniq = list(dict.fromkeys(q for q, _ in queries))
open('/tmp/settings-queries.txt', 'w').write('\n'.join(uniq) + '\n')
subprocess.run(['adb', '-s', S, 'push', '-q', '/tmp/settings-queries.txt', '/data/local/tmp/q.txt'], capture_output=True)
for mode in ('simple', 'advanced'):
    dbg('--es', 'mode', mode)
    sh('cat /data/local/tmp/q.txt | run-as ' + P + ' sh -c "cat > files/settings-queries.txt"')
    said = dbg('--es', 'op', 'search')
    text = subprocess.run(['adb', '-s', S, 'exec-out', 'run-as', P, 'cat', 'files/settings-hits.tsv'], capture_output=True, text=True).stdout
    hits = {l.split('\t')[0]: l.split('\t')[1].split() for l in text.splitlines()}
    miss = [(q, i) for q, i in queries if i not in hits.get(q, []) and row_of.get(i, i) not in hits.get(q, [])]
    check(f'T13 {mode}: {len(queries)} names and words, {said}', not miss, miss[:20])
dbg('--es', 'op', 'reset')
print('wrong:', bad)
sys.exit(bad > 0)
