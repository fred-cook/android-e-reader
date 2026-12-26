#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if ! command -v javac >/dev/null || ! command -v curl >/dev/null || ! command -v unzip >/dev/null; then
    sudo apt-get update
    sudo apt-get install -y openjdk-17-jdk-headless unzip curl
fi
export ANDROID_HOME="$HOME/Android/Sdk"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
fetch() { curl -fL --retry 2 "$1" -o "$work/$2"; }
if [[ ! -x "$HOME/gradle-8.11.1/bin/gradle" ]]; then
    url=https://services.gradle.org/distributions/gradle-8.11.1-bin.zip
    fetch "$url" gradle.zip
    fetch "$url.sha256" checksum
    echo "$(cat "$work/checksum")  $work/gradle.zip" | sha256sum -c -
    unzip -q "$work/gradle.zip" -d "$HOME"
fi
manager="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
if [[ ! -x "$manager" ]]; then
    mkdir -p "$ANDROID_HOME/cmdline-tools"
    fetch https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip sdk.zip
    unzip -q "$work/sdk.zip" -d "$work"
    mv "$work/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
fi
"$manager" "platform-tools" "platforms;android-35" "build-tools;35.0.0"
bash build.sh
