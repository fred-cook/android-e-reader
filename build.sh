#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
gradle=$(command -v gradle || echo "$HOME/gradle-8.11.1/bin/gradle")
"$gradle" --console=plain --continue assembleDebug testDebugUnitTest 2>&1 | tee build.log
