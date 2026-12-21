package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import app.cash.turbine.test
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_DATE_FIELD_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_TEXT_KEY
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.QuickActionKind
import dev.gaferneira.notificapp.domain.model.QuickActionsBodyTap
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getQuickActionButtons
import dev.gaferneira.notificapp.domain.model.getQuickActionsBodyTap
import dev.gaferneira.notificapp.domain.model.getQuickActionsTextTemplate
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.Move
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.Param
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.UiState
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

@OptIn(ExperimentalCoroutinesApi::class)
class QuickActionsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var viewModel: QuickActionsViewModel
    private val state get() = viewModel.uiState.value
    private val button get() = state.buttons.single()
    private val fields = persistentSetOf("date", "time")

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = QuickActionsViewModel()
        viewModel.onEvent(UiEvent.Initialize(null, fields))
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `new actions have original body tap and no configured buttons`() {
        state shouldBe UiState(fieldIds = fields)
        state.canSave shouldBe false
    }

    @Test
    fun `body edits survive repeat initialization and dismissal resets the sheet`() {
        viewModel.onEvent(UiEvent.SelectBodyTap(QuickActionsBodyTap.DETAILS))
        viewModel.onEvent(UiEvent.ChangeBodyText("Order {{title}}"))
        viewModel.onEvent(UiEvent.Initialize(null, fields))

        state.bodyTap shouldBe QuickActionsBodyTap.DETAILS
        state.text shouldBe "Order {{title}}"

        viewModel.onEvent(UiEvent.Dismiss)
        viewModel.onEvent(UiEvent.Initialize(null, fields))

        state shouldBe UiState(fieldIds = fields)
    }

    @Test
    fun `adding buttons stops at three and removal makes room again`() {
        repeat(4) { viewModel.onEvent(UiEvent.AddButton(QuickActionKind.SHARE)) }
        val original = state.buttons
        original.size shouldBe 3
        original.map { it.button.kind }.distinct() shouldBe listOf(QuickActionKind.SHARE)

        viewModel.onEvent(UiEvent.RemoveButton(original[1].id))
        state.buttons shouldBe listOf(original[0], original[2])

        viewModel.onEvent(UiEvent.AddButton(QuickActionKind.SHARE))
        state.buttons.size shouldBe 3
        state.buttons.last().id shouldNotBe original[1].id
    }

    @Test
    fun `adding a button creates the chosen kind and expands only that one`() {
        viewModel.onEvent(UiEvent.AddButton(QuickActionKind.DIAL))
        val dial = state.buttons.single()
        dial.button.kind shouldBe QuickActionKind.DIAL
        state.expandedButtonId shouldBe dial.id

        viewModel.onEvent(UiEvent.AddButton(QuickActionKind.MAPS))
        state.expandedButtonId shouldBe state.buttons.last().id
        state.buttons.last().button.kind shouldBe QuickActionKind.MAPS
    }

    @Test
    fun `toggling expands one button at a time and collapses it again`() {
        viewModel.onEvent(UiEvent.AddButton(QuickActionKind.SHARE))
        viewModel.onEvent(UiEvent.AddButton(QuickActionKind.COPY))
        val (first, second) = state.buttons

        viewModel.onEvent(UiEvent.ToggleButton(first.id))
        state.expandedButtonId shouldBe first.id
        viewModel.onEvent(UiEvent.ToggleButton(second.id))
        state.expandedButtonId shouldBe second.id
        viewModel.onEvent(UiEvent.ToggleButton(second.id))
        state.expandedButtonId shouldBe null
    }

    @Test
    fun `removing the expanded button leaves none expanded`() {
        viewModel.onEvent(UiEvent.AddButton(QuickActionKind.SHARE))
        val added = state.buttons.single()

        viewModel.onEvent(UiEvent.RemoveButton(added.id))

        state.expandedButtonId shouldBe null
    }

    @Test
    fun `buttons move both ways and cannot move beyond either end`() {
        repeat(3) { viewModel.onEvent(UiEvent.AddButton(QuickActionKind.SHARE)) }
        val original = state.buttons
        viewModel.onEvent(UiEvent.MoveButton(original.first().id, Move.UP))
        viewModel.onEvent(UiEvent.MoveButton(original.last().id, Move.DOWN))
        state.buttons shouldBe original

        viewModel.onEvent(UiEvent.MoveButton(original.first().id, Move.DOWN))
        state.buttons shouldBe listOf(original[1], original[0], original[2])

        viewModel.onEvent(UiEvent.MoveButton(original.last().id, Move.UP))
        state.buttons shouldBe listOf(original[1], original[2], original[0])
    }

    @Test
    fun `kind changes keep label and compatible params only`() {
        addButton(QuickActionKind.SHARE)
        val id = button.id
        viewModel.onEvent(UiEvent.ChangeLabel(id, "Send code"))
        change(Param.TEXT, "{{content}}")

        viewModel.onEvent(UiEvent.SelectKind(id, QuickActionKind.COPY))
        button.button shouldBe QuickActionButton(QuickActionKind.COPY, "Send code", mapOf(QUICK_ACTION_TEXT_KEY to "{{content}}"))

        viewModel.onEvent(UiEvent.SelectKind(id, QuickActionKind.MAPS))
        change(Param.TEXT, "stale")
        button.button shouldBe QuickActionButton(QuickActionKind.MAPS, "Send code")
        state.canSave shouldBe false
    }

    @Test
    fun `removing the last button blocks confirmation`() = runTest(dispatcher) {
        addButton(QuickActionKind.DETAILS)
        state.canSave shouldBe true

        viewModel.onEvent(UiEvent.RemoveButton(button.id))
        state.canSave shouldBe false
        viewModel.effect.test {
            viewModel.onEvent(UiEvent.Confirm)
            expectNoEvents()
        }
    }

    @ParameterizedTest
    @CsvSource("SHARE,TEXT", "COPY,TEXT", "MAPS,QUERY", "DIAL,NUMBER")
    fun `text based kinds require a non blank template`(
        kind: QuickActionKind,
        param: Param,
    ) {
        addButton(kind)
        change(param, "  ")

        button.error(param, fields) shouldBe UiText.StringResource(R.string.quick_actions_error_required)
        state.canSave shouldBe false

        change(param, "{{field.date}}")
        button.error(param, fields) shouldBe null
        state.canSave shouldBe true
    }

    @Test
    fun `calendar requires a date field and accepts an optional time field`() {
        addButton(QuickActionKind.CALENDAR)
        button.value(Param.DURATION) shouldBe "60"
        button.error(Param.DATE, fields) shouldBe UiText.StringResource(R.string.quick_actions_error_date)
        state.canSave shouldBe false

        change(Param.DATE, "date")
        state.canSave shouldBe true

        change(Param.TITLE, "Delivery {{title}}")
        change(Param.TIME, "time")
        state.canSave shouldBe true

        viewModel.onEvent(UiEvent.Initialize(null, persistentSetOf("date")))
        button.value(Param.TITLE) shouldBe "Delivery {{title}}"
        button.error(Param.TIME, state.fieldIds) shouldBe UiText.StringResource(R.string.quick_actions_error_missing_field)
        state.canSave shouldBe false

        change(Param.TIME, "")
        state.canSave shouldBe true

        change(Param.DATE, "missing")
        button.error(Param.DATE, state.fieldIds) shouldBe UiText.StringResource(R.string.quick_actions_error_missing_field)
        state.canSave shouldBe false
    }

    @ParameterizedTest
    @CsvSource("1,true", "1440,true", "0,false", "-1,false", "1441,false", "junk,false", "'',false")
    fun `calendar duration is an integer from one to 1440 minutes`(
        duration: String,
        valid: Boolean,
    ) {
        addButton(QuickActionKind.CALENDAR)
        change(Param.DATE, "date")
        change(Param.DURATION, duration)

        state.canSave shouldBe valid
        button.error(Param.DURATION, fields) shouldBe
            if (valid) null else UiText.StringResource(R.string.quick_actions_error_duration)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "",
            "ftp://example.com",
            "{{title}}",
            "https://{{field.host}}",
            "https://example.com{{field.x}}/track",
            "https:///track",
            "https://bad host/path",
        ],
    )
    fun `open link rejects missing or nonliteral HTTP hosts`(url: String) {
        addButton(QuickActionKind.OPEN_LINK)
        change(Param.URL, url)

        button.error(Param.URL, fields) shouldBe UiText.StringResource(R.string.quick_actions_error_url)
        state.canSave shouldBe false
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "http://example.com",
            "HTTPS://example.com/{{field.x}}",
            "https://example.com/track?n={{field.x}}",
            "https://example.com?x={{title}}",
        ],
    )
    fun `open link accepts HTTP hosts with tokens after the authority`(url: String) {
        addButton(QuickActionKind.OPEN_LINK)
        change(Param.URL, url)

        button.error(Param.URL, fields) shouldBe null
        state.canSave shouldBe true
    }

    @Test
    fun `editing loads and saves the existing identity enabled flag and config`() = runTest(dispatcher) {
        val buttons =
            listOf(
                QuickActionButton(QuickActionKind.CALENDAR, "Delivery", mapOf(QUICK_ACTION_DATE_FIELD_KEY to "date")),
                QuickActionButton(QuickActionKind.DETAILS),
            )
        val action = RuleAction.createQuickActions("existing", buttons, QuickActionsBodyTap.DETAILS, "{{title}}", isEnabled = false)
        viewModel.onEvent(UiEvent.Initialize(action, fields))

        state.buttons.map { it.button } shouldBe buttons
        state.bodyTap shouldBe QuickActionsBodyTap.DETAILS
        state.text shouldBe "{{title}}"

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.Confirm)
            awaitItem() shouldBe UiEffect.Save(action)
        }

        viewModel.onEvent(UiEvent.Initialize(null, fields))
        state shouldBe UiState(fieldIds = fields)
    }

    @Test
    fun `confirmation creates a new enabled action with the authored config`() = runTest(dispatcher) {
        viewModel.onEvent(UiEvent.SelectBodyTap(QuickActionsBodyTap.DETAILS))
        viewModel.onEvent(UiEvent.ChangeBodyText("Read {{title}}"))
        addButton(QuickActionKind.COPY)
        change(Param.TEXT, "{{field.date}}")
        viewModel.onEvent(UiEvent.ChangeLabel(button.id, "Copy date"))

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.Confirm)
            val action = awaitItem().shouldBeInstanceOf<UiEffect.Save>().action
            action.id.isNotBlank() shouldBe true
            action.isEnabled shouldBe true
            action.getQuickActionsBodyTap() shouldBe QuickActionsBodyTap.DETAILS
            action.getQuickActionsTextTemplate() shouldBe "Read {{title}}"
            action.getQuickActionButtons() shouldBe
                listOf(
                    QuickActionButton(QuickActionKind.COPY, "Copy date", mapOf(QUICK_ACTION_TEXT_KEY to "{{field.date}}")),
                )
        }
    }

    private fun addButton(kind: QuickActionKind) {
        viewModel.onEvent(UiEvent.AddButton(kind))
    }

    private fun change(
        param: Param,
        value: String,
    ) {
        viewModel.onEvent(UiEvent.ChangeParam(button.id, param, value))
    }

    @Test
    fun `errors stay hidden until the param is edited or touched`() {
        viewModel.onEvent(UiEvent.AddButton(QuickActionKind.SHARE))
        val draft = button

        state.canSave shouldBe false
        state.visibleError(draft, Param.TEXT) shouldBe null
        state.firstVisibleError(draft) shouldBe null

        viewModel.onEvent(UiEvent.TouchParam(draft.id, Param.TEXT))

        state.visibleError(button, Param.TEXT) shouldBe UiText.StringResource(R.string.quick_actions_error_required)
    }

    @Test
    fun `changing a param touches it and changing kind resets touched`() {
        viewModel.onEvent(UiEvent.AddButton(QuickActionKind.SHARE))
        val id = button.id
        viewModel.onEvent(UiEvent.ChangeParam(id, Param.TEXT, ""))
        state.visibleError(button, Param.TEXT) shouldNotBe null

        viewModel.onEvent(UiEvent.SelectKind(id, QuickActionKind.COPY))

        state.visibleError(button, Param.TEXT) shouldBe null
    }
}
