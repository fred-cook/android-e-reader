# Leaf

A single-book Android reader using Kotlin, Android Views and Readium Kotlin Toolkit 3.1.2. Designed for reflowable DRM-free EPUB novels. Android 8 or newer.

## First build

On Debian 12, run `bash setup.sh` from this directory. This uses apt for Java 17, curl and unzip if missing, downloads Gradle 8.11.1 and Android command-line tools, and asks you to accept Android SDK licences. It requires network access. The Gradle output goes to build.log. Run `bash build.sh` to retry the build and tests without repeating setup.

The test APK is at `app/build/outputs/apk/debug/app-debug.apk`. Install it on a test phone, or use USB debugging and run

    ~/Android/Sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk

For subsequent builds use

    export ANDROID_HOME="$HOME/Android/Sdk"
    ~/gradle-8.11.1/bin/gradle testDebugUnitTest lintDebug assembleDebug assembleRelease

The GitHub Actions workflow also builds debug and unsigned release APKs. Only distribute a signed release. A debug installation must be uninstalled before switching to a differently signed release, clearing its local data.

## Sign and host

For the first release only, create a signing key on a machine you control. If updating an existing installation, restore the original key instead.

    mkdir -p -m 700 ~/.leaf
    keytool -genkeypair -keystore ~/.leaf/reader.jks -alias leaf -keyalg RSA -keysize 3072 -validity 10000

Keep a secure backup of the key and password. Never upload them. Run `bash release.sh` to build, align, sign, verify and print the APK size. Upload site/index.html and site/leaf-1.0.apk together over HTTPS. Serve APK files as application/vnd.android.package-archive. Check developer verification requirements for your phone's region at https://developer.android.com/developer-verification/guides.

For updates increase versionCode and versionName in app/build.gradle.kts, change the filenames and version text in release.sh and site/index.html, and sign with the same key.

## Phone checks

- Open EPUB 2 and EPUB 3 novels from Downloads and from Drive if the provider is installed. Switch to airplane mode, force-stop and resume. Verify the current passage survives a reboot.
- Swipe and tap through chapter boundaries. Tap the centre for the chapter list, previous/next chapter, progress slider and Aa settings. Check nested contents and books without a contents list. The slider uses Readium positions, not screen page numbers.
- Rotate and change fonts, spacing, margins and paper. Check the passage stays visible and settings survive reopening.
- Cancel the picker and try a damaged ZIP. Confirm the original still opens. Switch books and import a renamed copy of the original to test position recovery. Edited files count as new books.
- Install a higher version signed with the same key over a release build. Verify progress and settings. Measure launch and page-turn latency on the phone and inspect memory with `adb shell dumpsys meminfo uk.leaf.reader`. Compare signed size against the 15 MB target.

The app keeps one private copy and saves locators keyed by the file's SHA-256 digest in DataStore. Deleting the app clears its data. The app requests no network permission. Drive handles its own downloads.

Readium Kotlin Toolkit is distributed under the BSD 3-Clause licence. See https://github.com/readium/kotlin-toolkit/tree/3.1.2 for sources and licence notices.
