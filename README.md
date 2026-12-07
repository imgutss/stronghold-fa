<div align="center">

# 🏰 Stronghold FA

**نسخهٔ فارسی Stronghold برای اندروید — لانچر فارسی، متن و فونت فارسی، دوبلهٔ کامل، ۳ نقشه و چندنفره**

[![Release](https://img.shields.io/github/v/release/imgutss/stronghold-fa?style=for-the-badge&color=D4A24C&label=download)](https://github.com/imgutss/stronghold-fa/releases/latest)
[![Android](https://img.shields.io/badge/Android-9%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/imgutss/stronghold-fa/releases/latest)
[![Language](https://img.shields.io/badge/فارسی-کامل-D4A24C?style=for-the-badge)](#)

**[⬇️ دانلود APK](https://github.com/imgutss/stronghold-fa/releases/latest/download/Stronghold-FA-1.0.0.apk) · [🗂 دانلود دیتای بازی](https://github.com/imgutss/stronghold-fa/releases/latest/download/Stronghold-Data-1.0.0.zip) · [📄 تغییرات](CHANGELOG.md)**

</div>

---

## این چیه؟

لانچر فارسی + بستهٔ کامل فارسی‌سازی برای Stronghold اندروید. کد بازی دست‌نخورده است؛ همهٔ فارسی‌سازی از لانچر و فایل‌های `.tex` / `.map` / `.wav` اعمال می‌شود.

**شامل:** لانچر راست‌به‌چپ · ترجمهٔ کامل متن و منوها · دیالوگ‌های طنز (اختیاری) · ۱۰ صدای فارسی + نصب دوبلهٔ کامل · ۳ نقشهٔ جدید · چندنفرهٔ LAN تا ۸ نفر · هم‌قالب‌سازی خودکار صدا و گزارش خطا.

---

## دانلود

- **لانچر:** [Stronghold-FA-1.0.0.apk](https://github.com/imgutss/stronghold-fa/releases/latest/download/Stronghold-FA-1.0.0.apk) — ۵۷ مگابایت
- **دیتای بازی:** [Stronghold-Data-1.0.0.zip](https://github.com/imgutss/stronghold-fa/releases/latest/download/Stronghold-Data-1.0.0.zip) — ۶۴۱ مگابایت
- **چک‌سام:** [SHA256SUMS.txt](https://github.com/imgutss/stronghold-fa/releases/latest/download/SHA256SUMS.txt)

---

## نصب

**۱. لانچر را نصب کن**
APK را باز کن → نصب. اگر اندروید اجازه نداد: `تنظیمات → نصب برنامه‌های ناشناس` را برای مرورگر روشن کن.

**۲. دیتا را بگذار**
ZIP دیتا را در حافظهٔ گوشی اکسترکت کن تا مسیر **`/sdcard/Stronghold/game`** ساخته شود (نه در `Android/data`).

**۳. مسیر را یک‌بار انتخاب کن**
لانچر → «انتخاب پوشهٔ بازی» → پوشهٔ `game`.

**۴. صدا را انتخاب کن**
لانچر → کارت صدا → «۱۰ پیام فارسی» یا «دوبلهٔ کامل».

**۵. شروع بازی.**

> اگر بعد از نصب دوبله، درصدِ «هم‌سان می‌شوند…» بالا رفت، تا **۱۰۰٪** صبر کن؛ فقط یک‌بار است.

---

## دوبلهٔ فارسی

سه حالت در کارت صدا:

- 🎙️ **۱۰ پیام مهم نبرد** — بدون دانلود، داخل لانچر
- 🎬 **دوبلهٔ کامل** — بستهٔ جدا را از err0r.ir بگیر، بعد «نصب خودکار fx» را بزن و انتخابش کن
- 🇬🇧 **انگلیسی** — صدای اصلی بازی

برای برگشت به انگلیسی: همان کارت → «صدای اصلی انگلیسی». نسخهٔ پشتیبان فایل‌ها در `game/fx/speech_en_bak` می‌ماند.

---

## چندنفره

1. یک گوشی **هات‌اسپات** بدهد، گوشی دوم به آن وصل شود.
2. **روی میزبان:** بازی → چندنفره → **ساخت اتاق**.
3. **روی گوشی دوم:** بازی → چندنفره → **پیوستن** (یا وارد کردن IP میزبان).

IP میزبان را از کارت «اتاق آنلاین» بردار. اگر هات‌اسپات نداری، با **Tailscale** یا **ZeroTier** روی هر دو گوشی وصل شو — و موقع بازی روی هات‌اسپات، VPN را خاموش کن.

---

## اگر مشکلی بود

- **بازی بالا نمی‌آید / فوراً برمی‌گردد:** دیتا کامل اکسترکت نشده یا مسیر `Stronghold/game` درست نیست.
- **صدا فارسی نیست:** کارت صدا → «دوبلهٔ کامل» → نصب خودکار fx.
- **بازی وسط کار بست:** دفعهٔ بعد لانچر علتش را فارسی می‌گوید؛ دکمهٔ «کپی گزارش فنی» را بزن و همان را بفرست.
- **اتاق دیده نمی‌شود:** هر دو گوشی روی یک شبکه باشند، میزبان اول اتاق بسازد، VPN خاموش باشد.

جدول کامل خطاها: [docs/05-troubleshooting.md](docs/05-troubleshooting.md)

---

## تصاویر

<img src="screenshots/ingame-hud.jpg" width="100%">
<img src="screenshots/ingame-maps.jpg" width="100%">

<div align="center"><img src="screenshots/launcher-persian.jpg" width="49%"> <img src="screenshots/launcher-cards.jpg" width="49%"></div>

---

## ساخت از سورس

```bash
cd source
./build.sh
```

کد در پوشهٔ [`source/`](source) است (لانچر، نگهبان صدا، نصب‌کنندهٔ دوبله، تست‌ها). راهنمای کامل: [docs/06-build-from-source.md](docs/06-build-from-source.md)

---

## لایسنس

کد این پروژه زیر **MIT** منتشر می‌شود — [LICENSE](LICENSE).
فونت Vazirmatn زیر OFL. دیتای بازی و بستهٔ دوبله تابع شرایط صاحبانشان هستند.

---

<div align="center">

**ساخته‌شده توسط [imgutss](https://github.com/imgutss)** · اگر دوستش داشتی یک ⭐ بده

</div>
