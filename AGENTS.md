# Kapture.X development

Read docs/PROGRESS.md, IMPLEMENTATION_PLAN.md and FEATURE_MATRIX.md before work. Keep each phase installable. Run gradlew.bat assembleDebug testDebugUnitTest lintDebug, connectedDebugAndroidTest against a dedicated emulator when available, and bundleRelease for delivery. Record results and device scope. Check in Room schemas. Use the version catalog and Kotlin DSL. Keep signing keys, local paths, logs, recordings and build outputs outside source control.

Use Kotlin, Compose Material 3, Flow and Hilt. Keep device APIs outside composables and pure calculations independently testable. One foreground service owns the projection. Never reuse consent, silently restart capture, activate unselected sensors, bypass secure surfaces or log media and credentials. All controls dispatch through shared session state. Use only public Android APIs and scoped storage. Preserve originals, remove failed pending writes and keep cancellation distinct from successful publication.

Do not show inert controls, fabricate benchmarks or claim hardware support based on emulator results. Verify a real playable MP4 before Phase 2. A compositor with masks enabled must fail closed on initialization, surface loss and rotation. Document all feature limits and update progress after milestones. No ads, account requirement, watermark or artificial time limit.
