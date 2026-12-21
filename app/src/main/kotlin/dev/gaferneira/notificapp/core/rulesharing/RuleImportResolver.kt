package dev.gaferneira.notificapp.core.rulesharing

import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.WEBHOOK_ID_KEY
import dev.gaferneira.notificapp.domain.model.WEBHOOK_REF_KEY
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.repository.WebhookRepository
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Rules ready to be saved ([rules] point at local webhook ids) plus how many of the webhooks they
 * use still [webhooksNeedingSetup] (credentials never travel in a shared file).
 */
data class ResolvedRuleImport(
    val rules: List<Rule>,
    val webhooksNeedingSetup: Int,
)

/**
 * Maps the file-local webhook refs of a decoded rules file onto local webhooks: an existing webhook
 * with the same URL and method is reused (a needs-setup one only for a needs-setup webhook),
 * otherwise the redacted one from the file is created in the "needs setup" state. Kept out of the pure [RuleJsonCodec] because it reads and writes the
 * [WebhookRepository].
 */
class RuleImportResolver @Inject constructor(
    private val webhookRepository: WebhookRepository,
) {

    suspend fun resolve(rules: List<Rule>, requirements: List<WebhookRequirement>): Result<ResolvedRuleImport> = runCatching {
        val known = webhookRepository.observeWebhooks().first().toMutableList()
        val idByRef = mutableMapOf<String, String>()
        requirements.forEach { requirement ->
            val target = requirement.webhook
            val match = known.firstOrNull { it.sameTargetAs(target) }
                ?: target.also { webhookRepository.saveWebhook(it).getOrThrow() }.also(known::add)
            idByRef[requirement.ref] = match.id
        }
        val needingSetup = known.filter { webhook -> webhook.id in idByRef.values && webhook.needsSetup }.size
        ResolvedRuleImport(rules = rules.map { it.withResolvedWebhooks(idByRef) }, webhooksNeedingSetup = needingSetup)
    }

    /** A needs-setup webhook never delivers, so it must not stand in for one that is ready to deliver. */
    private fun Webhook.sameTargetAs(other: Webhook): Boolean = url.trim() == other.url.trim() && method == other.method && (other.needsSetup || !needsSetup)

    private fun Rule.withResolvedWebhooks(idByRef: Map<String, String>): Rule = copy(
        actions = actions.map { action ->
            val ref = action.config[WEBHOOK_REF_KEY] ?: return@map action
            val resolvedId = idByRef[ref]
            val config = action.config - WEBHOOK_REF_KEY + listOfNotNull(resolvedId?.let { WEBHOOK_ID_KEY to it })
            action.copy(config = config)
        }.toImmutableList(),
    )
}
