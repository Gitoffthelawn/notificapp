package dev.gaferneira.notificapp.core.rulesharing

import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.getNtfyTopic
import dev.gaferneira.notificapp.domain.model.getWebhookId
import dev.gaferneira.notificapp.domain.repository.WebhookRepository
import timber.log.Timber
import javax.inject.Inject

/** File name, extension and MIME type of a Notificapp rules file (see "File type" in the sharing plan). */
object RuleFile {
    const val EXTENSION = "notificapp"
    const val MIME_TYPE = "application/vnd.notificapp.rules+json"

    /** A rules file is a few KB; this generous cap guards against a corrupt or malicious "rules" file. */
    const val MAX_SIZE_BYTES = 1 * 1024 * 1024

    /** `<sanitized name>.notificapp`; a blank name falls back to [fallback]. */
    fun fileName(name: String, fallback: String = "rule"): String {
        val base = name.ifBlank { fallback }.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return "$base.$EXTENSION"
    }
}

/** What the user can do with an exported file. */
enum class RuleExportAction { SAVE, SHARE }

/** A webhook that travels in an export; only what the confirmation dialog shows (secrets never leave the app). */
data class ExportedWebhook(val name: String, val url: String)

/** An encoded rules file ready to be saved or shared. */
data class RuleExport(
    val fileName: String,
    val json: String,
    val webhooks: List<ExportedWebhook>,
    /** ntfy topics in the file: anyone who has one can read the messages sent to it. */
    val ntfyTopics: List<String> = emptyList(),
) {
    /** The file reveals where notifications go, so the user must agree before it leaves the app. */
    val needsConfirmation: Boolean get() = webhooks.isNotEmpty() || ntfyTopics.isNotEmpty()
}

/** An export awaiting the user's confirmation because it includes webhooks or ntfy topics. */
data class PendingRuleExport(
    val action: RuleExportAction,
    val export: RuleExport,
)

/**
 * Builds the rules file for a set of rules, bundling the webhooks they use (redacted by the codec).
 * Kept out of the pure [RuleJsonCodec] because it reads the [WebhookRepository].
 */
class RuleExporter @Inject constructor(
    private val webhookRepository: WebhookRepository,
) {

    /** [fileBaseName] names the file: the rule's name for one rule, a generic name for several. */
    suspend fun prepare(rules: List<Rule>, fileBaseName: String): RuleExport {
        // A webhook that can't be loaded just loses its target in the file.
        val webhooks: List<Webhook> = rules.flatMap { rule -> rule.actions.mapNotNull { it.getWebhookId() } }
            .distinct()
            .mapNotNull { id ->
                webhookRepository.getWebhook(id)
                    .onFailure { e -> Timber.w(e, "Failed to load webhook for export: $id") }
                    .getOrNull()
            }
        return RuleExport(
            fileName = RuleFile.fileName(fileBaseName, fallback = "rules"),
            json = RuleJsonCodec.encode(rules, webhooks),
            webhooks = webhooks.map { ExportedWebhook(name = it.name, url = it.url) },
            ntfyTopics = rules.flatMap { rule -> rule.actions.mapNotNull { it.getNtfyTopic() } }.distinct(),
        )
    }
}

/**
 * Platform boundary for writing an exported file. Calls are blocking: callers run them on the
 * injected IO dispatcher.
 */
interface RuleFileStore {
    /** Writes [content] to the user-chosen document [uri] (from `CreateDocument`). */
    fun writeTo(uri: String, content: String): Result<Unit>

    /** Writes [content] to a private cache file and returns a shareable content URI for it. */
    fun writeToShareCache(fileName: String, content: String): Result<String>

    /**
     * Reads the text of the document [uri] (picker result or an incoming VIEW/SEND intent). Fails when it
     * can't be opened or is larger than [RuleFile.MAX_SIZE_BYTES], so a hostile file can't exhaust memory.
     */
    fun read(uri: String): Result<String>
}
