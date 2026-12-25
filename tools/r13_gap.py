import sys, subprocess, numpy as np, json
v=sys.argv[1]
p=subprocess.run(['ffprobe','-v','error','-select_streams','v','-show_entries','frame=pts_time','-of','csv=p=0',v],capture_output=True,text=True)
ts=[float(x) for x in p.stdout.split()]
raw=subprocess.run(['ffmpeg','-v','error','-i',v,'-fps_mode','passthrough','-vf','crop=100:1100:980:1000','-f','rawvideo','-pix_fmt','rgb24','-'],capture_output=True).stdout
a=np.frombuffer(raw,np.uint8).reshape(-1,1100,100,3)
n=min(len(ts),len(a))
cnt=[int((a[i].min(2)>150).sum()) for i in range(n)]
mean=[float(a[i].mean()) for i in range(n)]
home=next((i for i in range(n) if mean[i]<100),None)
pres=[(c>120 and mean[i]<100) for i,c in enumerate(cnt)]
first=next((i for i,x in enumerate(pres) if x),None)
home_t=ts[home] if home is not None else None
out={'home_t':round(home_t,3) if home_t else None,'frames':n,'first_t':None,'gaps':[]}
if first is not None:
    out['first_t']=round(ts[first]-home_t,3)
    i=first
    while i<n:
        if not pres[i]:
            j=i
            while j<n and not pres[j]: j+=1
            end=ts[j] if j<n else ts[n-1]
            out['gaps'].append([round(ts[i]-home_t,3), round(end-ts[i],3), j>=n])
            i=j
        else: i+=1
print(json.dumps(out))
