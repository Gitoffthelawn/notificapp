package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import app.cash.turbine.test
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.ExtractionSource
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.RuleField.ExtractionMethod
import dev.gaferneira.notificapp.features.ruleeditor.contract.AddFieldContract.MethodType
import dev.gaferneira.notificapp.features.ruleeditor.contract.AddFieldContract.PreviewResult
import dev.gaferneira.notificapp.features.ruleeditor.contract.AddFieldContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.AddFieldContract.UiEvent
import dev.gaferneira.notificapp.testutil.createTestField
import dev.gaferneira.notificapp.testutil.createTestNotification
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AddFieldViewModelTest {

    @Nested
    inner class OccurrenceCandidateCountTests {

        private val count get() = viewModel.uiState.value.occurrenceCandidateCount

        private fun init(content: String?) = viewModel.onEvent(UiEvent.Initialize(field = null, notification = content?.let { createTestNotification(content = it) }))

        @Test
        fun `a smart method counts the candidates found in the sample`() {
            init("Paid 100 kr to A and 250 kr to B")
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_AMOUNT))

            count shouldBe 2
        }

        @Test
        fun `the count follows the method`() {
            init("Paid 100 kr on 2024-01-15")
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_DATE))
            count shouldBe 1

            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_TIME))
            count shouldBe 0
        }

        @Test
        fun `there is no count without a sample`() {
            init(null)
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_AMOUNT))

            count shouldBe null
        }

        @Test
        fun `there is no count for a method without an occurrence choice`() {
            init("Paid 100 kr")
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.CONTAINS_TEXT))

            count shouldBe null
        }
    }

    @Nested
    inner class TapToSelectTests {

        private val revolut = "You spent €612.40 at MediaMarkt. Balance: €1,234.56"

        private fun init(content: String = revolut, field: dev.gaferneira.notificapp.domain.model.RuleField? = null) {
            viewModel.onEvent(UiEvent.Initialize(field = field, notification = createTestNotification(content = content)))
            testDispatcher.scheduler.advanceUntilIdle()
        }

        private fun tap(text: String) {
            val token = viewModel.uiState.value.sampleTokens.first { it.text == text }
            viewModel.onEvent(UiEvent.OnSampleTokenSelected(token))
            testDispatcher.scheduler.advanceUntilIdle()
        }

        @Test
        fun `the sample is split into tappable tokens`() = runTest(testDispatcher) {
            init()

            val texts = viewModel.uiState.value.sampleTokens.map { it.text }
            texts.contains("€612.40") shouldBe true
            texts.contains("MediaMarkt") shouldBe true
            viewModel.uiState.value.sampleTokens.first { it.text == "€612.40" }.isDetected shouldBe true
            viewModel.uiState.value.sampleTokens.first { it.text == "MediaMarkt" }.isDetected shouldBe false
        }

        @Test
        fun `tapping an amount selects smart amount, the currency type and previews the value`() = runTest(testDispatcher) {
            init()

            tap("€612.40")

            val state = viewModel.uiState.value
            state.selectedMethodType shouldBe MethodType.SMART_AMOUNT
            state.occurrence shouldBe null
            state.fieldType shouldBe RuleField.FieldType.CURRENCY
            (state.previewResult as PreviewResult.Success).value shouldBe "€612.40"
        }

        @Test
        fun `tapping the balance selects the second occurrence`() = runTest(testDispatcher) {
            init()

            tap("€1,234.56")

            val state = viewModel.uiState.value
            state.selectedMethodType shouldBe MethodType.SMART_AMOUNT
            state.occurrence shouldBe 2
            (state.previewResult as PreviewResult.Success).value shouldBe "€1,234.56"
        }

        @Test
        fun `tapping a plain word configures anchors and keeps the text type`() = runTest(testDispatcher) {
            init()

            tap("MediaMarkt")

            val state = viewModel.uiState.value
            state.selectedMethodType shouldBe MethodType.TEXT_BETWEEN_ANCHORS
            state.startAnchor shouldBe "at "
            state.endAnchor shouldBe "."
            state.fieldType shouldBe RuleField.FieldType.STRING
            (state.previewResult as PreviewResult.Success).value shouldBe "MediaMarkt"
        }

        @Test
        fun `a tap lists alternatives and choosing one switches the method`() = runTest(testDispatcher) {
            init()
            tap("MediaMarkt")
            val alternatives = viewModel.uiState.value.proposals
            val afterIndex = alternatives.indexOfFirst { it.method is ExtractionMethod.RegexPattern }
            (alternatives.size > 1) shouldBe true

            viewModel.onEvent(UiEvent.OnProposalSelected(afterIndex))
            testDispatcher.scheduler.advanceUntilIdle()

            val state = viewModel.uiState.value
            state.selectedMethodType shouldBe MethodType.REGEX
            state.regexPattern.startsWith("at (") shouldBe true
            (state.previewResult as PreviewResult.Success).value shouldBe "MediaMarkt"
        }

        @Test
        fun `a type the user picked is not overridden by a tap`() = runTest(testDispatcher) {
            init()
            viewModel.onEvent(UiEvent.OnFieldTypeChange(RuleField.FieldType.STRING))

            tap("€612.40")

            viewModel.uiState.value.selectedMethodType shouldBe MethodType.SMART_AMOUNT
            viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.STRING
        }

        @Test
        fun `editing an existing field changes nothing until a tap`() = runTest(testDispatcher) {
            val field = createTestField(method = ExtractionMethod.TextBetweenAnchors("spent ", " at"))

            init(field = field)

            val state = viewModel.uiState.value
            state.selectedMethodType shouldBe MethodType.TEXT_BETWEEN_ANCHORS
            state.startAnchor shouldBe "spent "
            state.proposals shouldBe emptyList()
            state.selectedToken shouldBe null
        }

        @Test
        fun `changing the source recomputes the tokens and clears the selection`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = createTestNotification(title = "Revolut", content = revolut)))
            testDispatcher.scheduler.advanceUntilIdle()
            tap("MediaMarkt")

            viewModel.onEvent(UiEvent.OnSourceChange(ExtractionSource.TITLE))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.sampleTokens.map { it.text } shouldBe listOf("Revolut")
            viewModel.uiState.value.selectedToken shouldBe null
            viewModel.uiState.value.proposals shouldBe emptyList()
        }
    }

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var viewModel: AddFieldViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        viewModel = AddFieldViewModel(defaultDispatcher = testDispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Nested
    inner class InitializeTests {

        @Test
        fun `initialize with no field and no notification resets to defaults`() = runTest(testDispatcher) {
            // Given: the view model in its initial state

            // When: initializing with no field and no notification
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = null))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the state resets to defaults and no preview is attempted (sample text is empty)
            val state = viewModel.uiState.value
            state.fieldName shouldBe ""
            state.selectedMethodType shouldBe MethodType.TEXT_BETWEEN_ANCHORS
            state.sampleText shouldBe ""
            state.previewResult shouldBe PreviewResult.None
            state.validationErrors shouldBe emptyMap()
        }

        @Test
        fun `initialize with a notification populates sample text and auto-previews when method is satisfied`() = runTest(testDispatcher) {
            // Given: an existing field using TextBetweenAnchors and a notification whose content matches
            val field = createTestField(
                method = ExtractionMethod.TextBetweenAnchors(startAnchor = "Total: ", endAnchor = " end"),
            )
            val notification = createTestNotification(content = "Total: 100 USD end")

            // When: initializing with the field and notification
            viewModel.onEvent(UiEvent.Initialize(field = field, notification = notification))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the sample text is populated and the preview auto-runs successfully
            val state = viewModel.uiState.value
            state.sampleText shouldBe "Total: 100 USD end"
            state.selectedMethodType shouldBe MethodType.TEXT_BETWEEN_ANCHORS
            state.startAnchor shouldBe "Total: "
            state.endAnchor shouldBe " end"
            state.previewResult shouldBe PreviewResult.Success(value = "100 USD", startIndex = 7, endIndex = 14)
        }

        @Test
        fun `initialize with no field but a notification does not auto-preview when defaults cannot preview`() = runTest(testDispatcher) {
            // Given: no existing field (defaults to TEXT_BETWEEN_ANCHORS with blank anchors) and a notification with content
            val notification = createTestNotification(content = "Some sample content")

            // When: initializing with no field but a notification
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = notification))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: sample text is populated but preview stays None since anchors are blank
            val state = viewModel.uiState.value
            state.sampleText shouldBe "Some sample content"
            state.previewResult shouldBe PreviewResult.None
        }

        @Test
        fun `initialize populates RegexPattern fields from an existing field`() = runTest(testDispatcher) {
            // Given: an existing field using RegexPattern
            val field = createTestField(method = ExtractionMethod.RegexPattern(pattern = "\\d+", captureGroup = 2))

            // When: initializing with the field
            viewModel.onEvent(UiEvent.Initialize(field = field, notification = null))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the method type, pattern and capture group are populated
            val state = viewModel.uiState.value
            state.selectedMethodType shouldBe MethodType.REGEX
            state.regexPattern shouldBe "\\d+"
            state.captureGroup shouldBe 2
        }

        @Test
        fun `initialize populates SplitByDelimiter fields from an existing field`() = runTest(testDispatcher) {
            // Given: an existing field using SplitByDelimiter
            val field = createTestField(method = ExtractionMethod.SplitByDelimiter(delimiter = ";", takeIndex = 3))

            // When: initializing with the field
            viewModel.onEvent(UiEvent.Initialize(field = field, notification = null))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the method type, delimiter and take index are populated
            val state = viewModel.uiState.value
            state.selectedMethodType shouldBe MethodType.SPLIT_BY_DELIMITER
            state.delimiter shouldBe ";"
            state.takeIndex shouldBe 3
        }

        @Test
        fun `initialize populates smart amount and smart date method types with no extra parameters`() = runTest(testDispatcher) {
            // Given: an existing field using SmartAmountDetection
            val field = createTestField(method = ExtractionMethod.SmartAmountDetection())

            // When: initializing with the field
            viewModel.onEvent(UiEvent.Initialize(field = field, notification = null))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the method type is mapped to SMART_AMOUNT
            viewModel.uiState.value.selectedMethodType shouldBe MethodType.SMART_AMOUNT
        }

        @Test
        fun `initialize maps smart code detection to SMART_CODE`() = runTest(testDispatcher) {
            // Given: an existing field using SmartCodeDetection
            val field = createTestField(method = ExtractionMethod.SmartCodeDetection)

            // When: initializing with the field
            viewModel.onEvent(UiEvent.Initialize(field = field, notification = null))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the method type is mapped to SMART_CODE
            viewModel.uiState.value.selectedMethodType shouldBe MethodType.SMART_CODE
        }
    }

    @Nested
    inner class FieldUpdateTests {

        @Test
        fun `field name change updates state and clears its validation error`() = runTest(testDispatcher) {
            // Given: a prior validation error on fieldName (the default TEXT_BETWEEN_ANCHORS method also
            // reports blank-anchor errors, which are unrelated to this assertion)
            viewModel.onEvent(UiEvent.OnSaveClicked)
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.validationErrors["fieldName"] shouldBe UiText.StringResource(R.string.error_field_name_required)

            // When: changing the field name
            viewModel.onEvent(UiEvent.OnFieldNameChange("Amount"))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the name updates and the validation error clears
            val state = viewModel.uiState.value
            state.fieldName shouldBe "Amount"
            state.validationErrors.containsKey("fieldName") shouldBe false
        }

        @Test
        fun `method type change updates state and re-runs preview`() = runTest(testDispatcher) {
            // Given: sample text where line extraction is always previewable
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = createTestNotification(content = "Hello World")))
            testDispatcher.scheduler.advanceUntilIdle()

            // When: switching to LINE_EXTRACTION
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.LINE_EXTRACTION))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the method type updates and a preview is computed
            val state = viewModel.uiState.value
            state.selectedMethodType shouldBe MethodType.LINE_EXTRACTION
            state.previewResult shouldBe PreviewResult.Success(value = "Hello World", startIndex = 0, endIndex = 11)
        }

        @Test
        fun `capture group change coerces negative values to zero`() {
            // When: setting a negative capture group
            viewModel.onEvent(UiEvent.OnCaptureGroupChange(-2))

            // Then: the capture group is coerced to zero
            viewModel.uiState.value.captureGroup shouldBe 0
        }

        @Test
        fun `line number change coerces values below one up to one`() {
            // When: setting a line number of zero
            viewModel.onEvent(UiEvent.OnLineNumberChange(0))

            // Then: the line number is coerced to one
            viewModel.uiState.value.lineNumber shouldBe 1
        }

        @Test
        fun `take index change coerces negative values to zero`() {
            // When: setting a negative take index
            viewModel.onEvent(UiEvent.OnTakeIndexChange(-1))

            // Then: the take index is coerced to zero
            viewModel.uiState.value.takeIndex shouldBe 0
        }

        @Test
        fun `text between anchors updates trigger a preview`() = runTest(testDispatcher) {
            // Given: sample text containing a matching pair of anchors
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = createTestNotification(content = "Total: 100 USD end")))
            testDispatcher.scheduler.advanceUntilIdle()

            // When: setting both anchors
            viewModel.onEvent(UiEvent.OnStartAnchorChange("Total: "))
            viewModel.onEvent(UiEvent.OnEndAnchorChange(" end"))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the preview succeeds with the extracted value
            viewModel.uiState.value.previewResult shouldBe PreviewResult.Success(value = "100 USD", startIndex = 7, endIndex = 14)
        }

        @Test
        fun `regex pattern change triggers a preview`() = runTest(testDispatcher) {
            // Given: sample text and REGEX selected
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = createTestNotification(content = "Total: 100")))
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.REGEX))
            testDispatcher.scheduler.advanceUntilIdle()

            // When: setting a regex pattern that matches
            viewModel.onEvent(UiEvent.OnRegexPatternChange("\\d+"))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the preview reflects the matched value
            val result = viewModel.uiState.value.previewResult
            result.shouldBeInstanceOf<PreviewResult.Success>().value shouldBe "100"
        }

        @Test
        fun `after keyword change triggers a preview`() = runTest(testDispatcher) {
            // Given: sample text and TEXT_AFTER_KEYWORD selected
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = createTestNotification(content = "Total: 100")))
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.TEXT_AFTER_KEYWORD))
            testDispatcher.scheduler.advanceUntilIdle()

            // When: setting the keyword to search after
            viewModel.onEvent(UiEvent.OnAfterKeywordChange("Total:"))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the preview extracts the text after the keyword
            val result = viewModel.uiState.value.previewResult
            result.shouldBeInstanceOf<PreviewResult.Success>().value shouldBe "100"
        }

        @Test
        fun `before keyword change triggers a preview`() = runTest(testDispatcher) {
            // Given: sample text and TEXT_BEFORE_KEYWORD selected
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = createTestNotification(content = "100 Total")))
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.TEXT_BEFORE_KEYWORD))
            testDispatcher.scheduler.advanceUntilIdle()

            // When: setting the keyword to search before
            viewModel.onEvent(UiEvent.OnBeforeKeywordChange("Total"))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the preview extracts the text before the keyword
            val result = viewModel.uiState.value.previewResult
            result.shouldBeInstanceOf<PreviewResult.Success>().value shouldBe "100"
        }

        @Test
        fun `delimiter and take index changes trigger a preview`() = runTest(testDispatcher) {
            // Given: sample text and SPLIT_BY_DELIMITER selected
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = createTestNotification(content = "a,b,c")))
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SPLIT_BY_DELIMITER))
            testDispatcher.scheduler.advanceUntilIdle()

            // When: setting delimiter and take index
            viewModel.onEvent(UiEvent.OnDelimiterChange(","))
            viewModel.onEvent(UiEvent.OnTakeIndexChange(1))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the preview extracts the requested part
            val result = viewModel.uiState.value.previewResult
            result.shouldBeInstanceOf<PreviewResult.Success>().value shouldBe "b"
        }
    }

    @Nested
    inner class PreviewTests {

        @Test
        fun `preview stays None when sample text is empty`() = runTest(testDispatcher) {
            // Given: no sample text loaded

            // When: requesting a manual preview
            viewModel.onEvent(UiEvent.OnPreviewClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the preview result stays None
            viewModel.uiState.value.previewResult shouldBe PreviewResult.None
        }

        @Test
        fun `preview reports failure when extraction does not match`() = runTest(testDispatcher) {
            // Given: sample text that does not contain the configured anchors
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = createTestNotification(content = "no anchors here")))
            viewModel.onEvent(UiEvent.OnStartAnchorChange("START"))
            viewModel.onEvent(UiEvent.OnEndAnchorChange("END"))
            testDispatcher.scheduler.advanceUntilIdle()

            // When: requesting a manual preview
            viewModel.onEvent(UiEvent.OnPreviewClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the preview reports a failure and stops testing
            val state = viewModel.uiState.value
            state.previewResult.shouldBeInstanceOf<PreviewResult.Failure>().reason shouldBe UiText.StringResource(R.string.extraction_failure_start_anchor_not_found, arrayOf("START"))
            state.isTesting shouldBe false
        }
    }

    @Nested
    inner class SaveFieldTests {

        @Test
        fun `save with a blank field name reports a validation error and sends ShowError`() = runTest(testDispatcher) {
            // Given: the default state with a blank field name (the default TEXT_BETWEEN_ANCHORS method
            // also reports blank-anchor errors, which are unrelated to this assertion)
            viewModel.effect.test {
                // When: saving
                viewModel.onEvent(UiEvent.OnSaveClicked)
                testDispatcher.scheduler.advanceUntilIdle()

                // Then: a validation error is set and a ShowError effect is sent
                viewModel.uiState.value.validationErrors["fieldName"] shouldBe UiText.StringResource(R.string.error_field_name_required)
                awaitItem() shouldBe UiEffect.ShowError(UiText.StringResource(R.string.error_fix_validation))
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `save with a blank required anchor reports a validation error`() = runTest(testDispatcher) {
            // Given: a field name but blank anchors while TEXT_BETWEEN_ANCHORS is selected
            viewModel.onEvent(UiEvent.OnFieldNameChange("Amount"))
            testDispatcher.scheduler.advanceUntilIdle()

            // When: saving
            viewModel.onEvent(UiEvent.OnSaveClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: validation errors are reported for both anchors
            viewModel.uiState.value.validationErrors shouldBe mapOf(
                "startAnchor" to UiText.StringResource(R.string.error_start_anchor_required),
                "endAnchor" to UiText.StringResource(R.string.error_end_anchor_required),
            )
        }

        @Test
        fun `save with valid data sends ReturnWithField with the built field`() = runTest(testDispatcher) {
            // Given: a valid field name and satisfied anchors
            viewModel.onEvent(UiEvent.OnFieldNameChange("Amount"))
            viewModel.onEvent(UiEvent.OnStartAnchorChange("Total: "))
            viewModel.onEvent(UiEvent.OnEndAnchorChange(" end"))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.effect.test {
                // When: saving
                viewModel.onEvent(UiEvent.OnSaveClicked)
                testDispatcher.scheduler.advanceUntilIdle()

                // Then: a ReturnWithField effect carries the built field
                val effect = awaitItem()
                effect.shouldBeInstanceOf<UiEffect.ReturnWithField>().field.name shouldBe "Amount"
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `saving an edited field keeps its original id`() = runTest(testDispatcher) {
            // Given: an existing field loaded for editing
            val field = createTestField(
                id = "existing-field-id",
                name = "Amount",
                method = ExtractionMethod.TextBetweenAnchors(startAnchor = "Total: ", endAnchor = " end"),
            )
            viewModel.onEvent(UiEvent.Initialize(field = field, notification = null))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.effect.test {
                // When: saving without changing the identity
                viewModel.onEvent(UiEvent.OnSaveClicked)
                testDispatcher.scheduler.advanceUntilIdle()

                // Then: the returned field keeps the id, so its rule_fields row (and history) survives
                awaitItem().shouldBeInstanceOf<UiEffect.ReturnWithField>().field.id shouldBe "existing-field-id"
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `save still returns the field when the extraction test fails against the sample text`() = runTest(testDispatcher) {
            // Given: valid field name and anchors that do not match the (empty) sample text
            viewModel.onEvent(UiEvent.OnFieldNameChange("Amount"))
            viewModel.onEvent(UiEvent.OnStartAnchorChange("START"))
            viewModel.onEvent(UiEvent.OnEndAnchorChange("END"))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.effect.test {
                // When: saving despite the failing preview
                viewModel.onEvent(UiEvent.OnSaveClicked)
                testDispatcher.scheduler.advanceUntilIdle()

                // Then: the field is still returned (saving is allowed even if the test extraction fails)
                val effect = awaitItem()
                effect.shouldBeInstanceOf<UiEffect.ReturnWithField>().field.name shouldBe "Amount"
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Nested
    inner class MatchCaseTests {

        @Test
        fun `match case switch applies to keyword and anchor methods`() {
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.TEXT_AFTER_KEYWORD))
            viewModel.onEvent(UiEvent.OnAfterKeywordChange("Total"))
            viewModel.uiState.value.extractionMethod shouldBe ExtractionMethod.TextAfterKeyword("Total", null, ignoreCase = true)

            viewModel.onEvent(UiEvent.OnIgnoreCaseChange(false))
            viewModel.uiState.value.extractionMethod shouldBe ExtractionMethod.TextAfterKeyword("Total", null, ignoreCase = false)

            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.TEXT_BEFORE_KEYWORD))
            viewModel.onEvent(UiEvent.OnBeforeKeywordChange("EUR"))
            viewModel.uiState.value.extractionMethod shouldBe ExtractionMethod.TextBeforeKeyword("EUR", ignoreCase = false)

            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.TEXT_BETWEEN_ANCHORS))
            viewModel.onEvent(UiEvent.OnStartAnchorChange("a"))
            viewModel.onEvent(UiEvent.OnEndAnchorChange("b"))
            viewModel.uiState.value.extractionMethod shouldBe ExtractionMethod.TextBetweenAnchors("a", "b", ignoreCase = false)
        }

        @Test
        fun `editing loads the stored case flag`() {
            val field = createTestField(method = ExtractionMethod.TextBeforeKeyword("EUR", ignoreCase = false))

            viewModel.onEvent(UiEvent.Initialize(field = field, notification = null))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.ignoreCase shouldBe false
        }

        @Test
        fun `preview honours the switch`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = createTestNotification(content = "BALANCE: 99")))
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.TEXT_AFTER_KEYWORD))
            viewModel.onEvent(UiEvent.OnAfterKeywordChange("balance:"))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.previewResult.shouldBeInstanceOf<PreviewResult.Success>().value shouldBe "99"

            viewModel.onEvent(UiEvent.OnIgnoreCaseChange(false))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.previewResult.shouldBeInstanceOf<PreviewResult.Failure>()
        }
    }

    @Nested
    inner class ContainsTextTests {

        @Test
        fun `choosing contains text suggests Boolean until the type is touched`() {
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.CONTAINS_TEXT))
            viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.BOOLEAN

            viewModel.onEvent(UiEvent.OnFieldTypeChange(RuleField.FieldType.STRING))
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_DATE))
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.CONTAINS_TEXT))
            viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.STRING
        }

        @Test
        fun `comma-separated terms are trimmed and match case defaults off`() {
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.CONTAINS_TEXT))
            viewModel.onEvent(UiEvent.OnContainsTermsChange(" declined ,rejected,, "))

            viewModel.uiState.value.extractionMethod shouldBe
                ExtractionMethod.ContainsText(listOf("declined", "rejected"), ignoreCase = true)

            viewModel.onEvent(UiEvent.OnIgnoreCaseChange(false))
            viewModel.uiState.value.extractionMethod shouldBe
                ExtractionMethod.ContainsText(listOf("declined", "rejected"), ignoreCase = false)
        }

        @Test
        fun `preview shows true or false`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = createTestNotification(content = "Payment declined")))
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.CONTAINS_TEXT))
            viewModel.onEvent(UiEvent.OnContainsTermsChange("declined"))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.previewResult.shouldBeInstanceOf<PreviewResult.Success>().value shouldBe "true"

            viewModel.onEvent(UiEvent.OnContainsTermsChange("approved"))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.previewResult.shouldBeInstanceOf<PreviewResult.Success>().value shouldBe "false"
        }

        @Test
        fun `editing a contains text field loads its terms and case flag`() {
            val field = createTestField(
                fieldType = RuleField.FieldType.BOOLEAN,
                method = ExtractionMethod.ContainsText(listOf("a", "b"), ignoreCase = false),
            )

            viewModel.onEvent(UiEvent.Initialize(field = field, notification = null))
            testDispatcher.scheduler.advanceUntilIdle()

            val state = viewModel.uiState.value
            state.selectedMethodType shouldBe MethodType.CONTAINS_TEXT
            state.containsTerms shouldBe "a, b"
            state.ignoreCase shouldBe false
        }

        @Test
        fun `saving without terms is a validation error`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnFieldNameChange("Declined"))
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.CONTAINS_TEXT))
            viewModel.onEvent(UiEvent.OnSaveClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.validationErrors shouldBe
                mapOf("containsTerms" to UiText.StringResource(R.string.error_terms_required))
        }
    }

    @Nested
    inner class UnitTests {

        private fun edit(type: RuleField.FieldType, unit: String?) {
            viewModel.onEvent(
                UiEvent.Initialize(
                    field = createTestField(
                        id = "f1",
                        name = "Amount",
                        fieldType = type,
                        method = ExtractionMethod.SmartAmountDetection(),
                        defaultUnit = unit,
                    ),
                    notification = null,
                ),
            )
            testDispatcher.scheduler.advanceUntilIdle()
        }

        @Test
        fun `editing a currency field loads its unit and keeps type and id`() {
            edit(RuleField.FieldType.CURRENCY, "SEK")

            val state = viewModel.uiState.value
            state.unit shouldBe "SEK"
            state.supportsUnit shouldBe true
            state.extractionField.fieldType shouldBe RuleField.FieldType.CURRENCY
            state.extractionField.id shouldBe "f1"
            state.extractionField.defaultUnit shouldBe "SEK"
        }

        @Test
        fun `unit change is trimmed and uppercased for currency on the built field`() {
            edit(RuleField.FieldType.CURRENCY, null)

            viewModel.onEvent(UiEvent.OnUnitChange(" sek "))

            viewModel.uiState.value.unit shouldBe " sek "
            viewModel.uiState.value.extractionField.defaultUnit shouldBe "SEK"
        }

        @Test
        fun `number unit is kept as typed and blank becomes null`() {
            edit(RuleField.FieldType.NUMBER, null)

            viewModel.onEvent(UiEvent.OnUnitChange(" GB "))
            viewModel.uiState.value.extractionField.defaultUnit shouldBe "GB"

            viewModel.onEvent(UiEvent.OnUnitChange("   "))
            viewModel.uiState.value.extractionField.defaultUnit shouldBe null
        }

        @Test
        fun `string fields do not support a unit and never store one`() {
            edit(RuleField.FieldType.STRING, null)

            viewModel.onEvent(UiEvent.OnUnitChange("km"))

            viewModel.uiState.value.supportsUnit shouldBe false
            viewModel.uiState.value.extractionField.defaultUnit shouldBe null
        }

        @Test
        fun `initializing a new field resets the unit`() {
            edit(RuleField.FieldType.CURRENCY, "SEK")

            viewModel.onEvent(UiEvent.Initialize(field = null, notification = null))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.unit shouldBe ""
            viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.STRING
        }
    }

    @Nested
    inner class FieldTypePickerTests {

        private fun initNew() {
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = null))
            testDispatcher.scheduler.advanceUntilIdle()
        }

        private fun savedField(): RuleField {
            viewModel.onEvent(UiEvent.OnFieldNameChange("Amount"))
            viewModel.onEvent(UiEvent.OnStartAnchorChange("a"))
            viewModel.onEvent(UiEvent.OnEndAnchorChange("b"))
            testDispatcher.scheduler.advanceUntilIdle()
            return viewModel.uiState.value.extractionField
        }

        @Test
        fun `new field defaults to string and untouched type`() {
            initNew()

            viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.STRING
            viewModel.uiState.value.typeTouched shouldBe false
        }

        @Test
        fun `selecting a type updates state and the saved field carries it`() = runTest(testDispatcher) {
            initNew()
            viewModel.onEvent(UiEvent.OnFieldTypeChange(RuleField.FieldType.NUMBER))
            savedField()

            viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.NUMBER
            viewModel.uiState.value.typeTouched shouldBe true

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnSaveClicked)
                testDispatcher.scheduler.advanceUntilIdle()
                awaitItem().shouldBeInstanceOf<UiEffect.ReturnWithField>().field.fieldType shouldBe RuleField.FieldType.NUMBER
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `switching to a non numeric type drops the unit from the saved field`() {
            initNew()
            viewModel.onEvent(UiEvent.OnFieldTypeChange(RuleField.FieldType.NUMBER))
            viewModel.onEvent(UiEvent.OnUnitChange("km"))

            viewModel.onEvent(UiEvent.OnFieldTypeChange(RuleField.FieldType.DATE))

            viewModel.uiState.value.supportsUnit shouldBe false
            savedField().defaultUnit shouldBe null
        }

        @Test
        fun `switching between number and currency keeps the typed unit`() {
            initNew()
            viewModel.onEvent(UiEvent.OnFieldTypeChange(RuleField.FieldType.NUMBER))
            viewModel.onEvent(UiEvent.OnUnitChange("sek"))

            viewModel.onEvent(UiEvent.OnFieldTypeChange(RuleField.FieldType.CURRENCY))

            viewModel.uiState.value.unit shouldBe "sek"
            savedField().defaultUnit shouldBe "SEK"
        }

        @Test
        fun `editing preselects the stored type but does not pin it`() {
            viewModel.onEvent(
                UiEvent.Initialize(
                    field = createTestField(fieldType = RuleField.FieldType.STRING, method = ExtractionMethod.RegexPattern("x")),
                    notification = null,
                ),
            )
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.STRING
            viewModel.uiState.value.typeTouched shouldBe false

            // When: switching a field stuck on Text to Smart amount
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_AMOUNT))

            // Then: the type follows the method
            viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.CURRENCY
        }

        @Test
        fun `a type picked explicitly in this session survives later method changes`() {
            viewModel.onEvent(
                UiEvent.Initialize(
                    field = createTestField(fieldType = RuleField.FieldType.STRING, method = ExtractionMethod.RegexPattern("x")),
                    notification = null,
                ),
            )
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.onEvent(UiEvent.OnFieldTypeChange(RuleField.FieldType.BOOLEAN))
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_AMOUNT))

            viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.BOOLEAN
        }

        @Test
        fun `time code and manual methods leave the type unchanged`() {
            initNew()
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_AMOUNT))

            listOf(MethodType.SMART_TIME, MethodType.SMART_CODE, MethodType.REGEX, MethodType.LINE_EXTRACTION).forEach {
                viewModel.onEvent(UiEvent.OnMethodTypeChange(it))
                viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.CURRENCY
            }
        }

        @Test
        fun `smart methods suggest a type until the user picks one`() {
            initNew()

            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_AMOUNT))
            viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.CURRENCY

            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_DATE))
            viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.DATE

            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_NUMBER))
            viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.NUMBER

            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.CONTAINS_TEXT))
            viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.BOOLEAN
        }

        @Test
        fun `initialize maps smart number detection to SMART_NUMBER`() {
            viewModel.onEvent(
                UiEvent.Initialize(
                    field = createTestField(fieldType = RuleField.FieldType.NUMBER, method = ExtractionMethod.SmartNumberDetection()),
                    notification = null,
                ),
            )
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.selectedMethodType shouldBe MethodType.SMART_NUMBER
        }

        @Test
        fun `saving a lookahead regex shows the unsupported message and does not save`() {
            initNew()
            viewModel.onEvent(UiEvent.OnFieldNameChange("Code"))
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.REGEX))
            viewModel.onEvent(UiEvent.OnRegexPatternChange("foo(?=bar)"))

            viewModel.onEvent(UiEvent.OnSaveClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.validationErrors["regexPattern"] shouldBe UiText.StringResource(R.string.regex_error_unsupported)
        }

        @Test
        fun `smart time keeps the suggested type as STRING`() {
            initNew()

            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_TIME))

            viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.STRING
            viewModel.uiState.value.extractionField.method shouldBe ExtractionMethod.SmartTimeDetection()
        }

        @Test
        fun `initialize maps smart time detection to SMART_TIME and restores its occurrence`() {
            viewModel.onEvent(
                UiEvent.Initialize(
                    field = createTestField(method = ExtractionMethod.SmartTimeDetection(occurrence = -1)),
                    notification = null,
                ),
            )
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.selectedMethodType shouldBe MethodType.SMART_TIME
            viewModel.uiState.value.occurrence shouldBe -1
        }

        @Test
        fun `an explicitly picked type is not overridden by a smart method`() {
            initNew()
            viewModel.onEvent(UiEvent.OnFieldTypeChange(RuleField.FieldType.NUMBER))

            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_AMOUNT))

            viewModel.uiState.value.fieldType shouldBe RuleField.FieldType.NUMBER
        }
    }

    @Nested
    inner class OccurrenceTests {

        private fun init(text: String, method: ExtractionMethod = ExtractionMethod.SmartAmountDetection()) {
            viewModel.onEvent(
                UiEvent.Initialize(field = createTestField(method = method), notification = createTestNotification(content = text)),
            )
            testDispatcher.scheduler.advanceUntilIdle()
        }

        @Test
        fun `occurrence change rebuilds the method and updates the preview`() {
            init("Paid $45.00, cashback $2.25")
            viewModel.uiState.value.previewResult shouldBe PreviewResult.Success(value = "$45.00", startIndex = 5, endIndex = 11)

            viewModel.onEvent(UiEvent.OnOccurrenceChange(2))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.extractionField.method shouldBe ExtractionMethod.SmartAmountDetection(occurrence = 2)
            viewModel.uiState.value.previewResult shouldBe PreviewResult.Success(value = "$2.25", startIndex = 22, endIndex = 27)
        }

        @Test
        fun `occurrence applies to smart date and smart number as well`() {
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_DATE))
            viewModel.onEvent(UiEvent.OnOccurrenceChange(-1))
            viewModel.uiState.value.extractionField.method shouldBe ExtractionMethod.SmartDateDetection(occurrence = -1)

            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_NUMBER))
            viewModel.uiState.value.extractionField.method shouldBe ExtractionMethod.SmartNumberDetection(occurrence = -1)

            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_TIME))
            viewModel.uiState.value.extractionField.method shouldBe ExtractionMethod.SmartTimeDetection(occurrence = -1)
        }

        @Test
        fun `editing a field restores its occurrence`() {
            init("x", ExtractionMethod.SmartDateDetection(occurrence = 3))

            viewModel.uiState.value.occurrence shouldBe 3
        }

        @Test
        fun `an out-of-range occurrence shows a failed preview`() {
            init("Paid $45.00")

            viewModel.onEvent(UiEvent.OnOccurrenceChange(3))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.previewResult.shouldBeInstanceOf<PreviewResult.Failure>()
        }

        @Test
        fun `smart code ignores the occurrence`() {
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_CODE))
            viewModel.onEvent(UiEvent.OnOccurrenceChange(2))

            viewModel.uiState.value.extractionField.method shouldBe ExtractionMethod.SmartCodeDetection
        }
    }

    @Nested
    inner class MiscellaneousEventTests {

        @Test
        fun `cancel clicked sends CancelAndReturn effect`() = runTest(testDispatcher) {
            viewModel.effect.test {
                // When: cancelling
                viewModel.onEvent(UiEvent.OnCancelClicked)
                testDispatcher.scheduler.advanceUntilIdle()

                // Then: a CancelAndReturn effect is sent
                awaitItem() shouldBe UiEffect.CancelAndReturn
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `dismiss error clears the error`() {
            // Given: no direct way to set an error from events, verify dismiss is a no-op safe call
            // When: dismissing the error
            viewModel.onEvent(UiEvent.OnDismissError)

            // Then: the error stays null
            viewModel.uiState.value.error shouldBe null
        }
    }

    @Nested
    inner class SourceTests {

        private val notification = createTestNotification(title = "Paid 50 USD", content = "Paid 70 USD")

        @Test
        fun `a new field defaults to the content source`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = notification))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.source shouldBe ExtractionSource.CONTENT
            viewModel.uiState.value.sampleText shouldBe "Paid 70 USD"
        }

        @Test
        fun `editing a field preselects its source and samples that text`() = runTest(testDispatcher) {
            val field = createTestField(method = ExtractionMethod.SmartAmountDetection(), source = ExtractionSource.TITLE)

            viewModel.onEvent(UiEvent.Initialize(field = field, notification = notification))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.source shouldBe ExtractionSource.TITLE
            viewModel.uiState.value.sampleText shouldBe "Paid 50 USD"
        }

        @Test
        fun `changing the source recomputes the sample text and re-runs the preview`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = notification))
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_AMOUNT))
            testDispatcher.scheduler.advanceUntilIdle()
            (viewModel.uiState.value.previewResult as PreviewResult.Success).value shouldBe "70 USD"

            viewModel.onEvent(UiEvent.OnSourceChange(ExtractionSource.TITLE))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.sampleText shouldBe "Paid 50 USD"
            (viewModel.uiState.value.previewResult as PreviewResult.Success).value shouldBe "50 USD"

            viewModel.onEvent(UiEvent.OnSourceChange(ExtractionSource.TITLE_AND_CONTENT))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.sampleText shouldBe "Paid 50 USD\nPaid 70 USD"
        }

        @Test
        fun `the saved field carries the chosen source`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.Initialize(field = null, notification = notification))
            viewModel.onEvent(UiEvent.OnFieldNameChange("Amount"))
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.SMART_AMOUNT))
            viewModel.onEvent(UiEvent.OnSourceChange(ExtractionSource.TITLE_AND_CONTENT))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.extractionField.source shouldBe ExtractionSource.TITLE_AND_CONTENT
        }
    }

    @Nested
    inner class RecreationTests {

        private val init = UiEvent.Initialize(field = null, notification = null)

        @Test
        fun `repeating initialize with the same arguments keeps the edits`() {
            viewModel.onEvent(init)
            viewModel.onEvent(UiEvent.OnFieldNameChange("Amount"))

            viewModel.onEvent(init)

            viewModel.uiState.value.fieldName shouldBe "Amount"
        }

        @Test
        fun `initialize after dismiss starts from defaults again`() {
            viewModel.onEvent(init)
            viewModel.onEvent(UiEvent.OnFieldNameChange("Amount"))
            viewModel.onEvent(UiEvent.OnSheetDismissed)

            viewModel.onEvent(init)

            viewModel.uiState.value.fieldName shouldBe ""
        }

        @Test
        fun `initialize after cancel starts from defaults again`() {
            viewModel.onEvent(init)
            viewModel.onEvent(UiEvent.OnFieldNameChange("Amount"))
            viewModel.onEvent(UiEvent.OnCancelClicked)

            viewModel.onEvent(init)

            viewModel.uiState.value.fieldName shouldBe ""
        }

        @Test
        fun `initialize after a successful save starts from defaults again`() {
            viewModel.onEvent(init)
            viewModel.onEvent(UiEvent.OnFieldNameChange("Amount"))
            viewModel.onEvent(UiEvent.OnMethodTypeChange(MethodType.CONTAINS_TEXT))
            viewModel.onEvent(UiEvent.OnContainsTermsChange("paid"))
            viewModel.onEvent(UiEvent.OnSaveClicked)

            viewModel.onEvent(init)

            viewModel.uiState.value.fieldName shouldBe ""
        }
    }
}
