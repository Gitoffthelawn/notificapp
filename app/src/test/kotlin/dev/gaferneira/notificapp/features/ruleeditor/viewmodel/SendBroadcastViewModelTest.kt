package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import androidx.compose.ui.text.input.TextFieldValue
import app.cash.turbine.test
import dev.gaferneira.notificapp.core.notification.action.BroadcastTargetLookup
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.BroadcastConfigProblem
import dev.gaferneira.notificapp.domain.model.BroadcastExtra
import dev.gaferneira.notificapp.domain.model.BroadcastPreset
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.defaults
import dev.gaferneira.notificapp.domain.repository.InstalledAppsRepository
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.HOME_ASSISTANT_PACKAGE
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.MAX_VALUES
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.MESSAGE
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.TITLE
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.TOPIC
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.UiEvent
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SendBroadcastViewModelTest {
    private val topicPattern = Regex("[a-z0-9]{12}")
    private val dispatcher = StandardTestDispatcher()
    private val app = AppInfo("com.example.receiver", "Receiver")
    private val labels = mapOf(app.packageName to app.name, "$HOME_ASSISTANT_PACKAGE.minimal" to "Home Assistant")
    private val apps = object : InstalledAppsRepository {
        override suspend fun getInstalledApps() = listOf(app)
    }
    private lateinit var viewModel: SendBroadcastViewModel
    private val state get() = viewModel.uiState.value
    private val savedConfig = BroadcastPreset.CUSTOM.defaults().copy(
        action = "com.example.RECEIVE",
        targetPackage = app.packageName,
        extras = listOf(BroadcastExtra("body", "{{content}}")),
    )
    private val savedAction = RuleAction.createSendBroadcast("saved", savedConfig, isEnabled = false)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = SendBroadcastViewModel(apps, BroadcastTargetLookup(labels::get), dispatcher)
    }

    @AfterEach
    fun tearDown() {
        event(UiEvent.Dismiss)
        Dispatchers.resetMain()
    }

    @Test
    fun `new actions have automation defaults and expanded setup`() = runTest {
        event(UiEvent.Initialize(null))
        advanceUntilIdle()

        state.config() shouldBe BroadcastPreset.AUTOMATION.defaults()
        state.setupExpanded shouldBe true
        state.canSave shouldBe true
        state.homeAssistantInstalled shouldBe true
        state.ntfyInstalled shouldBe false
    }

    @Test
    fun `existing actions retain saved values and start with collapsed setup`() = runTest {
        event(UiEvent.Initialize(savedAction))
        advanceUntilIdle()

        state.config() shouldBe savedConfig
        state.targetLabel shouldBe "Receiver"
        state.setupExpanded shouldBe false
        state.dirty shouldBe false
    }

    @Test
    fun `a failed app lookup keeps the saved target and leaves the sheet usable`() = runTest {
        val failingApps = object : InstalledAppsRepository {
            override suspend fun getInstalledApps(): List<AppInfo> = error("package manager died")
        }
        viewModel = SendBroadcastViewModel(failingApps, BroadcastTargetLookup { error("package manager died") }, dispatcher)

        event(UiEvent.Initialize(savedAction))
        advanceUntilIdle()

        state.config() shouldBe savedConfig
        state.appsLoading shouldBe false
        state.availableApps shouldBe emptyList()
        state.canSave shouldBe true
    }

    @Test
    fun `clean preset switches immediately to defaults`() {
        event(UiEvent.Initialize(null))
        event(UiEvent.SelectPreset(BroadcastPreset.HOME_ASSISTANT))

        state.config() shouldBe BroadcastPreset.HOME_ASSISTANT.defaults()
        state.pendingPresetSwitch shouldBe null
    }

    @Test
    fun `dirty preset switch can be canceled or confirmed`() {
        event(UiEvent.Initialize(null))
        event(UiEvent.EditValue(state.extras.first().id))
        event(UiEvent.ChangeKey("subject"))
        event(UiEvent.SaveValue)
        event(UiEvent.SelectPreset(BroadcastPreset.NTFY))

        state.pendingPresetSwitch shouldBe BroadcastPreset.NTFY
        event(UiEvent.ResolvePresetSwitch(false))
        state.extras.first().key shouldBe "subject"
        state.pendingPresetSwitch shouldBe null

        event(UiEvent.SelectPreset(BroadcastPreset.NTFY))
        event(UiEvent.ResolvePresetSwitch(true))
        state.topicRow?.value?.text.orEmpty().matches(topicPattern) shouldBe true
        state.dirty shouldBe false
    }

    @Test
    fun `row dialog keeps changes local until save and survives repeat initialization`() {
        event(UiEvent.Initialize(null))
        val row = state.extras.first()
        event(UiEvent.EditValue(row.id))
        event(UiEvent.ChangeKey("subject"))
        event(UiEvent.ChangeValue(TextFieldValue("Order {{title}}")))
        val editing = state.valueEditor

        event(UiEvent.Initialize(null))
        state.valueEditor shouldBe editing
        state.extras.first() shouldBe row

        event(UiEvent.CancelValue)
        state.valueEditor shouldBe null
        state.extras.first() shouldBe row
        state.dirty shouldBe false

        event(UiEvent.EditValue(row.id))
        event(UiEvent.ChangeKey("subject"))
        event(UiEvent.ChangeValue(TextFieldValue("Order {{title}}")))
        event(UiEvent.SaveValue)
        state.valueEditor shouldBe null
        state.extras.first() shouldBe row.copy(key = "subject", value = TextFieldValue("Order {{title}}"))
        state.dirty shouldBe true

        event(UiEvent.RemoveValue(row.id))
        state.extras.none { it.id == row.id } shouldBe true
    }

    @Test
    fun `add dialog rejects blank and duplicate keys without changing the list`() {
        event(UiEvent.Initialize(null))
        val initialRows = state.extras
        event(UiEvent.AddValue)
        state.valueEditor?.row?.value shouldBe TextFieldValue()
        state.editorProblem shouldBe BroadcastConfigProblem.BLANK_EXTRA_KEY
        event(UiEvent.SaveValue)
        state.extras shouldBe initialRows

        event(UiEvent.ChangeKey(initialRows.first().key))
        state.editorProblem shouldBe BroadcastConfigProblem.DUPLICATE_EXTRA_KEY
        event(UiEvent.SaveValue)
        state.extras shouldBe initialRows

        event(UiEvent.ChangeKey("subject"))
        event(UiEvent.SaveValue)
        state.extras.last().key shouldBe "subject"
        state.valueEditor shouldBe null
    }

    @Test
    fun `add dialog stops at ten committed values`() {
        event(UiEvent.Initialize(null))
        repeat(MAX_VALUES - state.extras.size) { index ->
            event(UiEvent.AddValue)
            event(UiEvent.ChangeKey("value$index"))
            event(UiEvent.SaveValue)
        }

        event(UiEvent.AddValue)
        state.extras.size shouldBe MAX_VALUES
        state.valueEditor shouldBe null
    }

    @Test
    fun `selecting ntfy generates a topic and clearing it exposes the error`() {
        event(UiEvent.Initialize(null))
        event(UiEvent.SelectPreset(BroadcastPreset.NTFY))
        state.topicRow?.value?.text.orEmpty().matches(topicPattern) shouldBe true
        state.showTopicError shouldBe false
        state.canSave shouldBe true

        event(UiEvent.ChangeTopic(""))
        state.showTopicError shouldBe true
        state.canSave shouldBe false

        event(UiEvent.GenerateTopic)
        state.topicRow?.value?.text.orEmpty().matches(topicPattern) shouldBe true
        state.showTopicError shouldBe false
        state.canSave shouldBe true
    }

    @Test
    fun `opening fresh ntfy generates a topic once per draft`() {
        val fresh = RuleAction.createSendBroadcast("fresh", BroadcastPreset.NTFY.defaults())
        event(UiEvent.Initialize(fresh))
        val topic = state.topicRow?.value?.text.orEmpty()
        topic.matches(topicPattern) shouldBe true
        event(UiEvent.Initialize(fresh))
        state.topicRow?.value?.text shouldBe topic
    }

    @Test
    fun `existing ntfy topic is preserved and can be copied`() = runTest {
        val config = BroadcastPreset.NTFY.defaults()
        val extras = config.extras.map { if (it.key == TOPIC) it.copy(valueTemplate = "my-topic") else it }
        event(UiEvent.Initialize(RuleAction.createSendBroadcast("saved-ntfy", config.copy(extras = extras))))
        state.config().extras shouldBe extras
        viewModel.effect.test {
            event(UiEvent.CopyTopic)
            awaitItem() shouldBe UiEffect.Copy("my-topic")
        }
    }

    @Test
    fun `missing topic on an existing ntfy configuration shows an error on confirm`() {
        val config = BroadcastPreset.NTFY.defaults()
        val action = RuleAction.createSendBroadcast("old", config.copy(extras = config.extras.filterNot { it.key == TOPIC }))
        event(UiEvent.Initialize(action))
        state.showTopicError shouldBe false
        state.canAttemptSave shouldBe true

        event(UiEvent.Confirm)
        state.showTopicError shouldBe true
        state.canAttemptSave shouldBe false
    }

    @Test
    fun `ntfy message is required and optional title can be removed and added back`() {
        event(UiEvent.Initialize(null))
        event(UiEvent.SelectPreset(BroadcastPreset.NTFY))
        val message = state.extras.single { it.key == MESSAGE }
        val title = state.extras.single { it.key == TITLE }

        event(UiEvent.RemoveValue(message.id))
        state.messageRow shouldBe message
        event(UiEvent.EditValue(message.id))
        event(UiEvent.ChangeKey("other"))
        event(UiEvent.ChangeValue(TextFieldValue()))
        state.valueEditor?.row?.key shouldBe MESSAGE
        state.editorProblem shouldBe BroadcastConfigProblem.NTFY_MESSAGE_REQUIRED
        event(UiEvent.CancelValue)

        event(UiEvent.RemoveValue(title.id))
        event(UiEvent.AddValue)
        state.valueEditor?.row?.key shouldBe TITLE
        event(UiEvent.ChangeValue(TextFieldValue("New title")))
        event(UiEvent.SaveValue)
        state.extras.single { it.key == TITLE }.value.text shouldBe "New title"
    }

    @Test
    fun `custom starts with automation values`() {
        event(UiEvent.Initialize(null))
        event(UiEvent.SelectPreset(BroadcastPreset.CUSTOM))

        state.config().extras shouldBe BroadcastPreset.AUTOMATION.defaults().extras
    }

    @Test
    fun `custom action validation follows the domain rules`() {
        event(UiEvent.Initialize(null))
        event(UiEvent.SelectPreset(BroadcastPreset.CUSTOM))
        event(UiEvent.ChangeAction("invalid action"))
        state.problems shouldBe listOf(BroadcastConfigProblem.INVALID_ACTION)

        event(UiEvent.ChangeAction("com.example.VALID_123"))
        state.canSave shouldBe true
    }

    @Test
    fun `app picker chooses and clears an explicit receiver`() = runTest {
        event(UiEvent.Initialize(null))
        event(UiEvent.SelectPreset(BroadcastPreset.CUSTOM))
        advanceUntilIdle()

        event(UiEvent.OpenAppPicker)
        state.pickerOpen shouldBe true
        state.availableApps.single() shouldBe app

        event(UiEvent.PickApp(app))
        state.targetPackage shouldBe app.packageName
        state.targetLabel shouldBe app.name
        state.pickerOpen shouldBe false
        event(UiEvent.PickApp(null))
        state.targetPackage shouldBe null
        state.targetLabel shouldBe null
    }

    @Test
    fun `confirm preserves the action identity and enabled flag with the edited configuration`() = runTest {
        event(UiEvent.Initialize(savedAction))
        val newValue = "Updated {{content}}"
        event(UiEvent.EditValue(state.extras.single().id))
        event(UiEvent.ChangeValue(TextFieldValue(newValue)))
        event(UiEvent.SaveValue)
        val expected = RuleAction.createSendBroadcast(
            savedAction.id,
            savedConfig.copy(extras = listOf(BroadcastExtra("body", newValue))),
            isEnabled = false,
        )

        viewModel.effect.test {
            event(UiEvent.Confirm)
            awaitItem() shouldBe UiEffect.Save(expected)
        }
        event(UiEvent.Initialize(savedAction))
        state.config() shouldBe savedConfig
    }

    @Test
    fun `repeat initialization keeps the draft until dismissed`() {
        event(UiEvent.Initialize(savedAction))
        event(UiEvent.ChangeAction("com.example.EDITED"))
        event(UiEvent.ToggleSetup)
        event(UiEvent.SelectPreset(BroadcastPreset.AUTOMATION))
        val edited = state
        event(UiEvent.Initialize(savedAction))

        state shouldBe edited
        event(UiEvent.Dismiss)
        event(UiEvent.Initialize(savedAction))
        state.config() shouldBe savedConfig
        state.setupExpanded shouldBe false
    }

    private fun event(event: UiEvent) = viewModel.onEvent(event)
}
