// ---------------------------------------------------------------------------
// Architecture rule enforcement
//
// Detekt's built-in rules can't express "forbidden here, except in that one
// file" (visibility boundaries, dispatcher injection exceptions, etc.), so
// these four checks are a small regex-based task instead of a custom Detekt
// rule set. They exist because the same mistakes kept repeating in code
// reviews: prose-only rules in CLAUDE.md/ADRs kept getting violated in
// freshly written code.
//
// Known violations are grandfathered in config/architecture/baseline.txt
// (same boy-scout policy as the Detekt baseline: shrink it, never grow it).
// ---------------------------------------------------------------------------

data class ArchViolation(
    val rule: String,
    val path: String,
    val line: Int,
) {
    override fun toString() = "$rule|$path|$line"
}

fun findArchViolations(srcDir: File): List<ArchViolation> {
    val violations = mutableListOf<ArchViolation>()
    val basePath = srcDir.toPath()

    fun relPath(f: File) = basePath.relativize(f.toPath()).toString().replace('\\', '/')

    fun ktFiles(dir: File) = dir.walkTopDown().filter { it.isFile && it.extension == "kt" }

    // Rule 1: visibility — repository impls / DAOs / entities / mappers must be `internal`.
    val visibilityDirs =
        listOf(
            "dev/gaferneira/notificapp/core/data/repository",
            "dev/gaferneira/notificapp/core/data/local/dao",
            "dev/gaferneira/notificapp/core/data/local/entity",
            "dev/gaferneira/notificapp/core/data/local/mapper",
        )
    val declRegex = Regex("""^(?!.*\binternal\b)(?!.*\bprivate\b).*\b(class|interface|object)\s+\w""")
    val implFileRegex = Regex(""".*Impl\.kt$""")
    visibilityDirs.forEach { dir ->
        val root = File(srcDir, dir)
        if (!root.exists()) return@forEach
        ktFiles(root).forEach { f ->
            if (dir.endsWith("/repository") && !implFileRegex.matches(f.name)) return@forEach
            f.readLines().forEachIndexed { idx, line ->
                if (declRegex.containsMatchIn(line)) {
                    violations += ArchViolation("visibility", relPath(f), idx + 1)
                }
            }
        }
    }

    // Rule 2: dispatcher — no hardcoded Dispatchers.IO/Default/Main outside the documented seams.
    val dispatcherExceptions =
        setOf(
            "dev/gaferneira/notificapp/core/di/DispatchersModule.kt",
            "dev/gaferneira/notificapp/core/ui/mvi/MviViewModel.kt",
            "dev/gaferneira/notificapp/core/ui/mvi/CollectOneOffEffects.kt",
            "dev/gaferneira/notificapp/core/ui/utils/LocalIoDispatcher.kt",
        )
    val dispatcherRegex = Regex("""Dispatchers\.(IO|Default|Main)\b""")
    ktFiles(srcDir).forEach { f ->
        val rel = relPath(f)
        if (rel in dispatcherExceptions) return@forEach
        f.readLines().forEachIndexed { idx, line ->
            if (dispatcherRegex.containsMatchIn(line)) {
                violations += ArchViolation("dispatcher", rel, idx + 1)
            }
        }
    }

    // Rule 3: effect-collect — one-off effects must go through CollectOneOffEffects.
    val effectCollectRegex = Regex("""\.effect\.collect\b""")
    ktFiles(srcDir).forEach { f ->
        val rel = relPath(f)
        if (rel.endsWith("core/ui/mvi/CollectOneOffEffects.kt")) return@forEach
        f.readLines().forEachIndexed { idx, line ->
            if (effectCollectRegex.containsMatchIn(line)) {
                violations += ArchViolation("effect-collect", rel, idx + 1)
            }
        }
    }

    // Rule 4: platform-static — no PackageManager / Settings.Secure in ViewModels or domain.
    val platformStaticRegex = Regex("""PackageManager|Settings\.Secure""")
    val featuresDir = File(srcDir, "dev/gaferneira/notificapp/features")
    if (featuresDir.exists()) {
        ktFiles(featuresDir)
            .filter { it.path.replace('\\', '/').contains("/viewmodel/") }
            .forEach { f ->
                f.readLines().forEachIndexed { idx, line ->
                    if (platformStaticRegex.containsMatchIn(line)) {
                        violations += ArchViolation("platform-static", relPath(f), idx + 1)
                    }
                }
            }
    }
    val domainDir = File(srcDir, "dev/gaferneira/notificapp/domain")
    if (domainDir.exists()) {
        ktFiles(domainDir).forEach { f ->
            f.readLines().forEachIndexed { idx, line ->
                if (platformStaticRegex.containsMatchIn(line)) {
                    violations += ArchViolation("platform-static", relPath(f), idx + 1)
                }
            }
        }

        // Rule 5: domain-purity — domain/ must never depend on features/ (dependency-inversion).
        val domainPurityRegex = Regex("""^import dev\.gaferneira\.notificapp\.features\.""")
        ktFiles(domainDir).forEach { f ->
            f.readLines().forEachIndexed { idx, line ->
                if (domainPurityRegex.containsMatchIn(line)) {
                    violations += ArchViolation("domain-purity", relPath(f), idx + 1)
                }
            }
        }
    }

    // Rule 6: raw-exception-leak — repository/data-source catch blocks must not hand a raw
    // exception back through Result.failure(...); it must be mapped to the Failure hierarchy
    // (ADR 006) before crossing the data->UI boundary. Every current call site predates that
    // mapping helper, so this rule freezes the count until the helper exists.
    val rawExceptionRegex = Regex("""Result\.failure\(""")
    val dataDir = File(srcDir, "dev/gaferneira/notificapp/core/data")
    if (dataDir.exists()) {
        ktFiles(dataDir).forEach { f ->
            f.readLines().forEachIndexed { idx, line ->
                if (rawExceptionRegex.containsMatchIn(line)) {
                    violations += ArchViolation("raw-exception-leak", relPath(f), idx + 1)
                }
            }
        }
    }

    // Rule 7: contract-purity — a feature's contract/ (its public UiState/Event/Effect surface)
    // must not leak an engine-internal type like core.extraction.ExtractionResult; map to a
    // feature-owned model at the ViewModel boundary instead.
    val contractPurityRegex = Regex("""^import dev\.gaferneira\.notificapp\.core\.extraction\.""")
    ktFiles(srcDir)
        .filter { it.path.replace('\\', '/').contains("/contract/") }
        .forEach { f ->
            f.readLines().forEachIndexed { idx, line ->
                if (contractPurityRegex.containsMatchIn(line)) {
                    violations += ArchViolation("contract-purity", relPath(f), idx + 1)
                }
            }
        }

    // Rule 8: design-system-styling — core/designsystem/component/* and core/ui/** are the shared
    // components (see docs/guides/common-patterns.md, "Adding a Shared UI Component"); they
    // must source visuals from NotificappStyles/NotificappTokens (Styles API) instead of
    // reintroducing the ad-hoc `.copy(alpha = ...)` tonal-color hack. This check matches only
    // the alpha-copy pattern; hardcoded shapes/dimensions remain a convention enforced by review.
    val adHocAlphaRegex = Regex("""\.copy\(\s*alpha\s*=""")
    val componentDirs = listOf("core/designsystem/component", "core/ui")
        .map { File(srcDir, "dev/gaferneira/notificapp/$it") }
        .filter { it.exists() }
    componentDirs.forEach { componentsDir ->
        ktFiles(componentsDir).forEach { f ->
            f.readLines().forEachIndexed { idx, line ->
                if (adHocAlphaRegex.containsMatchIn(line)) {
                    violations += ArchViolation("design-system-styling", relPath(f), idx + 1)
                }
            }
        }
    }

    // Rule 9: hardcoded-string — user-facing text in the migrated feature UI (rule editor, settings,
    // app selection, onboarding, notification detail, home, etc.), plus shared `core/ui` and
    // `core/designsystem` components, must come from string resources (ADR 014), never a Kotlin
    // literal. Matches `Text("...")` and common text named args (text/title/subtitle/placeholder/
    // contentDescription/...) whose literal contains a word of 3+ letters or whitespace-separated
    // prose. @Preview functions, private preview helpers, and *Previews.kt files are skipped; a
    // line may opt out with a trailing `// i18n-ignore: reason` (e.g. non-translatable tokens).
    val hardcodedStringFeatureDirs =
        listOf("ruleeditor", "settings", "appselection", "onboarding", "notificationdetail", "insights", "databrowser", "rules", "ruledetails", "ruletrace", "inbox", "backup", "ruletemplates", "webhook", "alarm", "home", "activitylog").map { "features/$it/ui" }
    val hardcodedStringUiDirs =
        (hardcodedStringFeatureDirs + listOf("core/ui", "core/designsystem")).map { File(srcDir, "dev/gaferneira/notificapp/$it") }
    hardcodedStringUiDirs.filter { it.exists() }.forEach { uiDir ->
        val literalRegex =
            Regex(
                """(?:\bText\(\s*|\b(?:text|title|subtitle|placeholder|contentDescription|supportingText|confirmLabel|description)\s*=\s*(?:\{\s*Text\(\s*)?|\blabel\s*=\s*\{\s*Text\(\s*)"([^"]*)"""",
            )
        val previewAnnotationRegex = Regex("""^@Preview(?:\(|\s|$)""")
        // Match private top-level helpers: FooPreview(), FooPreviewContent(), and previewGroups.
        // Keep PreviewSuccess, PreviewFailure, SampleAndPreviewSection, MatchPreviewLine, PreviewRow,
        // PreviewControls, internal TestRulesPreviewSheet/TestRulesPreviewContent, and receiver
        // functions such as ExtractionPreview.changedFieldCount() subject to the check.
        val previewDeclRegex = Regex("""^private (?:fun \w+(?:PreviewContent|Preview)\(|val preview[A-Z]\w*\b)""")
        val previewExpressionRegex =
            Regex("""^(?:@Preview(?:\(.*\))?\s+)?(?:(?:\w+ )*fun .+\)|private val \w+)(?:: [^=]+)? = """)
        ktFiles(uiDir).filter { !it.name.endsWith("Previews.kt") }.forEach { f ->
            var inPreview = false
            f.readLines().forEachIndexed { idx, line ->
                val trimmed = line.trim()
                if (previewAnnotationRegex.containsMatchIn(trimmed) || previewDeclRegex.containsMatchIn(line)) inPreview = true
                if (inPreview) {
                    val singleLineExpression = previewExpressionRegex.containsMatchIn(line) &&
                        trimmed.lastOrNull() !in listOf('{', '(', '=', ',')
                    if (singleLineExpression || line.startsWith("}") || line.startsWith(")")) inPreview = false
                    return@forEachIndexed
                }
                if (trimmed.startsWith("//") || trimmed.startsWith("*") || line.contains("i18n-ignore")) return@forEachIndexed
                literalRegex.findAll(line).forEach { m ->
                    val text = m.groupValues[1].replace(Regex("""\$\{[^}]*}|\$\w+"""), "")
                    if (Regex("[A-Za-z]{3,}").containsMatchIn(text)) {
                        violations += ArchViolation("hardcoded-string", relPath(f), idx + 1)
                    }
                }
            }
        }
    }

    // Rule 10: core-no-features — core/** is shared infrastructure that features build on, so it
    // must never import features/** (that would create a core <-> feature package cycle). The only
    // exception is core/di: Hilt modules are the composition root and must bind feature-owned
    // implementations.
    val coreNoFeaturesRegex = Regex("""^import dev\.gaferneira\.notificapp\.features\.""")
    val coreDir = File(srcDir, "dev/gaferneira/notificapp/core")
    if (coreDir.exists()) {
        ktFiles(coreDir)
            .filter { !relPath(it).startsWith("dev/gaferneira/notificapp/core/di/") }
            .forEach { f ->
                f.readLines().forEachIndexed { idx, line ->
                    if (coreNoFeaturesRegex.containsMatchIn(line)) {
                        violations += ArchViolation("core-no-features", relPath(f), idx + 1)
                    }
                }
            }
    }

    // Rule 11: no-replace-on-conflict — `OnConflictStrategy.REPLACE` is delete+insert, which fires
    // ON DELETE CASCADE / SET NULL on child rows (silently wiping history). Parent tables must use
    // `@Upsert` (ADR 015). Leaf tables (no FK children) may opt out with a trailing
    // `// replace-ok: reason` on the annotation line.
    val replaceRegex = Regex("""onConflict\s*=\s*OnConflictStrategy\.REPLACE""")
    val daoDir = File(srcDir, "dev/gaferneira/notificapp/core/data/local/dao")
    if (daoDir.exists()) {
        ktFiles(daoDir).forEach { f ->
            f.readLines().forEachIndexed { idx, line ->
                if (replaceRegex.containsMatchIn(line) && !line.contains("replace-ok")) {
                    violations += ArchViolation("no-replace-on-conflict", relPath(f), idx + 1)
                }
            }
        }
    }

    // Rule 12: design-system-isolation — core/designsystem holds tokens and domain-agnostic
    // components (ADR 017). It sits below everything else in the UI stack, so it must not import
    // domain models, features, app-aware UI (core/ui), data or extraction code.
    val designSystemImportRegex =
        Regex("""^import dev\.gaferneira\.notificapp\.(domain|features|core\.ui|core\.data|core\.extraction)\.""")
    val designSystemDir = File(srcDir, "dev/gaferneira/notificapp/core/designsystem")
    if (designSystemDir.exists()) {
        ktFiles(designSystemDir).forEach { f ->
            f.readLines().forEachIndexed { idx, line ->
                if (designSystemImportRegex.containsMatchIn(line)) {
                    violations += ArchViolation("design-system-isolation", relPath(f), idx + 1)
                }
            }
        }
    }

    // Rule 13: hardcoded-visuals — screens migrated to the design system (ADR 017) take colors,
    // spacing, radii and sizes from NotificappTheme tokens only. Raw `Color(0x...)` literals and
    // numeric `.dp`/`.sp` literals are forbidden in their ui/ packages; `*Previews.kt` files are
    // exempt. Extend `migratedScreenDirs` as each screen migrates.
    val hardcodedVisualRegex = Regex("""Color\(0x|\b\d+(\.\d+)?\.(dp|sp)\b""")
    val migratedScreenDirs = listOf("features/home/ui", "features/insights/ui", "features/rules/ui", "features/ruledetails/ui", "features/ruletrace/ui", "features/notificationdetail/ui", "features/inbox/ui", "features/settings/ui", "features/appselection/ui", "features/backup/ui", "features/ruletemplates/ui", "features/databrowser/ui", "features/webhook/ui", "features/onboarding/ui", "features/ruleeditor/ui", "features/alarm/ui", "features/activitylog/ui").map { File(srcDir, "dev/gaferneira/notificapp/$it") }
    migratedScreenDirs.filter { it.exists() }.forEach { dir ->
        ktFiles(dir).filter { !it.name.endsWith("Previews.kt") }.forEach { f ->
            f.readLines().forEachIndexed { idx, line ->
                if (hardcodedVisualRegex.containsMatchIn(line)) {
                    violations += ArchViolation("hardcoded-visuals", relPath(f), idx + 1)
                }
            }
        }
    }

    // Rule 14: no-core-ui-components — the `core/ui/components` package was dissolved: domain-free
    // visuals live in core/designsystem/component, domain-aware shared UI in core/ui/{app,rule,mapping,text}.
    // No file may exist under it and nothing (main/test/androidTest) may import it.
    val retiredComponentsDir = File(srcDir, "dev/gaferneira/notificapp/core/ui/components")
    if (retiredComponentsDir.exists()) {
        ktFiles(retiredComponentsDir).forEach { f -> violations += ArchViolation("no-core-ui-components", relPath(f), 1) }
    }
    val retiredImportRegex = Regex("""dev\.gaferneira\.notificapp\.core\.ui\.components\b""")
    val srcRoot = srcDir.parentFile.parentFile
    listOf(srcDir, File(srcRoot, "test"), File(srcRoot, "androidTest"))
        .filter { it.exists() }
        .forEach { root ->
            ktFiles(root).forEach { f ->
                f.readLines().forEachIndexed { idx, line ->
                    if (retiredImportRegex.containsMatchIn(line)) {
                        violations += ArchViolation("no-core-ui-components", relPath(f), idx + 1)
                    }
                }
            }
        }

    // Rule 15: ui-no-repository — a feature's ui/ (screens, Activities, composables) reads and writes
    // data only through its ViewModel (MVI, ADR 001); importing a domain repository there bypasses it.
    val uiNoRepositoryRegex = Regex("""^import dev\.gaferneira\.notificapp\.domain\.repository\.""")
    ktFiles(srcDir)
        .filter { Regex("""dev/gaferneira/notificapp/features/[^/]+/ui/""").containsMatchIn(relPath(it)) }
        .forEach { f ->
            f.readLines().forEachIndexed { idx, line ->
                if (uiNoRepositoryRegex.containsMatchIn(line)) {
                    violations += ArchViolation("ui-no-repository", relPath(f), idx + 1)
                }
            }
        }

    return violations.distinct().sortedBy { it.toString() }
}

