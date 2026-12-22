package dev.gaferneira.notificapp.core.notification.action

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.notification.outbound.OnOutboundSentUseCase
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.BroadcastConfig
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getBroadcastConfig
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import javax.inject.Inject

class SendBroadcastActionExecutor @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val sender: BroadcastSender,
    private val targets: BroadcastTargetLookup,
    private val onOutboundSent: OnOutboundSentUseCase,
) : RuleAwareActionExecutor {

    override suspend fun execute(
        notification: Notification,
        action: RuleAction,
        extractedFields: ExtractedFields,
        rule: Rule?,
    ): ActionOutcome {
        val config = action.getBroadcastConfig()
        val problems = config.validate()
        if (problems.isNotEmpty()) {
            Timber.w("Skipping send_broadcast action %s: %s", action.id, problems)
            return ActionOutcome.SKIPPED
        }
        return runCatching { send(config, notification, extractedFields, rule) }.getOrElse { failure ->
            if (failure is CancellationException) throw failure
            Timber.w(failure, "send_broadcast action %s failed", action.id)
            ActionOutcome.FAILED
        }
    }

    private suspend fun send(
        config: BroadcastConfig,
        notification: Notification,
        extractedFields: ExtractedFields,
        rule: Rule?,
    ): ActionOutcome {
        val destination = if (config.targetPackage == null) {
            context.getString(R.string.broadcast_listeners, config.action)
        } else {
            targets.appLabel(config.targetPackage)
        }
        if (destination == null) {
            Timber.w("Skipping send_broadcast: target package unavailable")
            return ActionOutcome.SKIPPED
        }

        sender.send(config.toIntent(notification, extractedFields))

        // The broadcast has already been sent even if recording it fails.
        runCatching { onOutboundSent(rule, destination) }.onFailure { failure ->
            if (failure is CancellationException) throw failure
            Timber.w(failure, "Could not record send_broadcast")
        }
        return ActionOutcome.SUCCESS
    }

    private fun BroadcastConfig.toIntent(notification: Notification, extractedFields: ExtractedFields): Intent = Intent(action).apply {
        targetPackage?.let {
            setPackage(it)
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
        }
        val builtins = builtinTokenValues(notification)
        this@toIntent.extras.forEach { extra ->
            val value = substituteTemplate(extra.valueTemplate, resolveToken = { resolveTemplateToken(it, builtins, extractedFields) })
            putExtra(extra.key, value)
        }
    }
}
