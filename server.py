# -*- coding: utf-8 -*-
"""بهاسنج — API + static server (stdlib only)."""
import json, os, sqlite3, time, math, threading
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from urllib.parse import urlparse, parse_qs

import sources

ROOT = os.path.dirname(os.path.abspath(__file__))
WEB = os.path.join(ROOT, "web")
DB = os.path.join(ROOT, "data", "sazeyar.db")
os.makedirs(os.path.dirname(DB), exist_ok=True)
LOCK = threading.Lock()

TTL_MATERIALS = 3 * 3600
TTL_INFLATION = 6 * 3600

# ---- زمان‌بند خودکار بازخوانی قیمت‌ها (هر N ساعت + هر شب ۰۳:۱۰)
REFRESH_HOURS = float(os.environ.get("AUTO_REFRESH_HOURS", "3"))
NIGHT_HOUR, NIGHT_MIN = 3, 10
AUTO = {"last": None, "next": None, "runs": 0, "interval": REFRESH_HOURS * 3600, "enabled": True}

# Fallback values (used only when live fetch fails) — Statistical Center of Iran, Azar 1405
FALLBACK_INFLATION = {"annual": 83.4, "point": 94.9, "monthly": 6.3, "month_label": "آذر",
                      "source_url": "", "fallback": True}


def db():
    c = sqlite3.connect(DB, timeout=20)
    c.execute("CREATE TABLE IF NOT EXISTS cache(key TEXT PRIMARY KEY, ts REAL, json TEXT)")
    c.execute("CREATE TABLE IF NOT EXISTS baseline(key TEXT PRIMARY KEY, price REAL, ts REAL)")
    return c


def cache_get(key):
    with LOCK:
        c = db()
        row = c.execute("SELECT ts, json FROM cache WHERE key=?", (key,)).fetchone()
        c.close()
    if not row:
        return None, 0
    return json.loads(row[1]), row[0]


def cache_set(key, obj):
    with LOCK:
        c = db()
        c.execute("INSERT OR REPLACE INTO cache(key, ts, json) VALUES(?,?,?)",
                  (key, time.time(), json.dumps(obj, ensure_ascii=False)))
        c.commit()
        c.close()


def baseline_index(indicators):
    """Geometric mean of current prices vs the first snapshot ever stored (base = 100)."""
    out = []
    with LOCK:
        c = db()
        for ind in indicators:
            row = c.execute("SELECT price, ts FROM baseline WHERE key=?", (ind["key"],)).fetchone()
            if not row:
                c.execute("INSERT INTO baseline(key, price, ts) VALUES(?,?,?)",
                          (ind["key"], ind["median"], time.time()))
                row = (ind["median"], time.time())
            base = row[0]
            out.append({"key": ind["key"], "ratio": round(ind["median"] / base, 4),
                        "since": row[1]})
        c.commit()
        c.close()
    ratios = [o["ratio"] for o in out if o["ratio"] > 0]
    if not ratios:
        return 1.0, out
    g = math.exp(sum(math.log(r) for r in ratios) / len(ratios))
    return round(g, 4), out


