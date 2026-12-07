# 🛠️ ساخت از سورس

<div align="right">

## پیش‌نیازها

| ابزار | نسخه |
|---|---|
| JDK | ۲۱ |
| apktool | ۳٫۰٫۳ |
| Android build-tools | ۳۵ |
| Android platform (`android.jar`) | ۳۵ |
| Python | ۳٫۱۰+ (اسکریپت پچ) |

## ساخت

```bash
cd source
# build.sh مسیرهای ابزار را از /tmp/tools می‌خواند؛ اگر جای دیگری است، بالای فایل اصلاحش کن
./build.sh
```

اسکریپت این کارها را انجام می‌کند:

1. `tools/patch_smali.py` — تضمین می‌کند فایل `GameActivity.smali` **دست‌نخورده** بماند
   (همان نسخهٔ اصلی بازی؛ هیچ قلابی در استارت بازی نیست).
2. `javac` روی `src/org/stronghold/port/*.java` با `android.jar`.
3. `d8` برای ساخت `classes.dex`.
4. `apktool b` روی درخت دیکدشده.
5. `zipalign -P 16 4` و `apksigner` (v1+v2+v3).

> 🔑 کلید امضا در ریپو نیست. برای انتشار عمومی، کلید خودت را بساز:
> ```bash
> keytool -genkeypair -keystore my.jks -alias stronghold -keyalg RSA -keysize 2048 -validity 10000
> ```

## تست‌ها

```bash
# ۶۳ بررسی برای نگهبان صدا (WAV، هم‌قالب‌سازی، تشخیص کرش)
java -cp cls:<android.jar> org.stronghold.port.SpeechGuardTest <voice_fa_dir> <english_speech_dir>

# ۱۱ بررسی برای محاسبات رزولوشن
java -cp cls org.stronghold.port.MapModeTest
```

## ساختار کد

| فایل | کار |
|---|---|
| `LauncherExtras.java` | کارت‌های لانچر (فارسی، دوبله، نقشه، اتاق آنلاین) |
| `Dubbing.java` / `DubbingActivity.java` | نصب‌کنندهٔ بستهٔ دوبله |
| `SpeechGuard.java` | نگهبان صدا، هم‌قالب‌سازی، تشخیص کرش |
| `Wav.java` | خواندن/نوشتن WAV (IMA/MS-ADPCM/G.711/PCM) |
| `FullMap.java` / `MapMode.java` | محاسبات «دید نقشه» (در این نسخه غیرفعال) |
| `Theme.java` / `GameFiles.java` / `PersianPack.java` | استاب‌های کامپایل (بسته‌بندی نمی‌شوند) |

## اصل طراحی

> **هیچ تغییری در کد بازی.** همهٔ قابلیت‌ها از لانچر و بسته‌های داده انجام می‌شوند.
> نسخه‌های ۰٫۴ و ۰٫۵ پروژه قلاب‌هایی به `GameActivity` اضافه می‌کردند و بازی اصلاً بالا نمی‌آمد؛
> در ۱٫۰٫۰ همه حذف شدند و فقط تبدیل صدا به لانچر منتقل شد.

</div>
