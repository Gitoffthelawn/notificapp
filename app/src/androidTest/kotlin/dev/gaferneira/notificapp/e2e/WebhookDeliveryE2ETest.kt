package dev.gaferneira.notificapp.e2e

import androidx.test.uiautomator.By
import dev.gaferneira.notificapp.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** A local endpoint captures the real delivery; no host server or adb reverse is required. */
class WebhookDeliveryE2ETest {
    @get:Rule
    internal val e2e = E2eRule()

    @Test
    fun matchingNotificationIsPostedAndRecordedAsAccepted() {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 60_000
            val executor = Executors.newSingleThreadExecutor()
            val webhookName = "QA E2E ${QaFixture.newMarker()}"
            try {
                createWebhook(webhookName, server.localPort)
                createWebhookRule(webhookName)
                val received = executor.submit<String> { receivePost(server) }
                val marker = QaFixture.newMarker()
                e2e.fixture.postBank(marker)
                assertTrue("Webhook payload contains the matching notification marker", received.get(60, TimeUnit.SECONDS).contains(marker))
                e2e.app.launch()
                e2e.app.openInbox()
                e2e.app.openNotificationDetail(marker)
                val label = e2e.ui.str(R.string.action_type_webhook_label)
                val accepted = e2e.ui.str(R.string.notification_detail_outcome_accepted)
                e2e.ui.require(By.desc(e2e.ui.str(R.string.notification_detail_action_with_outcome, label, accepted)), "accepted webhook action")
            } finally {
                try {
                    deleteWebhook(webhookName)
                } finally {
                    executor.shutdownNow()
                }
            }
        }
    }

    private fun createWebhook(name: String, port: Int) {
        e2e.app.launch()
        openWebhooks()
        e2e.ui.click(By.desc(e2e.ui.str(R.string.webhook_list_add)), "add webhook")
        e2e.ui.require(e2e.ui.text(R.string.webhook_editor_name), "webhook editor")
        e2e.ui.type(name) { e2e.ui.editTexts()[0] }
        e2e.ui.type("http://127.0.0.1:$port/hook") { e2e.ui.editTexts()[1] }
        // Save is the last item of the scrolling form: a tap while the scroll settles is swallowed, so re-tap.
        e2e.ui.clickUntil(
            { e2e.ui.scrollTo(e2e.ui.text(R.string.webhook_editor_save), "save test webhook") },
            By.desc(e2e.ui.str(R.string.webhook_list_add)),
            "the Webhooks list after saving",
        )
        e2e.ui.require(By.text(name), "saved test webhook")
        e2e.device.pressBack()
    }

    private fun createWebhookRule(name: String) {
        e2e.app.launch()
        e2e.app.ensureFixtureMonitored()
        val seed = QaFixture.newMarker()
        e2e.fixture.postBank(seed)
        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(seed)
        e2e.app.startRuleFromNotification()
        e2e.app.pickAction(R.string.action_type_webhook_label, expectedConfig = By.text(name))
        e2e.ui.click(By.text(name), "test webhook")
        e2e.ui.click(e2e.ui.text(R.string.rule_editor_action_add_action), "confirm webhook action")
        e2e.app.nameAndSaveRule("${NotificappRobot.RULE_NAME_PREFIX} webhook ${QaFixture.newMarker()}", outbound = true)
    }

    private fun receivePost(server: ServerSocket): String = server.accept().use { socket ->
        socket.soTimeout = 10_000
        val input = DataInputStream(socket.getInputStream().buffered())
        check(readHttpLine(input).startsWith("POST /hook ")) { "Expected a POST to the test endpoint" }
        val headers = generateSequence { readHttpLine(input).takeIf(String::isNotEmpty) }
        val length = headers.firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
            ?.substringAfter(':')?.trim()?.toInt() ?: error("Missing Content-Length")
        while (readHttpLine(input).isNotEmpty()) Unit
        val body = ByteArray(length)
        input.readFully(body)
        socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
        body.toString(Charsets.UTF_8)
    }

    private fun readHttpLine(input: DataInputStream): String {
        val bytes = ByteArrayOutputStream()
        var next = input.readUnsignedByte()
        while (next != '\n'.code) {
            bytes.write(next)
            next = input.readUnsignedByte()
        }
        return bytes.toString(Charsets.UTF_8.name()).trimEnd('\r')
    }

    private fun openWebhooks() {
        e2e.app.openTab(R.string.settings_title)
        e2e.ui.clickUntil(
            { e2e.ui.scrollTo(e2e.ui.text(R.string.settings_webhooks_row_title), "Webhooks in Settings") },
            By.desc(e2e.ui.str(R.string.webhook_list_add)),
            "the Webhooks list",
        )
    }

    private fun deleteWebhook(name: String) {
        // If a failure left the test in the webhook editor/list, return to Settings first.
        repeat(2) {
            // The editor is recognised by its title: its Name field may be scrolled off screen.
            if (e2e.ui.has(e2e.ui.text(R.string.webhook_new)) ||
                e2e.ui.has(e2e.ui.text(R.string.webhook_editor_title_edit)) ||
                e2e.ui.has(By.desc(e2e.ui.str(R.string.webhook_list_add)))
            ) {
                e2e.device.pressBack()
            }
        }
        e2e.app.launch()
        openWebhooks()
        val delete = By.desc(e2e.ui.str(R.string.webhook_list_delete_cd, name))
        if (e2e.ui.scrollToOrNull(delete) != null) {
            e2e.ui.click(delete, "delete test webhook")
            e2e.ui.require(e2e.ui.text(R.string.webhook_delete_title), "delete webhook confirmation")
            e2e.ui.click(e2e.ui.text(R.string.webhook_delete_confirm), "confirm test webhook deletion")
            e2e.ui.waitGone(delete, "test webhook")
        }
        e2e.device.pressBack()
    }
}
