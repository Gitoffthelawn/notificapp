---
paths:
  - "app/src/main/kotlin/dev/gaferneira/notificapp/features/**"
  - "app/src/main/kotlin/dev/gaferneira/notificapp/core/ui/**"
  - "app/src/main/kotlin/dev/gaferneira/notificapp/core/designsystem/**"
  - "app/src/main/res/**"
---

# Presentation layer

## MVI (ADR 001, ADR 002; full example: `docs/ARCHITECTURE.md` — "MVI Pattern")
- ViewModels extend `MviViewModel` (`core/ui/mvi`): `StateFlow<UiState>`, immutable state via `copy()`, one source of truth per screen.
- Events live in the feature's Contract (`features/<name>/contract/`) and are handled in `onEvent()`.
- One-off effects go through `sendEffect()` and are collected with `CollectOneOffEffects` — never a raw `viewModel.effect.collect { }`.
- Screens, Activities and composables reach data only through a ViewModel — never a repository or DAO.

## Composables and design system (ADR 017)
- Composables take `modifier: Modifier = Modifier` first; `@Preview` for light + dark, wrapped in `NotificappTheme`.
- State via `collectAsStateWithLifecycle()`.
- Domain-free shared visuals (cards, badges, pills, indicators, charts) live in `core/designsystem/component/`; domain-aware shared UI in `core/ui/{app,rule,mapping,text}` (`core/ui/components` no longer exists). See `docs/guides/common-patterns.md` — "Adding a Shared UI Component".
- Style with the Compose Styles API (`core/designsystem/theme/Styles.kt` + `NotificappTokens`). Tokens (colors from the app icon, type, spacing, radius) live only in `core/designsystem/theme`; there is no dynamic color. No `.copy(alpha = …)` tonal colors, `Color(0x…)` or numeric `.dp`/`.sp` in screens; hardcoded shapes are a review convention. Material `Button`/`Card`/`TextField` don't support `Style` yet and keep their `MaterialTheme.colorScheme` params.
- Rule-editor action sheets get a ViewModel scoped to the editor entry, and their `LaunchedEffect` re-sends `Initialize` after a rotation. `Initialize` must ignore a repeat with the same arguments and reset only after Confirm or Dismiss, or a rotation wipes the user's unsaved edits.

## Strings (ADR 014)
- User-facing text comes from `stringResource` (messages built in ViewModels, including errors, as `UiText`); add every string to `values/strings.xml` and `values-es/strings.xml` — `docs/guides/common-patterns.md` — "Adding/Translating a User-Facing String".

## Navigation (ADR 007)
- New destinations go through the `Routes` factory and the custom Navigator — `docs/guides/navigation-guide.md`.
