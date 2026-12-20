# F-Droid readiness checklist

Findings at the time of writing, from the repo. F-Droid inclusion rules change; verify against the F-Droid documentation (Inclusion Policy, Build Metadata Reference) before submitting.

## Checklist

- [x] **License file**: `LICENSE` (GPL-3.0, verified header). `THIRD_PARTY_LICENSES.md` lists dependency licenses.
- [x] **Source builds with Gradle, no network-only blobs**: no vendored binaries checked in (not exhaustively audited; run a clean clone build to confirm).
- [x] **No proprietary dependencies found** (see below).
- [x] **Unsigned release builds work**: `app/build.gradle.kts` leaves release unsigned when no credentials are present, which suits F-Droid's own signing.
- [x] **Changelog for versionCode 1**: `fastlane/metadata/android/en-US/changelogs/1.txt`.
- [x] **Screenshots**: `fastlane/metadata/android/en-US/images/phoneScreenshots/` (4 screens) and `icon.png`. `featureGraphic.png` is optional and still missing.
- [x] **Short and full descriptions**: both exist in `en-US`.
- [x] **Spanish metadata** (`es-ES`): `short_description.txt` and `full_description.txt`; images and changelogs fall back to `en-US`.
- [ ] **F-Droid metadata (fdroiddata merge request)**: not in this repo. Needs a build recipe (verify format in F-Droid docs), tag `v1.0.0`, and that the tag name matches `versionName`. Because the version lives in `version.properties`, the recipe needs `UpdateCheckData: version.properties|versionCode=(\d+)|.|versionName=(.+)` so F-Droid's update checker can read it.
- [x] **Tag**: `v1.0.0`.

## Dependency scan (`gradle/libs.versions.toml`)

Searched for Google Play Services, Firebase, Crashlytics, billing, ads, analytics and proprietary SDKs: **none found**.

Google-group coordinates present, all open source and not Play Services:

- `com.google.dagger:hilt-*` (Apache-2.0)
- `com.google.accompanist:accompanist-permissions` (Apache-2.0)
- `com.google.protobuf:protobuf-kotlin-lite` (BSD-3-Clause)
- `com.google.re2j:re2j` (BSD-3-Clause)
- `com.google.devtools.ksp` (build plugin)

Other notable: `net.zetetic:sqlcipher-android` (BSD-style; it ships native libraries built from source, which F-Droid builds may need to handle: verify how the artifact is consumed and whether F-Droid accepts the prebuilt AAR from Maven Central), OkHttp, Room, WorkManager, Coil, Timber.

Action: run `./gradlew :app:dependencies` on a release classpath once to confirm transitive dependencies contain no `com.google.android.gms` / `com.google.firebase` (not run for this document).

## Reproducible-build considerations

- `versionCode` and `versionName` are literals in `version.properties`: deterministic, no git or date derivation. `scripts/release.sh` bumps them per tag (`docs/RELEASING.md`).
- No build timestamps found in `app/build.gradle.kts` (`buildConfig = true`; check generated `BuildConfig` for custom fields if any are added later).
- R8 minify and resource shrinking are enabled for release; R8 output is generally deterministic for identical inputs and toolchain, but this is not verified. Verify by building twice and comparing, or via F-Droid's reproducibility checks.
- Signing: the signing config only exists when `keystore.properties` or `UPLOAD_*` env vars are present. F-Droid signs with its own key unless reproducible-build verification is set up (verify in F-Droid docs). The upload keystore used for Play is a different identity.
- Pin toolchain: JDK 17 target (`compileOptions`), AGP and Gradle versions come from the wrapper and version catalog.

## Anti-features evaluation

Verify against the current F-Droid anti-feature list before declaring.

- **NonFreeNet**: does not apply. Network use is limited to user-configured webhook URLs; the app depends on no specific non-free service.
- **Tracking**: does not apply. No analytics or telemetry (`PRIVACY.md`, dependency scan).
- **NonFreeDep / NonFreeAdd / Ads / NonFreeAssets**: not indicated by the scan. Confirm the font, icon and sound assets are freely licensed: not verified here.
- **UpstreamNonFree**: not applicable (GPL-3.0).
- **Notification listener access** is not an F-Droid anti-feature, but it belongs in the description (it is already stated).

## Notes

- F-Droid builds from the tag independently of the fastlane/CI Play pipeline (`docs/RELEASING.md`).
- `android:allowBackup="true"` with all data excluded by rules is intentional (`data_extraction_rules.xml`).
