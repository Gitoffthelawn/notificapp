package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import app.cash.turbine.test
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.extraction.RuleEngine
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.NotificationKind
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.ValueComparator
import dev.gaferneira.notificapp.domain.model.ValueDetector
import dev.gaferneira.notificapp.features.ruleeditor.contract.MatchingLogicContract.ConditionType
import dev.gaferneira.notificapp.features.ruleeditor.contract.MatchingLogicContract.MatchPreview
import dev.gaferneira.notificapp.features.ruleeditor.contract.MatchingLogicContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.MatchingLogicContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.MatchingLogicContract.UiState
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
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class MatchingLogicViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var viewModel: MatchingLogicViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        viewModel = MatchingLogicViewModel(RuleEngine())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Nested
    inner class InitForEditTests {

        @Test
        fun `hydrates state from a ContentMatchCondition and switches to EDIT mode`() {
            val condition = RuleCondition.ContentMatchCondition(
                id = "cond-1",
                condition = MatchingCondition.TITLE,
                operator = MatchingOperator.EQUALS,
                values = listOf("Payment received"),
            )

            viewModel.onEvent(UiEvent.InitForEdit(condition))

            val state = viewModel.uiState.value
            state.mode shouldBe UiState.Mode.EDIT
            state.conditionType shouldBe ConditionType.CONTENT
            state.matchingCondition shouldBe MatchingCondition.TITLE
            state.matchingOperator shouldBe MatchingOperator.EQUALS
            state.matchingValues shouldBe listOf("Payment received")
            state.validationError shouldBe null
        }

        @Test
        fun `hydrates the case sensitivity of a ContentMatchCondition`() {
            val condition = RuleCondition.ContentMatchCondition(
                id = "cond-1",
                condition = MatchingCondition.TEXT_CONTENT,
                operator = MatchingOperator.CONTAINS,
                values = listOf("OTP"),
                ignoreCase = false,
            )

            viewModel.onEvent(UiEvent.InitForEdit(condition))

            viewModel.uiState.value.matchingIgnoreCase shouldBe false
        }

        @Test
        fun `hydrates the negate flag of a ContentMatchCondition`() {
            viewModel.onEvent(
                UiEvent.InitForEdit(
                    RuleCondition.ContentMatchCondition("c", MatchingCondition.TEXT_CONTENT, MatchingOperator.CONTAINS, listOf("x"), negate = true),
                ),
            )

            viewModel.uiState.value.matchingNegate shouldBe true
        }

        @Test
        fun `hydrates state from a DayOfWeekCondition and switches to EDIT mode`() {
            val condition = RuleCondition.DayOfWeekCondition(id = "cond-1", days = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))

            viewModel.onEvent(UiEvent.InitForEdit(condition))

            val state = viewModel.uiState.value
            state.mode shouldBe UiState.Mode.EDIT
            state.conditionType shouldBe ConditionType.DAY_OF_WEEK
            state.selectedDays shouldBe setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        }

        @Test
        fun `hydrates state from a NotificationKindCondition and switches to EDIT mode`() {
            val condition = RuleCondition.NotificationKindCondition(id = "cond-1", kinds = setOf(NotificationKind.CALL))

            viewModel.onEvent(UiEvent.InitForEdit(condition))

            val state = viewModel.uiState.value
            state.mode shouldBe UiState.Mode.EDIT
            state.conditionType shouldBe ConditionType.NOTIFICATION_KIND
            state.selectedKinds shouldBe setOf(NotificationKind.CALL)
        }

        @Test
        fun `hydrates state from a TimeRangeCondition and switches to EDIT mode`() {
            val condition = RuleCondition.TimeRangeCondition(id = "cond-1", start = LocalTime.of(22, 0), end = LocalTime.of(6, 0))

            viewModel.onEvent(UiEvent.InitForEdit(condition))

            val state = viewModel.uiState.value
            state.mode shouldBe UiState.Mode.EDIT
            state.conditionType shouldBe ConditionType.TIME_RANGE
            state.startTime shouldBe LocalTime.of(22, 0)
            state.endTime shouldBe LocalTime.of(6, 0)
        }
    }

    @Nested
    inner class FieldUpdateTests {

        @Test
        fun `changing the condition type switches the active family`() {
            viewModel.onEvent(UiEvent.OnConditionTypeChange(ConditionType.DAY_OF_WEEK))

            viewModel.uiState.value.conditionType shouldBe ConditionType.DAY_OF_WEEK
        }

        @Test
        fun `updating the matching condition replaces it in state`() {
            viewModel.onEvent(UiEvent.OnMatchingConditionChange(MatchingCondition.APP_NAME))

            viewModel.uiState.value.matchingCondition shouldBe MatchingCondition.APP_NAME
        }

        @Test
        fun `updating the matching operator replaces it in state`() {
            viewModel.onEvent(UiEvent.OnMatchingOperatorChange(MatchingOperator.REGEX_MATCH))

            viewModel.uiState.value.matchingOperator shouldBe MatchingOperator.REGEX_MATCH
        }

        @Test
        fun `updating the matching value replaces it and clears any validation error`() {
            viewModel.onEvent(UiEvent.OnMatchingValueChange(""))
            viewModel.onEvent(UiEvent.OnConfirm)
            viewModel.uiState.value.validationError shouldBe UiText.StringResource(R.string.matching_logic_error_value_required)

            viewModel.onEvent(UiEvent.OnMatchingValueChange("purchase"))

            val state = viewModel.uiState.value
            state.matchingValue shouldBe "purchase"
            state.validationError shouldBe null
        }

        @Test
        fun `toggling a day adds it, toggling again removes it`() {
            viewModel.onEvent(UiEvent.OnDayToggled(DayOfWeek.MONDAY))
            viewModel.uiState.value.selectedDays shouldBe setOf(DayOfWeek.MONDAY)

            viewModel.onEvent(UiEvent.OnDayToggled(DayOfWeek.MONDAY))
            viewModel.uiState.value.selectedDays shouldBe emptySet()
        }

        @Test
        fun `updating start and end time replaces them in state`() {
            viewModel.onEvent(UiEvent.OnStartTimeChange(LocalTime.of(22, 0)))
            viewModel.onEvent(UiEvent.OnEndTimeChange(LocalTime.of(6, 0)))

            val state = viewModel.uiState.value
            state.startTime shouldBe LocalTime.of(22, 0)
            state.endTime shouldBe LocalTime.of(6, 0)
        }

        @Test
        fun `OnClearError resets only the validation error`() {
            viewModel.onEvent(UiEvent.OnConfirm)
            viewModel.uiState.value.validationError shouldBe UiText.StringResource(R.string.matching_logic_error_value_required)

            viewModel.onEvent(UiEvent.OnClearError)

            viewModel.uiState.value.validationError shouldBe null
        }
    }

    @Nested
    inner class ConfirmTests {

        @Test
        fun `confirm CONTENT with a blank value sets a validation error and emits ShowError without dismissing`() = runTest(testDispatcher) {
            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem() shouldBe UiEffect.ShowError(UiText.StringResource(R.string.matching_logic_error_value_required))
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.uiState.value.validationError shouldBe UiText.StringResource(R.string.matching_logic_error_value_required)
        }

        @Test
        fun `confirm CONTENT in ADD mode emits ConditionCreated with a fresh id, then Dismiss`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnMatchingValueChange("purchase"))

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()

                val created = awaitItem()
                val condition = created.shouldBeInstanceOf<UiEffect.ConditionCreated>().condition
                condition.shouldBeInstanceOf<RuleCondition.ContentMatchCondition>().values shouldBe listOf("purchase")
                awaitItem() shouldBe UiEffect.Dismiss
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `confirm CONTENT trims the value and carries the case sensitivity`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnMatchingValueChange("  Verification code \n"))
            viewModel.onEvent(UiEvent.OnIgnoreCaseChange(false))

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()

                val condition = awaitItem().shouldBeInstanceOf<UiEffect.ConditionCreated>().condition
                    .shouldBeInstanceOf<RuleCondition.ContentMatchCondition>()
                condition.values shouldBe listOf("Verification code")
                condition.ignoreCase shouldBe false
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `adding values builds a list, ignoring blanks and duplicates, and clears the input`() {
            viewModel.onEvent(UiEvent.OnMatchingValueChange("shipped"))
            viewModel.onEvent(UiEvent.OnAddMatchingValue)
            viewModel.onEvent(UiEvent.OnMatchingValueChange("  "))
            viewModel.onEvent(UiEvent.OnAddMatchingValue)
            viewModel.onEvent(UiEvent.OnMatchingValueChange(" out for delivery "))
            viewModel.onEvent(UiEvent.OnAddMatchingValue)
            viewModel.onEvent(UiEvent.OnMatchingValueChange("shipped"))
            viewModel.onEvent(UiEvent.OnAddMatchingValue)

            val state = viewModel.uiState.value
            state.matchingValues shouldBe listOf("shipped", "out for delivery")
            state.matchingValue shouldBe ""
        }

        @Test
        fun `removing a value drops it from the list`() {
            listOf("a", "b", "c").forEach {
                viewModel.onEvent(UiEvent.OnMatchingValueChange(it))
                viewModel.onEvent(UiEvent.OnAddMatchingValue)
            }

            viewModel.onEvent(UiEvent.OnRemoveMatchingValue(1))

            viewModel.uiState.value.matchingValues shouldBe listOf("a", "c")
        }

        @Test
        fun `an invalid regex is not added to the values`() {
            viewModel.onEvent(UiEvent.OnMatchingOperatorChange(MatchingOperator.REGEX_MATCH))
            viewModel.onEvent(UiEvent.OnMatchingValueChange("(unclosed"))
            viewModel.onEvent(UiEvent.OnAddMatchingValue)

            viewModel.uiState.value.matchingValues shouldBe emptyList()
            viewModel.uiState.value.validationError shouldBe UiText.StringResource(R.string.matching_logic_error_regex_invalid)
        }

        @Test
        fun `confirm carries the added values plus the text still being typed`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnMatchingValueChange("delivered"))
            viewModel.onEvent(UiEvent.OnAddMatchingValue)
            viewModel.onEvent(UiEvent.OnMatchingValueChange("shipped"))

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem().shouldBeInstanceOf<UiEffect.ConditionCreated>().condition
                    .shouldBeInstanceOf<RuleCondition.ContentMatchCondition>().values shouldBe listOf("delivered", "shipped")
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `confirm CONTENT carries the negate switch`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnMatchingValueChange("spam"))
            viewModel.onEvent(UiEvent.OnMatchingOperatorChange(MatchingOperator.CONTAINS, negate = true))

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem().shouldBeInstanceOf<UiEffect.ConditionCreated>().condition
                    .shouldBeInstanceOf<RuleCondition.ContentMatchCondition>().negate shouldBe true
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `confirm CONTENT with an invalid regex shows an inline error and does not save`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnMatchingOperatorChange(MatchingOperator.REGEX_MATCH))
            viewModel.onEvent(UiEvent.OnMatchingValueChange("(unclosed"))

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem() shouldBe UiEffect.ShowError(UiText.StringResource(R.string.matching_logic_error_regex_invalid))
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.uiState.value.validationError shouldBe UiText.StringResource(R.string.matching_logic_error_regex_invalid)
        }

        @Test
        fun `typing a lookahead regex shows the unsupported message`() {
            viewModel.onEvent(UiEvent.OnMatchingOperatorChange(MatchingOperator.REGEX_MATCH))

            viewModel.onEvent(UiEvent.OnMatchingValueChange("foo(?=bar)"))

            viewModel.uiState.value.validationError shouldBe UiText.StringResource(R.string.regex_error_unsupported)
        }

        @Test
        fun `typing an invalid regex flags it immediately and a valid one clears it`() {
            viewModel.onEvent(UiEvent.OnMatchingOperatorChange(MatchingOperator.REGEX_MATCH))

            viewModel.onEvent(UiEvent.OnMatchingValueChange("(unclosed"))
            viewModel.uiState.value.validationError shouldBe UiText.StringResource(R.string.matching_logic_error_regex_invalid)

            viewModel.onEvent(UiEvent.OnMatchingValueChange("(closed)"))
            viewModel.uiState.value.validationError shouldBe null
        }

        @Test
        fun `a regex-looking value is not validated for a non-regex operator`() {
            viewModel.onEvent(UiEvent.OnMatchingValueChange("(unclosed"))

            viewModel.uiState.value.validationError shouldBe null
        }

        @Test
        fun `confirm CONTENT in EDIT mode emits ConditionUpdated with the original id, then Dismiss`() = runTest(testDispatcher) {
            val original = RuleCondition.ContentMatchCondition(
                id = "cond-1",
                condition = MatchingCondition.TITLE,
                operator = MatchingOperator.EQUALS,
                values = listOf("old value"),
            )
            viewModel.onEvent(UiEvent.InitForEdit(original))
            viewModel.onEvent(UiEvent.OnMatchingValueChange("new value"))

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()

                val updated = awaitItem().shouldBeInstanceOf<UiEffect.ConditionUpdated>()
                updated.conditionId shouldBe "cond-1"
                updated.condition.shouldBeInstanceOf<RuleCondition.ContentMatchCondition>().values shouldBe listOf("old value", "new value")
                awaitItem() shouldBe UiEffect.Dismiss
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `confirm DAY_OF_WEEK with no selected days sets a validation error and emits ShowError without dismissing`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnConditionTypeChange(ConditionType.DAY_OF_WEEK))

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem() shouldBe UiEffect.ShowError(UiText.StringResource(R.string.matching_logic_error_days_required))
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `confirm DAY_OF_WEEK with selected days emits ConditionCreated carrying them`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnConditionTypeChange(ConditionType.DAY_OF_WEEK))
            viewModel.onEvent(UiEvent.OnDayToggled(DayOfWeek.MONDAY))
            viewModel.onEvent(UiEvent.OnDayToggled(DayOfWeek.TUESDAY))

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()

                val created = awaitItem().shouldBeInstanceOf<UiEffect.ConditionCreated>().condition
                created.shouldBeInstanceOf<RuleCondition.DayOfWeekCondition>().days shouldBe setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)
                awaitItem() shouldBe UiEffect.Dismiss
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `confirm NOTIFICATION_KIND with no selected kind sets a validation error without dismissing`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnConditionTypeChange(ConditionType.NOTIFICATION_KIND))

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem() shouldBe UiEffect.ShowError(UiText.StringResource(R.string.matching_logic_error_kinds_required))
                expectNoEvents()
            }
            viewModel.uiState.value.validationError shouldBe UiText.StringResource(R.string.matching_logic_error_kinds_required)
        }

        @Test
        fun `confirm NOTIFICATION_KIND carries the toggled kinds`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnConditionTypeChange(ConditionType.NOTIFICATION_KIND))
            viewModel.onEvent(UiEvent.OnKindToggled(NotificationKind.MESSAGE))
            viewModel.onEvent(UiEvent.OnKindToggled(NotificationKind.CALL))
            viewModel.onEvent(UiEvent.OnKindToggled(NotificationKind.CALL))

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()

                val created = awaitItem().shouldBeInstanceOf<UiEffect.ConditionCreated>().condition
                created.shouldBeInstanceOf<RuleCondition.NotificationKindCondition>().kinds shouldBe setOf(NotificationKind.MESSAGE)
                awaitItem() shouldBe UiEffect.Dismiss
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `confirm TIME_RANGE always succeeds, even with default start and end`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnConditionTypeChange(ConditionType.TIME_RANGE))

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()

                val created = awaitItem().shouldBeInstanceOf<UiEffect.ConditionCreated>().condition
                created.shouldBeInstanceOf<RuleCondition.TimeRangeCondition>()
                awaitItem() shouldBe UiEffect.Dismiss
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Nested
    inner class MatchPreviewTests {

        private val sample = createTestNotification(title = "Order shipped", content = "Total: 150 kr")

        private fun withSample() = viewModel.onEvent(UiEvent.OnSampleNotificationChange(sample))

        private fun type(text: String) = viewModel.onEvent(UiEvent.OnMatchingValueChange(text))

        private val preview get() = viewModel.uiState.value.matchPreview

        @Test
        fun `there is no preview without a sample notification`() {
            type("shipped")

            preview shouldBe null
        }

        @Test
        fun `there is no preview until a value is entered`() {
            withSample()

            preview shouldBe null
        }

        @Test
        fun `a typed value found in title or content matches and updates as the text changes`() {
            withSample()
            type("shipped")
            preview shouldBe MatchPreview.MATCHES

            type("delayed")
            preview shouldBe MatchPreview.DOES_NOT_MATCH
        }

        @Test
        fun `an excluding operator inverts the preview`() {
            withSample()
            type("shipped")
            viewModel.onEvent(UiEvent.OnMatchingOperatorChange(MatchingOperator.CONTAINS, negate = true))

            preview shouldBe MatchPreview.DOES_NOT_MATCH
        }

        @Test
        fun `look in is respected`() {
            withSample()
            type("kr")
            viewModel.onEvent(UiEvent.OnMatchingConditionChange(MatchingCondition.TITLE))

            preview shouldBe MatchPreview.DOES_NOT_MATCH
        }

        @Test
        fun `added values and the typed draft all count`() {
            withSample()
            type("delayed")
            viewModel.onEvent(UiEvent.OnAddMatchingValue)
            type("shipped")

            preview shouldBe MatchPreview.MATCHES
        }

        @Test
        fun `an invalid regex hides the preview`() {
            withSample()
            viewModel.onEvent(UiEvent.OnMatchingOperatorChange(MatchingOperator.REGEX_MATCH))
            type("(unclosed")

            preview shouldBe null
        }

        @Test
        fun `a day condition is checked against the day the sample arrived`() {
            val arrival = LocalDateTime.of(2026, 7, 6, 10, 0) // a Monday
            viewModel.onEvent(
                UiEvent.OnSampleNotificationChange(
                    createTestNotification(timestamp = arrival.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()),
                ),
            )
            viewModel.onEvent(UiEvent.OnConditionTypeChange(ConditionType.DAY_OF_WEEK))
            preview shouldBe null

            viewModel.onEvent(UiEvent.OnDayToggled(DayOfWeek.MONDAY))
            preview shouldBe MatchPreview.MATCHES

            viewModel.onEvent(UiEvent.OnDayToggled(DayOfWeek.MONDAY))
            viewModel.onEvent(UiEvent.OnDayToggled(DayOfWeek.FRIDAY))
            preview shouldBe MatchPreview.DOES_NOT_MATCH
        }

        @Test
        fun `a time range is checked against the time the sample arrived`() {
            val arrival = LocalDateTime.of(2026, 7, 6, 10, 30)
            viewModel.onEvent(
                UiEvent.OnSampleNotificationChange(
                    createTestNotification(timestamp = arrival.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()),
                ),
            )
            viewModel.onEvent(UiEvent.OnConditionTypeChange(ConditionType.TIME_RANGE))

            preview shouldBe MatchPreview.MATCHES // default 09:00-17:00

            viewModel.onEvent(UiEvent.OnStartTimeChange(LocalTime.of(18, 0)))
            viewModel.onEvent(UiEvent.OnEndTimeChange(LocalTime.of(19, 0)))
            preview shouldBe MatchPreview.DOES_NOT_MATCH
        }

        @Test
        fun `an extracted value condition extracts the field from the sample and compares it`() {
            val amount = createTestField(
                id = "amount",
                fieldType = RuleField.FieldType.NUMBER,
                method = RuleField.ExtractionMethod.TextAfterKeyword(keyword = "Total: "),
            )
            viewModel.onEvent(UiEvent.OnAvailableFieldsChange(listOf(amount)))
            withSample()
            viewModel.onEvent(UiEvent.OnConditionTypeChange(ConditionType.EXTRACTED_VALUE))
            viewModel.onEvent(UiEvent.OnExtractedComparatorChange(ValueComparator.GREATER_THAN))
            viewModel.onEvent(UiEvent.OnExtractedValueChange("100"))
            preview shouldBe MatchPreview.MATCHES

            viewModel.onEvent(UiEvent.OnExtractedValueChange("500"))
            preview shouldBe MatchPreview.DOES_NOT_MATCH
        }

        @Test
        fun `an extracted value condition with an unparseable operand hides the preview`() {
            val amount = createTestField(id = "amount", fieldType = RuleField.FieldType.NUMBER, method = RuleField.ExtractionMethod.TextAfterKeyword(keyword = "Total: "))
            viewModel.onEvent(UiEvent.OnAvailableFieldsChange(listOf(amount)))
            withSample()
            viewModel.onEvent(UiEvent.OnConditionTypeChange(ConditionType.EXTRACTED_VALUE))
            viewModel.onEvent(UiEvent.OnExtractedComparatorChange(ValueComparator.GREATER_THAN))
            viewModel.onEvent(UiEvent.OnExtractedValueChange("abc"))

            preview shouldBe null
        }

        @Test
        fun `removing the sample hides the preview`() {
            withSample()
            type("shipped")
            viewModel.onEvent(UiEvent.OnSampleNotificationChange(null))

            preview shouldBe null
        }
    }

    @Nested
    inner class ValueListTests {

        private fun add(text: String) {
            viewModel.onEvent(UiEvent.OnMatchingValueChange(text))
            viewModel.onEvent(UiEvent.OnAddMatchingValue)
        }

        @Test
        fun `a duplicate value differing only by case is ignored while ignoring case`() {
            add("Shipped")
            add("shipped")

            viewModel.uiState.value.matchingValues shouldBe listOf("Shipped")
            viewModel.uiState.value.matchingValue shouldBe ""
        }

        @Test
        fun `values differing by case are both kept when matching case`() {
            viewModel.onEvent(UiEvent.OnIgnoreCaseChange(false))
            add("Shipped")
            add("shipped")

            viewModel.uiState.value.matchingValues shouldBe listOf("Shipped", "shipped")
        }

        @Test
        fun `a typed draft that duplicates an added value is not saved twice`() = runTest(testDispatcher) {
            add("Shipped")
            viewModel.onEvent(UiEvent.OnMatchingValueChange("SHIPPED"))

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem().shouldBeInstanceOf<UiEffect.ConditionCreated>().condition
                    .shouldBeInstanceOf<RuleCondition.ContentMatchCondition>().values shouldBe listOf("Shipped")
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Nested
    inner class DefaultsTests {

        @Test
        fun `a new content condition looks in title or content`() {
            viewModel.uiState.value.matchingCondition shouldBe MatchingCondition.TITLE_OR_CONTENT
        }

        @Test
        fun `a new content condition contains the word, not negated`() {
            viewModel.uiState.value.matchingOperator shouldBe MatchingOperator.CONTAINS_WORD
            viewModel.uiState.value.matchingNegate shouldBe false
        }

        @Test
        fun `picking an excluding operator sets operator and negate together`() {
            viewModel.onEvent(UiEvent.OnMatchingOperatorChange(MatchingOperator.STARTS_WITH, negate = true))

            viewModel.uiState.value.matchingOperator shouldBe MatchingOperator.STARTS_WITH
            viewModel.uiState.value.matchingNegate shouldBe true
        }

        @Test
        fun `picking a plain operator clears a previous negate`() {
            viewModel.onEvent(UiEvent.OnMatchingOperatorChange(MatchingOperator.CONTAINS, negate = true))
            viewModel.onEvent(UiEvent.OnMatchingOperatorChange(MatchingOperator.EQUALS))

            viewModel.uiState.value.matchingNegate shouldBe false
        }
    }

    @Nested
    inner class DismissTests {

        @Test
        fun `dismiss resets state to defaults and emits Dismiss`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnMatchingValueChange("purchase"))

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnDismiss)
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem() shouldBe UiEffect.Dismiss
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.uiState.value shouldBe UiState()
        }

        @Test
        fun `dismiss after editing clears the tracked editing id, so a later confirm creates instead of updates`() = runTest(testDispatcher) {
            val original = RuleCondition.ContentMatchCondition(id = "cond-1", condition = MatchingCondition.TITLE, operator = MatchingOperator.EQUALS, values = listOf("old"))
            viewModel.onEvent(UiEvent.InitForEdit(original))

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnDismiss)
                testDispatcher.scheduler.advanceUntilIdle()
                awaitItem() shouldBe UiEffect.Dismiss
                cancelAndIgnoreRemainingEvents()
            }

            viewModel.onEvent(UiEvent.OnMatchingValueChange("fresh"))
            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem().shouldBeInstanceOf<UiEffect.ConditionCreated>()
                awaitItem() shouldBe UiEffect.Dismiss
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Nested
    inner class ExtractedValueTests {

        private val amount = createTestField(
            id = "f-amount",
            name = "Amount",
            fieldType = RuleField.FieldType.CURRENCY,
            method = RuleField.ExtractionMethod.SmartAmountDetection(),
        )
        private val delivery = createTestField(
            id = "f-date",
            name = "Delivery",
            fieldType = RuleField.FieldType.DATE,
            method = RuleField.ExtractionMethod.SmartDateDetection(),
        )

        private fun startExtracted() {
            viewModel.onEvent(UiEvent.OnAvailableFieldsChange(listOf(amount, delivery)))
            viewModel.onEvent(UiEvent.OnConditionTypeChange(ConditionType.EXTRACTED_VALUE))
        }

        private suspend fun confirmedCondition(): RuleCondition? {
            var created: RuleCondition? = null
            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()
                val first = awaitItem()
                if (first is UiEffect.ConditionCreated) created = first.condition
                cancelAndIgnoreRemainingEvents()
            }
            return created
        }

        @Test
        fun `a new condition starts on the first field with its first comparator`() {
            startExtracted()

            val state = viewModel.uiState.value
            state.extractedFieldId shouldBe "f-amount"
            state.extractedComparator shouldBe ValueComparator.GREATER_THAN
        }

        @Test
        fun `switching to a field of another type resets an incompatible comparator and the operand`() {
            startExtracted()
            viewModel.onEvent(UiEvent.OnExtractedValueChange("500"))

            viewModel.onEvent(UiEvent.OnExtractedFieldChange("f-date"))

            val state = viewModel.uiState.value
            state.extractedComparator shouldBe ValueComparator.IS_TODAY
            state.extractedValue shouldBe ""
        }

        @Test
        fun `confirm builds an extracted value condition with a trimmed number`() = runTest(testDispatcher) {
            startExtracted()
            viewModel.onEvent(UiEvent.OnExtractedValueChange(" 500 "))
            viewModel.onEvent(UiEvent.OnExtractedNegateChange(true))

            val condition = confirmedCondition().shouldBeInstanceOf<RuleCondition.ExtractedValueCondition>()

            condition.fieldId shouldBe "f-amount"
            condition.comparator shouldBe ValueComparator.GREATER_THAN
            condition.value shouldBe "500"
            condition.negate shouldBe true
        }

        @Test
        fun `a comparator without an operand saves with an empty value`() = runTest(testDispatcher) {
            startExtracted()
            viewModel.onEvent(UiEvent.OnExtractedFieldChange("f-date"))

            val condition = confirmedCondition().shouldBeInstanceOf<RuleCondition.ExtractedValueCondition>()

            condition.comparator shouldBe ValueComparator.IS_TODAY
            condition.value shouldBe ""
        }

        @Test
        fun `a non-numeric operand is rejected for a numeric comparison`() = runTest(testDispatcher) {
            startExtracted()
            viewModel.onEvent(UiEvent.OnExtractedValueChange("lots"))

            confirmedCondition() shouldBe null

            viewModel.uiState.value.validationError shouldBe UiText.StringResource(R.string.matching_logic_error_number_required)
        }

        @Test
        fun `a date comparison needs an ISO date`() = runTest(testDispatcher) {
            startExtracted()
            viewModel.onEvent(UiEvent.OnExtractedFieldChange("f-date"))
            viewModel.onEvent(UiEvent.OnExtractedComparatorChange(ValueComparator.AFTER))

            confirmedCondition() shouldBe null
            viewModel.uiState.value.validationError shouldBe UiText.StringResource(R.string.matching_logic_error_date_required)

            viewModel.onEvent(UiEvent.OnExtractedValueChange("2026-07-06"))
            confirmedCondition().shouldBeInstanceOf<RuleCondition.ExtractedValueCondition>().value shouldBe "2026-07-06"
        }

        @Test
        fun `editing hydrates the condition and keeps it when the field list arrives afterwards`() {
            val original = RuleCondition.ExtractedValueCondition("ev", "f-date", ValueComparator.BEFORE, "2026-08-01", negate = true)

            viewModel.onEvent(UiEvent.InitForEdit(original))
            viewModel.onEvent(UiEvent.OnAvailableFieldsChange(listOf(amount, delivery)))

            val state = viewModel.uiState.value
            state.conditionType shouldBe ConditionType.EXTRACTED_VALUE
            state.extractedFieldId shouldBe "f-date"
            state.extractedComparator shouldBe ValueComparator.BEFORE
            state.extractedValue shouldBe "2026-08-01"
            state.extractedNegate shouldBe true
        }

        @Test
        fun `confirm without any available field is rejected`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnConditionTypeChange(ConditionType.EXTRACTED_VALUE))

            confirmedCondition() shouldBe null
            viewModel.uiState.value.validationError shouldBe UiText.StringResource(R.string.matching_logic_error_field_required)
        }
    }

    @Nested
    inner class DetectedValueTests {

        private val bankSample = createTestNotification(title = "Card payment", content = "You spent €612.40 at MediaMarkt")

        private fun startDetected(sample: Notification? = null) {
            viewModel.onEvent(UiEvent.OnConditionTypeChange(ConditionType.DETECTED_VALUE))
            sample?.let { viewModel.onEvent(UiEvent.OnSampleNotificationChange(it)) }
        }

        private fun type(value: String) = viewModel.onEvent(UiEvent.OnDetectedValueChange(value))

        private suspend fun confirmedCondition(): RuleCondition? {
            var created: RuleCondition? = null
            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()
                val first = awaitItem()
                if (first is UiEffect.ConditionCreated) created = first.condition
                cancelAndIgnoreRemainingEvents()
            }
            return created
        }

        @Test
        fun `a new detected value condition starts on amount, title or content, more than and auto`() {
            startDetected()

            val state = viewModel.uiState.value
            state.conditionType shouldBe ConditionType.DETECTED_VALUE
            state.detectedDetector shouldBe ValueDetector.AMOUNT
            state.detectedSource shouldBe MatchingCondition.TITLE_OR_CONTENT
            state.detectedComparator shouldBe ValueComparator.GREATER_THAN
            state.detectedOccurrence shouldBe null
            state.detectedNegate shouldBe false
        }

        @Test
        fun `each event updates its own field`() {
            startDetected()

            viewModel.onEvent(UiEvent.OnDetectedDetectorChange(ValueDetector.NUMBER))
            viewModel.onEvent(UiEvent.OnDetectedSourceChange(MatchingCondition.TITLE))
            viewModel.onEvent(UiEvent.OnDetectedComparatorChange(ValueComparator.LESS_OR_EQUAL))
            type("90")
            viewModel.onEvent(UiEvent.OnDetectedUnitChange("%"))
            viewModel.onEvent(UiEvent.OnDetectedOccurrenceChange(-1))
            viewModel.onEvent(UiEvent.OnDetectedNegateChange(true))

            val state = viewModel.uiState.value
            state.detectedDetector shouldBe ValueDetector.NUMBER
            state.detectedSource shouldBe MatchingCondition.TITLE
            state.detectedComparator shouldBe ValueComparator.LESS_OR_EQUAL
            state.detectedValue shouldBe "90"
            state.detectedUnit shouldBe "%"
            state.detectedOccurrence shouldBe -1
            state.detectedNegate shouldBe true
        }

        @Test
        fun `changing the detector clears the unit`() {
            startDetected()
            viewModel.onEvent(UiEvent.OnDetectedUnitChange("EUR"))

            viewModel.onEvent(UiEvent.OnDetectedDetectorChange(ValueDetector.NUMBER))

            viewModel.uiState.value.detectedUnit shouldBe ""
        }

        @Test
        fun `the type is enabled without any extracted field and confirm builds the default amount condition`() = runTest(testDispatcher) {
            startDetected()
            type("500")

            val condition = confirmedCondition().shouldBeInstanceOf<RuleCondition.DetectedValueCondition>()

            condition.detector shouldBe ValueDetector.AMOUNT
            condition.source shouldBe MatchingCondition.TITLE_OR_CONTENT
            condition.comparator shouldBe ValueComparator.GREATER_THAN
            condition.value shouldBe "500"
            condition.unit shouldBe null
            condition.occurrence shouldBe null
            condition.negate shouldBe false
        }

        @Test
        fun `a comma decimal is stored with a dot`() = runTest(testDispatcher) {
            startDetected()
            type("12,5")

            confirmedCondition().shouldBeInstanceOf<RuleCondition.DetectedValueCondition>().value shouldBe "12.5"
        }

        @Test
        fun `a dot decimal stays as typed`() = runTest(testDispatcher) {
            startDetected()
            type("12.5")

            confirmedCondition().shouldBeInstanceOf<RuleCondition.DetectedValueCondition>().value shouldBe "12.5"
        }

        @Test
        fun `a missing operand blocks confirm with an inline error`() = runTest(testDispatcher) {
            startDetected()

            confirmedCondition() shouldBe null
            viewModel.uiState.value.validationError shouldBe UiText.StringResource(R.string.matching_logic_error_number_required)
        }

        @Test
        fun `an unparseable operand blocks confirm`() = runTest(testDispatcher) {
            startDetected()
            type("1,234.5")

            confirmedCondition() shouldBe null
            viewModel.uiState.value.validationError shouldBe UiText.StringResource(R.string.matching_logic_error_number_required)
        }

        @Test
        fun `typing clears the error`() = runTest(testDispatcher) {
            startDetected()
            confirmedCondition()

            type("5")

            viewModel.uiState.value.validationError shouldBe null
        }

        @Test
        fun `has any needs no operand and stores an empty one`() = runTest(testDispatcher) {
            startDetected()
            type("500")
            viewModel.onEvent(UiEvent.OnDetectedComparatorChange(ValueComparator.IS_PRESENT))

            val condition = confirmedCondition().shouldBeInstanceOf<RuleCondition.DetectedValueCondition>()

            condition.comparator shouldBe ValueComparator.IS_PRESENT
            condition.value shouldBe ""
        }

        @Test
        fun `an amount unit is stored upper case and a blank one as null`() = runTest(testDispatcher) {
            startDetected()
            type("500")
            viewModel.onEvent(UiEvent.OnDetectedUnitChange(" eur "))

            confirmedCondition().shouldBeInstanceOf<RuleCondition.DetectedValueCondition>().unit shouldBe "EUR"
        }

        @Test
        fun `confirm in edit mode updates the same id`() = runTest(testDispatcher) {
            val existing = RuleCondition.DetectedValueCondition(
                id = "dv-1",
                detector = ValueDetector.NUMBER,
                comparator = ValueComparator.GREATER_OR_EQUAL,
                value = "90",
                unit = "%",
                occurrence = 2,
                negate = true,
            )
            viewModel.onEvent(UiEvent.InitForEdit(existing))
            var effect: UiEffect? = null
            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnConfirm)
                testDispatcher.scheduler.advanceUntilIdle()
                effect = awaitItem()
                cancelAndIgnoreRemainingEvents()
            }

            effect shouldBe UiEffect.ConditionUpdated("dv-1", existing)
        }

        @Test
        fun `editing an existing condition pre-fills every field`() {
            viewModel.onEvent(
                UiEvent.InitForEdit(
                    RuleCondition.DetectedValueCondition(
                        id = "dv-1",
                        detector = ValueDetector.NUMBER,
                        source = MatchingCondition.TITLE,
                        occurrence = -1,
                        comparator = ValueComparator.LESS_THAN,
                        value = "20",
                        unit = "GB",
                        negate = true,
                    ),
                ),
            )

            val state = viewModel.uiState.value
            state.mode shouldBe UiState.Mode.EDIT
            state.conditionType shouldBe ConditionType.DETECTED_VALUE
            state.detectedDetector shouldBe ValueDetector.NUMBER
            state.detectedSource shouldBe MatchingCondition.TITLE
            state.detectedOccurrence shouldBe -1
            state.detectedComparator shouldBe ValueComparator.LESS_THAN
            state.detectedValue shouldBe "20"
            state.detectedUnit shouldBe "GB"
            state.detectedNegate shouldBe true
        }

        @Test
        fun `the preview names the compared value and follows the operand`() {
            startDetected(bankSample)
            type("500")

            viewModel.uiState.value.matchPreview shouldBe MatchPreview.MATCHES
            viewModel.uiState.value.detectedSample?.comparedText shouldBe "612.40 EUR"

            type("700")

            viewModel.uiState.value.matchPreview shouldBe MatchPreview.DOES_NOT_MATCH
            viewModel.uiState.value.detectedSample?.comparedText shouldBe "612.40 EUR"
        }

        @Test
        fun `candidates are reported as spans of the searched texts`() {
            startDetected(bankSample)

            val sample = checkNotNull(viewModel.uiState.value.detectedSample)

            sample.titleSpans shouldBe emptyList()
            sample.contentSpans shouldBe listOf(10..16)
            sample.candidateCount shouldBe 1
        }

        @Test
        fun `look in title only drops the content candidates`() {
            startDetected(bankSample)
            viewModel.onEvent(UiEvent.OnDetectedSourceChange(MatchingCondition.TITLE))

            val sample = checkNotNull(viewModel.uiState.value.detectedSample)

            sample.contentSpans shouldBe emptyList()
            sample.comparedText shouldBe null
        }

        @Test
        fun `a sample without an amount has nothing to compare`() {
            startDetected(createTestNotification(title = "Hello", content = "No money here"))
            type("500")

            viewModel.uiState.value.detectedSample?.comparedText shouldBe null
            viewModel.uiState.value.matchPreview shouldBe MatchPreview.DOES_NOT_MATCH
        }

        @Test
        fun `the preview is hidden while the operand is invalid but candidates still show`() {
            startDetected(bankSample)

            viewModel.uiState.value.matchPreview shouldBe null
            viewModel.uiState.value.detectedSample?.contentSpans shouldBe listOf(10..16)
        }

        @Test
        fun `an invert switch flips the preview`() {
            startDetected(bankSample)
            type("500")
            viewModel.onEvent(UiEvent.OnDetectedNegateChange(true))

            viewModel.uiState.value.matchPreview shouldBe MatchPreview.DOES_NOT_MATCH
        }

        @Test
        fun `a number detector reads the unit of the number`() {
            startDetected(createTestNotification(title = "Battery", content = "Battery at 72% now"))
            viewModel.onEvent(UiEvent.OnDetectedDetectorChange(ValueDetector.NUMBER))
            viewModel.onEvent(UiEvent.OnDetectedComparatorChange(ValueComparator.GREATER_OR_EQUAL))
            type("90")

            viewModel.uiState.value.detectedSample?.comparedText shouldBe "72 %"
            viewModel.uiState.value.matchPreview shouldBe MatchPreview.DOES_NOT_MATCH
        }

        @Test
        fun `the sample state is not kept for other condition types`() {
            startDetected(bankSample)

            viewModel.onEvent(UiEvent.OnConditionTypeChange(ConditionType.CONTENT))

            viewModel.uiState.value.detectedSample shouldBe null
        }
    }

    @Nested
    inner class RecreationTests {

        private val condition = RuleCondition.ContentMatchCondition(
            id = "cond-1",
            condition = MatchingCondition.TITLE,
            operator = MatchingOperator.EQUALS,
            values = listOf("Payment received"),
        )

        @Test
        fun `repeating init for edit with the same condition keeps the edits`() {
            viewModel.onEvent(UiEvent.InitForEdit(condition))
            viewModel.onEvent(UiEvent.OnMatchingOperatorChange(MatchingOperator.CONTAINS))

            viewModel.onEvent(UiEvent.InitForEdit(condition))

            viewModel.uiState.value.matchingOperator shouldBe MatchingOperator.CONTAINS
        }

        @Test
        fun `init for edit after dismiss restores the condition values`() {
            viewModel.onEvent(UiEvent.InitForEdit(condition))
            viewModel.onEvent(UiEvent.OnMatchingOperatorChange(MatchingOperator.CONTAINS))
            viewModel.onEvent(UiEvent.OnDismiss)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.onEvent(UiEvent.InitForEdit(condition))

            viewModel.uiState.value.matchingOperator shouldBe MatchingOperator.EQUALS
        }

        @Test
        fun `init for edit after confirm restores the condition values`() {
            viewModel.onEvent(UiEvent.InitForEdit(condition))
            viewModel.onEvent(UiEvent.OnMatchingOperatorChange(MatchingOperator.CONTAINS))
            viewModel.onEvent(UiEvent.OnConfirm)

            viewModel.onEvent(UiEvent.InitForEdit(condition))

            viewModel.uiState.value.matchingOperator shouldBe MatchingOperator.EQUALS
        }

        @Test
        fun `a new add after confirming an edit starts from add defaults`() {
            viewModel.onEvent(UiEvent.InitForEdit(condition))
            viewModel.onEvent(UiEvent.OnConfirm)

            viewModel.uiState.value shouldBe UiState()
        }
    }
}
