package dev.gaferneira.notificapp.domain.model

/**
 * What happened to one action when a rule matched, snapshotted at execution time.
 *
 * The [type] is copied from the action as it was then, so history keeps its meaning after the action
 * (or the whole rule) is edited or deleted.
 *
 * @property actionId Id of the action at execution time; it may no longer exist
 * @property type The action's type at execution time
 * @property outcome How executing it turned out, or `null` when nothing was recorded (dry run, where
 *   actions never run, or an outcome this build does not know)
 * @property reason Optional stable snake_case code explaining the [outcome] (see [ActionResultReason]);
 *   `null` when none was recorded
 */
data class ActionResult(
    val actionId: String,
    val type: ActionType,
    val outcome: ActionOutcome?,
    val reason: String? = null,
)

/**
 * Stable codes stored in [ActionResult.reason]. Persisted verbatim: never rename a value, only add new
 * ones.
 */
object ActionResultReason {
    /** A snooze or a mute was dropped because a dismiss removed the notification. */
    const val SUPERSEDED_BY_DISMISS = "superseded_by_dismiss"

    /** A snooze or a mute was dropped because a snooze already handled the notification. */
    const val SUPERSEDED_BY_SNOOZE = "superseded_by_snooze"

    /** An "only repeats" mute left the notification alone, because it is the first of its conversation. */
    const val FIRST_ALERTED = "first_alerted"

    /** An "only repeats" mute silenced the notification, because its conversation had just alerted. */
    const val REPEAT_MUTED = "repeat_muted"

    /** A keep-latest dismissed the older notifications in its scope. */
    const val OLDER_DISMISSED = "older_dismissed"

    /** A keep-latest found nothing older to dismiss. */
    const val NOTHING_OLDER = "nothing_older"
}
