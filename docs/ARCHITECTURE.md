# Kapture.X architecture

One Android application module keeps startup and builds small. Packages isolate independent responsibilities. Split into Gradle modules when reuse warrants it.

- MainActivity owns runtime permission and projection result launchers. A ViewModel combines DataStore preferences, the codec capability list, free space and a shared session StateFlow. Compose renders those values and dispatches typed commands.
- A singleton session controller reserves a start before consent and retains an immutable settings snapshot through configuration changes. Only the private, non-sticky foreground service obtains the projection. It enters foreground with the selected types, registers revocation handling, serializes lifecycle commands and drives countdown, timing, drain and finalization.
- Video uses a surface-input AVC MediaCodec with capability-checked dimensions and bitrate. One authorized virtual display feeds it. Pause disconnects the producer and resume requests a sync frame. A monotonic active clock excludes pauses. Encoder output drains off the UI thread.
- AudioRecord reads approved playback and/or microphone PCM. The audio worker aligns blocks to the same active timebase, applies gain, combines channels, limits peaks and encodes AAC. No audio permission is needed for silent video.
- A synchronized MP4 writer starts once selected formats arrive. Bound pending data, preserve sample order per track and close the container before publication. MediaStore keeps incomplete rows pending. Only validated outputs appear in the library. Room owns local metadata, Media3 owns playback.
- Later composition belongs before encoding. Replay and streaming must consume the same composited output. Never store raw video as a fallback for masked recording.

## Public platform contracts

[MediaProjection lifecycle and app choice](https://developer.android.com/media/grow/media-projection), [foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types), [playback capture rules](https://developer.android.com/media/platform/av-capture), [scoped media](https://developer.android.com/training/data-storage/shared/media), [AGP compatibility](https://developer.android.com/build/releases/agp-9-5-0-release-notes).
