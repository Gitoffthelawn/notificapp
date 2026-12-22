package dev.gaferneira.notificapp.core.ui.security

import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.BroadcastPreset
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.defaults
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.fakes.FakeWebhookRepository
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class OutboundDestinationLabelTest {
    private val label = OutboundDestinationLabel(FakeWebhookRepository()) { if (it == "com.example.visible") "Example" else null }
    private val config = BroadcastPreset.CUSTOM.defaults()

    @Test
    fun `explicit destinations show the package label or fall back to the package name`() = runTest {
        val visible = RuleAction.createSendBroadcast("broadcast", config.copy(targetPackage = "com.example.visible"))
        val unavailable = RuleAction.createSendBroadcast("broadcast", config.copy(targetPackage = "com.example.unavailable"))

        label(createTestRule(actions = listOf(visible))) shouldBe UiText.DynamicString("Example")
        label(createTestRule(actions = listOf(unavailable))) shouldBe UiText.DynamicString("com.example.unavailable")
    }

    @Test
    fun `implicit broadcasts use a localized listener label and count distinct actions`() = runTest {
        val first = RuleAction.createSendBroadcast("first", config)
        val duplicate = RuleAction.createSendBroadcast("duplicate", config)
        val second = RuleAction.createSendBroadcast("second", config.copy(action = "another.action"))

        label(createTestRule(actions = listOf(first, duplicate))) shouldBe UiText.StringResource(R.string.outbound_destination_broadcast_implicit)
        label(createTestRule(actions = listOf(first, duplicate, second))) shouldBe
            UiText.StringResource(R.string.outbound_destination_count, arrayOf(2))
    }
}
