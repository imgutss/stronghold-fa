#!/bin/bash
# Builds Stronghold-FA-1.0.0.apk (versionName 1.0.0, versionCode 41) over the decoded base APK.
# Needs: /tmp/build/dec (apktool decode of the v3 APK), /tmp/tools/{apktool_3.0.3.jar,bt/android-15,pl/android-35}.
set -e
cd /tmp/build
BT=/tmp/tools/bt/android-15
AJ=/tmp/tools/pl/android-35/android.jar
SRC=/home/user/stronghold-src
OUT=/home/user/Stronghold-FA-1.0.0.apk

# hooks in the game's own start-up code (idempotent)
python3 "$SRC/tools/patch_smali.py" /tmp/build/dec/smali/org/stronghold/port/GameActivity.smali
sed -i 's/^  versionCode: .*/  versionCode: 41/' dec/apktool.yml
sed -i 's/^  versionName: .*/  versionName: 1.0.0/' dec/apktool.yml
# apktool 3.0.3 ignores versionInfo when the manifest has no versionCode attribute,
# so it is written into the manifest itself
sed -i 's| android:versionCode="[0-9]*"||g' dec/AndroidManifest.xml
sed -i 's|<manifest xmlns:android="http://schemas.android.com/apk/res/android" |<manifest xmlns:android="http://schemas.android.com/apk/res/android" android:versionCode="41" android:versionName="1.0.0" |' dec/AndroidManifest.xml
grep -o 'android:versionCode="[0-9]*"' dec/AndroidManifest.xml
grep -n "versionCode\|versionName" dec/apktool.yml

rm -rf cls dex mini
mkdir -p cls dex
javac -encoding UTF-8 --release 8 -nowarn -classpath "$AJ" -d cls "$SRC"/src/org/stronghold/port/*.java \
  2> /tmp/build/javac.log || { cat /tmp/build/javac.log; exit 1; }
grep -v "^Note:" /tmp/build/javac.log || true
# compile-time stubs of classes that ship in the APK: never package them
rm -f cls/org/stronghold/port/Theme.class cls/org/stronghold/port/GameFiles.class cls/org/stronghold/port/PersianPack.class
echo "classes: $(ls cls/org/stronghold/port | tr '\n' ' ')"
"$BT/d8" --min-api 28 --lib "$AJ" --output dex cls/org/stronghold/port/*.class
(cd dex && rm -f wrap.apk && zip -q wrap.apk classes.dex)
java -jar /tmp/tools/apktool_3.0.3.jar d -f -o mini dex/wrap.apk >/dev/null 2>&1
rm -f dec/smali/org/stronghold/port/LauncherExtras*.smali dec/smali/org/stronghold/port/Dubbing*.smali \
      dec/smali/org/stronghold/port/SpeechGuard*.smali dec/smali/org/stronghold/port/FullMap*.smali \
      dec/smali/org/stronghold/port/MapMode*.smali dec/smali/org/stronghold/port/Wav*.smali
cp mini/smali/org/stronghold/port/*.smali dec/smali/org/stronghold/port/
echo "smali classes installed: $(ls mini/smali/org/stronghold/port | wc -l)"

java -jar /tmp/tools/apktool_3.0.3.jar b dec -o unsigned.apk 2>&1 | tail -3
"$BT/zipalign" -f -P 16 4 unsigned.apk aligned.apk
"$BT/apksigner" sign --ks /path/to/keystore.jks --ks-key-alias stronghold --ks-pass pass:YOUR_PASSWORD --key-pass pass:YOUR_PASSWORD \
  --min-sdk-version 21 --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --out "$OUT" aligned.apk
rm -f "$OUT.idsig"
echo "--- verify"
"$BT/apksigner" verify --verbose --min-sdk-version 21 "$OUT" | head -12
"$BT/zipalign" -c -P 16 4 "$OUT" && echo "zipalign 16KB: PASS"
ls -l "$OUT"
sha256sum "$OUT"
md5sum "$OUT"
