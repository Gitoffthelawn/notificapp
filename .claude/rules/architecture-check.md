---
paths:
  - "app/src/main/kotlin/**"
  - "buildSrc/**"
  - "config/**"
---

# Static analysis: architectureCheck and Detekt

## Architecture Check (`./gradlew architectureCheck`)
Fifteen regex rules Detekt can't express, in `buildSrc/src/main/kotlin/architecture-check.gradle.kts` (each rule's comment there has the full scope and opt-outs). Runs as part of `check`; a failure names the rule and `file:line`. `config/architecture/baseline.txt` is empty and shrink-only — never add entries except for intentionally accepted debt called out in the PR description.

| # | Rule | Forbids |
|---|------|---------|
| 1 | visibility | non-`internal` repository impls, DAOs, entities, mappers in `core/data` |
| 2 | dispatcher (ADR 008) | `Dispatchers.IO/Default/Main` outside `core/di/DispatchersModule.kt` |
| 3 | effect-collect | raw `viewModel.effect.collect { }` — use `CollectOneOffEffects` |
| 4 | platform-static | `PackageManager` / `Settings.Secure` in ViewModels or `domain/**` |
| 5 | domain-purity | `domain/**` importing `features/**` |
| 6 | raw-exception-leak (ADR 006) | `Result.failure(...)` in `core/data` — map to `Failure` |
| 7 | contract-purity | a feature `contract/` importing `core.extraction` |
| 8 | design-system-styling | `.copy(alpha = …)` tonal colors in `core/designsystem/component`, `core/ui` |
| 9 | hardcoded-string (ADR 014) | prose literals in the listed `features/*/ui` dirs, `core/ui`, `core/designsystem`; `@Preview` functions, `*Previews.kt` and private preview helpers (`private fun …Preview(`/`…PreviewContent(`, `private val preview…`) exempt (opt out: `// i18n-ignore: reason`) |
| 10 | core-no-features | `core/**` importing `features/**` (`core/di` exempt) |
| 11 | no-replace-on-conflict (ADR 015) | `OnConflictStrategy.REPLACE` in DAOs — use `@Upsert` (opt out: `// replace-ok: reason`) |
| 12 | design-system-isolation (ADR 017) | `core/designsystem` importing `domain`, `features`, `core.ui/data/extraction` |
| 13 | hardcoded-visuals | `Color(0x…)`, numeric `.dp`/`.sp` in migrated `features/*/ui` — use tokens |
| 14 | no-core-ui-components | anything under or importing the dissolved `core/ui/components` |
| 15 | ui-no-repository | `features/*/ui` importing `domain.repository` — go through the ViewModel |

Not every audit finding is a mechanical rule — regex recompilation on hot paths (PERF-001/002) and N+1 DAO fan-out (PERF-008, DATA-01/03/05) need data-flow analysis; they stay as review checklist items in `docs/guides/review-checklist.md`.

## Detekt (`./gradlew detekt`)
Complexity/size checks (`LongMethod`, `LongParameterList`, `CyclomaticComplexMethod`) on top of the default ruleset. Pre-existing debt is grandfathered in `config/detekt/baseline.xml` — new code must pass clean.

**Boy-scout baseline policy (TD-16):** when a change meaningfully touches a file with baseline entries, fix them in the same PR and regenerate (`./gradlew detektBaseline`) — the count must go *down*. Never regenerate to *add* entries except for intentionally accepted debt called out in the PR description.
