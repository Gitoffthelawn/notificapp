package dev.gaferneira.notificapp.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val BROADCAST_PRESET_KEY = "broadcast_preset"
const val BROADCAST_ACTION_KEY = "broadcast_action"
const val BROADCAST_PACKAGE_KEY = "broadcast_package"
const val BROADCAST_EXTRAS_KEY = "broadcast_extras"

private const val DEFAULT_ACTION = "dev.gaferneira.notificapp.RULE_MATCHED"
internal const val NTFY_PACKAGE = "io.heckel.ntfy"
internal const val NTFY_TOPIC_KEY = "topic"
internal const val NTFY_BASE_URL_KEY = "base_url"

/** Characters and length ntfy accepts; it silently drops messages for any other topic. */
private val ntfyTopicPattern = Regex("[-_A-Za-z0-9]{1,64}")
private val intentActionPattern = Regex("[A-Za-z0-9._]+")
private val packagePattern = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

enum class BroadcastPreset(val id: String) {
    AUTOMATION("automation"),
    HOME_ASSISTANT("home_assistant"),
    NTFY("ntfy"),
    CUSTOM("custom"),
}

@Serializable
data class BroadcastExtra(val key: String, @SerialName("value") val valueTemplate: String)

data class BroadcastConfig(
    val preset: BroadcastPreset,
    val action: String,
    val targetPackage: String?,
    val extras: List<BroadcastExtra>,
) {
    fun validate(): List<BroadcastConfigProblem> = buildList {
        if ('.' !in action || !intentActionPattern.matches(action)) add(BroadcastConfigProblem.INVALID_ACTION)
        if (!targetPackage.isNullOrBlank() && !packagePattern.matches(targetPackage)) add(BroadcastConfigProblem.INVALID_PACKAGE)
        if (extras.any { it.key.isBlank() }) add(BroadcastConfigProblem.BLANK_EXTRA_KEY)
        if (extras.distinctBy { it.key }.size != extras.size) add(BroadcastConfigProblem.DUPLICATE_EXTRA_KEY)
        if (preset == BroadcastPreset.NTFY) addAll(validateNtfy())
    }

    private fun validateNtfy(): List<BroadcastConfigProblem> = buildList {
        if (targetPackage != NTFY_PACKAGE) add(BroadcastConfigProblem.NTFY_PACKAGE_REQUIRED)
        val topic = extras.firstOrNull { it.key == NTFY_TOPIC_KEY }?.valueTemplate.orEmpty()
        // A topic with {{tokens}} is only known when the rule runs.
        when {
            topic.isBlank() -> add(BroadcastConfigProblem.NTFY_TOPIC_REQUIRED)
            !WEBHOOK_TOKEN_REGEX.containsMatchIn(topic) && !ntfyTopicPattern.matches(topic) -> add(BroadcastConfigProblem.NTFY_TOPIC_INVALID)
        }
        if (extras.none { it.key == "message" && it.valueTemplate.isNotBlank() }) add(BroadcastConfigProblem.NTFY_MESSAGE_REQUIRED)
    }
}

enum class BroadcastConfigProblem {
    INVALID_ACTION,
    INVALID_PACKAGE,
    BLANK_EXTRA_KEY,
    DUPLICATE_EXTRA_KEY,
    NTFY_PACKAGE_REQUIRED,
    NTFY_TOPIC_REQUIRED,
    NTFY_TOPIC_INVALID,
    NTFY_MESSAGE_REQUIRED,
}

fun BroadcastPreset.defaults(): BroadcastConfig = when (this) {
    BroadcastPreset.AUTOMATION, BroadcastPreset.HOME_ASSISTANT, BroadcastPreset.CUSTOM -> BroadcastConfig(
        this,
        DEFAULT_ACTION,
        null,
        listOf(
            BroadcastExtra("title", "{{title}}"),
            BroadcastExtra("text", "{{content}}"),
            BroadcastExtra("app", "{{app_name}}"),
            BroadcastExtra("package", "{{package_name}}"),
        ),
    )
    BroadcastPreset.NTFY -> BroadcastConfig(
        this,
        "$NTFY_PACKAGE.SEND_MESSAGE",
        NTFY_PACKAGE,
        listOf(BroadcastExtra("topic", ""), BroadcastExtra("title", "{{title}}"), BroadcastExtra("message", "{{content}}")),
    )
}

fun RuleAction.getBroadcastAction(): String = config[BROADCAST_ACTION_KEY] ?: DEFAULT_ACTION

fun RuleAction.getBroadcastPackage(): String? = config[BROADCAST_PACKAGE_KEY]?.takeIf { it.isNotBlank() }

/** Reads the ordered extras, treating an unreadable array as empty. */
fun RuleAction.getBroadcastExtras(): List<BroadcastExtra> = config[BROADCAST_EXTRAS_KEY]
    ?.let { raw -> runCatching { Json.decodeFromString<List<BroadcastExtra>>(raw) }.getOrNull() }
    .orEmpty()

/** The ntfy topic this action publishes to, or null when it doesn't target ntfy or has no topic. */
fun RuleAction.getNtfyTopic(): String? = getBroadcastExtras()
    .takeIf { type == ActionType.SEND_BROADCAST && getBroadcastPackage() == NTFY_PACKAGE }
    ?.firstOrNull { it.key == NTFY_TOPIC_KEY }
    ?.valueTemplate
    ?.takeIf { it.isNotBlank() }

fun RuleAction.getBroadcastConfig(): BroadcastConfig = BroadcastConfig(
    preset = BroadcastPreset.entries.firstOrNull { it.id == config[BROADCAST_PRESET_KEY] } ?: BroadcastPreset.CUSTOM,
    action = getBroadcastAction(),
    targetPackage = getBroadcastPackage(),
    extras = getBroadcastExtras(),
)

internal fun BroadcastConfig.toActionConfig(): Map<String, String> = buildMap {
    put(BROADCAST_PRESET_KEY, preset.id)
    put(BROADCAST_ACTION_KEY, action)
    targetPackage?.takeIf { it.isNotBlank() }?.let { put(BROADCAST_PACKAGE_KEY, it) }
    put(BROADCAST_EXTRAS_KEY, Json.encodeToString(extras))
}
