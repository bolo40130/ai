#!/usr/bin/env bash
set -euo pipefail

apk="${1:?Usage: verify-apk-metadata.sh <apk-path> <standard|native>}"
variant="${2:?Usage: verify-apk-metadata.sh <apk-path> <standard|native>}"
gradle_file="app/build.gradle.kts"
aapt="$ANDROID_HOME/build-tools/35.0.0/aapt"

test -s "$apk"
test -f "$gradle_file"
test -x "$aapt"

extract_quoted() {
  sed -nE "s/^[[:space:]]*$1 = \"([^\"]+)\".*/\\1/p" "$gradle_file" | head -n 1
}
extract_number() {
  sed -nE "s/^[[:space:]]*$1 = ([0-9]+).*/\\1/p" "$gradle_file" | head -n 1
}

application_id="$(extract_quoted applicationId)"
version_name="$(extract_quoted versionName)"
version_code="$(extract_number versionCode)"
min_sdk="$(extract_number minSdk)"
target_sdk="$(extract_number targetSdk)"

for value in "$application_id" "$version_name" "$version_code" "$min_sdk" "$target_sdk"; do
  test -n "$value"
done

badging="$("$aapt" dump badging "$apk")"
grep -Fq "package: name='$application_id' versionCode='$version_code' versionName='$version_name'" <<< "$badging"
grep -Fq "sdkVersion:'$min_sdk'" <<< "$badging"
grep -Fq "targetSdkVersion:'$target_sdk'" <<< "$badging"

permissions="$("$aapt" dump permissions "$apk")"
grep -Fq "uses-permission: name='android.permission.RECORD_AUDIO'" <<< "$permissions"
grep -Fq "uses-permission: name='android.permission.INTERNET'" <<< "$permissions"
if grep -Eiq "android.permission.(READ_EXTERNAL_STORAGE|WRITE_EXTERNAL_STORAGE|MANAGE_EXTERNAL_STORAGE|READ_MEDIA_AUDIO)" <<< "$permissions"; then
  echo "APK requests broad storage access; use the system document picker instead." >&2
  exit 1
fi

entries="$(unzip -Z1 "$apk")"
# ML Kit's bundled OCR pipeline owns these runtime assets. They are required
# by the on-device OCR feature and are not user-downloadable app model packs.
# Keep the exception narrowly scoped; all other model formats/locations remain blocked.
unexpected_models="$(grep -Ei '\\.(litertlm|gguf|onnx|tflite|task)$' <<< "$entries" | grep -Ev '^assets/mlkit-google-ocr-models/' || true)"
if [[ -n "$unexpected_models" ]]; then
  echo "Unexpected model-weight file bundled in APK:" >&2
  printf '%s\\n' "$unexpected_models" >&2
  exit 1
fi

native_library="lib/arm64-v8a/libpersonal_ai_voice.so"
if [[ "$variant" == "native" ]]; then
  grep -Fxq "$native_library" <<< "$entries"
elif [[ "$variant" == "standard" ]]; then
  if grep -Fxq "$native_library" <<< "$entries"; then
    echo "Standard APK unexpectedly contains the optional ZONOS3 JNI library." >&2
    exit 1
  fi
else
  echo "Unknown APK variant: $variant" >&2
  exit 2
fi

echo "Verified APK metadata: package=$application_id version=$version_name ($version_code), minSdk=$min_sdk targetSdk=$target_sdk, variant=$variant"
