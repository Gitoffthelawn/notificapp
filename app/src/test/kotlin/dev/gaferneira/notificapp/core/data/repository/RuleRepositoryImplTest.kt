package dev.gaferneira.notificapp.core.data.repository

import app.cash.turbine.test
import dev.gaferneira.notificapp.core.data.local.dao.RuleDao
import dev.gaferneira.notificapp.core.data.local.dao.SelectedAppDao
import dev.gaferneira.notificapp.core.data.local.entity.RuleActionEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleConditionEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleTargetAppEntity
import dev.gaferneira.notificapp.core.data.local.entity.SelectedAppEntity
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.repository.OutboundReviewRepository
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.sql.SQLException

@OptIn(ExperimentalCoroutinesApi::class)
class RuleRepositoryImplTest {

    private val testDispatcher = StandardTestDispatcher()
    private val ruleDao: RuleDao = mockk()
    private val selectedAppDao: SelectedAppDao = mockk()
    private val outboundReview: OutboundReviewRepository = mockk()
    private val repository = RuleRepositoryImpl(ruleDao, selectedAppDao, testDispatcher, outboundReview)

    private fun ruleEntity(id: String) = RuleEntity(
        id = id,
        name = "Rule $id",
        description = null,
        category = null,
    )

    private fun actionEntity(id: String, ruleId: String, type: String) = RuleActionEntity(
        id = id,
        ruleId = ruleId,
        type = type,
        config = "{}",
    )

    private fun conditionEntity(id: String, ruleId: String) = RuleConditionEntity(
        id = id,
        ruleId = ruleId,
        // Storage payload keys the MatchingCondition/MatchingOperator enum constant names
        // (RuleConditionMapper.toDto uses `.name`), not the wire-format strings.
        payload = """{"type":"content_match","id":"$id","condition":"TEXT_CONTENT","operator":"CONTAINS","value":"purchase"}""",
    )

    @Test
    fun `getAllRules reassembles the full aggregate from every dao source`() = runTest(testDispatcher) {
        val entity = ruleEntity(id = "r1")
        coEvery { ruleDao.getAll() } returns listOf(entity)
        coEvery { ruleDao.getConditionsForRules(listOf("r1")) } returns listOf(conditionEntity("c1", "r1"))
        coEvery { ruleDao.getActionsForRules(listOf("r1")) } returns listOf(actionEntity("a1", "r1", "SAVE_DATA"))
        coEvery { ruleDao.getFieldsForActions(listOf("a1")) } returns emptyList()
        coEvery { ruleDao.getTargetAppsForRules(listOf("r1")) } returns listOf(RuleTargetAppEntity("r1", "com.bank"))
        coEvery { selectedAppDao.getByPackageNames(listOf("com.bank")) } returns
            listOf(SelectedAppEntity(packageName = "com.bank", appName = "Bank"))

        val result = repository.getAllRules()

        result.isSuccess shouldBe true
        val rule = result.getOrThrow().single()
        rule.id shouldBe "r1"
        rule.targetApps!!.map { it.packageName } shouldBe listOf("com.bank")
        rule.actions.single().type shouldBe ActionType.SAVE_DATA
        rule.conditions.single().id shouldBe "c1"
    }

    @Test
    fun `getAllRules maps a dao exception to Result_failure without throwing`() = runTest(testDispatcher) {
        coEvery { ruleDao.getAll() } throws SQLException("db locked")

        val result = repository.getAllRules()

        result.isFailure shouldBe true
    }

    @Test
    fun `target apps that are not monitored stay in the rule`() = runTest(testDispatcher) {
        coEvery { ruleDao.getAll() } returns listOf(ruleEntity(id = "r1"))
        coEvery { ruleDao.getConditionsForRules(listOf("r1")) } returns emptyList()
        coEvery { ruleDao.getActionsForRules(listOf("r1")) } returns emptyList()
        coEvery { ruleDao.getFieldsForActions(emptyList()) } returns emptyList()
        coEvery { ruleDao.getTargetAppsForRules(listOf("r1")) } returns
            listOf(RuleTargetAppEntity("r1", "com.bank"), RuleTargetAppEntity("r1", "com.other"))
        coEvery { selectedAppDao.getByPackageNames(listOf("com.bank", "com.other")) } returns
            listOf(SelectedAppEntity(packageName = "com.bank", appName = "Bank"))

        val rule = repository.getAllRules().getOrThrow().single()

        rule.targetApps!!.map { it.packageName to it.name } shouldBe listOf("com.bank" to "Bank", "com.other" to "com.other")
    }

