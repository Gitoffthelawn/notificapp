package dev.gaferneira.notificapp.features.ruletemplates.viewmodel

import app.cash.turbine.test
import dev.gaferneira.notificapp.core.extraction.RuleEngine
import dev.gaferneira.notificapp.core.rulesharing.RuleTemplates
import dev.gaferneira.notificapp.core.rulesharing.TemplateGoal
import dev.gaferneira.notificapp.core.ui.StringResolver
import dev.gaferneira.notificapp.domain.repository.RuleTemplateRepository
import dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplatesEffect
import dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplatesEvent
import dev.gaferneira.notificapp.features.ruletemplates.domain.RankRuleTemplatesUseCase
import dev.gaferneira.notificapp.features.ruletemplates.domain.TemplateRanker
import dev.gaferneira.notificapp.testutil.createTestNotification
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.fakes.FakeNotificationRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeRuleRepository
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RuleTemplatesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var viewModel: RuleTemplatesViewModel
    private val notificationRepository = FakeNotificationRepository()
    private val ruleRepository = FakeRuleRepository()
    private val strings = StringResolver { "" }
    private val templateRepository = mockk<RuleTemplateRepository> {
        coEvery { getTemplateText(any()) } answers { Result.success(readAsset(firstArg())) }
    }

    private fun readAsset(name: String): String = checkNotNull(javaClass.classLoader?.getResourceAsStream("rules/$name")).bufferedReader().use { it.readText() }

    private val bankPayment = RuleTemplates.find("bank-payment-tracker.json")!!

    private fun bankPaymentNotification() = createTestNotification(
        title = "Card purchase",
        content = "Purchase of \$12.99 at Corner Market",
        timestamp = System.currentTimeMillis() - 1000,
    )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        viewModel = createViewModel()
    }

    private fun createViewModel(resolver: StringResolver = strings): RuleTemplatesViewModel {
        val useCase = RankRuleTemplatesUseCase(templateRepository, notificationRepository, ruleRepository, TemplateRanker(RuleEngine()), testDispatcher)
        return RuleTemplatesViewModel(useCase, resolver)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state lists every template with every topic and no filter`() {
        val state = viewModel.uiState.value

        state.query shouldBe ""
        state.selectedGoal shouldBe null
        state.selectedTopic shouldBe null
        state.templates.map { it.info }.shouldContainExactly(RuleTemplates.all)
        state.topics.shouldContainExactly(RuleTemplates.all.map { it.category }.distinct())
    }

    @Test
    fun `topics are sorted by their label in the app language`() {
        // Given: labels whose alphabetical order differs from the catalog order, one of them accented
        val labels = mapOf("Finance" to "Zeta", "Reminders" to "Árbol", "Deliveries" to "beta")
        val resolver = StringResolver { id ->
            val topic = RuleTemplates.all.firstOrNull { it.categoryRes == id }?.category
            topic?.let { labels[it] ?: "M $it" }.orEmpty()
        }

        // When
        val topics = createViewModel(resolver).uiState.value.topics

        // Then
        topics.take(2).shouldContainExactly("Reminders", "Deliveries")
        topics.last() shouldBe "Finance"
    }

    @Test
    fun `selecting a goal narrows the templates and topics`() {
        // When
        viewModel.onEvent(RuleTemplatesEvent.OnGoalSelected(TemplateGoal.TRACK))

        // Then
        val expected = RuleTemplates.all.filter { it.goal == TemplateGoal.TRACK }
        val state = viewModel.uiState.value
        state.selectedGoal shouldBe TemplateGoal.TRACK
        state.templates.map { it.info }.shouldContainExactly(expected)
        state.topics.shouldContainExactly(expected.map { it.category }.distinct())
    }

    @Test
    fun `selecting All goals restores the full list`() {
        viewModel.onEvent(RuleTemplatesEvent.OnGoalSelected(TemplateGoal.TRACK))

        viewModel.onEvent(RuleTemplatesEvent.OnGoalSelected(null))

        viewModel.uiState.value.templates.map { it.info }.shouldContainExactly(RuleTemplates.all)
    }

    @Test
    fun `selecting a topic filters to it and selecting it again clears it`() {
        // When
        viewModel.onEvent(RuleTemplatesEvent.OnTopicSelected("Finance"))

        // Then
        viewModel.uiState.value.selectedTopic shouldBe "Finance"
        viewModel.uiState.value.templates.map { it.info }
            .shouldContainExactly(RuleTemplates.all.filter { it.category == "Finance" })

        // When
        viewModel.onEvent(RuleTemplatesEvent.OnTopicSelected("Finance"))

        // Then
        viewModel.uiState.value.selectedTopic shouldBe null
        viewModel.uiState.value.templates.map { it.info }.shouldContainExactly(RuleTemplates.all)
    }

    @Test
    fun `changing goal keeps a topic that still exists and clears one that does not`() {
        viewModel.onEvent(RuleTemplatesEvent.OnTopicSelected("Finance"))

        viewModel.onEvent(RuleTemplatesEvent.OnGoalSelected(TemplateGoal.TRACK))
        viewModel.uiState.value.selectedTopic shouldBe "Finance"

        viewModel.onEvent(RuleTemplatesEvent.OnGoalSelected(TemplateGoal.QUIET))
        viewModel.uiState.value.selectedTopic shouldBe null
        viewModel.uiState.value.templates.map { it.info }
            .shouldContainExactly(RuleTemplates.all.filter { it.goal == TemplateGoal.QUIET })
    }

    @Test
    fun `clearing filters resets query, goal and topic`() {
        viewModel.onEvent(RuleTemplatesEvent.OnGoalSelected(TemplateGoal.TRACK))
        viewModel.onEvent(RuleTemplatesEvent.OnTopicSelected("Finance"))
        viewModel.onEvent(RuleTemplatesEvent.OnQueryChanged("zzz"))
        viewModel.uiState.value.templates.shouldBeEmpty()

        viewModel.onEvent(RuleTemplatesEvent.OnClearFilters)

        val state = viewModel.uiState.value
        state.query shouldBe ""
        state.selectedGoal shouldBe null
        state.selectedTopic shouldBe null
        state.templates.map { it.info }.shouldContainExactly(RuleTemplates.all)
    }

    @Test
    fun `the query survives a late ranking result`() = runTest(testDispatcher) {
        // Given: a search typed before ranking arrives
        notificationRepository.setNotifications(listOf(bankPaymentNotification()))
        val resolver = StringResolver { id -> if (id == bankPayment.keywordsRes) "money" else "" }
        viewModel = createViewModel(resolver)
        viewModel.onEvent(RuleTemplatesEvent.OnQueryChanged("money"))

        // When
        testDispatcher.scheduler.advanceUntilIdle()

        // Then
        val state = viewModel.uiState.value
        state.query shouldBe "money"
        state.templates.map { it.info }.shouldContainExactly(bankPayment)
        (state.templates.single().matchCount ?: 0) shouldBeGreaterThan 0
    }

    @Test
    fun `clicking a template opens the editor with its asset file name`() = runTest(testDispatcher) {
        val template = RuleTemplates.all.first()

        viewModel.effect.test {
            // When: clicking a template
            viewModel.onEvent(RuleTemplatesEvent.OnTemplateClick(template))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the editor opens pre-populated from that template
            awaitItem() shouldBe RuleTemplatesEffect.OpenRuleEditor(template.assetFileName)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `start from scratch opens the editor without a template`() = runTest(testDispatcher) {
        viewModel.effect.test {
            // When: choosing to start from scratch
            viewModel.onEvent(RuleTemplatesEvent.OnStartFromScratch)
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the editor opens blank
            awaitItem() shouldBe RuleTemplatesEffect.OpenRuleEditor(null)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `ranking re-orders templates by recent matches once it arrives`() = runTest(testDispatcher) {
        // Given: recent notifications matching only the bank payment template
        notificationRepository.setNotifications(listOf(bankPaymentNotification()))

        // When: the ViewModel loads
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        // Then: it leads the list with evidence and every other template follows in curated order
        val state = viewModel.uiState.value
        state.templates.first().info shouldBe bankPayment
        (state.templates.first().matchCount ?: 0) shouldBeGreaterThan 0
        state.templates.drop(1).map { it.info }.shouldContainExactly(RuleTemplates.all.filter { it != bankPayment })
    }

    @Test
    fun `filters apply on top of the ranked order`() = runTest(testDispatcher) {
        // Given: evidence for a template that is not first in the curated order
        notificationRepository.setNotifications(listOf(bankPaymentNotification()))
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        // When: filtering to the bank template's topic
        viewModel.onEvent(RuleTemplatesEvent.OnTopicSelected(bankPayment.category))

        // Then: only that topic remains and the ranked template still leads it
        val state = viewModel.uiState.value
        state.templates.all { it.info.category == bankPayment.category } shouldBe true
        state.templates.first().info shouldBe bankPayment
    }

    @Test
    fun `a rule named like a template marks it added and moves it to the end`() = runTest(testDispatcher) {
        ruleRepository.setRules(listOf(createTestRule(name = RuleTemplates.all.first().name)))

        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        state.templates.last().info shouldBe RuleTemplates.all.first()
        state.templates.last().isAdded shouldBe true
    }

    @Test
    fun `history failure keeps the curated order`() = runTest(testDispatcher) {
        notificationRepository.backtestError = IllegalStateException("db down")

        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.uiState.value.templates.map { it.info }.shouldContainExactly(RuleTemplates.all)
    }

    @Test
    fun `unreadable template assets degrade to curated order without crashing`() = runTest(testDispatcher) {
        coEvery { templateRepository.getTemplateText(any()) } returns Result.failure(java.io.IOException("missing"))
        notificationRepository.setNotifications(listOf(bankPaymentNotification()))

        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.uiState.value.templates.map { it.info }.shouldContainExactly(RuleTemplates.all)
    }

    @Test
    fun `ranking use case throwing keeps the curated order without crashing`() = runTest(testDispatcher) {
        // Given: a ranking use case that fails unexpectedly
        val failingUseCase = mockk<RankRuleTemplatesUseCase> {
            coEvery { this@mockk.invoke(any(), any()) } throws IllegalStateException("boom")
        }

        // When: the ViewModel loads
        viewModel = RuleTemplatesViewModel(failingUseCase, strings)
        testDispatcher.scheduler.advanceUntilIdle()

        // Then: the curated order stays and nothing crashed
        viewModel.uiState.value.templates.map { it.info }.shouldContainExactly(RuleTemplates.all)
    }
}
