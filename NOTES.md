# بهاسنج — نقشه‌ی پروژه و راهنمای تغییرات

نسخه‌ی فعلی: 1.4.2 · تیم: رونیا سازه
سایت: https://amirkzmi8.github.io/BahaSanj/

## ساختار
- web/            اپ PWA (index.html, app.js, engine.js, style.css, sw.js, manifest.json, data.json, icons, fonts)
- android/        پروژه WebView برای ساخت APK (MainActivity.java در android/app/src/main/java/ir/bahsanj/app)
- build_data.py   قیمت‌های آنلاین → web/data.json  (منابع: khanedade.ir و ahan-sazeh.ir برای میلگرد، تورم مرکز آمار)
- sources.py      توابع دریافت قیمت‌ها
- server.py       حالت با سرور محلی (api/data) — اختیاری
- test_engine.js  تست موتور محاسبه (node test_engine.js → 32 tests passed)
- build_bundle.py نسخه‌ی تک‌فایلی آفلاین → dist/bahsanj.html
- .github/workflows/refresh.yml     هر ۳ ساعت data.json را تازه و Pages را دیپلوی می‌کند
- .github/workflows/build-apk.yml   با هر تغییر در android/ فایل APK می‌سازد (artifact: BahaSanj-apk)

## نکات ضروری هنگام تغییر
1. مسیرها در manifest.json و sw.js باید نسبی بمانند (start_url: "./", scope: "./") چون سایت روی زیرمسیر /BahaSanj/ است.
2. بعد از تغییر فایل‌های web: APP_VERSION در web/app.js و CACHE در web/sw.js را یکی بالا ببر.
3. بعد از تغییر اپ اندروید: versionCode و versionName در android/app/build.gradle را بالا ببر.
4. آدرس داخل اپ: START_URL در MainActivity.java
5. قیمت‌ها خودکارند؛ اگر سرویس قیمت خطا داد build_data.py فایل قبلی را نگه می‌دارد.
6. برای APK جدید: Actions → Build Android APK → دانلود Artifact «BahaSanj-apk» (داخلش فایل apk است).