    @Test
    fun `getRule keeps target apps that are not monitored`() = runTest(testDispatcher) {
        coEvery { ruleDao.getById("r1") } returns ruleEntity(id = "r1")
        coEvery { ruleDao.getConditionsForRule("r1") } returns emptyList()
        coEvery { ruleDao.getActionsForRule("r1") } returns emptyList()
        coEvery { ruleDao.getTargetAppsForRule("r1") } returns listOf("com.other")
        coEvery { selectedAppDao.getByPackageNames(listOf("com.other")) } returns emptyList()

        val rule = repository.getRule("r1").getOrThrow()

        rule!!.targetApps!!.map { it.packageName } shouldBe listOf("com.other")
    }

    @Test
    fun `rule with no target-app rows yields null targetApps`() = runTest(testDispatcher) {
        coEvery { ruleDao.getAll() } returns listOf(ruleEntity(id = "g"))
        coEvery { ruleDao.getConditionsForRules(listOf("g")) } returns emptyList()
        coEvery { ruleDao.getActionsForRules(listOf("g")) } returns emptyList()
        coEvery { ruleDao.getFieldsForActions(emptyList()) } returns emptyList()
        coEvery { ruleDao.getTargetAppsForRules(listOf("g")) } returns emptyList()

        val result = repository.getAllRules()

        result.getOrThrow().single().targetApps shouldBe null
    }

    @Test
    fun `getAllRules with no rules skips every batch dao call`() = runTest(testDispatcher) {
        coEvery { ruleDao.getAll() } returns emptyList()

        val result = repository.getAllRules()

        result.getOrThrow() shouldBe emptyList()
        coVerify(exactly = 0) { ruleDao.getConditionsForRules(any()) }
        coVerify(exactly = 0) { selectedAppDao.getByPackageNames(any()) }
    }

