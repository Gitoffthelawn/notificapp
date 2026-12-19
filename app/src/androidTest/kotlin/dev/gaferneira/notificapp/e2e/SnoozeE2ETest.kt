package dev.gaferneira.notificapp.e2e

import android.os.SystemClock
import androidx.test.uiautomator.By
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.e2e.QaFixture.Companion.newMarker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Exercises Android's real snooze and release path, including a group summary. */
class SnoozeE2ETest {
    @get:Rule
    internal val e2e = E2eRule()

    @Test
    fun durationSnoozeReleasesTheSameNotificationWithoutRunningAgain() {
        runSnooze(grouped = false)
    }

    @Test
    fun groupedSnoozeReleasesChildAndSummaryWithoutCapturingSummary() {
        runSnooze(grouped = true)
    }

    private fun runSnooze(grouped: Boolean) {
        val seed = newMarker()
        val ruleName = "${NotificappRobot.RULE_NAME_PREFIX} snooze ${newMarker()}"
        e2e.app.launch()
        e2e.app.ensureFixtureMonitored()
        if (grouped) e2e.fixture.postGrouped(seed) else e2e.fixture.postBank(seed)
        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(seed)
        e2e.app.startRuleFromNotification()
        e2e.app.configureOneMinuteSnooze()
        e2e.app.nameAndSaveRule(ruleName)
        e2e.fixture.clearNotifications()

        val marker = newMarker()
        val control = newMarker()
        val activeBeforeControl = activeKeys()
        e2e.fixture.postControl(control)
        val controlKey = (activeKeys() - activeBeforeControl).single()
        val before = snoozedKeys()
        if (grouped) e2e.fixture.postGrouped(marker) else e2e.fixture.postBank(marker)

        val keys = awaitSnooze(marker, before, grouped)
        verifyRelease(keys)
        assertTrue("control must still be active", controlKey in activeKeys())
        verifyCapture(marker, ruleName)
    }

    private fun awaitSnooze(marker: String, before: Set<String>, grouped: Boolean): Set<String> {
        val expectedIds = if (grouped) groupedIds(marker) else emptySet()
        var keys = emptySet<String>()
        e2e.ui.poll("fixture notification $marker to be snoozed", E2eUi.CAPTURE_TIMEOUT_MS) {
            keys = snoozedKeys() - before
            if (grouped) keys.count { keyId(it) in expectedIds } == 2 else keys.size == 1
        }
        return if (grouped) keys.filter { keyId(it) in expectedIds }.toSet() else keys
    }

    private fun groupedIds(marker: String): Set<String> {
        var ids = emptySet<String>()
        e2e.ui.poll("fixture child and summary IDs for $marker") {
            val log = e2e.fixture.shell("logcat -d -s QaFixture:I '*:S'")
            val match = Regex("Grouped ${Regex.escape(marker)} child=(\\d+) summary=(\\d+)").find(log)
            ids = match?.groupValues?.drop(1)?.toSet().orEmpty()
            ids.size == 2
        }
        return ids
    }

    private fun verifyRelease(keys: Set<String>) {
        e2e.ui.poll("the same snoozed notification keys to be released", RELEASE_TIMEOUT_MS) {
            activeKeys().containsAll(keys)
        }
        val stableUntil = SystemClock.elapsedRealtime() + STABLE_MS
        while (SystemClock.elapsedRealtime() < stableUntil) {
            assertTrue("released keys must stay active", activeKeys().containsAll(keys))
            assertFalse("released keys must not be snoozed again", snoozedKeys().any { it in keys })
            SystemClock.sleep(500)
        }
    }

    private fun verifyCapture(marker: String, ruleName: String) {
        e2e.app.launch()
        e2e.app.openInbox()
        assertEquals("only one captured child is expected", 1, e2e.app.countInboxEntries(marker))
        e2e.app.openNotificationDetail(marker)
        val handled = e2e.targetContext.resources.getQuantityString(R.plurals.notification_detail_summary_handled, 1, 1)
        e2e.ui.require(By.text(handled), "exactly one rule execution")
        val action = e2e.ui.str(R.string.action_type_snooze_label)
        val outcome = e2e.ui.str(R.string.notification_detail_outcome_success)
        e2e.ui.require(By.desc(e2e.ui.str(R.string.notification_detail_action_with_outcome, action, outcome)), "snooze succeeded")
        e2e.app.openRuleTraceFromRow(ruleName)
        e2e.ui.scrollTo(e2e.ui.text(R.string.rule_trace_summary_actions_recorded), "the recorded action")
    }

    /** SnoozeHelper dumps keys separately from the active NotificationRecord list. */
    private fun snoozedKeys(): Set<String> {
        val dump = e2e.fixture.shell("dumpsys notification --noredact")
        val section = dump.substringAfter("Snoozed notifications:", "").substringBefore("Pending snoozed notifications")
        check(section.isNotEmpty()) { "Notification dump has no snoozed section" }
        return SNOOZED_KEY.findAll(section).map { it.groupValues[1] }
            .filter { it.contains(QaFixture.FIXTURE_PACKAGE) }.toSet()
    }

    private fun activeKeys(): Set<String> = ACTIVE_KEY.findAll(e2e.fixture.shell("cmd notification list"))
        .map { it.value }.toSet()

    private fun keyId(key: String): String = key.split('|').getOrElse(2) { "" }

    private companion object {
        val SNOOZED_KEY = Regex("key: ([^\\s]+)")
        val ACTIVE_KEY = Regex("\\d+\\|dev\\.gaferneira\\.notificapp\\.qafixture\\|[^\\s,\\]]+")
        const val RELEASE_TIMEOUT_MS = 100_000L
        const val STABLE_MS = 5_000L
    }
}
