<div align="center">

<img src="assets/banner.png" width="100%" alt="Stronghold FA — نسخهٔ کامل فارسی Stronghold برای اندروید">

</div>

<div align="center">

<a href="https://github.com/imgutss/stronghold-fa/releases/latest"><img src="https://img.shields.io/github/v/release/imgutss/stronghold-fa?style=for-the-badge&label=%D8%A2%D8%AE%D8%B1%DB%8C%D9%86%20%D9%86%D8%B3%D8%AE%D9%87&color=c9962f&labelColor=1a120d" alt="release"></a>
<a href="https://github.com/imgutss/stronghold-fa/releases"><img src="https://img.shields.io/github/downloads/imgutss/stronghold-fa/total?style=for-the-badge&label=%D8%AF%D8%A7%D9%86%D9%84%D9%88%D8%AF&color=c9962f&labelColor=1a120d" alt="downloads"></a>
<img src="https://img.shields.io/badge/Android-9%2B-3ddc84?style=for-the-badge&labelColor=1a120d" alt="android">
<img src="https://img.shields.io/badge/%D9%81%D8%A7%D8%B1%D8%B3%DB%8C-%DA%A9%D8%A7%D9%85%D9%84-c9962f?style=for-the-badge&labelColor=1a120d" alt="farsi">
<img src="https://img.shields.io/badge/License-MIT-c9962f?style=for-the-badge&labelColor=1a120d" alt="license">

</div>

<br>

<div align="center">

<a href="https://github.com/imgutss/stronghold-fa/releases/latest/download/Stronghold-FA-1.0.0.apk"><img src="assets/btn-launcher.png" width="31%" alt="دانلود لانچر"></a>&nbsp;<a href="https://github.com/imgutss/stronghold-fa/releases/latest/download/Stronghold-Data-1.0.0.zip"><img src="assets/btn-data.png" width="31%" alt="دانلود دیتای بازی"></a>&nbsp;<a href="https://github.com/imgutss/stronghold-fa/releases/latest/download/SHA256SUMS.txt"><img src="assets/btn-checksum.png" width="31%" alt="چک‌سام"></a>

</div>

<p align="center">
<a href="#install">نصب</a> &nbsp;·&nbsp; <a href="#data">دیتا</a> &nbsp;·&nbsp; <a href="#dubbing">دوبله</a> &nbsp;·&nbsp; <a href="#multiplayer">چندنفره</a> &nbsp;·&nbsp; <a href="#gallery">تصاویر</a> &nbsp;·&nbsp; <a href="#problems">مشکلات</a> &nbsp;·&nbsp; <a href="#build">ساخت از سورس</a>
</p>

<br>

<div align="center"><img src="assets/sec-about.png" width="100%" alt="این چیه؟"></div>

**Stronghold FA** یک بستهٔ فارسی‌سازی کامل برای Stronghold Crusader روی اندروید است. کد اصلی بازی دست نمی‌خورد؛ همهٔ فارسی‌سازی از لانچر و فایل‌های بازی (`.tex` متن‌ها، `.map` نقشه‌ها، `.wav` صداها) اعمال می‌شود و هر لحظه می‌شود به حالت انگلیسی برگشت.

- 🏰 **لانچر فارسی راست‌به‌چپ** — همهٔ تنظیمات در یک صفحه، بدون منوی درهم
- 📜 **ترجمهٔ کامل** متن‌ها، منوها، پیام‌های بازی و راهنماها
- 😄 **دیالوگ‌های طنز فارسی** (اختیاری) — یک کلید، برگشت‌پذیر
- 🎙️ **دوبله** — ۱۰ پیام مهم نبرد با صدای فارسی، به‌علاوهٔ نصب‌کنندهٔ بستهٔ کامل دوبله
- 🗺️ **۳ نقشهٔ جدید** — تنگهٔ مارگ، محاصرهٔ واحه، دژ الموت
- 👥 **چندنفرهٔ LAN** تا ۸ نفر روی هات‌اسپات یا VPN
- 🔤 **فونت وزیرمتن** از قبل داخل بسته — بدون نصب فونت
- 🛠️ **گزارش خطای فارسی** — اگر بازی بست، لانچر علتش را می‌گوید

---

<a name="download"></a>
<div align="center"><img src="assets/sec-download.png" width="100%" alt="دانلود"></div>

