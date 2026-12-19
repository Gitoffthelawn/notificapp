---
paths:
  - "app/src/test/**"
  - "app/src/androidTest/**"
  - "app/src/screenshotTest/**"
---

# Testing

- **Unit (`app/src/test`)**: JUnit 5 + Kotest assertions; MockK (`MockKExtension`); Turbine for Flow; `runTest` with injected dispatchers (Robolectric runs via the JUnit 4 Vintage engine).
- **Pattern**: Given-When-Then, one behavior per test. Living reference: `app/src/test/kotlin/dev/gaferneira/notificapp/core/extraction/RuleMatcherTest.kt`. Shared fixtures in `testutil/TestFixtures.kt`; prefer fakes in `testutil/fakes/` over repository mocks.
- **Coverage priorities**: (1) extraction engine — every operator/method and edge case; (2) ViewModels — every event and state transition; (3) repositories — success/error and mapping; (4) normalization — varied notification formats.
- **Compose UI / E2E (`app/src/androidTest`)**: compile with `./gradlew compileDebugAndroidTestKotlin`. E2E checks run on an emulator via `scripts/qa-e2e.sh`; follow `docs/release/qa-automation.md` — "Writing reliable checks", and the `e2e-debug` skill when one fails.
- **Screenshots (`app/src/screenshotTest`)**: deterministic fixtures only (no wall-clock time); re-record only for intended visual changes — `docs/release/qa-automation.md`.
