#!/usr/bin/env python3
"""Helper of tools/net-traffic.sh: polls the device's /proc/net socket tables and records every remote address:port that a
socket owned by one UID talks to. Usage: net_traffic_poll.py SERIAL UID OUTFILE. Lines: "<epoch> <remote> <proto>"."""
import socket
import subprocess
import sys
import time

serial, uid, out = sys.argv[1], sys.argv[2], sys.argv[3]
seen = set()


def addr(h, v6):
    ip, port = h.split(":")
    port = int(port, 16)
    if v6:
        raw = bytes.fromhex(ip)
        # /proc stores each 32-bit word in host (little-endian) order
        raw = b"".join(raw[i:i + 4][::-1] for i in range(0, 16, 4))
        a = socket.inet_ntop(socket.AF_INET6, raw)
        if a.startswith("::ffff:"):
            a = a[7:]
    else:
        a = socket.inet_ntoa(bytes.fromhex(ip)[::-1])
    return a, port


while True:
    try:
        txt = subprocess.run(["adb", "-s", serial, "shell", "cd /proc/net; for f in tcp tcp6 udp udp6; do echo \"#$f\"; cat $f; done"],
                             capture_output=True, text=True, timeout=10).stdout
    except Exception:
        time.sleep(1)
        continue
    proto = ""
    for line in txt.splitlines():
        line = line.strip()
        if line.startswith("#"):
            proto = line[1:]
            continue
        f = line.split()
        if len(f) < 8 or f[0] == "sl":
            continue
        if f[7] != uid:
            continue
        try:
            ra, rp = addr(f[2], proto.endswith("6"))
        except Exception:
            continue
        if rp == 0 or ra in ("0.0.0.0", "::"):
            continue
        key = (ra, rp, proto)
        if key not in seen:
            seen.add(key)
            with open(out, "a") as o:
                o.write(f"{int(time.time())} {ra}:{rp} {proto}\n")
    time.sleep(0.2)
