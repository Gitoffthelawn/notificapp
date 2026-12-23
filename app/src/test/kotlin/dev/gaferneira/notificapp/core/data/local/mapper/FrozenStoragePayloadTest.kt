package dev.gaferneira.notificapp.core.data.local.mapper

// FROZEN at release v1 — never edit or regenerate; if this fails you broke stored data: add a migration/tolerant decode instead.

import dev.gaferneira.notificapp.core.data.local.converter.RuleTypeConverters
import dev.gaferneira.notificapp.core.data.local.entity.RuleActionEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleConditionEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleFieldEntity
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AlarmBackgroundType
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField.ExtractionMethod
import dev.gaferneira.notificapp.domain.model.SnoozeMode
import dev.gaferneira.notificapp.domain.model.ValueComparator
import dev.gaferneira.notificapp.domain.model.ValueDetector
import dev.gaferneira.notificapp.domain.model.VibrationPattern
import dev.gaferneira.notificapp.domain.model.WebhookPayloadMode
import dev.gaferneira.notificapp.domain.model.getAlarmBackgroundImageUri
import dev.gaferneira.notificapp.domain.model.getAlarmBackgroundType
import dev.gaferneira.notificapp.domain.model.getAlarmCooldownSeconds
import dev.gaferneira.notificapp.domain.model.getAlarmSnoozeDurationMinutes
import dev.gaferneira.notificapp.domain.model.getAlarmSnoozeMaxCount
import dev.gaferneira.notificapp.domain.model.getAlarmSoundUri
import dev.gaferneira.notificapp.domain.model.getAlarmVibrationPattern
import dev.gaferneira.notificapp.domain.model.getFlashCooldownSeconds
import dev.gaferneira.notificapp.domain.model.getFlashCount
import dev.gaferneira.notificapp.domain.model.getFlashDurationMs
import dev.gaferneira.notificapp.domain.model.getLockedBehavior
import dev.gaferneira.notificapp.domain.model.getOpenAppName
import dev.gaferneira.notificapp.domain.model.getOpenAppPackage
import dev.gaferneira.notificapp.domain.model.getReadAloudTemplate
import dev.gaferneira.notificapp.domain.model.getSendReplyTemplate
import dev.gaferneira.notificapp.domain.model.getSnoozeMode
import dev.gaferneira.notificapp.domain.model.getSnoozeSchedule
import dev.gaferneira.notificapp.domain.model.getThrottleResetAt
import dev.gaferneira.notificapp.domain.model.getThrottleWindowMinutes
import dev.gaferneira.notificapp.domain.model.getValidSnoozeDurationMinutes
import dev.gaferneira.notificapp.domain.model.getWebhookId
import dev.gaferneira.notificapp.domain.model.getWebhookPayloadMode
import dev.gaferneira.notificapp.domain.model.getWebhookSelectedFields
import dev.gaferneira.notificapp.domain.model.getWebhookTemplate
import dev.gaferneira.notificapp.domain.model.isAlarmBackgroundImageDark
import dev.gaferneira.notificapp.domain.model.isAlarmFullScreenEnabled
import dev.gaferneira.notificapp.domain.model.isAlarmSnoozeEnabled
import dev.gaferneira.notificapp.domain.model.isAlarmSoundEnabled
import dev.gaferneira.notificapp.domain.model.isAlarmVibrationEnabled
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Literal JSON exactly as persisted by the release-v1 build, decoded through the real mappers.
 * Renaming a `@SerialName`, an action-config key constant, a DTO property or an enum name must fail here.
 */
class FrozenStoragePayloadTest {

    // --- rule_conditions.payload ---

    private fun condition(payload: String) = RuleConditionMapper.toDomain(RuleConditionEntity("c", "r", payload))

    @Test
    fun `content_match condition payload`() {
        val payload = """{"type":"content_match","id":"c-1","condition":"TITLE_OR_CONTENT","operator":"REGEX_MATCH","values":["^Card .*","x"],"ignoreCase":false,"negate":true}"""

        val decoded = condition(payload) as RuleCondition.ContentMatchCondition

        decoded.id shouldBe "c-1"
        decoded.condition shouldBe MatchingCondition.TITLE_OR_CONTENT
        decoded.operator shouldBe MatchingOperator.REGEX_MATCH
        decoded.values shouldBe listOf("^Card .*", "x")
        decoded.ignoreCase shouldBe false
        decoded.negate shouldBe true
        RuleConditionMapper.toEntity(decoded, "r").payload shouldBe payload
    }

