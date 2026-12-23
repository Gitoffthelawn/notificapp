# Notificapp Architecture

## Overview

Notificapp is an open-source notification automation app for Android: users create rules that match notifications and trigger actions — dismiss, snooze, alerts, webhook delivery — entirely on-device.

Its flagship action is built around one core idea: **Notifications are often the only data interface an app exposes.** Extraction rules pull structured fields out of notification text and build a personal, local dataset — the capability that differentiates Notificapp from every other notification tool. See `docs/roadmap.md` for product positioning and phases.

### Key Principles

- **Local-first**
- **Rules created from real notifications**
- **Non-technical friendly UI**
- **Open and extensible extraction engine**

## Architecture Pattern: MVI (Model-View-Intent)

### What is MVI?

MVI stands for Model-View-Intent and provides unidirectional data flow:

- **Model**: Represents the state of the UI
- **View**: Displays the state and sends user intents
- **Intent**: Represents user actions or events

### Data Flow

```
User Action → Intent → ViewModel → State Update → UI Update
```

### Why MVI for Notificapp?

The MVI pattern is ideal for Notificapp's screens:

- **Inbox**: List of notifications with filtering/search state
- **Rule Editor**: Complex form state for extraction rule creation
- **Rules**: Manage user-defined extraction rules
- **Settings**: Configure app permissions and preferences
- **Insights** (Data tab): dashboard of period stats (7/30 days) backed by `InsightsRepository`; drills down to the **Data Browser** (pushed route `Screen.DataBrowser(ruleId)`): filterable, sortable, searchable list of extracted data with CSV/JSON export

### Implementation Guidelines

1. **State Management**
    - Use `StateFlow` for UI state
    - Keep state immutable (use data classes with `copy()`)
    - Single source of truth for each screen state
    - Use sealed classes for representing different states (Loading, Success, Error)

2. **Intent Handling**
    - Define intents as sealed interface/class
    - Handle all intents in ViewModel
    - Process intents sequentially

3. **ViewModel Structure**
   ```kotlin
   class ExampleViewModel @Inject constructor(
       private val repository: Repository
   ) : MviViewModel<ExampleUiState, ExampleEvent, ExampleEffect>(ExampleUiState()) {
       
       override fun onEvent(event: ExampleEvent) {
           when (event) {
               is ExampleEvent.LoadData -> loadData()
               is ExampleEvent.UpdateData -> updateData(event.data)
           }
       }
   }
   ```

## Project Structure

### Current Structure (Monolithic)

Notificapp currently uses a **single-module (monolithic) structure** for rapid MVP development. The codebase is organized as **feature-first** with shared infrastructure in a `core/` package, designed to be easily extracted into separate modules when the project grows.

