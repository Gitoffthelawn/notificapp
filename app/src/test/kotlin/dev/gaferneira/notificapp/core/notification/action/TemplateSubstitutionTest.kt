package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.domain.model.ExtractedField
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.testutil.createTestNotification
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class TemplateSubstitutionTest {
    @Test
    fun `default substitution preserves raw built-in and field values and empties unknown tokens`() {
        val builtins = builtinTokenValues(createTestNotification(title = "A&B / C"))
        val fields = ExtractedFields(listOf(ExtractedField("code", "Code", "a\n{{title}}")))
        val template = "{{title}}|{{field.code}}|{{unknown}}"

        substituteTemplate(template, { resolveTemplateToken(it, builtins, fields) }) shouldBe "A&B / C|a\n{{title}}|"
    }
}
