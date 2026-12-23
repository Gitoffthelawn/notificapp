package dev.gaferneira.notificapp.core.rulesharing

// FROZEN at release v1 — never edit or regenerate; if this fails you broke the rule wire format: add a tolerant decode instead.

import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.ExtractionSource
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.READ_ALOUD_TEMPLATE_KEY
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField.ExtractionMethod
import dev.gaferneira.notificapp.domain.model.RuleField.FieldType
import dev.gaferneira.notificapp.domain.model.SEND_REPLY_TEMPLATE_KEY
import dev.gaferneira.notificapp.domain.model.ValueComparator
import dev.gaferneira.notificapp.domain.model.ValueDetector
import dev.gaferneira.notificapp.domain.model.WEBHOOK_ID_KEY
import dev.gaferneira.notificapp.domain.model.WEBHOOK_PAYLOAD_MODE_KEY
import dev.gaferneira.notificapp.domain.model.WEBHOOK_REF_KEY
import dev.gaferneira.notificapp.domain.model.WEBHOOK_SELECTED_FIELDS_KEY
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.WebhookAuth
import dev.gaferneira.notificapp.testutil.createTestAction
import dev.gaferneira.notificapp.testutil.createTestCondition
import dev.gaferneira.notificapp.testutil.createTestDayOfWeekCondition
import dev.gaferneira.notificapp.testutil.createTestField
import dev.gaferneira.notificapp.testutil.createTestGroupCondition
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.createTestTimeRangeCondition
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Locks the rules export wire format (v1) to a checked-in golden file. Any change to
 * [RuleJsonCodec.encode]'s output - a rename, a default change, a new required field - fails this
 * test instead of silently breaking every rule file already exported by users.
 *
 * The fixture below deliberately exercises every action type, every condition subtype (including a
 * nested group), ANY logic, every extraction method, and every condition operator, so a wire-format
 * regression in any one of them shows up here. The coverage tests at the bottom iterate
 * `ActionType.entries` and `RuleCondition`'s sealed subtypes, so adding a new one without extending
 * the golden file fails the build.
 */
class RuleJsonCodecGoldenFileTest {

    private val goldenFileResource = "/rule-export-v1.json"

    private val fixtureFields = listOf(
        createTestField(id = "field-anchors", name = "Between Anchors", fieldType = FieldType.STRING, method = ExtractionMethod.TextBetweenAnchors(startAnchor = "Total: ", endAnchor = " kr")),
        createTestField(id = "field-regex", name = "Regex", fieldType = FieldType.STRING, method = ExtractionMethod.RegexPattern(pattern = "(\\d+)", captureGroup = 1)),
        createTestField(id = "field-after", name = "After Keyword", fieldType = FieldType.CURRENCY, method = ExtractionMethod.TextAfterKeyword(keyword = "Total: ", maxLength = 20)),
        createTestField(id = "field-before", name = "Before Keyword", fieldType = FieldType.STRING, method = ExtractionMethod.TextBeforeKeyword(keyword = " kr")),
        createTestField(id = "field-line", name = "Line", fieldType = FieldType.STRING, method = ExtractionMethod.LineExtraction(lineNumber = 2), source = ExtractionSource.TITLE_AND_CONTENT),
        createTestField(id = "field-split", name = "Split", fieldType = FieldType.NUMBER, method = ExtractionMethod.SplitByDelimiter(delimiter = ",", takeIndex = 0)),
        createTestField(id = "field-contains", name = "Contains", fieldType = FieldType.BOOLEAN, method = ExtractionMethod.ContainsText(terms = listOf("declined", "rejected"), ignoreCase = false)),
        createTestField(id = "field-smart-amount", name = "Smart Amount", fieldType = FieldType.CURRENCY, method = ExtractionMethod.SmartAmountDetection()),
        createTestField(id = "field-smart-date", name = "Smart Date", fieldType = FieldType.DATE, method = ExtractionMethod.SmartDateDetection(occurrence = 2)),
        createTestField(id = "field-smart-code", name = "Smart Code", fieldType = FieldType.STRING, method = ExtractionMethod.SmartCodeDetection),
        createTestField(id = "field-smart-number", name = "Smart Number", fieldType = FieldType.NUMBER, method = ExtractionMethod.SmartNumberDetection()),
        createTestField(id = "field-smart-time", name = "Smart Time", fieldType = FieldType.STRING, method = ExtractionMethod.SmartTimeDetection(occurrence = -1)),
    )

