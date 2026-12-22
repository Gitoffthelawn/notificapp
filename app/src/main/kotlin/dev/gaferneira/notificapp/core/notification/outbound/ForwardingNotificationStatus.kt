package dev.gaferneira.notificapp.core.notification.outbound

fun interface ForwardingNotificationStatus {
    fun availability(): Availability

    enum class Availability { ENABLED, APP_BLOCKED, CHANNEL_BLOCKED }
}