```
app/src/main/kotlin/dev/gaferneira/notificapp/
├── MainActivity.kt, MainViewModel.kt, MyApplication.kt
├── core/
│   ├── backup/                # Backup container, encrypted by default (BackupCrypto, BackupFileStore, BackupFailure)
│   ├── common/                # Shared types (Failure, BlockedPackages, ContentHasher, DebugNotificationSources)
│   ├── crash/                 # Local crash report (CrashReportHandler, CrashReportFormatter, FileCrashReportStore)
│   ├── data/                  # Data layer (persistence, Room, DataStore)
│   │   ├── backup/            # BackupArchive (what a backup contains)
│   │   ├── export/            # CSV/JSON serializers for the data export
│   │   ├── local/             # AppDatabase, converters, DAOs, entities, mappers, migration/, security/
│   │   │                      # (KeyStore-backed SQLCipher passphrase)
│   │   ├── preferences/       # DataStore-backed user preferences
│   │   └── repository/        # Repository implementations (one *Impl per domain/repository interface,
│   │                          # plus InstalledAppsRepositoryImpl, RuleTemplateRepositoryImpl)
│   ├── di/                    # Dependency injection modules (Hilt)
│   ├── extraction/            # Core extraction engine (pure Kotlin, no Android deps)
│   │   ├── RuleEngine         # Pure evaluate(notification, rules) -> List<RuleMatch>; no I/O
│   │   ├── RuleMatcher        # Pattern matching logic (pure Kotlin)
│   │   ├── FieldExtractor     # Field extraction with patterns (pure Kotlin)
│   │   └── UserRegex, Smart*Detector, FieldSuggester, ExtractionPreviewer, ...
│   ├── network/               # Webhook HTTP clients (WebhookDeliveryClient, WebhookTestClient), LocalNetworkAccess impl
│   ├── notification/          # NotificationNormalizer, NotificationDeduplicator, ProcessNotificationUseCase,
│   │   │                      # retention/clear use cases, RecurringNotificationSuggester
│   │   └── action/            # ActionDispatcher, ActionPlan, per-type ActionExecutors, webhook delivery workers, alarm/
│   ├── rulesharing/           # Rule import/export (RuleJsonCodec, DTOs, RuleTemplates); pure Kotlin
│   └── ui/                    # Shared UI layer
│       ├── components/        # Shared visual primitives (cards, badges, pills, charts)
│       ├── mvi/               # Base MVI classes (MviViewModel, CollectOneOffEffects)
│       ├── navigation/        # Navigation (Screen, Routes, Navigator, NavigationHandler)
│       ├── mapping/, text/    # Shared UI mappings and display text
│       ├── theme/             # Material 3 theme, tokens, component styles
│       └── locale/, coil/, messaging/, utils/
├── domain/
│   ├── action/                # ActionExecutor, WebhookRetryScheduler
│   ├── model/                 # Domain models (Notification, Rule, RuleAction, RuleExecution, ActionOutcome,
│   │                          # Webhook, Insights, preferences, etc.)
│   ├── network/               # LocalNetworkAccess
│   └── repository/            # Repository interfaces: Backup, DataBrowser, Insights, InstalledApps,
│                              # Notification, RuleExecution, Rule, RuleTemplate, SelectedApp, StorageStats,
│                              # SuggestionDismissal, UserPreferences, WebhookDelivery, Webhook
├── features/                  # Feature screens (one package per screen/feature)
│   ├── alarm/                 # Full-screen alarm UI
│   ├── appselection/          # App selection screen
│   ├── backup/                # Backup & restore screen
│   ├── databrowser/           # Extracted data browser and export
│   ├── home/                  # Home dashboard
│   ├── inbox/                 # Inbox screen - list of notifications
│   ├── insights/              # Insights dashboard (Data tab)
│   ├── notification/          # NotificappListenerService, RawNotificationReader, MonitoringTileService
│   │                          # (the Android-facing boundary)
│   ├── notificationdetail/    # Notification detail screen
│   ├── onboarding/            # Onboarding screen
│   ├── ruledetails/           # Rule details and statistics
│   ├── ruleeditor/            # Rule editor screen with UI components
│   ├── rules/                 # Rules management screen
│   ├── ruletemplates/         # Starter rule templates
│   ├── settings/              # Settings screen
│   └── webhook/               # Webhook library and editor
└── util/                      # Miscellaneous utilities
```

### Package Dependencies

```
features → domain (models + repository interfaces)
features → core/ui (MVI base, navigation)
features → core/* pure-Kotlin services (core/extraction's RuleEngine, core/rulesharing's RuleJsonCodec - Android-free, no core/data/domain.repository imports of their own)
core/data → domain (repository implementations)
core/extraction → domain (RuleEngine, RuleMatcher, FieldExtractor)
core/notification → core/extraction (notification processing)
```

**Rules:**
- Features depend on domain models, repository interfaces, core/ui, and pure-Kotlin `core/*` services (e.g. `RuleEditorViewModel` → `RuleEngine` for backtesting, `RulesViewModel` → `RuleJsonCodec` for import/export) — never on `core/data` (DAOs/entities) or Android-facing `core/notification` internals directly
- `core/**` never imports `features/**` (enforced by `architectureCheck` rule `core-no-features`; `core/di` Hilt modules are the exempt composition root)
- core/data implements domain repository interfaces
- core/extraction and core/rulesharing are pure Kotlin with no Android dependencies
- No circular dependencies between packages

### Future Modularization Path

When the project grows, packages can be extracted into modules:

```
:app                          # Main application
├── :core:model              # Domain models (pure Kotlin)
├── :core:data               # Data layer
├── :core:extraction         # Extraction engine (reusable, testable)
├── :core:notification       # Android notification APIs
├── :core:ui                 # MVI base, navigation, theme
├── :feature:inbox           # Inbox screen
├── :feature:ruleeditor      # Rule editor screen
├── :feature:rules           # Rules management screen
├── :feature:notificationdetail  # Notification detail screen
├── :feature:appselection    # App selection screen
├── :feature:onboarding      # Onboarding screen
└── :feature:settings        # Settings screen
```

