package dev.gaferneira.notificapp.core.notification.action.opennotification

import dev.gaferneira.notificapp.domain.model.LockedBehavior

internal sealed interface OpenNotificationPlan {
    data object SendNow : OpenNotificationPlan
    data object Direct : OpenNotificationPlan
    data object Prompt : OpenNotificationPlan
    data class Skip(val reason: OpenNotificationSkipReason) : OpenNotificationPlan
}

internal enum class OpenNotificationSkipReason {
    DEVICE_LOCKED,
    PROMPT_BLOCKED,
}

internal object OpenNotificationPlanner {
    fun plan(
        isActivity: Boolean,
        isLocked: Boolean,
        canOpenDirectly: Boolean,
        canPrompt: Boolean,
        lockedBehavior: LockedBehavior,
    ): OpenNotificationPlan = when {
        !isActivity -> OpenNotificationPlan.SendNow
        isLocked && lockedBehavior == LockedBehavior.SKIP -> OpenNotificationPlan.Skip(OpenNotificationSkipReason.DEVICE_LOCKED)
        canOpenDirectly -> OpenNotificationPlan.Direct
        canPrompt -> OpenNotificationPlan.Prompt
        else -> OpenNotificationPlan.Skip(OpenNotificationSkipReason.PROMPT_BLOCKED)
    }
}
