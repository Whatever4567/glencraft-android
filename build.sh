#!/usr/bin/env bash
set -euo pipefail
ROOT=/tmp/glencraft-android
APP=$ROOT/app
BUILD=$ROOT/build
SDK=/tmp/gta-apk-tools/android-sdk
BT=$SDK/build-tools/34.0.0
ANDROID_JAR=$SDK/platforms/android-34/android.jar
AAPT2=$BT/aapt2
D8=$BT/d8
ZIPALIGN=$BT/zipalign
APKSIGNER=$BT/apksigner
KEYSTORE=/tmp/gta-apk-tools/keystore/debug.keystore

rm -rf "$BUILD"
mkdir -p "$BUILD/rescomp" "$BUILD/obj" "$BUILD/dex" "$BUILD/apk" "$BUILD/flats" "$BUILD/gen" "$BUILD/classes"

echo "[1] aapt2 compile"
$AAPT2 compile -o "$BUILD/flats/" --dir "$APP/res"

echo "[2] aapt2 link"
$AAPT2 link -o "$BUILD/apk/base.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$APP/AndroidManifest.xml" \
  --java "$BUILD/gen" \
  --auto-add-overlay \
  "$BUILD/flats"/*.flat

echo "[3] javac"
javac --release 11 -g:none -cp "$ANDROID_JAR" -d "$BUILD/classes" \
  $(find "$BUILD/gen" -name '*.java') \
  $(find "$APP/src" -name '*.java')

echo "[4] d8 dex"
$D8 --lib "$ANDROID_JAR" --output "$BUILD/dex" $(find "$BUILD/classes" -name '*.class')

echo "[5] inject classes.dex"
python3 - <<'PY'
import zipfile, shutil
base='/tmp/glencraft-android/build/apk/base.apk'
out='/tmp/glencraft-android/build/apk/unsigned.apk'
shutil.copy(base, out)
with zipfile.ZipFile(out, 'a', compression=zipfile.ZIP_DEFLATED) as z:
    z.write('/tmp/glencraft-android/build/dex/classes.dex', 'classes.dex')
print('dex injected')
PY

echo "[6] zipalign"
$ZIPALIGN -f 4 "$BUILD/apk/unsigned.apk" "$BUILD/apk/aligned.apk"

echo "[7] sign"
$APKSIGNER sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias androiddebugkey --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$ROOT/Glencraft-Android-v0.1.apk" "$BUILD/apk/aligned.apk"

echo "[8] verify"
$APKSIGNER verify --verbose "$ROOT/Glencraft-Android-v0.1.apk"
$ZIPALIGN -c -v 4 "$ROOT/Glencraft-Android-v0.1.apk" | tail -5
$AAPT2 dump badging "$ROOT/Glencraft-Android-v0.1.apk" | head -30
ls -lh "$ROOT/Glencraft-Android-v0.1.apk"
mkdir -p /workspace/glencraft-android-shots
cp -f "$ROOT/Glencraft-Android-v0.1.apk" /workspace/glencraft-android-shots/Glencraft-Android-v0.1.apk
ls -lh /workspace/glencraft-android-shots/Glencraft-Android-v0.1.apk
