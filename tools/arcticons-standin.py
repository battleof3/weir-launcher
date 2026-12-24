#!/usr/bin/env python3
"""Local stand-in for GitHub's "latest release" API of Arcticons-Team/Arcticons (icon-pack updater tests).

Serves locally built test APKs as the release assets. Python 3, standard library only.

  python3 tools/arcticons-standin.py --port 8766 --log /tmp/arc.jsonl \
     --apk normal=PATH --apk black=PATH --apk you=PATH --apk dayNight=PATH \
     [--alt NAME=PATH ...]
  adb reverse tcp:8766 tcp:8766

Defaults (paths relative to the repo root): normal=testpacks light, black=testpacks dark, you=testpacks adaptive,
dayNight=testpacks daynight; alts newer=lightNew, otherkey=lightOtherKey, otherpkg=(same file as black).
A missing file is left out of the listing (warning on stderr).

Endpoints (every one except /_ ones is logged: time, method, path, headers, range, status, bytes_sent):
  GET /repos/Arcticons-Team/Arcticons/releases/latest   release JSON (tag_name, name, assets) plus a decoy source zip
  GET /Arcticons-Team/Arcticons/releases/download/VERSION/NAME   302 to /files/NAME
  GET /files/NAME                                       the bytes; Range: bytes=N- and N-M (206, 416 when out of range)

Control (combinable parameters; the reply is the current state as JSON). --control 'version=2&mode=ok' starts in a state:
  /_control?version=15.0.1                  tag_name and asset names use this version (default 15.0.0)
  /_control?mode=ok|ratelimit|error|block   listing only: 403 rate limit / 500 / accept and never answer
  /_control?digest=ok|wrong|none[&key=normal|black|you|dayNight]   wrong sha256 / no "digest" field (default all keys)
  /_control?size=ok|wrong[&key=...]         wrong: listing reports size + 1234
  /_control?serve=KEY:ALTNAME               KEY's asset serves the alt file (size and digest from the served file);
                                            serve=KEY:default resets it
  /_control?slow=BYTES_PER_SECOND           throttle file downloads (0 = full speed)
  /_control?drop=BYTES[&drop_once=1|0]      a file response closes the connection abruptly after BYTES body bytes;
                                            drop_once=1 (default): only the first file request after setting it
  /_log                                     the request log so far (JSON lines)
  /_reset                                   clear the log, every control back to defaults
"""
import argparse
import hashlib
import json
import os
import socket
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, quote, unquote, urlparse

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TP = "testpacks/build/outputs/apk/%s/debug/testpacks-%s-debug.apk"
KEYS = ["normal", "black", "you", "dayNight"]
DEFAULT_APKS = {
    "normal": TP % ("light", "light"),
    "black": TP % ("dark", "dark"),
    "you": TP % ("adaptive", "adaptive"),
    "dayNight": TP % ("daynight", "daynight"),
}
DEFAULT_ALTS = {
    "newer": TP % ("lightNew", "lightNew"),
    "otherkey": TP % ("lightOtherKey", "lightOtherKey"),
    "otherpkg": DEFAULT_APKS["black"],
}
APK_TYPE = "application/vnd.android.package-archive"
DECOY_BLOB = b"This is not an APK. The updater must ignore this asset.\n"
REPO = "Arcticons-Team/Arcticons"

lock = threading.Lock()
log_lines = []
log_file = None
apks = {}   # key -> path
alts = {}   # name -> path
hash_cache = {}  # path -> (mtime_ns, size, sha256)


def defaults():
    return {
        "version": "15.0.0",
        "mode": "ok",
        "digest": {k: "ok" for k in KEYS},
        "size": {k: "ok" for k in KEYS},
        "serve": {},
        "slow": 0,
        "drop": 0,
        "drop_once": 1,
        "drop_armed": True,
    }


state = defaults()


def record(entry):
    line = json.dumps(entry, ensure_ascii=False)
    with lock:
        log_lines.append(line)
        if log_file:
            log_file.write(line + "\n")
            log_file.flush()
    print(line, flush=True)


