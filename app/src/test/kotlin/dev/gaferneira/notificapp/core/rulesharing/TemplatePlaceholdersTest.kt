package dev.gaferneira.notificapp.core.rulesharing

import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.testutil.createTestAction
import dev.gaferneira.notificapp.testutil.createTestRule
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test

class TemplatePlaceholdersTest {

    @Test
    fun `all occurrences across action config values use the same generated id`() {
        var calls = 0
        val resolver = TemplatePlaceholders { bytes ->
            calls++
            bytes.fill(0xaf.toByte())
        }
        val rule = createTestRule(
            actions = listOf(
                createTestAction(config = mapOf("first" to "$MARKER/$MARKER", "second" to MARKER)),
                createTestAction(id = "another", config = mapOf("third" to MARKER)),
            ),
        )

        val resolved = resolver.resolve(rule).getOrThrow()
        val id = "notificapp-" + "af".repeat(16)

        calls shouldBe 1
        resolved.actions[0].config shouldBe mapOf("first" to "$id/$id", "second" to id)
        resolved.actions[1].config shouldBe mapOf("third" to id)
    }

    @Test
    fun `each resolution generates a different id`() {
        val resolver = TemplatePlaceholders()
        val rule = ruleWithValue(MARKER)

        resolver.resolve(rule).getOrThrow().value() shouldNotBe resolver.resolve(rule).getOrThrow().value()
    }

    @Test
    fun `the id is an ntfy topic with 32 lowercase hex digits`() {
        val resolver = TemplatePlaceholders { bytes -> bytes.fill(0x01) }

        val id = resolver.resolve(ruleWithValue(MARKER)).getOrThrow().value()

        Regex("notificapp-[a-f0-9]{32}").matches(id) shouldBe true
        Regex("[-_A-Za-z0-9]{1,64}").matches(id) shouldBe true
        id shouldBe "notificapp-" + "01".repeat(16)
    }

    @Test
    fun `unknown template markers fail resolution`() {
        TemplatePlaceholders().resolve(ruleWithValue("$MARKER {{template.unknown}}")).isFailure shouldBe true
    }

    @Test
    fun `delivery tokens remain untouched`() {
        val resolver = TemplatePlaceholders { bytes -> bytes.fill(0) }

        val resolved = resolver.resolve(ruleWithValue("$MARKER {{title}} {{content}} {{field.x}}")).getOrThrow()

        resolved.value() shouldBe "notificapp-${"00".repeat(16)} {{title}} {{content}} {{field.x}}"
    }

    private fun ruleWithValue(value: String) = createTestRule(actions = listOf(createTestAction(config = mapOf("value" to value))))

    private fun Rule.value(): String = actions.single().config.getValue("value")

    private companion object {
        const val MARKER = "{{template.random_id}}"
    }
}
