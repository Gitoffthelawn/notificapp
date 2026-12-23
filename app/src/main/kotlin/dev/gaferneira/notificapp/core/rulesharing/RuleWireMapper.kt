package dev.gaferneira.notificapp.core.rulesharing

import dev.gaferneira.notificapp.core.extraction.Occurrence
import dev.gaferneira.notificapp.core.extraction.UnitResolver
import dev.gaferneira.notificapp.core.extraction.UserRegex
import dev.gaferneira.notificapp.core.rulesharing.dto.ActionDto
import dev.gaferneira.notificapp.core.rulesharing.dto.AppInfoDto
import dev.gaferneira.notificapp.core.rulesharing.dto.ConditionDto
import dev.gaferneira.notificapp.core.rulesharing.dto.ExtractionMethodDto
import dev.gaferneira.notificapp.core.rulesharing.dto.FieldDto
import dev.gaferneira.notificapp.core.rulesharing.dto.RULE_EXPORT_SCHEMA_VERSION
import dev.gaferneira.notificapp.core.rulesharing.dto.RuleDto
import dev.gaferneira.notificapp.core.rulesharing.dto.RuleExportDto
import dev.gaferneira.notificapp.core.rulesharing.dto.WEBHOOK_REDACTED_PLACEHOLDER
import dev.gaferneira.notificapp.core.rulesharing.dto.WebhookDto
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.ExtractionSource
import dev.gaferneira.notificapp.domain.model.HttpMethod
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.NotificationKind
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.RuleField.ExtractionMethod
import dev.gaferneira.notificapp.domain.model.ValueComparator
import dev.gaferneira.notificapp.domain.model.ValueDetector
import dev.gaferneira.notificapp.domain.model.WEBHOOK_ID_KEY
import dev.gaferneira.notificapp.domain.model.WEBHOOK_REF_KEY
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.WebhookAuth
import dev.gaferneira.notificapp.domain.model.extractedValueConditions
import dev.gaferneira.notificapp.domain.model.getOpenAppPackage
import dev.gaferneira.notificapp.domain.model.getWebhookId
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonPrimitive
import timber.log.Timber
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException

private val wireEnumJson = Json { ignoreUnknownKeys = true }

/**
 * Maximum nesting depth allowed for a [RuleCondition.Group] tree on import. The top-level
 * `conditions` list is depth 1; a group's `children` are depth+1. The wire/storage format is
 * recursive by design (a group can nest groups), which makes a hand-crafted import file with
 * thousands of nested groups a stack-overflow DoS on decode - this bound turns that into a clean,
 * user-visible import failure instead.
 */
internal const val MAX_CONDITION_DEPTH = 5

private fun <T> T.toWireString(serializer: KSerializer<T>): String = wireEnumJson.encodeToJsonElement(serializer, this).jsonPrimitive.content

private fun <T> String.fromWireStringOrNull(serializer: KSerializer<T>): T? = try {
    wireEnumJson.decodeFromJsonElement(serializer, JsonPrimitive(this))
} catch (e: SerializationException) {
    Timber.d(e, "Unrecognized wire value: \"$this\"")
    null
}

private fun <T> String.fromWireStringStrict(serializer: KSerializer<T>, label: String): T = fromWireStringOrNull(serializer)
    ?: throw RuleImportFailure.UnknownValue(label, this)

/**
 * Import-side combinator parsing. Unlike `ConditionCombinator.fromStorageValue` (kept lenient for
 * Room), an unknown value rejects the rule: defaulting to ALL would silently change its logic.
 */
private fun String.toCombinatorStrict(): ConditionCombinator = ConditionCombinator.entries.firstOrNull { it.name == this }
    ?: throw RuleImportFailure.UnknownCombinator(this)

/**
 * Builds the wire envelope for [rules] and the [webhooks] they reference. Webhooks are redacted
 * (no auth value, header/query values replaced by a placeholder) and each `send_webhook` action
 * points at its webhook through a file-local `webhook_ref` instead of the database id. Webhooks no
 * rule uses are left out; an action whose webhook isn't in [webhooks] simply loses its target.
 */
fun exportDto(rules: List<Rule>, webhooks: List<Webhook>): RuleExportDto {
    val usedIds = rules.flatMap { it.actions }.mapNotNull { it.getWebhookId() }.toSet()
    val exported = webhooks.filter { it.id in usedIds }.distinctBy { it.id }
    val refs = exported.withIndex().associate { (index, webhook) -> webhook.id to "webhook-${index + 1}" }
    return RuleExportDto(
        schemaVersion = RULE_EXPORT_SCHEMA_VERSION,
        webhooks = exported.map { it.toDto(refs.getValue(it.id)) },
        rules = rules.map { it.toDto(refs) },
    )
}

