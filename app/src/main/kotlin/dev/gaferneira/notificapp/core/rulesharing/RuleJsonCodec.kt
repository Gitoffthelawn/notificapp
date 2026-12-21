package dev.gaferneira.notificapp.core.rulesharing

import dev.gaferneira.notificapp.core.rulesharing.dto.RULE_EXPORT_FORMAT
import dev.gaferneira.notificapp.core.rulesharing.dto.RULE_EXPORT_SCHEMA_VERSION
import dev.gaferneira.notificapp.core.rulesharing.dto.RuleExportDto
import dev.gaferneira.notificapp.core.rulesharing.dto.extractionMethodFallbackModule
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.remapFieldIds
import dev.gaferneira.notificapp.domain.model.remapFieldReferences
import dev.gaferneira.notificapp.domain.model.withId
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.util.UUID

/**
 * Encodes/decodes rules (and the webhooks they use) to and from the versioned JSON wire format used for rule
 * export/import and the community rules gallery, via the DTO layer in `core/rulesharing/dto/`
 * (the canonical definition of the wire format - see `docs/rule-format.md`). Pure Kotlin, no I/O -
 * reading the source JSON (file, clipboard) and writing the imported [Rule] are the caller's
 * responsibility.
 */
object RuleJsonCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
        serializersModule = extractionMethodFallbackModule
    }

    /**
     * Serialize [rules] and the [webhooks] they reference to the shareable v1 JSON envelope.
     * Webhooks are redacted: no auth value ever appears in the output, and header/query values are
     * replaced by a placeholder. See [exportDto].
     */
    fun encode(rules: List<Rule>, webhooks: List<Webhook> = emptyList()): String = json.encodeToString(exportDto(rules, webhooks))

    /** Single-rule convenience for rules that use no webhook (templates, tests). */
    fun encode(rule: Rule): String = encode(listOf(rule), emptyList())

    /**
     * Serialize an in-progress editor draft (see `RuleDraftCodec`). Same envelope, but the action
     * config is kept verbatim, so a `send_webhook` action keeps its local webhook id; the output is
     * only ever read back by this same install and must not be shared.
     */
    internal fun encodeDraft(rule: Rule): String = json.encodeToString(draftDto(rule))

    /**
     * Parse [source] into a [RuleFileImport]. Returns [Result.failure] with a typed
     * [RuleImportFailure] on any problem: malformed JSON, a missing/foreign `format`, an
     * unsupported (newer) schema version, a blank name, a dangling `webhook_ref`, a malformed
     * webhook, or an unrecognized condition/extraction method. Actions this app version doesn't
     * recognize are dropped rather than failing the import - see [RuleImportResult.skippedActions].
     *
     * Webhooks come back as redacted `needsSetup` requirements; mapping them onto local webhooks is
     * the job of `RuleImportResolver`.
     */
    fun decode(source: String, requireName: Boolean = true): Result<RuleFileImport> = decode(source, requireName, allowUnresolvedWebhookRefs = false)

    /** Local drafts can have a blank name and keep template webhook refs until Save. */
    internal fun decodeDraft(source: String): Result<RuleFileImport> = decode(source, requireName = false, allowUnresolvedWebhookRefs = true)

    private fun decode(source: String, requireName: Boolean, allowUnresolvedWebhookRefs: Boolean): Result<RuleFileImport> = runCatching {
        val root = try {
            json.parseToJsonElement(source).jsonObject
        } catch (e: SerializationException) {
            throw RuleImportFailure.InvalidFile(e)
        } catch (e: IllegalArgumentException) {
            throw RuleImportFailure.InvalidFile(e)
        }
        if ((root["format"] as? JsonPrimitive)?.contentOrNull != RULE_EXPORT_FORMAT) throw RuleImportFailure.WrongFormat()
        val version = (root["schemaVersion"] as? JsonPrimitive)?.intOrNull
        if (version != null && version > RULE_EXPORT_SCHEMA_VERSION) throw RuleImportFailure.UnsupportedSchemaVersion(version)
        val export = try {
            json.decodeFromJsonElement<RuleExportDto>(root)
        } catch (e: SerializationException) {
            throw RuleImportFailure.InvalidFile(e)
        }
        export.toDomain(requireName, allowUnresolvedWebhookRefs)
    }

    /**
     * Prepare an imported [Rule] for local persistence: fresh IDs for the rule and every nested
     * condition/field/action (so importing the same file twice doesn't collide with itself),
     * reset timestamps, and force dry-run mode on - the "imported rules start in dry-run mode"
     * import-safety rule. The user reviews matches before trusting an imported rule to act on
     * real notifications.
     */
    fun Rule.withFreshIdentityForImport(): Rule = withFreshIds().copy(isActive = true, isDryRun = true)

    private fun Rule.withFreshIds(): Rule {
        val now = System.currentTimeMillis()
        val fieldIds = actions.flatMap { it.fields }.associate { it.id to UUID.randomUUID().toString() }
        return copy(
            id = UUID.randomUUID().toString(),
            // Fields are re-id'd too, so conditions on extracted values and field tokens in action configs follow them
            conditions = conditions.map { it.remapFieldIds(fieldIds).withId(UUID.randomUUID().toString()) }.toImmutableList(),
            actions = actions.map { action ->
                action.remapFieldReferences(fieldIds).copy(
                    id = UUID.randomUUID().toString(),
                    fields = action.fields.map { it.copy(id = fieldIds.getValue(it.id)) }.toImmutableList(),
                )
            }.toImmutableList(),
            createdAt = now,
            updatedAt = now,
        )
    }

    /**
     * Same-device copy of a rule: fresh IDs for the rule and every nested condition/field/action, a
     * new [name] and timestamps, but the original's active/dry-run state and `webhook_id` (the
     * webhook exists on this device) are kept - it is the user's own rule, not untrusted input.
     */
    fun Rule.duplicate(name: String): Rule = withFreshIds().copy(name = name)
}
