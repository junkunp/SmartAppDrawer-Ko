#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_SDK_ROOT:-/opt/android-sdk}"
BT="$SDK/build-tools/35.0.0"
PLATFORM="$SDK/platforms/android-35/android.jar"
BUILD="$ROOT/build"
VERSION_NAME="${APP_VERSION_NAME:-2.6.8-ko.5}"
OUT_APK="$ROOT/dist/SmartAppDrawer-KO-v${VERSION_NAME}.apk"
KEYSTORE="${APP_KS_PATH:-$ROOT/keystore/appdrawer-release.jks}"
KS_ALIAS="${APP_KS_ALIAS:-smartappdrawer}"
KS_PASS="${APP_KS_PASS:-}"

if [ -z "$KS_PASS" ]; then
  echo "ERROR: APP_KS_PASS 환경변수에 서명 비밀번호를 먼저 설정하세요. 예:"
  echo "  export APP_KS_PASS=\"your-keystore-password\""
  echo "  ./build.sh"
  exit 1
fi

rm -rf "$BUILD"
mkdir -p "$BUILD/res_flat" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$ROOT/dist" "$(dirname "$KEYSTORE")"

echo "[1/6] Compiling resources with aapt2..."
"$BT/aapt2" compile --dir "$ROOT/res" -o "$BUILD/res_flat.zip"

echo "[2/6] Linking APK skeleton and generating R.java..."
"$BT/aapt2" link \
  -I "$PLATFORM" \
  --manifest "$ROOT/AndroidManifest.xml" \
  -A "$ROOT/assets" \
  -o "$BUILD/unsigned.apk" \
  --java "$BUILD/gen" \
  --auto-add-overlay \
  "$BUILD/res_flat.zip"

echo "[3/6] Compiling Java sources (release 11)..."
find "$ROOT/src" "$BUILD/gen" -name "*.java" > "$BUILD/sources.list"
javac --release 11 \
  -Xlint:deprecation \
  -cp "$PLATFORM" \
  -d "$BUILD/classes" \
  @"$BUILD/sources.list"

echo "[4/6] Dexing bytecode with d8..."
find "$BUILD/classes" -name "*.class" > "$BUILD/classes.list"
"$BT/d8" \
  --release \
  --min-api 26 \
  --lib "$PLATFORM" \
  --output "$BUILD/dex" \
  $(cat "$BUILD/classes.list")

echo "[5/6] Packaging and zipaligning APK..."
cp "$BUILD/unsigned.apk" "$BUILD/with_dex.apk"
(cd "$BUILD/dex" && zip -q -u "$BUILD/with_dex.apk" classes.dex)
"$BT/zipalign" -f -p 4 "$BUILD/with_dex.apk" "$BUILD/aligned.apk"

echo "[6/6] Signing and verifying APK..."
if [ ! -f "$KEYSTORE" ]; then
  echo "Keystore not found; generating new release keystore at $KEYSTORE ..."
  keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -storepass "$KS_PASS" \
    -keypass "$KS_PASS" \
    -alias "$KS_ALIAS" \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=SmartAppDrawer-KO Release, OU=App, O=SmartAppDrawer-KO, C=KR" >/dev/null 2>&1
fi

"$BT/apksigner" sign \
  --ks "$KEYSTORE" \
  --ks-pass "env:APP_KS_PASS" \
  --key-pass "env:APP_KS_PASS" \
  --ks-key-alias "$KS_ALIAS" \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$OUT_APK" \
  "$BUILD/aligned.apk"

"$BT/apksigner" verify --verbose "$OUT_APK" | head -n 10
ls -lh "$OUT_APK"
