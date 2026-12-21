package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import app.cash.turbine.test
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.common.Failure
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.ButtonSemanticType
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.TapActionTarget
import dev.gaferneira.notificapp.domain.model.getTapActionTarget
import dev.gaferneira.notificapp.domain.repository.NotificationRepository
import dev.gaferneira.notificapp.features.ruleeditor.contract.TapNotificationActionContract.Mode
import dev.gaferneira.notificapp.features.ruleeditor.contract.TapNotificationActionContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.TapNotificationActionContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.TapNotificationActionContract.UiState
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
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
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class TapNotificationActionViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository: NotificationRepository = mockk()
    private lateinit var viewModel: TapNotificationActionViewModel
    private val state get() = viewModel.uiState.value
    private val packages = listOf("com.example.mail")

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = TapNotificationActionViewModel(repository)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initialize restores a label target`() {
        val target = TapActionTarget.Label(listOf("Read", "Archive"), MatchingOperator.STARTS_WITH, ignoreCase = false)
        initializeWith(target)

        state.mode shouldBe Mode.LABEL
        state.targetOrNull() shouldBe target
    }

    @Test
    fun `initialize restores a type and its imported fallback`() {
        val fallback = TapActionTarget.Label(listOf("Store", "Keep"), MatchingOperator.EQUALS, ignoreCase = false)
        val target = TapActionTarget.Type(ButtonSemanticType.ARCHIVE, fallback)
        initializeWith(target)

        state.mode shouldBe Mode.TYPE
        state.targetOrNull() shouldBe target
    }

    @Test
    fun `initialize restores a position target`() {
        val target = TapActionTarget.Position(3)
        initializeWith(target)

        state.mode shouldBe Mode.POSITION
        state.targetOrNull() shouldBe target
    }

    @Test
    fun `switching modes keeps the configuration for each mode`() {
        viewModel.onEvent(UiEvent.AddPreset("Read"))
        viewModel.onEvent(UiEvent.ChangeIgnoreCase(false))
        viewModel.onEvent(UiEvent.SelectMode(Mode.TYPE))
        viewModel.onEvent(UiEvent.SelectType(ButtonSemanticType.ARCHIVE))
        viewModel.onEvent(UiEvent.ChangeFallback("Store"))
        viewModel.onEvent(UiEvent.SelectMode(Mode.POSITION))
        viewModel.onEvent(UiEvent.SelectPosition(2))

        state.targetOrNull() shouldBe TapActionTarget.Position(2)
        viewModel.onEvent(UiEvent.SelectMode(Mode.TYPE))
        state.targetOrNull() shouldBe TapActionTarget.Type(
            ButtonSemanticType.ARCHIVE,
            TapActionTarget.Label(listOf("Store"), MatchingOperator.CONTAINS, ignoreCase = true),
        )
        viewModel.onEvent(UiEvent.SelectMode(Mode.LABEL))
        state.targetOrNull() shouldBe TapActionTarget.Label(listOf("Read"), MatchingOperator.CONTAINS, ignoreCase = false)
    }

    @Test
    fun `blank and duplicate inputs are ignored and chips can be removed`() {
        viewModel.onEvent(UiEvent.ChangeLabelInput(" "))
        viewModel.onEvent(UiEvent.AddLabelInput)
        state.targetOrNull() shouldBe null

        viewModel.onEvent(UiEvent.ChangeLabelInput(" Read "))
        viewModel.onEvent(UiEvent.AddLabelInput)
        viewModel.onEvent(UiEvent.AddPreset("Read"))
        viewModel.onEvent(UiEvent.AddPreset("Mark read"))

        state.labelInput shouldBe ""
        state.label.values shouldBe listOf("Read", "Mark read")

        viewModel.onEvent(UiEvent.RemoveLabel(0))
        state.label.values shouldBe listOf("Mark read")
        viewModel.onEvent(UiEvent.RemoveLabel(0))
        state.targetOrNull() shouldBe null
    }

    @Test
    fun `adding an invalid regex keeps the input and shows an error`() {
        viewModel.onEvent(UiEvent.SelectOperator(MatchingOperator.REGEX_MATCH))
        viewModel.onEvent(UiEvent.ChangeLabelInput("["))
        viewModel.onEvent(UiEvent.AddLabelInput)

        state.label.values shouldBe emptyList()
        state.labelInput shouldBe "["
        state.labelError shouldBe UiText.StringResource(R.string.matching_logic_error_regex_invalid)
    }

    @Test
    fun `correcting a regex clears the error and allows adding the value`() {
        viewModel.onEvent(UiEvent.SelectOperator(MatchingOperator.REGEX_MATCH))
        viewModel.onEvent(UiEvent.ChangeLabelInput("["))

        viewModel.onEvent(UiEvent.ChangeLabelInput("^Read.*"))
        state.labelError shouldBe null
        viewModel.onEvent(UiEvent.AddLabelInput)

        state.labelInput shouldBe ""
        state.targetOrNull() shouldBe TapActionTarget.Label(listOf("^Read.*"), MatchingOperator.REGEX_MATCH, ignoreCase = true)
    }

    @Test
    fun `switching to regex blocks saving an invalid existing value`() {
        viewModel.onEvent(UiEvent.AddPreset("["))

        viewModel.onEvent(UiEvent.SelectOperator(MatchingOperator.REGEX_MATCH))

        state.label.values shouldBe listOf("[")
        state.labelError shouldBe UiText.StringResource(R.string.matching_logic_error_regex_invalid)
        state.targetOrNull() shouldBe null
    }

    @Test
    fun `regex mode rejects an invalid preset and an unsupported seen label`() {
        viewModel.onEvent(UiEvent.SelectOperator(MatchingOperator.REGEX_MATCH))

        viewModel.onEvent(UiEvent.AddPreset("["))
        state.labelError shouldBe UiText.StringResource(R.string.matching_logic_error_regex_invalid)
        viewModel.onEvent(UiEvent.PickSeenLabel("(?=Read)"))

        state.label.values shouldBe emptyList()
        state.label.operator shouldBe MatchingOperator.REGEX_MATCH
        state.labelError shouldBe UiText.StringResource(R.string.regex_error_unsupported)
    }

    @Test
    fun `out of range positions have no target`() {
        viewModel.onEvent(UiEvent.SelectMode(Mode.POSITION))
        viewModel.onEvent(UiEvent.SelectPosition(4))

        state.targetOrNull() shouldBe null
    }

    @Test
    fun `loading recent buttons returns distinct labels for the selected apps`() = runTest(dispatcher) {
        coEvery { repository.recentButtonLabels(packages, 20) } returns Result.success(listOf("Archive", "Read", "Archive"))

        viewModel.onEvent(UiEvent.Initialize(null, packages))
        dispatcher.scheduler.advanceUntilIdle()

        state.seenLabels shouldBe listOf("Archive", "Read")
    }

    @Test
    fun `a lookup failure leaves the buttons seen section empty`() = runTest(dispatcher) {
        coEvery { repository.recentButtonLabels(packages, 20) } returns Result.failure(Failure.ApplicationException("Lookup failed"))

        viewModel.onEvent(UiEvent.Initialize(null, packages))
        dispatcher.scheduler.advanceUntilIdle()

        state.seenLabels shouldBe emptyList()
    }

    @Test
    fun `no target apps hides the buttons seen section and skips the lookup`() = runTest(dispatcher) {
        viewModel.onEvent(UiEvent.Initialize(null, emptyList()))
        dispatcher.scheduler.advanceUntilIdle()

        state.seenLabels shouldBe null
        coVerify(exactly = 0) { repository.recentButtonLabels(any(), any()) }
    }

    @Test
    fun `the first seen label selects equals and later picks preserve the operator`() {
        viewModel.onEvent(UiEvent.PickSeenLabel("Archive"))
        state.targetOrNull() shouldBe TapActionTarget.Label(listOf("Archive"), MatchingOperator.EQUALS, ignoreCase = true)

        viewModel.onEvent(UiEvent.SelectOperator(MatchingOperator.ENDS_WITH))
        viewModel.onEvent(UiEvent.PickSeenLabel("Read"))

        state.targetOrNull() shouldBe TapActionTarget.Label(listOf("Archive", "Read"), MatchingOperator.ENDS_WITH, ignoreCase = true)
    }

    @Test
    fun `confirm ignores an invalid target`() = runTest(dispatcher) {
        viewModel.effect.test {
            viewModel.onEvent(UiEvent.Confirm)
            dispatcher.scheduler.advanceUntilIdle()
            expectNoEvents()
        }
    }

    @Test
    fun `confirm preserves the id and enabled state when editing`() = runTest(dispatcher) {
        val initial = RuleAction.createTapNotificationAction("tap", TapActionTarget.Position(1), isEnabled = false)
        viewModel.onEvent(UiEvent.Initialize(initial, emptyList()))
        viewModel.onEvent(UiEvent.SelectPosition(2))

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.Confirm)

            awaitItem() shouldBe UiEffect.Save(
                RuleAction.createTapNotificationAction("tap", TapActionTarget.Position(2), isEnabled = false),
            )
        }
    }

    @Test
    fun `confirm adds an enabled action with a new UUID`() = runTest(dispatcher) {
        viewModel.onEvent(UiEvent.AddPreset("Mark as read"))

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.Confirm)

            val action = awaitItem().shouldBeInstanceOf<UiEffect.Save>().action
            UUID.fromString(action.id).toString() shouldBe action.id
            action.isEnabled shouldBe true
            action.getTapActionTarget() shouldBe state.targetOrNull()
        }
    }

    @Test
    fun `initializing again with the same arguments keeps edits`() {
        val initial = RuleAction.createTapNotificationAction("tap", TapActionTarget.Position(1), isEnabled = true)
        viewModel.onEvent(UiEvent.Initialize(initial, emptyList()))
        viewModel.onEvent(UiEvent.SelectPosition(2))

        viewModel.onEvent(UiEvent.Initialize(initial.copy(), emptyList()))

        state.targetOrNull() shouldBe TapActionTarget.Position(2)
    }

    @Test
    fun `initializing with a different action replaces edits`() {
        initializeWith(TapActionTarget.Position(1))
        viewModel.onEvent(UiEvent.SelectPosition(2))

        initializeWith(TapActionTarget.Position(3))

        state.targetOrNull() shouldBe TapActionTarget.Position(3)
    }

    @Test
    fun `opening a fresh add after confirmation restores defaults`() = runTest(dispatcher) {
        val initialize = UiEvent.Initialize(null, emptyList())
        viewModel.onEvent(initialize)
        viewModel.onEvent(UiEvent.AddPreset("Read"))

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.Confirm)
            awaitItem().shouldBeInstanceOf<UiEffect.Save>()
        }
        viewModel.onEvent(initialize)

        state shouldBe UiState()
    }

    @Test
    fun `opening a fresh add after dismissal restores defaults`() {
        val initialize = UiEvent.Initialize(null, emptyList())
        viewModel.onEvent(initialize)
        viewModel.onEvent(UiEvent.ChangeLabelInput("Read"))

        viewModel.onEvent(UiEvent.Dismiss)
        viewModel.onEvent(initialize)

        state shouldBe UiState()
    }

    private fun initializeWith(target: TapActionTarget) {
        val action = RuleAction.createTapNotificationAction("tap", target, isEnabled = true)
        viewModel.onEvent(UiEvent.Initialize(action, emptyList()))
    }
}
