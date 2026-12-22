package dev.gaferneira.notificapp.core.notification.outbound

import dev.gaferneira.notificapp.domain.model.Rule

interface OutboundReviewNotifier {
    /** Returns true when the alert was posted. */
    fun post(rule: Rule, destinationLabel: String?): Boolean

    /** Removes the rule's review alert, if still shown: the owner has opened the rule. */
    fun cancelReview(ruleId: String)
}
