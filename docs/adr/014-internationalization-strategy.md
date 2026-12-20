# ADR 014 – Internationalization Strategy: String Resources + In-App Locale Switch

## Status
Accepted

## Context
The app ships in English and Spanish and lets users choose the app language independently of the device language. `minSdk = 26` is well below Android 13 (API 33), which introduced native per-app language settings (`LocaleConfig` and the system "App languages" screen), so a `LocaleConfig`-only approach would leave users below API 33 with no way to override the device language for this app alone.

## Decision

1. **All user-facing text goes through `strings.xml` / `stringResource(...)`.** No literal `Text("...")` or `contentDescription = "..."` in composables. `architectureCheck` rule 9 enforces this in every `features/*/ui` package listed in `buildSrc/src/main/kotlin/architecture-check.gradle.kts` (rule 9 comment), plus the shared `core/ui` and `core/designsystem` packages. Exempt: `@Preview` functions, top-level `*preview*` helpers and `*Previews.kt` files; a line may opt out with `// i18n-ignore: reason`. The checklist is in `docs/guides/common-patterns.md`.
   - Exception: brand wordmarks and values meant to look like literal identifiers (for example an illustrative package name like `com.bank.app`) are not prose and stay as literals.
   - Data classes holding UI copy outside a composable store `@StringRes Int` (for example `OnboardingHighlight`) and resolve it with `stringResource(...)` where rendered. Text produced outside composables uses `UiText`.

2. **Locale switching uses `AppCompatDelegate.setApplicationLocales()`**, not `LocaleConfig` alone. This API backports per-app language switching below API 33, so every supported device gets the in-app picker.
   - Below API 33 the backport only works for Activities with an active `AppCompatDelegate`. Every Activity that renders localized text (`MainActivity`, `AlarmActivity`) must extend `AppCompatActivity`, and its theme must derive from an AppCompat parent (`Theme.AppCompat.*`; see `res/values/themes.xml` and `values-night/themes.xml`). A plain `ComponentActivity` silently ignores the switch on API 26-32.
   - `LocaleController` (`core/ui/locale/`) applies the preference on the main thread and is re-applied whenever the preference changes, not only at cold start. `res/xml/locales_config.xml` declares the shipped locales so Android 13+ lists the app in Settings > Apps > App languages.

3. **The selected language is persisted in the `UserPreferences` DataStore blob** as `AppLanguage` (`SYSTEM | EN | ES`), with the same enum shape and repository `observe*()` / `set*()` pair as `ThemePreference`. No separate storage mechanism.

4. **English is the source of truth; Spanish is the second locale** (`values-es/strings.xml`). Every added or changed string updates both languages in the same PR. `StringResourceParityTest` (`app/src/test/kotlin/dev/gaferneira/notificapp/i18n/`) fails the build on EN/ES key mismatch, placeholder mismatch (a plural `one` form may drop the count), Spanish plurals without `one` and `other`, or unescaped apostrophes.

5. **Format strings use positional specifiers** (`%1$s`, `%1$d`), never concatenation, since word order differs between English and Spanish. **Plurals use `<plurals>` / `quantityString`** instead of manual singular/plural branching.

### English by design

Three kinds of text stay English on purpose, because they are machine-readable or written for maintainers:
- **CSV/JSON export headers** (`export` formats): stable column and key names that importers and spreadsheets depend on.
- **`RuleTraceShareFormatter`** share text: plain English pasted into bug reports, so maintainers can read it.
- **`CrashReportFormatter`**: crash reports for maintainers.

## Consequences

**Positive:**
- A single, mechanically checked convention for every screen.
- The in-app picker works across the whole supported range (API 26+).
- The language preference reuses the existing preferences plumbing.
- Adding a language is additive: a new `values-XX/strings.xml`, one `AppLanguage` entry and one `locales_config.xml` line.

**Negative:**
- Rule 9 covers the listed feature packages plus shared `core/ui` and `core/designsystem`; other UI relies on review.
- `@StringRes Int` in data classes moves string resolution into the composable layer.
- `setApplicationLocales()` must run on the main thread and be re-applied on every preference change; any new entry point that shows UI needs the `LocaleController` wiring.
- Every localized Activity must extend `AppCompatActivity` with an AppCompat theme; a new Activity on plain `ComponentActivity` builds and runs but ignores the switch below API 33.

## Spanish glossary

Use these terms in new Spanish strings; tú register.

- rule → regla
- condition → condición
- action → acción
- notification → notificación
- inbox → bandeja de entrada
- snooze → posponer
- dismiss → descartar
- delete → eliminar (clear/reset: borrar; remove from list: quitar)
- add → añadir
- enter (text) → ingresar
- extract / extraction → extraer / extracción
- field → campo
- extracted data → datos extraídos (a stored row: registro)
- amount → monto
- webhook → webhook
- backtest / test against history → probar con el historial
- dry run → modo de prueba
- throttle → limitar (window: intervalo)
- cooldown → enfriamiento
- alarm → alarma
- app / monitored app → app / app monitoreada (monitoring: monitoreo)
- template → plantilla
- rule check (trace) → revisión de regla
- backup / restore → copia de seguridad / restaurar
- export / import → exportar / importar
- payload → carga
- header → encabezado
- regex / pattern → expresión regular (short form: regex) / patrón
- match → coincidir / coincidencia
- handled (by rules) → gestionada
