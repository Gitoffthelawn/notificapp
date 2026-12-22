package dev.gaferneira.notificapp.core.rulesharing

import androidx.annotation.StringRes
import dev.gaferneira.notificapp.R

/**
 * Metadata for a single starter rule template, shipped as a JSON asset under
 * `app/src/main/assets/rules/`. The actual [RuleExportDto][dev.gaferneira.notificapp.core.rulesharing.dto.RuleExportDto]
 * JSON is only read (from `assets/rules/$assetFileName`) when the user picks a template - this
 * registry exists so the template picker UI can render the list without parsing every asset just
 * to show a label.
 */
data class RuleTemplateInfo(
    val assetFileName: String,
    val name: String,
    val description: String,
    /** English category; doubles as the stable filter key (the label shown is [categoryRes]). */
    val category: String,
    @StringRes val nameRes: Int,
    @StringRes val descriptionRes: Int,
    @StringRes val categoryRes: Int,
)

/**
 * Curated starter rule templates, one per hero use case, covering every [ActionType][dev.gaferneira.notificapp.domain.model.ActionType].
 * Templates ride the same decode pipeline as file/clipboard import (fresh IDs), but unlike
 * imported files they are bundled and trusted: the editor keeps each template's own `isDryRun` flag
 * instead of forcing dry-run.
 */
