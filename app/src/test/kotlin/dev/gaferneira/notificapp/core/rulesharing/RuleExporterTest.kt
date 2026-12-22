package dev.gaferneira.notificapp.core.rulesharing

import dev.gaferneira.notificapp.domain.model.BroadcastExtra
import dev.gaferneira.notificapp.domain.model.BroadcastPreset
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.defaults
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.fakes.FakeWebhookRepository
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class RuleExporterTest {
    private val exporter = RuleExporter(FakeWebhookRepository())

    @Test
    fun `exporting ntfy rules needs confirmation and lists each topic once`() = runTest {
        val export = exporter.prepare(listOf(ntfyRule("a", "mine"), ntfyRule("b", "mine"), ntfyRule("c", "other")), "rules")

        export.ntfyTopics shouldBe listOf("mine", "other")
        export.needsConfirmation shouldBe true
    }

    @Test
    fun `exporting a broadcast to another app needs no confirmation`() = runTest {
        val action = RuleAction.createSendBroadcast("a", BroadcastPreset.AUTOMATION.defaults())

        exporter.prepare(listOf(createTestRule(actions = listOf(action))), "rule").needsConfirmation shouldBe false
    }

    private fun ntfyRule(id: String, topic: String): Rule {
        val config = BroadcastPreset.NTFY.defaults()
            .copy(extras = listOf(BroadcastExtra("topic", topic), BroadcastExtra("message", "{{content}}")))
        return createTestRule(id = id, actions = listOf(RuleAction.createSendBroadcast(id, config)))
    }
}
