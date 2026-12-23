package dev.gaferneira.notificapp.features.ruleeditor.domain

import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.MuteMode
import dev.gaferneira.notificapp.domain.model.RuleAction

/**
 * Replaces the legacy throttle snooze [snoozeId] with an "only repeats" mute of [windowMinutes]. A rule keeps
 * one mute: an existing one takes the mode and window (staying enabled if either was) and the snooze is
 * removed; otherwise the mute, with id [newId], takes the snooze's place. Unknown [snoozeId] changes nothing.
 */
fun List<RuleAction>.replacingWithMuteRepeats(snoozeId: String, windowMinutes: Int, newId: String): List<RuleAction> {
    val snooze = find { it.id == snoozeId } ?: return this
    val existing = find { it.type == ActionType.MUTE_NOTIFICATION }
    val mute = RuleAction.createMute(
        id = existing?.id ?: newId,
        mode = MuteMode.ONLY_REPEATS,
        windowMinutes = windowMinutes,
        isEnabled = snooze.isEnabled || existing?.isEnabled == true,
    )
    val replaced = existing?.id ?: snoozeId
    return map { if (it.id == replaced) mute else it }.filterNot { existing != null && it.id == snoozeId }
}
