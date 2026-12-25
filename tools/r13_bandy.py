import sys, numpy as np
from PIL import Image
a=np.asarray(Image.open(sys.argv[1]).convert('RGB')).astype(int)
def ext(x0,x1):
    reg=a[900:2400,x0:x1].min(2)>140
    ys=np.where(reg.any(1))[0]
    return (int(ys.min())+900, int(ys.max())+900) if len(ys) else None
print('left', ext(10,70), 'right', ext(1010,1075))
