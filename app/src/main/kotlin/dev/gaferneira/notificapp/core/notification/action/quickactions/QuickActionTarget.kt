package dev.gaferneira.notificapp.core.notification.action.quickactions

sealed interface QuickActionTarget {
    data class View(
        val uri: String,
    ) : QuickActionTarget

    data class InsertCalendarEvent(
        val title: String,
        val beginEpochMillis: Long,
        val endEpochMillis: Long,
        val allDay: Boolean,
    ) : QuickActionTarget

    data class ShareText(
        val text: String,
    ) : QuickActionTarget

    data class CopyText(
        val text: String,
    ) : QuickActionTarget

    data object OpenDetails : QuickActionTarget
}

sealed interface QuickActionBuild {
    data class Ready(
        val target: QuickActionTarget,
    ) : QuickActionBuild

    data class Dropped(
        val reason: DropReason,
    ) : QuickActionBuild
}

enum class DropReason {
    BLANK_VALUE,
    INVALID_DATE,
    NO_DIGITS,
    INVALID_URL,
}
