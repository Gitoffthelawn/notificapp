package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionBodyTap
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionButton
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionNotification
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionNotifier
import dev.gaferneira.notificapp.core.notification.action.quickactions.PostResult
import dev.gaferneira.notificapp.core.notification.action.quickactions.QuickActionBuild
import dev.gaferneira.notificapp.core.notification.action.quickactions.QuickActionHandlerResolver
import dev.gaferneira.notificapp.core.notification.action.quickactions.QuickActionTargetBuilder
import dev.gaferneira.notificapp.domain.action.ActionExecutor
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.QuickActionsBodyTap
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getQuickActionButtons
import dev.gaferneira.notificapp.domain.model.getQuickActionsBodyTap
import dev.gaferneira.notificapp.domain.model.getQuickActionsTextTemplate
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import javax.inject.Inject

/** Resolves the configured buttons against a matched notification and posts the usable ones in order. */
class QuickActionsActionExecutor
@Inject
constructor(
    private val targetBuilder: QuickActionTargetBuilder,
    private val handlerResolver: QuickActionHandlerResolver,
    private val notifier: CompanionNotifier,
    private val controllerHolder: SystemNotificationControllerHolder,
) : ActionExecutor {
    override suspend fun execute(
        notification: Notification,
        action: RuleAction,
        extractedFields: ExtractedFields,
    ): ActionOutcome {
        val originalKey = notification.sbnKey?.takeIf { it.isNotBlank() } ?: return skipped("missing source notification key")

        return runCatching { postCompanion(originalKey, notification, action, extractedFields) }.getOrElse { e ->
            if (e is CancellationException) throw e
            Timber.e(e, "Failed to post quick actions for action ${action.id}")
            ActionOutcome.FAILED
        }
    }

    private fun postCompanion(
        originalKey: String,
        notification: Notification,
        action: RuleAction,
        extractedFields: ExtractedFields,
    ): ActionOutcome {
        val builtins = builtinTokenValues(notification)
        val resolveToken = { token: String -> resolveTemplateToken(token, builtins, extractedFields) }
        val buttons =
            action.getQuickActionButtons().mapNotNull { button ->
                val result = targetBuilder.build(button, resolveToken) { extractedFields.findById(it)?.value }
                (result as? QuickActionBuild.Ready)
                    ?.target
                    ?.takeIf(handlerResolver::canHandle)
                    ?.let { CompanionButton(button.label, button.kind, it) }
            }
        if (buttons.isEmpty()) return skipped("no usable buttons")

        val sourceTitle = notification.title?.takeIf { it.isNotBlank() }
        val title = if (sourceTitle == null) notification.appName else "${notification.appName} · $sourceTitle"
        val bodyTap =
            when (action.getQuickActionsBodyTap()) {
                QuickActionsBodyTap.ORIGINAL -> CompanionBodyTap.Original(controllerHolder.get()?.originalContentIntent(originalKey))
                QuickActionsBodyTap.DETAILS -> CompanionBodyTap.Details
            }
        val text = action.getQuickActionsTextTemplate()?.let { substituteTemplate(it, resolveToken) } ?: notification.content.orEmpty()
        val companion =
            CompanionNotification(
                originalKey = originalKey,
                notificationId = notification.id,
                title = title,
                text = text,
                bodyTap = bodyTap,
                buttons = buttons,
            )
        return when (notifier.post(companion)) {
            PostResult.POSTED -> ActionOutcome.SUCCESS
            PostResult.BLOCKED -> ActionOutcome.FAILED
        }
    }

    private fun skipped(reason: String): ActionOutcome {
        Timber.d("Quick actions skipped: $reason")
        return ActionOutcome.SKIPPED
    }
}
