const CACHE = "bahsanj-v7";
const SHELL = ["./", "./index.html", "./style.css", "./app.js", "./engine.js", "./manifest.json",
  "./fonts/Vazirmatn-Regular.ttf", "./fonts/Vazirmatn-Bold.ttf", "./icons/icon-192.png", "./icons/icon-512.png", "./icons/logo.svg", "./icons/apple-touch-icon.png", "./data.json"];
self.addEventListener("install", e => {
  e.waitUntil(caches.open(CACHE).then(c => c.addAll(SHELL)).then(() => self.skipWaiting()));
});
self.addEventListener("activate", e => {
  e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim()));
});
// network-first: هر بار نسخه‌ی تازه از سرور می‌آید؛ فقط وقتی اینترنت نبود از کش خوانده می‌شود
self.addEventListener("fetch", e => {
  const url = new URL(e.request.url);
  if (url.pathname.indexOf("/api/") !== -1) return;           // live data: always network
  if (e.request.method !== "GET") return;
  e.respondWith(fetch(e.request).then(res => {
    const copy = res.clone();
    caches.open(CACHE).then(c => c.put(e.request, copy)).catch(() => {});
    return res;
  }).catch(() => caches.match(e.request).then(hit => hit || caches.match("./index.html"))));
});