    @Test
    fun `observeAllRules assembles rules from the reactive dao stream`() = runTest(testDispatcher) {
        val entity = ruleEntity(id = "r1")
        coEvery { ruleDao.observeAll() } returns MutableStateFlow(listOf(entity))
        coEvery { ruleDao.getConditionsForRules(listOf("r1")) } returns emptyList()
        coEvery { ruleDao.getActionsForRules(listOf("r1")) } returns emptyList()
        coEvery { ruleDao.getFieldsForActions(emptyList()) } returns emptyList()
        coEvery { ruleDao.getTargetAppsForRules(listOf("r1")) } returns emptyList()

        repository.observeAllRules().test {
            awaitItem().single().id shouldBe "r1"
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeRule assembles the rule and then emits null once the row is gone`() = runTest(testDispatcher) {
        val row = MutableStateFlow<RuleEntity?>(ruleEntity(id = "r1"))
        coEvery { ruleDao.observeById("r1") } returns row
        coEvery { ruleDao.getConditionsForRules(listOf("r1")) } returns emptyList()
        coEvery { ruleDao.getActionsForRules(listOf("r1")) } returns emptyList()
        coEvery { ruleDao.getFieldsForActions(emptyList()) } returns emptyList()
        coEvery { ruleDao.getTargetAppsForRules(listOf("r1")) } returns emptyList()

        repository.observeRule("r1").test {
            awaitItem()?.id shouldBe "r1"

            row.value = null

            awaitItem() shouldBe null
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `getRule returns null when the dao has no matching row`() = runTest(testDispatcher) {
        coEvery { ruleDao.getById("missing") } returns null

        val result = repository.getRule("missing")

        result.getOrThrow() shouldBe null
    }

    @Test
    fun `getRule assembles a single rule from its own dao calls`() = runTest(testDispatcher) {
        val entity = ruleEntity(id = "r1")
        coEvery { ruleDao.getById("r1") } returns entity
        coEvery { ruleDao.getTargetAppsForRule("r1") } returns emptyList()
        coEvery { ruleDao.getActionsForRule("r1") } returns emptyList()
        coEvery { ruleDao.getConditionsForRule("r1") } returns emptyList()

        val result = repository.getRule("r1")

        result.getOrThrow()?.id shouldBe "r1"
    }

    @Test
    fun `saveRule persists the mapped entity and related data`() = runTest(testDispatcher) {
        coEvery { ruleDao.saveRuleWithRelatedData(any(), any(), any(), any(), any()) } returns Unit
        val rule = Rule(id = "r1", name = "Bank payment", description = null)

        val result = repository.saveRule(rule)

        result.isSuccess shouldBe true
        coVerify(exactly = 1) { ruleDao.saveRuleWithRelatedData(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `deleteRule delegates to the combined dao delete`() = runTest(testDispatcher) {
        coEvery { ruleDao.deleteRuleWithRelatedData("r1") } returns Unit
        coEvery { outboundReview.clear("r1") } returns Result.success(Unit)

        val result = repository.deleteRule("r1")

        result.isSuccess shouldBe true
        coVerify(exactly = 1) { ruleDao.deleteRuleWithRelatedData("r1") }
    }

    @Test
    fun `deleteRules deletes all ids in one dao transaction`() = runTest(testDispatcher) {
        coEvery { ruleDao.deleteRulesWithRelatedData(listOf("r1", "r2")) } returns Unit
        coEvery { outboundReview.clearAll(listOf("r1", "r2")) } returns Result.success(Unit)

        val result = repository.deleteRules(listOf("r1", "r2"))

        result.isSuccess shouldBe true
        coVerify(exactly = 1) { ruleDao.deleteRulesWithRelatedData(listOf("r1", "r2")) }
    }

    @Test
    fun `deleteRules maps a dao failure to a Result failure`() = runTest(testDispatcher) {
        coEvery { ruleDao.deleteRulesWithRelatedData(any()) } throws IllegalStateException("boom")

        repository.deleteRules(listOf("r1")).isFailure shouldBe true
    }

    @Test
    fun `setRulesActive delegates to the dao and skips it for no ids`() = runTest(testDispatcher) {
        coEvery { ruleDao.setActiveForRules(any(), any()) } returns Unit

        repository.setRulesActive(listOf("r1", "r2"), false).isSuccess shouldBe true
        repository.setRulesActive(emptyList(), true).isSuccess shouldBe true

        coVerify(exactly = 1) { ruleDao.setActiveForRules(listOf("r1", "r2"), false) }
        coVerify(exactly = 0) { ruleDao.setActiveForRules(emptyList(), any()) }
    }

    @Test
    fun `toggleRuleActive delegates to the dao`() = runTest(testDispatcher) {
        coEvery { ruleDao.toggleActive("r1") } returns Unit

        val result = repository.toggleRuleActive("r1")

        result.isSuccess shouldBe true
    }

    @Test
    fun `getRuleCount and getActiveRuleCount return the dao counts`() = runTest(testDispatcher) {
        coEvery { ruleDao.getCount() } returns 5
        coEvery { ruleDao.getActiveCount() } returns 3

        repository.getRuleCount().getOrThrow() shouldBe 5
        repository.getActiveRuleCount().getOrThrow() shouldBe 3
    }

    @Test
    fun `isImageUriReferencedByOtherAlarmAction is true when a candidate action's config resolves the uri`() = runTest(testDispatcher) {
        val candidate = actionEntity("a1", "r1", "CREATE_ALARM").copy(
            config = """{"alarm_background_image_uri":"content://media/bg.jpg"}""",
        )
        coEvery {
            ruleDao.getActionsByTypeReferencingUri("CREATE_ALARM", "content://media/bg.jpg", "excluded")
        } returns listOf(candidate)

        val result = repository.isImageUriReferencedByOtherAlarmAction("content://media/bg.jpg", "excluded")

        result.getOrThrow() shouldBe true
    }

    @Test
    fun `isImageUriReferencedByOtherAlarmAction is false when there are no candidates`() = runTest(testDispatcher) {
        coEvery {
            ruleDao.getActionsByTypeReferencingUri("CREATE_ALARM", "content://media/bg.jpg", "excluded")
        } returns emptyList()

        val result = repository.isImageUriReferencedByOtherAlarmAction("content://media/bg.jpg", "excluded")

        result.getOrThrow() shouldBe false
    }

    @Test
    fun `getRules batches the aggregate load and skips ids that no longer exist`() = runTest(testDispatcher) {
        // Given: two requested ids, only one still has a row
        coEvery { ruleDao.getByIds(listOf("r1", "gone")) } returns listOf(ruleEntity("r1"))
        coEvery { ruleDao.getConditionsForRules(listOf("r1")) } returns emptyList()
        coEvery { ruleDao.getActionsForRules(listOf("r1")) } returns listOf(actionEntity("a1", "r1", "SAVE_DATA"))
        coEvery { ruleDao.getFieldsForActions(listOf("a1")) } returns emptyList()
        coEvery { ruleDao.getTargetAppsForRules(listOf("r1")) } returns emptyList()

        // When
        val result = repository.getRules(listOf("r1", "gone", "r1"))

        // Then: one batched query set, the missing id is simply absent
        result.getOrThrow().map { it.id } shouldBe listOf("r1")
        coVerify(exactly = 1) { ruleDao.getByIds(any()) }
        coVerify(exactly = 0) { ruleDao.getById(any()) }
    }

    @Test
    fun `getRules with no ids never queries`() = runTest(testDispatcher) {
        repository.getRules(emptyList()).getOrThrow() shouldBe emptyList()
        coVerify(exactly = 0) { ruleDao.getByIds(any()) }
    }
}
