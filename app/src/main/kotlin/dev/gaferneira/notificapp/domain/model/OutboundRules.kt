package dev.gaferneira.notificapp.domain.model

/**
 * Whether the action forwards notification data to another destination.
 * [ActionType.SEND_REPLY] replies within the source conversation.
 */
val ActionType.isOutbound: Boolean
    get() = when (this) {
        ActionType.SEND_WEBHOOK -> true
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
            else -> null
        }
    }.toSet()

fun Rule.needsOutboundAuthorization(previous: Rule?): Boolean = isArmedOutbound &&
    (previous == null || !previous.isArmedOutbound || !previous.outboundDestinations().containsAll(outboundDestinations()))