def get_data(force=False):
    now = time.time()
    mats, ts = cache_get("materials")
    if force or not mats or now - ts > TTL_MATERIALS:
        try:
            cats, errors = sources.fetch_materials()
            inds = sources.indicators(cats)
            # میلگرد از منبع جایگزین و به‌روز (نرخ کارخانه‌ها)
            try:
                alt = sources.fetch_rebar_alt()
                hit = False
                for i, ind in enumerate(inds):
                    if ind["key"] == "rebar_a3":
                        inds[i] = dict(ind, **alt); hit = True
                if not hit:
                    inds.append({"key": "rebar_a3", "title": "میلگرد آجدار A3", "unit": "کیلوگرم",
                                 "cat": "rebar", **alt})
            except Exception as e:  # noqa
                errors["rebar_alt"] = str(e)[:150]
            if len(inds) < 4:
                raise RuntimeError("too few indicators: %s" % errors)
            mats = {
                "indicators": inds,
                "categories": {k: {"title": v["title"], "updated": v["updated"], "count": len(v["items"]),
                                   "url": v["url"]} for k, v in cats.items()},
                "fetched_at": now, "source": "khanedade.ir", "stale": False,
            }
            cache_set("materials", mats)
            ts = now
        except Exception as e:  # keep stale data if we have it
            if not mats:
                mats = {"indicators": [], "categories": {}, "fetched_at": now, "source": "", "stale": True,
                        "error": str(e)[:200]}
    inf, its = cache_get("inflation")
    if force or not inf or now - its > TTL_INFLATION:
        try:
            f = sources.fetch_inflation()
            if f and f.get("annual") and f.get("monthly"):
                f["fetched_at"] = now
                f["fallback"] = False
                inf = f
                cache_set("inflation", inf)
                its = now
            elif not inf:
                inf = dict(FALLBACK_INFLATION, fetched_at=now)
        except Exception:
            if not inf:
                inf = dict(FALLBACK_INFLATION, fetched_at=now)
    idx, detail = baseline_index(mats.get("indicators", []))
    auto = {"enabled": AUTO["enabled"], "interval_hours": REFRESH_HOURS,
            "last": AUTO["last"], "next": AUTO["next"], "runs": AUTO["runs"],
            "nightly": "%02d:%02d" % (NIGHT_HOUR, NIGHT_MIN)}
    return {"materials": mats, "inflation": inf, "index": idx, "index_detail": detail,
            "server_time": now, "cache_age_sec": int(now - ts) if ts else None, "auto": auto}


def _next_night(now):
    lt = time.localtime(now)
    t = time.mktime((lt.tm_year, lt.tm_mon, lt.tm_mday, NIGHT_HOUR, NIGHT_MIN, 0, 0, 0, -1))
    if t <= now:
        t += 86400
    return t


def _plan_next(now):
    base = AUTO["last"] or now
    return min(base + AUTO["interval"], _next_night(now))


def auto_loop():
    """رشته پس‌زمینه: هر REFRESH_HOURS ساعت و هر شب ۰۳:۱۰ قیمت‌ها را خودکار تازه می‌کند."""
    meta, _ = cache_get("auto_meta")
    if meta:
        AUTO["last"] = meta.get("last"); AUTO["runs"] = meta.get("runs", 0)
    AUTO["next"] = _plan_next(time.time())
    while True:
        time.sleep(20)
        if not AUTO["enabled"]:
            continue
        if time.time() >= AUTO["next"]:
            try:
                get_data(force=True)
                AUTO["runs"] += 1
            except Exception:  # noqa
                pass
            AUTO["last"] = time.time()
            AUTO["next"] = _plan_next(AUTO["last"])
            cache_set("auto_meta", {"last": AUTO["last"], "runs": AUTO["runs"]})


class Handler(SimpleHTTPRequestHandler):
    def __init__(self, *a, **kw):
        super().__init__(*a, directory=WEB, **kw)

    def log_message(self, fmt, *args):
        with open(os.path.join(ROOT, "server.log"), "a") as f:
            f.write("%s %s\n" % (time.strftime("%H:%M:%S"), fmt % args))

    def _json(self, obj, code=200):
        body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        u = urlparse(self.path)
        if u.path == "/api/data":
            q = parse_qs(u.query)
            return self._json(get_data(force=bool(q.get("refresh"))))
        if u.path == "/api/health":
            return self._json({"ok": True, "t": time.time()})
        if u.path == "/":
            self.path = "/index.html"
        return super().do_GET()


if __name__ == "__main__":
    port = int(os.environ.get("PORT", "8000"))
    # warm the cache in background so the first page load is fast
    threading.Thread(target=lambda: get_data(force=True), daemon=True).start()
    threading.Thread(target=auto_loop, daemon=True).start()
    print("serving on", port, flush=True)
    ThreadingHTTPServer(("0.0.0.0", port), Handler).serve_forever()
