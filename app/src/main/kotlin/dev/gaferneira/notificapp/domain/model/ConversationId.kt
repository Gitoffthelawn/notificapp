package dev.gaferneira.notificapp.domain.model

/**
 * The conversation a notification says it belongs to (its `shortcutId`). Kept in memory only: it is never
 * stored, exported, shared or logged, which is why [toString] hides it.
 */
@JvmInline
value class ConversationId(val value: String) {
    override fun toString(): String = "ConversationId(hidden)"
}
