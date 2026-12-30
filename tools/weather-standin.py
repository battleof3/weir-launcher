#!/usr/bin/env python3
"""Local stand-in for the weather services of task 005 (B4). Debug builds only can be pointed at it.

One HTTP server, one path prefix per service:
  /openmeteo/v1/forecast                           Open-Meteo forecast (primary)
  /openmeteo-geo/v1/search                         Open-Meteo geocoding (place search)
  /metno/weatherapi/locationforecast/2.0/compact   MET Norway Locationforecast (fallback)

Every service request is logged (time, service, path, query, headers) to stdout and as JSON lines to --log.

Control (not logged as service requests):
  /_control?service=openmeteo|geo|metno&mode=ok|fail|block|refuse|empty
        ok:     normal answer
        fail:   HTTP 503
        block:  accept the connection and never answer (the app's timeout ends it)
        refuse: close the connection at once without an answer
        empty:  HTTP 200 without data (no "current" / empty timeseries / no results)
  /_control?delay=8                                every service answers that many seconds later (0: at once)
  /_control?temp=21.5&code=61&met_symbol=rain     weather the services report
  /_log                                           the request log so far (JSON lines)
  /_reset                                         clear the log, all services back to ok

Use it from the emulator. Behind the build host's proxy the emulator cannot reach 10.0.2.2, so forward the port:
  python3 tools/weather-standin.py --port 8765 --log /tmp/standin.jsonl &
  adb reverse tcp:8765 tcp:8765
  adb shell am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --es base http://127.0.0.1:8765
"""
import argparse
import email.utils
import json
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

PLACES = [
    ("Berlin", "Land Berlin", "Germany", 52.52437, 13.41053),
    ("Bern", "Bern", "Switzerland", 46.94809, 7.44744),
    ("Boston", "Massachusetts", "United States", 42.35843, -71.05977),
    ("Bergen", "Vestland", "Norway", 60.39299, 5.32415),
    ("Tel Aviv", "Tel Aviv", "Israel", 32.08088, 34.78057),
    ("תל אביב", "תל אביב", "ישראל", 32.08088, 34.78057),
    ("New York", "New York", "United States", 40.71427, -74.00597),
    ("Oslo", "Oslo", "Norway", 59.91273, 10.74609),
    ("Paris", "Île-de-France", "France", 48.85341, 2.3488),
    ("Zürich", "Zurich", "Switzerland", 47.36667, 8.55),
    ("München", "Bavaria", "Germany", 48.13743, 11.57549),
]

state = {
    "mode": {"openmeteo": "ok", "geo": "ok", "metno": "ok"},
    "temp": 12.4,
    "delay": 0.0,
    "code": 61,
    "met_symbol": "lightrain",
}
lock = threading.Lock()
log_lines = []
log_file = None
LAST_MODIFIED = email.utils.formatdate(time.time(), usegmt=True)


