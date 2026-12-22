package dev.gaferneira.notificapp.core.notification.action

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import dev.gaferneira.notificapp.core.notification.outbound.OnOutboundSentUseCase
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.BroadcastConfig
import dev.gaferneira.notificapp.domain.model.BroadcastExtra
import dev.gaferneira.notificapp.domain.model.BroadcastPreset
import dev.gaferneira.notificapp.domain.model.ExtractedField
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.defaults
import dev.gaferneira.notificapp.testutil.createTestNotification
import dev.gaferneira.notificapp.testutil.createTestRule
import io.kotest.matchers.shouldBe
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SendBroadcastActionExecutorTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val sent = mutableListOf<Intent>()
    private val onOutboundSent = mockk<OnOutboundSentUseCase>(relaxed = true)
    private val notification = createTestNotification(timestamp = 123)
    private val rule = createTestRule()
    private val base = BroadcastPreset.CUSTOM.defaults()
    private val executor = SendBroadcastActionExecutor(
        context,
        BroadcastSender { sent += it },
        BroadcastTargetLookup { if (it == "com.example.receiver") "Example Receiver" else null },
        onOutboundSent,
    )

    @Test
    fun `implicit broadcast resolves notification and field tokens without stopped flag`() = runTest {
        val extras = listOf(
            BroadcastExtra("title", "{{title}}"),
            BroadcastExtra("text", "{{content}}"),
            BroadcastExtra("source", "{{app_name}} ({{package_name}})"),
            BroadcastExtra("time", "{{timestamp}}"),
            BroadcastExtra("raw", "{{raw_content}}"),
            BroadcastExtra("amount", "Amount: {{field.total}}"),
        )
        val fields = ExtractedFields(listOf(ExtractedField("total", "Total", "12.50")))

        execute(base.copy(extras = extras), fields) shouldBe ActionOutcome.SUCCESS

        val intent = sent.single()
        intent.action shouldBe base.action
        intent.`package` shouldBe null
        intent.flags shouldBe 0
        intent.getStringExtra("title") shouldBe notification.title
        intent.getStringExtra("text") shouldBe notification.content
        intent.getStringExtra("source") shouldBe "${notification.appName} (${notification.packageName})"
        intent.getStringExtra("time") shouldBe "123"
        intent.getStringExtra("raw") shouldBe notification.rawContent
        intent.getStringExtra("amount") shouldBe "Amount: 12.50"
        coVerify(exactly = 1) { onOutboundSent(rule, "apps listening for ${base.action}") }
    }

    @Test
    fun `explicit broadcast includes stopped packages and reports app label`() = runTest {
        val config = base.copy(targetPackage = "com.example.receiver", extras = listOf(BroadcastExtra("title", "{{title}}")))

        execute(config) shouldBe ActionOutcome.SUCCESS

        val intent = sent.single()
        intent.action shouldBe config.action
        intent.`package` shouldBe config.targetPackage
        intent.flags shouldBe Intent.FLAG_INCLUDE_STOPPED_PACKAGES
        intent.getStringExtra("title") shouldBe notification.title
        coVerify(exactly = 1) { onOutboundSent(rule, "Example Receiver") }
    }

    @Test
    fun `missing explicit target skips without sending or recording`() = runTest {
        execute(base.copy(targetPackage = "com.example.missing")) shouldBe ActionOutcome.SKIPPED

        sent shouldBe emptyList()
        coVerify(exactly = 0) { onOutboundSent(any(), any()) }
    }

    @Test
    fun `invalid config skips without sending or recording`() = runTest {
        execute(base.copy(action = "")) shouldBe ActionOutcome.SKIPPED

        sent shouldBe emptyList()
        coVerify(exactly = 0) { onOutboundSent(any(), any()) }
    }

    @Test
    fun `security exception fails without recording a send`() = runTest {
        val blocked = SendBroadcastActionExecutor(
            context,
            BroadcastSender { throw SecurityException("blocked") },
            BroadcastTargetLookup { null },
            onOutboundSent,
        )

        blocked.execute(notification, RuleAction.createSendBroadcast("broadcast", base), ExtractedFields.EMPTY, rule) shouldBe ActionOutcome.FAILED

        coVerify(exactly = 0) { onOutboundSent(any(), any()) }
    }

    private suspend fun execute(config: BroadcastConfig, fields: ExtractedFields = ExtractedFields.EMPTY): ActionOutcome = executor.execute(notification, RuleAction.createSendBroadcast("broadcast", config), fields, rule)
}
