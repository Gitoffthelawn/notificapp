package dev.gaferneira.notificapp.core.notification.action.opennotification

import dev.gaferneira.notificapp.core.notification.action.SystemNotificationControllerHolder
import dev.gaferneira.notificapp.domain.action.ActionExecutor
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getLockedBehavior
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import javax.inject.Inject

internal class OpenNotificationActionExecutor @Inject constructor(
    private val controllers: SystemNotificationControllerHolder,
    platform: OpenNotificationPlatform,
    capability: OpenNotificationCapability,
    direct: OpenNotificationDirectLauncher,
    prompt: OpenNotificationPromptNotifier,
) : ActionExecutor {
    private val dispatcher = OpenTargetDispatcher(platform, capability, direct, prompt)

    override suspend fun execute(notification: Notification, action: RuleAction, extractedFields: ExtractedFields): ActionOutcome = runCatching { open(notification, action.getLockedBehavior()) }.getOrElse { e ->
        if (e is CancellationException) throw e
        Timber.e(e, "Could not dispatch the notification's tap target")
        ActionOutcome.FAILED
    }

    private fun open(notification: Notification, behavior: LockedBehavior): ActionOutcome {
        val key = notification.sbnKey ?: return ActionOutcome.SKIPPED
        // This runs in phase one so a Dismiss in the same rule cannot remove the target first.
        val target = controllers.get()?.originalContentIntent(key)
        return target?.let {
            dispatcher.dispatch(OpenTargetRequest(key, it, notification.appName, notification.title, behavior, OpenAlertKind.Notification))
        } ?: ActionOutcome.SKIPPED
    }
}
