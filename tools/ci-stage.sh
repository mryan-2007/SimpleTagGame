#!/usr/bin/env bash
set -euo pipefail
tools=$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | grep -E '/[0-9]+\.[0-9]+\.[0-9]+$' | sort -V | tail -1)
src=(app/build/outputs/apk/"$ST_KIND"/*.apk)
[[ ${#src[@]} == 1 && -s "${src[0]}" ]] || { echo "Expected one universal APK"; exit 1; }
mkdir -p delivery
out="delivery/SimpleTag-v$ST_VERSION.apk"
if [[ "$ST_KIND" == release ]]; then
  # Throwaway signing identity for emulator testing. Final signing runs on the phone.
  keytool -genkeypair -alias smoke -keystore "$RUNNER_TEMP/smoke.p12" -storetype PKCS12 \
    -keyalg RSA -keysize 2048 -storepass ephemeral -validity 3 -dname CN=Smoke
  "$tools/apksigner" sign --ks "$RUNNER_TEMP/smoke.p12" --ks-pass pass:ephemeral \
    --v4-signing-enabled false --out "$out" "${src[0]}"
else
  cp "${src[0]}" "$out"
fi
"$tools/apksigner" verify --verbose "$out"
"$tools/aapt" dump badging "$out" > "$RUNNER_TEMP/info"
id=app.simpletag.game
if [[ "$ST_KIND" == debug ]]; then id+=.dev; fi
grep -F "package: name='$id' versionCode='$ST_CODE' versionName='$ST_VERSION'" "$RUNNER_TEMP/info"
grep -F "sdkVersion:'29'" "$RUNNER_TEMP/info"
unzip -Z1 "$out" > "$RUNNER_TEMP/entries"
for abi in arm64-v8a armeabi-v7a x86_64; do
  grep -Fx "lib/$abi/libsimpletag.so" "$RUNNER_TEMP/entries"
  for lib in opencv_java4 c++_shared; do
    [[ $(grep -Fxc "lib/$abi/lib$lib.so" "$RUNNER_TEMP/entries") == 1 ]]
  done
done
cd delivery
printf '%s\n' "$GITHUB_SHA" > commit.txt
sha256sum *.apk > SHA256SUMS
