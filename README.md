# Kapture.X

**Record. Create. Share.**

A native Android screen recorder with local H.264 MP4 capture, audio controls, and a built-in recording library. Record without an account, ads, or watermarks.

[![Android CI](https://github.com/mohdrehxn/Kapture.X/actions/workflows/android.yml/badge.svg)](https://github.com/mohdrehxn/Kapture.X/actions/workflows/android.yml)
![Android 10 and newer](https://img.shields.io/badge/Android-10%2B-32D74B)
![Development preview](https://img.shields.io/badge/status-development%20preview-FFD60A)

<p>
  <img src="docs/media/home.png" width="255" alt="Kapture.X home screen with recording controls and quality settings">
  <img src="docs/media/settings.png" width="255" alt="Kapture.X settings screen showing appearance, capture quality, and countdown">
</p>

[Install](#try-the-app) · [Profiles](#recording-profiles) · [Quality](#video-and-audio-settings) · [Troubleshooting](#troubleshooting) · [Build](#build-from-source) · [Testing](#verify-a-recording)

## What you can do

- Choose a resolution, frame rate, bitrate, and countdown. Available video settings depend on the display and encoder.
- Record with internal playback audio, microphone audio, a mix of both, or audio off. Android can block playback capture for some apps.
- Pause, resume, or stop from the app or use the foreground notification. Videos are saved to `Movies/Kapture.X`.
- Play, search, favorite, rename, move, share, or export saved clips from the recording library.

The development preview was tested on an Android 13 emulator at 720p with a 30 FPS setting. The published test scope and planned features are tracked in the [feature matrix](docs/FEATURE_MATRIX.md) and [verification log](docs/PROGRESS.md).

## Try the app

### Install a preview APK

1. Sign in to GitHub and open [Android CI](https://github.com/mohdrehxn/Kapture.X/actions/workflows/android.yml). Choose a successful run for the branch and commit you want to test.
2. Under **Artifacts**, download **kapture-debug-apk**. The workflow keeps artifacts for 14 days. If a download has expired, choose a newer run or [build locally](#build-from-source).
3. Extract the ZIP, transfer `app-debug.apk` to your Android device, and open it. If Android asks for permission to install from that source, review the prompt before continuing.

### Record your first clip

1. Open **Home** and choose **General**. Start with **720p**, **30 FPS**, and **Automatic** bitrate if those options are available.
2. Tap **Audio** to select a source. Choose **Off** for a silent recording, or **Internal** to capture eligible media and game audio.
3. Tap **Record**. Review the permission prompts and approve screen sharing. Use the countdown to switch to the screen you want to capture.
4. Use **Pause** and **Resume** in the app or notification. Paused time is excluded from the saved clip. **Stop** saves the video. **Discard** asks for confirmation before cancelling it.
5. Open **Recordings** and tap the thumbnail to play the clip. Use its action menu to rename it, save a copy, share it, or delete it.

> **Before a long recording** — Make a short test clip and listen to it. A source app can block playback capture even when you have granted audio permission.

## Recording profiles

Profiles apply a group of settings in one tap. Switching profiles replaces the current capture settings while keeping your appearance and file name prefix. The app adjusts the preset to the available encoder configurations.

| Profile | Video target | Audio | Countdown | Typical use |
| --- | --- | --- | --- | --- |
| General | 1080p, 30 FPS, automatic bitrate | Internal | 3 s | Everyday screen capture |
| Gaming | 1080p, 60 FPS, 16 Mbps | Internal + microphone | 3 s | Gameplay with commentary |
| Creator | 1080p, 30 FPS, automatic bitrate | Internal + microphone, noise suppression requested | 3 s | Narrated tutorials |
| Developer | 720p, 30 FPS, automatic bitrate | Off | Off | Quick bug reproduction |

## Video and audio settings

Open **Tools → Device capabilities** to see the selected H.264 encoder, bitrate range and available frame rates for each resolution. The encoder and display determine which combinations are selectable. Actual output depends on screen motion, device load and temperature.

| Setting | Options |
| --- | --- |
| Video | H.264/AVC in an MP4 container, with hardware encoding preferred |
| Resolution | 360p, 480p, 720p, 1080p, 1440p or native. The number describes the shorter edge. |
| Frame rate | 15, 24, 30, 45, 60, 90 or 120 FPS on supported devices |
| Video bitrate | Automatic or presets from 1 to 50 Mbps |
| Countdown | Off, 3, 5 or 10 seconds |
| Audio sources | Off, internal playback, microphone, or both mixed into one AAC track |
| Audio quality | 44.1 or 48 kHz, mono or stereo, AAC presets from 64 to 320 kbps |
| Input controls | Independent playback and microphone gain, plus microphone noise suppression where available |
| Appearance | Dark, Light, AMOLED, System or Dynamic on compatible Android versions |

### Plan storage and find recordings

**Tools → Recording size** estimates how much space a session will use. For example, 10 minutes at 8 Mbps video and 160 kbps audio takes roughly **612 MB** before container overhead. Actual sizes vary. The recorder checks free space at startup and during capture, and can stop early to protect the file.

Videos appear in `Movies/Kapture.X` after the app finalizes and checks the MP4. The library shows recordings owned by this installation. Use search, sorting, favorites, and grid or list view to find a clip. **Save a copy** opens Android’s file picker so you can choose a destination.

## Privacy and permissions

| Android access | When it is used | If you decline |
| --- | --- | --- |
| Screen sharing | Android requests consent for each capture session | Recording stays off |
| Audio recording | Required for both playback and microphone capture | Select **Audio → Off** to record silent video |
| Notifications | Provides recording controls while another app is open | Return to **Home** to pause or stop |

Recordings stay on the device until you share or copy them. Stopping screen sharing from Android ends the session. Review audio and notification access under **Tools → Permissions**. See the [privacy guide](docs/PRIVACY.md) for storage and retention details.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| The video has no sound | Check the selected source and gain, then try a short recording of an app that permits playback capture. For narration, select the microphone or mixed mode. |
| A window appears black | Android and source apps can protect sensitive surfaces. Use content that allows capture. |
| A resolution or frame rate is unavailable | Check **Tools → Device capabilities**. Try a lower resolution or frame rate and confirm the selection on Home. |
| The video stutters | Try 720p at 30 FPS and automatic bitrate. Check available space and let a hot device cool before testing again. |
| The recording is missing from the library | Wait for saving to finish, then check `Movies/Kapture.X` in the system file manager. Older clips may remain there after reinstalling. |
| The notification controls are missing | Use Home to stop the recording, then check **Tools → Permissions → Notifications**. |

## Build from source

```sh
git clone https://github.com/mohdrehxn/Kapture.X.git
cd Kapture.X
```



Install Android SDK Platform **37.2** and Build Tools **36.0.0** through Android Studio’s SDK Manager. Use the Studio JDK or JDK 25, which is the version used by CI. Open this directory in Android Studio or run the Gradle wrapper from the repository root.

| Task | macOS / Linux | Windows PowerShell |
| --- | --- | --- |
| Build the APK, run JVM tests and lint | `./gradlew assembleDebug testDebugUnitTest lintDebug` | `.\gradlew.bat assembleDebug testDebugUnitTest lintDebug` |
| Test on a connected emulator or device | `./gradlew connectedDebugAndroidTest` | `.\gradlew.bat connectedDebugAndroidTest` |
| Build the unsigned release bundle | `./gradlew bundleRelease` | `.\gradlew.bat bundleRelease` |

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. For distribution, sign the release bundle with your own key and keep it outside the repository. The app name and application ID are configurable in `gradle.properties`.

## Verify a recording

The JVM suite covers session transitions, timing, quality selection, PCM mixing, library helpers and size estimates. Connected tests exercise Android media, storage and Compose behavior. The real recording integrity check is opt-in because it requires an existing clip.

1. Connect a dedicated emulator or test device. Confirm it appears in `adb devices`.
2. Install both debug packages using `./gradlew installDebug installDebugAndroidTest` or `.\gradlew.bat installDebug installDebugAndroidTest` on Windows.
3. Record a short clip with visible movement and audio enabled. Pause and resume once, then stop and wait for the clip to appear in the library.
4. Run the following command to inspect the newest published MP4 owned by the app.

```sh
adb shell am instrument -w -e class dev.kapture.x.CaptureIntegrityTest -e verifyCapture true -e expectAudio true dev.kapture.x.test/androidx.test.runner.AndroidJUnitRunner
```

Use `-e expectAudio false` for a silent clip. Add `-e expectSignal true` when testing with a known audible source. An AAC track alone can contain silence.

## How capture works

The app uses Kotlin, Jetpack Compose and Material 3. A foreground service owns the Android MediaProjection session. Video and audio share a clock that excludes paused time.

```mermaid
flowchart LR
    A[Android consent] --> B[MediaProjection]
    B --> C[VirtualDisplay]
    C --> D[H.264 encoder]
    B --> E[Eligible playback]
    E --> F[PCM mixer]
    G[Microphone] --> F
    F --> H[AAC encoder]
    D --> I[MediaMuxer]
    H --> I
    I --> J[MP4 in MediaStore]
    J --> K[Media3 playback]
```

Audio paths are optional. DataStore persists capture preferences, Room tracks favorites, and Hilt supplies shared dependencies. See the [architecture guide](docs/ARCHITECTURE.md) for the service lifecycle and file handling.

## Development status

The current preview focuses on recording and playback. **Live** estimates upload requirements. Streaming, facecam, privacy masks, instant replay and editing are planned. The [feature matrix](docs/FEATURE_MATRIX.md) distinguishes build verification, emulator coverage and physical-device testing.

## Project guide

| Document | Contents |
| --- | --- |
| [Architecture](docs/ARCHITECTURE.md) | Capture pipeline, session state, storage and playback |
| [Privacy and permissions](docs/PRIVACY.md) | Screen sharing, audio consent, storage, and retention |
| [Implementation plan](docs/IMPLEMENTATION_PLAN.md) | Current milestone and future work |
| [Contributing](CONTRIBUTING.md) | Development checks and reporting guidelines |
| [Security](SECURITY.md) | How to report a privacy or security issue |