val architectureCheck =
    tasks.register("architectureCheck") {
        group = "verification"
        description = "Fails on NEW violations of Notificapp architecture rules not covered by Detekt " +
            "(data-layer visibility, dispatcher injection, MVI effect collection, platform statics in " +
            "ViewModels/domain, domain/features dependency direction, unmapped repository exceptions, " +
            "contract purity, design-system styling, hardcoded rule-editor/settings/app-selection/onboarding/notification-detail/rules/inbox/backup/rule-templates UI strings, core -> features imports, OnConflictStrategy.REPLACE in DAOs, design-system isolation, hardcoded visuals in migrated screens, retired core/ui/components package, repositories imported by feature UI). Pre-existing violations are grandfathered in " +
            "config/architecture/baseline.txt."

        val srcDir = file("src/main/kotlin")
        val baselineFile = file("$rootDir/config/architecture/baseline.txt")
        inputs.dir(srcDir)
        listOf("test", "androidTest").map { file("src/$it/kotlin") }.filter { it.exists() }.forEach { inputs.dir(it) }
        inputs.file(baselineFile)

        doLast {
            val current = findArchViolations(srcDir)
            val baseline =
                if (baselineFile.exists()) {
                    baselineFile
                        .readLines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() && !it.startsWith("#") }
                        .toSet()
                } else {
                    emptySet()
                }

            val currentKeys = current.map { it.toString() }.toSet()
            val newViolations = current.filter { it.toString() !in baseline }
            val resolvedBaselineEntries = baseline - currentKeys

            if (newViolations.isNotEmpty()) {
                val message =
                    buildString {
                        appendLine("Architecture check found ${newViolations.size} NEW violation(s) not present in the baseline:")
                        newViolations.forEach { v -> appendLine("  [${v.rule}] ${v.path}:${v.line}") }
                        appendLine()
                        appendLine("Fix these before committing. If this is intentionally accepted debt, add the")
                        appendLine("line(s) to config/architecture/baseline.txt and call it out in the PR description.")
                    }
                throw GradleException(message)
            }

            if (resolvedBaselineEntries.isNotEmpty()) {
                logger.lifecycle(
                    "Architecture check: ${resolvedBaselineEntries.size} baseline entr" +
                        (if (resolvedBaselineEntries.size == 1) "y" else "ies") +
                        " no longer reproduce — remove from config/architecture/baseline.txt to shrink the baseline:",
                )
                resolvedBaselineEntries.forEach { logger.lifecycle("  $it") }
            }
        }
    }

tasks.named("check") { dependsOn(architectureCheck) }
