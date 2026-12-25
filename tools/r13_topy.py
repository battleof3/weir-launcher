import sys, subprocess, numpy as np
v=sys.argv[1]
p=subprocess.run(['ffprobe','-v','error','-select_streams','v','-show_entries','frame=pts_time','-of','csv=p=0',v],capture_output=True,text=True)
ts=[float(x) for x in p.stdout.split()]
raw=subprocess.run(['ffmpeg','-v','error','-i',v,'-fps_mode','passthrough','-vf','crop=520:2200:560:100','-f','rawvideo','-pix_fmt','rgb24','-'],capture_output=True).stdout
a=np.frombuffer(raw,np.uint8).reshape(-1,2200,520,3)
out=[]
for i in range(len(a)):
    m=(a[i].max(2)>170)
    # text rows: rows with enough bright pixels
    rows=np.where(m.sum(1)>25)[0]
    out.append((round(ts[i],2), int(rows.min())+100 if len(rows) else -1))
print(out)
# jump = change of top y between consecutive frames once top y > 0 after first content
