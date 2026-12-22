# Architecture Decision Records

This folder contains the Architecture Decision Records (ADRs) for Notificapp. An ADR captures one significant architectural decision: the context that forced it, the decision itself, and its consequences — so future contributors (human or AI) understand *why* the code is shaped the way it is, not just *how*.

## Index

| ADR | Title | Summary |
|-----|-------|---------|
| [001](001-mvi-pattern.md) | MVI Pattern for UI State Management | `MviViewModel` with `StateFlow` state, effect `Channel` and a single `onEvent` entry point |
| [002](002-contract-based-state.md) | Contract-Based State Definition | State, events and effects live in each feature's `contract/` package |
| [003](003-multi-module-architecture.md) | Single Module with Module-Shaped Packages | One `:app` module; `core/`, `domain/` and `features/` packages shaped and checked like future modules |
| [004](004-hilt-dependency-injection.md) | Hilt Dependency Injection with Custom Qualifiers | Hilt modules in `core/di`, `@Binds` repositories, `@Dispatcher` qualifier |
| [005](005-repository-pattern.md) | Repository Pattern with Interface/Implementation Separation | Interfaces in `domain/repository`, `internal` implementations in `core/data` |
| [006](006-sealed-class-error-handling.md) | Sealed Class Error Handling with Failure Hierarchy | `Failure` hierarchy, `Result<T>` at repository boundaries, `UiText` for display |
| [007](007-navigation3-navigator.md) | Navigation3 with Custom Navigator | Navigation3 routes with a thin `Navigator`, `NavigationHandler` and internal effect handling |
| [008](008-injected-dispatchers.md) | Injected Coroutine Dispatchers | Dispatchers are injected via `@Dispatcher(DispatcherType.X)`, never hard-coded |
| [009](009-notification-processing-pipeline.md) | Notification Processing Pipeline as a Use Case | Thin listener service, `ProcessNotificationUseCase`, pure `RuleEngine` |
| [010](010-action-executor-multibindings.md) | Action Execution via ActionExecutor Multibindings | One executor per action type, per-action results, two-phase terminal-action plan |
| [011](011-lightweight-viewmodel.md) | Lightweight ViewModel Pattern for Flat Screens and Components | Bounded exception to full MVI for flat, effect-free components |
| [012](012-local-first-network-policy.md) | Local-First Network Policy and Distribution | Webhooks are the only egress; retry policy, no telemetry, F-Droid first |
| [013](013-alarm-foreground-service-lifecycle.md) | Foreground Service Owns Alarm Lifecycle; Executor Delegates | `AlarmService` owns the ring; the executor only initiates it |
| [014](014-internationalization-strategy.md) | Internationalization Strategy: String Resources + In-App Locale Switch | String resources, `AppCompatDelegate` locale switch, English plus Spanish |
| [015](015-database-evolution-policy.md) | Database Evolution Policy | Version 1 baseline, additive changes after release, no REPLACE, tolerant decoding |
| [016](016-user-regex-engine-re2.md) | User-Written Regex Runs on RE2/J | User patterns run on RE2/J so they cannot hang the listener |
| [017](017-design-system-package.md) | Design System Package and Icon-Derived Brand Theme | `core/designsystem` holds tokens and domain-free components; palette from the app icon, no dynamic color |
| [018](018-open-notification-mechanism.md) | Open the Notification with a Focused Activity or a One-Tap Alert | Uses the original notification tap target through the route available on the phone |

## Statuses

- **Accepted**: the decision stands and the code follows it.
- **Proposed**: under consideration; the ADR records the options and the criteria for deciding.

Every ADR describes the current design only. When a decision changes, rewrite the ADR to match; do not append history.

## Adding a new ADR

1. Copy the structure of an existing ADR: `# ADR NNN – Title`, then `## Status`, `## Context`, `## Decision`, `## Consequences` (with **Positive** and **Negative** — every decision has costs; write them down)
2. Number it sequentially (`017-...`), use a kebab-case filename
3. Add a row to the index table above
4. Reference it from code/docs where the decision applies (e.g., `docs/ARCHITECTURE.md`, KDoc comments)

Write an ADR when a decision is expensive to reverse, constrains future work, or will make someone ask "why is it done this way?" — not for routine implementation choices.