def file_info(path):
    """(size, sha256) of a file, cached by mtime; None if missing."""
    try:
        st = os.stat(path)
    except OSError:
        return None
    with lock:
        c = hash_cache.get(path)
        if c and c[0] == st.st_mtime_ns and c[1] == st.st_size:
            return c[1], c[2]
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    with lock:
        hash_cache[path] = (st.st_mtime_ns, st.st_size, h.hexdigest())
    return st.st_size, h.hexdigest()


def served_path(key):
    with lock:
        alt = state["serve"].get(key)
    if alt and alt in alts:
        return alts[alt]
    return apks.get(key)


def asset_name(key, version):
    return "Arcticons-%s-%s-release.apk" % (version, key)


def resolve_file(name):
    """Map a requested file name to (path or None, blob or None)."""
    with lock:
        version = state["version"]
    if name == "Arcticons-%s-source.zip" % version:
        return None, DECOY_BLOB
    for k in KEYS:
        if name == asset_name(k, version):
            p = served_path(k)
            if p and os.path.isfile(p):
                return p, None
    return None, None


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    server_version = "GitHub.com"

    def log_message(self, *a):
        pass

    def host(self):
        return self.headers.get("Host") or "127.0.0.1:%d" % self.server.server_address[1]

    # -- plumbing
    def finish_request_log(self, status, sent):
        if self.path.startswith("/_"):
            return
        record({
            "time": time.strftime("%Y-%m-%dT%H:%M:%S", time.localtime()) + ".%03d" % (int(time.time() * 1000) % 1000),
            "method": self.command,
            "path": self.path,
            "headers": {k: v for k, v in self.headers.items()},
            "range": self.headers.get("Range"),
            "status": status,
            "bytes_sent": sent,
        })

    def send_simple(self, status, body, ctype="application/json", extra=None):
        data = body if isinstance(body, bytes) else body.encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        for k, v in (extra or {}).items():
            self.send_header(k, v)
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(data)
        return status, len(data)

    def do_HEAD(self):
        self.do_GET()

    def do_GET(self):
        status, sent = 0, 0
        try:
            status, sent = self.route()
        except (BrokenPipeError, ConnectionResetError, ConnectionAbortedError):
            status = status or 499
        except socket.timeout:
            status = status or 408
        finally:
            self.finish_request_log(status, sent)
            self.close_connection = True

    def route(self):
        u = urlparse(self.path)
        p = u.path
        q = parse_qs(u.query)
        if p == "/_control":
            return self.control(q)
        if p == "/_log":
            with lock:
                body = "\n".join(log_lines) + ("\n" if log_lines else "")
            return self.send_simple(200, body, "application/x-ndjson")
        if p == "/_reset":
            with lock:
                log_lines.clear()
                state.clear()
                state.update(defaults())
                if log_file:
                    log_file.truncate(0)
                    log_file.seek(0)
            return self.send_simple(200, json.dumps(public_state()))
        if p == "/repos/%s/releases/latest" % REPO:
            return self.listing()
        prefix = "/%s/releases/download/" % REPO
        if p.startswith(prefix):
            rest = p[len(prefix):].split("/", 1)
            if len(rest) == 2:
                name = unquote(rest[1])
                self.send_response(302)
                self.send_header("Location", "http://%s/files/%s" % (self.host(), quote(name)))
                self.send_header("Content-Length", "0")
                self.end_headers()
                return 302, 0
        if p.startswith("/files/"):
            return self.file(unquote(p[len("/files/"):]))
        return self.send_simple(404, json.dumps({"message": "Not Found"}))

    # -- control
    def control(self, q):
        apply_control(q)
        return self.send_simple(200, json.dumps(public_state()))

    # -- listing
    def listing(self):
        with lock:
            mode = state["mode"]
            version = state["version"]
        if mode == "block":
            time.sleep(3600)
            return 0, 0
        if mode == "error":
            return self.send_simple(500, json.dumps({"message": "Server Error"}),
                                    extra={"x-ratelimit-remaining": "59"})
        if mode == "ratelimit":
            return self.send_simple(403, json.dumps({
                "message": "API rate limit exceeded for 127.0.0.1. (But here's the good news: Authenticated "
                           "requests get a higher rate limit. Check out the documentation for more details.)",
                "documentation_url": "https://docs.github.com/rest/overview/resources-in-the-rest-api"
                                     "#rate-limiting"}),
                extra={"x-ratelimit-remaining": "0", "x-ratelimit-limit": "60",
                       "x-ratelimit-reset": str(int(time.time()) + 3600)})
        base = "http://%s/%s/releases/download/%s/" % (self.host(), REPO, version)
        assets = []
        for k in KEYS:
            path = served_path(k)
            info = file_info(path) if path else None
            if not info:
                continue
            size, sha = info
            with lock:
                dmode, smode = state["digest"][k], state["size"][k]
            name = asset_name(k, version)
            a = {"name": name, "size": size + 1234 if smode == "wrong" else size,
                 "browser_download_url": base + quote(name), "content_type": APK_TYPE}
            if dmode == "ok":
                a["digest"] = "sha256:" + sha
            elif dmode == "wrong":
                a["digest"] = "sha256:" + hashlib.sha256(sha.encode()).hexdigest()
            assets.append(a)
        dname = "Arcticons-%s-source.zip" % version
        assets.append({"name": dname, "size": len(DECOY_BLOB), "browser_download_url": base + quote(dname),
                       "digest": "sha256:" + hashlib.sha256(DECOY_BLOB).hexdigest(),
                       "content_type": "application/zip"})
        body = json.dumps({"tag_name": version, "name": version, "assets": assets})
        return self.send_simple(200, body, extra={"x-ratelimit-remaining": "58", "x-ratelimit-limit": "60"})

    # -- files
    def file(self, name):
        path, blob = resolve_file(name)
        if path is None and blob is None:
            return self.send_simple(404, json.dumps({"message": "Not Found"}))
        if blob is not None:
            total = len(blob)
        else:
            total = os.path.getsize(path)
        start, end = 0, total - 1
        status = 200
        rng = self.headers.get("Range")
        if rng:
            try:
                unit, _, spec = rng.partition("=")
                a, _, b = spec.strip().partition("-")
                if unit.strip() != "bytes" or "," in spec:
                    raise ValueError
                if a == "":
                    n = int(b)
                    start, end = max(0, total - n), total - 1
                else:
                    start = int(a)
                    end = min(int(b), total - 1) if b else total - 1
                if start >= total or start > end:
                    raise IndexError
                status = 206
            except IndexError:
                self.send_response(416)
                self.send_header("Content-Range", "bytes */%d" % total)
                self.send_header("Content-Length", "0")
                self.end_headers()
                return 416, 0
            except ValueError:
                start, end, status = 0, total - 1, 200
        length = end - start + 1
        self.send_response(status)
        self.send_header("Content-Type", APK_TYPE)
        self.send_header("Content-Length", str(length))
        self.send_header("Accept-Ranges", "bytes")
        if status == 206:
            self.send_header("Content-Range", "bytes %d-%d/%d" % (start, end, total))
        self.end_headers()
        if self.command == "HEAD":
            return status, 0
        with lock:
            slow, drop = state["slow"], state["drop"]
            if drop and state["drop_once"]:
                if state["drop_armed"]:
                    state["drop_armed"] = False
                else:
                    drop = 0
        limit = min(length, drop) if drop else length
        sent = 0
        chunk = 4096 if slow else 65536
        if slow:
            chunk = max(256, min(chunk, slow // 10 or 256))
        f = open(path, "rb") if blob is None else None
        try:
            if f:
                f.seek(start)
            t0 = time.time()
            while sent < limit:
                n = min(chunk, limit - sent)
                data = f.read(n) if f else blob[start + sent:start + sent + n]
                if not data:
                    break
                self.wfile.write(data)
                sent += len(data)
                if slow:
                    delay = sent / float(slow) - (time.time() - t0)
                    if delay > 0:
                        time.sleep(delay)
            self.wfile.flush()
        finally:
            if f:
                f.close()
        if drop and sent < length:
            try:
                self.connection.shutdown(socket.SHUT_RDWR)
            except OSError:
                pass
        return status, sent


def public_state():
    with lock:
        s = {k: v for k, v in state.items() if k != "drop_armed"}
        s["apks"] = dict(apks)
        s["alts"] = dict(alts)
        return json.loads(json.dumps(s))


def parse_pairs(items, what):
    out = {}
    for it in items or []:
        k, sep, v = it.partition("=")
        if not sep:
            sys.exit("%s expects NAME=PATH, got %r" % (what, it))
        out[k] = v
    return out


def apply_control(q):
    """Changes the state by the parameters of /_control or --control (a dict of lists, as parse_qs gives)."""
    def one(n):
        v = q.get(n)
        return v[-1] if v else None

    with lock:
        if one("version") is not None:
            state["version"] = one("version")
        if one("mode") in ("ok", "ratelimit", "error", "block"):
            state["mode"] = one("mode")
        key = one("key")
        keys = [key] if key in KEYS else KEYS
        if one("digest") in ("ok", "wrong", "none"):
            for k in keys:
                state["digest"][k] = one("digest")
        if one("size") in ("ok", "wrong"):
            for k in keys:
                state["size"][k] = one("size")
        if one("serve"):
            k, _, alt = one("serve").partition(":")
            if k in KEYS:
                if alt in ("", "default"):
                    state["serve"].pop(k, None)
                elif alt in alts:
                    state["serve"][k] = alt
        if one("slow") is not None:
            state["slow"] = max(0, int(one("slow")))
        if one("drop_once") is not None:
            state["drop_once"] = 0 if one("drop_once") == "0" else 1
        if one("drop") is not None:
            state["drop"] = max(0, int(one("drop")))
            state["drop_armed"] = True


def main():
    global log_file
    ap = argparse.ArgumentParser(description="Stand-in for the Arcticons GitHub latest-release API")
    ap.add_argument("--port", type=int, default=8766)
    ap.add_argument("--bind", default="127.0.0.1")
    ap.add_argument("--log", help="write the request log as JSON lines to this file")
    ap.add_argument("--apk", action="append", help="KEY=PATH for normal, black, you, dayNight")
    ap.add_argument("--alt", action="append", help="NAME=PATH extra file for /_control?serve=KEY:NAME")
    ap.add_argument("--control", default="", help="start in this state, as in /_control (for example version=2&serve=normal:newer)")
    a = ap.parse_args()

    given = parse_pairs(a.apk, "--apk")
    for k in given:
        if k not in KEYS:
            sys.exit("unknown --apk key %r (use %s)" % (k, ", ".join(KEYS)))
    chosen = given if given else DEFAULT_APKS
    for k, v in chosen.items():
        apks[k] = v if os.path.isabs(v) else os.path.join(ROOT, v)
    given_alts = parse_pairs(a.alt, "--alt")
    for k, v in (given_alts if given_alts else DEFAULT_ALTS).items():
        alts[k] = v if os.path.isabs(v) else os.path.join(ROOT, v)
    for k, v in list(apks.items()) + list(alts.items()):
        if not os.path.isfile(v):
            print("warning: missing file for %s: %s" % (k, v), file=sys.stderr)
    for k in list(apks):
        if not os.path.isfile(apks[k]):
            pass  # kept: a rebuilt APK appearing later is picked up; listing skips it while missing
    if a.log:
        log_file = open(a.log, "a", encoding="utf-8")

    class Server(ThreadingHTTPServer):
        daemon_threads = True
        allow_reuse_address = True

        def handle_error(self, request, client_address):
            exc = sys.exc_info()[1]
            if isinstance(exc, (BrokenPipeError, ConnectionResetError, ConnectionAbortedError)):
                return
            super().handle_error(request, client_address)

    apply_control(parse_qs(a.control))
    srv = Server((a.bind, a.port), Handler)
    print("arcticons stand-in on %s:%d" % (a.bind, a.port), file=sys.stderr, flush=True)
    try:
        srv.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
