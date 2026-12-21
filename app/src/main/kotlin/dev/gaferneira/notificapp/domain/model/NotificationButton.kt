package dev.gaferneira.notificapp.domain.model

data class NotificationButton(val label: String, val semanticType: ButtonSemanticType?)

enum class ButtonSemanticType(val key: String) {
    MARK_AS_READ("mark_as_read"),
    MARK_AS_UNREAD("mark_as_unread"),
    DELETE("delete"),
    ARCHIVE("archive"),
    MUTE("mute"),
    UNMUTE("unmute"),
    THUMBS_UP("thumbs_up"),
    THUMBS_DOWN("thumbs_down"),
    CALL("call"),
    ;

    companion object {
        fun fromKey(key: String?): ButtonSemanticType? = entries.firstOrNull { it.key == key }
    }
}
