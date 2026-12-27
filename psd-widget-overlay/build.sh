#!/bin/bash
# Собирает RRO-overlay для oneOS_Launcher3 и Magisk-модуль build/MonjaroPsdWidgetsOverlay-<version>.zip
# (версия — из magisk/module.prop). Необязательный аргумент — куда ещё скопировать zip.
set -euo pipefail
COPY_TO="${1:-}"
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
BT="$SDK/build-tools/$(/bin/ls "$SDK/build-tools" | sort -V | tail -1)"
ANDROID_JAR="$SDK/platforms/$(/bin/ls "$SDK/platforms" | sort -V | tail -1)/android.jar"
# keytool/apksigner нужна Java: по умолчанию берём JBR из Android Studio.
export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"
export PATH="$JAVA_HOME/bin:$PATH"
NAME=MonjaroPsdWidgetsOverlay
VERSION=$(grep '^version=' magisk/module.prop | cut -d= -f2)
OUT=build
APK_DIR=magisk/system/product/overlay/$NAME

rm -rf "$OUT" "magisk/system"
mkdir -p "$OUT" "$APK_DIR"

"$BT/aapt2" compile --dir overlay/res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" \
    --manifest overlay/AndroidManifest.xml \
    -I "$ANDROID_JAR" \
    --min-sdk-version 30 --target-sdk-version 30 \
    -0 arsc \
    "$OUT/res.zip"
"$BT/zipalign" -p -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

# Подпись overlay не проверяется лаунчером (у него нет <overlayable>), поэтому одноразовый ключ.
KS="$OUT/overlay.keystore"
keytool -genkeypair -keystore "$KS" -alias overlay -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android -dname "CN=$NAME" -noprompt >/dev/null
"$BT/apksigner" sign --v4-signing-enabled false --ks "$KS" --ks-pass pass:android --out "$APK_DIR/$NAME.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify "$APK_DIR/$NAME.apk"

(cd magisk && zip -qr "../$OUT/$NAME-$VERSION.zip" META-INF module.prop system)
echo "Magisk-модуль: $(pwd)/$OUT/$NAME-$VERSION.zip"
if [[ -n "$COPY_TO" ]]; then mkdir -p "$(dirname "$COPY_TO")" && cp "$OUT/$NAME-$VERSION.zip" "$COPY_TO"; fi
