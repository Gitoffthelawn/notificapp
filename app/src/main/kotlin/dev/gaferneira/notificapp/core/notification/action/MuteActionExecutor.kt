package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.domain.action.ActionExecutor
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.RuleAction
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import javax.inject.Inject

/**
 * Executes [dev.gaferneira.notificapp.domain.model.ActionType.MUTE_NOTIFICATION] (BETA) through the
 * currently connected [SystemNotificationController]: the notification leaves the shade for a moment and
 * returns without sound.
 *
 * A notification that is gone or ongoing cannot be snoozed, so it yields [ActionOutcome.SKIPPED].
 * [ActionOutcome.SUCCESS] only means the mute was *requested*: Android may not honour it, and a short
 * sound may already have been heard. The repost is marked as an expected release, so its rules do not
 * run again.
 */
class MuteActionExecutor @Inject constructor(
    private val controllerHolder: SystemNotificationControllerHolder,
    private val releaseTracker: SnoozeReleaseTracker,
) : ActionExecutor {

    override suspend fun execute(notification: Notification, action: RuleAction, extractedFields: ExtractedFields): ActionOutcome {
        val controller = controllerHolder.get()
        val sbnKey = notification.sbnKey
        return when {
            controller == null -> skipped(notification, "listener not connected")
            sbnKey == null -> skipped(notification, "no SBN key")
            else -> requestMute(controller, sbnKey, notification)
        }
    }

    private suspend fun requestMute(controller: SystemNotificationController, sbnKey: String, notification: Notification): ActionOutcome = runCatching {
        if (controller.isDismissable(sbnKey)) {
            // Marked before the request: the repost must not be processed again.
            releaseTracker.markPending(sbnKey, MUTE_SNOOZE_MILLIS, marginMs = REPOST_MARGIN_MILLIS)
            controller.mute(sbnKey)
            ActionOutcome.SUCCESS
        } else {
            skipped(notification, "no longer live, or ongoing")
        }
    }.getOrElse { e ->
        if (e is CancellationException) throw e
        Timber.e(e, "Failed to mute notification ${notification.id}")
        releaseTracker.clear(sbnKey)
        ActionOutcome.FAILED
    }

    private fun skipped(notification: Notification, why: String): ActionOutcome {
        Timber.w("Cannot mute notification ${notification.id}: $why")
        return ActionOutcome.SKIPPED
    }

    private companion object {
        /** Short, so a snooze Android ignored does not hide the notification's next update from its rules. */
        const val REPOST_MARGIN_MILLIS = 60_000L
    }
}
