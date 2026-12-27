#!/usr/bin/env bash
set -euo pipefail
TOOLS="$ANDROID_SDK_ROOT/build-tools/${BUILD_TOOLS_VERSION:-35.0.1}"
PLATFORM="$ANDROID_SDK_ROOT/platforms/android-${ANDROID_PLATFORM:-36}/android.jar"
rm -rf build/test-classes build/test-dex build/test-r
mkdir -p build/test-classes build/test-dex build/test-r
"$TOOLS/aapt2" compile --dir android/tests/res -o build/test-res.zip
"$TOOLS/aapt2" link -I "$PLATFORM" --manifest android/tests/AndroidManifest.xml --java build/test-r -o build/tests-unsigned.apk build/test-res.zip
mapfile -t sources < <(find android/tests/dev build/test-r -name '*.java' -print)
javac -source 8 -target 8 -Xlint:-options -bootclasspath "$TOOLS/core-lambda-stubs.jar:$PLATFORM" -d build/test-classes "${sources[@]}"
mapfile -t classes < <(find build/test-classes -name '*.class' -print)
"$TOOLS/d8" --min-api 30 --lib "$PLATFORM" --output build/test-dex "${classes[@]}"
(cd build/test-dex && zip -q ../tests-unsigned.apk classes.dex)
"$TOOLS/zipalign" -f 4 build/tests-unsigned.apk build/tests-aligned.apk
"$TOOLS/apksigner" sign --ks build/debug.keystore --ks-pass pass:android --out build/tests.apk build/tests-aligned.apk
