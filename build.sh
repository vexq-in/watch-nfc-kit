#!/bin/bash
# Builds build/watch-nfc.apk. "./build.sh install" also installs and opens it on the connected watch.
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"
BT="$SDK/build-tools/34.0.0"; JAR="$SDK/platforms/android-34/android.jar"
export JAVA_HOME="$(/usr/libexec/java_home -v 17)"; JAVAC="$JAVA_HOME/bin/javac"
rm -rf build; mkdir -p build/classes build/dex build/test build/gen
MANIFEST=AndroidManifest.xml; EXTRA=""; DEBUG=""
# "./build.sh preview" adds a screen that plays every animation without a tag. Never the one to keep.
if [ "${1:-}" = preview ]; then
  EXTRA=preview; DEBUG=--debug-mode; MANIFEST=build/AndroidManifest.xml
  sed 's|</application>|<activity android:name=".PreviewActivity" android:exported="true" /><activity android:name=".PreviewSpotActivity" android:exported="true" /><activity android:name=".PreviewFaceActivity" android:exported="true" /><activity android:name=".PreviewWidgetActivity" android:exported="true" /></application>|; s|android:exported="false"|android:exported="true"|' AndroidManifest.xml > "$MANIFEST"
fi
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$JAR" --manifest "$MANIFEST" --java build/gen $DEBUG \
  --min-sdk-version 30 --target-sdk-version 34 --version-code 3 --version-name 2.1 \
  -o build/base.apk build/res.zip
"$JAVAC" --release 11 -Xlint:-options -classpath "$JAR" -d build/classes $(find src build/gen $EXTRA -name '*.java')
"$JAVAC" -d build/test src/in/vexq/nfckit/Type4Tag.java src/in/vexq/nfckit/Tlv.java src/in/vexq/nfckit/AreaWriter.java \
  src/in/vexq/nfckit/Payloads.java src/in/vexq/nfckit/QrCode.java test/Type4TagTest.java test/ExtrasTest.java
"$JAVA_HOME/bin/java" -cp build/test in.vexq.nfckit.Type4TagTest
"$JAVA_HOME/bin/java" -Djava.awt.headless=true -cp build/test in.vexq.nfckit.ExtrasTest
"$BT/d8" --lib "$JAR" --min-api 30 --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -q ../base.apk classes.dex)
"$BT/zipalign" -f 4 build/base.apk build/aligned.apk
# This computer's own Android debug key: fine for installing by hand, not for the Play Store.
KEY="$HOME/.android/debug.keystore"
if [ ! -f "$KEY" ]; then
  mkdir -p "$HOME/.android"
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KEY" -storepass android -keypass android -alias androiddebugkey \
    -dname "CN=Android Debug,O=Android,C=US" -keyalg RSA -keysize 2048 -validity 10000
fi
"$BT/apksigner" sign --ks "$KEY" --ks-pass pass:android \
  --out build/watch-nfc.apk build/aligned.apk
"$BT/apksigner" verify build/watch-nfc.apk
ls -lh build/watch-nfc.apk | awk '{print "Built " $NF ", " $5}'
if [ "${1:-}" = install ]; then
  W=""
  for d in $(adb devices | awk '$2=="device"{print $1}'); do
    if adb -s "$d" shell getprop ro.build.characteristics </dev/null | grep -q watch; then W="$d"; break; fi
  done
  [ -n "$W" ] || { echo "No watch connected. Turn on Wireless debugging on the watch."; exit 1; }
  adb -s "$W" install -r build/watch-nfc.apk
  adb -s "$W" shell am start -W -n in.vexq.nfckit/.HomeActivity
fi
