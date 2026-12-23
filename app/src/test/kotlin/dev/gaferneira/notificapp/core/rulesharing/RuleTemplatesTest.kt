package dev.gaferneira.notificapp.core.rulesharing

import dev.gaferneira.notificapp.core.extraction.RuleEngine
import dev.gaferneira.notificapp.core.extraction.UserRegex
import dev.gaferneira.notificapp.core.rulesharing.RuleJsonCodec.withFreshIdentityForImport
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.BETA_ACTION_TYPES
import dev.gaferneira.notificapp.domain.model.BroadcastPreset
import dev.gaferneira.notificapp.domain.model.COPY_TO_CLIPBOARD_TEMPLATE_KEY
import dev.gaferneira.notificapp.domain.model.HttpMethod
import dev.gaferneira.notificapp.domain.model.KeepLatestScope
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.QuickActionKind
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.WEBHOOK_REF_KEY
import dev.gaferneira.notificapp.domain.model.WebhookAuth
import dev.gaferneira.notificapp.domain.model.WebhookPayloadMode
import dev.gaferneira.notificapp.domain.model.defaults
import dev.gaferneira.notificapp.domain.model.getBroadcastConfig
import dev.gaferneira.notificapp.domain.model.getKeepLatestScope
import dev.gaferneira.notificapp.domain.model.getQuickActionButtons
import dev.gaferneira.notificapp.domain.model.getWebhookPayloadMode
import dev.gaferneira.notificapp.domain.model.getWebhookTemplate
import dev.gaferneira.notificapp.domain.model.muteRepeatsWindowMinutesOrNull
import dev.gaferneira.notificapp.domain.model.saveDataFields
import dev.gaferneira.notificapp.testutil.createTestNotification
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

/**
 * Locks two guarantees about the curated starter rule templates ([RuleTemplates.all]):
 * every asset actually decodes via [RuleJsonCodec] (catches a typo or a wire-format drift before
 * it ships), and the whole set together exercises every [ActionType] at least once (catches a
 * curation gap - e.g. someone adding a seventh finance template instead of covering a missing
 * action type).
 */
class RuleTemplatesTest {

    private fun readTemplateAsset(assetFileName: String): String {
        val resource = checkNotNull(javaClass.classLoader?.getResourceAsStream("rules/$assetFileName")) {
            "Template asset not found on classpath: rules/$assetFileName"
        }
        return resource.bufferedReader().use { it.readText() }
    }

    @Test
    fun `every template asset decodes successfully via RuleJsonCodec`() {
        RuleTemplates.all.forEach { template ->
            val json = readTemplateAsset(template.assetFileName)

            val result = RuleJsonCodec.decode(json)

            result.isSuccess shouldBe true
        }
    }

    @Test
    fun `broadcast templates start in dry run and other templates keep their live defaults`() {
        val files = java.io.File("src/main/assets/rules").listFiles { f -> f.extension == "json" }.orEmpty()
        files.map { it.name }.toSet() shouldBe RuleTemplates.all.map { it.assetFileName }.toSet()

        files.forEach { file ->
            val rule = RuleJsonCodec.decode(file.readText()).getOrThrow().single().rule
            rule.isDryRun shouldBe rule.actions.any { it.type == ActionType.SEND_BROADCAST }
        }
    }

    @Test
    fun `broadcast templates resolve and validate with their intended presets`() {
        val expected = mapOf(
            "send-to-tasker-or-macrodroid.json" to BroadcastPreset.AUTOMATION,
            "push-to-my-other-devices-with-ntfy.json" to BroadcastPreset.NTFY,
            "send-to-home-assistant.json" to BroadcastPreset.HOME_ASSISTANT,
        )
        expected.forEach { (asset, preset) ->
            val rule = RuleJsonCodec.decode(readTemplateAsset(asset)).getOrThrow().single().rule
            val resolved = TemplatePlaceholders { bytes -> bytes.fill(0xab.toByte()) }.resolve(rule).getOrThrow()
            val action = resolved.actions.single()
            action.type shouldBe ActionType.SEND_BROADCAST
            action.isEnabled shouldBe true
            val config = action.getBroadcastConfig()
            config.preset shouldBe preset
            config.validate() shouldBe emptyList()
            if (preset == BroadcastPreset.NTFY) {
                val topic = config.extras.single { it.key == "topic" }.valueTemplate
                topic shouldBe "notificapp-" + "ab".repeat(16)
                val reopened = TemplatePlaceholders { bytes -> bytes.fill(0xcd.toByte()) }.resolve(rule).getOrThrow()
                reopened.actions.single().getBroadcastConfig().extras.single { it.key == "topic" }.valueTemplate shouldBe
                    "notificapp-" + "cd".repeat(16)
            } else {
                config shouldBe preset.defaults()
            }
        }
    }

