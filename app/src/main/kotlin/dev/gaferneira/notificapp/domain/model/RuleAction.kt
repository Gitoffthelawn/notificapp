package dev.gaferneira.notificapp.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json

/**
 * Domain model representing a rule action.
 *
 * Defines what to do when a rule matches a notification. Per-action-type config readers live in
 * sibling files as extension functions ([snoozeConfig] readers in `SnoozeActionConfig.kt`, alarm
 * readers in `AlarmActionConfig.kt`, flash readers in `FlashActionConfig.kt`, webhook readers in
 * `core/notification/action/WebhookActionConfig.kt`) so this class stays the shared model +
 * constructors, not a growing surface of every action type's accessors.
 */
@Immutable
@Serializable
data class RuleAction(
    val id: String,
    val type: ActionType,
    val isEnabled: Boolean = true,
    val config: Map<String, String> = emptyMap(),
    /**
     * Extraction fields owned by this action. Only populated for [ActionType.SAVE_DATA] - every
     * other action type leaves this empty. `RuleField` is structured (a sealed `ExtractionMethod`),
     * so it is a first-class property rather than a `config` map entry.
     *
     * `@Transient` (kotlinx.serialization): [RuleAction] is never encoded/decoded as a whole via
     * kotlinx.serialization directly - only through the `core/rulesharing/dto` DTO layer, which has
     * its own `List<FieldDto>` property. Marking this `@Transient` avoids requiring a `KSerializer`
     * for `ImmutableList<RuleField>` that would otherwise never be used.
     */
    @Transient
    val fields: ImmutableList<RuleField> = persistentListOf(),
) {
    companion object {
        /** Open the source notification's body-tap target. */
        fun createOpenNotification(
            id: String,
            lockedBehavior: LockedBehavior = LockedBehavior.ASK,
            isEnabled: Boolean = true,
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.OPEN_NOTIFICATION,
            isEnabled = isEnabled,
            config = mapOf(LOCKED_BEHAVIOR_KEY to lockedBehavior.configValue),
        )

        /** Open the launcher screen of [app]. */
        fun createOpenApp(
            id: String,
            app: AppInfo,
            lockedBehavior: LockedBehavior = LockedBehavior.ASK,
            isEnabled: Boolean = true,
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.OPEN_APP,
            isEnabled = isEnabled,
            config = mapOf(
                OPEN_APP_PACKAGE_KEY to app.packageName,
                OPEN_APP_LABEL_KEY to app.name,
                LOCKED_BEHAVIOR_KEY to lockedBehavior.configValue,
            ),
        )

        /**
         * Create a `SAVE_DATA` ("Extract data") action carrying the given fields.
         */
        fun createSaveData(
            id: String,
            fields: ImmutableList<RuleField> = persistentListOf(),
            isEnabled: Boolean = true,
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.SAVE_DATA,
            isEnabled = isEnabled,
            fields = fields,
        )

        /**
         * Create a snooze action with specified duration.
         */
        fun createSnooze(
            id: String,
            durationMinutes: Int = DEFAULT_SNOOZE_DURATION_MINUTES,
            isEnabled: Boolean = true,
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.SNOOZE_NOTIFICATION,
            isEnabled = isEnabled,
            config = mapOf(SNOOZE_DURATION_MINUTES_KEY to durationMinutes.toString()),
        )

        /**
         * Create a [SnoozeMode.SCHEDULED] snooze action: batch at specific times or with intervals.
         * @param times list of (hour, minute) pairs for batch-at-time mode.
         * If set, [intervalMinutes] must be null.
         * @param intervalMinutes null means batch-at-time mode (use [times]);
         * non-null means recurring mode (repeat every N minutes until [windowEndHour]:[windowEndMinute]).
         * @param weekdays the days of the week this schedule applies to, for both batch-at-time
         * and recurring mode. Empty means every day.
         */
        fun createScheduledSnooze(
            id: String,
            schedule: SnoozeSchedule,
            isEnabled: Boolean = true,
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.SNOOZE_NOTIFICATION,
            isEnabled = isEnabled,
            config = buildMap {
                put(SNOOZE_MODE_KEY, SnoozeMode.SCHEDULED.name.lowercase())
                put(SNOOZE_SCHEDULE_START_HOUR_KEY, schedule.startHour.toString())
                put(SNOOZE_SCHEDULE_START_MINUTE_KEY, schedule.startMinute.toString())
                schedule.intervalMinutes?.let { put(SNOOZE_SCHEDULE_INTERVAL_MINUTES_KEY, it.toString()) }
                schedule.windowEndHour?.let { put(SNOOZE_SCHEDULE_WINDOW_END_HOUR_KEY, it.toString()) }
                schedule.windowEndMinute?.let { put(SNOOZE_SCHEDULE_WINDOW_END_MINUTE_KEY, it.toString()) }
                if (schedule.times.isNotEmpty()) {
                    put(SNOOZE_SCHEDULE_TIMES_KEY, schedule.times.joinToString("|") { (h, m) -> "%02d:%02d".format(h, m) })
                }
                if (schedule.weekdays.isNotEmpty()) {
                    put(SNOOZE_SCHEDULE_WEEKDAYS_KEY, schedule.weekdays.joinToString(",") { it.name })
                }
            },
        )

        /**
         * Create a [SnoozeMode.THROTTLE] snooze action: let the first match through, drop the
         * rest until [windowMinutes] elapses. [resetAt] stamps the watermark that invalidates any
         * delivery recorded before it (see [SNOOZE_THROTTLE_RESET_AT_KEY]) - callers pass the
         * current time to force a fresh window on window-duration edit or disable->re-enable, or
         * preserve the prior value otherwise.
         */
        fun createThrottleSnooze(
            id: String,
            windowMinutes: Int = DEFAULT_SNOOZE_THROTTLE_WINDOW_MINUTES,
            resetAt: Long = DEFAULT_SNOOZE_THROTTLE_RESET_AT,
            isEnabled: Boolean = true,
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.SNOOZE_NOTIFICATION,
            isEnabled = isEnabled,
            config = mapOf(
                SNOOZE_MODE_KEY to SnoozeMode.THROTTLE.name.lowercase(),
                SNOOZE_THROTTLE_WINDOW_MINUTES_KEY to windowMinutes.toString(),
                SNOOZE_THROTTLE_RESET_AT_KEY to resetAt.toString(),
            ),
        )

        /**
         * Create a mute action. [MuteMode.EVERY_MATCH] stores no config, which is also how a mute without a
         * mode is read. [alertAfterRead] is on unless stored as off, so only "off" is written.
         */
        fun createMute(
            id: String,
            mode: MuteMode = MuteMode.EVERY_MATCH,
            windowMinutes: Int = DEFAULT_MUTE_WINDOW_MINUTES,
            isEnabled: Boolean = true,
            alertAfterRead: Boolean = true,
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.MUTE_NOTIFICATION,
            isEnabled = isEnabled,
            config = if (mode == MuteMode.EVERY_MATCH) {
                emptyMap()
            } else {
                buildMap {
                    put(MUTE_MODE_KEY, mode.name.lowercase())
                    put(MUTE_WINDOW_MINUTES_KEY, windowMinutes.coerceIn(MIN_MUTE_WINDOW_MINUTES, MAX_MUTE_WINDOW_MINUTES).toString())
                    if (!alertAfterRead) put(MUTE_ALERT_AFTER_READ_KEY, "false")
                }
            },
        )

        /** Create a keep-latest action. [KeepLatestScope.CONVERSATION] is the default and stores no config. */
        fun createKeepLatest(
            id: String,
            scope: KeepLatestScope = KeepLatestScope.CONVERSATION,
            isEnabled: Boolean = true,
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.KEEP_LATEST,
            isEnabled = isEnabled,
            config = if (scope == KeepLatestScope.CONVERSATION) emptyMap() else mapOf(KEEP_LATEST_SCOPE_KEY to scope.name.lowercase()),
        )

        /**
         * Create an alarm action with an optional custom sound and vibration setting, plus the
         * extended alarm options ([AlarmOptionsConfig]: sound-enabled, vibration pattern,
         * full-screen, snooze, and background). The extended options - including the
         * `fullScreenEnabled` flag - are grouped into a single value object rather than flattened
         * into individual parameters to keep this factory under detekt's `LongParameterList`
         * function threshold (6).
         */
        fun createAlarm(
            id: String,
            soundUri: String? = null,
            vibrationEnabled: Boolean = DEFAULT_ALARM_VIBRATION_ENABLED,
            isEnabled: Boolean = true,
            options: AlarmOptionsConfig = AlarmOptionsConfig(),
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.CREATE_ALARM,
            isEnabled = isEnabled,
            config = buildMap {
                soundUri?.let { put(ALARM_SOUND_URI_KEY, it) }
                put(ALARM_VIBRATION_ENABLED_KEY, vibrationEnabled.toString())
                put(ALARM_FULLSCREEN_ENABLED_KEY, options.fullScreenEnabled.toString())
                put(ALARM_SOUND_ENABLED_KEY, options.soundEnabled.toString())
                put(ALARM_VIBRATION_PATTERN_KEY, options.vibrationPattern.id)
                put(ALARM_SNOOZE_ENABLED_KEY, options.snooze.enabled.toString())
                put(ALARM_SNOOZE_DURATION_MINUTES_KEY, options.snooze.durationMinutes.toString())
                put(ALARM_SNOOZE_MAX_COUNT_KEY, options.snooze.maxCount.toString())
                put(ALARM_BACKGROUND_TYPE_KEY, options.background.type.name)
                options.background.presetId?.let { put(ALARM_BACKGROUND_PRESET_KEY, it) }
                options.background.imageUri?.let { put(ALARM_BACKGROUND_IMAGE_URI_KEY, it) }
                put(ALARM_BACKGROUND_IMAGE_IS_DARK_KEY, options.background.imageIsDark.toString())
                put(ALARM_COOLDOWN_SECONDS_KEY, options.cooldownSeconds.toString())
                // Additive key: only written when repeating, so existing rules serialize unchanged.
                normalizeAlarmRepeatIntervalSeconds(options.timing.repeatIntervalSeconds).takeIf { it > 0 }
                    ?.let { put(ALARM_REPEAT_INTERVAL_SECONDS_KEY, it.toString()) }
                normalizeAlarmSilenceAfterSeconds(options.timing.silenceAfterSeconds).takeIf { it > 0 }
                    ?.let { put(ALARM_SILENCE_AFTER_SECONDS_KEY, it.toString()) }
            },
        )

        /**
         * Create a flash alert action with an optional custom flash count and duration.
         *
         * @param cooldownSeconds rule-safety cooldown, in seconds (`0` disables it) - see
         * [FLASH_COOLDOWN_SECONDS_KEY].
         */
        fun createFlashAlert(
            id: String,
            flashCount: Int = DEFAULT_FLASH_COUNT,
            flashDurationMs: Long = DEFAULT_FLASH_DURATION_MS,
            isEnabled: Boolean = true,
            cooldownSeconds: Int = DEFAULT_FLASH_COOLDOWN_SECONDS,
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.FLASH_ALERT,
            isEnabled = isEnabled,
            config = mapOf(
                FLASH_COUNT_KEY to flashCount.toString(),
                FLASH_DURATION_MS_KEY to flashDurationMs.toString(),
                FLASH_COOLDOWN_SECONDS_KEY to cooldownSeconds.toString(),
            ),
        )

        /**
         * Create a `SEND_WEBHOOK` action targeting [webhookId]. [payload] selects between a
         * FIELDS-mode checklist (referencing built-in token names or `field.<fieldId>` per
         * `WebhookActionConfig`) or a TEMPLATE-mode JSON body with `{{token}}` substitution -
         * grouped into [WebhookPayloadConfig] to keep this factory under detekt's
         * `LongParameterList` threshold (6), same tradeoff as [createAlarm]'s `options` param.
         */
        fun createSendWebhook(
            id: String,
            webhookId: String,
            payload: WebhookPayloadConfig = WebhookPayloadConfig(),
            isEnabled: Boolean = true,
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.SEND_WEBHOOK,
            isEnabled = isEnabled,
            config = buildMap {
                put(WEBHOOK_ID_KEY, webhookId)
                put(WEBHOOK_PAYLOAD_MODE_KEY, payload.mode.name.lowercase())
                if (payload.fields.isNotEmpty()) {
                    put(WEBHOOK_SELECTED_FIELDS_KEY, payload.fields.joinToString(","))
                }
                if (payload.template.isNotEmpty()) {
                    put(WEBHOOK_TEMPLATE_KEY, payload.template)
                }
            },
        )

        /**
         * Create a `READ_ALOUD` action that speaks [template] via on-device text-to-speech when
         * the rule matches. [template] uses the same `{{token}}` placeholder convention as
         * [createSendWebhook]'s TEMPLATE mode (built-in tokens plus `field.<fieldId>`) so users
         * learn one substitution syntax across action types.
         */
        fun createReadAloud(
            id: String,
            template: String,
            isEnabled: Boolean = true,
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.READ_ALOUD,
            isEnabled = isEnabled,
            config = mapOf(READ_ALOUD_TEMPLATE_KEY to template),
        )

        /**
         * Create a `COPY_TO_CLIPBOARD` action that copies [template] to the system clipboard when
         * the rule matches. [template] uses the same `{{token}}` convention as [createReadAloud].
         */
        fun createCopyToClipboard(
            id: String,
            template: String,
            isEnabled: Boolean = true,
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.COPY_TO_CLIPBOARD,
            isEnabled = isEnabled,
            config = mapOf(COPY_TO_CLIPBOARD_TEMPLATE_KEY to template),
        )

        /**
         * Create a `SEND_REPLY` (BETA) action that replies to the source notification via its
         * Android direct-reply (`RemoteInput`) action, with [template] resolved the same
         * `{{token}}` way as [createReadAloud]. Inherently fragile - only apps that expose a
         * RemoteInput reply action support this - see [BETA_ACTION_TYPES].
         */
        fun createSendReply(
            id: String,
            template: String,
            isEnabled: Boolean = true,
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.SEND_REPLY,
            isEnabled = isEnabled,
            config = mapOf(SEND_REPLY_TEMPLATE_KEY to template),
        )

        /** Create a `TAP_NOTIFICATION_ACTION` (BETA) action targeting a source notification button. */
        fun createTapNotificationAction(
            id: String,
            target: TapActionTarget,
            isEnabled: Boolean = true,
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.TAP_NOTIFICATION_ACTION,
            isEnabled = isEnabled,
            config = tapActionTargetConfig(target),
        )

        /** Creates a broadcast action with portable intent configuration. */
        fun createSendBroadcast(id: String, config: BroadcastConfig, isEnabled: Boolean = true): RuleAction = RuleAction(
            id = id,
            type = ActionType.SEND_BROADCAST,
            isEnabled = isEnabled,
            config = config.toActionConfig(),
        )

        /** Create a companion notification action with up to three buttons. */
        fun createQuickActions(
            id: String,
            buttons: List<QuickActionButton>,
            bodyTap: QuickActionsBodyTap = QuickActionsBodyTap.ORIGINAL,
            textTemplate: String? = null,
            isEnabled: Boolean = true,
        ): RuleAction = RuleAction(
            id = id,
            type = ActionType.QUICK_ACTIONS,
            isEnabled = isEnabled,
            config = quickActionsConfig(buttons, bodyTap, textTemplate),
        )
    }
}

