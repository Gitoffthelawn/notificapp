package dev.gaferneira.notificapp.core.notification.action.opennotification

import dev.gaferneira.notificapp.domain.action.ActionExecutor
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getLockedBehavior
import dev.gaferneira.notificapp.domain.model.getOpenAppName
import dev.gaferneira.notificapp.domain.model.getOpenAppPackage
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import javax.inject.Inject

/** Opens the launcher activity of the app chosen in the action; the notification's own tap target is not used. */
internal class OpenAppActionExecutor @Inject constructor(
    private val launchTargets: AppLaunchTargets,
    private val dispatcher: OpenTargetDispatcher,
) : ActionExecutor {

    override suspend fun execute(notification: Notification, action: RuleAction, extractedFields: ExtractedFields): ActionOutcome = runCatching { open(notification, action) }.getOrElse { e ->
        if (e is CancellationException) throw e
        Timber.e(e, "Could not open the chosen app")
        ActionOutcome.FAILED
    }

    private fun open(notification: Notification, action: RuleAction): ActionOutcome {
        val key = notification.sbnKey
        val packageName = action.getOpenAppPackage()
        if (key == null || packageName == null) return ActionOutcome.SKIPPED
        val appName = action.getOpenAppName() ?: packageName
        return launchTargets.target(packageName)?.let { target ->
            dispatcher.dispatch(
                OpenTargetRequest(key, target, appName, notification.title, action.getLockedBehavior(), OpenAlertKind.App(packageName)),
            )
        } ?: ActionOutcome.SKIPPED
    }
}
