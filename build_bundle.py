import os
# -*- coding: utf-8 -*-
"""ساخت نسخه تک‌فایلی (آفلاین) اپ: dist/bahsanj.html"""
import base64, io, json, os, re, urllib.request

ROOT = os.path.dirname(os.path.abspath(__file__))
WEB = os.path.join(ROOT, "web")
os.makedirs(os.path.join(ROOT, "dist"), exist_ok=True)


def b64(path, mime):
    with open(path, "rb") as f:
        return "data:%s;base64,%s" % (mime, base64.b64encode(f.read()).decode())


html = io.open(os.path.join(WEB, "index.html"), encoding="utf-8").read()
css = io.open(os.path.join(WEB, "style.css"), encoding="utf-8").read()
css = css.replace('url("fonts/Vazirmatn-Regular.ttf")', 'url("%s")' % b64(os.path.join(WEB, "fonts/Vazirmatn-Regular.ttf"), "font/ttf"))
css = css.replace('url("fonts/Vazirmatn-Bold.ttf")', 'url("%s")' % b64(os.path.join(WEB, "fonts/Vazirmatn-Bold.ttf"), "font/ttf"))

engine = io.open(os.path.join(WEB, "engine.js"), encoding="utf-8").read()
app = io.open(os.path.join(WEB, "app.js"), encoding="utf-8").read()

# snapshot of live data, embedded so the offline file still shows prices
try:
    try:
        snap = json.loads(urllib.request.urlopen("http://localhost:8000/api/data", timeout=20).read().decode())
    except Exception:
        snap = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "web", "data.json"), encoding="utf-8"))
except Exception as e:  # noqa
    snap = {}
    print("snapshot failed:", e)
snap["offline_snapshot"] = True

import re as _re
html = _re.sub(r'<link rel="stylesheet" href="style\.css[^"]*">', lambda m: "<style>\n%s\n</style>" % css, html)
html = _re.sub(r'<script src="engine\.js[^"]*"></script>', lambda m: "<script>\n%s\n</script>" % engine, html)
html = _re.sub(r'<script src="app\.js[^"]*"></script>', lambda m: "<script>\n%s\n</script>" % app, html)
html = re.sub(r'<link rel="manifest"[^>]*>', "", html)
html = re.sub(r'<link rel="icon"[^>]*>|<link rel="apple-touch-icon"[^>]*>', "", html)
html = html.replace('src="icons/logo.svg"', 'src="%s"' % b64(os.path.join(WEB, "icons/logo.svg"), "image/svg+xml"))
html = html.replace('<script src="engine.js"></script>',
                    "<script>window.__SNAPSHOT = %s;</script>\n<script>\n%s\n</script>" % (json.dumps(snap, ensure_ascii=False), engine))

# service worker is meaningless for a local file
html = re.sub(r"<script>\s*if \(\"serviceWorker\".*?</script>", "", html, flags=re.S)

out = os.path.join(ROOT, "dist", "bahsanj.html")
io.open(out, "w", encoding="utf-8").write(html)
print("wrote", out, round(os.path.getsize(out) / 1024), "KB")
