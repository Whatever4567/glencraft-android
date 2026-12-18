#!/usr/bin/env bash
# Build Glencraft-Full.apk (full Glencraft inside an offline WebView app).
# Needs: JDK (javac --release 8), Android SDK build-tools 34.0.0 + platforms/android-34.
# 1) Put the runtime files of Whatever4567/glencraft main into full/assets/www/
#    (index.html, game.html, version.json, site.webmanifest, sw.js, assets/, bg/, sky/, sfx/, world/, music/ without music/album and music/main).
# 2) Signing key: keep the SAME keystore for every later build (keystore/glencraft-full.keystore, alias glencraft),
#    otherwise Android refuses to update the installed app.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")" && pwd)
SDK=${SDK:-/tmp/gta-apk-tools/android-sdk}
BT=$SDK/build-tools/34.0.0
AJ=$SDK/platforms/android-34/android.jar
KS=${KS:-$ROOT/../keystore/glencraft-full.keystore}
OUT=${OUT:-$ROOT/Glencraft-Full.apk}
B=$ROOT/build
rm -rf "$B"; mkdir -p "$B"/{flats,gen,classes,dex,apk}
"$BT/aapt2" compile -o "$B/flats/" --dir "$ROOT/res"
"$BT/aapt2" link -o "$B/apk/base.apk" -I "$AJ" --manifest "$ROOT/AndroidManifest.xml" --java "$B/gen" \
  -A "$ROOT/assets" -0 mp3 -0 ogg -0 mp4 -0 wav -0 bin -0 glb -0 webp -0 jpg -0 png --auto-add-overlay "$B"/flats/*.flat
javac --release 8 -nowarn -g -cp "$AJ" -d "$B/classes" $(find "$B/gen" -name '*.java') $(find "$ROOT/src" -name '*.java')
"$BT/d8" --min-api 21 --lib "$AJ" --output "$B/dex" $(find "$B/classes" -name '*.class')
cp "$B/apk/base.apk" "$B/apk/unsigned.apk"
python3 - "$B" <<'PY'
import sys, zipfile
b = sys.argv[1]
with zipfile.ZipFile(b + '/apk/unsigned.apk', 'a') as z:
    z.write(b + '/dex/classes.dex', 'classes.dex', compress_type=zipfile.ZIP_DEFLATED)
PY
"$BT/zipalign" -f 4 "$B/apk/unsigned.apk" "$B/apk/aligned.apk"
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:glencraft --key-pass pass:glencraft --ks-key-alias glencraft \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --out "$OUT" "$B/apk/aligned.apk"
"$BT/apksigner" verify -v "$OUT"
"$BT/zipalign" -c 4 "$OUT" && echo zipalign OK
"$BT/aapt2" dump badging "$OUT" | head -5