/** A `field.<fieldId>` reference inside a config value (`{{field.x}}` tokens, field selectors, and the webhook field CSV). */
private val FIELD_REFERENCE_REGEX = Regex("""${Regex.escape(WEBHOOK_FIELD_ID_PREFIX)}([A-Za-z0-9_-]+)""")

/**
 * Copy of this action whose config values point every `field.<fieldId>` reference through
 * [fieldIds] (unknown ids are kept), so templates and selectors follow re-id'd fields.
 */
fun RuleAction.remapFieldReferences(fieldIds: Map<String, String>): RuleAction {
    if (type == ActionType.SEND_BROADCAST) {
        val extras = getBroadcastExtras()
        val remapped = extras.map { extra ->
            extra.copy(
                valueTemplate = WEBHOOK_TOKEN_REGEX.replace(extra.valueTemplate) { match ->
                    val token = match.groupValues[1]
                    val fieldId = token.removePrefix(WEBHOOK_FIELD_ID_PREFIX)
                    val replacement = fieldIds[fieldId]?.takeIf { token.startsWith(WEBHOOK_FIELD_ID_PREFIX) }
                    replacement?.let { "{{${WEBHOOK_FIELD_ID_PREFIX}$it}}" } ?: match.value
                },
            )
        }
        return if (extras == remapped) this else copy(config = config + (BROADCAST_EXTRAS_KEY to Json.encodeToString(remapped)))
    }
    return copy(config = config.mapValues { (_, value) -> value.remapFieldReferences(fieldIds) })
}