هر سه فایل روی همین ریپو (بخش Releases) میزبانی می‌شوند — بدون لینک واسطه.

**۱. لانچر** — [Stronghold-FA-1.0.0.apk](https://github.com/imgutss/stronghold-fa/releases/latest/download/Stronghold-FA-1.0.0.apk) · ۵۷ مگابایت
لانچر فارسی + بسته‌های فارسی‌سازی + نقشه‌ها. این تنها فایلی است که نصب می‌شود.

**۲. دیتای بازی** — [Stronghold-Data-1.0.0.zip](https://github.com/imgutss/stronghold-fa/releases/latest/download/Stronghold-Data-1.0.0.zip) · ۶۴۱ مگابایت
فایل‌های خود بازی (گرافیک، صدا، نقشه‌های اصلی). فقط یک‌بار دانلود می‌شود.

**۳. چک‌سام** — [SHA256SUMS.txt](https://github.com/imgutss/stronghold-fa/releases/latest/download/SHA256SUMS.txt)
برای اینکه مطمئن شوی فایل سالم دانلود شده. در ترمینال:

```bash
sha256sum -c SHA256SUMS.txt
```

> اگر نسخهٔ قدیمی‌تری روی گوشی داری، اول حذفش نکن — فقط APK جدید را روی آن نصب کن تا تنظیمات و سیوها بمانند.

---

<a name="install"></a>
<div align="center"><img src="assets/sec-install.png" width="100%" alt="راه‌اندازی"></div>

### قدم ۱ — لانچر را نصب کن

APK را دانلود و باز کن. اگر اندروید هشدار داد، برای همان مرورگر یا فایل‌منیجر **«نصب برنامه‌های ناشناس»** را روشن کن. اگر Play Protect هشدار داد، **Install anyway** را بزن (برنامه امضای شخصی دارد، در استور نیست).

### قدم ۲ — دیتا را در حافظه بریز

ZIP را در حافظهٔ گوشی اکسترکت کن. داخلش یک پوشه به نام `Stronghold Extreme HD` هست؛ **محتوای داخل آن پوشه** باید این‌جا بنشیند:

```
/sdcard/Stronghold/game/
├── cr_fa.tex          متن فارسی
├── fx/                صداها
├── maps/              نقشه‌ها
└── ...
```

نکته‌های مهم:

- مسیر دقیقاً `Stronghold/game` باشد، نه `Android/data` و نه داخل `Download/Stronghold Extreme HD/game`.
- یک لایه پوشهٔ اضافه، شایع‌ترین دلیل «بازی بالا نمی‌آید» است.
- حدود ۱٫۵ گیگابایت فضای خالی لازم است (دیتا + فایل‌های موقت اکسترکت).

### قدم ۳ — مسیر را یک‌بار به لانچر معرفی کن

لانچر را باز کن → کارت **«پوشهٔ بازی»** → پوشهٔ `game` را انتخاب کن. لانچر مسیر را ذخیره می‌کند و دفعهٔ بعد خودش پیدا می‌کند.

### قدم ۴ — صدا را انتخاب کن

کارت **«صدا»** → یکی از سه حالت: ۱۰ پیام فارسی، دوبلهٔ کامل، یا انگلیسی. جزئیاتش در بخش [دوبله](#dubbing) است.

### قدم ۵ — شروع بازی

دکمهٔ **«شروع بازی»**. اگر برای اولین بار دوبلهٔ کامل را نصب کرده‌ای، یک نوار «هم‌سان‌سازی صدا» می‌بینی که تا ۱۰۰٪ می‌رود؛ فقط یک‌بار است، صبر کن و گوشی را نبند.

---

<a name="data"></a>
<div align="center"><img src="assets/sec-data.png" width="100%" alt="دیتای بازی"></div>

**دیتای بازی از کجا می‌آید؟** از نسخهٔ PC بازی؛ همان فایل‌هایی که موتور بازی روی اندروید می‌خواند. بستهٔ ما فقط فایل‌های متنی، صوتی و نقشه‌های ترجمه‌شده را روی آن سوار می‌کند.

**اگر بازی را از قبل داری و نمی‌خواهی ۶۴۱ مگابایت دوباره دانلود کنی:** کافی است دیتای موجودت در `Stronghold/game` باشد و فقط APK جدید را نصب کنی — لانچر فایل‌های فارسی را خودش کنار همان‌ها می‌گذارد.

**اگر جا کم داری:** بعد از اکسترکت، فایل ZIP را پاک کن. پوشهٔ `game` تنها چیزی است که لازم است.

---

<a name="dubbing"></a>
<div align="center"><img src="assets/sec-dubbing.png" width="100%" alt="دوبلهٔ فارسی"></div>

سه حالت در کارت **«صدا»**:

**🎙️ ۱۰ پیام مهم نبرد** (پیش‌فرض، بدون دانلود)
پیام‌هایی که بیشتر از همه در بازی می‌شنوی — حمله، عقب‌نشینی، کمبود منابع، هشدار قلعه — با صدای فارسی، از قبل داخل APK. سریع‌ترین راه برای اینکه بازی‌ات فارسی حرف بزند.

**🎬 دوبلهٔ کامل**
بستهٔ کامل صدا را از [err0r.ir](https://err0r.ir) بگیر، بعد در کارت صدا **«نصب خودکار fx»** را بزن و بسته را انتخاب کن. لانچر فایل‌ها را به قالب اصلی بازی (`IMA ADPCM`، ۲۲۰۵۰ هرتز) تبدیل و جای‌گذاری می‌کند. اگر تعداد فایل‌ها زیاد باشد چند دقیقه طول می‌کشد.

**🇬🇧 انگلیسی**
صدای اصلی بازی، دست‌نخورده.

**برگشت به عقب:** همان کارت → «صدای اصلی انگلیسی». نسخهٔ پشتیبان در `game/fx/speech_en_bak` می‌ماند و هیچ‌وقت پاک نمی‌شود.

**دیالوگ‌های طنز:** کارت «متن» → «دیالوگ‌های طنز». با یک کلیک روی `cr_fa.tex` سوار می‌شود و با یک کلیک هم برمی‌گردد به متن عادی.

---

<a name="multiplayer"></a>
<div align="center"><img src="assets/sec-multiplayer.png" width="100%" alt="چندنفره"></div>

تا **۸ نفر** روی یک شبکهٔ محلی. نه اینترنت لازم است، نه حساب.

**۱. شبکه** — یک گوشی هات‌اسپات بدهد و بقیه به آن وصل شوند. اگر هم‌شبکه نیستید، هر دو گوشی را با **Tailscale** یا **ZeroTier** به یک شبکهٔ مجازی وصل کن.

**۲. میزبان** — بازی → چندنفره → **ساخت اتاق**. IP میزبان در کارت «اتاق آنلاین» نوشته می‌شود.

**۳. مهمان‌ها** — بازی → چندنفره → **پیوستن** و IP میزبان را وارد کن (یا اتاق را از لیست انتخاب کن).

**اگر اتاق دیده نشد، به‌ترتیب بررسی کن:**

- هر دو گوشی واقعاً روی یک شبکه باشند (هات‌اسپات بدون اینترنت هم کافی است).
- میزبان **اول** اتاق بسازد، مهمان بعد وصل شود.
- روی هر دو گوشی VPN و DNS خصوصی خاموش باشد — Tailscale/ZeroTier خودشان «شبکه»‌اند، VPN دوم را قطع کن.
- «تست اتصال» در لانچر فقط دسترسی اینترنت را می‌سنجد؛ قرمز بودنش بازی محلی را خراب نمی‌کند.

---

<a name="gallery"></a>
<div align="center"><img src="assets/sec-gallery.png" width="100%" alt="تصاویر"></div>

<p align="center"><b>منوی اصلی بازی — کامل فارسی</b></p>
<div align="center"><img src="screenshots/ingame-mainmenu.jpg" width="100%" alt="منوی اصلی فارسی"></div>

<p align="center"><b>نبرد و منوی تنظیمات فارسی</b></p>
<div align="center"><img src="screenshots/ingame-battle.jpg" width="100%" alt="نبرد فارسی"></div>

<div align="center"><img src="screenshots/ingame-settings.jpg" width="100%" alt="تنظیمات فارسی"></div>

<p align="center"><b>رابط بازی با ترجمهٔ کامل</b></p>
<div align="center"><img src="screenshots/ingame-hud.jpg" width="100%" alt="HUD فارسی"></div>

<div align="center"><img src="screenshots/ingame-maps.jpg" width="100%" alt="انتخاب نقشه"></div>

<p align="center"><b>لانچر فارسی</b></p>
<div align="center"><img src="screenshots/launcher-persian.jpg" width="49%" alt="لانچر"> <img src="screenshots/launcher-cards.jpg" width="49%" alt="کارت‌های لانچر"></div>

---

<a name="problems"></a>
<div align="center"><img src="assets/sec-problems.png" width="100%" alt="مشکلات"></div>

<details>
<summary><b>بازی نصب می‌شود ولی باز نمی‌شود / بلافاصله برمی‌گردد</b></summary>

۱. مسیر دیتا را چک کن: باید `Stronghold/game/` وجود داشته باشد و داخلش `fx` و `maps` باشد.
۲. مطمئن شو ZIP کامل اکسترکت شده (اگر اکسترکت نصفه مانده باشد، فایل‌ها ناقص‌اند).
۳. APK را یک‌بار حذف و دوباره نصب کن؛ تنظیمات لانچر پاک می‌شود ولی سیوهای بازی سر جایشان می‌مانند.
</details>

<details>
<summary><b>صدا انگلیسی است، فارسی نشد</b></summary>

کارت «صدا» → «دوبلهٔ کامل» → «نصب خودکار fx». اگر دوبلهٔ کامل را نداری، «۱۰ پیام فارسی» را انتخاب کن؛ همان هم صدای نبرد را فارسی می‌کند.
</details>

<details>
<summary><b>متن‌ها به‌هم‌ریخته یا مربعی نشان داده می‌شوند</b></summary>

فایل `cr_fa.tex` باید در ریشهٔ `Stronghold/game` باشد. کارت «متن» → «فارسی‌سازی» را یک‌بار دیگر بزن تا دوباره کپی شود.
</details>

<details>
<summary><b>بازی وسط کار بست</b></summary>

دفعهٔ بعد لانچر علت را فارسی می‌گوید و دکمهٔ **«کپی گزارش فنی»** می‌دهد. همان متن را در [Issues](https://github.com/imgutss/stronghold-fa/issues) بفرست — سریع‌تر از هر توضیح دیگری مشکل پیدا می‌شود.
</details>

<details>
<summary><b>نصب دوبلهٔ کامل خیلی طول می‌کشد</b></summary>

طبیعی است: هر فایل صوتی باید به قالب بازی تبدیل شود. یک‌بار انجام می‌شود و نتیجه ذخیره می‌ماند. گوشی را در شارژ و روشن نگه دار.
</details>

<details>
<summary><b>حافظه پر شد</b></summary>

ZIP دانلودشده و نسخهٔ Windows داخل پوشهٔ `Stronghold Extreme HD` بعد از اکسترکت لازم نیستند — فقط `Stronghold/game` را نگه دار.
</details>

راهنمای کامل‌تر: [docs/05-troubleshooting.md](docs/05-troubleshooting.md)

---

<a name="build"></a>
<div align="center"><img src="assets/sec-build.png" width="100%" alt="ساخت از سورس"></div>

```bash
cd source
./build.sh
```

پیش‌نیازها: **JDK 21**، **apktool 3.0.3**، **Android build-tools 35**، **platform 35**، **Python 3.10+**.

کد لانچر، نگهبان صدا، نصب‌کنندهٔ دوبله و تست‌ها در پوشهٔ [`source/`](source) است. برای امضا کردن APK باید کی‌استور خودت را در `build.sh` بگذاری. تست‌ها:

```bash
cd source/test && ./run_tests.sh
```

مستندات: [نصب](docs/01-install.md) · [دیتا](docs/02-game-data.md) · [دوبله](docs/03-persian-dubbing.md) · [چندنفره](docs/04-multiplayer.md) · [مشکلات](docs/05-troubleshooting.md) · [ساخت](docs/06-build-from-source.md)

---

<div align="center">

**کد این پروژه زیر [MIT](LICENSE) است.** فونت Vazirmatn زیر OFL 1.1. دیتا و صدای اصلی بازی متعلق به صاحبانش است و این پروژه فقط فارسی‌سازی و لانچر را اضافه می‌کند.

<br>

ساخته و بهبودداده‌شده توسط **[imgutss](https://github.com/imgutss)**

اگر به کارت آمد، یک ⭐ بده — بقیه هم پیدایش می‌کنند.

</div>
