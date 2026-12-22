package dev.gaferneira.notificapp.domain.model

import dev.gaferneira.notificapp.testutil.createTestRule
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class BroadcastActionConfigTest {
    private val custom = BroadcastPreset.CUSTOM.defaults()

    @Test
    fun `config round trips ordered extras and preserves enabled state`() {
        val config = custom.copy(targetPackage = "com.example.receiver", extras = listOf(BroadcastExtra("z", "\"{{title}}\""), BroadcastExtra("a", "")))

        val action = RuleAction.createSendBroadcast("a", config, isEnabled = false)

        action.type shouldBe ActionType.SEND_BROADCAST
        action.isEnabled shouldBe false
        action.getBroadcastConfig() shouldBe config
    }

    @Test
    fun `absent and malformed config use safe reader defaults`() {
        val action = RuleAction.createSendBroadcast("a", custom)
        action.copy(config = emptyMap()).getBroadcastConfig() shouldBe custom.copy(extras = emptyList())
        listOf("", "not JSON", "{}", """[{"key":"x"}]""").forEach { malformed ->
            action.copy(config = mapOf(BROADCAST_PRESET_KEY to "future", BROADCAST_PACKAGE_KEY to " ", BROADCAST_EXTRAS_KEY to malformed))
                .getBroadcastConfig() shouldBe custom.copy(extras = emptyList())
        }
    }

    @Test
    fun `preset defaults describe the intended receivers and extras`() {
        val automation = BroadcastPreset.AUTOMATION.defaults()
        automation.action shouldBe "dev.gaferneira.notificapp.RULE_MATCHED"
        automation.targetPackage shouldBe null
        automation.extras shouldBe listOf(
            BroadcastExtra("title", "{{title}}"),
            BroadcastExtra("text", "{{content}}"),
            BroadcastExtra("app", "{{app_name}}"),
            BroadcastExtra("package", "{{package_name}}"),
        )
        BroadcastPreset.HOME_ASSISTANT.defaults() shouldBe automation.copy(preset = BroadcastPreset.HOME_ASSISTANT)
        BroadcastPreset.CUSTOM.defaults() shouldBe automation.copy(preset = BroadcastPreset.CUSTOM)
        BroadcastPreset.NTFY.defaults() shouldBe BroadcastConfig(
            BroadcastPreset.NTFY,
            "io.heckel.ntfy.SEND_MESSAGE",
            "io.heckel.ntfy",
            listOf(BroadcastExtra("topic", ""), BroadcastExtra("title", "{{title}}"), BroadcastExtra("message", "{{content}}")),
        )
    }

    @Test
    fun `validation rejects invalid intent actions and packages`() {
        listOf("", "noDots", "invalid.action-name", "invalid. action").forEach {
            custom.copy(action = it).validate() shouldBe listOf(BroadcastConfigProblem.INVALID_ACTION)
        }
        listOf("com", "com.1app", "com.bad-app", "com..app").forEach {
            custom.copy(targetPackage = it).validate() shouldBe listOf(BroadcastConfigProblem.INVALID_PACKAGE)
        }
        custom.copy(action = "my.app_ACTION.1", targetPackage = "com.example_app").validate() shouldBe emptyList()
        custom.copy(targetPackage = " ").validate() shouldBe emptyList()
    }

    @Test
    fun `validation rejects blank and duplicate extra keys`() {
        custom.copy(extras = listOf(BroadcastExtra(" ", ""), BroadcastExtra("same", "x"), BroadcastExtra("same", "y")))
            .validate() shouldBe listOf(BroadcastConfigProblem.BLANK_EXTRA_KEY, BroadcastConfigProblem.DUPLICATE_EXTRA_KEY)
    }

    @Test
    fun `ntfy requires its package and nonblank topic and message templates`() {
        val ntfy = BroadcastPreset.NTFY.defaults()
        ntfy.validate() shouldBe listOf(BroadcastConfigProblem.NTFY_TOPIC_REQUIRED)
        ntfy.copy(targetPackage = null, extras = listOf(BroadcastExtra("topic", "updates"))).validate() shouldBe
            listOf(BroadcastConfigProblem.NTFY_PACKAGE_REQUIRED, BroadcastConfigProblem.NTFY_MESSAGE_REQUIRED)
        ntfy.copy(extras = listOf(BroadcastExtra("topic", "updates"), BroadcastExtra("message", "{{content}}"))).validate() shouldBe emptyList()
    }

    @Test
    fun `outbound destinations distinguish packages and implicit actions and ignore disabled actions`() {
        val explicit = RuleAction.createSendBroadcast("explicit", custom.copy(targetPackage = "com.example.receiver"))
        val implicit = RuleAction.createSendBroadcast("implicit", custom)
        val disabled = RuleAction.createSendBroadcast("disabled", custom.copy(action = "disabled.action"), isEnabled = false)

        ActionType.SEND_BROADCAST.isOutbound shouldBe true
        createTestRule(actions = listOf(explicit, implicit, disabled)).outboundDestinations() shouldBe
            setOf("broadcast:com.example.receiver", "broadcast:implicit:dev.gaferneira.notificapp.RULE_MATCHED")
    }

    @Test
    fun `field remapping only changes extra value tokens`() {
        val config = custom.copy(
            action = "field.old",
            targetPackage = "field.old",
            extras = listOf(BroadcastExtra("field.old", "field.old {{field.old}} {{field.unknown}}")),
        )
        val action = RuleAction.createSendBroadcast("a", config)

        action.remapFieldReferences(mapOf("old" to "new")).getBroadcastConfig() shouldBe
            config.copy(extras = listOf(BroadcastExtra("field.old", "field.old {{field.new}} {{field.unknown}}")))
    }

    @Test
    fun `ntfy accepts only topics it can deliver unless they hold tokens`() {
        listOf("alerts", "My_topic-1", "a".repeat(64), "alerts-{{app_name}}").forEach { ntfy(it).validate() shouldBe emptyList() }
        listOf("my topic", "a".repeat(65), "topic/other", "señal").forEach {
            ntfy(it).validate() shouldBe listOf(BroadcastConfigProblem.NTFY_TOPIC_INVALID)
        }
    }

    @Test
    fun `changing the ntfy topic or server on an armed rule needs authorization`() {
        val original = armedRule(ntfy("mine"))

        armedRule(ntfy("theirs")).needsOutboundAuthorization(original) shouldBe true
        armedRule(ntfy("mine", BroadcastExtra("base_url", "https://example.com"))).needsOutboundAuthorization(original) shouldBe true
        armedRule(ntfy("theirs").copy(preset = BroadcastPreset.CUSTOM)).needsOutboundAuthorization(original) shouldBe true
    }

    @Test
    fun `changing only the ntfy message or value order needs no authorization`() {
        val original = armedRule(ntfy("mine"))
        val config = ntfy("mine", BroadcastExtra("title", "New title"))

        armedRule(config.copy(extras = config.extras.reversed())).needsOutboundAuthorization(original) shouldBe false
    }

    @Test
    fun `ntfy topic is read only from actions that target ntfy`() {
        RuleAction.createSendBroadcast("a", ntfy("mine")).getNtfyTopic() shouldBe "mine"
        RuleAction.createSendBroadcast("a", ntfy(" ")).getNtfyTopic() shouldBe null
        RuleAction.createSendBroadcast("a", ntfy("mine").copy(targetPackage = "com.example.app")).getNtfyTopic() shouldBe null
    }

    private fun ntfy(topic: String, vararg extra: BroadcastExtra) = BroadcastPreset.NTFY.defaults()
        .copy(extras = listOf(BroadcastExtra("topic", topic), BroadcastExtra("message", "{{content}}")) + extra)

    private fun armedRule(config: BroadcastConfig) = createTestRule(actions = listOf(RuleAction.createSendBroadcast("a", config)))
}
