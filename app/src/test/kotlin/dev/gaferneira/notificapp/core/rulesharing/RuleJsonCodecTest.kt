package dev.gaferneira.notificapp.core.rulesharing

import dev.gaferneira.notificapp.core.rulesharing.RuleJsonCodec.withFreshIdentityForImport
import dev.gaferneira.notificapp.core.rulesharing.dto.RULE_EXPORT_SCHEMA_VERSION
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.BroadcastExtra
import dev.gaferneira.notificapp.domain.model.BroadcastPreset
import dev.gaferneira.notificapp.domain.model.ButtonSemanticType
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.ExtractionSource
import dev.gaferneira.notificapp.domain.model.KeepLatestScope
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.MUTE_ALERT_AFTER_READ_KEY
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.MuteMode
import dev.gaferneira.notificapp.domain.model.NotificationKind
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_TEXT_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_URL_KEY
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.QuickActionKind
import dev.gaferneira.notificapp.domain.model.QuickActionsBodyTap
import dev.gaferneira.notificapp.domain.model.READ_ALOUD_TEMPLATE_KEY
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.RuleField.ExtractionMethod
import dev.gaferneira.notificapp.domain.model.SnoozeMode
import dev.gaferneira.notificapp.domain.model.TapActionTarget
import dev.gaferneira.notificapp.domain.model.WEBHOOK_SELECTED_FIELDS_KEY
import dev.gaferneira.notificapp.domain.model.WEBHOOK_TEMPLATE_KEY
import dev.gaferneira.notificapp.domain.model.defaults
import dev.gaferneira.notificapp.domain.model.getBroadcastConfig
import dev.gaferneira.notificapp.domain.model.getKeepLatestScope
import dev.gaferneira.notificapp.domain.model.getLockedBehavior
import dev.gaferneira.notificapp.domain.model.getMuteAlertAfterRead
import dev.gaferneira.notificapp.domain.model.getQuickActionButtons
import dev.gaferneira.notificapp.domain.model.getSnoozeMode
import dev.gaferneira.notificapp.domain.model.getTapActionTarget
import dev.gaferneira.notificapp.domain.model.getThrottleWindowMinutes
import dev.gaferneira.notificapp.domain.model.muteRepeatsWindowMinutesOrNull
import dev.gaferneira.notificapp.domain.model.saveDataFields
import dev.gaferneira.notificapp.testutil.createTestAction
import dev.gaferneira.notificapp.testutil.createTestCondition
import dev.gaferneira.notificapp.testutil.createTestDayOfWeekCondition
import dev.gaferneira.notificapp.testutil.createTestField
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.createTestTimeRangeCondition
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.collections.immutable.persistentListOf
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalTime

class RuleJsonCodecTest {

    private val fields = listOf(
        // A method with its own fields, not just a zero-argument "smart" one - regression
        // coverage for the classDiscriminator/property-name collision this DTO layer fixes.
        createTestField(id = "f1", name = "Amount", method = ExtractionMethod.TextAfterKeyword(keyword = "Total: ", maxLength = 20)),
    )

    private val rule = createTestRule(
        id = "rule-1",
        name = "Bank payment received",
        category = "Finance",
        targetApps = listOf(AppInfo("com.bank.example", "Example Bank")),
        conditions = listOf(
            createTestCondition(
                id = "c1",
                condition = MatchingCondition.TEXT_CONTENT,
                operator = MatchingOperator.CONTAINS,
                value = "Payment received",
            ),
        ),
        actions = listOf(createTestAction(id = "a1", type = ActionType.SAVE_DATA, fields = fields)),
    )

    @Test
    fun `encode then decode round-trips the rule's content`() {
        // When: encoding then decoding the same rule
        val encoded = RuleJsonCodec.encode(rule)
        val decoded = RuleJsonCodec.decode(encoded)

        // Then: decoding succeeds and every field survives the round trip
        decoded.isSuccess shouldBe true
        val decodedRule = decoded.getOrThrow().single().rule
        decodedRule.name shouldBe rule.name
        decodedRule.category shouldBe rule.category
        decodedRule.isIncludeMode shouldBe rule.isIncludeMode
        decodedRule.targetApps shouldBe rule.targetApps
        decodedRule.conditions shouldBe rule.conditions
        decodedRule.saveDataFields() shouldBe rule.saveDataFields()
        decodedRule.actions shouldBe rule.actions
    }

    @Test
    fun `export re-import round-trips a rule with mixed condition families`() {
        // Given: a rule with a content-match, a day-of-week, and a time-range condition
        val mixedRule = rule.copy(
            conditions = persistentListOf(
                createTestCondition(id = "c1", condition = MatchingCondition.TEXT_CONTENT, operator = MatchingOperator.CONTAINS, value = "Payment"),
                createTestDayOfWeekCondition(id = "c2", days = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)),
                createTestTimeRangeCondition(id = "c3", start = LocalTime.of(22, 0), end = LocalTime.of(6, 0)),
            ),
        )

        // When: exporting then re-importing
        val encoded = RuleJsonCodec.encode(mixedRule)
        val decoded = RuleJsonCodec.decode(encoded)