    private val fixtureRule = createTestRule(
        id = "fixture-rule-id",
        name = "Golden Fixture Rule",
        description = "Exercises every action type, condition subtype, extraction method, and operator",
        category = "Testing",
        isActive = true,
        isDryRun = false,
        conditionLogic = ConditionCombinator.ANY,
        targetApps = listOf(
            AppInfo(packageName = "com.bank.example", name = "Example Bank", category = "Finance"),
            AppInfo(packageName = "com.example.other", name = "Other App"),
        ),
        conditions = listOf(
            createTestCondition(id = "cond-contains", condition = MatchingCondition.TEXT_CONTENT, operator = MatchingOperator.CONTAINS, value = "Total", ignoreCase = false),
            createTestCondition(id = "cond-starts", condition = MatchingCondition.TITLE, operator = MatchingOperator.STARTS_WITH, value = "Payment"),
            createTestCondition(id = "cond-ends", condition = MatchingCondition.APP_NAME, operator = MatchingOperator.ENDS_WITH, value = "Bank"),
            createTestCondition(id = "cond-equals", condition = MatchingCondition.PACKAGE_NAME, operator = MatchingOperator.EQUALS, value = "com.bank.example"),
            createTestCondition(id = "cond-regex", condition = MatchingCondition.TITLE_OR_CONTENT, operator = MatchingOperator.REGEX_MATCH, value = "\\d+"),
            createTestCondition(id = "cond-not-contains", condition = MatchingCondition.TEXT_CONTENT, operator = MatchingOperator.CONTAINS, value = "spam", negate = true),
            createTestCondition(id = "cond-word", condition = MatchingCondition.TEXT_CONTENT, operator = MatchingOperator.CONTAINS_WORD, value = "pin"),
            createTestDayOfWeekCondition(id = "cond-day-of-week", days = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)),
            createTestTimeRangeCondition(id = "cond-time-range", start = LocalTime.of(22, 0), end = LocalTime.of(6, 0)),
            RuleCondition.ExtractedValueCondition(id = "cond-extracted", fieldId = "field-after", comparator = ValueComparator.GREATER_THAN, value = "500", negate = true),
            RuleCondition.DetectedValueCondition(
                id = "cond-detected",
                detector = ValueDetector.AMOUNT,
                source = MatchingCondition.TITLE_OR_CONTENT,
                occurrence = -1,
                comparator = ValueComparator.GREATER_OR_EQUAL,
                value = "100.5",
                unit = "EUR",
                negate = true,
            ),
            createTestGroupCondition(
                id = "cond-group",
                combinator = ConditionCombinator.ANY,
                children = listOf(
                    createTestCondition(id = "cond-group-leaf", condition = MatchingCondition.TITLE, operator = MatchingOperator.EQUALS, value = "Alert"),
                    createTestGroupCondition(
                        id = "cond-group-nested",
                        combinator = ConditionCombinator.ALL,
                        children = listOf(createTestDayOfWeekCondition(id = "cond-group-nested-day", days = setOf(DayOfWeek.FRIDAY))),
                    ),
                ),
            ),
        ),
        actions = listOf(
            createTestAction(id = "action-save", type = ActionType.SAVE_DATA, fields = fixtureFields),
            createTestAction(id = "action-dismiss", type = ActionType.DISMISS_NOTIFICATION),
            createTestAction(id = "action-snooze", type = ActionType.SNOOZE_NOTIFICATION, config = mapOf("snooze_duration_minutes" to "30")),
            createTestAction(
                id = "action-alarm",
                type = ActionType.CREATE_ALARM,
                config = mapOf("alarm_vibration_enabled" to "true"),
            ),
            createTestAction(
                id = "action-flash",
                type = ActionType.FLASH_ALERT,
                config = mapOf("flash_count" to "5", "flash_duration_ms" to "300"),
            ),
            createTestAction(id = "action-read-aloud", type = ActionType.READ_ALOUD, config = mapOf(READ_ALOUD_TEMPLATE_KEY to "{{title}}: {{field.field-after}}")),
            createTestAction(id = "action-reply", type = ActionType.SEND_REPLY, config = mapOf(SEND_REPLY_TEMPLATE_KEY to "On my way, {{title}}")),
        ),
        createdAt = 1_751_500_000_000L,
        updatedAt = 1_751_500_000_000L,
    )

    private val fixtureWebhook = Webhook(
        id = "wh-db-id",
        name = "Ops hook",
        url = "https://hooks.example.com/notify",
        headers = mapOf("X-Env" to "header-secret"),
        auth = WebhookAuth.BearerToken("bearer-secret"),
        queryParams = mapOf("key" to "query-secret"),
        createdAt = 1_751_500_000_000L,
    )

    private val fixtureWebhookAction = createTestAction(
        id = "action-webhook",
        type = ActionType.SEND_WEBHOOK,
        config = mapOf(
            WEBHOOK_ID_KEY to "wh-db-id",
            WEBHOOK_PAYLOAD_MODE_KEY to "fields",
            WEBHOOK_SELECTED_FIELDS_KEY to "title,content",
        ),
    )

    private val fixtureRuleWithWebhook = fixtureRule.copy(actions = (fixtureRule.actions + fixtureWebhookAction).toImmutableList())

    private fun readResource(name: String): String = checkNotNull(javaClass.getResource(name)) {
        "Golden file resource not found: $name"
    }.readText()

    @Test
    fun `encoding the fixture rule matches the checked-in golden file`() {
        // When: encoding the fixture rule
        val encoded = RuleJsonCodec.encode(listOf(fixtureRuleWithWebhook), listOf(fixtureWebhook))

        // Then: it matches the golden file byte-for-byte
        encoded shouldBe readResource(goldenFileResource)
    }

    @Test
    fun `decoding the golden file round-trips back to the fixture rule`() {
        // When: decoding the golden file
        val decoded = RuleJsonCodec.decode(readResource(goldenFileResource))

        // Then: it reconstructs the fixture rule, its webhook action now pointing at the file-local ref
        decoded.isSuccess shouldBe true
        val file = decoded.getOrThrow()
        val result = file.single()
        result.skippedActions shouldBe emptyList()
        val expectedWebhookAction = fixtureWebhookAction.copy(
            config = mapOf(
                WEBHOOK_PAYLOAD_MODE_KEY to "fields",
                WEBHOOK_SELECTED_FIELDS_KEY to "title,content",
                WEBHOOK_REF_KEY to "webhook-1",
            ),
        )
        result.rule shouldBe fixtureRule.copy(actions = (fixtureRule.actions + expectedWebhookAction).toImmutableList())
        file.webhooks.single().ref shouldBe "webhook-1"
    }

    @Test
    fun `the golden file contains none of the webhook secrets`() {
        listOf("header-secret", "bearer-secret", "query-secret").forEach { secret ->
            readResource(goldenFileResource) shouldNotContain secret
        }
    }

    @Test
    fun `the golden file contains no device-local action config keys`() {
        DeviceLocalActionConfig.allKeys().forEach { key ->
            readResource(goldenFileResource) shouldNotContain "\"$key\""
        }
    }

    private val typesAddedAfterV1 = setOf(
        ActionType.COPY_TO_CLIPBOARD,
        ActionType.TAP_NOTIFICATION_ACTION,
        ActionType.QUICK_ACTIONS,
        ActionType.SEND_BROADCAST,
        ActionType.OPEN_NOTIFICATION,
        ActionType.OPEN_APP,
        ActionType.MUTE_NOTIFICATION,
        ActionType.KEEP_LATEST,
    )

    @Test
    fun `the golden file contains every action type`() {
        // Given: the wire name of every ActionType, taken from the serializer so a new type is picked up automatically
        // Action types added after v1 was frozen are excluded: the golden file must never be edited, their round trip lives in RuleJsonCodecTest.
        val wireNames = ActionType.entries.filterNot { it in typesAddedAfterV1 }.map { Json.encodeToJsonElement(ActionType.serializer(), it).jsonPrimitive.content }

        // When: reading the types actually present in the golden file
        val golden = readResource(goldenFileResource)

        // Then: each one appears as an action type, so a future ActionType can't be forgotten here
        wireNames.forEach { golden shouldContain "\"type\": \"$it\"" }
    }

    /** As [typesAddedAfterV1]: their round trip lives in RuleJsonCodecTest. */
    private val conditionsAddedAfterV1 = setOf(RuleCondition.NotificationKindCondition::class)

    @Test
    fun `the golden file contains every condition subtype`() {
        // Given: every permitted subtype of the sealed RuleCondition hierarchy
        val allSubtypes = RuleCondition::class.java.permittedSubclasses.map { it.kotlin }.toSet() - conditionsAddedAfterV1
        allSubtypes.isNotEmpty() shouldBe true

        // When: decoding the golden file and walking its condition tree (groups included)
        val decoded = RuleJsonCodec.decode(readResource(goldenFileResource)).getOrThrow().single().rule
        val present = decoded.conditions.flatMap { it.flatten() }.map { it::class }.toSet()

        // Then: no subtype is missing, so a new RuleCondition subtype fails here until the fixture covers it
        present shouldContainAll allSubtypes
    }

    @Test
    fun `the golden file covers ANY logic and a nested group`() {
        val decoded = RuleJsonCodec.decode(readResource(goldenFileResource)).getOrThrow().single().rule
        decoded.conditionLogic shouldBe ConditionCombinator.ANY
        decoded.conditions.filterIsInstance<RuleCondition.Group>()
            .any { group -> group.children.any { it is RuleCondition.Group } } shouldBe true
    }

    private fun RuleCondition.flatten(): List<RuleCondition> = when (this) {
        is RuleCondition.Group -> listOf(this) + children.flatMap { it.flatten() }
        else -> listOf(this)
    }
}