    @Test
    fun `every regex in every shipped template compiles under the RE2 engine`() {
        val files = java.io.File("src/main/assets/rules").listFiles { f -> f.extension == "json" }.orEmpty()
        val patterns = files.flatMap { file ->
            val decoded = RuleJsonCodec.decode(file.readText()).getOrThrow()
            val fromFields = decoded.single().rule.actions.flatMap { it.fields }.mapNotNull { (it.method as? RuleField.ExtractionMethod.RegexPattern)?.pattern }
            fromFields + regexConditionValues(decoded.single().rule.conditions)
        }

        patterns.forEach { UserRegex.validate(it) shouldBe UserRegex.ValidationResult.Valid }
    }

    private fun regexConditionValues(conditions: List<RuleCondition>): List<String> = conditions.flatMap { c ->
        when (c) {
            is RuleCondition.ContentMatchCondition -> if (c.operator == MatchingOperator.REGEX_MATCH) c.values else emptyList()
            is RuleCondition.Group -> regexConditionValues(c.children)
            else -> emptyList()
        }
    }

    @Test
    fun `every template has distinct localized resources for name, description and category`() {
        RuleTemplates.all.forEach { template ->
            (template.nameRes != 0) shouldBe true
            (template.descriptionRes != 0) shouldBe true
            RuleTemplates.categoryLabelRes(template.category) shouldBe template.categoryRes
        }
        RuleTemplates.all.map { it.nameRes }.distinct().size shouldBe RuleTemplates.all.size
        RuleTemplates.find("mute-promotions.json")?.category shouldBe "News & promos"
        RuleTemplates.find("missing.json") shouldBe null
    }

    @Test
    fun `every template asset carries the same topic as its catalog entry`() {
        RuleTemplates.all.forEach { template ->
            val rule = RuleJsonCodec.decode(readTemplateAsset(template.assetFileName)).getOrThrow().single().rule
            rule.category shouldBe template.category
        }
    }

    @Test
    fun `templates are grouped by the expected goals`() {
        val byGoal = RuleTemplates.all.groupBy({ it.goal }, { it.assetFileName.removeSuffix(".json") })

        byGoal.mapValues { it.value.toSet() } shouldBe mapOf(
            TemplateGoal.QUIET to setOf(
                "mute-promotions",
                "snooze-digests",
                "batch-news-every-2h",
                "hold-until-5pm",
                "throttle-chatty-group",
                "alert-once-per-chat",
                "silence-chats-at-night",
                "quiet-work-chat-after-hours",
                "silence-likes-and-follows",
                "only-latest-update",
            ),
            TemplateGoal.ATTENTION to setOf(
                "wake-for-urgent-alerts",
                "device-alert-sound-vibration",
                "partner-priority-reminder",
                "flash-verification-codes",
                "large-purchase-alert",
                "bill-due-today",
            ),
            TemplateGoal.TRACK to setOf("bank-payment-tracker", "package-delivery-tracker", "appointment-tracker", "data-usage-tracker"),
            TemplateGoal.SHARE to setOf(
                "forward-to-another-device",
                "send-to-tasker-or-macrodroid",
                "push-to-my-other-devices-with-ntfy",
                "send-to-home-assistant",
                "delivery-updates",
                "copy-otp-and-dismiss",
            ),
        )
    }

