package dev.gaferneira.notificapp.core.data.repository

// FROZEN at release v1 — never edit or regenerate; if this fails you broke stored data: add a migration/tolerant decode instead.

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.gaferneira.notificapp.core.backup.BackupCrypto
import dev.gaferneira.notificapp.core.data.local.AppDatabase
import dev.gaferneira.notificapp.core.data.local.mapper.ExtractedFieldValueMapper
import dev.gaferneira.notificapp.core.data.local.mapper.RuleExecutionMapper
import dev.gaferneira.notificapp.core.data.local.mapper.RuleMapper
import dev.gaferneira.notificapp.core.data.local.mapper.WebhookMapper
import dev.gaferneira.notificapp.core.data.preferences.UserPreferencesLocalDataSource
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.BackupSection
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.HttpMethod
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.RuleField.ExtractionMethod
import dev.gaferneira.notificapp.domain.model.WebhookAuth
import dev.gaferneira.notificapp.domain.model.WebhookDeliveryStatus
import dev.gaferneira.notificapp.domain.model.preferences.AppLanguage
import dev.gaferneira.notificapp.domain.model.preferences.RetentionPeriod
import dev.gaferneira.notificapp.domain.model.preferences.ThemePreference
import dev.gaferneira.notificapp.domain.model.preferences.UserPreferences
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Restores the frozen `frozen/backup-v1` archive sections (plain JSON, as written by the v1 build)
 * into the CURRENT code and asserts concrete values. The sections are wrapped in a fresh encryption
 * container here, so the encryption layer itself is not covered by this fixture (see BackupCryptoTest).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FrozenBackupRestoreTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: BackupRepositoryImpl
    private val crypto = BackupCrypto(iterations = 1_000)
    private val preferences: UserPreferencesLocalDataSource = mockk()
    private var storedPreferences = UserPreferences()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        coEvery { preferences.getUserPreferences() } answers { Result.success(storedPreferences) }
        coEvery { preferences.updateUserPreferences(any()) } answers {
            storedPreferences = firstArg<(UserPreferences) -> UserPreferences>()(storedPreferences)
            Result.success(Unit)
        }
        repository = BackupRepositoryImpl(database, database.backupDao(), preferences, crypto, "9.9.9", Dispatchers.Unconfined)
        val result = runBlocking { repository.restoreBackup(ByteArrayInputStream(frozenArchive()), PASSWORD, restoreHistory = true) }
        result.getOrThrow()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `manifest of the frozen archive is readable`() = runBlocking<Unit> {
        val manifest = repository.inspectBackup(ByteArrayInputStream(frozenArchive()), PASSWORD).getOrThrow()

        manifest.formatVersion shouldBe 1
        manifest.dbSchemaVersion shouldBe 1
        manifest.includesHistory shouldBe true
        manifest.count(BackupSection.RULES) shouldBe 2
        manifest.count(BackupSection.WEBHOOKS) shouldBe 3
        manifest.count(BackupSection.EXTRACTED_VALUES) shouldBe 6
    }

    @Test
    fun `rule rows restore with their flags`() = runBlocking<Unit> {
        val rules = database.backupDao().rules().associateBy { it.id }

        rules.size shouldBe 2
        with(rules.getValue("rule-1")) {
            name shouldBe "Bank alerts"
            description shouldBe "Card purchases"
            category shouldBe "Finance"
            isActive shouldBe true
            isDryRun shouldBe false
            deleteRawContentAfterExtraction shouldBe false
            isIncludeMode shouldBe true
            conditionLogic shouldBe "ALL"
            createdAt shouldBe 1_700_000_000_000L
            updatedAt shouldBe 1_700_000_050_000L
        }
        with(rules.getValue("rule-2")) {
            name shouldBe "Night mode"
            isActive shouldBe false
            isDryRun shouldBe true
            deleteRawContentAfterExtraction shouldBe true
            isIncludeMode shouldBe false
            conditionLogic shouldBe "ANY"
        }
        database.backupDao().ruleTargetApps().map { it.ruleId to it.packageName } shouldContainExactly
            listOf("rule-1" to "com.bank.app", "rule-1" to "com.wallet", "rule-2" to "com.chat")
    }

    @Test
    fun `rule 1 decodes conditions and actions through the current mappers`() = runBlocking<Unit> {
        val rule = decodeRule("rule-1")

        rule.conditionLogic shouldBe ConditionCombinator.ALL
        val content = rule.conditions[0] as RuleCondition.ContentMatchCondition
        content.values shouldBe listOf("paid", "charged")
        content.ignoreCase shouldBe true
        val title = rule.conditions[1] as RuleCondition.ContentMatchCondition
        title.operator.name shouldBe "REGEX_MATCH"
        title.negate shouldBe true
        val extracted = rule.conditions[2] as RuleCondition.ExtractedValueCondition
        extracted.fieldId shouldBe "f-amount"
        extracted.comparator.name shouldBe "GREATER_OR_EQUAL"
        extracted.value shouldBe "50"

        rule.actions.map { it.type } shouldContainExactly
            listOf(ActionType.SAVE_DATA, ActionType.DISMISS_NOTIFICATION, ActionType.SEND_WEBHOOK, ActionType.SEND_REPLY)
        rule.actions[3].isEnabled shouldBe false
        rule.actions[3].config shouldBe mapOf("send_reply_template" to "Thanks, got {{title}}")
        rule.actions[2].config shouldBe mapOf(
            "webhook_id" to "wh-1",
            "webhook_payload_mode" to "fields",
            "webhook_selected_fields" to "title,content,field.f-amount",
        )
    }

    @Test
    fun `save data fields restore with every extraction method`() = runBlocking<Unit> {
        val fields = decodeRule("rule-1").actions.first { it.type == ActionType.SAVE_DATA }.fields.associateBy { it.id }

        fields.size shouldBe 12
        fields.getValue("f-amount").let {
            it.fieldType shouldBe RuleField.FieldType.CURRENCY
            it.method shouldBe ExtractionMethod.SmartAmountDetection(2)
            it.isRequired shouldBe true
            it.defaultUnit shouldBe "USD"
            it.source.name shouldBe "TITLE_AND_CONTENT"
        }
        fields.getValue("f-merchant").method shouldBe ExtractionMethod.TextBetweenAnchors("at ", " on", false)
        fields.getValue("f-code").method shouldBe ExtractionMethod.RegexPattern("(\\d{6})", 1)
        fields.getValue("f-code").source.name shouldBe "TITLE"
        fields.getValue("f-after").method shouldBe ExtractionMethod.TextAfterKeyword("Balance:", 12, true)
        fields.getValue("f-before").method shouldBe ExtractionMethod.TextBeforeKeyword("EUR", false)
        fields.getValue("f-line").method shouldBe ExtractionMethod.LineExtraction(3)
        fields.getValue("f-split").method shouldBe ExtractionMethod.SplitByDelimiter("|", 2)
        fields.getValue("f-split").defaultUnit shouldBe "km"
        fields.getValue("f-contains").method shouldBe ExtractionMethod.ContainsText(listOf("paid", "pagado"), true)
        fields.getValue("f-contains").fieldType shouldBe RuleField.FieldType.BOOLEAN
        fields.getValue("f-date").method shouldBe ExtractionMethod.SmartDateDetection(1)
        fields.getValue("f-date").fieldType shouldBe RuleField.FieldType.DATE
        fields.getValue("f-number").method shouldBe ExtractionMethod.SmartNumberDetection(null)
        fields.getValue("f-time").method shouldBe ExtractionMethod.SmartTimeDetection(3)
        fields.getValue("f-smartcode").method shouldBe ExtractionMethod.SmartCodeDetection
    }

    @Test
    fun `rule 2 restores nested groups and every other action type`() = runBlocking<Unit> {
        val rule = decodeRule("rule-2")

        rule.conditionLogic shouldBe ConditionCombinator.ANY
        (rule.conditions[0] as RuleCondition.DayOfWeekCondition).days shouldBe setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)
        (rule.conditions[1] as RuleCondition.TimeRangeCondition).let {
            it.start shouldBe LocalTime.of(22, 0)
            it.end shouldBe LocalTime.of(6, 30)
        }
        val group = rule.conditions[2] as RuleCondition.Group
        group.combinator shouldBe ConditionCombinator.ANY
        (group.children[0] as RuleCondition.ContentMatchCondition).condition.name shouldBe "APP_NAME"
        val inner = group.children[1] as RuleCondition.Group
        inner.combinator shouldBe ConditionCombinator.ALL
        (inner.children[0] as RuleCondition.ExtractedValueCondition).negate shouldBe true
        (inner.children[1] as RuleCondition.DayOfWeekCondition).days shouldBe setOf(DayOfWeek.SUNDAY)

        rule.actions.map { it.id to it.type } shouldContainExactly listOf(
            "a-snooze" to ActionType.SNOOZE_NOTIFICATION,
            "a-snooze-sched" to ActionType.SNOOZE_NOTIFICATION,
            "a-snooze-thr" to ActionType.SNOOZE_NOTIFICATION,
            "a-alarm" to ActionType.CREATE_ALARM,
            "a-flash" to ActionType.FLASH_ALERT,
            "a-read" to ActionType.READ_ALOUD,
            "a-hook-template" to ActionType.SEND_WEBHOOK,
        )
        val actions = rule.actions.associateBy { it.id }
        actions.getValue("a-snooze").config shouldBe mapOf("snooze_duration_minutes" to "45")
        actions.getValue("a-snooze-thr").config["snooze_throttle_window_minutes"] shouldBe "25"
        actions.getValue("a-alarm").config["alarm_vibration_pattern"] shouldBe "pulse"
        actions.getValue("a-alarm").config["alarm_background_type"] shouldBe "IMAGE"
        actions.getValue("a-flash").config["flash_count"] shouldBe "5"
        actions.getValue("a-read").config["read_aloud_template"] shouldBe "New message: {{title}}"
        actions.getValue("a-hook-template").isEnabled shouldBe false
        actions.getValue("a-hook-template").config["webhook_template"] shouldBe "{\"t\":\"{{title}}\"}"
    }

    @Test
    fun `webhooks restore with auth, headers and query params`() = runBlocking<Unit> {
        val webhooks = database.backupDao().webhooks().map(WebhookMapper::toDomain).associateBy { it.id }

        webhooks.size shouldBe 3
        webhooks.getValue("wh-1").let {
            it.auth shouldBe WebhookAuth.BearerToken("tok-bearer-123")
            it.headers shouldBe mapOf("X-Env" to "prod", "Content-Language" to "en")
            it.queryParams shouldBe mapOf("channel" to "alerts")
            it.method shouldBe HttpMethod.POST
            it.lastDeliveryStatus shouldBe WebhookDeliveryStatus.DELIVERED
            it.lastDeliveryAt shouldBe 1_700_000_100_000L
        }
        webhooks.getValue("wh-2").let {
            it.auth shouldBe WebhookAuth.ApiKeyHeader("X-Api-Key", "key-456")
            it.method shouldBe HttpMethod.PUT
            it.lastDeliveryStatus shouldBe WebhookDeliveryStatus.UNREACHABLE
            it.queryParams shouldBe mapOf("source" to "notificapp", "v" to "2")
        }
        webhooks.getValue("wh-3").let {
            it.auth shouldBe WebhookAuth.None
            it.method shouldBe HttpMethod.GET
            it.needsSetup shouldBe true
        }
    }

    @Test
    fun `notifications restore with their capture offset`() = runBlocking<Unit> {
        val notifications = database.backupDao().notificationsAfter("", 10).associateBy { it.id }

        notifications.values.forEach { it.actionButtons shouldBe "[]" }
        notifications.size shouldBe 3
        notifications.getValue("n-1").let {
            it.packageName shouldBe "com.bank.app"
            it.title shouldBe "Card purchase"
            it.timestamp shouldBe 1_700_001_000_000L
            it.isProcessed shouldBe true
            it.appliedRulesCount shouldBe 1
            it.sbnKey shouldBe "0|com.bank.app|7|null|10042"
            it.contentHash shouldBe "hash-1"
            it.utcOffsetMinutes shouldBe 120
        }
        notifications.getValue("n-2").let {
            it.title shouldBe null
            it.isProcessed shouldBe false
            it.utcOffsetMinutes shouldBe -210
        }
        notifications.getValue("n-3").let {
            it.rawContent shouldBe ""
            it.content shouldBe null
        }
    }

    @Test
    fun `executions restore with action results, snapshots and null links`() = runBlocking<Unit> {
        val executions = database.backupDao().executionsAfter("", 10).associateBy { it.id }

        executions.size shouldBe 3
        val ex1 = executions.getValue("ex-1")
        ex1.notificationId shouldBe "n-1"
        ex1.ruleId shouldBe "rule-1"
        ex1.ruleName shouldBe "Bank alerts"
        ex1.notificationUtcOffsetMinutes shouldBe 120
        ex1.packageName shouldBe "com.bank.app"
        RuleExecutionMapper.decodeActionResults(ex1.actionResults).map { Triple(it.actionId, it.type, it.outcome) } shouldContainExactly listOf(
            Triple("a-save", ActionType.SAVE_DATA, ActionOutcome.SUCCESS),
            Triple("a-dismiss", ActionType.DISMISS_NOTIFICATION, ActionOutcome.SUCCESS),
            Triple("a-hook-fields", ActionType.SEND_WEBHOOK, ActionOutcome.FAILED),
        )

        val ex2 = executions.getValue("ex-2")
        ex2.wasDryRun shouldBe true
        ex2.notificationUtcOffsetMinutes shouldBe -210
        val results2 = RuleExecutionMapper.decodeActionResults(ex2.actionResults)
        results2[0].outcome shouldBe ActionOutcome.SUPPRESSED
        results2[0].reason shouldBe "superseded_by_dismiss"
        results2[1].outcome shouldBe ActionOutcome.SKIPPED
        results2[2].outcome shouldBe null

        val ex3 = executions.getValue("ex-3")
        ex3.notificationId shouldBe null
        ex3.ruleId shouldBe null
        ex3.ruleName shouldBe "Deleted rule"
        RuleExecutionMapper.decodeActionResults(ex3.actionResults).single().type shouldBe ActionType.READ_ALOUD
    }

    @Test
    fun `extracted values of every type restore`() = runBlocking<Unit> {
        val values = database.backupDao().extractedValuesAfter("", 10).map(ExtractedFieldValueMapper::toDomain).associateBy { it.id }

        values.size shouldBe 6
        values.getValue("v-1").let {
            it.fieldType shouldBe RuleField.FieldType.CURRENCY
            it.valueNumber shouldBe 42.5
            it.unit shouldBe "USD"
            it.valueText shouldBe "\$42.50"
        }
        values.getValue("v-2").let {
            it.fieldType shouldBe RuleField.FieldType.STRING
            it.valueText shouldBe "Cafe"
        }
        values.getValue("v-3").let {
            it.fieldType shouldBe RuleField.FieldType.NUMBER
            it.valueNumber shouldBe 12.5
            it.unit shouldBe "km"
        }
        values.getValue("v-4").let {
            it.fieldType shouldBe RuleField.FieldType.DATE
            it.valueDate shouldBe LocalDate.ofEpochDay(19675L)
        }
        values.getValue("v-5").let {
            it.fieldType shouldBe RuleField.FieldType.BOOLEAN
            it.valueText shouldBe "true"
        }
        values.getValue("v-6").let {
            it.ruleFieldId shouldBe null
            it.ruleExecutionId shouldBe "ex-3"
        }
    }

    @Test
    fun `selected apps, suggestion dismissals and preferences restore`() = runBlocking<Unit> {
        val apps = database.backupDao().selectedApps().associateBy { it.packageName }
        apps.size shouldBe 2
        apps.getValue("com.bank.app").appName shouldBe "Bank"
        apps.getValue("com.bank.app").isEnabled shouldBe true
        apps.getValue("com.chat").isEnabled shouldBe false
        apps.getValue("com.chat").createdAt shouldBe 1_700_000_001_000L

        database.backupDao().suggestionDismissals().map { Triple(it.packageName, it.normalizedTitleKey, it.dismissedAt) }.toSet() shouldBe setOf(
            Triple("com.chat", "hi there", 1_700_004_000_000L),
            Triple("com.bank.app", "card purchase", 1_700_005_000_000L),
        )

        storedPreferences.themePreference shouldBe ThemePreference.DARK
        storedPreferences.retentionPeriod shouldBe RetentionPeriod.DAYS_90
        storedPreferences.appLanguage shouldBe AppLanguage.ES
        storedPreferences.monitoringPaused shouldBe false // device-level flag is never carried over
    }

    private suspend fun decodeRule(id: String) = database.backupDao().let { dao ->
        val actions = dao.ruleActions().filter { it.ruleId == id }
        RuleMapper.toDomain(
            entity = dao.rules().first { it.id == id },
            fieldEntities = dao.ruleFields().filter { f -> actions.any { it.id == f.actionId } },
            conditionEntities = dao.ruleConditions().filter { it.ruleId == id }.sortedBy { it.position },
            actionEntities = actions.sortedBy { it.position },
        )
    }

    private fun resource(path: String): String = checkNotNull(javaClass.classLoader.getResourceAsStream("frozen/backup-v1/$path")) { "missing fixture $path" }
        .use { it.readBytes().toString(Charsets.UTF_8) }

    /** Wraps the frozen plain sections, in archive order, into a freshly encrypted container. */
    private fun frozenArchive(): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(crypto.encryptingStream(out, PASSWORD.toCharArray())).use { zip ->
            listOf(
                "manifest.json",
                "webhooks.json",
                "rules.json",
                "selected_apps.json",
                "settings.json",
                "history/notifications.json",
                "history/executions.json",
                "history/extracted_values.json",
            ).forEach { name ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(resource(name).toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private companion object {
        const val PASSWORD = "frozen-fixture"
    }
}
