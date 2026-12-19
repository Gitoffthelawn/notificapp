# Notificapp - Agent Guidelines

## Project Identity

- **Name**: Notificapp
- **Purpose**: Open-source notification automation for Android — rules that act on notifications (dismiss, snooze, alerts) and extract structured data from them, entirely on-device
- **Architecture**: MVI (Model-View-Intent), feature-first packaging with shared `core/` infrastructure
- **Language**: Kotlin — **UI**: Jetpack Compose + Material 3 — **DI**: Hilt — **Nav**: Navigation3 with custom Navigator (ADR 007)
- **Build System**: Gradle with Kotlin DSL
- **Testing**: JUnit 5, Kotest, MockK, Turbine — 2,300+ unit tests across 150+ test files in `app/src/test` (JUnit 5, plus Robolectric via the JUnit 4 Vintage engine); remaining gaps are mostly instrumented/UI tests
- **Structure**: Monolithic (single app module) with clean package separation, designed for future modularization

## Development Status

**Released — v1.0.0 (versionCode 1) is the first public release (F-Droid).** Installed users now have real data and exported rules, so compatibility is mandatory. [ADR 015](docs/adr/015-database-evolution-policy.md) (database evolution policy) applies to every change:

- **Room schema**: changes to `core/data/local/entity/` bump the schema version and ship an `@AutoMigration` or a hand-written, tested `Migration` (`DatabaseMigrationTest`). Prefer additive changes. Never rely on `fallbackToDestructiveMigration` outside debug builds (`DatabaseModule` gates it on `BuildConfig.DEBUG`). Keep exported schemas under `app/schemas/` committed.
- **Rule wire format** (`core/rulesharing/RuleJsonCodec`, `docs/rule-format.md`): rules exported from v1 must keep importing. Evolve `RuleExportDto` additively; a breaking change needs a schema version bump plus an importer for the old version. The frozen fixture `app/src/test/resources/rule-export-v1.json` must keep passing.
- **Backups**: backup v1 (`app/src/test/resources/frozen/backup-v1/`, `FrozenBackupRestoreTest`) must keep restoring.
- **Domain model shape**: rewrites of `Rule`, `RuleCondition`, etc. are still fine internally, but the persisted condition payload (`rule_conditions.payload`, `FrozenStoragePayloadTest`) must keep decoding rows written by earlier versions. Adding new condition families still needs no Room migration.

## Quick Reference — where to look

Prefer these docs over inlining their content here. Read the relevant one **before** working in that area.

| I need to... | Reference |
|--------------|-----------|
| Understand MVI, clean architecture layers, extraction pipeline, coding standards | `docs/ARCHITECTURE.md` |
| Check architecture decisions & constraints | `docs/adr/*.md` (index in `docs/adr/README.md`) |
| Check product direction, phases, known debt, out-of-scope | `docs/roadmap.md` |
| See the full functional/feature map (conditions, extraction methods, actions, screens) | `docs/capabilities.md` — **keep in sync** (see rule below) |
| Add a screen / repository / extraction method / action type / shared UI component | `docs/guides/common-patterns.md` |
| Add or translate a user-facing string | `docs/guides/common-patterns.md` — "Adding/Translating a User-Facing String" (background: ADR 014) |
| Wire a screen into navigation | `docs/guides/navigation-guide.md` (background: ADR 007) |
| Understand the spec workflow (living specs + ODD) | `docs/specs/README.md` |
| See behavior specifications | `docs/specs/[area]/spec.md` — **keep in sync** (see rule below) |
| Check file-specific coding rules | `.firebender/rules/*.mdc` (local tooling, not committed — skip if absent) |
| Run tests / format | `./gradlew test` · `./gradlew spotlessApply` · screenshots: `./gradlew testDebugScreenshotTestDefaultTestSuite` (validate) / `updateDebugScreenshotTestDefaultTestSuite` (re-record) — `docs/release/qa-automation.md` |
| Run the cross-app E2E checks (notification fixture + UI Automator) | `docs/release/qa-automation.md` · `ANDROID_SERIAL=<emulator> scripts/qa-e2e.sh` |
| Cut a release (version bump, changelog, tag) | `scripts/release.sh` — see `docs/RELEASING.md` (version lives in `version.properties`) |

**`docs/specs/` sync rule:** a PR that changes behavior updates the affected `docs/specs/<area>/spec.md` in the same PR (no delta specs, no archive step). Task planning for larger changes uses ODD in `odd/tasks/` (gitignored).

**ODD task naming:** this repo has no ticket numbers, so name task docs `odd/tasks/YYYYMMDD-<feature>.md`, using the date the doc is created (e.g. `20261211-action-device-qa.md`). The Engram mirror topic uses the same identity: `odd/YYYYMMDD-<feature>/tasks`. Older docs without a prefix keep their names.