    /** Runs [assetFileName] as the editor loads it (fresh ids) on a notification; extracted values keyed by field name, or null when it does not match. */
    private fun runTemplate(assetFileName: String, content: String, title: String = "Notification"): Map<String, String>? {
        val rule = RuleJsonCodec.decode(readTemplateAsset(assetFileName)).getOrThrow().single().rule.withFreshIdentityForImport()
        val match = RuleEngine().evaluate(createTestNotification(title = title, content = content), listOf(rule), templateNow).singleOrNull()
        return match?.let { m -> rule.saveDataFields().mapNotNull { f -> m.extractedData[f.id]?.let { f.name to it } }.toMap() }
    }

    private val templateNow = LocalDateTime.of(2026, 11, 19, 10, 0)

    @Test
    fun `the group chat template mutes only repeats for two minutes`() {
        val action = RuleJsonCodec.decode(readTemplateAsset("throttle-chatty-group.json")).getOrThrow().single().rule.actions.single()

        action.muteRepeatsWindowMinutesOrNull() shouldBe 2
        action.isEnabled shouldBe true
    }

    @Test
    fun `the latest update template keeps the newest of the whole app`() {
        val action = RuleJsonCodec.decode(readTemplateAsset("only-latest-update.json")).getOrThrow().single().rule.actions.single()

        action.type shouldBe ActionType.KEEP_LATEST
        action.getKeepLatestScope() shouldBe KeepLatestScope.APP
    }

    @Test
    fun `mute templates use the intended mode`() {
        val windows = mapOf(
            "alert-once-per-chat.json" to 10,
            "silence-chats-at-night.json" to null,
            "quiet-work-chat-after-hours.json" to null,
            "silence-likes-and-follows.json" to null,
        )

        windows.forEach { (asset, window) ->
            val action = RuleJsonCodec.decode(readTemplateAsset(asset)).getOrThrow().single().rule.actions.single()
            action.type shouldBe ActionType.MUTE_NOTIFICATION
            action.isEnabled shouldBe true
            action.muteRepeatsWindowMinutesOrNull() shouldBe window
        }
    }

    @Test
    fun `only the templates that act on specific apps require the user to choose them`() {
        val requiring = RuleTemplates.all.filter { it.requiresApps }.map { it.assetFileName }

        requiring shouldBe listOf("alert-once-per-chat.json", "only-latest-update.json", "quiet-work-chat-after-hours.json")
        requiring.forEach { RuleJsonCodec.decode(readTemplateAsset(it)).getOrThrow().single().rule.targetApps.orEmpty() shouldBe emptyList() }
    }

    @Test
    fun `home starter suggestions lead with alerting once per chat`() {
        RuleTemplates.all.take(3).map { it.assetFileName } shouldBe
            listOf("bank-payment-tracker.json", "large-purchase-alert.json", "alert-once-per-chat.json")
    }

    @Test
    fun `large purchase template fires only above its amount limit`() {
        runTemplate("large-purchase-alert.json", "Purchase of $250.00 at Electro Store")?.get("Amount") shouldBe "\$250.00"
        runTemplate("large-purchase-alert.json", "Purchase of $45.00 at Coffee Bar") shouldBe null
    }

    @Test
    fun `bill due template fires only for bills due today`() {
        runTemplate("bill-due-today.json", "Your electricity bill of $80.00 is due today")?.keys shouldBe setOf("Amount", "Due date")
        runTemplate("bill-due-today.json", "Your electricity bill of $80.00 is due Nov 30") shouldBe null
    }

    @Test
    fun `appointment template extracts date and time`() {
        val values = runTemplate("appointment-tracker.json", "Your appointment with Dr. Lee is on Nov 21 at 3:30 PM")

        values?.get("Time") shouldBe "3:30 PM"
        values?.keys shouldBe setOf("Date", "Time")
    }

    @Test
    fun `data usage template extracts used and plan size`() {
        val values = runTemplate("data-usage-tracker.json", "You have used 4.5 GB of your 10 GB data plan", title = "Data usage")

        values?.get("Used") shouldBe "4.5 GB"
        values?.get("Plan") shouldBe "10 GB"
    }

