# Feature compatibility

Statuses describe highest evidenced milestone per row. Build verified means compilation only. Emulator tested covers the scenarios in PROGRESS.md. Physical device tested requires recorded hardware evidence. Unlisted subfeatures within a row remain Planned.

| Phase | Feature | Status | Constraints |
| --- | --- | --- | --- |
| 1 | Native project, splash, themes, navigation, brand | Build verified | Android 10+. Debug app launched on Android 13 emulator |
| 1 | Consent, foreground service, notifications, countdown, pause, resume, cancel, stop | Emulator tested | Consent, start, pause, resume and stop exercised from the app |
| 1 | AVC MP4, resolution, bitrate, frame rate, storage, timer | Emulator tested | 720p at selected 30 FPS with software encoder. Other configurations require verification |
| 1 | Silent, playback, microphone, dual AAC, gain, levels | Build verified | Internal mode produced decodable AAC on emulator. Audible source capture remains unverified |
| 1 | MediaStore library, playback, management | Build verified | Capture appeared in library on emulator. Own media only |
| 2 | App-window sharing | Planned | System picker on supporting builds |
| 2 | Floating icon, notification fallback, shake, tile and compatibility center | Planned | OEM overlay policy varies |
| 2 | CameraX facecam, OpenGL ES compositor, region crop, rotation | Planned | Camera consent, GPU testing |
| 2 | Privacy masks, protected screenshots, annotations | Planned | No masking guarantee until export tests |
| 2 | Separate tracks, mixer and source export | Planned | Muxer and player support |
| 2 | Touch visualization | Planned | In-app only or user-enabled Show taps |
| 3 | Profiles, high FPS, thermal fallback | Planned | Hardware and thermal envelope |
| 3 | Scheduled prompts and usage rules | Planned | Fresh consent required |
| 3 | Instant replay and telemetry | Planned | Active authorized sessions only |
| 4 | Editor, GIF, compression and subtitle embedding | Planned | Non-destructive Media3 exports |
| 4 | Voice effects, captions and chapters | Planned | Offline recognizer availability |
| 5 | Live RTMP(S), secure LAN transfer | Planned | Explicit start, key protection |
| 5 | Drive OAuth | Requires external configuration | Client registration and consent |
| 5 | ADB companion, log matching and reports | Planned | Authorized debugging only |
| 6 | Release optimization, accessibility, privacy, performance and OEM matrix | Planned | Hardware required |
| All | Protected content, hidden capture, unrestricted global touch or game metrics | Restricted by Android | No bypasses |
