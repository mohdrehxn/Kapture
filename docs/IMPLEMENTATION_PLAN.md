# Delivery plan

## 1. Record and play a real file

1. Inventory SDK, JVM, platform images and repositories. Pin compatible stable tools and generate a checksum-pinned Gradle wrapper. Use API 29 minimum and installed API 37 target.
2. Define a single session state machine, pause-aware clock, quality selection against encoder alignment, bitrate, display and frame rate capabilities. Unit test independent calculations.
3. Build an accessible five-destination Compose interface. Persist settings via DataStore. Request runtime audio and notification permissions only at action time. Start a private projection service from a visible activity after system approval.
4. Connect the virtual display to an AVC surface encoder. Add audio input, AAC, bounded format coordination, timestamp normalization, storage thresholds, drain, discard and revocation handling. Keep notification controls in sync.
5. Publish validated pending MP4s to MediaStore. Add library discovery, metadata, playback and confirmed destructive actions. Test library integrity and Compose interactions.
6. Assemble, test and lint. On a disposable emulator use real Android consent, capture motion, pause/resume, finalize and inspect video/audio tracks, timestamps and decoded frames. Resolve failures before advancing. Keep a working build at every milestone.

## 2. Advanced capture

Unify Quick Settings, optional overlay and device guidance around service commands. Verify consent, locks, revocation and notification fallback. Introduce one EGL texture pipeline with transformations, fail-closed masks, camera and drawing inputs. Verify pixel results, rotation and cancellation before allowing additional outputs. Add separate synchronized audio tracks and test in multiple players.

## 3. Gaming and automation

Add persisted custom profiles, measured rate and thermal policies. Bound replay by storage and keyframes. Export timestamped real metrics. Use scheduled notifications and opt-in app rules to request authorization. Test expiry, repeated prompts, process death and thermal events.

## 4. Creator tools

Use non-destructive Media3 Transformer jobs with progress and cancellation. Validate trim, effects, compression, subtitles, GIFs, audio DSP, chapters and unchanged originals. Check unsupported encoders and offline recognition.

## 5. Integrations

Add explicit RTMPS sessions with encrypted keys and redacted errors. Test local authenticated transfers, user-authorized Drive and companion exports on synthetic data before real sessions. Validate network interruption, expiry and opt-out.

## 6. Release

Review permissions, accessibility and performance on API 29 through latest, multiple manufacturers, tablets and foldables. Test 720p30, 1080p30/60 and higher supported rates, all audio paths, interrupts, rotation, low storage, revocation and long sessions. Verify R8 bundle, document release signing with external keys, report limitations and retain only evidenced compatibility claims.
