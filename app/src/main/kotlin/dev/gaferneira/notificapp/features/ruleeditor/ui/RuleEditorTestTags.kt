package dev.gaferneira.notificapp.features.ruleeditor.ui

import dev.gaferneira.notificapp.domain.model.BroadcastPreset

/**
 * Test tags of the rule editor, for Compose UI tests that cannot target a stable visible string
 * (repeated labels, icon-only controls). Visible strings stay the primary selector for the E2E
 * robot; tags only complement them.
 */
object RuleEditorTestTags {
    const val BROADCAST_SHEET = "broadcast_sheet"
    const val BROADCAST_CONFIRM = "broadcast_confirm"
    const val BROADCAST_PRIVACY = "broadcast_privacy"
    const val BROADCAST_SETUP = "broadcast_setup"
    const val BROADCAST_COPY = "broadcast_copy"
    const val BROADCAST_REPLACE_DIALOG = "broadcast_replace_dialog"
    const val BROADCAST_ADD_VALUE = "broadcast_add_value"
    const val BROADCAST_TOPIC = "broadcast_topic"
    const val BROADCAST_GENERATE_TOPIC = "broadcast_generate_topic"
    const val BROADCAST_ACTION = "broadcast_action"
    const val BROADCAST_TARGET = "broadcast_target"

    fun broadcastPreset(preset: BroadcastPreset) = "broadcast_preset_${preset.id}"
    fun broadcastKey(id: Int) = "broadcast_key_$id"
    fun broadcastValue(id: Int) = "broadcast_value_$id"
    fun broadcastRemove(id: Int) = "broadcast_remove_$id"

    const val SCREEN = "ruleEditor.screen"
    const val TOP_BAR = "ruleEditor.topBar"
    const val BOTTOM_BAR = "ruleEditor.bottomBar"
    const val STEP_INDICATOR = "ruleEditor.stepIndicator"
    const val NAME_FIELD = "ruleEditor.nameField"
    const val WHEN_SECTION = "ruleEditor.whenSection"
    const val DO_SECTION = "ruleEditor.doSection"
    const val ADVANCED_SECTION = "ruleEditor.advancedSection"
    const val ADD_CONDITION = "ruleEditor.addCondition"
    const val ADD_ACTION = "ruleEditor.addAction"
    const val PRIMARY_ACTION = "ruleEditor.primaryAction"
    const val SECONDARY_ACTION = "ruleEditor.secondaryAction"
    const val OPEN_NOTIFICATION_AVAILABILITY = "ruleEditor.openNotification.availability"
    const val OPEN_NOTIFICATION_ENABLE_NOTIFICATIONS = "ruleEditor.openNotification.enableNotifications"
    const val OPEN_NOTIFICATION_AUTOMATIC_SWITCH = "ruleEditor.openNotification.automaticSwitch"
    const val OPEN_NOTIFICATION_ASK = "ruleEditor.openNotification.ask"
    const val OPEN_NOTIFICATION_SKIP = "ruleEditor.openNotification.skip"
    const val OPEN_APP_CHOOSER = "ruleEditor.openApp.chooser"
    const val OPEN_APP_MISSING = "ruleEditor.openApp.missing"
    const val OPEN_APP_CONFIRM = "ruleEditor.openApp.confirm"
    const val MUTE_CONFIRM = "ruleEditor.mute.confirm"
    const val MUTE_EVERY_MATCH = "ruleEditor.mute.everyMatch"
    const val MUTE_ONLY_REPEATS = "ruleEditor.mute.onlyRepeats"
    const val MUTE_ALERT_AFTER_READ = "ruleEditor.mute.alertAfterRead"
    const val SNOOZE_SWITCH_TO_MUTE = "ruleEditor.snooze.switchToMute"
    const val MUTE_SILENCE_QUESTION = "ruleEditor.mute.silenceQuestion"
    const val MUTE_APP_SETTINGS = "ruleEditor.mute.appSettings"
    const val MUTE_SYSTEM_SETTINGS = "ruleEditor.mute.systemSettings"
    const val KEEP_LATEST_CONFIRM = "ruleEditor.keepLatest.confirm"
    const val KEEP_LATEST_CONVERSATION = "ruleEditor.keepLatest.conversation"
    const val KEEP_LATEST_APP = "ruleEditor.keepLatest.app"
    const val QUICK_ACTIONS_ADD_BUTTON = "ruleEditor.quickActions.addButton"
    const val QUICK_ACTIONS_SAVE = "ruleEditor.quickActions.save"
    const val QUICK_ACTIONS_ALSO_DISMISS = "ruleEditor.quickActions.alsoDismiss"

    fun quickActionKind(
        index: Int,
        kindKey: String,
    ): String = "ruleEditor.quickActions.button.$index.kind.$kindKey"
}