**`docs/capabilities.md` sync rule:** update it in the same PR whenever you touch `domain/model/RuleCondition.kt`, `RuleField.ExtractionMethod`, `RuleAction`/`ActionType`, or add/remove a screen under `features/*`.

## Mandatory Pre-Flight Checklist

Before making any code changes:

- [ ] Read the `docs/ARCHITECTURE.md` section relevant to the layer being modified
- [ ] Check `.firebender/rules/*.mdc` for file-specific guidelines (local tooling — skip if absent)
- [ ] Check `docs/specs/` for the specs of the area being changed (and `odd/tasks/` for in-progress work)
- [ ] Review relevant ADRs in `docs/adr/` for architectural constraints
- [ ] Ensure changes follow the MVI pattern (unidirectional data flow)
- [ ] Run `./gradlew spotlessApply` after changes

## Project Structure

Package root is `dev.gaferneira.notificapp`.

```
Notificapp/
├── app/
│   ├── src/main/kotlin/dev/gaferneira/notificapp/
│   │   ├── MainActivity.kt
│   │   ├── core/
│   │   │   ├── common/            # Shared types (Failure)
│   │   │   ├── data/              # Data layer: local/ (AppDatabase, DAOs, entities, mappers),
│   │   │   │                      # preferences/ (DataStore), repository/ (impls)
│   │   │   ├── di/                # Hilt modules (Database, Repository, Dispatchers, Coil)
│   │   │   ├── extraction/        # Rule engine (RuleEngine, RuleMatcher, FieldExtractor)
│   │   │   ├── notification/      # NotificationNormalizer, ProcessNotificationUseCase, NotificationDeduplicator,
│   │   │   │                      # action/ (ActionDispatcher, per-type ActionExecutors)
│   │   │   └── ui/                # mvi/, navigation/, theme/, utils/
│   │   ├── domain/                # model/ (domain models) + repository/ (interfaces) — pure Kotlin
│   │   ├── features/              # One package per feature: contract/ + ui/ + viewmodel/
│   │   │   │                      # appselection, inbox, notification (Android boundary), notificationdetail,
│   │   │   │                      # onboarding, ruleeditor, rules, settings
│   │   └── util/
│   └── src/test/                  # Unit tests (see Testing Standards)
├── docs/                          # ARCHITECTURE.md, roadmap.md, adr/, specs/, guides/, capabilities.md
├── odd/                           # tasks/ — local ODD task docs (gitignored)
└── build.gradle.kts               # Root build script
```

**Dependency Rules** (enforced by `./gradlew architectureCheck`):
- Features depend on domain models, repository interfaces, `core/ui`, and pure-Kotlin `core/*` services (e.g. `RuleEditorViewModel` → `RuleEngine`) — never on `core/data` or Android-facing `core/notification` internals directly
- `core/data` implements repository interfaces defined in `domain/repository`
- `core/extraction` and `domain/**` are pure Kotlin (no Android imports) — critical for testability
- No circular dependencies between packages

Future `:core:*` / `:feature:*` module split: see `docs/ARCHITECTURE.md` — "Project Structure".

## Architecture Layers

Four layers: **Presentation** (`features/` + `core/ui`), **Domain** (`domain/`), **Data** (`core/data`), **Extraction** (`core/extraction`). Full responsibilities, screens, key domain models, and per-layer rules live in `docs/ARCHITECTURE.md` — "Clean Architecture Layers". Non-obvious constraints worth keeping in mind:

- **Presentation**: never access repositories/DAOs from Composables — only through a ViewModel. Composables take `modifier: Modifier = Modifier` first; `@Preview` for light + dark. Domain-free shared visuals (cards, badges, pills, indicators, charts) live in `core/designsystem/component/`; domain-aware shared UI lives in `core/ui/{app,rule,mapping,text}` (the old `core/ui/components` package no longer exists). Both are styled with the Compose Styles API (`core/designsystem/theme/Styles.kt` + `NotificappTokens`). Tokens (colors derived from the app icon, type, spacing, radius) live only in `core/designsystem/theme` — ADR 017; there is no dynamic color instead of ad-hoc `.copy(alpha = ...)` tonal-color literals — see `docs/guides/common-patterns.md`, "Adding a Shared UI Component"; the `architectureCheck`'s `design-system-styling` rule blocks `.copy(alpha = ...)` patterns, while hardcoded shapes remain a convention enforced by review. Material components (`Button`, `Card`, `TextField`) don't support `Style` yet, so they keep their existing `MaterialTheme.colorScheme`-driven params.
- **Data**: repository interface + impl separation (ADR 005); return `Result<T>`, map failures to `core/common/Failure.kt` (ADR 006); never throw to ViewModels. Reactive via Flow; Paging3 for large lists.
- **Extraction**: `RuleMatcher`, `FieldExtractor`, `RuleEngine` are pure Kotlin — zero I/O, zero coroutines, zero `core.data`/`domain.repository` imports. `NotificationNormalizer` is also pure (takes `RawNotificationData`); only `RawNotificationReader` in `features/notification/` touches Android `StatusBarNotification`/`PackageManager` APIs.

