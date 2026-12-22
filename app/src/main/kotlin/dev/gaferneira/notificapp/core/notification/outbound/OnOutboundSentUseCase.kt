package dev.gaferneira.notificapp.core.notification.outbound

import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.repository.OutboundReviewRepository
import dev.gaferneira.notificapp.domain.repository.OutboundSendCounter
import java.time.LocalDate
import javax.inject.Inject

/** Records an accepted outbound enqueue and refreshes the device's safeguards. */
class OnOutboundSentUseCase @Inject constructor(
    private val counter: OutboundSendCounter,
    private val reconcile: ReconcileForwardingIndicatorUseCase,
    private val reviews: OutboundReviewRepository,
    private val reviewNotifier: OutboundReviewNotifier,
) {
    suspend operator fun invoke(rule: Rule?, destinationLabel: String?) {
        counter.increment(LocalDate.now())
        reconcile()
        if (rule != null) {
            reviews.postFirstSendAlert(rule.id) { reviewNotifier.post(rule, destinationLabel) }
        }
    }
}