        // Then: the re-imported rule's conditions match the originals in type and value
        decoded.isSuccess shouldBe true
        decoded.getOrThrow().single().rule.conditions shouldBe mixedRule.conditions
    }

    @Test
    fun `field default unit round-trips and is normalized on import`() {
        val unitRule = rule.copy(
            actions = persistentListOf(
                createTestAction(
                    id = "a1",
                    type = ActionType.SAVE_DATA,
                    fields = listOf(
                        createTestField(id = "f1", name = "Amount", fieldType = RuleField.FieldType.CURRENCY, method = ExtractionMethod.SmartAmountDetection(), defaultUnit = "SEK"),
                        createTestField(id = "f2", name = "Distance", fieldType = RuleField.FieldType.NUMBER, method = ExtractionMethod.SmartAmountDetection(), defaultUnit = "km"),
                    ),
                ),
            ),
        )

        val encoded = RuleJsonCodec.encode(unitRule)
        Regex(""""unit"\s*:\s*"SEK"""").containsMatchIn(encoded) shouldBe true
        val decoded = RuleJsonCodec.decode(encoded).getOrThrow().single().rule
        decoded.saveDataFields().map { it.defaultUnit } shouldBe listOf("SEK", "km")

        val lowercased = RuleJsonCodec.decode(encoded.replace(Regex(""""unit"(\s*):(\s*)"SEK""""), """"unit"$1:$2" sek """")).getOrThrow().single().rule
        lowercased.saveDataFields().first().defaultUnit shouldBe "SEK"
    }

    @Test
    fun `field extraction source round-trips as a lowercase wire value`() {
        val sourceRule = rule.copy(
            actions = persistentListOf(
                createTestAction(
                    id = "a1",
                    type = ActionType.SAVE_DATA,
                    fields = ExtractionSource.entries.map {
                        createTestField(id = "f-${it.name}", method = ExtractionMethod.LineExtraction(1), source = it)
                    },
                ),
            ),
        )

        val encoded = RuleJsonCodec.encode(sourceRule)
        encoded shouldContain "\"source\": \"title_and_content\""

        RuleJsonCodec.decode(encoded).getOrThrow().single().rule.saveDataFields().map { it.source } shouldBe ExtractionSource.entries
    }

    @Test
    fun `absent or unknown field source decodes as CONTENT`() {
        val sourceRule = rule.copy(
            actions = persistentListOf(
                createTestAction(id = "a1", type = ActionType.SAVE_DATA, fields = listOf(createTestField(id = "f1", method = ExtractionMethod.LineExtraction(1), source = ExtractionSource.TITLE))),
            ),
        )
        val encoded = RuleJsonCodec.encode(sourceRule)

        val absent = encoded.replace(Regex(""",\s*"source"\s*:\s*"title""""), "")
        RuleJsonCodec.decode(absent).getOrThrow().single().rule.saveDataFields().single().source shouldBe ExtractionSource.CONTENT

        val unknown = encoded.replace("\"title\"", "\"banana\"")
        RuleJsonCodec.decode(unknown).getOrThrow().single().rule.saveDataFields().single().source shouldBe ExtractionSource.CONTENT
    }

    @Test
    fun `smart occurrence round-trips on the wire and an absent value decodes as Auto`() {
        val methods = listOf(
            ExtractionMethod.SmartAmountDetection(occurrence = 2),
            ExtractionMethod.SmartDateDetection(occurrence = -1),
            ExtractionMethod.SmartNumberDetection(occurrence = 3),
            ExtractionMethod.SmartTimeDetection(occurrence = 2),
        )
        val smartRule = rule.copy(
            actions = persistentListOf(
                createTestAction(id = "a1", type = ActionType.SAVE_DATA, fields = methods.mapIndexed { i, m -> createTestField(id = "f$i", method = m) }),
            ),
        )
        val encoded = RuleJsonCodec.encode(smartRule)
        Regex(""""occurrence"\s*:\s*2""").containsMatchIn(encoded) shouldBe true

        RuleJsonCodec.decode(encoded).getOrThrow().single().rule.saveDataFields().map { it.method } shouldBe methods

        val withoutOccurrence = """{"format":"notificapp-rules","schemaVersion":1,"rules":[{"id":"r","name":"R","description":"","category":"","isActive":true,"isDryRun":false,"targetApps":[],"conditions":[],"actions":[{"id":"a","type":"save_data","isEnabled":true,"config":{},"fields":[{"id":"f1","name":"A","fieldType":"currency","isRequired":false,"method":{"type":"smart_amount"}},{"id":"f2","name":"D","fieldType":"date","isRequired":false,"method":{"type":"smart_date"}}]}],"createdAt":0,"updatedAt":0}]}"""
        RuleJsonCodec.decode(withoutOccurrence).getOrThrow().single().rule.saveDataFields().map { it.method } shouldBe
            listOf(ExtractionMethod.SmartAmountDetection(), ExtractionMethod.SmartDateDetection())
    }

    @Test
    fun `ignoreCase round-trips on the wire and an absent value decodes as true`() {
        val methods = listOf(
            ExtractionMethod.TextAfterKeyword("Total:", ignoreCase = false),
            ExtractionMethod.TextBeforeKeyword("EUR", ignoreCase = false),
            ExtractionMethod.TextBetweenAnchors("a", "b", ignoreCase = false),
        )
        val caseRule = rule.copy(
            actions = persistentListOf(
                createTestAction(id = "a1", type = ActionType.SAVE_DATA, fields = methods.mapIndexed { i, m -> createTestField(id = "f$i", method = m) }),
            ),
        )
        val encoded = RuleJsonCodec.encode(caseRule)
        encoded shouldContain "\"ignoreCase\": false"

        RuleJsonCodec.decode(encoded).getOrThrow().single().rule.saveDataFields().map { it.method } shouldBe methods

        val absent = encoded.replace(Regex(""",\s*"ignoreCase"\s*:\s*false"""), "")
        RuleJsonCodec.decode(absent).getOrThrow().single().rule.saveDataFields().map { it.method } shouldBe
            listOf(
                ExtractionMethod.TextAfterKeyword("Total:"),
                ExtractionMethod.TextBeforeKeyword("EUR"),
                ExtractionMethod.TextBetweenAnchors("a", "b"),
            )
    }

    @Test
    fun `importing a rule with a removed or unknown extraction method drops only that field`() {
        val twoFields = rule.copy(
            actions = persistentListOf(
                createTestAction(
                    id = "a1",
                    type = ActionType.SAVE_DATA,
                    fields = listOf(
                        createTestField(id = "keep", method = ExtractionMethod.SmartAmountDetection()),
                        createTestField(id = "old-fixed", method = ExtractionMethod.LineExtraction(1)),
                        createTestField(id = "old-json", method = ExtractionMethod.LineExtraction(2)),
                    ),
                ),
            ),
        )
        val encoded = RuleJsonCodec.encode(twoFields)
            .replace(Regex(""""type": "line_extraction",\s*"lineNumber": 1"""), """"type": "fixed_position", "startIndex": 0, "endIndex": 5""")
            .replace(Regex(""""type": "line_extraction",\s*"lineNumber": 2"""), """"type": "json_path", "path": "amount"""")

        val result = RuleJsonCodec.decode(encoded)

        result.isSuccess shouldBe true
        result.getOrThrow().single().rule.saveDataFields().map { it.id } shouldBe listOf("keep")
    }

    @Test
    fun `decode reports the names of fields dropped for an unsupported extraction method`() {
        // Given: a save_data action with one supported and two unsupported-method fields
        val twoFields = rule.copy(
            actions = persistentListOf(
                createTestAction(
                    id = "a1",
                    type = ActionType.SAVE_DATA,
                    fields = listOf(
                        createTestField(id = "keep", name = "Kept", method = ExtractionMethod.SmartAmountDetection()),
                        createTestField(id = "old-fixed", name = "Old fixed", method = ExtractionMethod.LineExtraction(1)),
                        createTestField(id = "old-json", name = "Old json", method = ExtractionMethod.LineExtraction(2)),
                    ),
                ),
            ),
        )
        val encoded = RuleJsonCodec.encode(twoFields)
            .replace(Regex(""""type": "line_extraction",\s*"lineNumber": 1"""), """"type": "fixed_position", "startIndex": 0, "endIndex": 5""")
            .replace(Regex(""""type": "line_extraction",\s*"lineNumber": 2"""), """"type": "json_path", "path": "amount"""")

        // When: decoding it
        val result = RuleJsonCodec.decode(encoded).getOrThrow().single()

        // Then: the import succeeds and names the dropped fields; nothing else is reported
        result.skippedFields shouldBe listOf("Old fixed", "Old json")
        result.skippedActions shouldBe emptyList()
    }

    @Test
    fun `decode reports no skipped fields for a fully supported rule`() {
        RuleJsonCodec.decode(RuleJsonCodec.encode(rule)).getOrThrow().single().skippedFields shouldBe emptyList()
    }

    @Test
    fun `encoded JSON embeds the current schema version`() {
        // When: encoding a rule
        val encoded = RuleJsonCodec.encode(rule)

        // Then: the envelope carries the current schema version
        encoded shouldContain "\"schemaVersion\": $RULE_EXPORT_SCHEMA_VERSION"
    }

    @Test
    fun `exclude-mode rule round-trips isIncludeMode and targetApps`() {
        // Given: an exclude-mode rule with a target app
        val excludeRule = rule.copy(
            isIncludeMode = false,
            targetApps = persistentListOf(AppInfo("com.spam.app", "Spam App")),
        )

        // When: exporting then re-importing
        val encoded = RuleJsonCodec.encode(excludeRule)
        val decoded = RuleJsonCodec.decode(encoded)

        // Then: the mode and target apps survive the round trip
        decoded.isSuccess shouldBe true
        val decodedRule = decoded.getOrThrow().single().rule
        decodedRule.isIncludeMode shouldBe false
        decodedRule.targetApps shouldBe excludeRule.targetApps
    }

    @Test
    fun `deleteRawContentAfterExtraction round-trips through encode-decode`() {
        // Given: a rule with the privacy flag enabled
        val flaggedRule = rule.copy(deleteRawContentAfterExtraction = true)

        // When: exporting then re-importing
        val encoded = RuleJsonCodec.encode(flaggedRule)
        val decoded = RuleJsonCodec.decode(encoded)

        // Then: the flag survives the round trip
        decoded.isSuccess shouldBe true
        decoded.getOrThrow().single().rule.deleteRawContentAfterExtraction shouldBe true
    }

    @Test
    fun `decoding JSON without deleteRawContentAfterExtraction defaults it to false`() {
        // Given: a hand-crafted export JSON that omits this field
        val encoded = RuleJsonCodec.encode(rule)
        val jsonWithoutField = encoded.replace(Regex(""",?\s*"deleteRawContentAfterExtraction"\s*:\s*(true|false)"""), "")

        // When: decoding it
        val result = RuleJsonCodec.decode(jsonWithoutField)

        // Then: decoding still succeeds and the field defaults to false (tolerant of a missing field)
        result.isSuccess shouldBe true
        result.getOrThrow().single().rule.deleteRawContentAfterExtraction shouldBe false
    }

    @Test
    fun `decode rejects a schema version newer than this app understands`() {
        // Given: an envelope claiming a future schema version
        val json = RuleJsonCodec.encode(rule).replace("\"schemaVersion\": $RULE_EXPORT_SCHEMA_VERSION", "\"schemaVersion\": ${RULE_EXPORT_SCHEMA_VERSION + 1}")

        // When: decoding it
        val result = RuleJsonCodec.decode(json)

        // Then: decoding fails
        result.exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.UnsupportedSchemaVersion>()
    }

    @Test
    fun `decode rejects a rule with a blank name`() {
        // Given: a rule exported with a blank name
        val blankNameRule = rule.copy(name = "   ")
        val encoded = RuleJsonCodec.encode(blankNameRule)

        // When: decoding it
        val result = RuleJsonCodec.decode(encoded)

        // Then: decoding fails
        result.exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.MissingName>()
    }

    @Test
    fun `decode rejects malformed JSON`() {
        // When: decoding garbage input
        val result = RuleJsonCodec.decode("not json at all")

        // Then: decoding fails rather than throwing
        result.exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.InvalidFile>()
    }

    @Test
    fun `decode drops an unrecognized action but keeps the rest of the rule`() {
        // Given: a rule whose JSON has an action type this app version doesn't recognize (a
        // placeholder token, not a real `ActionType` - see webhook-delivery's addition of
        // `send_webhook` as a genuinely recognized type)
        val encoded = RuleJsonCodec.encode(rule)
        val tampered = encoded.replace("\"save_data\"", "\"some_future_action_type\"")

        // When: decoding it
        val result = RuleJsonCodec.decode(tampered)

        // Then: decoding succeeds, the unrecognized action is dropped and reported
        result.isSuccess shouldBe true
        val importResult = result.getOrThrow().single()
        importResult.rule.actions shouldBe emptyList()
        importResult.skippedActions shouldBe listOf("some_future_action_type")
    }

    @Test
    fun `export re-import round-trips a rule with a READ_ALOUD action`() {
        // Given: a rule whose only action is a READ_ALOUD action with a placeholder template
        val readAloudRule = rule.copy(
            actions = persistentListOf(
                createTestAction(
                    id = "a1",
                    type = ActionType.READ_ALOUD,
                    config = mapOf("read_aloud_template" to "Received {{field.amount}} from {{field.sender}}"),
                ),
            ),
        )

        // When: exporting then re-importing
        val encoded = RuleJsonCodec.encode(readAloudRule)
        val decoded = RuleJsonCodec.decode(encoded)

        // Then: the action, its type, and its config survive the round trip unchanged
        decoded.isSuccess shouldBe true
        val decodedRule = decoded.getOrThrow().single().rule
        decodedRule.actions shouldBe readAloudRule.actions
        encoded shouldContain "\"read_aloud\""
    }

    @Test
    fun `export re-import round-trips a rule with a COPY_TO_CLIPBOARD action`() {
        // Given: a rule whose only action is a COPY_TO_CLIPBOARD action with a placeholder template
        val copyRule = rule.copy(
            actions = persistentListOf(
                RuleAction.createCopyToClipboard(id = "a1", template = "Code: {{field.code}}"),
            ),
        )

        // When: exporting then re-importing
        val encoded = RuleJsonCodec.encode(copyRule)
        val decoded = RuleJsonCodec.decode(encoded)

        // Then: the action, its type, and its config survive the round trip unchanged
        decoded.isSuccess shouldBe true
        decoded.getOrThrow().single().rule.actions shouldBe copyRule.actions
        encoded shouldContain "\"copy_to_clipboard\""
    }

    @Test
    fun `export re-import round-trips a rule with a MUTE_NOTIFICATION action`() {
        // Given: a rule whose only action is the config-less mute
        val muteRule = rule.copy(actions = persistentListOf(createTestAction(id = "a1", type = ActionType.MUTE_NOTIFICATION)))

        // When: exporting then re-importing
        val encoded = RuleJsonCodec.encode(muteRule)
        val decoded = RuleJsonCodec.decode(encoded)

        // Then
        decoded.getOrThrow().single().rule.actions shouldBe muteRule.actions
        encoded shouldContain "\"mute_notification\""
    }

    @Test
    fun `export re-import round-trips both keep latest scopes`() {
        KeepLatestScope.entries.forEach { scope ->
            val keepRule = rule.copy(actions = persistentListOf(RuleAction.createKeepLatest("a1", scope)))

            val encoded = RuleJsonCodec.encode(keepRule)

            encoded shouldContain "\"keep_latest\""
            RuleJsonCodec.decode(encoded).getOrThrow().single().rule.actions.single().getKeepLatestScope() shouldBe scope
        }
    }

    @Test
    fun `export re-import round-trips an only-repeats mute`() {
        val muteRule = rule.copy(actions = persistentListOf(RuleAction.createMute("a1", MuteMode.ONLY_REPEATS, windowMinutes = 25)))

        val decoded = RuleJsonCodec.decode(RuleJsonCodec.encode(muteRule)).getOrThrow().single().rule.actions.single()

        decoded.muteRepeatsWindowMinutesOrNull() shouldBe 25
    }

    @Test
    fun `alert after read round-trips when off and defaults to on without the key`() {
        fun roundTrip(action: RuleAction) = RuleJsonCodec.decode(RuleJsonCodec.encode(rule.copy(actions = persistentListOf(action))))
            .getOrThrow().single().rule.actions.single()

        roundTrip(RuleAction.createMute("a1", MuteMode.ONLY_REPEATS, alertAfterRead = false)).getMuteAlertAfterRead() shouldBe false
        val withoutKey = roundTrip(RuleAction.createMute("a1", MuteMode.ONLY_REPEATS))
        withoutKey.config.containsKey(MUTE_ALERT_AFTER_READ_KEY) shouldBe false
        withoutKey.getMuteAlertAfterRead() shouldBe true
    }

    @Test
    fun `a legacy throttle snooze still imports as a throttle`() {
        val legacy = rule.copy(actions = persistentListOf(RuleAction.createThrottleSnooze("a1", windowMinutes = 2)))

        val decoded = RuleJsonCodec.decode(RuleJsonCodec.encode(legacy)).getOrThrow().single().rule.actions.single()

        decoded.getSnoozeMode() shouldBe SnoozeMode.THROTTLE
        decoded.getThrottleWindowMinutes() shouldBe 2
    }

    @Test
    fun `export re-import round-trips a rule with a SEND_REPLY action`() {
        // Given: a rule whose only action is a SEND_REPLY (BETA) action with a placeholder template
        val sendReplyRule = rule.copy(
            actions = persistentListOf(
                createTestAction(
                    id = "a1",
                    type = ActionType.SEND_REPLY,
                    config = mapOf("send_reply_template" to "Got it, thanks {{field.sender}}"),
                ),
            ),
        )

        // When: exporting then re-importing
        val encoded = RuleJsonCodec.encode(sendReplyRule)
        val decoded = RuleJsonCodec.decode(encoded)

        // Then: the action, its type, and its config survive the round trip unchanged
        decoded.isSuccess shouldBe true
        val decodedRule = decoded.getOrThrow().single().rule
        decodedRule.actions shouldBe sendReplyRule.actions
        encoded shouldContain "\"send_reply\""
    }

    @Test
    fun `export re-import preserves tap action targets in every mode`() {
        val label = TapActionTarget.Label(listOf("Archive", "File away"), MatchingOperator.CONTAINS, ignoreCase = false)
        val targets = listOf(
            label,
            TapActionTarget.Type(ButtonSemanticType.MARK_AS_READ, fallback = null),
            TapActionTarget.Type(ButtonSemanticType.ARCHIVE, fallback = label),
            TapActionTarget.Position(3),
        )
        val tapRule = rule.copy(
            actions = persistentListOf<RuleAction>().addAll(
                targets.mapIndexed { index, target -> RuleAction.createTapNotificationAction("tap-$index", target) },
            ),
        )

        val encoded = RuleJsonCodec.encode(tapRule)
        val decoded = RuleJsonCodec.decode(encoded).getOrThrow().single()

        encoded shouldContain "\"tap_notification_action\""
        decoded.rule.actions shouldBe tapRule.actions
        decoded.rule.actions.map { it.getTapActionTarget() } shouldBe targets
        decoded.skippedActions shouldBe emptyList()
    }

    @Test
    fun `broadcast actions round-trip against their golden export`() {
        val automation = BroadcastPreset.AUTOMATION.defaults()
        val ntfyDefaults = BroadcastPreset.NTFY.defaults()
        val ntfy = ntfyDefaults.copy(extras = listOf(BroadcastExtra("topic", "notifications")) + ntfyDefaults.extras.drop(1))
        val actions = listOf(RuleAction.createSendBroadcast("ntfy", ntfy), RuleAction.createSendBroadcast("automation", automation))
        val broadcastRule = createTestRule(id = "broadcast-rule", name = "Send to another app", actions = actions)
        val golden = checkNotNull(javaClass.getResource("/rule-export-broadcast.json")).readText()

        val encoded = RuleJsonCodec.encode(broadcastRule)
        val decoded = RuleJsonCodec.decode(golden).getOrThrow().single()

        encoded.trim() shouldBe golden.trim()
        decoded.rule.actions shouldBe actions
        decoded.rule.actions.map { it.getBroadcastConfig() } shouldBe listOf(ntfy, automation)
        decoded.skippedActions shouldBe emptyList()
    }

    @Test
    fun `open notification round-trips against its golden export`() {
        val action = RuleAction.createOpenNotification("open", LockedBehavior.SKIP)
        val openRule = createTestRule(id = "open-rule", name = "Open the notification", actions = listOf(action))
        val golden = checkNotNull(javaClass.getResource("/rule-export-open-notification.json")).readText()

        RuleJsonCodec.encode(openRule).trim() shouldBe golden.trim()

        val decoded = RuleJsonCodec.decode(golden).getOrThrow().single()
        decoded.rule.actions shouldBe listOf(action)
        decoded.rule.actions.single().getLockedBehavior() shouldBe LockedBehavior.SKIP
        decoded.skippedActions shouldBe emptyList()
    }

    @Test
    fun `open app round-trips against its golden export`() {
        val action = RuleAction.createOpenApp("open-app", AppInfo("com.example.auth", "Authenticator"), LockedBehavior.SKIP)
        val openRule = createTestRule(id = "open-app-rule", name = "Open an app", actions = listOf(action))
        val golden = checkNotNull(javaClass.getResource("/rule-export-open-app.json")).readText()

        RuleJsonCodec.encode(openRule).trim() shouldBe golden.trim()

        val decoded = RuleJsonCodec.decode(golden).getOrThrow().single()
        decoded.rule.actions shouldBe listOf(action)
        decoded.skippedActions shouldBe emptyList()
    }

    @Test
    fun `open app without a package is skipped on import`() {
        val action = RuleAction.createOpenApp("open-app", AppInfo("", "Nothing"))

        val decoded = RuleJsonCodec.decode(RuleJsonCodec.encode(createTestRule(actions = listOf(action)))).getOrThrow().single()

        decoded.rule.actions shouldBe emptyList()
        decoded.skippedActions shouldBe listOf("open_app")
    }

    @Test
    fun `Quick actions round-trips against its golden export`() {
        val buttons = listOf(
            QuickActionButton(QuickActionKind.SHARE, "Share title", mapOf(QUICK_ACTION_TEXT_KEY to "{{title}}")),
            QuickActionButton(QuickActionKind.OPEN_LINK, params = mapOf(QUICK_ACTION_URL_KEY to "https://example.com/?q={{title}}")),
            QuickActionButton(QuickActionKind.DETAILS),
        )
        val action = RuleAction.createQuickActions("qa-1", buttons, QuickActionsBodyTap.DETAILS, "{{app_name}}")
        val quickRule = createTestRule(id = "quick-rule", name = "Quick actions", actions = listOf(action))
        val golden = checkNotNull(javaClass.getResource("/rule-export-quick-actions.json")).readText()

        val encoded = RuleJsonCodec.encode(quickRule)
        val decoded = RuleJsonCodec.decode(golden).getOrThrow().single()

        encoded.trim() shouldBe golden.trim()
        decoded.rule.actions shouldBe quickRule.actions
        decoded.rule.actions.single().getQuickActionButtons() shouldBe buttons
        decoded.skippedActions shouldBe emptyList()
    }

    @Test
    fun `condition ignoreCase round-trips on the wire and an absent value decodes as true`() {
        val caseRule = rule.copy(
            conditions = persistentListOf(createTestCondition(id = "c1", value = "Paid", ignoreCase = false)),
        )
        val encoded = RuleJsonCodec.encode(caseRule)
        encoded shouldContain "\"ignoreCase\": false"

        RuleJsonCodec.decode(encoded).getOrThrow().single().rule.conditions shouldBe caseRule.conditions

        val absent = encoded.replace(Regex(""",\s*"ignoreCase"\s*:\s*false"""), "")
        RuleJsonCodec.decode(absent).getOrThrow().single().rule.conditions shouldBe
            listOf(createTestCondition(id = "c1", value = "Paid", ignoreCase = true))
    }

    @Test
    fun `condition negate round-trips on the wire`() {
        val negated = rule.copy(conditions = persistentListOf(createTestCondition(id = "c1", value = "spam", negate = true)))
        val encoded = RuleJsonCodec.encode(negated)
        encoded shouldContain "\"negate\": true"
        RuleJsonCodec.decode(encoded).getOrThrow().single().rule.conditions shouldBe negated.conditions
    }

    @Test
    fun `title_or_content round-trips`() {
        val combined = rule.copy(
            conditions = persistentListOf(createTestCondition(id = "c1", condition = MatchingCondition.TITLE_OR_CONTENT, value = "otp")),
        )
        val encoded = RuleJsonCodec.encode(combined)
        encoded shouldContain "\"title_or_content\""
        RuleJsonCodec.decode(encoded).getOrThrow().single().rule.conditions shouldBe combined.conditions
    }

    private fun encodeWithConditionValue(value: String, operator: MatchingOperator = MatchingOperator.CONTAINS): String = RuleJsonCodec.encode(rule.copy(conditions = persistentListOf(createTestCondition(id = "c1", operator = operator, value = value))))

    @Test
    fun `decode rejects a content condition with a blank value`() {
        RuleJsonCodec.decode(encodeWithConditionValue("   ")).exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.BlankConditionValue>()
        RuleJsonCodec.decode(encodeWithConditionValue("")).exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.BlankConditionValue>()
    }

    private fun withContentValues(valuesJson: String): String {
        val encoded = encodeWithConditionValue("placeholder")
        return encoded.replace(Regex("""\"values\":\s*\[[^\]]*\]"""), "\"values\": $valuesJson")
    }

    @Test
    fun `several values encode as a values array and round-trip`() {
        val several = rule.copy(
            conditions = persistentListOf(createTestCondition(id = "c1", values = listOf("shipped", "out for delivery"))),
        )

        val encoded = RuleJsonCodec.encode(several)

        encoded shouldContain "\"values\""
        encoded shouldNotContain "\"value\":"
        RuleJsonCodec.decode(encoded).getOrThrow().single().rule.conditions shouldBe several.conditions
    }

    @Test
    fun `decode rejects an empty values list`() {
        RuleJsonCodec.decode(withContentValues("[]")).exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.BlankConditionValue>()
    }

    @Test
    fun `decode rejects a blank entry among several values`() {
        RuleJsonCodec.decode(withContentValues("""["ok", "  "]""")).exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.BlankConditionValue>()
    }

    @Test
    fun `decode rejects an invalid regex among several values`() {
        val encoded = RuleJsonCodec.encode(
            rule.copy(
                conditions = persistentListOf(
                    createTestCondition(id = "c1", operator = MatchingOperator.REGEX_MATCH, values = listOf("\\d+", "(unclosed")),
                ),
            ),
        )

        val failure = RuleJsonCodec.decode(encoded).exceptionOrNull()

        failure.shouldBeInstanceOf<RuleImportFailure.InvalidRegex>().pattern shouldBe "(unclosed"
    }

    @Test
    fun `decode rejects a blank value inside a nested group`() {
        val nested = rule.copy(
            conditions = persistentListOf(
                RuleCondition.Group(
                    id = "g",
                    combinator = ConditionCombinator.ANY,
                    children = persistentListOf(createTestCondition(id = "c1", value = " ")),
                ),
            ),
        )

        RuleJsonCodec.decode(RuleJsonCodec.encode(nested)).exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.BlankConditionValue>()
    }

    @Test
    fun `decode rejects a lookahead regex as unsupported`() {
        val failure = RuleJsonCodec.decode(encodeWithConditionValue("foo(?=bar)", MatchingOperator.REGEX_MATCH)).exceptionOrNull()

        failure.shouldBeInstanceOf<RuleImportFailure.UnsupportedRegex>().pattern shouldBe "foo(?=bar)"
    }

    @Test
    fun `decode rejects a regex condition whose pattern does not compile`() {
        val failure = RuleJsonCodec.decode(encodeWithConditionValue("(unclosed", MatchingOperator.REGEX_MATCH)).exceptionOrNull()

        failure.shouldBeInstanceOf<RuleImportFailure.InvalidRegex>()
        failure.pattern shouldBe "(unclosed"
    }

    @Test
    fun `decode accepts a valid regex condition and a regex-looking value on a non-regex operator`() {
        RuleJsonCodec.decode(encodeWithConditionValue("\\d{4}", MatchingOperator.REGEX_MATCH)).isSuccess shouldBe true
        RuleJsonCodec.decode(encodeWithConditionValue("(unclosed", MatchingOperator.CONTAINS)).isSuccess shouldBe true
    }

    @Test
    fun `decode fails on an unrecognized condition operator`() {
        // Given: a rule whose JSON has an operator this app version doesn't recognize
        val encoded = RuleJsonCodec.encode(rule)
        val tampered = encoded.replace("\"contains\"", "\"fuzzy_match\"")

        // When: decoding it
        val result = RuleJsonCodec.decode(tampered)

        // Then: decoding fails rather than silently dropping or misinterpreting the condition
        result.exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.UnknownValue>()
    }

    @Test
    fun `export re-import round-trips a rule with a nested condition group`() {
        // Given: a rule with one top-level Group whose children are a leaf condition and another,
        // nested Group - exercising the recursive shape end to end
        val innerGroup = RuleCondition.Group(
            id = "g2",
            combinator = ConditionCombinator.ANY,
            children = persistentListOf(
                createTestCondition(id = "c2", condition = MatchingCondition.TEXT_CONTENT, operator = MatchingOperator.CONTAINS, value = "Payment"),
                createTestDayOfWeekCondition(id = "c3", days = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)),
            ),
        )
        val groupedRule = rule.copy(
            conditions = persistentListOf(
                RuleCondition.Group(
                    id = "g1",
                    combinator = ConditionCombinator.ALL,
                    children = persistentListOf(
                        createTestCondition(id = "c1", condition = MatchingCondition.TITLE, operator = MatchingOperator.STARTS_WITH, value = "Payment"),
                        innerGroup,
                    ),
                ),
            ),
        )

        // When: exporting then re-importing
        val encoded = RuleJsonCodec.encode(groupedRule)
        val decoded = RuleJsonCodec.decode(encoded)

        // Then: the group tree survives the round trip exactly, at every nesting level
        decoded.isSuccess shouldBe true
        decoded.getOrThrow().single().rule.conditions shouldBe groupedRule.conditions
    }

    @Test
    fun `decode accepts a condition tree exactly at MAX_CONDITION_DEPTH`() {
        // Given: nested groups whose deepest node (the leaf) sits exactly at MAX_CONDITION_DEPTH
        // (the boundary is inclusive) - one fewer group level than the leaf's depth
        val tree = nestedGroupTree(depth = MAX_CONDITION_DEPTH - 1)
        val encoded = RuleJsonCodec.encode(rule.copy(conditions = persistentListOf(tree)))

        // When: decoding it
        val result = RuleJsonCodec.decode(encoded)

        // Then: decoding succeeds - the boundary itself is not rejected
        result.isSuccess shouldBe true
    }

    @Test
    fun `decode rejects a condition tree nested deeper than MAX_CONDITION_DEPTH`() {
        // Given: nested groups whose deepest node (the leaf) sits one level past MAX_CONDITION_DEPTH
        val tooDeepTree = nestedGroupTree(depth = MAX_CONDITION_DEPTH)
        val encoded = RuleJsonCodec.encode(rule.copy(conditions = persistentListOf(tooDeepTree)))

        // When: decoding it
        val result = RuleJsonCodec.decode(encoded)

        // Then: decoding fails cleanly instead of risking a stack overflow evaluating the rule
        result.exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.NestedTooDeeply>()
    }

    @Test
    fun `decode rejects an empty group at the top level and when nested`() {
        // Given: an empty group, alone and nested inside another group
        val empty = RuleCondition.Group(id = "g-empty", combinator = ConditionCombinator.ANY, children = persistentListOf())
        val nested = RuleCondition.Group(id = "g-outer", combinator = ConditionCombinator.ALL, children = persistentListOf(empty))

        listOf(empty, nested).forEach { condition ->
            // When: decoding a rule holding it
            val result = RuleJsonCodec.decode(RuleJsonCodec.encode(rule.copy(conditions = persistentListOf(condition))))

            // Then: the import is rejected with a typed failure (it would never match)
            result.exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.EmptyGroup>()
        }
    }

    @Test
    fun `decode rejects an unknown rule-level combinator instead of defaulting to ALL`() {
        // Given: a rule whose conditionLogic was typo'd
        val encoded = RuleJsonCodec.encode(rule.copy(conditionLogic = ConditionCombinator.ANY))
        val tampered = encoded.replace("\"conditionLogic\": \"ANY\"", "\"conditionLogic\": \"ANYY\"")
        tampered shouldNotBe encoded

        // When: decoding it
        val result = RuleJsonCodec.decode(tampered)

        // Then: the import is rejected with a typed failure carrying the bad value
        result.exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.UnknownCombinator>().value shouldBe "ANYY"
    }

    @Test
    fun `decode rejects an unknown group combinator instead of defaulting to ALL`() {
        // Given: a group whose combinator was typo'd
        val group = RuleCondition.Group(id = "g1", combinator = ConditionCombinator.ANY, children = persistentListOf(createTestCondition(id = "leaf")))
        val encoded = RuleJsonCodec.encode(rule.copy(conditions = persistentListOf(group)))
        val tampered = encoded.replace("\"combinator\": \"ANY\"", "\"combinator\": \"any\"")
        tampered shouldNotBe encoded

        // When: decoding it
        val result = RuleJsonCodec.decode(tampered)

        // Then: the import is rejected with a typed failure
        result.exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.UnknownCombinator>().value shouldBe "any"
    }

    @Test
    fun `a kind condition round-trips through the wire format`() {
        val kinds = RuleCondition.NotificationKindCondition(id = "k1", kinds = NotificationKind.entries.toSet())

        val encoded = RuleJsonCodec.encode(rule.copy(conditions = persistentListOf(kinds)))

        Regex(""""type"\s*:\s*"notification_kind"""").containsMatchIn(encoded) shouldBe true
        Regex(""""missed_call"""").containsMatchIn(encoded) shouldBe true
        RuleJsonCodec.decode(encoded).getOrThrow().single().rule.conditions shouldBe listOf(kinds)
    }

    @Test
    fun `decode rejects an unknown kind of notification`() {
        val kinds = RuleCondition.NotificationKindCondition(id = "k1", kinds = setOf(NotificationKind.MESSAGE))
        val encoded = RuleJsonCodec.encode(rule.copy(conditions = persistentListOf(kinds)))
        val tampered = encoded.replace("\"message\"", "\"hologram\"")
        tampered shouldNotBe encoded

        RuleJsonCodec.decode(tampered).exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.UnknownValue>()
    }

    @Test
    fun `decode rejects an unknown day of week with a typed failure`() {
        // Given: a day_of_week condition with a misspelled day
        val encoded = RuleJsonCodec.encode(rule.copy(conditions = persistentListOf(createTestDayOfWeekCondition(days = setOf(DayOfWeek.MONDAY)))))
        val tampered = encoded.replace("\"MONDAY\"", "\"MONDYA\"")
        tampered shouldNotBe encoded

        // When: decoding it
        val result = RuleJsonCodec.decode(tampered)

        // Then: a typed failure, not an IllegalArgumentException
        result.exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.InvalidSchedule>().value shouldBe "MONDYA"
    }

    @Test
    fun `decode rejects a malformed time range with a typed failure`() {
        // Given: a time_range condition whose start is not a valid time
        val encoded = RuleJsonCodec.encode(rule.copy(conditions = persistentListOf(createTestTimeRangeCondition(start = LocalTime.of(9, 0), end = LocalTime.of(17, 0)))))
        val badStart = encoded.replace("\"09:00\"", "\"25:99\"")
        val badEnd = encoded.replace("\"17:00\"", "\"soon\"")
        badStart shouldNotBe encoded
        badEnd shouldNotBe encoded

        // When / Then: both fail with a typed failure carrying the offending text
        RuleJsonCodec.decode(badStart).exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.InvalidSchedule>().value shouldBe "25:99"
        RuleJsonCodec.decode(badEnd).exceptionOrNull().shouldBeInstanceOf<RuleImportFailure.InvalidSchedule>().value shouldBe "soon"
    }

    /**
     * Builds a chain of [depth] nested [RuleCondition.Group]s around a single leaf condition, e.g.
     * `depth = 2` produces `Group(children = [Group(children = [leaf])])`. The outermost group sits
     * at nesting level 1 (same convention as [MAX_CONDITION_DEPTH]); the leaf sits at level `depth + 1`.
     */
    private fun nestedGroupTree(depth: Int): RuleCondition {
        var current: RuleCondition = createTestCondition(id = "leaf")
        for (level in depth downTo 1) {
            current = RuleCondition.Group(id = "g$level", combinator = ConditionCombinator.ALL, children = persistentListOf(current))
        }
        return current
    }

    @Test
    fun `withFreshIdentityForImport regenerates every id and forces dry-run`() {
        // Given: a rule as it would arrive from decode(), potentially active and not dry-run
        val decodedRule = rule.copy(isActive = false, isDryRun = false)

        // When: preparing it for import
        val imported = decodedRule.withFreshIdentityForImport()

        // Then: the rule and every nested id changed, and it starts active + dry-run
        imported.id shouldNotBe decodedRule.id
        imported.conditions.single().id shouldNotBe decodedRule.conditions.single().id
        imported.saveDataFields().single().id shouldNotBe decodedRule.saveDataFields().single().id
        imported.actions.single().id shouldNotBe decodedRule.actions.single().id
        imported.isActive shouldBe true
        imported.isDryRun shouldBe true
        // Content is otherwise preserved
        imported.name shouldBe decodedRule.name
        (imported.conditions.single() as RuleCondition.ContentMatchCondition).values shouldBe
            (decodedRule.conditions.single() as RuleCondition.ContentMatchCondition).values
    }

    @Test
    fun `withFreshIdentityForImport repoints field references in action configs to the new field ids`() {
        // Given: a rule whose read-aloud and webhook actions reference its extracted field by id
        val field = createTestField(id = "field-1", method = ExtractionMethod.SmartAmountDetection())
        val decodedRule = createTestRule(
            actions = listOf(
                createTestAction(id = "a1", fields = listOf(field)),
                createTestAction(id = "a2", type = ActionType.READ_ALOUD, config = mapOf(READ_ALOUD_TEMPLATE_KEY to "Paid {{field.field-1}} at {{title}}")),
                createTestAction(
                    id = "a3",
                    type = ActionType.SEND_WEBHOOK,
                    config = mapOf(WEBHOOK_SELECTED_FIELDS_KEY to "title,field.field-1", WEBHOOK_TEMPLATE_KEY to """{"amount":"{{field.field-1}}"}"""),
                ),
            ),
        )

        // When: preparing it for import
        val imported = decodedRule.withFreshIdentityForImport()

        // Then: every reference follows the field to its new id; built-in tokens are untouched
        val newId = imported.saveDataFields().single().id
        imported.actions[1].config[READ_ALOUD_TEMPLATE_KEY] shouldBe "Paid {{field.$newId}} at {{title}}"
        imported.actions[2].config[WEBHOOK_SELECTED_FIELDS_KEY] shouldBe "title,field.$newId"
        imported.actions[2].config[WEBHOOK_TEMPLATE_KEY] shouldBe """{"amount":"{{field.$newId}}"}"""
    }

    @Test
    fun `importing the same file twice never collides with itself`() {
        // Given: the same decoded rule "imported" twice
        val firstImport = rule.withFreshIdentityForImport()
        val secondImport = rule.withFreshIdentityForImport()

        // Then: every id differs between the two imports
        firstImport.id shouldNotBe secondImport.id
        firstImport.conditions.single().id shouldNotBe secondImport.conditions.single().id
        firstImport.saveDataFields().single().id shouldNotBe secondImport.saveDataFields().single().id
        firstImport.actions.single().id shouldNotBe secondImport.actions.single().id
    }
}
