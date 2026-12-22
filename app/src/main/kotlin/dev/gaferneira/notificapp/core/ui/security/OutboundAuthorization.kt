package dev.gaferneira.notificapp.core.ui.security

import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.notification.outbound.OutboundReviewNotifier
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.DeviceCredentialStatus
import dev.gaferneira.notificapp.domain.repository.OutboundReviewRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OutboundAuthorization @Inject constructor(
    val credentialStatus: DeviceCredentialStatus,
    val destinationLabel: OutboundDestinationLabel,
    private val reviews: OutboundReviewRepository,
    private val reviewNotifier: OutboundReviewNotifier,
) {
    private val reviewLock = Mutex()

    /** Persist review marks before changing forwarding. Keep them if the write’s outcome is unknown. */
    suspend fun <T> writeWithPendingReviews(ruleIds: Collection<String>, write: suspend () -> Result<T>): Result<T> {
        if (ruleIds.isEmpty()) return write().rethrowCancellation()

        return reviewLock.withLock {
            val newlyPending = reviews.markPending(ruleIds).rethrowCancellation().getOrElse {
                return@withLock Result.failure(it)
            }
            write().rethrowCancellation().onFailure {
                if (newlyPending.isNotEmpty()) {
                    reviews.clearAll(newlyPending).rethrowCancellation()
                        .onFailure { Timber.w(it, "Could not undo outbound rule review marks") }
                }
            }
        }
    }

    suspend fun clear(ruleId: String) = reviewLock.withLock {
        reviews.clear(ruleId).rethrowCancellation()
            .onFailure { Timber.w(it, "Could not clear outbound rule review") }
        reviewNotifier.cancelReview(ruleId)
    }

    private fun <T> Result<T>.rethrowCancellation(): Result<T> = onFailure { if (it is CancellationException) throw it }
}

internal val outboundAuthorizationDenied = UiText.StringResource(R.string.outbound_credential_denied)
