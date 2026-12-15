#!/bin/sh
# Fleet build for QR Reader v1.0.
# Pure framework + ZXing core jar, plain build tools.
# Pipeline: aapt2 -> javac -> d8 -> zipalign -> apksigner.
# minSdk 29 / targetSdk 34, signed with the fleet debug key.
set -e
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/android-sdk}}
BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)
JAR=$(ls -d "$SDK"/platforms/android-* | sort -V | tail -1)/android.jar
[ -d "$HOME/workspace/tooling/jdk-17.0.20.1+1/bin" ] && export PATH="$HOME/workspace/tooling/jdk-17.0.20.1+1/bin:$PATH"
export LANG=C.UTF-8
export _JAVA_OPTIONS=-Xmx1400m
KS="${KEYSTORE_FILE:-debug.keystore}"
PASS="${KEYSTORE_PASS:-android}"
KPASS="${KEY_PASS:-$PASS}"
ALIAS="${KEY_ALIAS:-androiddebugkey}"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass "$PASS" -keypass "$KPASS" \
    -alias "$ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
rm -rf build gen
mkdir -p build/classes build/dex gen
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml \
  --min-sdk-version 29 --target-sdk-version 34 \
  --version-code 6 --version-name 1.3.2 --java gen build/res.zip
javac -encoding UTF-8 -source 8 -target 8 -classpath "$JAR:libs/zxing-core.jar" -d build/classes \
  $(find src gen -name '*.java')
"$BT/d8" --min-api 29 --output build/dex --lib "$JAR" \
  $(find build/classes -name '*.class') libs/zxing-core.jar
cp build/base.apk build/app.apk
(cd build/dex && zip -q ../app.apk *.dex)
"$BT/zipalign" -f 4 build/app.apk build/aligned.apk
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:$PASS" \
  --ks-key-alias "$ALIAS" --key-pass "pass:$KPASS" \
  --out qrreader.apk build/aligned.apk
echo "Built qrreader.apk"
