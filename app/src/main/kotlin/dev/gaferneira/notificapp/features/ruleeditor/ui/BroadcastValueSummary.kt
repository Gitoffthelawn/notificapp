package dev.gaferneira.notificapp.features.ruleeditor.ui

import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.domain.model.WEBHOOK_FIELD_ID_PREFIX
import dev.gaferneira.notificapp.domain.model.WEBHOOK_TOKEN_REGEX

private val broadcastTokenLabels = mapOf(
    "title" to R.string.broadcast_token_title,
    "content" to R.string.broadcast_token_content,
    "app_name" to R.string.broadcast_token_app_name,
    "package_name" to R.string.broadcast_token_package_name,
    "timestamp" to R.string.broadcast_token_timestamp,
    "raw_content" to R.string.broadcast_token_raw_content,
)

internal fun broadcastValueSummary(
    template: String,
    fieldNames: Map<String, String>,
    labelForResource: (Int) -> String,
): String = WEBHOOK_TOKEN_REGEX.replace(template) { match ->
    val token = match.groupValues[1]
    broadcastTokenLabels[token]?.let(labelForResource)
        ?: fieldNames[token.removePrefix(WEBHOOK_FIELD_ID_PREFIX)].takeIf { token.startsWith(WEBHOOK_FIELD_ID_PREFIX) }
        ?: match.value
}
