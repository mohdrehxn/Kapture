# Kapture.X

Kapture.X is a native Android screen recorder. The first milestone covers local H.264 MP4 recording, four audio modes, pause and resume, and a recording library with playback and sharing.

## Install and record

Open this directory in Android Studio with Android SDK Platform 37.2 and Build Tools 36.0.0 installed. Use the Studio JDK. On Windows, build with `gradlew.bat assembleDebug` and install `app/build/outputs/apk/debug/app-debug.apk` on Android 10 or newer. The debug APK uses Android's standard debug signing key.

On Home, select your quality and audio source, then tap Start recording and approve Android's capture prompt. Use Home or the recording notification to pause, resume or stop. Saved videos appear in Recordings and in `Movies/Kapture.X`. Use the app's Share or export control to copy a clip elsewhere.

## Build and verification

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
.\gradlew.bat connectedDebugAndroidTest
.\gradlew.bat bundleRelease
```

The release bundle is unsigned by default. Configure a dedicated release signing key outside this checkout before publishing. The app name and application ID are configured in `gradle.properties`.

See [test results](docs/PROGRESS.md), [feature status](docs/FEATURE_MATRIX.md) and [privacy and permissions](docs/PRIVACY.md).
