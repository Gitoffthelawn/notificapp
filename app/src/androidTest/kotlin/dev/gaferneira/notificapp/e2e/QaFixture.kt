package dev.gaferneira.notificapp.e2e

import android.app.Instrumentation
import android.content.Intent
import android.util.Log
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import org.junit.Assume.assumeTrue
import java.io.FileInputStream

/** Shell-level provisioning and driving of the separately installed `:qa-fixture` app ("Notificapp QA Fixture"). */
internal class QaFixture(private val instrumentation: Instrumentation, private val device: UiDevice, private val ui: E2eUi) {

    private val uiAutomation = instrumentation.uiAutomation

    /** Runs [command] with shell permissions and returns its combined output. */
    fun shell(command: String): String {
        val descriptor = uiAutomation.executeShellCommand(command)
        return FileInputStream(descriptor.fileDescriptor).use { it.readBytes().decodeToString() }.also {
            descriptor.close()
        }
    }

    /** Skips the test (JUnit assumption) with a clear message when the fixture app is not installed. */
    fun assumeInstalled() {
        val installed = shell("pm path $FIXTURE_PACKAGE").contains("package:")
        assumeTrue(
            "QA fixture ($FIXTURE_PACKAGE) is not installed; run `./gradlew :qa-fixture:installDebug` first",
            installed,
        )
    }

    /** Grants Notificapp's notification-listener access and POST_NOTIFICATIONS to both apps. Idempotent. */
    fun provision() {
        val listener = shell("cmd notification allow_listener $APP_PACKAGE/$LISTENER_CLASS")
        Log.i(TAG, "allow_listener: ${listener.trim()}")
        listOf(FIXTURE_PACKAGE, APP_PACKAGE).forEach { pkg ->
            val result = shell("pm grant $pkg android.permission.POST_NOTIFICATIONS")
            if (result.isNotBlank()) Log.w(TAG, "pm grant $pkg POST_NOTIFICATIONS: ${result.trim()}")
        }
    }

    fun postBank(marker: String, amount: String? = null, currency: String? = null, merchant: String? = null) {
        drive(
            "post_bank",
            marker,
            "amount" to amount,
            "currency" to currency,
            "merchant" to merchant,
        )
    }

    fun postControl(marker: String) {
        drive("post_bank", marker, "variant" to "control")
    }

    fun postReply(marker: String) {
        drive("post_reply", marker)
    }

    fun postCustom(marker: String, title: String, text: String) {
        drive("post_custom", marker, "title" to title, "text" to "$text $marker")
    }

    /** As [postCustom], on the channel with a long vibration. Returns the posted notification's id. */
    fun postVibrate(marker: String, title: String, text: String): String {
        drive("post_vibrate", marker, "title" to title, "text" to "$text $marker")
        val log = shell("logcat -d -s -v raw QaFixture:I")
        return checkNotNull(Regex("Vibrate ${Regex.escape(marker)} id=(\\d+)").find(log)) { "No fixture id for $marker" }.groupValues[1]
    }

    /** Posts a message from [sender]; every one of a sender updates its notification. Returns that notification's id. */
    fun postMessage(marker: String, sender: String, text: String): String {
        drive("post_message", marker, "title" to sender, "text" to "$text $marker", "same_id" to "true")
        val log = shell("logcat -d -s -v raw QaFixture:I")
        return checkNotNull(Regex("Message ${Regex.escape(marker)} id=(\\d+)").find(log)) { "No fixture id for $marker" }.groupValues[1]
    }

    /** Posts from the background, leaving the current screen and lock state alone. Its target displays `Opened <marker>`. */
    fun postOpen(marker: String, title: String, text: String) {
        instrumentation.targetContext.sendBroadcast(
            Intent().setClassName(FIXTURE_PACKAGE, "$FIXTURE_PACKAGE.PostOpenReceiver")
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                .putExtra("marker", marker).putExtra("title", title).putExtra("text", text),
        )
        ui.poll("the fixture to post the open notification for $marker", E2eUi.CAPTURE_TIMEOUT_MS) {
            "Open notification ($marker) posted=true" in openEvents()
        }
    }

    /** Marker-specific receipts from [postOpen] and its target. */
    fun openEvents(): List<String> = shell("logcat -d -s -v raw QaFixture:I").lines()

    fun postGrouped(marker: String) {
        drive("post_grouped", marker, "title" to "E2E grouped alert", "text" to "E2E grouped message")
    }

    fun clearNotifications() {
        drive("clear", newMarker("CLR"))
    }

    /**
     * Wait for the marker-specific command result even if the status line is off screen.
     */
    private fun drive(action: String, marker: String, vararg extras: Pair<String, String?>) {
        val intent = Intent().setClassName(FIXTURE_PACKAGE, "$FIXTURE_PACKAGE.MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("action", action)
            .putExtra("marker", marker)
        extras.forEach { (key, value) -> if (value != null) intent.putExtra(key, value) }
        instrumentation.context.startActivity(intent)
        val statusPrefix = "Command $action ($marker) success="
        ui.poll("fixture to finish $action for $marker") {
            val status = shell("logcat -d -s -v raw QaFixture:I").lineSequence().firstOrNull { it.startsWith(statusPrefix) }
            if (status != null) check(status == "${statusPrefix}true") { "Fixture failed to $action for $marker" }
            status != null
        }
        device.waitForIdle()
    }

    /**
     * Opens the shade, runs [block], then closes it again. When [block] throws, the shade stays open so
     * [E2eRule]'s failure screenshot shows what the check saw; the rule closes it before cleaning up.
     */
    fun <T> inShade(block: () -> T): T {
        check(device.openNotification()) { "Could not open the notification shade" }
        ui.require(By.res("com.android.systemui", "notification_stack_scroller"), "notification shade")
        val result = block()
        device.pressHome()
        return result
    }

    companion object {
        const val TAG = "QaE2e"
        const val FIXTURE_PACKAGE = "dev.gaferneira.notificapp.qafixture"
        const val FIXTURE_LABEL = "Notificapp QA Fixture"
        const val APP_PACKAGE = "dev.gaferneira.notificapp"
        const val LISTENER_CLASS = "dev.gaferneira.notificapp.features.notification.NotificappListenerService"
        const val MARKER_PREFIX = "QA-E2E"

        fun newMarker(prefix: String = MARKER_PREFIX): String = "$prefix-" + java.util.UUID.randomUUID().toString().take(MARKER_LENGTH).uppercase()

        private const val MARKER_LENGTH = 6
    }
}