    @Test
    fun `extracted_value condition payload`() {
        val payload = """{"type":"extracted_value","id":"c-2","fieldId":"f-amount","comparator":"GREATER_OR_EQUAL","value":"50","negate":true}"""

        val decoded = condition(payload) as RuleCondition.ExtractedValueCondition

        decoded.fieldId shouldBe "f-amount"
        decoded.comparator shouldBe ValueComparator.GREATER_OR_EQUAL
        decoded.value shouldBe "50"
        decoded.negate shouldBe true
        RuleConditionMapper.toEntity(decoded, "r").payload shouldBe payload
    }

    @Test
    fun `detected_value condition payload`() {
        val payload = """{"type":"detected_value","id":"c-5","detector":"AMOUNT","source":"TITLE_OR_CONTENT","occurrence":-1,"comparator":"GREATER_THAN","value":"500","unit":"EUR","negate":true}"""

        val decoded = condition(payload) as RuleCondition.DetectedValueCondition

        decoded.detector shouldBe ValueDetector.AMOUNT
        decoded.source shouldBe MatchingCondition.TITLE_OR_CONTENT
        decoded.occurrence shouldBe -1
        decoded.comparator shouldBe ValueComparator.GREATER_THAN
        decoded.value shouldBe "500"
        decoded.unit shouldBe "EUR"
        decoded.negate shouldBe true
        RuleConditionMapper.toEntity(decoded, "r").payload shouldBe payload
    }

