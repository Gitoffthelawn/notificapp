package dev.gaferneira.notificapp.core.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.gaferneira.notificapp.core.backup.BackupCrypto
import dev.gaferneira.notificapp.core.backup.BackupFailure
import dev.gaferneira.notificapp.core.data.backup.BackupArchive
import dev.gaferneira.notificapp.core.data.local.AppDatabase
import dev.gaferneira.notificapp.core.data.local.entity.ExtractedFieldValueEntity
import dev.gaferneira.notificapp.core.data.local.entity.NotificationEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleActionEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleConditionEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleExecutionEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleFieldEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleTargetAppEntity
import dev.gaferneira.notificapp.core.data.local.entity.SelectedAppEntity
import dev.gaferneira.notificapp.core.data.local.entity.WebhookEntity
import dev.gaferneira.notificapp.core.data.local.mapper.RuleActionMapper
import dev.gaferneira.notificapp.core.data.preferences.UserPreferencesLocalDataSource
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.BackupEnvelope
import dev.gaferneira.notificapp.domain.model.BackupManifest
import dev.gaferneira.notificapp.domain.model.BackupProtection
import dev.gaferneira.notificapp.domain.model.BackupSection
import dev.gaferneira.notificapp.domain.model.BroadcastPreset
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_TEXT_KEY
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.QuickActionKind
import dev.gaferneira.notificapp.domain.model.QuickActionsBodyTap
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.defaults
import dev.gaferneira.notificapp.domain.model.preferences.ThemePreference
import dev.gaferneira.notificapp.domain.model.preferences.UserPreferences
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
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
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Backup and restore against an in-memory Room database (Robolectric, no SQLCipher) with a mocked
 * preferences source. Uses a low PBKDF2 iteration count to stay fast.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupRepositoryImplTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: BackupRepositoryImpl
    private val crypto = BackupCrypto(iterations = 1_000)
    private val preferences: UserPreferencesLocalDataSource = mockk()
    private var storedPreferences = UserPreferences(themePreference = ThemePreference.DARK, monitoringPaused = true)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        coEvery { preferences.getUserPreferences() } answers { Result.success(storedPreferences) }
        coEvery { preferences.updateUserPreferences(any()) } answers {
            storedPreferences = firstArg<(UserPreferences) -> UserPreferences>()(storedPreferences)
            Result.success(Unit)
        }
        repository = BackupRepositoryImpl(database, database.backupDao(), preferences, crypto, "1.2.3", Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `backup without history restores configuration with ids, state and webhook secrets`() = runBlocking<Unit> {
        // Given: a populated app and a config-only backup of it
        seed()
        val file = backup(includeHistory = false)
        wipeAndSeedSomethingElse()

        // When
        val result = repository.restoreBackup(ByteArrayInputStream(file), PASSWORD, restoreHistory = true)

        // Then: configuration is back exactly, history is empty (replace all)
        result.isSuccess shouldBe true
        val dao = database.backupDao()
        dao.rules() shouldBe listOf(RULE)
        dao.ruleActions() shouldBe listOf(ACTION)
        dao.ruleFields() shouldBe listOf(FIELD)
        dao.ruleConditions() shouldBe listOf(CONDITION)
        dao.ruleTargetApps() shouldBe listOf(TARGET_APP)
        dao.webhooks() shouldBe listOf(WEBHOOK)
        dao.webhooks().single().authValue shouldBe "super-secret"
        dao.selectedApps() shouldBe listOf(APP)
        dao.notificationCount() shouldBe 0
        dao.executionCount() shouldBe 0
        dao.extractedValueCount() shouldBe 0
    }

    @Test
    fun `backup restores Quick actions config`() = runBlocking<Unit> {
        seed()
        val action = RuleAction.createQuickActions(
            id = "qa",
            buttons = listOf(QuickActionButton(QuickActionKind.COPY, "Copy title", mapOf(QUICK_ACTION_TEXT_KEY to "{{title}}"))),
            bodyTap = QuickActionsBodyTap.DETAILS,
            textTemplate = "{{app_name}}",
            isEnabled = false,
        )
        val dao = database.backupDao()
        dao.insertRuleActions(listOf(RuleActionMapper.toEntity(action, RULE.id, position = 1)))
        val file = backup(includeHistory = false)
        wipeAndSeedSomethingElse()

        repository.restoreBackup(ByteArrayInputStream(file), PASSWORD, restoreHistory = false).getOrThrow()

        RuleActionMapper.toDomainList(dao.ruleActions()).single { it.id == action.id } shouldBe action
    }

    @Test
    fun `backup restores broadcast target package and ordered extras`() = runBlocking<Unit> {
        seed()
        val action = RuleAction.createSendBroadcast("broadcast", BroadcastPreset.NTFY.defaults(), isEnabled = false)
        val dao = database.backupDao()
        dao.insertRuleActions(listOf(RuleActionMapper.toEntity(action, RULE.id, position = 1)))
        val file = backup(includeHistory = false)
        wipeAndSeedSomethingElse()

        repository.restoreBackup(ByteArrayInputStream(file), PASSWORD, restoreHistory = false).getOrThrow()

        RuleActionMapper.toDomainList(dao.ruleActions()).single { it.id == action.id } shouldBe action
    }

    @Test
    fun `backup restores open notification lock behavior and enabled state`() = runBlocking<Unit> {
        seed()
        val action = RuleAction.createOpenNotification("open", LockedBehavior.SKIP, isEnabled = false)
        val dao = database.backupDao()
        dao.insertRuleActions(listOf(RuleActionMapper.toEntity(action, RULE.id, position = 1)))
        val file = backup(includeHistory = false)
        wipeAndSeedSomethingElse()

        repository.restoreBackup(ByteArrayInputStream(file), PASSWORD, restoreHistory = false).getOrThrow()

        RuleActionMapper.toDomainList(dao.ruleActions()).single { it.id == action.id } shouldBe action
    }

    @Test
    fun `backup restores the app an Open an app action opens`() = runBlocking<Unit> {
        seed()
        val action = RuleAction.createOpenApp("open-app", AppInfo("com.example.auth", "Authenticator"), LockedBehavior.SKIP)
        val dao = database.backupDao()
        dao.insertRuleActions(listOf(RuleActionMapper.toEntity(action, RULE.id, position = 1)))
        val file = backup(includeHistory = false)
        wipeAndSeedSomethingElse()

        repository.restoreBackup(ByteArrayInputStream(file), PASSWORD, restoreHistory = false).getOrThrow()

        RuleActionMapper.toDomainList(dao.ruleActions()).single { it.id == action.id } shouldBe action
    }

    @Test
    fun `backup with history restores history and keeps its links`() = runBlocking<Unit> {
        seed()
        val file = backup(includeHistory = true)
        wipeAndSeedSomethingElse()

        val result = repository.restoreBackup(ByteArrayInputStream(file), PASSWORD, restoreHistory = true)

        result.isSuccess shouldBe true
        val dao = database.backupDao()
        dao.notificationsAfter("", 10) shouldBe listOf(NOTIFICATION)
        dao.executionsAfter("", 10) shouldBe listOf(EXECUTION)
        dao.extractedValuesAfter("", 10) shouldBe listOf(VALUE)
    }

    @Test
    fun `history in the backup is skipped when the user opts out on restore`() = runBlocking<Unit> {
        seed()
        val file = backup(includeHistory = true)

        val result = repository.restoreBackup(ByteArrayInputStream(file), PASSWORD, restoreHistory = false)

        result.isSuccess shouldBe true
        database.backupDao().ruleCount() shouldBe 1
        database.backupDao().notificationCount() shouldBe 0
        database.backupDao().executionCount() shouldBe 0
    }

    @Test
    fun `history spanning several chunks round trips completely`() = runBlocking<Unit> {
        seed()
        val extra = (1..1_200).map { NOTIFICATION.copy(id = "n-%05d".format(it)) }
        database.backupDao().insertNotifications(extra)
        val file = backup(includeHistory = true)
        database.backupDao().deleteExtractedValues()
        database.backupDao().deleteExecutions()
        database.backupDao().deleteNotifications()

        repository.restoreBackup(ByteArrayInputStream(file), PASSWORD, restoreHistory = true).isSuccess shouldBe true

        database.backupDao().notificationCount() shouldBe 1_201
    }

    @Test
    fun `preferences are restored but the device-level paused flag is kept`() = runBlocking<Unit> {
        seed()
        val file = backup(includeHistory = false)
        storedPreferences = UserPreferences(themePreference = ThemePreference.LIGHT, monitoringPaused = false)

        repository.restoreBackup(ByteArrayInputStream(file), PASSWORD, restoreHistory = false).isSuccess shouldBe true

        storedPreferences.themePreference shouldBe ThemePreference.DARK // from the backup
        storedPreferences.monitoringPaused shouldBe false // kept from this device
    }

    @Test
    fun `the backup file does not contain webhook secrets in the clear`() = runBlocking<Unit> {
        seed()

        val file = backup(includeHistory = true)

        String(file, Charsets.ISO_8859_1).contains("super-secret") shouldBe false
    }

    @Test
    fun `inspect returns the manifest without touching the database`() = runBlocking<Unit> {
        seed()
        val file = backup(includeHistory = true)
        database.backupDao().deleteExtractedValues()

        val manifest = repository.inspectBackup(ByteArrayInputStream(file), PASSWORD).getOrThrow()

        manifest.includesHistory shouldBe true
        manifest.appVersion shouldBe "1.2.3"
        manifest.dbSchemaVersion shouldBe AppDatabase.CURRENT_VERSION
        manifest.count(BackupSection.RULES) shouldBe 1
        manifest.count(BackupSection.WEBHOOKS) shouldBe 1
        manifest.count(BackupSection.NOTIFICATIONS) shouldBe 1
        database.backupDao().extractedValueCount() shouldBe 0
    }

    @Test
    fun `wrong password fails inspect and restore and leaves data untouched`() = runBlocking<Unit> {
        seed()
        val file = backup(includeHistory = false)

        val inspect = repository.inspectBackup(ByteArrayInputStream(file), "nope-nope")
        val restore = repository.restoreBackup(ByteArrayInputStream(file), "nope-nope", restoreHistory = false)

        inspect.exceptionOrNull().shouldBeInstanceOf<BackupFailure.WrongPasswordOrCorrupt>()
        restore.exceptionOrNull().shouldBeInstanceOf<BackupFailure.WrongPasswordOrCorrupt>()
        database.backupDao().ruleCount() shouldBe 1
    }

    @Test
    fun `a tampered byte fails restore and leaves data untouched`() = runBlocking<Unit> {
        seed()
        val file = backup(includeHistory = true)
        file[file.size / 2] = (file[file.size / 2].toInt() xor 1).toByte()

        val result = repository.restoreBackup(ByteArrayInputStream(file), PASSWORD, restoreHistory = true)

        result.exceptionOrNull().shouldBeInstanceOf<BackupFailure>()
        database.backupDao().rules() shouldBe listOf(RULE)
        database.backupDao().notificationCount() shouldBe 1
    }

    @Test
    fun `a truncated file fails restore and leaves data untouched`() = runBlocking<Unit> {
        seed()
        val file = backup(includeHistory = true)

        val result = repository.restoreBackup(ByteArrayInputStream(file.copyOf(file.size - 20)), PASSWORD, restoreHistory = true)

        result.exceptionOrNull().shouldBeInstanceOf<BackupFailure>()
        database.backupDao().rules() shouldBe listOf(RULE)
    }

    @Test
    fun `a file that is not a backup is rejected`() = runBlocking<Unit> {
        val result = repository.inspectBackup(ByteArrayInputStream("{\"a\":1}".toByteArray()), PASSWORD)

        result.exceptionOrNull().shouldBeInstanceOf<BackupFailure.NotABackup>()
    }

    @Test
    fun `a backup from a newer database schema is rejected without changes`() = runBlocking<Unit> {
        seed()
        val file = archive(manifest(dbSchemaVersion = AppDatabase.CURRENT_VERSION + 1))

        val result = repository.restoreBackup(ByteArrayInputStream(file), PASSWORD, restoreHistory = false)

        result.exceptionOrNull().shouldBeInstanceOf<BackupFailure.UnsupportedSchemaVersion>()
        database.backupDao().rules() shouldBe listOf(RULE)
    }

    @Test
    fun `a backup with a newer archive format version is rejected`() = runBlocking<Unit> {
        val file = archive(manifest(formatVersion = BackupManifest.CURRENT_FORMAT_VERSION + 1))

        val result = repository.inspectBackup(ByteArrayInputStream(file), PASSWORD)

        result.exceptionOrNull().shouldBeInstanceOf<BackupFailure.UnsupportedFormatVersion>()
    }

    @Test
    fun `restore is atomic, a malformed entry after the wipe rolls everything back`() = runBlocking<Unit> {
        // Given: an authentic archive whose rules entry is not valid JSON, so it fails after the wipe started
        seed()
        val file = archive(manifest(), extraEntries = listOf(BackupArchive.WEBHOOKS to "[]", BackupArchive.RULES to "{not json"))

        // When
        val result = repository.restoreBackup(ByteArrayInputStream(file), PASSWORD, restoreHistory = true)

        // Then: typed failure and the previous data is fully intact, history included
        result.exceptionOrNull().shouldBeInstanceOf<BackupFailure.Corrupt>()
        val dao = database.backupDao()
        dao.rules() shouldBe listOf(RULE)
        dao.webhooks() shouldBe listOf(WEBHOOK)
        dao.notificationsAfter("", 10) shouldBe listOf(NOTIFICATION)
        dao.executionsAfter("", 10) shouldBe listOf(EXECUTION)
    }

    @Test
    fun `restore is atomic, a constraint violation rolls everything back`() = runBlocking<Unit> {
        seed()
        val orphanAction = BackupArchive.json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(RuleActionEntity.serializer()),
            listOf(ACTION),
        )
        // rules.json with an action whose rule is missing -> foreign key violation at insert time
        val rules = """{"rules":[],"targetApps":[],"conditions":[],"actions":$orphanAction,"fields":[]}"""
        val file = archive(manifest(), extraEntries = listOf(BackupArchive.WEBHOOKS to "[]", BackupArchive.RULES to rules))

        val result = repository.restoreBackup(ByteArrayInputStream(file), PASSWORD, restoreHistory = false)

        result.isFailure shouldBe true
        database.backupDao().rules() shouldBe listOf(RULE)
        database.backupDao().ruleActions() shouldBe listOf(ACTION)
    }

    @Test
    fun `history estimate counts rows`() = runBlocking<Unit> {
        seed()

        val estimate = repository.estimateHistory().getOrThrow()

        estimate.notifications shouldBe 1
        estimate.executions shouldBe 1
        estimate.extractedValues shouldBe 1
        (estimate.approximateBytes > 0) shouldBe true
    }

    @Test
    fun `unencrypted backup restores without a password and its header says so`() = runBlocking<Unit> {
        seed()
        val out = ByteArrayOutputStream()
        repository.createBackup(out, BackupProtection.None, includeHistory = true).getOrThrow()
        val file = out.toByteArray()
        repository.readEnvelope(ByteArrayInputStream(file)).getOrThrow() shouldBe BackupEnvelope(isEncrypted = false)
        val dao = database.backupDao()
        dao.deleteWebhooks()

        val result = repository.restoreBackup(ByteArrayInputStream(file), password = null, restoreHistory = true)

        result.isSuccess shouldBe true
        dao.rules().map { it.id } shouldBe listOf(RULE.id)
        dao.webhooks().single().authValue shouldBe "super-secret"
    }

    @Test
    fun `unencrypted backup is a readable zip without any key`() = runBlocking<Unit> {
        seed()
        val out = ByteArrayOutputStream()
        repository.createBackup(out, BackupProtection.None, includeHistory = false).getOrThrow()
        val file = out.toByteArray()

        val zip = java.util.zip.ZipInputStream(ByteArrayInputStream(file, 20, file.size - 20))

        zip.nextEntry.name shouldBe BackupArchive.MANIFEST
    }

    @Test
    fun `encrypted backup with a hint exposes the hint before the password and restores with it`() = runBlocking<Unit> {
        seed()
        val out = ByteArrayOutputStream()
        repository.createBackup(out, BackupProtection.Password(PASSWORD, "  the usual one "), includeHistory = false).getOrThrow()
        val file = out.toByteArray()

        repository.readEnvelope(ByteArrayInputStream(file)).getOrThrow() shouldBe BackupEnvelope(isEncrypted = true, passwordHint = "the usual one")
        repository.inspectBackup(ByteArrayInputStream(file), PASSWORD).isSuccess shouldBe true
        repository.restoreBackup(ByteArrayInputStream(file), PASSWORD, restoreHistory = false).isSuccess shouldBe true
        repository.inspectBackup(ByteArrayInputStream(file), "wrong-password").exceptionOrNull().shouldBeInstanceOf<BackupFailure.WrongPasswordOrCorrupt>()
    }

    @Test
    fun `encrypted backup without a hint has no hint in its envelope`() = runBlocking<Unit> {
        seed()

        repository.readEnvelope(ByteArrayInputStream(backup(includeHistory = false))).getOrThrow() shouldBe BackupEnvelope(isEncrypted = true, passwordHint = null)
    }

    @Test
    fun `a hint containing the password is rejected before anything is written`() = runBlocking<Unit> {
        val out = ByteArrayOutputStream()

        val result = repository.createBackup(out, BackupProtection.Password(PASSWORD, "it is Correct Horse!"), includeHistory = false)

        result.exceptionOrNull().shouldBeInstanceOf<BackupFailure.InvalidHint>()
        out.size() shouldBe 0
    }

    @Test
    fun `an encrypted backup cannot be opened without a password`() = runBlocking<Unit> {
        seed()

        val result = repository.inspectBackup(ByteArrayInputStream(backup(includeHistory = false)), password = null)

        result.exceptionOrNull().shouldBeInstanceOf<BackupFailure.WrongPasswordOrCorrupt>()
    }

    @Test
    fun `a damaged unencrypted archive fails as corrupt, not as a wrong password`() = runBlocking<Unit> {
        val out = ByteArrayOutputStream()
        crypto.plainStream(out).apply { write("not a zip".toByteArray()) }.close()

        val result = repository.inspectBackup(ByteArrayInputStream(out.toByteArray()), password = null)

        result.exceptionOrNull().shouldBeInstanceOf<BackupFailure.Corrupt>()
    }

    // --- helpers ---

    private suspend fun backup(includeHistory: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        repository.createBackup(out, BackupProtection.Password(PASSWORD), includeHistory).getOrThrow()
        return out.toByteArray()
    }

    private suspend fun seed() {
        val dao = database.backupDao()
        dao.insertWebhooks(listOf(WEBHOOK))
        dao.insertRules(listOf(RULE))
        dao.insertRuleTargetApps(listOf(TARGET_APP))
        dao.insertRuleConditions(listOf(CONDITION))
        dao.insertRuleActions(listOf(ACTION))
        dao.insertRuleFields(listOf(FIELD))
        dao.insertSelectedApps(listOf(APP))
        dao.insertNotifications(listOf(NOTIFICATION))
        dao.insertExecutions(listOf(EXECUTION))
        dao.insertExtractedValues(listOf(VALUE))
    }

    private suspend fun wipeAndSeedSomethingElse() {
        val dao = database.backupDao()
        dao.deleteExtractedValues()
        dao.deleteExecutions()
        dao.deleteNotifications()
        dao.deleteRuleFields()
        dao.deleteRuleActions()
        dao.deleteRuleConditions()
        dao.deleteRuleTargetApps()
        dao.deleteRules()
        dao.deleteWebhooks()
        dao.deleteSelectedApps()
        dao.insertRules(listOf(RULE.copy(id = "other-rule", name = "Other")))
        dao.insertSelectedApps(listOf(APP.copy(packageName = "com.other")))
    }

    private fun manifest(formatVersion: Int = BackupManifest.CURRENT_FORMAT_VERSION, dbSchemaVersion: Int = AppDatabase.CURRENT_VERSION) = BackupManifest(
        formatVersion = formatVersion,
        appVersion = "9.9.9",
        dbSchemaVersion = dbSchemaVersion,
        createdAt = 1L,
        includesHistory = false,
        counts = emptyMap(),
    )

    /** Builds an authentic (correctly encrypted) archive with arbitrary entries, to exercise failure paths. */
    private fun archive(manifest: BackupManifest, extraEntries: List<Pair<String, String>> = emptyList()): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(crypto.encryptingStream(out, PASSWORD.toCharArray())).use { zip ->
            zip.putNextEntry(ZipEntry(BackupArchive.MANIFEST))
            zip.write(BackupArchive.json.encodeToString(BackupManifest.serializer(), manifest).toByteArray())
            zip.closeEntry()
            extraEntries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private companion object {
        const val PASSWORD = "correct horse"

        val WEBHOOK = WebhookEntity(
            id = "wh-1", name = "Hook", url = "https://example.com/h", headers = mapOf("X-Key" to "header-secret"),
            authType = "BEARER", authHeaderName = null, authValue = "super-secret", method = "POST",
            queryParams = mapOf("a" to "b"), createdAt = 10L, lastDeliveryStatus = "NONE", lastDeliveryAt = null,
        )
        val RULE = RuleEntity(id = "rule-1", name = "Bank", description = "d", category = "c", isActive = false, isDryRun = true, createdAt = 1L, updatedAt = 2L)
        val TARGET_APP = RuleTargetAppEntity(ruleId = "rule-1", packageName = "com.bank")
        val CONDITION = RuleConditionEntity(id = "cond-1", ruleId = "rule-1", payload = "{\"type\":\"content\"}")
        val ACTION = RuleActionEntity(id = "act-1", ruleId = "rule-1", type = "SEND_WEBHOOK", isEnabled = true, config = "{\"webhook_id\":\"wh-1\"}")
        val FIELD = RuleFieldEntity(id = "field-1", actionId = "act-1", name = "Amount", fieldType = "CURRENCY", methodConfig = "{}", isRequired = true, defaultUnit = "USD")
        val APP = SelectedAppEntity(packageName = "com.bank", appName = "Bank", isEnabled = true, createdAt = 5L)
        val NOTIFICATION = NotificationEntity(id = "n-1", packageName = "com.bank", appName = "Bank", title = "t", content = "c", rawContent = "raw", timestamp = 100L, isProcessed = true, appliedRulesCount = 1, sbnKey = "k", contentHash = "h")
        val EXECUTION = RuleExecutionEntity(id = "ex-1", notificationId = "n-1", ruleId = "rule-1", ruleName = "Bank", actionResults = """[{"actionId":"act-1","type":"SAVE_DATA","outcome":"SUCCESS","reason":"x"}]""", wasDryRun = true, createdAt = 101L)
        val VALUE = ExtractedFieldValueEntity(id = "v-1", ruleExecutionId = "ex-1", ruleFieldId = "field-1", fieldName = "Amount", fieldType = "CURRENCY", valueText = null, valueNumber = 12.5, valueEpochDay = null, valueUnit = "USD")
    }
}
