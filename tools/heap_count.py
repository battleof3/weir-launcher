#!/usr/bin/env python3
"""Counts live objects of the launcher's screens, controllers and listeners in a heap dump (task 011 B3, leaks).

    tools/heap_count.py [-s serial] [-k keep.hprof] [regex]
Dumps the heap of the running launcher (a debug build, or any build on a rooted emulator) after a garbage collection and prints how many
instances of each matching class there are, with their number of arrays' bytes for bitmaps. Default: the launcher's activities, views,
controllers, listeners and receivers.
"""
import os, re, struct, subprocess, sys, tempfile
args = sys.argv[1:]; serial = os.environ.get("ANDROID_SERIAL", "emulator-5554"); keep = None
while args and args[0] in ("-s", "-k"):
    if args[0] == "-s": serial = args[1]
    else: keep = args[1]
    args = args[2:]
want = re.compile(args[0] if args else r"^dev\.cleanroom\.launcher\..*(Activity|Controller|Panel|Sheet|Listener|Receiver|Store|Loader|Art\w*|View|Body|Companion\w*|TopArea|Theme|Painter\w*)$|^android\.graphics\.(Bitmap|Typeface)$|^android\.view\.ViewRootImpl$")
adb = ["adb", "-s", serial]
path = keep or tempfile.mktemp(suffix=".hprof"); far = "/data/local/tmp/weir.hprof"
if not (keep and os.path.exists(keep)):
    subprocess.run(adb + ["shell", f"rm -f {far}; am dumpheap -g dev.cleanroom.launcher {far}; for i in 1 2 3 4 5 6 7 8 9 10; do a=$(stat -c %s {far}); sleep 1; [ \"$a\" = \"$(stat -c %s {far})\" ] && [ \"$a\" -gt 0 ] && break; done"], check=True, capture_output=True)
    subprocess.run(adb + ["pull", far, path], check=True, capture_output=True); subprocess.run(adb + ["shell", "rm", far])
d = open(path, "rb").read()
if not keep: os.unlink(path)
i = d.index(b"\0") + 1; ids = struct.unpack(">I", d[i:i + 4])[0]; i += 12
rd = (lambda o: struct.unpack_from(">I", d, o)[0]) if ids == 4 else (lambda o: struct.unpack_from(">Q", d, o)[0])
size = {2: ids, 4: 1, 5: 2, 6: 4, 7: 8, 8: 1, 9: 2, 10: 4, 11: 8}
names, classes, counts = {}, {}, {}
roots = {0xFF: ids, 0x01: 2 * ids, 0x02: ids + 8, 0x03: ids + 8, 0x04: ids + 4, 0x05: ids, 0x06: ids + 4, 0x07: ids, 0x08: ids + 8, 0x89: ids, 0x8A: ids, 0x8B: ids, 0x8C: ids, 0x8D: ids, 0x8E: ids + 8, 0xFE: ids + 4, 0x90: ids}
while i < len(d):
    tag, _, n = struct.unpack_from(">BII", d, i); i += 9; end = i + n
    if tag == 0x01: names[rd(i)] = d[i + ids:end].decode("utf-8", "replace")
    elif tag == 0x02: classes[rd(i + 4)] = rd(i + 8 + ids)
    elif tag in (0x0C, 0x1C):
        o = i
        while o < end:
            t = d[o]; o += 1
            if t in roots: o += roots[t]
            elif t == 0x20:
                o += ids + 4 + 6 * ids + 4
                c = struct.unpack_from(">H", d, o)[0]; o += 2
                for _ in range(c): o += 2; o += 1 + size[d[o]]
                c = struct.unpack_from(">H", d, o)[0]; o += 2
                for _ in range(c): o += ids; o += 1 + size[d[o]]
                c = struct.unpack_from(">H", d, o)[0]; o += 2 + c * (ids + 1)
            elif t == 0x21: c = rd(o + ids + 4); counts[c] = counts.get(c, 0) + 1; o += ids + 4 + ids + 4 + struct.unpack_from(">I", d, o + 2 * ids + 4)[0]
            elif t == 0x22: o += ids + 8 + ids + ids * struct.unpack_from(">I", d, o + ids + 4)[0]
            elif t == 0x23: o += ids + 9 + size[d[o + ids + 8]] * struct.unpack_from(">I", d, o + ids + 4)[0]
            elif t == 0xC3: o += ids + 9
            else: sys.exit(f"unknown heap record {t:#x}")
    i = end
for n, c in sorted((names.get(classes[k], "?").replace("/", "."), v) for k, v in counts.items() if k in classes):
    if want.search(n): print(f"{c:6} {n}")
