package dev.gaferneira.notificapp.features.ruleeditor.domain

import dev.gaferneira.notificapp.core.rulesharing.RuleImportFailure
import dev.gaferneira.notificapp.core.rulesharing.RuleImportResolver
import dev.gaferneira.notificapp.core.rulesharing.RuleJsonCodec
import dev.gaferneira.notificapp.core.rulesharing.WebhookRequirement
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.WEBHOOK_REF_KEY
import dev.gaferneira.notificapp.domain.model.WebhookAuth
import dev.gaferneira.notificapp.domain.repository.RuleTemplateRepository
import javax.inject.Inject

/** Resolves a draft's remaining template refs only when saving. */
class ResolveTemplateWebhooks @Inject constructor(
    private val templateRepository: RuleTemplateRepository,
    private val importResolver: RuleImportResolver,
) {

    suspend operator fun invoke(rule: Rule, assetFileName: String?): Result<Rule> {
        val refs = rule.actions.mapNotNull { it.config[WEBHOOK_REF_KEY] }.toSet()
        return if (assetFileName == null || refs.isEmpty()) {
            Result.success(rule)
        } else {
            runCatching {
                val text = templateRepository.getTemplateText(assetFileName).getOrThrow()
                val requirements = RuleJsonCodec.decode(text).getOrThrow().webhooks.associateBy { it.ref }
                val used = refs.map { ref ->
                    requirements[ref]?.forBundledTemplate() ?: throw RuleImportFailure.DanglingWebhookRef(ref)
                }
                importResolver.resolve(listOf(rule), used).getOrThrow().rules.single()
            }
        }
    }

    private fun WebhookRequirement.forBundledTemplate(): WebhookRequirement {
        val needsSetup = webhook.auth != WebhookAuth.None || webhook.headers.isNotEmpty() || webhook.queryParams.isNotEmpty()
        return copy(webhook = webhook.copy(needsSetup = needsSetup))
    }
}
