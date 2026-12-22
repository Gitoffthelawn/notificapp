package dev.gaferneira.notificapp.domain.model

import dev.gaferneira.notificapp.testutil.createTestRule
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.jupiter.api.Test

class OutboundRulesTest {
    private val webhook = RuleAction.createSendWebhook("a", "webhook-a")
    private val armed = createTestRule(actions = listOf(webhook))

    @Test
    fun `enabling an outbound rule needs authorization`() {
        armed.needsOutboundAuthorization(armed.copy(isActive = false)) shouldBe true
    }

    @Test
    fun `non outbound actions do not need authorization`() {
        val rule = createTestRule(
            actions = listOf(
                RuleAction("a", ActionType.DISMISS_NOTIFICATION),
                RuleAction("b", ActionType.CREATE_ALARM),
                RuleAction.createSendReply("c", "Reply"),
            ),
        )

        rule.isArmedOutbound shouldBe false
        rule.needsOutboundAuthorization(null) shouldBe false
    }

    @Test
    fun `editing an armed rule without a new destination needs no authorization`() {
        armed.copy(name = "Edited").needsOutboundAuthorization(armed) shouldBe false
    }

    @Test
    fun `adding an enabled destination to an armed rule needs authorization`() {
        val edited = armed.copy(actions = persistentListOf(webhook, RuleAction.createSendWebhook("b", "webhook-b")))

        edited.needsOutboundAuthorization(armed) shouldBe true
    }

    @Test
    fun `destination keys deduplicate and omit disabled actions`() {
        val edited = armed.copy(
            actions = persistentListOf(webhook, webhook.copy(id = "duplicate"), RuleAction.createSendWebhook("b", "webhook-b", isEnabled = false)),
        )

        edited.outboundDestinations() shouldBe setOf("webhook:webhook-a")
        edited.needsOutboundAuthorization(armed) shouldBe false
    }

    @Test
    fun `dry run only needs authorization when it goes live`() {
        val dryRun = armed.copy(isDryRun = true)

        dryRun.needsOutboundAuthorization(null) shouldBe false
        armed.needsOutboundAuthorization(dryRun) shouldBe true
    }

    @Test
    fun `duplicating an armed rule needs authorization`() {
        armed.copy(id = "duplicate").needsOutboundAuthorization(null) shouldBe true
    }

    @Test
    fun `editing a webhook template on an armed rule changes its destination`() {
        val original = armed.copy(actions = persistentListOf(templateAction("topic-a")))
        val edited = armed.copy(actions = persistentListOf(templateAction("topic-b")))

        edited.needsOutboundAuthorization(original) shouldBe true
        edited.needsOutboundAuthorization(edited) shouldBe false
    }

    private fun templateAction(topic: String) = RuleAction.createSendWebhook(
        "a",
        "webhook-a",
        WebhookPayloadConfig(mode = WebhookPayloadMode.TEMPLATE, template = topic),
    )
}