object RuleTemplates {
    val all: List<RuleTemplateInfo> = listOf(
        RuleTemplateInfo(
            assetFileName = "bank-payment-tracker.json",
            name = "Bank payment tracker",
            description = "Extracts the amount and date from your bank's payment notifications into a searchable dataset.",
            category = "Finance",
            nameRes = R.string.template_bank_payment_name,
            descriptionRes = R.string.template_bank_payment_description,
            categoryRes = R.string.template_category_finance,
        ),
        RuleTemplateInfo(
            assetFileName = "large-purchase-alert.json",
            name = "Large purchase alert",
            description = "Flashes the torch and records the amount when a card purchase is over 200.",
            category = "Finance",
            nameRes = R.string.template_large_purchase_name,
            descriptionRes = R.string.template_large_purchase_description,
            categoryRes = R.string.template_category_finance,
        ),
        RuleTemplateInfo(
            assetFileName = "bill-due-today.json",
            name = "Bills due today",
            description = "Reads out bill reminders whose due date is today, and keeps the amount and due date of every bill.",
            category = "Reminders",
            nameRes = R.string.template_bill_due_name,
            descriptionRes = R.string.template_bill_due_description,
            categoryRes = R.string.template_category_reminders,
        ),
        RuleTemplateInfo(
            assetFileName = "appointment-tracker.json",
            name = "Appointment tracker",
            description = "Saves the date and time of appointment, reservation and booking notifications in one list.",
            category = "Reminders",
            nameRes = R.string.template_appointment_name,
            descriptionRes = R.string.template_appointment_description,
            categoryRes = R.string.template_category_reminders,
        ),
        RuleTemplateInfo(
            assetFileName = "package-delivery-tracker.json",
            name = "Package delivery tracker",
            description = "Pulls out the tracking number, expected date and whether it arrived, so every package ends up in one searchable place.",
            category = "Deliveries",
            nameRes = R.string.template_package_delivery_name,
            descriptionRes = R.string.template_package_delivery_description,
            categoryRes = R.string.template_category_deliveries,
        ),
        RuleTemplateInfo(
            assetFileName = "delivery-updates.json",
            name = "Delivery updates",
            description = "Adds Share and Copy buttons for the tracking number on delivery notifications. " +
                "Select your carrier apps in the next step.",
            category = "Deliveries",
            nameRes = R.string.template_delivery_updates_name,
            descriptionRes = R.string.template_delivery_updates_description,
            categoryRes = R.string.template_category_deliveries,
        ),
        RuleTemplateInfo(
            assetFileName = "data-usage-tracker.json",
            name = "Mobile data usage",
            description = "Records how much mobile data you have used and your plan size from your carrier's usage alerts.",
            category = "Usage",
            nameRes = R.string.template_data_usage_name,
            descriptionRes = R.string.template_data_usage_description,
            categoryRes = R.string.template_category_usage,
        ),
        RuleTemplateInfo(
            assetFileName = "mute-promotions.json",
            name = "Mute promotional notifications",
            description = "Automatically dismisses notifications that look like sales or promotions.",
            category = "Noise control",
            nameRes = R.string.template_mute_promotions_name,
            descriptionRes = R.string.template_mute_promotions_description,
            categoryRes = R.string.template_category_noise,
        ),
        RuleTemplateInfo(
            assetFileName = "snooze-digests.json",
            name = "Snooze newsletters and digests",
            description = "Holds back newsletter and digest notifications for 4 hours so they arrive in a batch.",
            category = "Noise control",
            nameRes = R.string.template_snooze_digests_name,
            descriptionRes = R.string.template_snooze_digests_description,
            categoryRes = R.string.template_category_noise,
        ),
        RuleTemplateInfo(
            assetFileName = "flash-verification-codes.json",
            name = "Flash alert for verification codes",
            description = "Flashes the camera torch when a one-time verification code arrives.",
            category = "Security",
            nameRes = R.string.template_flash_codes_name,
            descriptionRes = R.string.template_flash_codes_description,
            categoryRes = R.string.template_category_security,
        ),
        RuleTemplateInfo(
            assetFileName = "copy-otp-and-dismiss.json",
            name = "Copy verification codes",
            description = "Copies the one-time code to the clipboard and dismisses the notification. Codes are also saved to the rule's data.",
            category = "Security",
            nameRes = R.string.template_copy_codes_name,
            descriptionRes = R.string.template_copy_codes_description,
            categoryRes = R.string.template_category_security,
        ),
        RuleTemplateInfo(
            assetFileName = "wake-for-urgent-alerts.json",
            name = "Wake me for urgent alerts",
            description = "Rings a full alarm when a notification is marked urgent or an emergency, even on silent, unless it says it is not urgent.",
            category = "Alerts",
            nameRes = R.string.template_urgent_alerts_name,
            descriptionRes = R.string.template_urgent_alerts_description,
            categoryRes = R.string.template_category_alerts,
        ),
        RuleTemplateInfo(
            assetFileName = "batch-news-every-2h.json",
            name = "Batch news every 2 hours",
            description = "Delivers news notifications together every 2 hours, from 8:00 to 22:00.",
            category = "Noise control",
            nameRes = R.string.template_batch_news_name,
            descriptionRes = R.string.template_batch_news_description,
            categoryRes = R.string.template_category_noise,
        ),
        RuleTemplateInfo(
            assetFileName = "hold-until-5pm.json",
            name = "Hold until 5 PM",
            description = "Holds back notifications that can wait and delivers them together at 5 PM.",
            category = "Noise control",
            nameRes = R.string.template_hold_until_5pm_name,
            descriptionRes = R.string.template_hold_until_5pm_description,
            categoryRes = R.string.template_category_noise,
        ),
        RuleTemplateInfo(
            assetFileName = "throttle-chatty-group.json",
            name = "Cooldown for a noisy group chat",
            description = "Lets one notification through, then drops the rest for 2 minutes. Set the group name in the condition.",
            category = "Noise control",
            nameRes = R.string.template_throttle_chat_name,
            descriptionRes = R.string.template_throttle_chat_description,
            categoryRes = R.string.template_category_noise,
        ),
        RuleTemplateInfo(
            assetFileName = "device-alert-sound-vibration.json",
            name = "Device alert with sound and vibration",
            description = "Plays the alarm sound and vibrates when a notification says your device is fully charged.",
            category = "Alerts",
            nameRes = R.string.template_device_alert_name,
            descriptionRes = R.string.template_device_alert_description,
            categoryRes = R.string.template_category_alerts,
        ),
        RuleTemplateInfo(
            assetFileName = "partner-priority-reminder.json",
            name = "Priority messages from someone",
            description = "Rings an alarm for messages from a person you choose, on weekdays from 9:00 to 21:00. Set the name in the condition.",
            category = "Alerts",
            nameRes = R.string.template_priority_person_name,
            descriptionRes = R.string.template_priority_person_description,
            categoryRes = R.string.template_category_alerts,
        ),
        RuleTemplateInfo(
            assetFileName = "forward-to-another-device.json",
            name = "Forward to another device",
            description = "Sends matching notifications to another phone or computer through ntfy.sh. " +
                "Pick the apps in the next step, then install the ntfy app on the other device and subscribe to the topic shown in the Send webhook action. " +
                "Messages pass through the ntfy.sh server, and sharing this rule shares the topic.",
            category = "Alerts",
            nameRes = R.string.template_forward_to_another_device_name,
            descriptionRes = R.string.template_forward_to_another_device_description,
            categoryRes = R.string.template_category_alerts,
        ),
        RuleTemplateInfo(
            assetFileName = "send-to-tasker-or-macrodroid.json",
            name = "Send to Tasker or MacroDroid",
            description = "Set up an Intent Received trigger in Tasker or MacroDroid to use matching notifications in an automation.",
            category = "Alerts",
            nameRes = R.string.template_send_to_tasker_or_macrodroid_name,
            descriptionRes = R.string.template_send_to_tasker_or_macrodroid_description,
            categoryRes = R.string.template_category_alerts,
        ),
        RuleTemplateInfo(
            assetFileName = "push-to-my-other-devices-with-ntfy.json",
            name = "Push to my other devices with ntfy",
            description = "Install ntfy on both devices and subscribe to the topic shown in the action to receive matching notifications.",
            category = "Alerts",
            nameRes = R.string.template_push_to_my_other_devices_with_ntfy_name,
            descriptionRes = R.string.template_push_to_my_other_devices_with_ntfy_description,
            categoryRes = R.string.template_category_alerts,
        ),
        RuleTemplateInfo(
            assetFileName = "send-to-home-assistant.json",
            name = "Send to Home Assistant",
            description = "Add the action to the Last update trigger sensor in the Companion app to use matching notifications in Home Assistant.",
            category = "Alerts",
            nameRes = R.string.template_send_to_home_assistant_name,
            descriptionRes = R.string.template_send_to_home_assistant_description,
            categoryRes = R.string.template_category_alerts,
        ),
    )

    fun find(assetFileName: String): RuleTemplateInfo? = all.firstOrNull { it.assetFileName == assetFileName }

    /** Localized label resource for an English [category] key from [all]. */
    @StringRes
    fun categoryLabelRes(category: String): Int? = all.firstOrNull { it.category == category }?.categoryRes
}
