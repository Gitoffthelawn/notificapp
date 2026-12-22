package dev.gaferneira.notificapp.core.notification.outbound

interface ForwardingIndicatorNotifier {
    fun show(ruleCount: Int, sentToday: Int)
    fun cancel()
}
