#!/bin/bash
# Builds the debug and release APKs with the raw SDK tools (no Gradle).
set -e
cd "$(dirname "$0")"
export PATH=/workspace/jdk/bin:$PATH
SDK=/workspace/android-sdk
ANDROID_JAR=$SDK/platforms/android-13/android.jar
BT=$SDK/build-tools/android-13
MIN_SDK=23
TARGET_SDK=35
OUT=build/apk
rm -rf "$OUT" build/gen build/classes build/dex
mkdir -p "$OUT" build/gen build/classes build/dex

$BT/aapt2 compile --dir res -o "$OUT/res.zip"
$BT/aapt2 link -o "$OUT/app-unsigned.apk" \
  -A assets \
  -I "$ANDROID_JAR" \
  --manifest src/main/AndroidManifest.xml \
  --java build/gen \
  --min-sdk-version $MIN_SDK --target-sdk-version $TARGET_SDK \
  --version-code 24 --version-name 1.2.0 \
  "$OUT/res.zip"

javac -source 8 -target 8 -bootclasspath "$ANDROID_JAR:$BT/core-lambda-stubs.jar" -classpath "$ANDROID_JAR" \
  -d build/classes $(find src/main/java build/gen -name "*.java")

$BT/d8 --lib "$ANDROID_JAR" --min-api $MIN_SDK --output build/dex $(find build/classes -name '*.class')

python3 - "$OUT/app-unsigned.apk" <<'PY'
import shutil, sys, zipfile
apk = sys.argv[1]
shutil.copyfile(apk, apk + ".tmp")
with zipfile.ZipFile(apk + ".tmp", "a", zipfile.ZIP_DEFLATED) as z:
    z.write("build/dex/classes.dex", "classes.dex")
shutil.move(apk + ".tmp", apk)
PY

$BT/zipalign -f -p 4 "$OUT/app-unsigned.apk" "$OUT/app-aligned.apk"

if [ ! -f keystore/debug.keystore ]; then
  mkdir -p keystore
  keytool -genkeypair -v -keystore keystore/debug.keystore -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
$BT/apksigner sign --ks keystore/debug.keystore --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias androiddebugkey --v1-signing-enabled true --v2-signing-enabled true \
  --v3-signing-enabled true --out "$OUT/tvremote-debug.apk" "$OUT/app-aligned.apk"

# Release build: same code, signed with the project's own key.
if [ ! -f keystore/release.keystore ]; then
  mkdir -p keystore
  if [ ! -f keystore/release-password.txt ]; then
    python3 -c "import secrets; print(secrets.token_urlsafe(24))" > keystore/release-password.txt
  fi
  PASS=$(cat keystore/release-password.txt)
  keytool -genkeypair -keystore keystore/release.keystore -storepass "$PASS" -keypass "$PASS" \
    -alias tvremote -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Sherook TV Remote, O=Sherook, C=EG" >/dev/null 2>&1
fi
PASS=$(cat keystore/release-password.txt)
$BT/apksigner sign --ks keystore/release.keystore --ks-pass "pass:$PASS" --key-pass "pass:$PASS" \
  --ks-key-alias tvremote --v1-signing-enabled true --v2-signing-enabled true \
  --v3-signing-enabled true --out "$OUT/tvremote-release.apk" "$OUT/app-aligned.apk"

echo "--- debug ---"
$BT/apksigner verify -v "$OUT/tvremote-debug.apk" | grep -E "Verified using|Signer #1 certificate DN"
echo "--- release ---"
$BT/apksigner verify -v "$OUT/tvremote-release.apk" | grep -E "Verified using|Signer #1 certificate DN"
echo "--- manifest ---"
$BT/aapt2 dump badging "$OUT/tvremote-release.apk" | grep -E "package:|sdkVersion|targetSdkVersion"
ls -la "$OUT"