## MVI Pattern

- `StateFlow<UiState>` in ViewModels; immutable state via `copy()`; one source of truth per screen.
- Events defined in a per-feature Contract (`features/[name]/contract/`), handled in `onEvent()`, on the `MviViewModel` base class (`core/ui/mvi`).
- One-off effects go through a `Channel` (`sendEffect()`) and are collected with `CollectOneOffEffects` — never a raw `viewModel.effect.collect { }`.

Full ViewModel + Contract example: `docs/ARCHITECTURE.md` — "MVI Pattern". Background: ADR 001, ADR 002.

## Dependency Injection

- Hilt: `@HiltViewModel`, `@Module`, `@InstallIn`, `@Provides`, `@Binds`; modules live in `core/di`.
- **Always** inject dispatchers with the `@Dispatcher(DispatcherType.X)` qualifier (ADR 008) — never use `Dispatchers.IO`/`Main` directly. This is testability-critical and enforced by `architectureCheck`.
- `NotificappListenerService` is an `@AndroidEntryPoint` with field injection. Background: ADR 004, ADR 008.

## Testing Standards

- **Framework**: JUnit 5 + Kotest assertions; **Mocking**: MockK (`MockKExtension`); **Flow**: Turbine; **Coroutines**: `runTest` with injected dispatchers.
- **Pattern**: Given-When-Then, one behavior per test. Living reference: `app/src/test/kotlin/dev/gaferneira/notificapp/core/extraction/RuleMatcherTest.kt`. Shared fixtures in `testutil/TestFixtures.kt`, fakes in `testutil/fakes/`.
- **Coverage priorities**: (1) Extraction engine — all operators/methods + edge cases, pure JVM; (2) ViewModels — all events and state transitions; (3) Repositories — success/error + mapping; (4) Normalization — varied notification formats.

## Code Quality Gates

Run before submitting PRs:
```bash
./gradlew spotlessApply
./gradlew detekt
./gradlew architectureCheck
./gradlew test
```
No `.git/hooks/pre-commit` is installed yet — these are enforced by CI / `./gradlew check`, not locally on every commit.

### Static Analysis (Detekt)
`./gradlew detekt` runs complexity/size checks (`LongMethod`, `LongParameterList`, `CyclomaticComplexMethod`) on top of the default ruleset. Pre-existing debt is grandfathered via `config/detekt/baseline.xml` — new code must pass clean. Regenerate only when intentionally accepting new debt: `./gradlew detektBaseline`.

**Boy-scout baseline policy (TD-16):** the baseline is meant to shrink, not accumulate. When a PR meaningfully touches a file with baseline entries, fix those entries in the same PR and regenerate — the diff must show the count going *down*. Never regenerate to *add* entries except via the explicit rule above (intentionally accepted new debt, called out in the PR description).

### Architecture Check (`./gradlew architectureCheck`)
Implemented in `buildSrc/src/main/kotlin/architecture-check.gradle.kts` (precompiled script plugin applied from `app/build.gradle.kts`), grandfathered violations in `config/architecture/baseline.txt`. Runs as part of `check`. Enforces fifteen rules Detekt can't express:

