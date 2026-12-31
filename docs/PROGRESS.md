# Development log

## Inventory and planning

Empty workspace, no Git repository or existing dependencies. Windows with Android Studio JBR 25.0.4.1, separate JDK 24, Android SDK platform 37.0 revision 2, Build Tools 36.0.0 and platform-tools 37.0.3. No Gradle or Java on PATH. Use Studio JBR and bootstrap Gradle from the official distribution. WHPX available, API 33 and 37 AVDs registered. No connected physical device. No release credentials provided.

Created architecture, plan, feature matrix and working instructions before implementation.

## Phase 1 implementation

Added the Compose dashboard and settings, DataStore persistence, a MediaProjection foreground service, H.264 and AAC encoding, pending MediaStore publication, a Room-backed favorites library and Media3 playback. Added JVM and instrumentation tests. Installed SDK Platform 37.2 for the selected Compose dependencies and verified Android resources. Minimum SDK remains 29 and target SDK is 37.

The first APK build exposed incompatible Kotlin metadata in the Hilt compilation step. Kotlin is pinned to 2.4.21 for Hilt compatibility. See the verification entries below for install and capture results as they become available.

## Debug install and capture verification

- `assembleDebug` and `testDebugUnitTest` passed. All 18 JVM tests passed.
- Installed and launched the debug APK on a dedicated Android 13 x86_64 emulator. Approved the system projection prompt, started at the displayed 720p/30 setting, paused and resumed, went to the launcher and returned to stop. The saved video appeared in Recordings.
- FFprobe found 250 AVC frames at 720 × 1280 and 491 AAC packets. The video duration was 10.505 s and the audio duration was 10.475 s. The video had strictly increasing packet DTS. FFmpeg decoded both streams successfully with the source timestamps preserved.
- Opened the clip in the app's playback screen. The opt-in `CaptureIntegrityTest` passed on the same emulator with an AAC track required.
- This test used the Internal audio mode and verified the presence and integrity of the AAC track. Audible playback capture, microphone and dual-source recording still need testing with a known signal. Physical-device compatibility and hardware performance remain unverified.
- `lintDebug` passed with zero errors and three warnings. `bundleRelease` produced the R8-minified unsigned AAB. The instrumentation APK also built successfully.
- `connectedDebugAndroidTest` passed on the dedicated Android 13 emulator.
