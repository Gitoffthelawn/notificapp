package dev.gaferneira.notificapp.features.ruledetails.domain

import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.testutil.createTestAction
import dev.gaferneira.notificapp.testutil.createTestCondition
import dev.gaferneira.notificapp.testutil.createTestField
import dev.gaferneira.notificapp.testutil.createTestGroupCondition
import dev.gaferneira.notificapp.testutil.createTestRule
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.util.concurrent.TimeUnit

class RuleHealthCheckerTest {

    private val now = TimeUnit.DAYS.toMillis(100)
    private val oldRule = createTestRule(createdAt = 0L)

    private fun check(
        rule: Rule = oldRule,
        monitored: Set<String>? = null,
        paused: Boolean = false,
        matches30d: Int? = null,
        recent: Boolean = false,
    ) = RuleHealthChecker.check(RuleHealthInput(rule, monitored, paused, matches30d, recent, now))

    private fun checkOpenNotification(rule: Rule, availability: OpenNotificationAvailability?) = RuleHealthChecker.check(RuleHealthInput(rule = rule, now = now, openNotificationAvailability = availability))

    private fun regexCondition(pattern: String) = RuleCondition.ContentMatchCondition(
        id = "c",
        condition = MatchingCondition.TITLE,
        operator = MatchingOperator.REGEX_MATCH,
        values = listOf(pattern),
    )

    private fun saveData(vararg fields: RuleField) = createTestAction(type = ActionType.SAVE_DATA, fields = fields.toList())

    @Test
    fun `a healthy rule has no issues`() {
        check(monitored = setOf("com.bank"), matches30d = 3) shouldBe emptyList()
    }

    @Test
    fun `an Only these scope with unmonitored apps lists them in scope order`() {
        val rule = createTestRule(targetApps = listOf(AppInfo("com.a", "A"), AppInfo("com.b", "B"), AppInfo("com.c", "C")))

        check(rule, monitored = setOf("com.b")) shouldBe listOf(RuleHealthIssue.UnmonitoredApps(listOf("A", "C")))
    }

    @Test
    fun `an Only these scope with every app monitored has no issue`() {
        val rule = createTestRule(targetApps = listOf(AppInfo("com.a", "A")))

        check(rule, monitored = setOf("com.a", "com.z")) shouldBe emptyList()
    }

    @Test
    fun `All apps and Except scopes never flag unmonitored apps`() {
        val except = createTestRule(targetApps = listOf(AppInfo("com.a", "A")), isIncludeMode = false)

        check(oldRule, monitored = emptySet()) shouldBe emptyList()
        check(except, monitored = emptySet()) shouldBe emptyList()
    }

    @Test
    fun `an unloaded monitored set skips the unmonitored check`() {
        val rule = createTestRule(targetApps = listOf(AppInfo("com.a", "A")))

        check(rule, monitored = null) shouldBe emptyList()
    }

    @Test
    fun `paused monitoring is flagged first`() {
        val rule = createTestRule(targetApps = listOf(AppInfo("com.a", "A")))

        check(rule, monitored = emptySet(), paused = true) shouldBe listOf(
            RuleHealthIssue.MonitoringPaused,
            RuleHealthIssue.UnmonitoredApps(listOf("A")),
        )
    }

    @Test
    fun `an invalid regex condition is flagged`() {
        check(createTestRule(conditions = listOf(regexCondition("(unclosed")))) shouldBe listOf(RuleHealthIssue.InvalidPattern)
    }

    @Test
    fun `a regex using unsupported lookahead is flagged`() {
        check(createTestRule(conditions = listOf(regexCondition("a(?=b)")))) shouldBe listOf(RuleHealthIssue.InvalidPattern)
    }

    @Test
    fun `an invalid regex inside a nested group is flagged`() {
        val group = createTestGroupCondition(combinator = ConditionCombinator.ANY, children = listOf(regexCondition("[")))

        check(createTestRule(conditions = listOf(group))) shouldBe listOf(RuleHealthIssue.InvalidPattern)
    }

    @Test
    fun `a valid regex and non-regex operators are fine`() {
        val contains = createTestCondition(operator = MatchingOperator.CONTAINS, values = listOf("(unclosed"))

        check(createTestRule(conditions = listOf(regexCondition("\\d+"), contains))) shouldBe emptyList()
    }

    @Test
    fun `an invalid regex in a Save data field is flagged`() {
        val field = createTestField(method = RuleField.ExtractionMethod.RegexPattern("(oops"))

        check(createTestRule(actions = listOf(saveData(field)))) shouldBe listOf(RuleHealthIssue.InvalidPattern)
    }

    @Test
    fun `fields of a disabled Save data action are ignored`() {
        val field = createTestField(method = RuleField.ExtractionMethod.RegexPattern("(oops"))
        val disabled = createTestAction(type = ActionType.SAVE_DATA, isEnabled = false, fields = listOf(field))

        check(createTestRule(actions = listOf(disabled))) shouldBe emptyList()
    }

    @Test
    fun `an empty start or end anchor is flagged`() {
        val noStart = createTestField(id = "f1", method = RuleField.ExtractionMethod.TextBetweenAnchors("", "end"))
        val noEnd = createTestField(id = "f2", method = RuleField.ExtractionMethod.TextBetweenAnchors("start", ""))

        check(createTestRule(actions = listOf(saveData(noStart)))) shouldBe listOf(RuleHealthIssue.EmptyAnchors)
        check(createTestRule(actions = listOf(saveData(noEnd)))) shouldBe listOf(RuleHealthIssue.EmptyAnchors)
    }

