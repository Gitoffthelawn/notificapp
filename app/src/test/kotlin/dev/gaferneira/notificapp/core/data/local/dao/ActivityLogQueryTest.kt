package dev.gaferneira.notificapp.core.data.local.dao

import android.content.Context
import androidx.paging.PagingSource
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.gaferneira.notificapp.core.data.local.AppDatabase
import dev.gaferneira.notificapp.core.data.local.entity.NotificationEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleExecutionEntity
import dev.gaferneira.notificapp.core.data.local.mapper.ActivityLogMapper
import dev.gaferneira.notificapp.core.data.local.mapper.RuleExecutionMapper
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionResult
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.ActivityLogFilter
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The activity log query: order, paging and each filter. Rows are written with the real encoder, so a
 * change to the serialized form of `action_results` breaks the result filter here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ActivityLogQueryTest {

    private lateinit var database: AppDatabase

    private val dao get() = database.ruleExecutionDao()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun result(outcome: ActionOutcome?, id: String = "a", reason: String? = null) = ActionResult(id, ActionType.MUTE_NOTIFICATION, outcome, reason)

    private fun execution(
        id: String,
        createdAt: Long,
        ruleId: String? = null,
        packageName: String = "com.bank",
        results: List<ActionResult> = listOf(result(ActionOutcome.SUCCESS)),
    ) = RuleExecutionEntity(
        id = id,
        notificationId = null,
        ruleId = ruleId,
        ruleName = "Snapshot $id",
        actionResults = RuleExecutionMapper.encodeActionResults(results),
        packageName = packageName,
        appName = packageName.substringAfter('.'),
        createdAt = createdAt,
    )

    private suspend fun ids(filter: ActivityLogFilter = ActivityLogFilter()): List<String> = load(filter).data.map { it.executionId }

    private suspend fun load(
        filter: ActivityLogFilter = ActivityLogFilter(),
        loadSize: Int = 50,
        key: Int? = null,
    ): PagingSource.LoadResult.Page<Int, ActivityLogRow> {
        val source = dao.getActivityLogPaged(
            ruleId = filter.ruleId,
            packageNames = filter.packageNames.toList(),
            hasPackageFilter = filter.packageNames.isNotEmpty(),
            includeDryRun = filter.includeDryRun,
            outcomeMarker = filter.outcome?.let(RuleExecutionMapper::outcomeMarker),
        )
        val params: PagingSource.LoadParams<Int> = if (key == null) {
            PagingSource.LoadParams.Refresh(key, loadSize, false)
        } else {
            PagingSource.LoadParams.Append(key, loadSize, false)
        }
        return source.load(params) as PagingSource.LoadResult.Page
    }

    private fun rule(id: String) = RuleEntity(id = id, name = "Rule $id", description = null, category = null)

    @Test
    fun `lists the newest first and pages without gaps or repeats`() = runBlocking<Unit> {
        dao.upsertAll((1..5).map { execution("e$it", createdAt = it.toLong()) })

        val first = load(loadSize = 2)
        val second = load(loadSize = 2, key = first.nextKey)

        first.data.map { it.executionId } shouldBe listOf("e5", "e4")
        second.data.map { it.executionId } shouldBe listOf("e3", "e2")
    }

    @Test
    fun `test-mode runs are listed only when asked for`() = runBlocking<Unit> {
        dao.upsertAll(listOf(execution("live", 1L), execution("dry", 2L).copy(wasDryRun = true)))

        ids() shouldBe listOf("live")
        ids(ActivityLogFilter(includeDryRun = true)) shouldBe listOf("dry", "live")
    }

    @Test
    fun `the rule and app filters narrow the list and combine`() = runBlocking<Unit> {
        database.ruleDao().upsert(rule("r1"))
        database.ruleDao().upsert(rule("r2"))
        dao.upsertAll(
            listOf(
                execution("e1", 1L, ruleId = "r1", packageName = "com.bank"),
                execution("e2", 2L, ruleId = "r2", packageName = "com.bank"),
                execution("e3", 3L, ruleId = "r1", packageName = "com.chat"),
            ),
        )

        ids(ActivityLogFilter(ruleId = "r1")) shouldBe listOf("e3", "e1")
        ids(ActivityLogFilter(packageNames = setOf("com.bank"))) shouldBe listOf("e2", "e1")
        ids(ActivityLogFilter(packageNames = setOf("com.bank", "com.chat"))) shouldBe listOf("e3", "e2", "e1")
        ids(ActivityLogFilter(ruleId = "r1", packageNames = setOf("com.bank"))) shouldBe listOf("e1")
    }

    @Test
    fun `a run matches a result when any of its actions has it`() = runBlocking<Unit> {
        dao.upsertAll(
            listOf(
                execution("worked", 1L),
                execution("mixed", 2L, results = listOf(result(ActionOutcome.SUCCESS), result(ActionOutcome.FAILED, "b"))),
                execution("skipped", 3L, results = listOf(result(ActionOutcome.SKIPPED))),
                execution("notRun", 4L, results = listOf(result(ActionOutcome.SUPPRESSED, reason = "superseded_by_dismiss"))),
                execution("none", 5L, results = emptyList()),
                execution("unrecorded", 6L, results = listOf(result(null))),
            ),
        )

        ids(ActivityLogFilter(outcome = ActionOutcome.SUCCESS)) shouldBe listOf("mixed", "worked")
        ids(ActivityLogFilter(outcome = ActionOutcome.FAILED)) shouldBe listOf("mixed")
        ids(ActivityLogFilter(outcome = ActionOutcome.SKIPPED)) shouldBe listOf("skipped")
        ids(ActivityLogFilter(outcome = ActionOutcome.SUPPRESSED)) shouldBe listOf("notRun")
    }

    @Test
    fun `an action id or reason that quotes the marker does not match`() = runBlocking<Unit> {
        val hostile = "x\",\"outcome\":\"FAILED"
        dao.upsertAll(listOf(execution("e1", 1L, results = listOf(result(ActionOutcome.SUCCESS, id = hostile, reason = hostile)))))

        ids(ActivityLogFilter(outcome = ActionOutcome.FAILED)) shouldBe emptyList()
    }

    @Test
    fun `the marker is what the encoder writes`() {
        ActionOutcome.entries.forEach { outcome ->
            RuleExecutionMapper.encodeActionResults(listOf(result(outcome))) shouldContain RuleExecutionMapper.outcomeMarker(outcome)
        }
    }

    @Test
    fun `deleting the rule or the notification keeps the row with its snapshots`() = runBlocking<Unit> {
        database.ruleDao().upsert(rule("r1"))
        database.notificationDao().upsert(
            NotificationEntity(id = "n1", packageName = "com.bank", appName = "Bank", title = "t", content = "c", rawContent = "t c", timestamp = 1L),
        )
        dao.upsertAll(listOf(execution("e1", 1L, ruleId = "r1").copy(notificationId = "n1")))

        database.openHelper.writableDatabase.execSQL("DELETE FROM rules")
        database.openHelper.writableDatabase.execSQL("DELETE FROM notifications")

        val entry = ActivityLogMapper.toDomain(load().data.single())
        entry.ruleId.shouldBeNull()
        entry.notificationId.shouldBeNull()
        entry.ruleName shouldBe "Snapshot e1"
        entry.appName shouldBe "bank"
    }

    @Test
    fun `lists the apps with executions once each and knows whether there are any`() = runBlocking<Unit> {
        dao.observeHasExecutions().first() shouldBe false

        dao.upsertAll(listOf(execution("e1", 1L), execution("e2", 2L), execution("e3", 3L, packageName = "com.chat").copy(wasDryRun = true)))

        dao.observeHasExecutions().first() shouldBe true
        dao.observeExecutionApps().first() shouldBe listOf(ExecutionAppRow("com.bank", "bank"), ExecutionAppRow("com.chat", "chat"))
    }
}
