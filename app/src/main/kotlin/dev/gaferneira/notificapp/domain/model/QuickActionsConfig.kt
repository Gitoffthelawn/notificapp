package dev.gaferneira.notificapp.domain.model

import java.net.URI
import java.net.URISyntaxException

const val QUICK_ACTIONS_MAX_BUTTONS = 3
const val QUICK_ACTIONS_BODY_TAP_KEY = "qa.body_tap"
const val QUICK_ACTIONS_TEXT_KEY = "qa.text"

const val QUICK_ACTION_TITLE_KEY = "title"
const val QUICK_ACTION_DATE_FIELD_KEY = "date_field"
const val QUICK_ACTION_TIME_FIELD_KEY = "time_field"
const val QUICK_ACTION_DURATION_MINUTES_KEY = "duration_minutes"
const val QUICK_ACTION_TEXT_KEY = "text"
const val QUICK_ACTION_QUERY_KEY = "query"
const val QUICK_ACTION_NUMBER_KEY = "number"
const val QUICK_ACTION_URL_KEY = "url"
const val DEFAULT_QUICK_ACTION_DURATION_MINUTES = 60

private const val BUTTON_KIND_KEY = "kind"
private const val BUTTON_LABEL_KEY = "label"

enum class QuickActionKind(val key: String) {
    CALENDAR("calendar"),
    SHARE("share"),
    COPY("copy"),
    MAPS("maps"),
    DIAL("dial"),
    OPEN_LINK("open_link"),
    DETAILS("details"),
    ;

    companion object {
        fun fromKey(key: String?): QuickActionKind? = entries.firstOrNull { it.key == key }
    }
}

enum class QuickActionsBodyTap(val key: String) {
    ORIGINAL("original"),
    DETAILS("details"),
    ;

    companion object {
        fun fromKey(key: String?): QuickActionsBodyTap = entries.firstOrNull { it.key == key } ?: ORIGINAL
    }
}

/**
 * Calendar selectors in [params] use raw field IDs. The config stores them as `field.<id>`
 * so [remapFieldReferences] can remap both selectors and template tokens when IDs change.
 */
data class QuickActionButton(
    val kind: QuickActionKind,
    val label: String? = null,
    val params: Map<String, String> = emptyMap(),
) {
    val titleTemplate: String? get() = params[QUICK_ACTION_TITLE_KEY]
    val dateFieldId: String? get() = params.nonBlank(QUICK_ACTION_DATE_FIELD_KEY)
    val timeFieldId: String? get() = params.nonBlank(QUICK_ACTION_TIME_FIELD_KEY)
    val durationMinutes: Int
        get() = params[QUICK_ACTION_DURATION_MINUTES_KEY]?.toIntOrNull()?.takeIf { it > 0 }
            ?: DEFAULT_QUICK_ACTION_DURATION_MINUTES
    val textTemplate: String? get() = params[QUICK_ACTION_TEXT_KEY]
    val queryTemplate: String? get() = params[QUICK_ACTION_QUERY_KEY]
    val numberTemplate: String? get() = params[QUICK_ACTION_NUMBER_KEY]
    val urlTemplate: String? get() = params[QUICK_ACTION_URL_KEY]
}

fun RuleAction.getQuickActionButtons(): List<QuickActionButton> = (0 until QUICK_ACTIONS_MAX_BUTTONS).mapNotNull { config.readQuickActionButton(it) }

fun RuleAction.getQuickActionsBodyTap(): QuickActionsBodyTap = QuickActionsBodyTap.fromKey(config[QUICK_ACTIONS_BODY_TAP_KEY])

fun RuleAction.getQuickActionsTextTemplate(): String? = config.nonBlank(QUICK_ACTIONS_TEXT_KEY)

fun quickActionsConfig(
    buttons: List<QuickActionButton>,
    bodyTap: QuickActionsBodyTap,
    textTemplate: String?,
): Map<String, String> = buildMap {
    put(QUICK_ACTIONS_BODY_TAP_KEY, bodyTap.key)
    textTemplate?.takeIf { it.isNotBlank() }?.let { put(QUICK_ACTIONS_TEXT_KEY, it) }
    buttons.take(QUICK_ACTIONS_MAX_BUTTONS).forEachIndexed { index, button ->
        putAll(button.toConfig(index))
    }
}

private fun QuickActionButton.toConfig(index: Int): Map<String, String> = buildMap {
    val prefix = buttonPrefix(index)
    put(prefix + BUTTON_KIND_KEY, kind.key)
    label?.takeIf { it.isNotBlank() }?.let { put(prefix + BUTTON_LABEL_KEY, it) }
    params.forEach { (key, value) ->
        when {
            key.isButtonMetadata() -> Unit
            kind.isCalendarField(key) -> put(prefix + key, WEBHOOK_FIELD_ID_PREFIX + value)
            else -> put(prefix + key, value)
        }
    }
}

private fun Map<String, String>.readQuickActionButton(index: Int): QuickActionButton? {
    val prefix = buttonPrefix(index)
    val kind = QuickActionKind.fromKey(get(prefix + BUTTON_KIND_KEY)) ?: return null
    val params = entries.mapNotNull { (key, value) ->
        key.removePrefix(prefix)
            .takeIf { key.startsWith(prefix) && !it.isButtonMetadata() }
            ?.let { param -> param to kind.decodeParam(param, value) }
    }.toMap()
    return QuickActionButton(kind, nonBlank(prefix + BUTTON_LABEL_KEY), params)
}

private fun QuickActionKind.decodeParam(key: String, value: String): String = if (isCalendarField(key)) value.removePrefix(WEBHOOK_FIELD_ID_PREFIX) else value

private fun QuickActionKind.isCalendarField(key: String): Boolean = this == QuickActionKind.CALENDAR && (key == QUICK_ACTION_DATE_FIELD_KEY || key == QUICK_ACTION_TIME_FIELD_KEY)

private fun buttonPrefix(index: Int): String = "qa.button.$index."

private fun String.isButtonMetadata(): Boolean = this == BUTTON_KIND_KEY || this == BUTTON_LABEL_KEY

private fun Map<String, String>.nonBlank(key: String): String? = get(key)?.takeIf { it.isNotBlank() }

private val literalWebAuthority = Regex("^https?://[^/?#]+", RegexOption.IGNORE_CASE)

/** The scheme and full authority must be literal, with a host that parses as HTTP(S). */
fun hasLiteralQuickActionWebHost(template: String): Boolean {
    val trimmed = template.trim()
    val authority = literalWebAuthority.find(trimmed) ?: return false
    val tokenStart = trimmed.indexOf("{{")
    return (tokenStart == -1 || tokenStart > authority.range.last) && parseQuickActionWebUri(authority.value) != null
}

internal fun parseQuickActionWebUri(value: String): URI? = try {
    URI(value).takeIf { uri ->
        (uri.scheme.equals("http", ignoreCase = true) || uri.scheme.equals("https", ignoreCase = true)) &&
            !uri.host.isNullOrBlank()
    }
} catch (_: URISyntaxException) {
    null
}
