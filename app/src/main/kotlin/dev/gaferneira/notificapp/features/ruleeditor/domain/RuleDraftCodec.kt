package dev.gaferneira.notificapp.features.ruleeditor.domain

import dev.gaferneira.notificapp.core.rulesharing.RuleJsonCodec

/**
 * Serializes an in-progress [RuleUiModel] so it can survive process death (via `SavedStateHandle`).
 *
 * Reuses the shareable rule wire format ([RuleJsonCodec]) instead of inventing a second one. A
 * draft has two quirks the wire format does not model, handled here: a blank name is allowed
 * and a new rule has `id == null`, encoded with a sentinel id.
 * As with saving, the name is trimmed on the way through.
 */
internal object RuleDraftCodec {

    private const val NEW_RULE_ID = "__draft__"

    fun encode(draft: RuleUiModel): String = RuleJsonCodec.encodeDraft(draft.toEntity().copy(id = draft.id ?: NEW_RULE_ID))

    /** Returns null when [text] cannot be parsed, so a corrupt saved state falls back to a normal load. */
    fun decode(text: String): RuleUiModel? = RuleJsonCodec.decodeDraft(text)
        .mapCatching { file ->
            val model = RuleUiModel.fromDomain(file.rules.single().rule)
            if (model.id == NEW_RULE_ID) model.copy(id = null, createdAt = null) else model
        }
        .getOrNull()
}
