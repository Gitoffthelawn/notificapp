package dev.gaferneira.notificapp.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * What the posting app says a notification is, from its declared category. Nothing is guessed from
 * the text, style or package.
 *
 * @property category The `android.app.Notification.CATEGORY_*` value, mirrored here because the
 *   domain has no Android imports; null for [NOT_SPECIFIED].
 */
@Serializable
enum class NotificationKind(val category: String?) {
    @SerialName("message")
    MESSAGE("msg"),

    @SerialName("call")
    CALL("call"),

    @SerialName("missed_call")
    MISSED_CALL("missed_call"),

    @SerialName("email")
    EMAIL("email"),

    @SerialName("reminder")
    REMINDER("reminder"),

    @SerialName("event")
    EVENT("event"),

    @SerialName("alarm")
    ALARM("alarm"),

    @SerialName("promotion")
    PROMOTION("promo"),

    @SerialName("social")
    SOCIAL("social"),

    /** The app declared no category, or one that is not offered here. */
    @SerialName("not_specified")
    NOT_SPECIFIED(null),
    ;

    companion object {
        /** The kind of a declared [category]; `""` (none declared) and values not offered are [NOT_SPECIFIED]. */
        fun fromCategory(category: String): NotificationKind = entries.firstOrNull { it.category == category } ?: NOT_SPECIFIED
    }
}
