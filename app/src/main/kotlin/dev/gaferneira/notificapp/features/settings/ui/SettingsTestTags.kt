package dev.gaferneira.notificapp.features.settings.ui

/** Stable `Modifier.testTag` values for the Settings screens, shared with UI and E2E tests. */
internal object SettingsTestTags {
    // Hub
    const val HUB = "settings_hub"
    const val STATUS_CARD = "settings_status_card"
    const val PAUSE_SWITCH = "settings_pause_switch"
    const val ATTENTION_ACCESS = "settings_attention_access"
    const val ATTENTION_BATTERY = "settings_attention_battery"
    const val GENERAL_CARD = "settings_general_card"
    const val ACTIONS_CARD = "settings_actions_card"
    const val MORE_CARD = "settings_more_card"
    const val ROW_MONITORED_APPS = "settings_row_monitored_apps"
    const val ROW_THEME = "settings_row_theme"
    const val ROW_LANGUAGE = "settings_row_language"
    const val ROW_DATA_STORAGE = "settings_row_data_storage"
    const val ROW_ALARMS = "settings_row_alarms"
    const val ROW_WEBHOOKS = "settings_row_webhooks"
    const val ROW_ABOUT = "settings_row_about"
    const val ABOUT_CRASH_DOT = "settings_about_crash_dot"

    // Choice sheets (theme, language, retention)
    const val CHOICE_SHEET = "settings_choice_sheet"

    fun choiceOption(name: String) = "settings_choice_option_$name"

    // Alarm settings sheet
    const val ALARMS_SHEET = "settings_alarms_sheet"
    const val ALARM_VOLUME_SWITCH = "settings_alarm_volume_switch"

    // Data & storage
    const val DATA_STORAGE = "settings_data_storage"
    const val STORAGE_GRID = "settings_storage_grid"
    const val ROW_RETENTION = "settings_row_retention"
    const val ROW_BACKUP = "settings_row_backup"
    const val ROW_CLEAR_DATA = "settings_row_clear_data"

    // About
    const val ABOUT = "settings_about"
    const val ABOUT_HERO = "settings_about_hero"
    const val ROW_PRIVACY = "settings_row_privacy"
    const val ROW_LICENSES = "settings_row_licenses"
    const val CRASH_REPORT_CARD = "settings_crash_report_card"

    // Open-source licenses
    const val LICENSES_LIST = "settings_licenses_list"
    const val LICENSE_ROW = "settings_license_row"
    const val LICENSE_SHEET = "settings_license_sheet"
}
