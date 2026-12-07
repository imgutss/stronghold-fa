# 🛠️ ساخت از سورس

<div align="right">

## پیش‌نیازها

- **JDK ۲۱**
- **apktool ۳٫۰٫۳**
- **Android build-tools ۳۵**
- **Android platform ۳۵** (`android.jar`)
- **Python ۳٫۱۰+**

## ساخت

```bash
cd source
# build.sh مسیرهای ابزار را از /tmp/tools می‌خواند؛ اگر جای دیگری است، بالای فایل اصلاحش کن
./build.sh
```

اسکریپت این کارها را انجام می‌کند:

1. `tools/patch_smali.py` — `GameActivity.smali` را دست‌نخورده نگه می‌دارد.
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
# بررسی‌های نگهبان صدا (WAV، هم‌قالب‌سازی، تشخیص کرش)
java -cp cls:<android.jar> org.stronghold.port.SpeechGuardTest <voice_fa_dir> <english_speech_dir>

# بررسی‌های محاسبات رزولوشن
java -cp cls org.stronghold.port.MapModeTest
```

## ساختار کد

- `LauncherExtras.java` — کارت‌های لانچر
- `Dubbing.java` / `DubbingActivity.java` — نصب‌کنندهٔ بستهٔ دوبله
- `SpeechGuard.java` — هم‌قالب‌سازی صدا و گزارش خطا
- `Wav.java` — خواندن/نوشتن WAV (IMA/MS-ADPCM/G.711/PCM)
- `FullMap.java` / `MapMode.java` — محاسبات نقشه
- `Theme.java` / `GameFiles.java` / `PersianPack.java` — استاب کامپایل

</div>
