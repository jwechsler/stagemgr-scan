#!/usr/bin/env bash
# Build the signed release app that an operator installs by tapping the file on the phone.
# Usage: scripts/build-release.sh
# Output: dist/stagemgr-scan-<version>.apk
set -euo pipefail

readonly DEFAULT_JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
readonly DEFAULT_SDK="${HOME}/Library/Android/sdk"
readonly DEFAULT_KEYSTORE_PROPERTIES="${HOME}/.config/stagemgr-scan/keystore.properties"
readonly BUILT_APK="app/build/outputs/apk/release/app-release.apk"

# Gradle needs a JDK; Android Studio ships one.
export JAVA_HOME="${JAVA_HOME:-$DEFAULT_JAVA_HOME}"
sdk="${ANDROID_HOME:-$DEFAULT_SDK}"
keystore_properties="${STAGEMGR_SCAN_KEYSTORE_PROPERTIES:-$DEFAULT_KEYSTORE_PROPERTIES}"

project_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$project_root"

if [[ ! -f "$keystore_properties" ]]; then
  echo "No signing key settings at ${keystore_properties}." >&2
  echo "Restore keystore.properties and release.jks from your backup; see CLAUDE.md." >&2
  exit 1
fi

# apksigner ships with the SDK build tools; take the newest installed version.
apksigner="$(find "$sdk/build-tools" -name apksigner -type f | sort -V | tail -1)"
if [[ -z "$apksigner" ]]; then
  echo "apksigner not found under ${sdk}/build-tools." >&2
  exit 1
fi

./gradlew :app:testDebugUnitTest :app:assembleRelease

if [[ ! -f "$BUILT_APK" ]]; then
  echo "The build did not produce ${BUILT_APK} (an unsigned build has another name)." >&2
  exit 1
fi

# Fails unless the file carries a valid signature.
"$apksigner" verify --print-certs "$BUILT_APK" | grep 'SHA-256'

version="$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)"
mkdir -p dist
release_apk="dist/stagemgr-scan-${version}.apk"
cp "$BUILT_APK" "$release_apk"
echo "Release app: ${project_root}/${release_apk}"
