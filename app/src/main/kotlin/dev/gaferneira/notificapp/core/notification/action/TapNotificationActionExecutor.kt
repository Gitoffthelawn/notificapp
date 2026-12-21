package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.domain.action.ActionExecutor
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.TapActionTarget
import dev.gaferneira.notificapp.domain.model.getTapActionTarget
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import javax.inject.Inject

/** Dispatches a configured button on the live source notification through the listener. */
class TapNotificationActionExecutor @Inject constructor(
    private val controllerHolder: SystemNotificationControllerHolder,
) : ActionExecutor {

    override suspend fun execute(notification: Notification, action: RuleAction, extractedFields: ExtractedFields): ActionOutcome {
        val sbnKey = notification.sbnKey
        val target = action.getTapActionTarget()
        val controller = controllerHolder.get()

        return when {
            sbnKey == null -> skip(notification, "no SBN key")
            target == null -> skip(notification, "missing or invalid button target")
            controller == null -> skip(notification, "listener not connected")
            else -> dispatchTap(controller, notification, sbnKey, target)
        }
    }

    private fun dispatchTap(
        controller: SystemNotificationController,
        notification: Notification,
        sbnKey: String,
        target: TapActionTarget,
    ): ActionOutcome = runCatching {
        controller.tapAction(sbnKey, target)
    }.fold(
        onSuccess = { result ->
            when (result) {
                TapResult.Tapped -> ActionOutcome.SUCCESS
                TapResult.ListenerDisconnected -> skip(notification, "listener not connected")
                TapResult.NotificationGone -> skip(notification, "notification no longer live")
                TapResult.NoMatch -> skip(notification, "no matching button available")
                TapResult.RequiresUnlock -> skip(notification, "button requires unlocking while the device is locked")
            }
        },
        onFailure = { e ->
            if (e is CancellationException) throw e
            Timber.e(e, "Failed to tap a button on notification ${notification.id}")
            ActionOutcome.FAILED
        },
    )

    private fun skip(notification: Notification, reason: String): ActionOutcome {
        Timber.d("Cannot tap a button on notification ${notification.id}: $reason")
        return ActionOutcome.SKIPPED
    }
}
