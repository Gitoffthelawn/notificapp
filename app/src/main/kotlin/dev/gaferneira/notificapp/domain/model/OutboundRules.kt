package dev.gaferneira.notificapp.domain.model

/**
 * Whether the action forwards notification data to another destination.
 * [ActionType.SEND_REPLY] replies within the source conversation.
 */
val ActionType.isOutbound: Boolean
    get() = when (this) {
        ActionType.SEND_WEBHOOK, ActionType.SEND_BROADCAST -> true
        ActionType.SAVE_DATA,
        ActionType.DISMISS_NOTIFICATION,
        ActionType.SNOOZE_NOTIFICATION,
        ActionType.CREATE_ALARM,
        ActionType.FLASH_ALERT,
        ActionType.READ_ALOUD,
        ActionType.SEND_REPLY,
        ActionType.COPY_TO_CLIPBOARD,
        ActionType.TAP_NOTIFICATION_ACTION,
        ActionType.QUICK_ACTIONS,
        ActionType.OPEN_NOTIFICATION,
        ActionType.OPEN_APP,
        ActionType.MUTE_NOTIFICATION,
        ActionType.KEEP_LATEST,
        -> false
    }

val Rule.isArmedOutbound: Boolean
    get() = isActive && !isDryRun && actions.any { it.isEnabled && it.type.isOutbound }

fun Rule.outboundDestinations(): Set<String> = actions.asSequence()
    .filter { it.isEnabled && it.type.isOutbound }
    .mapNotNull { action ->
        when (action.type) {
            ActionType.SEND_WEBHOOK -> action.getWebhookId()?.let { id ->
                when (action.getWebhookPayloadMode()) {
                    WebhookPayloadMode.FIELDS -> "webhook:$id"
                    WebhookPayloadMode.TEMPLATE -> "webhook-template:${id.length}:$id:${action.getWebhookTemplate()}"
                }
            }
            ActionType.SEND_BROADCAST -> action.broadcastDestination() + action.ntfyRoute()
            else -> null
        }
    }.toSet()

fun Rule.needsOutboundAuthorization(previous: Rule?): Boolean = isArmedOutbound &&
    (previous == null || !previous.isArmedOutbound || !previous.outboundDestinations().containsAll(outboundDestinations()))

/** ntfy forwards off the phone, so its topic and server decide who reads the messages, not the package. */
private fun RuleAction.ntfyRoute(): String {
    if (getBroadcastPackage() != NTFY_PACKAGE) return ""
    val extras = getBroadcastExtras().associate { it.key to it.valueTemplate }
    val topic = extras[NTFY_TOPIC_KEY].orEmpty()
    return ":${topic.length}:$topic:${extras[NTFY_BASE_URL_KEY].orEmpty()}"
}

/** The receiving app (or implicit action), which is what the user sees as the destination. */
internal fun RuleAction.broadcastDestination(): String = "broadcast:${getBroadcastPackage() ?: "implicit:${getBroadcastAction()}"}"
