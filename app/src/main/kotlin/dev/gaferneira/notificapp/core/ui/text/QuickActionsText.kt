package dev.gaferneira.notificapp.core.ui.text

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.ui.mapping.defaultLabelRes
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getBroadcastAction
import dev.gaferneira.notificapp.domain.model.getBroadcastPackage
import dev.gaferneira.notificapp.domain.model.getLockedBehavior
import dev.gaferneira.notificapp.domain.model.getOpenAppName
import dev.gaferneira.notificapp.domain.model.getQuickActionButtons
import dev.gaferneira.notificapp.domain.model.getTapActionTarget
import dev.gaferneira.notificapp.domain.model.muteRepeatsWindowMinutesOrNull
import dev.gaferneira.notificapp.util.formatDurationMinutes

@Composable
internal fun List<QuickActionButton>.quickActionsSummaryText(): String? {
    if (isEmpty()) return null
    val labels = map { it.label ?: stringResource(it.kind.defaultLabelRes()) }
    return stringResource(R.string.quick_actions_summary, labels.joinToString())
}

/** "Mute repeats (10 min)", for places that show no separate action name; null for any other mute. */
@Composable
internal fun muteRepeatsActionText(windowMinutes: Int?): String? = windowMinutes?.let {
    stringResource(R.string.mute_repeats_summary, formatDurationMinutes(it).asString())
}

@Composable
internal fun RuleAction.configuredActionText(): String? = when (type) {
    ActionType.MUTE_NOTIFICATION -> muteRepeatsWindowMinutesOrNull()?.let { stringResource(R.string.mute_repeats_card, formatDurationMinutes(it).asString()) }
    ActionType.TAP_NOTIFICATION_ACTION -> getTapActionTarget()?.summaryText()
    ActionType.QUICK_ACTIONS -> getQuickActionButtons().quickActionsSummaryText()
    ActionType.OPEN_NOTIFICATION -> getLockedBehavior().summaryText()
    ActionType.OPEN_APP -> openAppActionText(getOpenAppName(), getLockedBehavior())
    ActionType.SEND_BROADCAST -> stringResource(R.string.action_type_broadcast_summary, getBroadcastPackage() ?: getBroadcastAction())
    else -> null
}

/** What the action does, for places that show no separate action name: a lock option alone would hide it. */
@Composable
internal fun RuleAction.standaloneActionText(): String = when (type) {
    ActionType.OPEN_NOTIFICATION -> null
    ActionType.OPEN_APP -> openAppActionText(getOpenAppName(), behavior = null)
    ActionType.MUTE_NOTIFICATION -> muteRepeatsActionText(muteRepeatsWindowMinutesOrNull())
    else -> configuredActionText()
} ?: stringResource(type.ui().labelRes)
