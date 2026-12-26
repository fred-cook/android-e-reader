# Leaf

I built Leaf because I keep my books in Google Drive and usually read one at a time. I wanted to pick a book, read it offline and come back to the same passage the next day, without managing a second library or signing into another account.

Leaf reads reflowable, DRM-free EPUBs on Android 8 and newer. Choose **Open book** and pick a file from Downloads or Drive. Swipe or tap the edges to turn pages. Tap the centre for chapters, progress and text settings.

Leaf keeps a private copy of the current book. Opening another replaces that copy, but Leaf remembers your place if you reopen the same file. Keep the originals in Drive or on your device.

## Build and test

Use JDK 17, Gradle 8.11.1, Android SDK Platform 35 and Build Tools 35.0.0. The scripts use Gradle from your PATH or `~/gradle-8.11.1/bin` and the SDK from `ANDROID_HOME` or `~/Android/Sdk`.

```sh
bash build.sh
```

This runs the unit tests and builds `app/build/outputs/apk/debug/app-debug.apk`. To check a change on your phone, open a book, turn a few pages, change the font size and reopen the app offline to check your place.

## Release an update

1. Increase `versionCode` and update `versionName` in `app/build.gradle.kts`. Match the version and APK link in `site/index.html`.
2. Run `bash release.sh` to test, lint, build, sign and verify the APK. The script names the APK using `versionName` and checks the download link.
3. Upload `site/index.html` and the signed APK from `site/` to your website.

The first release can create a signing key at `~/.leaf/reader.jks`. Back up the key and password securely. Every update needs the same key. Switching from a debug build to a differently signed release requires uninstalling the debug build, which clears saved positions and settings.

Leaf uses Kotlin, Android Views and the [Readium Kotlin Toolkit](https://github.com/readium/kotlin-toolkit/tree/3.1.2) (BSD 3-Clause).