1. **Visibility** — `core/data/repository/*Impl` and every DAO/entity/mapper under `core/data/local` must be `internal`.
2. **Dispatcher injection** (ADR 008) — no hardcoded `Dispatchers.IO`/`Default`/`Main` outside `core/di/DispatchersModule.kt`.
3. **Effect collection** — one-off effects must go through `CollectOneOffEffects`, never a raw `viewModel.effect.collect { }`.
4. **Platform statics** — no `PackageManager` / `Settings.Secure` inside `features/*/viewmodel` or `domain/**`.
5. **Domain purity** — `domain/**` must never import `features/**` (graph flows `features → domain` only).
6. **No raw exception leaks** — a repository/data-source catch must not return a raw exception via `Result.failure(...)`; map to `Failure` (ADR 006) first. Starts clean.
7. **Contract purity** — a feature's `contract/` must not import `core.extraction` internals; map to a feature-owned model at the ViewModel boundary.
8. **Design-system styling** — `core/designsystem/component/*` and `core/ui/**` must not reintroduce ad-hoc `.copy(alpha = ...)` tonal-color literals; use `NotificappStyles`/`NotificappTokens` instead (Styles API). Only the alpha-copy pattern is matched; hardcoded shapes remain a convention enforced by review.
9. **Hardcoded strings** — `features/{ruleeditor,settings,appselection,onboarding,notificationdetail,insights,databrowser}/ui/**` (files named `*Previews.kt` exempt) must not contain `Text("...")`/`text = "..."`-style prose literals outside `@Preview` functions; use `stringResource` (ADR 014). A line may opt out with a trailing `// i18n-ignore: reason` (technical samples only). Starts clean.
10. **Core independence** — `core/**` must never import `features/**` (graph flows `features → core`, never back; avoids package cycles). `core/di` is exempt: Hilt modules are the composition root and bind feature-owned implementations. Shared UI mappings/text that both features and `core/ui` need (e.g. `ActionType.ui()`, condition display text) live in `core/ui/mapping` and `core/ui/text`. Starts clean.
11. **No REPLACE on conflict** (ADR 015) — `@Insert(onConflict = OnConflictStrategy.REPLACE)` is forbidden in `core/data/local/dao` (it cascades deletes into child rows); use `@Upsert`. Leaf tables opt out with a trailing `// replace-ok: reason`. Starts clean.
12. **Design-system isolation** (ADR 017) — `core/designsystem/**` (tokens + domain-agnostic components) must not import `domain`, `features`, `core.ui`, `core.data` or `core.extraction`. Starts clean.
13. **Hardcoded visuals** — migrated screens' `features/*/ui` (files named `*Previews.kt` exempt) must not contain `Color(0x...)` or numeric `.dp`/`.sp` literals; take values from `NotificappTheme.tokens`. Starts clean.
14. **No `core/ui/components`** — the package was dissolved; no file may exist under `core/ui/components` and no main/test/androidTest file may import it. Put domain-free visuals in `core/designsystem/component`, domain-aware shared UI in `core/ui/{app,rule,mapping,text}`. Starts clean.
15. **No repositories in feature UI** — `features/*/ui/**` (screens, Activities, composables) must not import `domain.repository`; read and write data through the ViewModel (MVI). Starts clean.

All fifteen rules start clean: `config/architecture/baseline.txt` is empty. It stays as a shrink-only escape hatch (never add entries except for intentionally accepted debt called out in the PR description); the build fails on any violation not in the baseline.

Not every audit finding is a mechanical rule — regex recompilation on hot paths (PERF-001/002) and N+1 DAO fan-out (PERF-008, DATA-01/03/05) need real data-flow analysis; a naive text-matching rule would be too fragile. Those stay as manual review checklist items in `.claude/commands/review-pr.md`.

## Error Handling & Privacy

- **Errors**: sealed failures in `core/common/Failure.kt` (ADR 006); repositories return `Result<T>` and never throw to ViewModels; user-facing messages via `UiText`; log with Timber; handle malformed notifications / invalid rules gracefully.
- **Privacy**: local-first (no cloud sync in MVP); user selects monitored apps; the database is always SQLCipher-encrypted (passphrase generated once, held by an Android KeyStore AES-GCM key); no telemetry without opt-in; user can export their data anytime. **Never commit** keystores, API keys, or `local.properties`.

## Code Location Map

| Type | Location |
|------|----------|
| Product roadmap | `docs/roadmap.md` |
| Common patterns (new screen/repo/extraction method/action) | `docs/guides/common-patterns.md` |
| Navigation setup guide | `docs/guides/navigation-guide.md` |
| Behavior specs | `docs/specs/[area]/spec.md` |
| In-progress task plans (ODD, local) | `odd/tasks/YYYYMMDD-[feature].md` |
| Architecture Decisions | `docs/adr/00N-title.md` |
| Domain models / repository interfaces | `.../domain/model/`, `.../domain/repository/` |
| Repository implementations | `.../core/data/repository/` |
| Room entities / DAOs / mappers | `.../core/data/local/` |
| Extraction engine | `.../core/extraction/` |
| Notification processing pipeline / service | `.../core/notification/`, `.../features/notification/` |
| MVI base classes / navigation | `.../core/ui/mvi/`, `.../core/ui/navigation/` |
| Design tokens / theme / domain-free components | `.../core/designsystem/theme/`, `.../core/designsystem/component/` |
| Domain-aware shared UI (app picker, rule cards/summary, text mappings) | `.../core/ui/app/`, `.../core/ui/rule/`, `.../core/ui/mapping/`, `.../core/ui/text/` |
| Feature screens / ViewModels / contracts | `.../features/[feature]/` |
| Hilt modules | `.../core/di/` |
| Feature strings | `app/src/main/res/values/strings.xml` |
| Architecture Check rules / baseline | `buildSrc/src/main/kotlin/architecture-check.gradle.kts`, `config/architecture/baseline.txt` |
