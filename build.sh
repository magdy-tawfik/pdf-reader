#!/bin/bash
set -e
export PATH=/tmp/jdk/jdk-17.0.21.1+2/bin:$PATH
BT=/tmp/android-sdk/btmp/android-14
AJ=/tmp/android-sdk/android-34/android.jar
SRC=/tmp/pdfreader
OUT=/tmp/build
rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

"$BT/aapt2" compile --dir "$SRC/res" -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/base.apk" -I "$AJ" \
  --manifest "$SRC/AndroidManifest.xml" -A "$SRC/assets" \
  -R "$OUT/res.zip" --java "$OUT/gen" --auto-add-overlay \
  --min-sdk-version 21 --target-sdk-version 34 \
  --version-code 5 --version-name 1.4

javac -encoding UTF-8 -source 1.8 -target 1.8 -bootclasspath "$AJ" -classpath "$AJ" \
  -d "$OUT/classes" $(find "$SRC/java" "$OUT/gen" -name '*.java') 2>&1 | grep -v 'bootstrap class path' || true

"$BT/d8" --min-api 21 --lib "$AJ" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')

cp "$OUT/base.apk" "$OUT/app.apk"
(cd "$OUT/dex" && zip -q -j "$OUT/app.apk" classes.dex)
"$BT/zipalign" -f 4 "$OUT/app.apk" "$OUT/app-aligned.apk"

mkdir -p /tmp/keys
if [ ! -f /tmp/keys/pdfreader.jks ]; then
  PASS=$(head -c 18 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 20)
  echo "$PASS" > /tmp/keys/keystore.txt
  keytool -genkeypair -keystore /tmp/keys/pdfreader.jks -alias pdfreader \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$PASS" -keypass "$PASS" \
    -dname "CN=Magdy Tawfik, OU=Personal, O=Personal, L=Qalyub, C=EG" >/dev/null 2>&1
fi
PASS=$(cat /tmp/keys/keystore.txt)
mkdir -p /downloads
"$BT/apksigner" sign --ks /tmp/keys/pdfreader.jks --ks-pass "pass:$PASS" --key-pass "pass:$PASS" \
  --min-sdk-version 21 --out /downloads/qari-pdf-1.4.apk "$OUT/app-aligned.apk"
"$BT/apksigner" verify --print-certs /downloads/qari-pdf-1.4.apk | head -5
"$BT/aapt2" dump badging /downloads/qari-pdf-1.4.apk | head -8
ls -lh /downloads/qari-pdf-1.4.apk
