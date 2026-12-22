# Common Patterns

Step-by-step checklists for recurring implementation tasks. Referenced from `CLAUDE.md`'s "Where to look" table — read this file when actually doing one of these tasks, not preemptively.

## Adding a New Screen

1. Create package in `features/[screenname]/` with `contract/`, `ui/`, `viewmodel/` sub-packages
2. Create Contract object with UiState, UiEvent, UiEffect sealed classes in `contract/`
3. Create ViewModel extending `MviViewModel<UiState, UiEvent, UiEffect>` in `viewmodel/`
4. Create screen Composable in `ui/`
5. Add to navigation (see `docs/guides/navigation-guide.md`)
6. Write unit tests for the ViewModel

## Adding a New Repository

1. Define interface in `domain/repository/`
2. Create implementation in `core/data/repository/`
3. Create Room entity in `core/data/local/entity/` (if needed)
4. Create DAO in `core/data/local/dao/` and mapper in `core/data/local/mapper/`
5. Bind in `core/di/RepositoryModule` using `@Binds`
6. Return `Result<T>` or sealed class
7. Add unit tests

## Adding a New Extraction Method

1. Add the method to `RuleField.ExtractionMethod` (domain model)
2. Implement in `core/extraction/FieldExtractor` (pure Kotlin, no Android imports)
3. Add tests in `app/src/test` (pure JVM, no emulator), including a realistic case in `RealNotificationExtractionTest`
4. Persist + share it: add a variant to `ExtractionMethodDto` (`core/rulesharing/dto/FieldDto.kt`, snake_case `@SerialName`) and both `when`s in `RuleWireMapper.kt` (Room storage reuses the same DTO); extend `RuleFieldMapperTest`, the golden fixture and `rule-export-v1.json`, and the table in `docs/rule-format.md`
5. Add a `MethodType` entry (with EN + ES strings) and state/events in `AddFieldContract`/`AddFieldViewModel`
6. If users should be able to arrive at the method by tapping a value in the sample, teach `core/extraction/ExtractionProposer` to propose it (add a `Reason`, build candidate methods in `manualProposals`/`smartProposals`; every proposal is auto-verified through `FieldExtractor`, so add a case to `ExtractionProposerTest`), and add it to `MethodType.AUTOMATIC` or `MethodType.MANUAL` so it appears in the grouped dropdown (the `MethodType.of` mapping and `AddFieldViewModel.withMethod` must cover it)
7. Add a config composable in `features/ruleeditor/ui/fieldconfig/` and one `when` branch in `AddFieldBottomSheet.kt`'s `AddFieldBottomSheetContent`

## Adding a New Action Type

1. Add the type to `ActionType` (domain model); keep config in `RuleAction.config` (`Map<String, String>`) with typed accessor methods. Only `SAVE_DATA` ("Extract data") uses `RuleAction.fields: List<RuleField>` — extraction fields are structured (a sealed `ExtractionMethod`) and don't belong in the string `config` map, so they're a first-class property instead; every other action type leaves `fields` empty.
2. Implement execution as an `ActionExecutor` (`domain/action/ActionExecutor.kt`) and register it in `core/di/ActionModule.kt` via `@Binds @IntoMap @ActionTypeKey(ActionType.X)` — the `ActionDispatcher` picks it up automatically; no service edits needed
3. Add a config composable in `features/ruleeditor/ui/actionconfig/` and one `when` branch in `ActionBottomSheet.kt`'s `ActionsContent` (don't grow the sheet itself, it only dispatches)
4. Record execution outcome on the `RuleExecution`

## Adding a Shared UI Component

Anything used by 2+ screens is shared; screen-specific one-offs stay inline in the screen file. Where it goes depends on whether it knows about the domain:

- **Domain-free visuals** (cards, badges, pills, indicators, charts, sheet parts: plain parameters only) go in `core/designsystem/component/`, styled with the Compose Styles API (see `OnboardingScreen.kt`'s `HighlightCard`/`PermissionToggleCard`). This package must not import `domain`, `features`, `core.ui`, `core.data` or `core.extraction` (rule `design-system-isolation`).
- **Domain-aware shared UI** (takes rules, apps, actions, etc.) goes in `core/ui/{app,rule,mapping,text}`. The old `core/ui/components` package no longer exists and rule `no-core-ui-components` blocks it.

Use `HowItWorksSection` for optional explanations in action sheets. Pass localized paragraphs and leave permission controls and warnings visible in the sheet body. The section starts collapsed and preserves its expansion state on rotation.

1. Add a `Style` default in `core/designsystem/theme/Styles.kt` (`NotificappStyles`), built from `NotificappTokens` (colors/spacing/shapes) — never a literal `Color(...).copy(alpha = ...)` or a raw `RoundedCornerShape(N.dp)`.
2. Create the composable in the right package above, taking `style: Style = Style` and applying it via `Modifier.styleable(styleState, NotificappStyles.xStyle then style)` (or the component's built-in `style` param if one exists).
3. Only fall back to a plain `Modifier`/`Surface` color/shape param for actual Material components (`Button`, `Card`, `TextField`) — Material doesn't support `Style` yet, so leave those as-is.
4. `./gradlew architectureCheck` enforces this: a `.copy(alpha = ...)` inside `core/designsystem/component/*` or `core/ui/**` fails the build (rule `design-system-styling`, `config/architecture/baseline.txt`).

## Adding/Translating a User-Facing String

Every user-facing string goes through `strings.xml`, never a literal in a Composable (ADR 014). `OnboardingScreen` and its supporting files (`FirstStepContent.kt`, `PermissionExplanationContent.kt`, `OnboardingHighlight.kt`) are the reference implementation — copy their pattern for other screens.

1. Add the key to `app/src/main/res/values/strings.xml`, feature-prefixed snake_case (e.g. `onboarding_get_started`, `settings_language_title`), grouped under that feature's `<!-- Comment -->` section.
2. Add the same key with a Spanish translation to `app/src/main/res/values-es/strings.xml`. Both files change in the same PR — never add a key to only one. `StringResourceParityTest` fails if a key, placeholder or plural form is missing in Spanish.
3. Use `stringResource(R.string.x)` in the Composable. Use positional format specifiers (`%1$s`, `%1$d`) instead of concatenation if the string needs interpolation — word order differs between English and Spanish. Use `<plurals>`/`quantityString` for anything plural-sensitive.
4. For a data class holding UI copy outside a Composable (e.g. `OnboardingHighlight`), store `@StringRes Int` fields, not `String`, and resolve them with `stringResource(...)` at the point they're rendered.
5. Exceptions that stay as Kotlin literals, not resources: brand wordmarks/logos, and values meant to look like literal identifiers (e.g. an illustrative package name like `com.bank.app`).
6. Text produced in ViewModels or other non-composable code is a `UiText` (see `core/ui/UiText.kt`), resolved with `asString()` in the UI.

## Adding a New Screen (Spec + PR Workflow)

1. Write or update the behavior spec: `docs/specs/[area]/spec.md` (format in `docs/specs/README.md`)
2. For multi-step work, plan it as an ODD task doc in `odd/tasks/YYYYMMDD-[feature].md` (local, gitignored; date the doc is created)
3. Implement task by task, test-first where a deterministic test exists
4. Validate: confirm every scenario in the spec has a test and an implementation
5. Update `docs/capabilities.md` (new screen) and open a PR that includes the spec diff
