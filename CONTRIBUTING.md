# Contributing to Kapture.X

Use the [build instructions](README.md#build-from-source) to set up the app. In a pull request, explain who the change helps, how to verify it, and which Android versions or devices you tested. Include screenshots for visual changes. Use a test screen or synthetic media when sharing capture output.

- Run `assembleDebug`, `testDebugUnitTest`, and `lintDebug` before opening a pull request.
- For recording, audio, or library changes, run `connectedDebugAndroidTest`. Also try a system-consented recording and confirm that its saved file plays. List the encoder, audio mode and quality settings you exercised.
- Update the [feature matrix](docs/FEATURE_MATRIX.md) and [verification log](docs/PROGRESS.md) when support or test coverage changes. Commit new Room schemas with their migrations.
- Keep recordings, signing keys, and machine-specific configuration outside the repository.

For a bug report, include the device model, Android version, app build or commit, recording settings, and steps to reproduce. Remove private footage, account details and secrets from screenshots or logs. See the [security policy](SECURITY.md) for sensitive reports.