/** Envelope for a single in-progress draft: no webhook indirection, the action config is kept as is. */
internal fun draftDto(rule: Rule): RuleExportDto = RuleExportDto(rules = listOf(rule.toDto(webhookRefs = null)))

private fun Webhook.toDto(ref: String): WebhookDto {
    val (authType, authHeaderName) = when (val a = auth) {
        is WebhookAuth.None -> WebhookDto.AUTH_NONE to null
        is WebhookAuth.ApiKeyHeader -> WebhookDto.AUTH_API_KEY to a.headerName
        is WebhookAuth.BearerToken -> WebhookDto.AUTH_BEARER to null
    }
    return WebhookDto(
        ref = ref,
        name = name,
        url = url,
        method = method.name,
        headers = headers.mapValues { WEBHOOK_REDACTED_PLACEHOLDER },
        queryParams = queryParams.mapValues { WEBHOOK_REDACTED_PLACEHOLDER },
        authType = authType,
        authHeaderName = authHeaderName,
    )
}

/**
 * Maps a wire [WebhookDto] to a `needsSetup` [Webhook] with a fresh id and empty credentials.
 * Throws [RuleImportFailure.InvalidWebhook] / [RuleImportFailure.UnknownValue] for a malformed one.
 */
private fun WebhookDto.toDomain(): Webhook {
    val httpMethod = HttpMethod.entries.firstOrNull { it.name == method.uppercase() }
        ?: throw RuleImportFailure.UnknownValue("HTTP method", method)
    val webhook = Webhook(
        name = name,
        url = url.trim(),
        headers = headers,
        auth = credentiallessAuth(),
        method = httpMethod,
        queryParams = queryParams,
        needsSetup = true,
    )
    if (webhook.validate().isNotEmpty()) throw RuleImportFailure.InvalidWebhook(ref)
    return webhook
}

/** The auth the webhook needs, with an empty credential: secrets never travel in a shared file. */
private fun WebhookDto.credentiallessAuth(): WebhookAuth = when (authType) {
    WebhookDto.AUTH_NONE -> WebhookAuth.None
    WebhookDto.AUTH_API_KEY -> WebhookAuth.ApiKeyHeader(headerName = authHeaderName?.takeIf { it.isNotBlank() } ?: WebhookAuth.DEFAULT_API_KEY_HEADER_NAME, value = "")
    WebhookDto.AUTH_BEARER -> WebhookAuth.BearerToken(value = "")
    else -> throw RuleImportFailure.UnknownValue("webhook auth type", authType)
}

private fun Rule.toDto(webhookRefs: Map<String, String>?): RuleDto = RuleDto(
    id = id,
    name = name,
    description = description,
    category = category,
    isActive = isActive,
    isDryRun = isDryRun,
    deleteRawContentAfterExtraction = deleteRawContentAfterExtraction,
    targetApps = targetApps?.map { it.toDto() },
    isIncludeMode = isIncludeMode,
    conditionLogic = conditionLogic.name,
    conditions = conditions.map { it.toDto() },
    actions = actions.map { it.toDto(webhookRefs) },
    createdAt = createdAt,
    updatedAt = updatedAt,
)

/**
 * Maps a decoded wire envelope back to its domain form, dropping any actions this app version
 * doesn't recognize. Throws a [RuleImportFailure] if a condition or extraction method is
 * unrecognized (unlike actions, those can't be meaningfully dropped without changing what the
 * rule does, so the whole import fails), if a webhook is malformed, or if an action references a
 * webhook the file doesn't define.
 */
fun RuleExportDto.toDomain(requireName: Boolean = true): RuleFileImport = toDomain(requireName, allowUnresolvedWebhookRefs = false)

internal fun RuleExportDto.toDomain(requireName: Boolean, allowUnresolvedWebhookRefs: Boolean): RuleFileImport {
    if (rules.isEmpty()) throw RuleImportFailure.InvalidFile()
    val requirements = webhooks.map { WebhookRequirement(ref = it.ref, webhook = it.toDomain()) }
    val knownRefs = if (allowUnresolvedWebhookRefs) null else requirements.map { it.ref }.toSet()
    return RuleFileImport(rules = rules.map { it.toCheckedDomain(requireName, knownRefs) }, webhooks = requirements)
}

