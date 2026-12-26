#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
tools="$ANDROID_HOME/build-tools/35.0.0"
key="$HOME/.leaf/reader.jks"
if [[ ! -f "$key" ]]; then
    echo "No release key found. For an update, restore the original key instead."
    read -r -p "Create a new private signing key for your first release? [y/N] " answer
    [[ "$answer" == y || "$answer" == Y ]] || exit 1
    mkdir -p -m 700 "$HOME/.leaf"
    keytool -genkeypair -keystore "$key" -alias leaf -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Leaf"
    echo "Back up $key and keep its password safe for future updates."
fi
gradle=$(command -v gradle || echo "$HOME/gradle-8.11.1/bin/gradle")
"$gradle" testDebugUnitTest lintDebug assembleRelease
apk=app/build/outputs/apk/release/app-release-unsigned.apk
"$tools/zipalign" -f -P 16 4 "$apk" app/build/aligned.apk
"$tools/apksigner" sign --ks "$key" --ks-key-alias leaf --out app/build/signed.apk app/build/aligned.apk
"$tools/apksigner" verify --verbose app/build/signed.apk
version=$(awk -F'"' '/^[[:space:]]*versionName = / {print $2}' app/build.gradle.kts)
output="site/leaf-$version.apk"
grep -Fq "href=\"leaf-$version.apk\"" site/index.html || {
    echo "Update the download link in site/index.html to leaf-$version.apk" >&2
    exit 1
}
cp app/build/signed.apk "$output"
du -h "$output"
