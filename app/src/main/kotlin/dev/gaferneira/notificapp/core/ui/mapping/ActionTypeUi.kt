package dev.gaferneira.notificapp.core.ui.mapping

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.NotificationsPaused
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.ui.graphics.vector.ImageVector
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.QuickActionKind

/**
 * UI metadata for an [ActionType]: label and one-line description (as string resources, resolved with
 * `stringResource` at the point they're rendered), and icon. Single source of truth
 * shared by the action type-picker sheet and the Do-section action cards, so the wording and
 * iconography stay consistent. `SAVE_DATA` is presented to users as "Extract data".
 */
data class ActionTypeUi(
    val type: ActionType,
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
    val icon: ImageVector,
)

@Suppress("CyclomaticComplexMethod") // flat exhaustive when over the action types
fun ActionType.ui(): ActionTypeUi = when (this) {
    ActionType.SAVE_DATA -> actionTypeUi(R.string.action_type_save_data_label, R.string.action_type_save_data_description, Icons.Default.Save)
    ActionType.CREATE_ALARM -> actionTypeUi(R.string.action_type_create_alarm_label, R.string.action_type_create_alarm_description, Icons.Default.Alarm)
    ActionType.DISMISS_NOTIFICATION -> actionTypeUi(R.string.action_type_dismiss_label, R.string.action_type_dismiss_description, Icons.Default.Delete)
    ActionType.MUTE_NOTIFICATION -> actionTypeUi(R.string.action_type_mute_label, R.string.action_type_mute_description, Icons.AutoMirrored.Filled.VolumeOff)
    ActionType.KEEP_LATEST -> actionTypeUi(R.string.action_type_keep_latest_label, R.string.action_type_keep_latest_description, Icons.Default.FilterNone)
    ActionType.SNOOZE_NOTIFICATION -> actionTypeUi(R.string.action_type_snooze_label, R.string.action_type_snooze_description, Icons.Default.NotificationsPaused)
    ActionType.FLASH_ALERT -> actionTypeUi(R.string.action_type_flash_label, R.string.action_type_flash_description, Icons.Default.FlashOn)
    ActionType.SEND_BROADCAST -> actionTypeUi(R.string.action_type_broadcast_label, R.string.action_type_broadcast_description, Icons.Default.Share)
    ActionType.SEND_WEBHOOK -> actionTypeUi(R.string.action_type_webhook_label, R.string.action_type_webhook_description, Icons.AutoMirrored.Filled.Send)
    ActionType.READ_ALOUD -> actionTypeUi(R.string.action_type_read_aloud_label, R.string.action_type_read_aloud_description, Icons.Default.RecordVoiceOver)
    ActionType.SEND_REPLY -> actionTypeUi(R.string.action_type_send_reply_label, R.string.action_type_send_reply_description, Icons.AutoMirrored.Filled.Reply)
    ActionType.TAP_NOTIFICATION_ACTION -> actionTypeUi(R.string.action_type_tap_notification_action_label, R.string.action_type_tap_notification_action_description, Icons.Default.TouchApp)
    ActionType.OPEN_NOTIFICATION -> actionTypeUi(R.string.action_type_open_notification_label, R.string.action_type_open_notification_description, Icons.AutoMirrored.Filled.OpenInNew)
    ActionType.OPEN_APP -> actionTypeUi(R.string.action_type_open_app_label, R.string.action_type_open_app_description, Icons.Default.Apps)
    ActionType.QUICK_ACTIONS -> actionTypeUi(R.string.action_type_quick_actions_label, R.string.action_type_quick_actions_description, Icons.Default.Bolt)
    ActionType.COPY_TO_CLIPBOARD -> actionTypeUi(R.string.action_type_copy_to_clipboard_label, R.string.action_type_copy_to_clipboard_description, Icons.Default.ContentCopy)
}

private fun ActionType.actionTypeUi(@StringRes labelRes: Int, @StringRes descriptionRes: Int, icon: ImageVector) = ActionTypeUi(type = this, labelRes = labelRes, descriptionRes = descriptionRes, icon = icon)

/**
 * Action types that can still be added through the picker, enforcing at most one action per type.
 */
fun availableActionTypes(configured: List<ActionType>): List<ActionType> = ActionType.entries.filter { it !in configured }

enum class ActionTypeGroup(@StringRes val titleRes: Int) {
    HANDLE_NOTIFICATION(R.string.rule_editor_action_group_handle_notification),
    GET_ATTENTION(R.string.rule_editor_action_group_get_attention),
    CAPTURE_AND_SHARE(R.string.rule_editor_action_group_capture_and_share),
}

fun ActionType.group(): ActionTypeGroup = when (this) {
    ActionType.DISMISS_NOTIFICATION,
    ActionType.MUTE_NOTIFICATION,
    ActionType.KEEP_LATEST,
    ActionType.SNOOZE_NOTIFICATION,
    ActionType.TAP_NOTIFICATION_ACTION,
    ActionType.OPEN_NOTIFICATION,
    ActionType.OPEN_APP,
    ActionType.SEND_REPLY,
    -> ActionTypeGroup.HANDLE_NOTIFICATION

    ActionType.CREATE_ALARM,
    ActionType.FLASH_ALERT,
    ActionType.READ_ALOUD,
    ActionType.QUICK_ACTIONS,
    -> ActionTypeGroup.GET_ATTENTION

    ActionType.SAVE_DATA,
    ActionType.COPY_TO_CLIPBOARD,
    ActionType.SEND_WEBHOOK,
    ActionType.SEND_BROADCAST,
    -> ActionTypeGroup.CAPTURE_AND_SHARE
}

fun actionTypeSections(): List<Pair<ActionTypeGroup, List<ActionType>>> = listOf(
    ActionType.DISMISS_NOTIFICATION,
    ActionType.MUTE_NOTIFICATION,
    ActionType.KEEP_LATEST,
    ActionType.SNOOZE_NOTIFICATION,
    ActionType.TAP_NOTIFICATION_ACTION,
    ActionType.OPEN_NOTIFICATION,
    ActionType.OPEN_APP,
    ActionType.SEND_REPLY,
    ActionType.CREATE_ALARM,
    ActionType.FLASH_ALERT,
    ActionType.READ_ALOUD,
    ActionType.QUICK_ACTIONS,
    ActionType.SAVE_DATA,
    ActionType.COPY_TO_CLIPBOARD,
    ActionType.SEND_WEBHOOK,
    ActionType.SEND_BROADCAST,
).groupBy(ActionType::group).toList()

@StringRes
internal fun QuickActionKind.defaultLabelRes(): Int = when (this) {
    QuickActionKind.CALENDAR -> R.string.quick_actions_button_calendar
    QuickActionKind.SHARE -> R.string.quick_actions_button_share
    QuickActionKind.COPY -> R.string.quick_actions_button_copy
    QuickActionKind.MAPS -> R.string.quick_actions_button_maps
    QuickActionKind.DIAL -> R.string.quick_actions_button_dial
    QuickActionKind.OPEN_LINK -> R.string.quick_actions_button_open_link
    QuickActionKind.DETAILS -> R.string.quick_actions_button_details
}
