package dev.gaferneira.notificapp.domain.model

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

const val TAP_ACTION_MODE_KEY = "tap_action_mode"
const val TAP_ACTION_LABEL_VALUES_KEY = "tap_action_label_values"
const val TAP_ACTION_LABEL_OPERATOR_KEY = "tap_action_label_operator"
const val TAP_ACTION_LABEL_IGNORE_CASE_KEY = "tap_action_label_ignore_case"
const val TAP_ACTION_SEMANTIC_TYPE_KEY = "tap_action_semantic_type"
const val TAP_ACTION_POSITION_KEY = "tap_action_position"

private const val LABEL_MODE = "label"
private const val TYPE_MODE = "type"
private const val POSITION_MODE = "position"

/** Reads a configured button target, returning null for missing or malformed target data. */
fun RuleAction.getTapActionTarget(): TapActionTarget? = when (config[TAP_ACTION_MODE_KEY]) {
    LABEL_MODE -> config.readLabelTarget()
    TYPE_MODE -> config.readTypeTarget()
    POSITION_MODE -> config[TAP_ACTION_POSITION_KEY]?.toIntOrNull()
        ?.takeIf { it in TapActionTarget.Position.MIN..TapActionTarget.Position.MAX }
        ?.let { TapActionTarget.Position(it) }
    else -> null
}

fun tapActionTargetConfig(target: TapActionTarget): Map<String, String> = when (target) {
    is TapActionTarget.Label -> target.toConfig() + (TAP_ACTION_MODE_KEY to LABEL_MODE)
    is TapActionTarget.Type -> mapOf(
        TAP_ACTION_MODE_KEY to TYPE_MODE,
        TAP_ACTION_SEMANTIC_TYPE_KEY to target.type.key,
    ) + target.fallback?.toConfig().orEmpty()
    is TapActionTarget.Position -> mapOf(
        TAP_ACTION_MODE_KEY to POSITION_MODE,
        TAP_ACTION_POSITION_KEY to target.index.toString(),
    )
}

private fun TapActionTarget.Label.toConfig(): Map<String, String> = mapOf(
    TAP_ACTION_LABEL_VALUES_KEY to Json.encodeToString(values),
    TAP_ACTION_LABEL_OPERATOR_KEY to operator.name,
    TAP_ACTION_LABEL_IGNORE_CASE_KEY to ignoreCase.toString(),
)

private fun Map<String, String>.readLabelTarget(): TapActionTarget.Label? {
    val values = decodeLabelValues(get(TAP_ACTION_LABEL_VALUES_KEY))
    val operator = MatchingOperator.entries.firstOrNull { it.name == get(TAP_ACTION_LABEL_OPERATOR_KEY) }
    val ignoreCase = get(TAP_ACTION_LABEL_IGNORE_CASE_KEY)?.toBooleanStrictOrNull()
    return if (values.isNullOrEmpty() || operator == null || ignoreCase == null) {
        null
    } else {
        TapActionTarget.Label(values, operator, ignoreCase)
    }
}

private fun Map<String, String>.readTypeTarget(): TapActionTarget.Type? {
    val type = ButtonSemanticType.fromKey(get(TAP_ACTION_SEMANTIC_TYPE_KEY)) ?: return null
    val fallback = readLabelTarget()
    val hasFallback = containsKey(TAP_ACTION_LABEL_VALUES_KEY) ||
        containsKey(TAP_ACTION_LABEL_OPERATOR_KEY) ||
        containsKey(TAP_ACTION_LABEL_IGNORE_CASE_KEY)
    return if (hasFallback && fallback == null) null else TapActionTarget.Type(type, fallback)
}

private fun decodeLabelValues(raw: String?): List<String>? = raw?.let {
    try {
        Json.decodeFromString<List<String>>(it)
    } catch (_: SerializationException) {
        null
    }
}