This approach allows the extraction engine to be reused in other contexts (e.g., server-side processing, desktop apps) since it has no Android dependencies.

## Core Data Flow: Notification to Structured Event

The heart of Notificapp is the extraction pipeline that transforms raw notifications into structured data.

### Pipeline Overview

```mermaid
flowchart LR
    subgraph Android["Android System"]
        Notif[Notification]
    end
    
    subgraph Processing["Processing & Storage"]
        Listener[NotificappListenerService]
        Normalizer[NotificationNormalizer]
        UseCase[ProcessNotificationUseCase]
        Dedup[NotificationDeduplicator]
        RuleEngine[RuleEngine]
        Dispatcher[ActionDispatcher]
        NotifRepo[(NotificationRepository)]
        ExecRepo[(RuleExecutionRepository)]
    end
    
    subgraph UI["UI Screens"]
        Inbox[InboxScreen]
        Detail[NotificationDetailScreen]
        RuleEditor[RuleEditorScreen]
    end
    
    Notif -->|posts| Listener
    Listener -->|enabled app?| Normalizer
    Normalizer -->|normalize| UseCase
    UseCase -->|is new?| Dedup
    UseCase -->|persist| NotifRepo
    UseCase -->|evaluate| RuleEngine
    UseCase -->|execute actions| Dispatcher
    UseCase -->|save execution + outcomes| ExecRepo
    Dispatcher -->|dismiss/snooze| Listener
    
    Inbox -.->|query| NotifRepo
    Detail -.->|query| ExecRepo
    RuleEditor -.->|load sample notification| NotifRepo
```

### Step-by-Step Flow

1. **Capture**: `NotificationListenerService` receives notification from Android system; filters (enabled app, has content, not system ongoing, not too old)
2. **Normalize**: `StatusBarNotification.toRawData()` reads the Android-specific fields into a plain `RawNotificationData`, then pure-Kotlin `NotificationNormalizer` transforms it into the domain `Notification` model
3. **Process**: the service delegates the normalized notification to `ProcessNotificationUseCase`, which owns the rest of the pipeline
4. **Deduplicate**: `NotificationDeduplicator` checks for duplicates (same content within time window)
5. **Persist**: `NotificationRepository` saves new notification to database
6. **Match & Extract**: `RuleEngine.evaluate(notification, rules)` (rules loaded via `RuleRepository`) returns pure `RuleMatch` results — `RuleMatcher` checks conditions, `FieldExtractor` extracts fields; no I/O in this step
7. **Execute Actions**: `ActionDispatcher` runs each matched rule's actions through the `ActionExecutor` registered for its `ActionType` (Hilt multibindings), recording a per-action `ActionOutcome` (`SUCCESS`/`FAILED`/`SKIPPED`/`SUPPRESSED`). Execution is planned by the pure `ActionPlan`: first every rule's actions that need the notification live, then one mute, then every rule's other enabled non-terminal actions, and last at most one terminal action (dismiss or snooze; the first dismiss in match order wins, else the first snooze), and every other enabled terminal action is recorded as `SUPPRESSED` without executing. With a terminal action the mute runs after it, and only if the notification is still visible. A mute suppresses notification effects and snoozes the notification for 500 ms (neither is enough alone); the repost is consumed like a snooze release. Dismiss/snooze/mute reach the live listener via the narrow `SystemNotificationController` interface
8. **Save**: `ProcessNotificationUseCase` saves `RuleExecution` (with a per-action `ActionResult` snapshot: id, type, outcome and an optional stable `reason` code such as `superseded_by_dismiss` or `superseded_by_snooze`, stored as the tolerantly decoded `action_results` JSON column per ADR 015) and `ExtractedFieldValue` rows via `RuleExecutionRepository`, transactionally
9. **Display**: UI screens query repositories to show notifications, rules, and execution results (including per-action outcome glyphs in Notification Detail)

### Design Rationale

