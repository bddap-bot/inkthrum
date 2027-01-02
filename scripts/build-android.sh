#!/usr/bin/env bash
set -euo pipefail
: "${ANDROID_SDK_ROOT:?Set ANDROID_SDK_ROOT to an installed Android SDK}"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to Android NDK 28 or later}"
BUILD_TOOLS_VERSION=${BUILD_TOOLS_VERSION:-35.0.1}
ANDROID_PLATFORM=${ANDROID_PLATFORM:-36}
TARGET_DIR=${CARGO_TARGET_DIR:-target}
ABIS=${ABIS:-'x86_64 arm64-v8a'}
TOOLS="$ANDROID_SDK_ROOT/build-tools/$BUILD_TOOLS_VERSION"
PLATFORM="$ANDROID_SDK_ROOT/platforms/android-$ANDROID_PLATFORM/android.jar"
NDK_BIN="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
python3 scripts/prepare-speech.py
rm -rf build/classes build/dex build/apk
mkdir -p build/classes build/dex build/apk/lib
for abi in $ABIS; do
  case "$abi" in
    x86_64) triple=x86_64-linux-android ;;
    arm64-v8a) triple=aarch64-linux-android ;;
    *) echo "Unsupported ABI: $abi" >&2; exit 1 ;;
  esac
  variable="CARGO_TARGET_$(printf '%s' "$triple" | tr '[:lower:]-' '[:upper:]_')_LINKER"
  env VOSK_LIB_DIR="$PWD/build/speech/jni/$abi" "$variable=$NDK_BIN/${triple}30-clang" cargo build --locked --release -p inkthrum-android --target "$triple"
  mkdir -p "build/apk/lib/$abi"
  cp "$TARGET_DIR/$triple/release/libinkthrum_android.so" "build/speech/jni/$abi/libvosk.so" "build/apk/lib/$abi/"
done
mkdir -p build/app-r
version=()
case "${GITHUB_REF_NAME:-}" in v[0-9]*) version=(--replace-version --version-name "${GITHUB_REF_NAME#v}") ;; esac
"$TOOLS/aapt2" compile --dir android/res -o build/res.zip
"$TOOLS/aapt2" link --java build/app-r -I "$PLATFORM" --manifest android/AndroidManifest.xml "${version[@]}" -o build/unsigned.apk build/res.zip
javac -source 8 -target 8 -Xlint:-options -bootclasspath "$TOOLS/core-lambda-stubs.jar:$PLATFORM" -d build/classes build/app-r/dev/inkthrum/R.java android/src/dev/inkthrum/*.java
mapfile -t classes < <(find build/classes -name '*.class' -print)
"$TOOLS/d8" --min-api 30 --lib "$PLATFORM" --output build/dex "${classes[@]}"
mkdir -p build/apk/assets
cp -a build/speech/vosk-model-small-en-us-0.15 build/apk/assets/speech
cp build/dex/classes.dex build/apk/
(cd build/apk && zip -q -r ../unsigned.apk classes.dex lib assets)
"$TOOLS/zipalign" -f -P 16 4 build/unsigned.apk build/aligned.apk
if [[ ${RELEASE_SIGNING:-0} == 1 ]]; then
  : "${SIGNING_KEYSTORE:?Missing signing key file}"
  : "${SIGNING_STORE_PASSWORD:?Missing store password}"
  : "${SIGNING_KEY_ALIAS:?Missing signing alias}"
  : "${SIGNING_KEY_PASSWORD:?Missing key password}"
  "$TOOLS/apksigner" sign --ks "$SIGNING_KEYSTORE" --ks-key-alias "$SIGNING_KEY_ALIAS" --ks-pass env:SIGNING_STORE_PASSWORD --key-pass env:SIGNING_KEY_PASSWORD --out build/inkthrum.apk build/aligned.apk
else
  if [[ ! -f build/debug.keystore ]]; then
    keytool -genkeypair -keystore build/debug.keystore -storepass android -keypass android -alias androiddebugkey -dname 'CN=Android Debug' -keyalg RSA -keysize 2048 -validity 3650 >/dev/null 2>&1
  fi
  "$TOOLS/apksigner" sign --ks build/debug.keystore --ks-pass pass:android --out build/inkthrum.apk build/aligned.apk
fi
"$TOOLS/apksigner" verify build/inkthrum.apk
