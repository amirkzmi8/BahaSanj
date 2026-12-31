# -*- coding: utf-8 -*-
"""ساخت فایل داده‌ی استاتیک: web/data.json

برای میزبانی رایگان و بدون سرور (GitHub Pages / Cloudflare Pages / Netlify).
یک بار (یا با کرون گیت‌هاب هر ۳ ساعت) اجرا می‌شود و قیمت‌های تازه را داخل
همین فایل JSON می‌ریزد؛ اپ همان را می‌خواند. اگر دریافت ناموفق بود، فایل
قبلی دست‌نخورده می‌ماند تا اپ هرگز با داده‌ی خالی بالا نیاید.
"""
import json, os, sys, time, urllib.request

import sources

ROOT = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(ROOT, "web", "data.json")
REFRESH_HOURS = 3
NIGHT = "03:10"


def read_old():
    try:
        with open(OUT, encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return None


def build():
    errors = {}
    inds = []
    cats = {}
    try:
        cats_raw, errors = sources.fetch_materials()
        inds = sources.indicators(cats_raw)
        cats = {k: {"title": v["title"], "updated": v["updated"], "count": len(v["items"]),
                    "url": v["url"]} for k, v in cats_raw.items()}
    except Exception as e:  # noqa
        errors["materials"] = str(e)[:150]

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

    inf = None
    try:
        f = sources.fetch_inflation()
        if f and f.get("annual") and f.get("monthly"):
            inf = dict(f, fallback=False, fetched_at=time.time())
    except Exception as e:  # noqa
        errors["inflation"] = str(e)[:150]

    return inds, cats, inf, errors


def from_local_server():
    """اگر دریافت مستقیم نشد، از سرور محلی همان ماشین (اگر روشن باشد) بردار."""
    try:
        with urllib.request.urlopen("http://localhost:8000/api/data", timeout=20) as r:
            d = json.loads(r.read().decode("utf-8"))
        if len((d.get("materials") or {}).get("indicators") or []) >= 4:
            return d
    except Exception as e:  # noqa
        print("local server unavailable:", e)
    return None


def main():
    now = time.time()
    old = read_old()
    inds, cats, inf, errors = build()

    if len(inds) < 4:
        d = from_local_server()
        if d is not None:
            d["auto"] = dict(d.get("auto") or {}, mode="static", last=now,
                             next=now + REFRESH_HOURS * 3600,
                             runs=int(((old or {}).get("auto") or {}).get("runs", 0)) + 1)
            with open(OUT, "w", encoding="utf-8") as f:
                json.dump(d, f, ensure_ascii=False, indent=1)
            print("wrote %s from local server cache: %d indicators" % (OUT, len(d["materials"]["indicators"])))
            return 0
    if len(inds) < 4:
        # دریافت ناموفق: نسخه‌ی قبلی را نگه می‌داریم
        print("fetch failed, keeping previous data:", errors)
        if old is None:
            sys.exit(1)
        return 0

    if inf is None:
        inf = (old or {}).get("inflation") or {
            "annual": 83.4, "point": 94.9, "monthly": 6.3, "month_label": "آذر", "fallback": True}

    old_auto = (old or {}).get("auto") or {}
    data = {
        "materials": {
            "indicators": inds, "categories": cats, "fetched_at": now,
            "source": "khanedade.ir + ahan-sazeh.ir", "stale": False,
            "errors": errors if errors else None,
        },
        "inflation": inf,
        "index": (old or {}).get("index", 1),
        "index_detail": [],
        "server_time": now,
        "cache_age_sec": 0,
        "auto": {
            "enabled": True, "interval_hours": REFRESH_HOURS,
            "last": now, "next": now + REFRESH_HOURS * 3600,
            "runs": int(old_auto.get("runs", 0)) + 1, "nightly": NIGHT,
            "mode": "static",
        },
    }
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=1)
    print("wrote %s: %d indicators, inflation %.1f%%, errors=%s" % (OUT, len(inds), inf.get("annual", 0), errors or "none"))
    return 0


if __name__ == "__main__":
    sys.exit(main())
