# -*- coding: utf-8 -*-
"""Live data sources: building-material prices (khanedade.ir) and Iran inflation (Statistical Center via news)."""
import re, json, urllib.request, urllib.error, time

UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"
FA_DIGITS = str.maketrans("۰۱۲۳۴۵۶۷۸۹٠١٢٣٤٥٦٧٨٩٫٬", "01234567890123456789.,")


def fetch(url, timeout=25):
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Language": "fa-IR,fa;q=0.9"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        raw = r.read()
    return raw.decode("utf-8", "ignore")


def num(s):
    s = s.translate(FA_DIGITS)
    s = re.sub(r"[^\d.]", "", s)
    try:
        return float(s)
    except Exception:
        return None


def strip_tags(h):
    h = re.sub(r"<script.*?</script>", " ", h, flags=re.S)
    h = re.sub(r"<style.*?</style>", " ", h, flags=re.S)
    h = re.sub(r"<[^>]+>", " ", h)
    return re.sub(r"\s+", " ", h)


# ---------------------------------------------------------------- materials
MATS = {
    "cement": "سیمان",
    "rebar": "میلگرد",
    "brick": "آجر",
    "block": "بلوک",
    "gypsum": "گچ",
}

ANCHOR = re.compile(r'<a class="block[^"]*" href="(/materials/[^"]+)">(.*?)</a>', re.S)


def scrape_category(slug):
    url = "https://khanedade.ir/materials/" + slug
    html = fetch(url)
    text = strip_tags(html)
    m = re.search(r"آخرین بروزرسانی:\s*([۰-۹0-9]+\s+\S+\s+[۰-۹0-9]+)", text)
    updated = m.group(1) if m else ""
    items = []
    for _, body in ANCHOR.findall(html):
        nm = re.search(r'<h2[^>]*>(.*?)</h2>', body, re.S)
        pr = re.search(r'text-left shrink-0"><div class="font-bold[^"]*">([^<]+?) تومان</div>', body, re.S)
        if not nm or not pr:
            continue
        name = re.sub(r"<[^>]+>", "", nm.group(1)).strip()
        price = num(pr.group(1))
        if price:
            items.append({"name": name, "price": price})
    # keep the cheapest offer per product line, sorted ascending by price
    items.sort(key=lambda x: x["price"])
    return {"slug": slug, "title": MATS.get(slug, slug), "url": url, "updated": updated, "items": items}


def fetch_materials():
    out, errors = {}, {}
    for slug in MATS:
        try:
            out[slug] = scrape_category(slug)
        except Exception as e:  # noqa
            errors[slug] = str(e)[:200]
    return out, errors


# ---------------------------------------------------------------- inflation
INFLATION_URLS = [
    "https://www.aryanews.com/fa/News/120261229175555598/%D9%85%DB%8C%D8%B2%D8%A7%D9%86-%D8%AA%D9%88%D8%B1%D9%85-%D8%A2%D8%B0%D8%B1%D9%85%D8%A7%D9%87-%D8%A7%D8%B9%D9%84%D8%A7%D9%85-%D8%B4%D8%AF",
    "https://www.zoomit.ir/iran-news/474118-iran-azar-1405-inflation-report/",
    "https://www.zoomon.ir/inflation-rate/12023-iran-azar-1405-inflation-report/",
]

MONTHS = "فروردین اردیبهشت خرداد تیر مرداد شهریور مهر آبان آذر دی بهمن اسفند".split()


def _grab(text, patterns):
    for p in patterns:
        m = re.search(p, text)
        if m:
            v = num(m.group(1))
            if v and 0 < v < 500:
                return v
    return None


def parse_inflation(html):
    t = strip_tags(html)
    annual = _grab(t, [r"تورم سالانه[^.]{0,40}?([۰-۹0-9]+(?:[.٫][۰-۹0-9]+)?)\s*درصد"])
    point = _grab(t, [r"(?:نقطه[‌\s]?به[‌\s]?نقطه|نقطه[‌\s]?ای)[^.]{0,60}?([۰-۹0-9]+(?:[.٫][۰-۹0-9]+)?)\s*درصد"])
    monthly = _grab(t, [r"تورم ماهانه[^.]{0,60}?([۰-۹0-9]+(?:[.٫][۰-۹0-9]+)?)\s*درصد"])
    month_label = ""
    mm = re.search(r"آذرماه|آبان‌?ماه|مهرماه|دی‌?ماه|بهمن‌?ماه|اسفندماه|فروردین‌?ماه|اردیبهشت‌?ماه|خردادماه|تیرماه|مردادماه|شهریورماه", t)
    if mm:
        month_label = mm.group(0).replace("‌", "").replace("ماه", "")
    return {"annual": annual, "point": point, "monthly": monthly, "month_label": month_label}


def fetch_inflation():
    last = None
    for u in INFLATION_URLS:
        try:
            d = parse_inflation(fetch(u))
            d["source_url"] = u
            if d["annual"] or d["monthly"]:
                # sanity: monthly can be derived from point-to-point if missing
                if not d["monthly"] and d["point"]:
                    d["monthly"] = round(((1 + d["point"] / 100) ** (1 / 12) - 1) * 100, 2)
                last = d
                if d["annual"] and d["monthly"]:
                    return d
        except Exception:
            continue
    return last


