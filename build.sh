#!/bin/bash
# Builds VpnIconGreen.apk. Needs JDK 17+, zip, curl and ANDROID_HOME with build-tools and a platform.
# Signs with $KEYSTORE (password $KEYPASS), which is made if it does not exist. Keep that file:
# Android only installs an update over an app that was signed with the same key.
set -euo pipefail
cd "$(dirname "$0")"
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
platform=$(ls -d "$ANDROID_HOME"/platforms/* | sort -V | tail -1)/android.jar
KEYSTORE=${KEYSTORE:-$PWD/release.keystore}
KEYPASS=${KEYPASS:-vpnicongreen}
src=app/src/main

mkdir -p build
api=build/xposed-api-82.jar
[ -f $api ] || curl -fsSL -o $api https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar
rm -rf build/out && mkdir -p build/out/classes

"$tools/aapt2" compile -o build/out/res.zip --dir $src/res
"$tools/aapt2" link -o build/out/base.apk -I "$platform" --manifest $src/AndroidManifest.xml -A $src/assets --java build/out/gen build/out/res.zip
javac -nowarn -Xlint:-options -source 8 -target 8 -encoding UTF-8 -classpath "$platform:$api" \
  -d build/out/classes $(find $src/java build/out/gen -name '*.java')
# The Xposed API is only a library here. In the APK it would clash with the one of LSPosed.
"$tools/d8" --release --min-api 26 --lib "$platform" --classpath $api --output build/out $(find build/out/classes -name '*.class')
(cd build/out && zip -q base.apk classes.dex)
"$tools/zipalign" -f -p 4 build/out/base.apk build/out/aligned.apk
[ -f "$KEYSTORE" ] || keytool -genkeypair -keystore "$KEYSTORE" -alias key -storepass "$KEYPASS" -keypass "$KEYPASS" \
  -dname CN=VpnIconGreen -keyalg RSA -keysize 2048 -validity 10000
"$tools/apksigner" sign --ks "$KEYSTORE" --ks-pass "pass:$KEYPASS" --out build/VpnIconGreen.apk build/out/aligned.apk
echo "build/VpnIconGreen.apk"
