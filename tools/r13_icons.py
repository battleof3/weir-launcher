import sys, numpy as np
from PIL import Image
a=np.asarray(Image.open(sys.argv[1]).convert('RGB')).astype(int)[:2200,680:800]
r,g,b=a[...,0],a[...,1],a[...,2]
red=int(((r>150)&(g<130)&(b<130)).sum()); blue=int(((b>200)&(r<130)).sum())
grey=int(((abs(r-g)<12)&(abs(g-b)<25)&(r>80)&(r<160)).sum())
print(f"red={red} blue={blue} grey={grey}")