    @Test
    fun `urgent alerts template skips notifications that say they are not urgent`() {
        runTemplate("wake-for-urgent-alerts.json", "URGENT: server cpu above 95%", title = "Monitoring") shouldBe mapOf("Alert" to "Monitoring")
        runTemplate("wake-for-urgent-alerts.json", "Not urgent: weekly report is ready") shouldBe null
    }

    @Test
    fun `package template extracts tracking number and delivered flag from title and content`() {
        val values = runTemplate("package-delivery-tracker.json", "Your package was delivered to the front door", title = "Order 1Z999AA10123456784")

        values?.get("Tracking number") shouldBe "1Z999AA10123456784"
        values?.get("Delivered") shouldBe "true"
    }

    @Test
    fun `copy codes template copies the extracted code to the clipboard and dismisses`() {
        val rule = RuleJsonCodec.decode(readTemplateAsset("copy-otp-and-dismiss.json")).getOrThrow().single().rule

        rule.actions.map { it.type } shouldBe listOf(ActionType.SAVE_DATA, ActionType.COPY_TO_CLIPBOARD, ActionType.DISMISS_NOTIFICATION)
        val codeFieldId = rule.saveDataFields().first { it.name == "Code" }.id
        rule.actions[1].config[COPY_TO_CLIPBOARD_TEMPLATE_KEY] shouldBe "{{field.$codeFieldId}}"
        runTemplate("copy-otp-and-dismiss.json", "Your verification code is 482913")?.get("Code") shouldBe "482913"
    }

    @Test
    fun `forwarding template resolves a topic and requires a credential-free ntfy webhook`() {
        val template = checkNotNull(RuleTemplates.find("forward-to-another-device.json"))
        val file = RuleJsonCodec.decode(readTemplateAsset(template.assetFileName)).getOrThrow()
        val rule = TemplatePlaceholders { bytes -> bytes.fill(0xab.toByte()) }.resolve(file.single().rule).getOrThrow()

        template.category shouldBe "Automation"
        val action = rule.actions.single()
        action.type shouldBe ActionType.SEND_WEBHOOK
        action.isEnabled shouldBe true
        action.getWebhookPayloadMode() shouldBe WebhookPayloadMode.TEMPLATE
        val topic = "notificapp-" + "ab".repeat(16)
        action.getWebhookTemplate() shouldBe """{"topic": "$topic", "title": "{{title}}", "message": "{{content}}"}"""

        val requirement = file.webhooks.single()
        action.config[WEBHOOK_REF_KEY] shouldBe requirement.ref
        requirement.webhook.url shouldBe "https://ntfy.sh"
        requirement.webhook.method shouldBe HttpMethod.POST
        requirement.webhook.auth shouldBe WebhookAuth.None
        requirement.webhook.headers shouldBe emptyMap()
        requirement.webhook.queryParams shouldBe emptyMap()
    }

    @Test
    fun `delivery updates template shares and copies the tracking number after field ids are remapped`() {
        val rule = RuleJsonCodec.decode(readTemplateAsset("delivery-updates.json")).getOrThrow().single().rule.withFreshIdentityForImport()
        val action = rule.actions.single { it.type == ActionType.QUICK_ACTIONS }
        val fieldId = rule.saveDataFields().single().id
        val token = "{{field.$fieldId}}"

        action.isEnabled shouldBe true
        action.getQuickActionButtons().map { it.kind to it.textTemplate } shouldBe listOf(
            QuickActionKind.SHARE to token,
            QuickActionKind.COPY to token,
        )
    }

    @Test
    fun `templates together cover every action type at least once`() {
        val actionTypesInTemplates = RuleTemplates.all
            .map { readTemplateAsset(it.assetFileName) }
            .map { json -> RuleJsonCodec.decode(json).getOrThrow().single() }
            .flatMap { it.rule.actions }
            .map { it.type }
            .toSet()

        // BETA action types (e.g. SEND_REPLY) are exempt: they're inherently fragile/best-effort
        // and don't get a curated starter template, so requiring coverage here would force one
        // into existence just to satisfy this test rather than because it makes a good template.
        val requiredTypes = ActionType.entries - BETA_ACTION_TYPES
        requiredTypes.forEach { actionType ->
            actionTypesInTemplates shouldContain actionType
        }
    }
}