def record(entry):
    line = json.dumps(entry, ensure_ascii=False)
    with lock:
        log_lines.append(line)
        if log_file:
            log_file.write(line + "\n")
            log_file.flush()
    print(line, flush=True)


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):  # the JSON log replaces the default access log
        pass

    def send_json(self, code, obj, extra=None):
        body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        for k, v in (extra or {}).items():
            self.send_header(k, v)
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        u = urlparse(self.path)
        q = {k: v[0] for k, v in parse_qs(u.query, keep_blank_values=True).items()}
        if u.path.startswith("/_"):
            return self.control(u.path, q)
        service = ("geo" if u.path.startswith("/openmeteo-geo/") else
                   "openmeteo" if u.path.startswith("/openmeteo/") else
                   "metno" if u.path.startswith("/metno/") else "unknown")
        with lock:
            mode = state["mode"].get(service, "ok")
            delay = state["delay"]
        record({"t": time.strftime("%Y-%m-%dT%H:%M:%S"), "epoch": round(time.time(), 3), "client": self.client_address[0],
                "service": service, "mode": mode, "path": u.path, "query": q, "headers": dict(self.headers.items())})
        time.sleep(delay)
        if mode == "block":
            time.sleep(120)
            self.close_connection = True
            return
        if mode == "refuse":
            self.close_connection = True
            try:
                self.connection.shutdown(2)
            except OSError:
                pass
            return
        if mode == "fail":
            return self.send_json(503, {"error": True, "reason": "stand-in set to fail"})
        if service == "openmeteo" and u.path == "/openmeteo/v1/forecast":
            return self.forecast(q, mode)
        if service == "geo" and u.path == "/openmeteo-geo/v1/search":
            return self.search(q, mode)
        if service == "metno" and u.path == "/metno/weatherapi/locationforecast/2.0/compact":
            return self.metno(q, mode)
        self.send_json(404, {"error": True, "reason": "unknown path"})

    def forecast(self, q, mode):
        if mode == "empty":
            return self.send_json(200, {"latitude": float(q.get("latitude", 0)), "longitude": float(q.get("longitude", 0))})
        with lock:
            t, c = state["temp"], state["code"]
        # Task 008 B: today's high and low, only when the request asks for them (the Glance clock layout).
        daily = {"daily": {"time": [time.strftime("%Y-%m-%d")], "temperature_2m_max": [t + 3.4], "temperature_2m_min": [t - 5.1]}} if "daily" in q else {}
        self.send_json(200, {
            **daily,
            "latitude": float(q.get("latitude", 0)), "longitude": float(q.get("longitude", 0)),
            "current_units": {"time": "iso8601", "temperature_2m": "°C", "weather_code": "wmo code", "is_day": ""},
            "current": {"time": time.strftime("%Y-%m-%dT%H:%M", time.gmtime()), "interval": 900,
                        "temperature_2m": t, "weather_code": c, "is_day": 1},
        })

    def search(self, q, mode):
        name = q.get("name", "").strip().casefold()
        if mode == "empty" or len(name) < 2:
            return self.send_json(200, {"generationtime_ms": 0.1})
        count = int(q.get("count", "10") or 10)
        hits = [p for p in PLACES if p[0].casefold().startswith(name)][:count]
        if not hits:
            return self.send_json(200, {"generationtime_ms": 0.1})
        self.send_json(200, {"results": [
            {"id": i + 1, "name": p[0], "admin1": p[1], "country": p[2], "latitude": p[3], "longitude": p[4]}
            for i, p in enumerate(hits)]})

    def metno(self, q, mode):
        ims = self.headers.get("If-Modified-Since")
        expires = email.utils.formatdate(time.time() + 60, usegmt=True)
        if ims and ims == LAST_MODIFIED and mode != "empty":
            self.send_response(304)
            self.send_header("Expires", expires)
            self.send_header("Last-Modified", LAST_MODIFIED)
            self.send_header("Content-Length", "0")
            self.end_headers()
            return
        with lock:
            t, sym = state["temp"], state["met_symbol"]
        series = [] if mode == "empty" else [{
            "time": time.strftime("%Y-%m-%dT%H:00:00Z", time.gmtime()),
            "data": {"instant": {"details": {"air_temperature": t}},
                     "next_1_hours": {"summary": {"symbol_code": sym + "_day" if "_" not in sym else sym}}},
        }]
        self.send_json(200, {"type": "Feature",
                             "geometry": {"type": "Point", "coordinates": [float(q.get("lon", 0)), float(q.get("lat", 0))]},
                             "properties": {"meta": {"units": {"air_temperature": "celsius"}}, "timeseries": series}},
                       {"Expires": expires, "Last-Modified": LAST_MODIFIED})

    def control(self, path, q):
        if path == "/_log":
            with lock:
                body = ("\n".join(log_lines) + ("\n" if log_lines else "")).encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "application/x-ndjson; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            return
        with lock:
            if path == "/_reset":
                log_lines.clear()
                state["mode"] = {"openmeteo": "ok", "geo": "ok", "metno": "ok"}
                state["delay"] = 0.0
            elif path == "/_control":
                svc, mode = q.get("service"), q.get("mode")
                if svc in state["mode"] and mode in ("ok", "fail", "block", "refuse", "empty"):
                    state["mode"][svc] = mode
                if "delay" in q:
                    state["delay"] = float(q["delay"])
                if "temp" in q:
                    state["temp"] = float(q["temp"])
                if "code" in q:
                    state["code"] = int(q["code"])
                if "met_symbol" in q:
                    state["met_symbol"] = q["met_symbol"]
            snapshot = json.loads(json.dumps(state))
        print(json.dumps({"control": path, "query": q, "state": snapshot}), flush=True)
        self.send_json(200, snapshot)


def main():
    global log_file
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--port", type=int, default=8765)
    ap.add_argument("--bind", default="127.0.0.1")
    ap.add_argument("--log", default="/tmp/weather-standin.jsonl")
    a = ap.parse_args()
    log_file = open(a.log, "a", encoding="utf-8")
    srv = ThreadingHTTPServer((a.bind, a.port), Handler)
    srv.daemon_threads = True
    print(f"weather stand-in on http://{a.bind}:{a.port}, log {a.log}", file=sys.stderr, flush=True)
    srv.serve_forever()


if __name__ == "__main__":
    main()