    @Test
    fun `a single space is a valid anchor`() {
        val field = createTestField(method = RuleField.ExtractionMethod.TextBetweenAnchors(" ", "end"))

        check(createTestRule(actions = listOf(saveData(field)))) shouldBe emptyList()
    }

    @Test
    fun `open notification is flagged after configuration issues and before idle`() {
        val field = createTestField(method = RuleField.ExtractionMethod.TextBetweenAnchors("", "end"))
        val rule = createTestRule(
            conditions = listOf(regexCondition("[")),
            actions = listOf(saveData(field), RuleAction.createOpenNotification("open")),
        )

        RuleHealthChecker.check(
            RuleHealthInput(
                rule = rule,
                matchesLast30Days = 0,
                hasRecentScopeNotifications = true,
                now = now,
                openNotificationAvailability = OpenNotificationAvailability.BLOCKED,
            ),
        ) shouldBe listOf(
            RuleHealthIssue.InvalidPattern,
            RuleHealthIssue.EmptyAnchors,
            RuleHealthIssue.CannotOpenNotifications,
            RuleHealthIssue.Idle,
        )
    }

    @Test
    fun `open notification is healthy with automatic access or an alert and skipped if unknown`() {
        val rule = createTestRule(actions = listOf(RuleAction.createOpenNotification("open")))

        checkOpenNotification(rule, OpenNotificationAvailability.AUTOMATIC) shouldBe emptyList()
        checkOpenNotification(rule, OpenNotificationAvailability.ALERT) shouldBe emptyList()
        checkOpenNotification(rule, null) shouldBe emptyList()
    }

    @Test
    fun `blocked availability does not flag inactive rules or disabled or absent open actions`() {
        val inactive = createTestRule(isActive = false, actions = listOf(RuleAction.createOpenNotification("open")))
        val disabled = createTestRule(actions = listOf(RuleAction.createOpenNotification("open", isEnabled = false)))

        checkOpenNotification(inactive, OpenNotificationAvailability.BLOCKED) shouldBe emptyList()
        checkOpenNotification(disabled, OpenNotificationAvailability.BLOCKED) shouldBe emptyList()
        checkOpenNotification(oldRule, OpenNotificationAvailability.BLOCKED) shouldBe emptyList()
    }

    @Test
    fun `blocked availability also flags an Open an app action`() {
        val rule = createTestRule(actions = listOf(RuleAction.createOpenApp("open-app", AppInfo("com.a", "A"))))

        checkOpenNotification(rule, OpenNotificationAvailability.BLOCKED) shouldBe listOf(RuleHealthIssue.CannotOpenNotifications)
    }

    @Test
    fun `a missing app is flagged on an active rule only`() {
        val active = createTestRule()
        val inactive = createTestRule(isActive = false)

        RuleHealthChecker.check(RuleHealthInput(rule = active, now = now, missingOpenApps = listOf("A"))) shouldBe
            listOf(RuleHealthIssue.OpenAppMissing("A"))
        RuleHealthChecker.check(RuleHealthInput(rule = inactive, now = now, missingOpenApps = listOf("A"))) shouldBe emptyList()
    }

    @Test
    fun `an old active rule with no matches but captured notifications is idle`() {
        check(matches30d = 0, recent = true) shouldBe listOf(RuleHealthIssue.Idle)
    }

    @Test
    fun `idle needs captured notifications from the scope in the window`() {
        check(matches30d = 0, recent = false) shouldBe emptyList()
    }

    @Test
    fun `idle is not reported when the rule matched in the window or stats are unknown`() {
        check(matches30d = 1, recent = true) shouldBe emptyList()
        check(matches30d = null, recent = true) shouldBe emptyList()
    }

    @Test
    fun `idle is not reported for a young rule`() {
        val young = createTestRule(createdAt = now - TimeUnit.DAYS.toMillis(14))

        check(young, matches30d = 0, recent = true) shouldBe emptyList()
        check(createTestRule(createdAt = now - TimeUnit.DAYS.toMillis(15)), matches30d = 0, recent = true) shouldBe listOf(RuleHealthIssue.Idle)
    }

    @Test
    fun `idle is not reported for a dry run or an inactive rule`() {
        check(createTestRule(isDryRun = true), matches30d = 0, recent = true) shouldBe emptyList()
        check(createTestRule(isActive = false), matches30d = 0, recent = true) shouldBe emptyList()
    }

    @Test
    fun `every issue maps to its action`() {
        RuleHealthIssue.MonitoringPaused.action shouldBe RuleHealthAction.OPEN_SETTINGS
        RuleHealthIssue.UnmonitoredApps(listOf("A")).action shouldBe RuleHealthAction.OPEN_APP_SELECTION
        RuleHealthIssue.InvalidPattern.action shouldBe RuleHealthAction.EDIT_RULE
        RuleHealthIssue.EmptyAnchors.action shouldBe RuleHealthAction.EDIT_RULE
        RuleHealthIssue.CannotOpenNotifications.action shouldBe RuleHealthAction.EDIT_RULE
        RuleHealthIssue.Idle.action shouldBe RuleHealthAction.TEST_AGAINST_NOTIFICATION
    }
}
