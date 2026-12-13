#!/usr/bin/env bash
# Build the debug app, install it on the USB-connected phone, and launch it.
# Usage: scripts/build-install.sh
set -euo pipefail

readonly APP_ID="org.theaterwit.stagemgrscan"
readonly ACTIVITY=".MainActivity"
readonly DEFAULT_JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
readonly DEFAULT_SDK="${HOME}/Library/Android/sdk"

# Gradle needs a JDK; Android Studio ships one.
export JAVA_HOME="${JAVA_HOME:-$DEFAULT_JAVA_HOME}"
ADB="${ANDROID_HOME:-$DEFAULT_SDK}/platform-tools/adb"

project_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$project_root"

./gradlew :app:installDebug
# The phone's localhost:8080 reaches the Mac's development server over the USB cable.
"$ADB" reverse tcp:8080 tcp:8080
"$ADB" shell am start -n "${APP_ID}/${ACTIVITY}"
