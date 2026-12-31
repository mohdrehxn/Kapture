# Kapture.X

**Record. Create. Share.**

A native Android screen recorder with local H.264 MP4 capture, audio controls, and a built-in recording library. Record without an account, ads, or watermarks.

[![Android CI](https://github.com/mohdrehxn/Kapture/actions/workflows/android.yml/badge.svg)](https://github.com/mohdrehxn/Kapture/actions/workflows/android.yml)
![Android 10 and newer](https://img.shields.io/badge/Android-10%2B-32D74B)
![Development preview](https://img.shields.io/badge/status-development%20preview-FFD60A)

<p>
  <img src="docs/media/home.png" width="255" alt="Kapture.X home screen with recording controls and quality settings">
  <img src="docs/media/settings.png" width="255" alt="Kapture.X settings screen showing appearance, capture quality, and countdown">
</p>

## What you can do

- Choose a resolution, frame rate, bitrate, and countdown. Available video settings depend on the display and encoder.
- Record with internal playback audio, microphone audio, a mix of both, or audio off. Android can block playback capture for some apps.
- Pause, resume, or stop from the app or use the foreground notification. Videos are saved to `Movies/Kapture.X`.
- Play, search, favorite, rename, move, share, or export saved clips from the recording library.

The development preview was tested on an Android 13 emulator at 720p with a 30 FPS setting. The published test scope and planned features are tracked in the [feature matrix](docs/FEATURE_MATRIX.md) and [verification log](docs/PROGRESS.md).

## Try the app

Open a successful [Android CI run](https://github.com/mohdrehxn/Kapture/actions/workflows/android.yml), sign in to GitHub, and download **kapture-debug-apk** under Artifacts. Extract the ZIP and install `app-debug.apk` on Android 10 or newer. You can also build the APK locally.

In the app, choose your capture settings on **Home**, tap **Start recording**, and approve Android’s screen-sharing prompt. When you stop, the video appears under **Recordings**.

## Build from source

Install Android SDK Platform **37.2** and Build Tools **36.0.0** through Android Studio’s SDK Manager. Use the Studio JDK or JDK 25, which is the version used by CI. Open this directory in Android Studio or run the Gradle wrapper from the repository root.

| Task | macOS / Linux | Windows PowerShell |
| --- | --- | --- |
| Build the APK, run JVM tests and lint | `./gradlew assembleDebug testDebugUnitTest lintDebug` | `.\gradlew.bat assembleDebug testDebugUnitTest lintDebug` |
| Test on a connected emulator or device | `./gradlew connectedDebugAndroidTest` | `.\gradlew.bat connectedDebugAndroidTest` |
| Build the unsigned release bundle | `./gradlew bundleRelease` | `.\gradlew.bat bundleRelease` |

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. For distribution, sign the release bundle with your own key and keep it outside the repository. The app name and application ID are configurable in `gradle.properties`.

## Project guide

| Document | Contents |
| --- | --- |
| [Architecture](docs/ARCHITECTURE.md) | Capture pipeline, session state, storage and playback |
| [Privacy and permissions](docs/PRIVACY.md) | Screen sharing, audio consent, storage, and retention |
| [Implementation plan](docs/IMPLEMENTATION_PLAN.md) | Current milestone and future work |
| [Contributing](CONTRIBUTING.md) | Development checks and reporting guidelines |
| [Security](SECURITY.md) | How to report a privacy or security issue |
