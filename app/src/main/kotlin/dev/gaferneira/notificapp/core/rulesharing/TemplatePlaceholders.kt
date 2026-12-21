package dev.gaferneira.notificapp.core.rulesharing

import dev.gaferneira.notificapp.domain.model.Rule
import kotlinx.collections.immutable.toImmutableList
import java.security.SecureRandom

/** Resolves placeholders that are evaluated when a bundled template is opened. */
internal class TemplatePlaceholders(private val nextBytes: (ByteArray) -> Unit = secureRandom::nextBytes) {

    fun resolve(rule: Rule): Result<Rule> = runCatching {
        val randomId by lazy { generateId() }
        rule.copy(
            actions = rule.actions.map { action ->
                action.copy(
                    config = action.config.mapValues { (_, value) ->
                        templateMarker.replace(value) { match ->
                            require(match.value == RANDOM_ID_MARKER) { "Unknown template placeholder" }
                            randomId
                        }
                    },
                )
            }.toImmutableList(),
        )
    }

    private fun generateId(): String {
        val bytes = ByteArray(RANDOM_ID_BYTES).also(nextBytes)
        return bytes.joinToString(separator = "", prefix = "notificapp-") { it.toUByte().toString(16).padStart(2, '0') }
    }

    private companion object {
        const val RANDOM_ID_MARKER = "{{template.random_id}}"
        const val RANDOM_ID_BYTES = 16
        val templateMarker = Regex("""\{\{template\.[^{}]*\}\}""")
        val secureRandom = SecureRandom()
    }
}
