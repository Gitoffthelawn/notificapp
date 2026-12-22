package dev.gaferneira.notificapp.core.notification.action.opennotification

import dev.gaferneira.notificapp.core.notification.action.SystemNotificationControllerHolder
import dev.gaferneira.notificapp.core.notification.action.quickactions.OriginalContentIntent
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
    private val platform: OpenNotificationPlatform,
    private val capability: OpenNotificationCapability,
    private val direct: OpenNotificationDirectLauncher,
    private val prompt: OpenNotificationPromptNotifier,
) : ActionExecutor {

    override suspend fun execute(notification: Notification, action: RuleAction, extractedFields: ExtractedFields): ActionOutcome = runCatching { open(notification, action.getLockedBehavior()) }.getOrElse { e ->
        if (e is CancellationException) throw e
        Timber.e(e, "Could not dispatch the notification's tap target")
        ActionOutcome.FAILED
    }

    private fun open(notification: Notification, behavior: LockedBehavior): ActionOutcome {
        val key = notification.sbnKey ?: return ActionOutcome.SKIPPED
        // This runs in phase one so a Dismiss in the same rule cannot remove the target first.
        val target = controllers.get()?.originalContentIntent(key)
        return target?.let { dispatch(notification, key, it, behavior) } ?: ActionOutcome.SKIPPED
    }

    private fun dispatch(
        notification: Notification,
        key: String,
        target: OriginalContentIntent,
        behavior: LockedBehavior,
    ): ActionOutcome = when (val plan = plan(target, behavior)) {
        OpenNotificationPlan.SendNow -> {
            platform.send(target)
            ActionOutcome.SUCCESS
        }
        OpenNotificationPlan.Direct -> {
            direct.launch(target, notification.appName, behavior)
            ActionOutcome.SUCCESS
        }
        OpenNotificationPlan.Prompt -> {
            if (prompt.post(key, notification.appName, notification.title, target)) ActionOutcome.SUCCESS else ActionOutcome.SKIPPED
        }
        is OpenNotificationPlan.Skip -> {
            Timber.d("Skipping open notification: %s", plan.reason)
            ActionOutcome.SKIPPED
        }
    }

    private fun plan(target: OriginalContentIntent, behavior: LockedBehavior): OpenNotificationPlan {
        val isActivity = platform.isActivity(target)
        val isLocked = isActivity && platform.isLockedOrLocking()
        val canLaunch = isActivity && !(isLocked && behavior == LockedBehavior.SKIP)
        val canOpenDirectly = canLaunch && capability.canOpenDirectly()
        val canPrompt = canLaunch && !canOpenDirectly && capability.canPrompt()
        return OpenNotificationPlanner.plan(isActivity, isLocked, canOpenDirectly, canPrompt, behavior)
    }
}
