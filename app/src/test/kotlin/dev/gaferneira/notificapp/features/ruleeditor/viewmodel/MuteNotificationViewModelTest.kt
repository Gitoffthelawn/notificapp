package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import app.cash.turbine.test
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.MuteMode
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getMuteAlertAfterRead
import dev.gaferneira.notificapp.domain.model.muteRepeatsWindowMinutesOrNull
import dev.gaferneira.notificapp.features.ruleeditor.contract.MuteNotificationContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.MuteNotificationContract.UiEvent
import dev.gaferneira.notificapp.testutil.createTestAction
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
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
class MuteNotificationViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val apps = List(7) { AppInfo("com.example.app$it", "App $it") }.toImmutableList()
    private lateinit var viewModel: MuteNotificationViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = MuteNotificationViewModel()
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun initialize(
        initial: RuleAction? = null,
        targetApps: ImmutableList<AppInfo> = apps,
        isIncludeMode: Boolean = true,
    ) = viewModel.onEvent(UiEvent.Initialize(initial, targetApps, isIncludeMode))

    private val state get() = viewModel.uiState.value

    @Test
    fun `an include rule with one app offers just that app`() {
        initialize(targetApps = apps.take(1).toImmutableList())

        state.visibleApps shouldBe apps.take(1)
        state.canExpand shouldBe false
    }

    @Test
    fun `an include rule with three apps shows them all`() {
        initialize(targetApps = apps.take(3).toImmutableList())

        state.visibleApps shouldBe apps.take(3)
        state.canExpand shouldBe false
    }

    @Test
    fun `an include rule with more than three apps folds the rest until expanded`() {
        initialize()

        state.apps shouldBe apps
        state.visibleApps shouldBe apps.take(3)
        state.canExpand shouldBe true

        viewModel.onEvent(UiEvent.ToggleApps)

        state.visibleApps shouldBe apps
    }

    @Test
    fun `an exclude rule offers no app`() {
        initialize(isIncludeMode = false)

        state.apps shouldBe persistentListOf()
        state.canExpand shouldBe false
    }

    @Test
    fun `an all-apps rule offers no app`() {
        initialize(targetApps = persistentListOf())

        state.apps shouldBe persistentListOf()
    }

    @Test
    fun `initializing again with the same arguments keeps the expanded list`() {
        initialize()
        viewModel.onEvent(UiEvent.ToggleApps)

        initialize()

        state.appsExpanded shouldBe true
    }

    @Test
    fun `confirm saves a mute action without config`() = runTest(dispatcher) {
        viewModel.effect.test {
            initialize()

            viewModel.onEvent(UiEvent.Confirm)

            val action = awaitItem().shouldBeInstanceOf<UiEffect.Save>().action
            action.type shouldBe ActionType.MUTE_NOTIFICATION
            action.config shouldBe emptyMap()
            action.isEnabled shouldBe true
        }
    }

    @Test
    fun `confirming an edit keeps the id and the enabled flag`() = runTest(dispatcher) {
        val existing = createTestAction(id = "mute", type = ActionType.MUTE_NOTIFICATION, isEnabled = false)
        viewModel.effect.test {
            initialize(initial = existing)

            viewModel.onEvent(UiEvent.Confirm)

            awaitItem() shouldBe UiEffect.Save(existing)
        }
    }

    @Test
    fun `dismissing saves nothing`() = runTest(dispatcher) {
        viewModel.effect.test {
            initialize()

            viewModel.onEvent(UiEvent.Dismiss)
            viewModel.onEvent(UiEvent.Confirm)
            dispatcher.scheduler.advanceUntilIdle()

            expectNoEvents()
        }
    }

    @Test
    fun `settings taps ask for the matching screen`() = runTest(dispatcher) {
        viewModel.effect.test {
            viewModel.onEvent(UiEvent.OpenAppSettings("com.example.app0"))
            viewModel.onEvent(UiEvent.OpenSystemSettings)

            awaitItem() shouldBe UiEffect.OpenAppSettings("com.example.app0")
            awaitItem() shouldBe UiEffect.OpenSystemSettings
        }
    }

    @Test
    fun `a new mute starts on every match`() {
        initialize()

        state.mode shouldBe MuteMode.EVERY_MATCH
        state.windowMinutes shouldBe 10
    }

    @Test
    fun `choosing only repeats saves its window`() = runTest(dispatcher) {
        viewModel.effect.test {
            initialize()

            viewModel.onEvent(UiEvent.SelectMode(MuteMode.ONLY_REPEATS))
            viewModel.onEvent(UiEvent.ChangeWindow(30))
            viewModel.onEvent(UiEvent.Confirm)

            awaitItem().shouldBeInstanceOf<UiEffect.Save>().action.muteRepeatsWindowMinutesOrNull() shouldBe 30
        }
    }

    @Test
    fun `alerting after a read is on by default and can be switched off`() = runTest(dispatcher) {
        viewModel.effect.test {
            initialize()
            state.alertAfterRead shouldBe true

            viewModel.onEvent(UiEvent.SelectMode(MuteMode.ONLY_REPEATS))
            viewModel.onEvent(UiEvent.ChangeAlertAfterRead(false))
            viewModel.onEvent(UiEvent.Confirm)

            awaitItem().shouldBeInstanceOf<UiEffect.Save>().action.getMuteAlertAfterRead() shouldBe false
        }
    }

    @Test
    fun `editing a mute with alert after read off keeps it off`() {
        initialize(initial = RuleAction.createMute("mute", MuteMode.ONLY_REPEATS, alertAfterRead = false))

        state.alertAfterRead shouldBe false
    }

    @Test
    fun `editing an only-repeats mute starts on its mode and window`() {
        initialize(initial = RuleAction.createMute("mute", MuteMode.ONLY_REPEATS, windowMinutes = 5))

        state.mode shouldBe MuteMode.ONLY_REPEATS
        state.windowMinutes shouldBe 5
    }
}
