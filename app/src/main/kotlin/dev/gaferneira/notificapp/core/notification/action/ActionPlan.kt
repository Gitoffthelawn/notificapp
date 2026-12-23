package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.MuteMode
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getMuteMode
import dev.gaferneira.notificapp.domain.model.isTerminal
import dev.gaferneira.notificapp.domain.model.needsLiveNotification

/**
 * Pure plan for executing the actions of every rule that matched one notification, in this order:
 *
 * - **Before the mute** ([beforeMute]): each rule's enabled actions that need the notification live
 *   ([needsLiveNotification]), in list order.
 * - **Mute**: at most one mute executes for the notification and every action in [mutes] records its
 *   outcome. It is [mute], the first enabled "every match" [ActionType.MUTE_NOTIFICATION] in match order;
 *   without one, the first of [repeatMutes] (the "only repeats" ones) for which the notification is a repeat,
 *   which only run time knows.
 * - **Phase one** ([phaseOne]): each rule's remaining enabled non-terminal actions, in list order.
 * - **Phase two** ([terminal]): at most one terminal action ([ActionType.isTerminal]). The first
 *   enabled dismiss in match order wins; without any dismiss, the first enabled snooze wins.
 * - Every other enabled terminal action is listed in [suppressed] and must be recorded as
 *   `ActionOutcome.SUPPRESSED` without being executed.
 *
 * With a [terminal], the mute must wait for it and only runs if it left the notification visible.
 *
 * All lists are indexed like the input: index `i` is the `i`-th matched rule. Pass an empty list for
 * a rule that must not act (dry-run).
 */
class ActionPlan private constructor(
    val beforeMute: List<List<RuleAction>>,
    val mutes: List<List<RuleAction>>,
    val phaseOne: List<List<RuleAction>>,
    val terminal: Pick?,
    val suppressed: List<List<RuleAction>>,
) {
    /** An [action] that actually executes, owned by the rule at [ruleIndex]. */
    data class Pick(val ruleIndex: Int, val action: RuleAction)

    private val mutePicks = mutes.flatMapIndexed { index, actions -> actions.map { Pick(index, it) } }

    /** The mute that runs whatever the notification's conversation is. */
    val mute: Pick? = mutePicks.firstOrNull { it.action.getMuteMode() == MuteMode.EVERY_MATCH }

    /** The mutes that only run for a repeat of their conversation, in match order. */
    val repeatMutes: List<Pick> = mutePicks.filter { it.action.getMuteMode() == MuteMode.ONLY_REPEATS }

    companion object {
        fun of(actionsPerRule: List<List<RuleAction>>): ActionPlan {
            val enabled = actionsPerRule.map { actions -> actions.filter { it.isEnabled } }
            val mutes = enabled.map { actions -> actions.filter { it.type == ActionType.MUTE_NOTIFICATION } }
            val beforeMute = enabled.map { actions -> actions.filter { it.type.needsLiveNotification } }
            val phaseOne = enabled.map { actions ->
                actions.filterNot { it.type.isTerminal || it.type.needsLiveNotification || it.type == ActionType.MUTE_NOTIFICATION }
            }
            val terminals = enabled.flatMapIndexed { index, actions ->
                actions.filter { it.type.isTerminal }.map { Pick(index, it) }
            }
            val winner = terminals.firstOrNull { it.action.type == ActionType.DISMISS_NOTIFICATION }
                ?: terminals.firstOrNull()
            val suppressed = enabled.indices.map { index ->
                terminals.filter { it.ruleIndex == index && it != winner }.map { it.action }
            }
            return ActionPlan(beforeMute, mutes, phaseOne, winner, suppressed)
        }
    }
}