private fun String.remapFieldReferences(fieldIds: Map<String, String>): String = FIELD_REFERENCE_REGEX.replace(this) { match ->
    fieldIds[match.groupValues[1]]?.let { WEBHOOK_FIELD_ID_PREFIX + it } ?: match.value
}

/**
 * Type of action to perform when rule matches.
 */
@Serializable
enum class ActionType {
    @SerialName("save_data")
    SAVE_DATA,

    @SerialName("dismiss_notification")
    DISMISS_NOTIFICATION,

    @SerialName("snooze_notification")
    SNOOZE_NOTIFICATION,

    @SerialName("create_alarm")
    CREATE_ALARM,

    @SerialName("flash_alert")
    FLASH_ALERT,

    @SerialName("send_webhook")
    SEND_WEBHOOK,

    @SerialName("read_aloud")
    READ_ALOUD,

    @SerialName("send_reply")
    SEND_REPLY,

    @SerialName("copy_to_clipboard")
    COPY_TO_CLIPBOARD,

    @SerialName("tap_notification_action")
    TAP_NOTIFICATION_ACTION,

    @SerialName("quick_actions")
    QUICK_ACTIONS,

    @SerialName("send_broadcast")
    SEND_BROADCAST,

    @SerialName("open_notification")
    OPEN_NOTIFICATION,