    @Test
    fun `day_of_week and time_range condition payloads`() {
        val days = """{"type":"day_of_week","id":"c-3","days":["MONDAY","FRIDAY"]}"""
        val range = """{"type":"time_range","id":"c-4","start":"22:00","end":"06:30"}"""

        (condition(days) as RuleCondition.DayOfWeekCondition).days shouldBe setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)
        (condition(range) as RuleCondition.TimeRangeCondition).let {
            it.start shouldBe LocalTime.of(22, 0)
            it.end shouldBe LocalTime.of(6, 30)
        }
        RuleConditionMapper.toEntity(condition(days), "r").payload shouldBe days
        RuleConditionMapper.toEntity(condition(range), "r").payload shouldBe range
    }

    @Test
    fun `nested group condition payload`() {
        val payload = """{"type":"group","id":"g","combinator":"ANY","children":[{"type":"content_match","id":"c-g-app","condition":"APP_NAME","operator":"EQUALS","values":["Bank"],"ignoreCase":true,"negate":false},{"type":"group","id":"g-in","combinator":"ALL","children":[{"type":"day_of_week","id":"c-g-i-day","days":["SUNDAY"]}]}]}"""

        val decoded = condition(payload) as RuleCondition.Group

        decoded.combinator shouldBe ConditionCombinator.ANY
        (decoded.children[0] as RuleCondition.ContentMatchCondition).condition shouldBe MatchingCondition.APP_NAME
        val inner = decoded.children[1] as RuleCondition.Group
        inner.combinator shouldBe ConditionCombinator.ALL
        (inner.children.single() as RuleCondition.DayOfWeekCondition).days shouldBe setOf(DayOfWeek.SUNDAY)
        RuleConditionMapper.toEntity(decoded.copy(children = persistentListOf(decoded.children[0], inner)), "r").payload shouldBe payload
    }

    @Test
    fun `negated TITLE_OR_CONTENT condition payload decodes`() {
        val payload = """{"type":"content_match","id":"c-neg","condition":"TITLE_OR_CONTENT","operator":"CONTAINS","values":["spam"],"negate":true}"""

        val decoded = condition(payload) as RuleCondition.ContentMatchCondition

        decoded.condition shouldBe MatchingCondition.TITLE_OR_CONTENT
        decoded.operator shouldBe MatchingOperator.CONTAINS
        decoded.negate shouldBe true
        decoded.values shouldBe listOf("spam")
    }

    // --- rule_actions.config (flat string map; keys are constants) ---

    private fun action(type: ActionType, config: String) = RuleActionMapper.toDomain(RuleActionEntity("a", "r", type.name, true, config))

    @Test
    fun `action config keys per action type`() {
        action(ActionType.SAVE_DATA, "{}").config shouldBe emptyMap()
        action(ActionType.DISMISS_NOTIFICATION, "{}").config shouldBe emptyMap()

        action(ActionType.SNOOZE_NOTIFICATION, """{"snooze_duration_minutes":"45"}""").let {
            it.getSnoozeMode() shouldBe SnoozeMode.DURATION
            it.getValidSnoozeDurationMinutes() shouldBe 45
        }
        action(
            ActionType.SNOOZE_NOTIFICATION,
            """{"snooze_mode":"scheduled","snooze_schedule_start_hour":"8","snooze_schedule_start_minute":"30","snooze_schedule_interval_minutes":"60","snooze_schedule_window_end_hour":"20","snooze_schedule_window_end_minute":"0","snooze_schedule_times":"08:30|18:05","snooze_schedule_weekdays":"MONDAY,TUESDAY"}""",
        ).let {
            it.getSnoozeMode() shouldBe SnoozeMode.SCHEDULED
            val schedule = it.getSnoozeSchedule()!!
            schedule.startHour shouldBe 8
            schedule.startMinute shouldBe 30
            schedule.intervalMinutes shouldBe 60
            schedule.windowEndHour shouldBe 20
            schedule.windowEndMinute shouldBe 0
            schedule.times shouldContainExactly listOf(8 to 30, 18 to 5)
            schedule.weekdays shouldBe setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)
        }
        action(ActionType.SNOOZE_NOTIFICATION, """{"snooze_mode":"throttle","snooze_throttle_window_minutes":"25","snooze_throttle_reset_at":"1700000500000"}""").let {
            it.getSnoozeMode() shouldBe SnoozeMode.THROTTLE
            it.getThrottleWindowMinutes() shouldBe 25
            it.getThrottleResetAt() shouldBe 1_700_000_500_000L
        }
    }

    @Test
    fun `alarm flash read aloud and reply config keys`() {
        action(
            ActionType.CREATE_ALARM,
            """{"alarm_sound_uri":"content://media/internal/audio/media/42","alarm_vibration_enabled":"false","alarm_fullscreen_enabled":"true","alarm_sound_enabled":"false","alarm_vibration_pattern":"pulse","alarm_snooze_enabled":"true","alarm_snooze_duration_minutes":"7","alarm_snooze_max_count":"4","alarm_background_type":"IMAGE","alarm_background_preset":"ocean","alarm_background_image_uri":"content://media/external/images/9","alarm_background_image_is_dark":"false","alarm_cooldown_seconds":"120"}""",
        ).let {
            it.getAlarmSoundUri() shouldBe "content://media/internal/audio/media/42"
            it.isAlarmVibrationEnabled() shouldBe false
            it.isAlarmFullScreenEnabled() shouldBe true
            it.isAlarmSoundEnabled() shouldBe false
            it.getAlarmVibrationPattern() shouldBe VibrationPattern.PULSE
            it.isAlarmSnoozeEnabled() shouldBe true
            it.getAlarmSnoozeDurationMinutes() shouldBe 7
            it.getAlarmSnoozeMaxCount() shouldBe 4
            it.getAlarmBackgroundType() shouldBe AlarmBackgroundType.IMAGE
            it.getAlarmBackgroundImageUri() shouldBe "content://media/external/images/9"
            it.isAlarmBackgroundImageDark() shouldBe false
            it.getAlarmCooldownSeconds() shouldBe 120
            it.config["alarm_background_preset"] shouldBe "ocean"
        }
        action(ActionType.FLASH_ALERT, """{"flash_count":"5","flash_duration_ms":"400","flash_cooldown_seconds":"30"}""").let {
            it.getFlashCount() shouldBe 5
            it.getFlashDurationMs() shouldBe 400L
            it.getFlashCooldownSeconds() shouldBe 30
        }
        action(ActionType.READ_ALOUD, """{"read_aloud_template":"New message: {{title}}"}""").getReadAloudTemplate() shouldBe "New message: {{title}}"
        action(ActionType.SEND_REPLY, """{"send_reply_template":"Thanks, got {{title}}"}""").getSendReplyTemplate() shouldBe "Thanks, got {{title}}"
    }

    @Test
    fun `open notification lock behavior storage defaults to ask`() {
        val type = ActionType.OPEN_NOTIFICATION
        action(type, """{"locked_behavior":"skip"}""").getLockedBehavior() shouldBe LockedBehavior.SKIP
        action(type, """{"locked_behavior":"ask"}""").getLockedBehavior() shouldBe LockedBehavior.ASK
        action(type, """{"locked_behavior":"future"}""").getLockedBehavior() shouldBe LockedBehavior.ASK
        action(type, "{}").getLockedBehavior() shouldBe LockedBehavior.ASK
    }

    @Test
    fun `open app storage keys`() {
        action(ActionType.OPEN_APP, """{"open_app_package":"com.example.auth","open_app_label":"Auth","locked_behavior":"skip"}""").let {
            it.getOpenAppPackage() shouldBe "com.example.auth"
            it.getOpenAppName() shouldBe "Auth"
            it.getLockedBehavior() shouldBe LockedBehavior.SKIP
        }
    }

    @Test
    fun `webhook action config keys`() {
        action(ActionType.SEND_WEBHOOK, """{"webhook_id":"wh-1","webhook_payload_mode":"fields","webhook_selected_fields":"title,content,field.f-amount"}""").let {
            it.getWebhookId() shouldBe "wh-1"
            it.getWebhookPayloadMode() shouldBe WebhookPayloadMode.FIELDS
            it.getWebhookSelectedFields() shouldBe setOf("title", "content", "field.f-amount")
        }
        action(ActionType.SEND_WEBHOOK, """{"webhook_id":"wh-2","webhook_payload_mode":"template","webhook_template":"{\"t\":\"{{title}}\"}"}""").let {
            it.getWebhookPayloadMode() shouldBe WebhookPayloadMode.TEMPLATE
            it.getWebhookTemplate() shouldBe "{\"t\":\"{{title}}\"}"
        }
    }

    // --- rule_fields.method_config ---

    private fun method(payload: String) = RuleFieldMapper.toDomain(RuleFieldEntity("f", "a", "n", "STRING", payload)).method

    private fun assertMethod(payload: String, expected: ExtractionMethod) {
        method(payload) shouldBe expected
        RuleFieldMapper.toEntity(
            dev.gaferneira.notificapp.domain.model.RuleField("f", "n", method = expected),
            "a",
        ).methodConfig shouldBe payload
    }

    @Test
    fun `method_config payload per extraction method`() {
        assertMethod("""{"type":"text_between_anchors","startAnchor":"at ","endAnchor":" on","ignoreCase":false}""", ExtractionMethod.TextBetweenAnchors("at ", " on", false))
        assertMethod("""{"type":"regex","pattern":"(\\d{6})","captureGroup":1}""", ExtractionMethod.RegexPattern("(\\d{6})", 1))
        assertMethod("""{"type":"text_after_keyword","keyword":"Balance:","maxLength":12,"ignoreCase":true}""", ExtractionMethod.TextAfterKeyword("Balance:", 12, true))
        assertMethod("""{"type":"text_before_keyword","keyword":"EUR","ignoreCase":false}""", ExtractionMethod.TextBeforeKeyword("EUR", false))
        assertMethod("""{"type":"line_extraction","lineNumber":3}""", ExtractionMethod.LineExtraction(3))
        assertMethod("""{"type":"split_by_delimiter","delimiter":"|","takeIndex":2}""", ExtractionMethod.SplitByDelimiter("|", 2))
        assertMethod("""{"type":"contains_text","terms":["paid","pagado"],"ignoreCase":true}""", ExtractionMethod.ContainsText(listOf("paid", "pagado"), true))
        assertMethod("""{"type":"smart_amount","occurrence":2}""", ExtractionMethod.SmartAmountDetection(2))
        assertMethod("""{"type":"smart_date","occurrence":1}""", ExtractionMethod.SmartDateDetection(1))
        assertMethod("""{"type":"smart_number","occurrence":null}""", ExtractionMethod.SmartNumberDetection(null))
        assertMethod("""{"type":"smart_time","occurrence":3}""", ExtractionMethod.SmartTimeDetection(3))
        assertMethod("""{"type":"smart_code"}""", ExtractionMethod.SmartCodeDetection)
    }

    @Test
    fun `field_type and source names are stored by enum name`() {
        val field = RuleFieldMapper.toDomain(RuleFieldEntity("f", "a", "n", "CURRENCY", """{"type":"smart_code"}""", true, "USD", "TITLE_AND_CONTENT"))

        field.fieldType.name shouldBe "CURRENCY"
        field.source.name shouldBe "TITLE_AND_CONTENT"
        field.defaultUnit shouldBe "USD"
        field.isRequired shouldBe true
        listOf("STRING", "NUMBER", "DATE", "CURRENCY", "BOOLEAN").map { RuleFieldMapper.fieldTypeFromStorage(it).name } shouldContainExactly
            listOf("STRING", "NUMBER", "DATE", "CURRENCY", "BOOLEAN")
        listOf("TITLE", "CONTENT", "TITLE_AND_CONTENT").map { RuleFieldMapper.sourceFromStorage(it).name } shouldContainExactly
            listOf("TITLE", "CONTENT", "TITLE_AND_CONTENT")
    }

    // --- rule_executions.action_results ---

    @Test
    fun `action_results payload with outcomes, a suppressed reason and a missing outcome`() {
        val raw = """[{"actionId":"a-1","type":"SAVE_DATA","outcome":"SUCCESS"},{"actionId":"a-2","type":"SNOOZE_NOTIFICATION","outcome":"SUPPRESSED","reason":"superseded_by_dismiss"},{"actionId":"a-3","type":"SEND_WEBHOOK","outcome":"FAILED"},{"actionId":"a-4","type":"CREATE_ALARM","outcome":"SKIPPED"},{"actionId":"a-5","type":"FLASH_ALERT"}]"""

        val results = RuleExecutionMapper.decodeActionResults(raw)

        results.map { it.actionId to it.type } shouldContainExactly listOf(
            "a-1" to ActionType.SAVE_DATA,
            "a-2" to ActionType.SNOOZE_NOTIFICATION,
            "a-3" to ActionType.SEND_WEBHOOK,
            "a-4" to ActionType.CREATE_ALARM,
            "a-5" to ActionType.FLASH_ALERT,
        )
        results.map { it.outcome } shouldContainExactly listOf(ActionOutcome.SUCCESS, ActionOutcome.SUPPRESSED, ActionOutcome.FAILED, ActionOutcome.SKIPPED, null)
        results[1].reason shouldBe "superseded_by_dismiss"
        RuleExecutionMapper.encodeActionResults(results) shouldBe raw
    }

    @Test
    fun `all action types and outcomes keep their stored names`() {
        ActionType.entries.map { it.name } shouldContainExactly listOf(
            "SAVE_DATA",
            "DISMISS_NOTIFICATION",
            "SNOOZE_NOTIFICATION",
            "CREATE_ALARM",
            "FLASH_ALERT",
            "SEND_WEBHOOK",
            "READ_ALOUD",
            "SEND_REPLY",
            "COPY_TO_CLIPBOARD",
            "TAP_NOTIFICATION_ACTION",
            "QUICK_ACTIONS",
            "SEND_BROADCAST",
            "OPEN_NOTIFICATION",
            "OPEN_APP",
            "MUTE_NOTIFICATION",
            "KEEP_LATEST",
        )
        ActionOutcome.entries.map { it.name } shouldContainExactly listOf("SUCCESS", "FAILED", "SKIPPED", "SUPPRESSED")
    }

    // --- webhooks headers / query_params ---

    @Test
    fun `webhook headers and query params are stored as flat JSON string maps`() {
        val converters = RuleTypeConverters()

        converters.toStringMap("""{"X-Env":"prod","Content-Language":"en"}""") shouldBe mapOf("X-Env" to "prod", "Content-Language" to "en")
        converters.toStringMap("{}") shouldBe emptyMap()
        converters.fromStringMap(mapOf("source" to "notificapp", "v" to "2")) shouldBe """{"source":"notificapp","v":"2"}"""
    }
}
