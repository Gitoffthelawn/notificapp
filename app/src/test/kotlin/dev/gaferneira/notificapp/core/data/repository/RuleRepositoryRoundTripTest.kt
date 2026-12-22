package dev.gaferneira.notificapp.core.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.gaferneira.notificapp.core.data.local.AppDatabase
import dev.gaferneira.notificapp.core.data.local.entity.SelectedAppEntity
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.ExtractionSource
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.RuleField.ExtractionMethod
import dev.gaferneira.notificapp.domain.model.SnoozeSchedule
import dev.gaferneira.notificapp.domain.model.ValueComparator
import dev.gaferneira.notificapp.domain.model.ValueDetector
import dev.gaferneira.notificapp.domain.model.WebhookPayloadConfig
import dev.gaferneira.notificapp.domain.model.WebhookPayloadMode
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Saves a rule exercising every condition subtype, action type and extraction method through the
 * real [RuleRepositoryImpl] against an in-memory Room database, then reloads it. Guards the whole
 * entity/mapper/DTO chain against silently dropping or mangling a property.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RuleRepositoryRoundTripTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: RuleRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RuleRepositoryImpl(database.ruleDao(), database.selectedAppDao(), UnconfinedTestDispatcher(), mockk())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `a fully populated rule loads back equal to what was saved`() = runBlocking<Unit> {
        seedApps()
        val rule = fullRule()

        repository.saveRule(rule).isSuccess shouldBe true

        repository.getRule(RULE_ID).getOrThrow() shouldBe rule
    }

    @Test
    fun `list queries assemble the same rule as getRule`() = runBlocking<Unit> {
        seedApps()
        val rule = fullRule()
        repository.saveRule(rule)

        repository.getRulesForApp("com.bank").getOrThrow() shouldBe listOf(rule)
        repository.getAllRules().getOrThrow() shouldBe listOf(rule)
    }

    @Test
    fun `updating a rule persists exactly the edit with no orphans`() = runBlocking<Unit> {
        seedApps()
        val original = fullRule()
        repository.saveRule(original)

        val saveData = original.actions.first { it.type == ActionType.SAVE_DATA }
        val flash = original.actions.first { it.type == ActionType.FLASH_ALERT }
        val updated = original.copy(
            conditions = original.conditions.filterNot { it.id == "cond-time" }.toImmutableList(),
            actions = original.actions.map {
                when (it.id) {
                    flash.id -> it.copy(config = it.config + ("flash_count" to "9"))
                    saveData.id -> it.copy(fields = it.fields.filterNot { f -> f.id == "field-regex" }.toImmutableList())
                    else -> it
                }
            }.toImmutableList(),
        )
        repository.saveRule(updated).isSuccess shouldBe true

        repository.getRule(RULE_ID).getOrThrow() shouldBe updated
        val dao = database.ruleDao()
        dao.getConditionsForRule(RULE_ID).map { it.id }.toSet() shouldBe updated.conditions.map { it.id }.toSet()
        dao.getFieldsForAction(saveData.id).map { it.id }.toSet() shouldBe updated.actions.first { it.id == saveData.id }.fields.map { it.id }.toSet()
        dao.getActionsForRule(RULE_ID).size shouldBe updated.actions.size
        dao.getTargetAppsForRule(RULE_ID).toSet() shouldBe setOf("com.bank", "com.shop")
    }

    @Test
    fun `reordering conditions, actions and fields persists the new order`() = runBlocking<Unit> {
        seedApps()
        val original = fullRule()
        repository.saveRule(original)

        val reordered = original.copy(
            conditions = original.conditions.reversed().toImmutableList(),
            actions = original.actions.reversed().map {
                if (it.type == ActionType.SAVE_DATA) it.copy(fields = it.fields.reversed().toImmutableList()) else it
            }.toImmutableList(),
        )
        repository.saveRule(reordered).isSuccess shouldBe true

        val loaded = repository.getRule(RULE_ID).getOrThrow()!!
        loaded shouldBe reordered
        loaded.conditions.map { it.id } shouldBe original.conditions.map { it.id }.reversed()
        repository.getAllRules().getOrThrow() shouldBe listOf(reordered)
        repository.getRulesForApp("com.bank").getOrThrow() shouldBe listOf(reordered)
    }

    private suspend fun seedApps() {
        database.selectedAppDao().apply {
            insert(SelectedAppEntity("com.bank", "Bank"))
            insert(SelectedAppEntity("com.shop", "Shop"))
        }
    }

    private fun allFields() = listOf(
        field("field-between", ExtractionMethod.TextBetweenAnchors("from ", " on", ignoreCase = false)),
        field("field-regex", ExtractionMethod.RegexPattern("(\\d+)", captureGroup = 1), RuleField.FieldType.NUMBER),
        field("field-after", ExtractionMethod.TextAfterKeyword("code:", maxLength = 8, ignoreCase = false)),
        field("field-before", ExtractionMethod.TextBeforeKeyword("USD")),
        field("field-line", ExtractionMethod.LineExtraction(2)),
        field("field-split", ExtractionMethod.SplitByDelimiter("|", 1)),
        field("field-contains", ExtractionMethod.ContainsText(listOf("paid", "refund"), ignoreCase = false), RuleField.FieldType.BOOLEAN),
        field("field-amount", ExtractionMethod.SmartAmountDetection(occurrence = 2), RuleField.FieldType.CURRENCY, unit = "USD"),
        field("field-date", ExtractionMethod.SmartDateDetection(), RuleField.FieldType.DATE, required = true),
        field("field-number", ExtractionMethod.SmartNumberDetection(occurrence = 1), RuleField.FieldType.NUMBER),
        field("field-time", ExtractionMethod.SmartTimeDetection()),
        field("field-code", ExtractionMethod.SmartCodeDetection),
    )

    private fun allConditions() = listOf(
        RuleCondition.ContentMatchCondition(
            id = "cond-content",
            condition = MatchingCondition.TITLE_OR_CONTENT,
            operator = MatchingOperator.CONTAINS_WORD,
            values = listOf("payment", "charge", "refund"),
            ignoreCase = false,
            negate = true,
        ),
        RuleCondition.ExtractedValueCondition(
            id = "cond-extracted",
            fieldId = "field-amount",
            comparator = ValueComparator.GREATER_OR_EQUAL,
            value = "100.50",
            negate = true,
        ),
        RuleCondition.DetectedValueCondition(
            id = "cond-detected",
            detector = ValueDetector.AMOUNT,
            source = MatchingCondition.TITLE,
            occurrence = -1,
            comparator = ValueComparator.LESS_OR_EQUAL,
            value = "99.5",
            unit = "EUR",
            negate = true,
        ),
        RuleCondition.DayOfWeekCondition("cond-days", setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)),
        RuleCondition.TimeRangeCondition("cond-time", LocalTime.of(22, 0), LocalTime.of(6, 30)),
        RuleCondition.Group(
            id = "cond-group",
            combinator = ConditionCombinator.ANY,
            children = persistentListOf(
                RuleCondition.ContentMatchCondition(
                    id = "cond-child-1",
                    condition = MatchingCondition.APP_NAME,
                    operator = MatchingOperator.EQUALS,
                    values = listOf("Bank"),
                ),
                RuleCondition.Group(
                    id = "cond-nested",
                    combinator = ConditionCombinator.ALL,
                    children = persistentListOf(
                        RuleCondition.DayOfWeekCondition("cond-child-2", setOf(DayOfWeek.SUNDAY)),
                        RuleCondition.ExtractedValueCondition("cond-child-3", "field-date", ValueComparator.IS_TODAY),
                        RuleCondition.DetectedValueCondition(
                            id = "cond-child-4",
                            detector = ValueDetector.NUMBER,
                            comparator = ValueComparator.IS_PRESENT,
                        ),
                    ),
                ),
            ),
        ),
    )

    private fun allActions() = listOf(
        RuleAction.createSaveData("act-save", allFields().toImmutableList()),
        RuleAction(id = "act-dismiss", type = ActionType.DISMISS_NOTIFICATION, isEnabled = false),
        RuleAction.createScheduledSnooze(
            "act-snooze",
            SnoozeSchedule(startHour = 8, startMinute = 15, intervalMinutes = 30, windowEndHour = 20, windowEndMinute = 0),
            isEnabled = false,
        ),
        RuleAction.createAlarm("act-alarm", soundUri = "content://media/alarm/1", vibrationEnabled = false),
        RuleAction.createFlashAlert("act-flash", flashCount = 4, flashDurationMs = 250L, cooldownSeconds = 12),
        RuleAction.createSendWebhook(
            "act-webhook",
            webhookId = "webhook-1",
            payload = WebhookPayloadConfig(WebhookPayloadMode.FIELDS, setOf("field-amount", "field-date")),
        ),
        RuleAction.createReadAloud("act-read", template = "Paid {amount}", isEnabled = false),
        RuleAction.createSendReply("act-reply", template = "Thanks, noted"),
    )

    private fun fullRule(): Rule = Rule(
        id = RULE_ID,
        name = "Everything",
        description = "round trip",
        category = "Finance",
        isActive = false,
        isDryRun = true,
        deleteRawContentAfterExtraction = true,
        targetApps = persistentListOf(AppInfo("com.bank", "Bank"), AppInfo("com.shop", "Shop")),
        isIncludeMode = true,
        conditionLogic = ConditionCombinator.ANY,
        conditions = allConditions().toImmutableList(),
        actions = allActions().toImmutableList(),
        createdAt = 1_000L,
        updatedAt = 2_000L,
    )

    private fun field(
        id: String,
        method: ExtractionMethod,
        type: RuleField.FieldType = RuleField.FieldType.STRING,
        required: Boolean = false,
        unit: String? = null,
    ) = RuleField(
        id = id,
        name = id,
        fieldType = type,
        method = method,
        isRequired = required,
        defaultUnit = unit,
        source = ExtractionSource.TITLE_AND_CONTENT,
    )

    private companion object {
        const val RULE_ID = "rule-full"
    }
}
