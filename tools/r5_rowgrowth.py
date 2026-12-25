"""Row-growth analysis of a screen recording (r5 notif worker). Usage: python3 -I r5_rowgrowth.py video.mp4
The test app has three favourite rows with a pink icon (Notifier, Twin Alpha, Twin Beta). Per frame the spacing between the
first and the third pink icon is measured (independent of window animations that move or scale everything): about 55 px
(scaled 1/4) with plain rows, about 90 px with preview rows.
Verdict: 'ready' = the first frame that shows the three icons already has preview height;
'smooth' = the spacing passes through >= 2 intermediate values; 'JUMP' = plain, then full height with < 2 intermediate frames.
Prints: first_spacing final_spacing n_intermediate verdict."""
import os, sys, subprocess
import numpy as np
raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', sys.argv[1], '-fps_mode', 'passthrough', '-vf', 'scale=270:600', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], capture_output=True).stdout
a = np.frombuffer(raw, np.uint8).reshape(-1, 600, 270, 3).astype(np.int16)
sp = []
for f in a:
    reg = f[140:520, 11:34]
    r_, g_, b_ = reg[..., 0], reg[..., 1], reg[..., 2]
    m = ((r_ > 110) & (g_ < 70) & (b_ > 30) & ((r_ - g_) > 80)).any(axis=1)
    tops = [y for y in range(1, len(m)) if m[y] and not m[y - 1]]
    sp.append(tops[2] - tops[0] if len(tops) >= 3 else -1)
if os.environ.get("R5DEBUG"): print(sp)
seq = [s for s in sp if s > 0]
if not seq: print('noicons'); sys.exit()
first, final = seq[0], seq[-1]
lo, hi = 55, 90
inter = [s for s in seq if lo + 6 < s < hi - 6]
if first >= hi - 6: v = 'ready'
elif len(inter) >= 2: v = 'smooth'
else: v = 'JUMP'
print(first, final, len(inter), v)
