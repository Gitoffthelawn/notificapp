# Notificapp - Agent Guidelines

Open-source Android notification automation: rules that act on notifications (dismiss, snooze, alerts) and extract structured data, entirely on-device. Kotlin, Jetpack Compose + Material 3, Hilt, Navigation3 (custom Navigator), Room + SQLCipher, MVI. Single `app` module, package root `dev.gaferneira.notificapp`, split into `domain/` (pure Kotlin models + repository interfaces), `core/` (data, extraction, notification pipeline, ui, designsystem, di) and `features/<name>/{contract,ui,viewmodel}`.

Area-specific rules live in `.claude/rules/` and load when you touch matching files (data layer, presentation, pure-Kotlin core, testing, static analysis). Other agents: read the matching file there before editing that area.

## Released app: compatibility is mandatory

v1 is public (F-Droid); installed users have real data and exported rules. [ADR 015](docs/adr/015-database-evolution-policy.md) applies to every change:
- Room entity changes bump the schema version and ship a tested migration; never destructive migration outside debug.
- Rules exported from v1, backup v1 and persisted condition payloads must keep importing/restoring/decoding (frozen fixtures under `app/src/test/resources/`).

## Architecture guardrails

- Dependencies flow `features → domain/core`; `core` never imports `features` (except `core/di`), `domain` never imports either. `domain/**` and `core/extraction` are pure Kotlin.
- MVI: screens talk only to their ViewModel; one-off effects via `CollectOneOffEffects`.
- Repositories return `Result<T>` mapped to `core/common/Failure.kt` (ADR 006) and never throw to ViewModels.
- Inject dispatchers with `@Dispatcher(DispatcherType.X)` (ADR 008); never `Dispatchers.*` directly.
- Privacy: local-first, no telemetry without opt-in. **Never commit** keystores, API keys or `local.properties`.

## Where to look

Read the relevant doc **before** working in that area.

| I need to... | Reference |
|--------------|-----------|
| Layers, MVI, extraction pipeline, coding standards | `docs/ARCHITECTURE.md` |
| Architecture decisions | `docs/adr/` (index `docs/adr/README.md`) |
| Product direction, known debt, out of scope | `docs/roadmap.md` |
| Feature map (conditions, extraction methods, actions, screens) | `docs/capabilities.md` — **keep in sync** |
| Behavior specs | `docs/specs/<area>/spec.md` — **keep in sync**; workflow in `docs/specs/README.md` |
| Add a screen / repository / extraction method / action / shared UI component / string | `docs/guides/common-patterns.md` |
| Navigation | `docs/guides/navigation-guide.md` |
| Tests, screenshots, E2E checks | `docs/release/qa-automation.md` |
| Branch, stack, review, squash-merge | `docs/guides/git-workflow.md` · review: `/review-pr [base]`, checklist `docs/guides/review-checklist.md` |
| Release | `docs/RELEASING.md` (`scripts/release.sh`, version in `version.properties`) |

## Keep docs in sync (same PR)

- A behavior change updates the affected `docs/specs/<area>/spec.md` (no delta specs, no archive step).
- Touching `domain/model/RuleCondition.kt`, `RuleField.ExtractionMethod`, `RuleAction`/`ActionType`, or adding/removing a screen under `features/*` updates `docs/capabilities.md`.
- Larger work is planned with ODD in `odd/tasks/YYYYMMDD-<feature>.md` (gitignored; date the doc is created); Engram mirror topic `odd/YYYYMMDD-<feature>/tasks`. Older docs keep their names.

## Verifying changes

- **Gates**: `./gradlew spotlessApply detekt architectureCheck test` (CI runs them via `check`; no pre-commit hook). An `androidTest` change also needs `./gradlew compileDebugAndroidTestKotlin`.
- **E2E** (emulator only): on branches run `scripts/qa-e2e.sh --changed [base]`, use `--repeat 3` only for new or changed checks, and run the full suite once on `main` per batch of merges. Artifacts are in `build/e2e/`.
- **A failing E2E step**: prove the app side by hand before changing app code — the `e2e-debug` skill.
- **Git worktrees** need `local.properties` copied in (untracked; the build fails without it).
- **Branches**: one concern per branch, squash-merged to `main`; stacked branches are reviewed against their parent and rebased with `--onto` after it merges.

## Keep agent tooling current

After a long iteration (several branches, a compaction, repeated corrections or a debugging detour), offer a retro with the `agent-retro` skill: turn what cost time into a check, a rule, a skill or a doc — and remove guidance that turned out stale.