private fun RuleDto.toCheckedDomain(requireName: Boolean, knownWebhookRefs: Set<String>?): RuleImportResult {
    if (requireName && name.isBlank()) throw RuleImportFailure.MissingName()
    val result = toDomain()
    if (knownWebhookRefs != null) {
        val dangling = result.rule.actions.mapNotNull { it.config[WEBHOOK_REF_KEY] }.firstOrNull { it !in knownWebhookRefs }
        if (dangling != null) throw RuleImportFailure.DanglingWebhookRef(dangling)
    }
    return result
}

private fun RuleDto.toDomain(): RuleImportResult {
    val mappedActions = actions.map { it to it.toDomainOrNull() }
    val skippedActions = mappedActions.filter { (_, action) -> action == null }.map { (dto, _) -> dto.type }
    // Fields of a dropped action go with it (already reported); only report fields lost from kept actions.
    val skippedFields = mappedActions.filter { (_, action) -> action != null }
        .flatMap { (dto, _) -> dto.fields.filterNot { it.isSupported() }.map { it.name } }

    val needsSetupActions = mappedActions.mapNotNull { (dto, action) -> dto.type.takeIf { action?.needsSetupAfterImport() == true } }

    val domainRule = Rule(
        id = id,
        name = name,
        description = description,
        category = category,
        isActive = isActive,
        isDryRun = isDryRun,
        deleteRawContentAfterExtraction = deleteRawContentAfterExtraction,
        targetApps = targetApps?.map { it.toDomain() }?.toImmutableList(),
        isIncludeMode = isIncludeMode,
        conditionLogic = conditionLogic.toCombinatorStrict(),
        conditions = conditions.map { it.toDomain(depth = 1) }.toImmutableList(),
        actions = mappedActions.mapNotNull { (_, action) -> action }.toImmutableList(),
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
    requireImportableExtractedConditions(domainRule)
    return RuleImportResult(rule = domainRule, skippedActions = skippedActions, skippedFields = skippedFields, needsSetupActions = needsSetupActions)
}

/**
 * Import-time validation of conditions on extracted values: each must reference a field of the
 * rule's `save_data` actions, use a comparator that fits that field's type, and carry an operand
 * that parses (a number, or an ISO date). Anything else rejects the rule.
 */
private fun requireImportableExtractedConditions(rule: Rule) {
    val conditions = rule.conditions.flatMap { it.extractedValueConditions() }
    if (conditions.isEmpty()) return
    val fieldsById = rule.actions.filter { it.type == ActionType.SAVE_DATA }.flatMap { it.fields }.associateBy { it.id }
    conditions.forEach { condition ->
        val field = fieldsById[condition.fieldId] ?: throw RuleImportFailure.InvalidExtractedValueCondition("field")
        if (!condition.comparator.appliesTo(field.fieldType) || !hasParseableOperand(condition)) {
            throw RuleImportFailure.InvalidExtractedValueCondition("comparator or value")
        }
    }
}

private fun hasParseableOperand(condition: RuleCondition.ExtractedValueCondition): Boolean = when (condition.comparator) {
    ValueComparator.GREATER_THAN, ValueComparator.GREATER_OR_EQUAL, ValueComparator.LESS_THAN, ValueComparator.LESS_OR_EQUAL ->
        condition.value.trim().toDoubleOrNull() != null
    ValueComparator.BEFORE, ValueComparator.AFTER, ValueComparator.ON ->
        runCatching { LocalDate.parse(condition.value.trim()) }.isSuccess
    ValueComparator.CONTAINS -> condition.value.isNotBlank()
    ValueComparator.EQUALS -> condition.value.isNotBlank()
    else -> true
}

private val DETECTED_VALUE_SOURCES = setOf(MatchingCondition.TITLE, MatchingCondition.TEXT_CONTENT, MatchingCondition.TITLE_OR_CONTENT)

/**
 * Maps a wire `detected_value` condition, rejecting the rule ([RuleImportFailure.InvalidDetectedValueCondition])
 * when the detector, source or comparator is unknown or not allowed, the occurrence is 0 or below
 * -1, or a numeric comparator's operand does not parse. Runs at every group depth.
 */
private fun ConditionDto.DetectedValue.toDetectedDomain(): RuleCondition.DetectedValueCondition {
    val comparator = comparator.fromWireStringOrNull(ValueComparator.serializer())
    invalidUnless(comparator != null && comparator in ValueComparator.forDetectedValue, "comparator")
    invalidUnless(occurrence == null || occurrence == Occurrence.LAST || occurrence >= 1, "occurrence")
    invalidUnless(!comparator!!.needsValue || value.trim().toDoubleOrNull()?.isFinite() == true, "value")
    return RuleCondition.DetectedValueCondition(
        id = id,
        detector = detector.fromWireStringOrNull(ValueDetector.serializer()) ?: invalidDetectedValue("detector"),
        source = source.fromWireStringOrNull(MatchingCondition.serializer())?.takeIf { it in DETECTED_VALUE_SOURCES }
            ?: invalidDetectedValue("source"),
        occurrence = occurrence,
        comparator = comparator,
        value = value,
        unit = unit,
        negate = negate,
    )
}

private fun invalidDetectedValue(reason: String): Nothing = throw RuleImportFailure.InvalidDetectedValueCondition(reason)

private fun invalidUnless(valid: Boolean, reason: String) {
    if (!valid) invalidDetectedValue(reason)
}

private fun AppInfo.toDto(): AppInfoDto = AppInfoDto(packageName = packageName, name = name, category = category)

private fun AppInfoDto.toDomain(): AppInfo = AppInfo(packageName = packageName, name = name, category = category)

private fun RuleCondition.toDto(): ConditionDto = when (this) {
    is RuleCondition.ContentMatchCondition -> ConditionDto.ContentMatch(
        id = id,
        condition = condition.toWireString(MatchingCondition.serializer()),
        operator = operator.toWireString(MatchingOperator.serializer()),
        values = values,
        ignoreCase = ignoreCase,
        negate = negate,
    )
    is RuleCondition.ExtractedValueCondition -> ConditionDto.ExtractedValue(
        id = id,
        fieldId = fieldId,
        comparator = comparator.toWireString(ValueComparator.serializer()),
        value = value,
        negate = negate,
    )
    is RuleCondition.DetectedValueCondition -> ConditionDto.DetectedValue(
        id = id,
        detector = detector.toWireString(ValueDetector.serializer()),
        source = source.toWireString(MatchingCondition.serializer()),
        occurrence = occurrence,
        comparator = comparator.toWireString(ValueComparator.serializer()),
        value = value,
        unit = unit,
        negate = negate,
    )
    is RuleCondition.DayOfWeekCondition -> ConditionDto.DayOfWeek(
        id = id,
        days = days.map { it.name },
    )
    is RuleCondition.NotificationKindCondition -> ConditionDto.NotificationKind(
        id = id,
        kinds = kinds.map { it.toWireString(NotificationKind.serializer()) },
    )
    is RuleCondition.TimeRangeCondition -> ConditionDto.TimeRange(
        id = id,
        start = start.toString(),
        end = end.toString(),
    )
    is RuleCondition.Group -> ConditionDto.Group(
        id = id,
        combinator = combinator.name,
        children = children.map { it.toDto() },
    )
}

/**
 * Maps a wire [ConditionDto] to its domain [RuleCondition], enforcing [MAX_CONDITION_DEPTH] along
 * the way. [depth] is the nesting level of `this` node: 1 for a top-level condition, depth+1 for
 * every level of [ConditionDto.Group.children].
 */
private fun ConditionDto.toDomain(depth: Int): RuleCondition {
    if (depth > MAX_CONDITION_DEPTH) throw RuleImportFailure.NestedTooDeeply(MAX_CONDITION_DEPTH)
    return when (this) {
        is ConditionDto.ContentMatch -> {
            RuleCondition.ContentMatchCondition(
                id = id,
                condition = condition.fromWireStringStrict(MatchingCondition.serializer(), "condition type"),
                operator = operator.fromWireStringStrict(MatchingOperator.serializer(), "operator"),
                values = values,
                ignoreCase = ignoreCase,
                negate = negate,
            ).also(::requireImportableValue)
        }
        is ConditionDto.ExtractedValue -> RuleCondition.ExtractedValueCondition(
            id = id,
            fieldId = fieldId,
            comparator = comparator.fromWireStringStrict(ValueComparator.serializer(), "comparator"),
            value = value,
            negate = negate,
        )
        is ConditionDto.DetectedValue -> toDetectedDomain()
        is ConditionDto.NotificationKind -> RuleCondition.NotificationKindCondition(
            id = id,
            kinds = kinds.map { it.fromWireStringStrict(NotificationKind.serializer(), "notification kind") }.toSet(),
        )
        is ConditionDto.DayOfWeek -> RuleCondition.DayOfWeekCondition(
            id = id,
            days = days.map { name -> parseOrInvalidSchedule(name) { DayOfWeek.valueOf(name) } }.toSet(),
        )
        is ConditionDto.TimeRange -> RuleCondition.TimeRangeCondition(
            id = id,
            start = parseOrInvalidSchedule(start) { LocalTime.parse(start) },
            end = parseOrInvalidSchedule(end) { LocalTime.parse(end) },
        )
        is ConditionDto.Group -> if (children.isEmpty()) {
            throw RuleImportFailure.EmptyGroup()
        } else {
            RuleCondition.Group(
                id = id,
                combinator = combinator.toCombinatorStrict(),
                children = children.map { it.toDomain(depth = depth + 1) }.toImmutableList(),
            )
        }
    }
}

/** Runs a day/time parser, mapping its untyped parse exceptions to [RuleImportFailure.InvalidSchedule]. */
private inline fun <T> parseOrInvalidSchedule(raw: String, parse: () -> T): T = try {
    parse()
} catch (e: IllegalArgumentException) {
    throw RuleImportFailure.InvalidSchedule(raw, e)
} catch (e: DateTimeParseException) {
    throw RuleImportFailure.InvalidSchedule(raw, e)
}

/** Import-time validation: no values, a blank value or an uncompilable regex (in any value) rejects the rule. */
private fun requireImportableValue(condition: RuleCondition.ContentMatchCondition) {
    if (condition.values.isEmpty() || condition.values.any { it.isBlank() }) throw RuleImportFailure.BlankConditionValue()
    if (condition.operator == MatchingOperator.REGEX_MATCH) {
        condition.values.forEach { regexImportFailure(it)?.let { failure -> throw failure } }
    }
}

private fun regexImportFailure(pattern: String): RuleImportFailure? = when (UserRegex.validate(pattern)) {
    UserRegex.ValidationResult.Valid -> null
    UserRegex.ValidationResult.Unsupported -> RuleImportFailure.UnsupportedRegex(pattern)
    is UserRegex.ValidationResult.Invalid -> RuleImportFailure.InvalidRegex(pattern)
}

private fun RuleField.toDto(): FieldDto = FieldDto(
    id = id,
    name = name,
    fieldType = fieldType.toWireString(RuleField.FieldType.serializer()),
    isRequired = isRequired,
    method = method.toDto(),
    unit = defaultUnit,
    source = source.toWireString(ExtractionSource.serializer()),
)

private fun FieldDto.isSupported(): Boolean = method != ExtractionMethodDto.Unsupported

private fun FieldDto.toDomainOrNull(): RuleField? {
    if (!isSupported()) {
        Timber.w("Dropping imported field '$name' ($id): unsupported extraction method")
        return null
    }
    val type = fieldType.fromWireStringStrict(RuleField.FieldType.serializer(), "field type")
    return RuleField(
        id = id,
        name = name,
        fieldType = type,
        method = method.toDomain(),
        isRequired = isRequired,
        defaultUnit = UnitResolver.normalizeUnit(unit, type),
        source = source?.fromWireStringOrNull(ExtractionSource.serializer()) ?: ExtractionSource.CONTENT,
    )
}

internal fun ExtractionMethod.toDto(): ExtractionMethodDto = when (this) {
    is ExtractionMethod.TextBetweenAnchors -> ExtractionMethodDto.TextBetweenAnchors(startAnchor, endAnchor, ignoreCase)
    is ExtractionMethod.RegexPattern -> ExtractionMethodDto.RegexPattern(pattern, captureGroup)
    is ExtractionMethod.TextAfterKeyword -> ExtractionMethodDto.TextAfterKeyword(keyword, maxLength, ignoreCase)
    is ExtractionMethod.TextBeforeKeyword -> ExtractionMethodDto.TextBeforeKeyword(keyword, ignoreCase)
    is ExtractionMethod.LineExtraction -> ExtractionMethodDto.LineExtraction(lineNumber)
    is ExtractionMethod.SplitByDelimiter -> ExtractionMethodDto.SplitByDelimiter(delimiter, takeIndex)
    is ExtractionMethod.ContainsText -> ExtractionMethodDto.ContainsText(terms, ignoreCase)
    is ExtractionMethod.SmartAmountDetection -> ExtractionMethodDto.SmartAmountDetection(occurrence)
    is ExtractionMethod.SmartDateDetection -> ExtractionMethodDto.SmartDateDetection(occurrence)
    is ExtractionMethod.SmartNumberDetection -> ExtractionMethodDto.SmartNumberDetection(occurrence)
    is ExtractionMethod.SmartTimeDetection -> ExtractionMethodDto.SmartTimeDetection(occurrence)
    ExtractionMethod.SmartCodeDetection -> ExtractionMethodDto.SmartCodeDetection
}

/**
 * Converts a wire/stored method to the domain model. Throws [SerializationException] for
 * [ExtractionMethodDto.Unsupported] (a method this build cannot run, e.g. the removed
 * `fixed_position` / `json_path`); callers decide whether to drop the field or fail.
 */
internal fun ExtractionMethodDto.toDomain(): ExtractionMethod = when (this) {
    ExtractionMethodDto.Unsupported -> throw SerializationException("Unsupported extraction method")
    is ExtractionMethodDto.TextBetweenAnchors -> ExtractionMethod.TextBetweenAnchors(startAnchor, endAnchor, ignoreCase)
    is ExtractionMethodDto.RegexPattern -> ExtractionMethod.RegexPattern(pattern, captureGroup)
    is ExtractionMethodDto.TextAfterKeyword -> ExtractionMethod.TextAfterKeyword(keyword, maxLength, ignoreCase)
    is ExtractionMethodDto.TextBeforeKeyword -> ExtractionMethod.TextBeforeKeyword(keyword, ignoreCase)
    is ExtractionMethodDto.LineExtraction -> ExtractionMethod.LineExtraction(lineNumber)
    is ExtractionMethodDto.SplitByDelimiter -> ExtractionMethod.SplitByDelimiter(delimiter, takeIndex)
    is ExtractionMethodDto.ContainsText -> ExtractionMethod.ContainsText(terms, ignoreCase)
    is ExtractionMethodDto.SmartAmountDetection -> ExtractionMethod.SmartAmountDetection(occurrence)
    is ExtractionMethodDto.SmartDateDetection -> ExtractionMethod.SmartDateDetection(occurrence)
    is ExtractionMethodDto.SmartNumberDetection -> ExtractionMethod.SmartNumberDetection(occurrence)
    is ExtractionMethodDto.SmartTimeDetection -> ExtractionMethod.SmartTimeDetection(occurrence)
    ExtractionMethodDto.SmartCodeDetection -> ExtractionMethod.SmartCodeDetection
}

private fun RuleAction.toDto(webhookRefs: Map<String, String>?): ActionDto = ActionDto(
    id = id,
    type = type.toWireString(ActionType.serializer()),
    isEnabled = isEnabled,
    config = exportedConfig(webhookRefs),
    fields = fields.map { it.toDto() },
)

/**
 * Shared export ([webhookRefs] non-null) swaps the webhook id for its file-local ref and strips every
 * device-local key ([DeviceLocalActionConfig]); a draft ([webhookRefs] null) keeps the config as is.
 */
private fun RuleAction.exportedConfig(webhookRefs: Map<String, String>?): Map<String, String> {
    if (webhookRefs == null) return config
    val withRef = if (type == ActionType.SEND_WEBHOOK) config.withWebhookRef(webhookRefs) else config
    return DeviceLocalActionConfig.strip(type, withRef)
}

/** A webhook action pointing at neither a file-local ref nor a local id has no target: the user must pick one. */
private fun RuleAction.needsSetupAfterImport(): Boolean = type == ActionType.SEND_WEBHOOK && WEBHOOK_REF_KEY !in config && WEBHOOK_ID_KEY !in config

private fun ActionDto.toDomainOrNull(): RuleAction? {
    val actionType = type.fromWireStringOrNull(ActionType.serializer()) ?: return null
    val action = RuleAction(id = id, type = actionType, isEnabled = isEnabled, config = config, fields = fields.mapNotNull { it.toDomainOrNull() }.toImmutableList())
    return when {
        // Open an app without an app can never run: drop it as an unsupported action would be.
        actionType == ActionType.OPEN_APP && action.getOpenAppPackage() == null -> null
        action.needsSetupAfterImport() -> action.copy(isEnabled = false)
        else -> action
    }
}

/** Swaps the database webhook id for its file-local ref (or drops the target when it isn't exported). */
private fun Map<String, String>.withWebhookRef(refs: Map<String, String>): Map<String, String> {
    val ref = this[WEBHOOK_ID_KEY]?.let { refs[it] }
    return (this - WEBHOOK_ID_KEY) + listOfNotNull(ref?.let { WEBHOOK_REF_KEY to it })
}
