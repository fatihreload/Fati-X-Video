#!/usr/bin/env bash
# Membuild Fati-X-Vid.apk. Dipakai oleh GitHub Actions, bisa juga dijalankan di Ubuntu:
#   sudo apt-get install -y aapt apksigner zipalign dalvik-exchange android-sdk-platform-23 default-jdk-headless
#   bash build.sh
set -euo pipefail
cd "$(dirname "$0")"

VERSION_CODE="${VERSION_CODE:-1}"
VERSION_NAME="${VERSION_NAME:-1.0.$VERSION_CODE}"
ANDROID_JAR="${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}"
OUT=build
APK="$OUT/Fati-X-Vid.apk"

for t in aapt javac dalvik-exchange zipalign apksigner; do
  command -v "$t" >/dev/null || { echo "Alat '$t' belum terpasang. Lihat petunjuk di awal build.sh"; exit 1; }
done
[ -f "$ANDROID_JAR" ] || { echo "android.jar tidak ditemukan di $ANDROID_JAR"; exit 1; }

rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes"

echo "==> Resource"
aapt package -f -m -J "$OUT/gen" -M android/AndroidManifest.xml -S android/res -I "$ANDROID_JAR"

echo "==> Kompilasi Java"
javac -nowarn -encoding utf-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -d "$OUT/classes" $(find android/java "$OUT/gen" -name '*.java')

echo "==> Dex"
dalvik-exchange --dex --min-sdk-version=24 --output="$OUT/classes.dex" "$OUT/classes"

echo "==> Paket APK"
aapt package -f -0 arsc -M android/AndroidManifest.xml -S android/res -A web -I "$ANDROID_JAR" \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" -F "$OUT/unsigned.apk"
(cd "$OUT" && aapt add unsigned.apk classes.dex >/dev/null)

echo "==> Align dan tanda tangan"
zipalign -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
apksigner sign --ks keystore/fatix.keystore --ks-pass pass:fatixvid --ks-key-alias fatix \
  --key-pass pass:fatixvid --out "$APK" "$OUT/aligned.apk"
apksigner verify "$APK"

echo "Selesai: $APK (versi $VERSION_NAME)"
