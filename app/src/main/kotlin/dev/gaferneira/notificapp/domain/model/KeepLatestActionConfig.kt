package dev.gaferneira.notificapp.domain.model

/** Configuration key for the scope of a keep-latest action. Absent or unrecognized means [KeepLatestScope.CONVERSATION]. */
const val KEEP_LATEST_SCOPE_KEY = "keep_latest_scope"

/** Which older notifications a [ActionType.KEEP_LATEST] action takes down. */
enum class KeepLatestScope {
    /** Those of the new notification's conversation. */
    CONVERSATION,

    /** All of the app's that the rule matched. */
    APP,
}

fun RuleAction.getKeepLatestScope(): KeepLatestScope = config[KEEP_LATEST_SCOPE_KEY]
    ?.let { raw -> KeepLatestScope.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } }
    ?: KeepLatestScope.CONVERSATION