if __name__ == "__main__":
    t0 = time.time()
    mats, errs = fetch_materials()
    for k, v in mats.items():
        print(k, v["updated"], len(v["items"]), v["items"][:2])
    print("errors", errs)
    print("inflation", fetch_inflation())
    print("took", round(time.time() - t0, 1))


# ---------------------------------------------------------------- indicators (unit-clean medians)
def _median(v):
    v = sorted(v)
    n = len(v)
    if not n:
        return None
    return v[n // 2] if n % 2 else (v[n // 2 - 1] + v[n // 2]) / 2


INDICATORS = [
    # key, title, unit, category, name-predicate keywords (any), exclude, price band
    {"key": "cement_bag", "title": "سیمان تیپ ۲ — کیسه ۵۰ کیلو", "unit": "کیسه", "cat": "cement",
     "any": ["کیسه ۵۰"], "all": ["سیمان"], "none": ["سفید"], "band": (100000, 1500000)},
    {"key": "cement_bulk", "title": "سیمان تیپ ۲ — فله", "unit": "تن", "cat": "cement",
     "any": ["تن (فله)"], "all": ["سیمان"], "none": ["سفید"], "band": (2000000, 15000000)},
    {"key": "rebar_a3", "title": "میلگرد آجدار A3", "unit": "کیلوگرم", "cat": "rebar",
     "any": ["A3"], "all": ["میلگرد"], "none": [], "band": (40000, 400000)},
    {"key": "brick_hollow", "title": "آجر رسی / نما", "unit": "عدد", "cat": "brick",
     "any": ["رسی", "نما"], "all": ["آجر"], "none": ["عمده"], "band": (2000, 90000)},
    {"key": "block_cement", "title": "بلوک سیمانی", "unit": "عدد", "cat": "block",
     "any": ["بلوک سیمانی"], "all": [], "none": ["هبلکس"], "band": (5000, 120000)},
    {"key": "gypsum_bag", "title": "گچ سفیدکاری — کیسه ۲۵ کیلو", "unit": "کیسه", "cat": "gypsum",
     "any": ["کیسه ۲۵"], "all": ["گچ"], "none": ["عمده", "خاک"], "band": (60000, 700000)},
]


def indicators(cats):
    out = []
    for ind in INDICATORS:
        items = cats.get(ind["cat"], {}).get("items", [])
        sel = []
        for it in items:
            n = it["name"]
            if ind["all"] and not all(k in n for k in ind["all"]):
                continue
            if ind["any"] and not any(k in n for k in ind["any"]):
                continue
            if any(k in n for k in ind["none"]):
                continue
            lo, hi = ind["band"]
            if not (lo <= it["price"] <= hi):
                continue
            sel.append(it["price"])
        if sel:
            out.append({"key": ind["key"], "title": ind["title"], "unit": ind["unit"],
                        "cat": ind["cat"], "median": round(_median(sel)), "min": min(sel),
                        "max": max(sel), "n": len(sel),
                        "updated": cats.get(ind["cat"], {}).get("updated", "")})
    return out


# ---------------------------------------------------------------- rebar (alternate live source)
REBAR_ALT_URL = "https://ahan-sazeh.ir/steel/rebar/"
REBAR_VAT = 1.10  # نرخ کارخانه بدون مالیات است؛ +۱۰٪ ارزش افزوده


def _fa(n):
    return str(n).translate(str.maketrans("0123456789", "۰۱۲۳۴۵۶۷۸۹"))


def fetch_rebar_alt():
    """میانه نرخ کارخانه‌ها برای میلگرد آجدار سایز ۱۴ تا ۲۵ (کیلوگرم) از ahan-sazeh.ir"""
    import datetime
    t = strip_tags(fetch(REBAR_ALT_URL))
    row_re = re.compile(
        r"میلگرد\s*([۰-۹0-9]{1,2})\s+([۰-۹0-9,٬]{4,})\s+[^\s]*?٪\s+([۰-۹0-9,٬]{4,})\s+([۰-۹0-9,٬]{4,})\s+([۰-۹0-9]{1,2})\s+"
        r"(امروز|دیروز)\s*·\s*([۰-۹0-9:]{3,5})")
    prices, lo, hi, makers = [], [], [], []
    stamp_time = ""
    for m in row_re.finditer(t):
        size = int(num(m.group(1)) or 0)
        if size < 14 or size > 25:
            continue
        p = num(m.group(2)); a = num(m.group(3)); b = num(m.group(4))
        if not p or not (40000 <= p <= 400000):
            continue
        prices.append(p); lo.append(a); hi.append(b)
        makers.append(int(num(m.group(5)) or 0))
        stamp_time = m.group(7)
    if len(prices) < 3:
        raise RuntimeError("rebar rows not found")
    med = _median(prices) * REBAR_VAT
    try:
        import jdatetime
        jd = jdatetime.date.today()
        date_txt = "%s %s %s" % (_fa(jd.day), MONTHS[jd.month - 1], _fa(jd.year))
    except Exception:
        date_txt = "امروز"
    updated = date_txt + (" · " + stamp_time if stamp_time else "")
    return {"median": round(med), "min": round(min(lo) * REBAR_VAT), "max": round(max(hi) * REBAR_VAT),
            "n": len(prices), "updated": updated, "source": "ahan-sazeh.ir",
            "note": "میانه نرخ کارخانه‌ها + ۱۰٪ ارزش افزوده، سایز ۱۴ تا ۲۵"}


if __name__ == "__main__":
    print(fetch_rebar_alt())
