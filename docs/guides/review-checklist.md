# Review checklist (completeness sweep)

Project-specific pitfalls for the **last** step of a review (`/review-pr`, the validate-change workflow). It is not the review: first understand the change and test your own failure hypotheses, then use this list to catch what you missed. Skip sections the diff doesn't touch. Mechanical rules (`architectureCheck`, detekt) are enforced by the build and are not repeated here.

**Keep it growing from evidence:** when a bug reaches `main` despite review, add the *question* that would have caught it to the matching section (not just the symptom), in the same PR as the fix.

### Dependency Injection (Hilt)

- Scope mismatches: a `@Singleton` must not hold an `@ActivityScoped` or shorter-lived dependency
- Prefer `@Binds` over `@Provides` for interface-to-implementation bindings
- `@AssistedInject` + `@AssistedFactory` for classes that need both Hilt-managed and caller-provided params at runtime
- Never instantiate Hilt-managed classes manually

### Coroutines & Threading

- Use `viewModelScope` — never `GlobalScope` or a manually created scope in a ViewModel
- Every `Flow` chain in a repository must have a `.catch {}` block before it crosses the boundary, and must be pinned with `.flowOn(ioDispatcher)` if it does any mapping/deserialization work (a stream missing `flowOn` silently runs its `.map {}` on the collector's thread — often Main)
- `suspend` functions must not perform blocking I/O on the main dispatcher
- Regex/`Pattern` compilation, `SimpleDateFormat`, and other expensive-to-construct objects must not be allocated inside a function that runs per-item in a loop or per-notification on the hot path — hoist to a companion-object `val` or a bounded cache
- A DAO/repository call that runs inside a `.map { entities -> entities.map { ... daoCall(it.id) } }` is an N+1 fan-out — it must be a single batched `IN (:ids)` query instead, especially if the outer flow is on the notification-processing or any per-item UI hot path

### Data Layer

- Repository methods return `Result<T>`; catch blocks must map the exception to the `Failure` hierarchy (ADR 006) — a raw `Result.failure(e)` or `e.message` string reaching the UI is a defect, not a style nit. Inside `core/data` the `raw-exception-leak` rule blocks it; outside (`core/notification`, workers, enqueuers) only review catches it
- Code that reads a rule's `targetApps` must respect `isIncludeMode`: in exclude mode they are the apps the rule never acts on
- New DAO queries touching notification/rule content: check whether a leading-wildcard `LIKE '%...%'` is being introduced on a column that will grow unbounded — flag as non-scaling if so

### Jetpack Compose & UI

- State observed with `collectAsStateWithLifecycle()` — never `collectAsState()`
- No direct repository access from a Composable or Activity — only through a ViewModel (`ui-no-repository` blocks the import in `features/*/ui`; also check for a repository reached through another injected class)
- Identify lambda captures or unstable types that cause unnecessary recompositions; new domain/contract models used as Composable parameters should be `@Immutable` with `ImmutableList`/`ImmutableMap` collections, not raw `List`/`Map` — check whether the model already follows this project's stability convention before approving a new unstable one
- No unmemoized `groupBy`/`mapNotNull`/derived-list computation directly in composable body scope — must be wrapped in `remember(keys) { }`
- `@Preview` for both light and dark themes on all screen-level Composables, wrapped in `NotificappTheme(darkTheme = …)` — not a bare `MaterialTheme {}` (bare `MaterialTheme` ignores `uiMode` and always renders light)
- No hardcoded colors, sizes, or typography — use design system tokens only
- Content descriptions and semantic properties for accessibility
- Any UI that offers `MatchingOperator.REGEX_MATCH` validates values with `UserRegex.validate` before saving, as the condition editor does; an invalid pattern saved silently never matches
- New navigation destinations constructed via the `Routes` factory (ADR 007), never `Screen.X(...)` inline in a Composable

### Android Lifecycle & Background Work

- **Recreation is not exit**: work in `onDestroy`/`onStop` that ends something (stops a service, dismisses an alarm, cancels work) must check `isFinishing` — a rotation or other configuration change recreates the Activity and must not trigger it
- **Key and input handling**: an Activity that consumes hardware keys (volume, back) must pass them to the system when its feature is inactive or its setting is not loaded yet; consuming the key-up/repeat of a handled press is fine
- **Claim before work**: a "claim" (compare-and-set) that writes nothing when the row is unchanged lets two workers both win and double-send; verify the claim updates a column every time
- **WorkManager policies**: `ExistingWorkPolicy.REPLACE` cancels in-flight work, `KEEP` drops new input — check which one the caller actually wants; check retry/backoff and what a worker returns after it already persisted its result (reporting failure after saving causes re-runs)
- **Bounded media and timers**: looping or repeated sounds (`MediaPlayer`, `Ringtone`, `ANDROID_LOOP`) need an explicit upper bound tied to the feature's timeout; a timer clamped with `coerceIn` must not go negative after a restore
- **Notifications that lead somewhere**: a posted notification needs a `contentIntent` (and usually `setAutoCancel(true)`) unless it is purely informational by design
- **The OS is late, not punctual**: does any expiry, margin or timeout around an event the OS delivers (alarms, snooze releases, jobs, reposts) still hold when Doze or alarm batching delays it by tens of minutes? A window sized for the requested time turns the late event into a new one (e.g. a late snooze release re-snoozed in a loop)
- **Fail closed across devices**: can an action executor report SUCCESS when the platform silently blocked the effect (background activity launch, lock screen, OEM restrictions)? Users run every Android version and OEM; detect the case and report SKIPPED instead of a device-dependent SUCCESS
- **Settings restored from a backup** overwrite the device's values — confirm that is intended for any new preference

### Testing & Documentation

- **Test coverage**: Verify adequate testing for new functionality — a new ViewModel, repository, or `domain/model` file with no matching `app/src/test/**` change is a Major finding, not optional
- **Fakes over mocks**: a new ViewModel test stubbing a repository with `mockk<XRepository>()` is a smell for local data layers — prefer a deterministic Fake (`testutil/fakes`) so tests can assert on resulting state, not just verify interactions
- **Documentation**: Check for necessary code comments and documentation updates
- **Breaking changes**: Identify any breaking changes and migration needs
