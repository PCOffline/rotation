#!/usr/bin/env bash
# Builds Rotation.apk without Gradle.
# Needs: JDK 17+, Android build-tools (aapt2, dx or d8, zipalign, apksigner),
# an android-23+ android.jar (for resources/java.*) and a newer android.jar for APIs
# (here: Robolectric android-all 14 from Maven Central).
set -euo pipefail
cd "$(dirname "$0")"
BT=${BT:-/usr/lib/android-sdk/build-tools/29.0.3}
ANDROID_JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
API_JAR=${API_JAR:-/home/user/dl/aall/android-all.jar}
KS=${KS:-keystore/rotation.jks}
OUT=build
rm -rf "$OUT"; mkdir -p "$OUT/res" "$OUT/gen" "$OUT/classes"

"$BT/aapt2" compile --dir res -o "$OUT/res/res.zip"
"$BT/aapt2" link -o "$OUT/base.apk" -I "$ANDROID_JAR" --manifest AndroidManifest.xml \
  --min-sdk-version 26 --target-sdk-version 33 --version-code 9 --version-name 3.6 \
  --java "$OUT/gen" "$OUT/res/res.zip"

# android-all has no java.* classes; compile-only stubs for the few newer ones used (not packaged).
mkdir -p "$OUT/stubs"
javac -source 8 -target 8 -Xlint:-options -bootclasspath "$API_JAR:$ANDROID_JAR" -d "$OUT/stubs" \
  $(find stubs -name '*.java')
javac -source 8 -target 8 -Xlint:-options -encoding UTF-8 \
  -bootclasspath "$API_JAR:$ANDROID_JAR:$OUT/stubs" -d "$OUT/classes" \
  $(find "$OUT/gen" src -name '*.java')

"$BT/dx" --dex --min-sdk-version=26 --output="$OUT/classes.dex" "$OUT/classes"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT" && zip -q -j unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

# Signing: keystore and passwords stay out of git. Set them in keystore.properties
# (copy keystore.properties.example) or in ROTATION_STORE_PASS / ROTATION_KEY_PASS.
if [ -f keystore.properties ]; then
  STORE_PASS=$(sed -n 's/^storePassword=//p' keystore.properties)
  KEY_PASS=$(sed -n 's/^keyPassword=//p' keystore.properties)
  KS_FILE=$(sed -n 's/^storeFile=//p' keystore.properties)
  [ -n "$KS_FILE" ] && KS=$KS_FILE
fi
STORE_PASS=${ROTATION_STORE_PASS:-${STORE_PASS:-}}
KEY_PASS=${ROTATION_KEY_PASS:-${KEY_PASS:-$STORE_PASS}}
if [ ! -f "$KS" ] || [ -z "$STORE_PASS" ]; then
  echo "No keystore or password set. Unsigned APK: $OUT/aligned.apk" >&2
  echo "To sign, add keystore.properties (see keystore.properties.example)." >&2
  exit 1
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:$STORE_PASS" --key-pass "pass:$KEY_PASS" \
  --out Rotation.apk "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose Rotation.apk | head -5
echo "Built $(pwd)/Rotation.apk"