    @SerialName("open_app")
    OPEN_APP,

    /** Silence the source notification: it leaves the shade for a moment and returns (BETA, best effort). No config. */
    @SerialName("mute_notification")
    MUTE_NOTIFICATION,

    /** Dismiss the older live notifications of the same conversation (or app) that the rule already matched. */
    @SerialName("keep_latest")
    KEEP_LATEST,
}

/**
 * Action types shipped as BETA: inherently fragile, best-effort features that only work under
 * narrow conditions (e.g. [ActionType.SEND_REPLY] only works on apps exposing a RemoteInput reply
 * action). Single source of truth for both the UI's Beta badge (`ActionTypeUi`/rule editor) and
 * the starter-template curation exemption (`RuleTemplatesTest`) - a beta action type never forces
 * a curated starter template just to satisfy "every action type is covered somewhere".
 */
val BETA_ACTION_TYPES: Set<ActionType> = setOf(ActionType.SEND_REPLY, ActionType.TAP_NOTIFICATION_ACTION, ActionType.OPEN_NOTIFICATION, ActionType.OPEN_APP, ActionType.MUTE_NOTIFICATION)

/** True for the actions that open a screen, automatically or through a one-tap alert (ADR 018). */
val ActionType.opensScreen: Boolean
    get() = this == ActionType.OPEN_NOTIFICATION || this == ActionType.OPEN_APP

