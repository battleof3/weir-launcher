#!/usr/bin/env python3
"""Sample photos for task 025 H, made here (numbered fields, so that turned, squeezed or misplaced parts are seen), into a folder and, with -s, onto a device:
very large, very wide, turned by EXIF, damaged, animated, no picture at all.  sample_photos.py DIR [-s emulator-5554]"""
import argparse, os, subprocess
from PIL import Image, ImageDraw
ap = argparse.ArgumentParser(); ap.add_argument("dir"); ap.add_argument("-s"); o = ap.parse_args(); os.makedirs(o.dir, exist_ok=True)
def field(w, h, nx, ny, hue=0):
    im = Image.new("RGB", (w, h)); d = ImageDraw.Draw(im); cw, ch = w / nx, h / ny
    for y in range(ny):
        for x in range(nx):
            n = y * nx + x; c = ((n * 47 + hue) % 200 + 40, (n * 83) % 180 + 50, (n * 29 + 90) % 190 + 50); b = (int(x * cw), int(y * ch), int((x + 1) * cw), int((y + 1) * ch))
            d.rectangle(b, fill=c); s = int(min(cw, ch) * .5); d.text((b[0] + s * .4, b[1] + s * .3), str(n + 1), fill="white", font_size=s); d.ellipse((b[2] - s * .6, b[3] - s * .6, b[2] - s * .2, b[3] - s * .2), fill="white")
    return im
p = lambda n: os.path.join(o.dir, n)
field(12000, 9000, 8, 6).save(p("1_large.jpg"), quality=60)
field(9000, 1000, 9, 1).save(p("2_wide.jpg"), quality=80)
im = field(2400, 1600, 3, 2); ex = Image.Exif(); ex[0x0112] = 6; im.transpose(Image.ROTATE_90).save(p("3_turned.jpg"), quality=85, exif=ex)
b = open(p("3_turned.jpg"), "rb").read(); open(p("4_damaged.jpg"), "wb").write(b[:300] + b"\0" * 2000)
field(400, 800, 1, 1, 0).save(p("5_animated.gif"), save_all=True, append_images=[field(400, 800, 1, 1, 90), field(400, 800, 2, 1, 50)], duration=300, loop=0)
open(p("6_text.jpg"), "w").write("not a picture")
if o.s:
    subprocess.run(["adb", "-s", o.s, "push", *[p(n) for n in sorted(os.listdir(o.dir))], "/sdcard/Pictures/"], stdout=subprocess.DEVNULL)
    for n in sorted(os.listdir(o.dir)): subprocess.run(["adb", "-s", o.s, "shell", f"am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/{n}"], stdout=subprocess.DEVNULL)
print("\n".join(sorted(os.listdir(o.dir))))
