package dev.gaferneira.notificapp.core.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.gaferneira.notificapp.core.data.local.AppDatabase
import dev.gaferneira.notificapp.core.data.local.entity.NotificationEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleExecutionEntity
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Which keys in the shade hold something a rule matched: what a keep-latest action may dismiss. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeepLatestQueryTest {

    private lateinit var database: AppDatabase

    @Before
    fun setUp() = runBlocking {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        listOf("rule", "other").forEach { database.ruleDao().upsert(RuleEntity(id = it, name = it, description = null, category = null)) }
    }

    @After
    fun tearDown() = database.close()

    private suspend fun stored(id: String, key: String, timestamp: Long = 0, packageName: String = "com.chat") {
        database.notificationDao().upsert(
            NotificationEntity(id = id, packageName = packageName, appName = "Chat", title = null, content = null, rawContent = "", timestamp = timestamp, sbnKey = key),
        )
    }

    private suspend fun matched(notificationId: String, ruleId: String = "rule", dryRun: Boolean = false) {
        database.ruleExecutionDao().upsert(
            RuleExecutionEntity(id = "$ruleId-$notificationId", notificationId = notificationId, ruleId = ruleId, ruleName = ruleId, wasDryRun = dryRun),
        )
    }

    private suspend fun query(vararg keys: String) = database.ruleExecutionDao().getSbnKeysMatchedByRule("rule", "com.chat", keys.toList())

    @Test
    fun returnsOnlyTheAskedKeysThisRuleMatched(): Unit = runBlocking {
        stored("a", "ka")
        stored("b", "kb")
        stored("c", "kc")
        stored("d", "kd")
        matched("a")
        matched("b", ruleId = "other")
        matched("d")

        query("ka", "kb", "kc") shouldContainExactlyInAnyOrder listOf("ka")
    }

    @Test
    fun ignoresDryRunMatchesAndOtherApps(): Unit = runBlocking {
        stored("a", "ka")
        stored("b", "kb", packageName = "com.other")
        matched("a", dryRun = true)
        matched("b")

        query("ka", "kb").shouldBeEmpty()
    }

    @Test
    fun judgesAReusedKeyByItsLatestNotification(): Unit = runBlocking {
        stored("old", "ka", timestamp = 1)
        stored("new", "ka", timestamp = 2)
        matched("old")

        query("ka").shouldBeEmpty()

        matched("new")
        query("ka") shouldContainExactlyInAnyOrder listOf("ka")
    }
}
