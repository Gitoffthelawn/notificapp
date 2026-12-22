package dev.gaferneira.notificapp.core.notification.action.opennotification

import dev.gaferneira.notificapp.core.notification.action.quickactions.OriginalContentIntent
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import timber.log.Timber
import javax.inject.Inject

/** What to open for one matched notification, and how to name it to the user. */
internal data class OpenTargetRequest(
    val sbnKey: String,
    val target: OriginalContentIntent,
    val appName: String,
    val sourceTitle: String?,
    val lockedBehavior: LockedBehavior,
    val alert: OpenAlertKind,
)

/** Opens a target by the route this phone allows (ADR 018), shared by the actions that open something. */
internal class OpenTargetDispatcher @Inject constructor(
    private val platform: OpenNotificationPlatform,
    private val capability: OpenNotificationCapability,
    private val direct: OpenNotificationDirectLauncher,
    private val prompt: OpenNotificationPromptNotifier,
) {
    fun dispatch(request: OpenTargetRequest): ActionOutcome = when (val plan = plan(request.target, request.lockedBehavior)) {
        OpenNotificationPlan.SendNow -> {
            platform.send(request.target)
            ActionOutcome.SUCCESS
        }
        OpenNotificationPlan.Direct -> {
            direct.launch(request.target, request.appName, request.lockedBehavior)
            ActionOutcome.SUCCESS
        }
        OpenNotificationPlan.Prompt -> {
            val posted = prompt.post(request.sbnKey, request.appName, request.sourceTitle, request.target, request.alert)
            if (posted) ActionOutcome.SUCCESS else ActionOutcome.SKIPPED
        }
        is OpenNotificationPlan.Skip -> {
            Timber.d("Skipping open target: %s", plan.reason)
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
