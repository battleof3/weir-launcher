import sys, re, subprocess, json, os, statistics
import numpy as np
from PIL import Image
import io

def markers(logfile):
    t0 = None; m = {}
    for line in open(logfile, errors='replace'):
        mm = re.match(r'\s*(\d+\.\d+)\s', line)
        if not mm: continue
        t = float(mm.group(1)) * 1000
        if t0 is None and 'START u0' in line and 'android.intent.category.HOME' in line and 'dev.cleanroom.launcher' in line: t0 = t
        g = re.search(r'LauncherPerf\s*:\s*(\w+)', line) or re.search(r'LauncherPerf: (\w+)', line)
        if g and g.group(1) not in m: m[g.group(1)] = t
    if t0 is None: return {}
    return {k: round(v - t0) for k, v in m.items()}

# regions in 1080x2400 px (x0,y0,x1,y1)
REG = {'strip': (1000, 700, 1080, 2000), 'favs': (60, 1000, 800, 1700), 'dot': (900, 2230, 1070, 2380)}

if os.environ.get('COLDSTART_DOT'): REG['dot'] = tuple(int(v) for v in os.environ['COLDSTART_DOT'].split(','))  # e.g. 900,2100,1070,2270 with 3-button navigation

def frames(video):
    # native timestamps, scaled by 1/4
    p = subprocess.run(['ffprobe', '-v', 'error', '-select_streams', 'v', '-show_entries', 'frame=pts_time', '-of', 'csv=p=0', video], capture_output=True, text=True)
    ts = [float(x.split(',')[0]) for x in p.stdout.split() if x.strip()]
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', video, '-fps_mode', 'passthrough', '-vf', 'scale=270:600', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], capture_output=True).stdout
    arr = np.frombuffer(raw, np.uint8).reshape(-1, 600, 270, 3).astype(np.int16)
    n = min(len(ts), len(arr))
    return ts[:n], arr[:n]

def analyse(video):
    ts, arr = frames(video)
    if len(arr) < 3: return {}
    final = arr[-1]
    bright = arr.reshape(len(arr), -1).mean(1)
    # Home window = first frame whose brightness is within 40% of the way from the Settings frame to the final frame
    out = {}
    # settled state: 1 s after the first frame that is dark at the content-free bottom left (wallpaper covers the screen there)
    corner = arr[:, 450:600, 0:75].reshape(len(arr), -1).mean(1)
    hi = next((i for i in range(len(arr)) if corner[i] < 100), 0)
    br = arr.reshape(len(arr), -1).mean(1)
    react = next((i for i in range(1, len(arr)) if ts[i] > 0.8 and abs(br[i] - br[0]) > 1.5), hi)  # first frame the screen reacts to Home
    out['react_t'] = round(ts[react] * 1000); out['home_t'] = round(ts[hi] * 1000)
    fi = min(range(len(ts)), key=lambda i: abs(ts[i] - ts[hi] - 1.0))
    final = arr[fi]
    for name, (x0, y0, x1, y1) in REG.items():
        a = arr[:, y0 // 4:y1 // 4, x0 // 4:x1 // 4]
        d = np.abs(a - final[y0 // 4:y1 // 4, x0 // 4:x1 // 4]).mean((1, 2, 3))
        # content coverage: how much of the settled content's brightness (at the pixels that carry it) is already there
        fm = a[fi].max(2); mask = fm > (45 if name == "strip" else 90)
        if mask.sum() == 0: out[name] = None; continue
        mn = a[hi:fi + 1].max(3).min(0)[mask]  # the bare wallpaper under the content: darkest value seen at each pixel
        den = np.maximum(fm[mask] - mn, 1)
        c = np.array([np.clip((a[i].max(2)[mask] - mn) / den, 0, 1).mean() for i in range(len(a))])
        ap = next((i for i in range(hi, fi + 1) if all(c[j] >= 0.1 for j in range(i, fi + 1))), None)  # first frame with visible content (fade started) that stays
        st = next((i for i in range(react, fi + 1) if all(d[j] <= 3 for j in range(i, fi + 1))), None)  # final look incl. real icons
        out[name] = round((ts[ap] - ts[react]) * 1000) if ap is not None else None
        out[name + '_frame'] = ap
        out[name + '_stable'] = round((ts[st] - ts[react]) * 1000) if st is not None else None
    fr = [out.get(n + '_frame') for n in ('strip', 'favs', 'dot')]
    ts3 = [out.get(n) for n in ('strip', 'favs', 'dot')]
    out['gap_ms'] = (max(ts3) - min(ts3)) if None not in ts3 else None
    out['same_frame'] = None not in fr and len(set(fr)) == 1
    out['spread_frames'] = (max(f for f in fr if f is not None) - min(f for f in fr if f is not None)) if any(f is not None for f in fr) else None
    return out

if sys.argv[1] == '--summary':
    rows = [json.loads(l) for l in open(sys.argv[2]) if l.startswith('{')]
    def stat(key, src=None):
        v = [r[key] for r in rows if r.get(key) is not None]
        return f"{key}: median {statistics.median(v):.0f} range {min(v)}-{max(v)} (n={len(v)})" if v else f"{key}: -"
    for k in ('firstDraw', 'favsReveal', 'stripDrawn', 'activityCreate', 'quickLoaded', 'entriesLoaded', 'react_t', 'strip', 'favs', 'dot', 'favs_stable', 'strip_stable', 'dot_stable', 'spread_frames', 'gap_ms'):
        print(stat(k))
    print('same frame (strip+favs+dot):', sum(1 for r in rows if r.get('same_frame')), 'of', len(rows))
    print('within one frame (spread <= 1):', sum(1 for r in rows if r.get('spread_frames') is not None and r['spread_frames'] <= 1), 'of', len(rows))
    print('strip+favs same frame:', sum(1 for r in rows if r.get('strip_frame') is not None and r.get('strip_frame') == r.get('favs_frame')), 'of', len(rows))
else:
    r = markers(sys.argv[1])
    try: r.update(analyse(sys.argv[2]))
    except Exception as e: r['err'] = str(e)
    print(json.dumps(r))