/** True if this action type is marked BETA - see [BETA_ACTION_TYPES]. */
val ActionType.isBeta: Boolean
    get() = this in BETA_ACTION_TYPES

/**
 * Action types that end a notification's life or delay it (dismiss, snooze). They run in a second
 * phase, after every other action, and at most one of them executes per notification - single source
 * of truth for the planner (`ActionPlan`). See ADR 010.
 */
val TERMINAL_ACTION_TYPES: Set<ActionType> = setOf(ActionType.SNOOZE_NOTIFICATION, ActionType.DISMISS_NOTIFICATION)

/** True if this action type is terminal - see [TERMINAL_ACTION_TYPES]. */
val ActionType.isTerminal: Boolean
    get() = this in TERMINAL_ACTION_TYPES

/**
 * Non-terminal action types that look up the source notification among the active ones. A mute takes the
 * notification out of the shade for a moment, so these run before it - single source of truth for the
 * planner (`ActionPlan`). See ADR 010.
 */
val LIVE_NOTIFICATION_ACTION_TYPES: Set<ActionType> = setOf(
    ActionType.SEND_REPLY,
    ActionType.TAP_NOTIFICATION_ACTION,
    ActionType.OPEN_NOTIFICATION,
    ActionType.QUICK_ACTIONS,
)

/** True if this action type needs the notification live - see [LIVE_NOTIFICATION_ACTION_TYPES]. */
val ActionType.needsLiveNotification: Boolean
    get() = this in LIVE_NOTIFICATION_ACTION_TYPES