**Separation of Concerns:**
- `features/notification` package handles Android-specific APIs only (`NotificappListenerService`, `RawNotificationReader`'s `StatusBarNotification.toRawData()`/`PackageManager.resolveAppName()`); `core/notification` holds `NotificationNormalizer`, `NotificationDeduplicator`, and pipeline orchestration (`ProcessNotificationUseCase`, `ActionDispatcher`, per-action `ActionExecutor`s), which is reused by `features/notificationdetail` and is pure Kotlin aside from the `SystemNotificationController` boundary
- `NotificationNormalizer` takes a plain `RawNotificationData` (no Android imports) and is unit-tested on the JVM; only the thin `RawNotificationReader` extension functions touch `StatusBarNotification`/`PackageManager` directly
- `core/extraction` contains `RuleEngine`, `RuleMatcher`, `FieldExtractor` — pure Kotlin, no Android or persistence dependencies
- `domain` models are the contract between layers

**Testability:**
- `RuleMatcher`, `FieldExtractor`, and `RuleEngine` are pure Kotlin with no Android dependencies — unit tested with mock data, no emulator
- `ProcessNotificationUseCase` and `ActionDispatcher` are unit tested with fake repositories/executors
- Rules can be tested against historical notification data without emulator (enables future backtesting)
- Action execution behind the `ActionExecutor` interface allows testing without system dependencies

## Tech Stack

### UI Layer

- **Jetpack Compose**: Declarative UI framework
- **Material 3**: Design system and components
- **Navigation3** (`androidx.navigation3`): Type-safe navigation with custom Navigator (see ADR 007 and "Navigation" section below)
- **Accompanist**: System UI controller, permissions

### Architecture Components

- **ViewModel**: Lifecycle-aware state management
- **Lifecycle**: Lifecycle-aware components
- **StateFlow/Flow**: Reactive data streams
- **DataStore**: Preferences (notification access settings, selected apps)

### Dependency Injection

- **Hilt**: Dependency injection framework
- Constructor injection throughout
- Appropriate scoping: `@Singleton`, `@ViewModelScoped`

### Data Layer

- **Room** + **SQLCipher**: Local, always-encrypted database for notifications, rules and executions
- **Kotlin Serialization**: JSON for rule definitions and export

### Asynchronous Programming

- **Kotlin Coroutines**: Asynchronous programming
- **Flow**: Reactive streams for real-time notification updates
- **Dispatchers**: IO, Main, Default (always inject for testability)

### Testing

- **JUnit 5**: Testing framework
- **Kotest**: Assertions and matchers
- **MockK**: Mocking framework
- **Turbine**: Flow testing
- **Robolectric**: Android-framework tests on the JVM (JUnit 4 runner via the Vintage engine), used for WorkManager, alarm and `PackageManager`-backed code

*Note: 2,300+ unit tests (150+ test files) run against these frameworks, covering the extraction engine, `ProcessNotificationUseCase`, action executors, webhook delivery, backup/restore, CSV/JSON export, repositories, mappers, and the ViewModels of the feature screens; remaining gaps are mostly instrumented/UI tests.*

### Other

- **Timber**: Logging
- **Spotless**: Code formatting

## Clean Architecture Layers

### 1. Presentation Layer (`features/` + `core/ui`)

**Responsibilities:**

- Display UI using Jetpack Compose
- Handle user interactions (create rule, test rule, filter notifications, etc.)
- Observe ViewModel state
- Navigate between screens

**Components:**

- Composable functions organized by feature, one package per screen under `features/` (appselection, backup, databrowser, home, inbox, insights, notificationdetail, onboarding, ruledetails, ruleeditor, rules, ruletemplates, settings, webhook, alarm)
- A ViewModel per screen (e.g. `InboxViewModel`, `RuleEditorViewModel`, `SettingsViewModel`, `InsightsViewModel`)
- UI state classes and contracts (UiState, UiEvent, UiEffect per screen)
- Base MVI classes in `core/ui/mvi` (MviViewModel, CollectOneOffEffects)
- Navigation infrastructure in `core/ui/navigation` (Screen, Routes, Navigator, NavigationHandler)

**Rules:**

- No business logic
- No direct data access - only through repositories
- Observe state via StateFlow
- Send intents to ViewModel

### 2. Domain Layer (`domain` package)

**Responsibilities:**

- Define core business concepts
- Repository interfaces (contracts)
- Domain models

**Key Domain Models:**

```kotlin
// Captured notification, normalized from Android's StatusBarNotification
data class Notification(
    val id: String,
    val packageName: String,
    val appName: String,
    val title: String?,
    val content: String?,
    val rawContent: String,
    val timestamp: Long,
    val isProcessed: Boolean = false,
    val appliedRulesCount: Int = 0,
    val sbnKey: String? = null,
    val utcOffsetMinutes: Int, // device zone offset at capture time, for local-time conditions and insights
)

// User-defined rule (the wire format for import/export is separate: core/rulesharing/dto)
@Immutable
data class Rule(
    val id: String,
    val name: String,
    val description: String?,
    val category: String? = null,
    val isActive: Boolean = true,
    val isDryRun: Boolean = false, // matches are logged but no actions execute
    val deleteRawContentAfterExtraction: Boolean = false, // scrub the notification's free text after extraction
    val targetApps: ImmutableList<AppInfo>? = null, // null = applies to all apps
    val isIncludeMode: Boolean = true, // true: targetApps is an include-list; false: an exclude-list
    val conditionLogic: ConditionCombinator = ConditionCombinator.ALL, // ALL = AND, ANY = OR
    val conditions: ImmutableList<RuleCondition> = persistentListOf(),
    val actions: ImmutableList<RuleAction> = persistentListOf(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
// Extraction fields are not on Rule: they live on the SAVE_DATA RuleAction (RuleAction.fields);
// read them with Rule.saveDataFields().

// One record per rule match against a notification
data class RuleExecution(
    val id: String,
    val notificationId: String?, // null once retention removed the notification (the execution is kept)
    val ruleId: String?, // null once the rule was deleted (history is kept)
    val ruleName: String, // snapshot of the rule's name at execution time
    val packageName: String = "", // snapshots of the source app / capture time, so history never needs the notification row
    val appName: String = "",
    val notificationTimestamp: Long = 0L,
    val notificationUtcOffsetMinutes: Int = 0,
    // Snapshot of each enabled action at execution time; stored as the `action_results` JSON column
    val actionResults: List<ActionResult> = emptyList(), // ActionResult(actionId, type, outcome?, reason?)
    val extractedValues: List<ExtractedFieldValue> = emptyList(), // loaded from extracted_field_values (Room @Relation)
    val wasDryRun: Boolean = false, // snapshot of the rule's dry-run flag at match time
    val createdAt: Long = System.currentTimeMillis(),
)

// Typed extracted value (one row per field per execution) - the single source of extracted data.
// fieldName/fieldType are snapshots, so a value stays readable after its field is removed.
data class ExtractedFieldValue(
    val id: String,
    val ruleExecutionId: String,
    val ruleFieldId: String?, // null once the field was removed
    val fieldName: String,
    val fieldType: RuleField.FieldType,
    val valueText: String?,
    val valueNumber: Double?,
    val valueDate: java.time.LocalDate?,
    val unit: String?, // ISO 4217 for CURRENCY, free-form for NUMBER ("km", "%"), null otherwise (column value_unit)
)
```

**Rules:**

- Platform-independent (pure Kotlin)
- No Android framework dependencies
- Immutable data classes

### 3. Data Layer (`core/data`)

**Responsibilities:**

- Data persistence
- Repository implementations
- Database access
- User preferences storage

**Components:**

- Repository implementations, one per interface in `domain/repository` (Notification, Rule, RuleExecution, SelectedApp, UserPreferences, Webhook, WebhookDelivery, DataBrowser, Insights, InstalledApps, RuleTemplate, StorageStats, SuggestionDismissal, Backup). `RuleExecutionRepository` wraps `RuleExecutionDao`/`ExtractedFieldValueDao`/`NotificationDao` writes in a single transaction
- Room database with 14 entities (NotificationEntity, RuleEntity, RuleConditionEntity, RuleFieldEntity, RuleActionEntity, RuleTargetAppEntity, RuleExecutionEntity, ExtractedFieldValueEntity, SelectedAppEntity, WebhookEntity, WebhookDeliveryEntity, SuggestionDismissalEntity, plus NotificationFtsEntity and ExtractedFieldValueFtsEntity backing full-text search). The database is always SQLCipher-encrypted: the passphrase is generated once and stored encrypted by an Android KeyStore AES-GCM key (`core/data/local/security`)
- DAOs for each entity
- Mappers from entities to domain models
- DataStore for user preferences (notification access settings, selected apps)

**Rules:**

- Implement repository interfaces defined in domain layer
- Map database entities to domain models
- Handle errors gracefully by returning `Result<T>` or sealed `DataResult`
- Provide reactive streams (Flow)
- **History outlives rules**: `rule_executions.rule_id` and `extracted_field_values.rule_field_id` are nullable with `ON DELETE SET NULL`; `rule_executions.notification_id` is likewise nullable `ON DELETE SET NULL`, so retention removes only the raw notification and captured data stays until the user deletes it (explicit deletes remove executions in code, in one transaction). Each row snapshots what the UI needs (`rule_executions.rule_name`, `package_name`, `app_name`, `notification_timestamp`, `notification_utc_offset_minutes`, `extracted_field_values.field_name` / `field_type`), so queries that read history never need the notification row (title/content previews `LEFT JOIN notifications`) and `LEFT JOIN rules` / `rule_fields` and `COALESCE` to the snapshot (live name wins while the rule/field exists), and field-type filters read the snapshot `field_type`. Per-rule queries (stats, quiet rules) stay on the plain `rule_id`. UI must treat a null `ruleId` as "deleted": show the snapshot name, no navigation to the rule.

**Schema evolution:** the current Room schema is version 3 (`app/schemas/**/3.json`). The 1 → 2 auto-migration adds `notifications.action_buttons` as JSON text with a default of `[]`; 2 → 3 adds the nullable `notifications.category` (null = captured before it was stored). Version 1 remains the exported baseline (`app/schemas/**/1.json`), and later changes must be additive, migrated (`@AutoMigration` or a tested `Migration`), and never use `OnConflictStrategy.REPLACE` on tables with cascade children. See [ADR 015](adr/015-database-evolution-policy.md).

### 4. Extraction Layer (`core/extraction`)

**Responsibilities:**

- Match notifications against rules
- Extract structured fields from text
- Orchestrate rule processing

**Components:**

- `RuleMatcher`: Checks if a notification matches rule conditions (pure Kotlin)
- `FieldExtractor`: Extracts specific fields using patterns (regex, templates) (pure Kotlin)
- `UserRegex`: single entry point for user-written regexes (conditions and regex fields): runs on RE2/J (linear time, no lookarounds/backreferences; ADR 016), `validate()` separates unsupported from invalid syntax, `StackOverflowError` contained, callers fail closed (pure Kotlin)
- `RuleEngine`: Pure `evaluate(notification, rules): List<RuleMatch>` — matches conditions and extracts fields with no persistence or I/O

**Rules:**

- `RuleMatcher`, `FieldExtractor`, and `RuleEngine` are pure Kotlin with no Android dependencies and zero `core.data`/`domain.repository` imports
- Fully unit testable without emulator
- Extensible design for new extraction methods

**Design Notes:**

- Rule loading (via `RuleRepository`) and persistence (via `RuleExecutionRepository`) live in `core/notification/ProcessNotificationUseCase`, not in `core/extraction` — this keeps `core/extraction → domain` as the only dependency direction
- `RuleMatch` (`domain/model/RuleMatch.kt`) is the pure evaluation result returned by `RuleEngine`, before it is converted into a persisted `RuleExecution`
- **Notification normalization** (`NotificationNormalizer`) lives in `core/notification/`, not extraction — it's pure Kotlin (takes `RawNotificationData`, no Android imports). Only the thin `RawNotificationReader` extension functions in `features/notification/` touch `StatusBarNotification`/`PackageManager`. `NotificationDeduplicator` is also pure Kotlin and lives in `core/notification/` with `ProcessNotificationUseCase`

## Coding Standards

### Kotlin

- Use Kotlin idioms and best practices
- Prefer immutability (`val` over `var`)
- Use data classes for models
- Use sealed classes for state/events
- Use extension functions
- Avoid `!!` operator - use safe calls (`?.`) and elvis operator (`?:`)
- Use meaningful variable and function names
- Keep functions small and focused

### Jetpack Compose

- Keep Composables pure when possible
- Use `remember` and `rememberSaveable` appropriately
- Use `LaunchedEffect` for side effects
- Use `derivedStateOf` for computed state
- Avoid unnecessary recompositions
- Use `collectAsStateWithLifecycle()` to observe flows safely
- Use the **Modifier Pattern**: Accept `modifier: Modifier = Modifier` as the first optional parameter
- Use `@Preview` for both Light and Dark modes
- Follow Material 3 guidelines
- Use theme colors, typography, and spacing
- Implement accessibility (content descriptions)

### State Management

- Use `StateFlow` for UI state in ViewModels
- Use `Channel` or `SharedFlow` for one-time events (e.g., "Rule saved")
- Never expose mutable state directly
- Update state immutably using `copy()`
- Handle loading, success, and error states

### Error Handling

- Use try-catch blocks in ViewModels and repositories
- Log errors using Timber
- Show user-friendly error messages
- Handle edge cases (empty notifications, malformed rules)
- Graceful degradation when extraction fails

### Testing

**Test Standards (Required):**

- Unit tests for extraction engine (RuleMatcher, FieldExtractor, RuleEngine)
- Unit tests for ViewModels and state management
- Unit tests for repositories and data mapping
- Test all MVI components (Model state transitions, Intent handling, Effects)
- Test rule matching with various notification formats
- Use Given-When-Then (arrange-act-assert) pattern
- Mock external dependencies with MockK
- Use descriptive test names
- Framework: JUnit 5, assertions via Kotest, Flow testing via Turbine

**Avoiding `runTest` hangs with infinite collectors:** some ViewModels launch a never-completing `collect {}` coroutine in `init`/at construction on `viewModelScope` (e.g. observing a settings or filter `Flow` for the lifetime of the VM). A naive `runTest { }` around one of these will report *"the test coroutine is not completing, there were active child jobs"* or hang outright, because `advanceUntilIdle()` never drains a hot `collect`. Standardize on: construct the VM inside the test body, drive it with `advanceUntilIdle()`, then read `uiState.value` synchronously — the collector updates state eagerly on the injected `StandardTestDispatcher`, so there's no need to keep a Turbine `viewModel.uiState.test { }` block open across it. If you do use Turbine for effects on such a VM, close the block with `cancelAndIgnoreRemainingEvents()` rather than letting it complete naturally. Backing flows should come from a Fake repository that emits a fixed number of items and then idles, not a real Flow that never completes on its own.

**Current Status:**

- 2,300+ unit tests across 150+ test files in `app/src/test`, covering every area in the Testing note above: `RuleMatcherTest` (all operators), `FieldExtractorTest` (all extraction methods), `RealNotificationExtractionTest`, `RuleEngineTest`, `ProcessNotificationUseCaseTest`, `ActionDispatcherTest`/`ActionPlan` tests, per-executor tests, `NotificationNormalizerTest`, `RuleJsonCodecTest`/`RuleJsonCodecGoldenFileTest`, `FrozenBackupRestoreTest`, repository and ViewModel suites for the feature screens, with shared fixtures in `testutil/TestFixtures.kt` and fakes in `testutil/fakes/`
- `useJUnitPlatform()` wired in `app/build.gradle.kts`; `./gradlew test` is a real, meaningful gate. Instrumented tests (such as `DatabaseMigrationTest`) live in `app/src/androidTest` and need a device

### Dependency Injection

- Use constructor injection
- Provide dependencies through Hilt modules
- Use appropriate scopes
- Keep modules organized by feature/layer

### Navigation

We use Navigation3 (AndroidX Navigation 3.x) with a custom architecture for type-safe navigation:

- **Type-safe routes**: Sealed class `Screen` with `@Serializable` routes
- **NavDisplay**: Compose component for rendering the current destination
- **entryProvider**: DSL for mapping routes to composables
- **NavigationHandler**: Singleton for ViewModel-driven navigation via SharedFlow
- **Internal effect handling**: Screens handle sub-flows (bottom sheets) internally
- **Specific callbacks**: Only expose named callbacks when parent coordination needed

**Key Components:**

| Component | Purpose |
|-----------|---------|
| `Screen` | Sealed class with serializable routes |
| `Routes` | Factory object for creating routes |
| `Navigator` | Wraps NavigationState for back stack manipulation |
| `NavOptions` | Builder for navigation options (clearStack, popUpTo, launchSingleTop) |
| `NavigationHandler` | ViewModel navigation via SharedFlow |
| `MainBottomNav` | Bottom navigation component |

**Example - Screen with internal bottom sheet:**

```kotlin
@Composable
fun RuleEditorScreen(onBackClicked: () -> Unit) {
    val addFieldSheetState = rememberAddFieldSheetState()
    
    // Handle ViewModel effects
    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is UiEffect.NavigateBack -> onBackClicked()
            is UiEffect.ShowAddFieldSheet -> addFieldSheetState.show()
        }
    }
    
    // Bottom sheet handled internally
    AddFieldBottomSheet(
        isVisible = addFieldSheetState.isVisible,
        onDismiss = { addFieldSheetState.hide() },
        onFieldAdded = { field ->
            viewModel.onEvent(UiEvent.OnFieldAdded(field))
            addFieldSheetState.hide()
        }
    )
}
```

**Example - Specific callbacks (not generic onNavigate):**

```kotlin
// Good
fun RuleEditorScreen(
    onBackClicked: () -> Unit,
    onShowSuccess: (message: String) -> Unit,
)

// Avoid
fun RuleEditorScreen(
    onNavigate: (UiEffect) -> Unit,  // Too generic
)
```

**Example - ViewModel navigation via NavigationHandler:**

```kotlin
@HiltViewModel
class MyViewModel @Inject constructor(
    private val navigationHandler: NavigationHandler
) : ViewModel() {
    fun onItemClick(id: String) {
        viewModelScope.launch {
            navigationHandler.navigate(Routes.notificationDetails(id))
        }
    }
}
```

**Reference:** ADR 007 – Navigation3 with Custom Navigator

### Resources

- **No hardcoded strings — use `stringResource(R.string.x)`.** Every user-facing string goes through `strings.xml` (+ `values-es/strings.xml` for the Spanish translation), never a literal `Text("...")`/`contentDescription = "..."`. Exceptions: brand wordmarks and values meant to look like literal identifiers (e.g. an illustrative package name). See ADR 014 and `docs/guides/common-patterns.md` — "Adding/Translating a User-Facing String" for the full checklist and the `OnboardingScreen` feature as the reference implementation.
- No hardcoded dimensions - use theme spacing
- Support dark theme
- Use vector drawables

### Git

- Write meaningful commit messages
- Keep commits atomic and focused
- Format code with Spotless before committing

## Security & Privacy

### Local-First Design

- All notification data stored locally on device
- No cloud sync in initial version
- User has full control over which apps are monitored

### Data Protection

- The database is always encrypted (SQLCipher, KeyStore-backed passphrase)
- No analytics or telemetry; the local crash report is never sent automatically and is shared only if the user taps Share
- Clear data export for user portability

### Permissions

- Request `BIND_NOTIFICATION_LISTENER_SERVICE` permission clearly
- Explain why notification access is needed
- Allow users to revoke access at any time

## Performance

- **Efficient database queries**: Index on frequently queried fields (timestamp, package name)
- **Lazy loading**: Paginate inbox and event lists
- **Coroutines**: Efficient async operations
- **Flow**: Reactive updates without polling

## Accessibility

- Content descriptions for all interactive elements
- Semantic properties for Compose components
- Support for TalkBack
- Proper text contrast ratios
- Touch target sizes (min 48dp)

## Best Practices Summary

1. **Follow MVI pattern strictly** - Unidirectional data flow
2. **Keep extraction engine pure** - No Android dependencies for testability
3. **Use Hilt everywhere** - Consistent dependency injection
4. **Write tests** - Unit tests for extraction logic and ViewModels
5. **Use Compose** - Modern declarative UI
6. **Handle errors gracefully** - User-friendly messages
7. **Log appropriately** - Use Timber for debugging
8. **Format code** - Run Spotless before commits
9. **Document public APIs** - Use KDoc comments
10. **Respect user privacy** - Local-first, no unnecessary data collection

## Architecture References

Key architectural decisions are documented as Architecture Decision Records. The canonical, always-current index — with statuses and conventions for adding new ones — lives at **[`docs/adr/README.md`](adr/README.md)**. Decisions referenced throughout this document (ADR 001–016) are all listed there.

## Resources

- [Now in Android](https://github.com/android/nowinandroid) - Architecture inspiration
- [Jetpack Compose](https://developer.android.com/jetpack/compose)
- [MVI Architecture](https://hannesdorfmann.com/android/model-view-intent/)
- [Android Clean Architecture](https://developer.android.com/topic/architecture)
- [NotificationListenerService](https://developer.android.com/reference/android/service/notification/NotificationListenerService)
