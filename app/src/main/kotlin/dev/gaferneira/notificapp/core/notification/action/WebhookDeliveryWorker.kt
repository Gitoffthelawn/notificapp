package dev.gaferneira.notificapp.core.notification.action

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.core.network.DeliveryResult
import dev.gaferneira.notificapp.core.network.WebhookDeliveryClient
import dev.gaferneira.notificapp.domain.model.WebhookDelivery
import dev.gaferneira.notificapp.domain.model.WebhookDeliveryStatus
import dev.gaferneira.notificapp.domain.model.WebhookFailureType
import dev.gaferneira.notificapp.domain.repository.WebhookDeliveryRepository
import dev.gaferneira.notificapp.domain.repository.WebhookRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import timber.log.Timber
import androidx.work.ListenableWorker.Result as WorkResult

/**
 * Attempts one delivery of the `webhook_deliveries` row referenced by [KEY_DELIVERY_ID],
 * classifying the outcome and mapping it to a WorkManager [WorkResult] + the persisted queue +
 * the webhook's tri-state indicator.
 *
 * `runAttemptCount` is NOT the source of truth for the server-retry cap - the persisted row's
 * `attemptCount` is, since a fresh [WebhookDeliveryEnqueuer]-built [androidx.work.WorkRequest] per
 * attempt resets `runAttemptCount` back to 0 every time.
 * [WorkResult.retry] is never used: a network-classified failure (target unreachable from here,
 * e.g. a LAN-only host while away) is re-enqueued on a fixed [NETWORK_RETRY_DELAY_MS] cadence with
 * no attempt cap, and is retried sooner by `WebhookRetryTrigger` when the device's network changes.
 * Delayed re-enqueues use [ExistingWorkPolicy.APPEND_OR_REPLACE] so they never cancel this running
 * attempt. Delivery is at-least-once (see [WebhookDeliveryEnqueuer]).
 */
@HiltWorker
@Suppress("LongParameterList") // Hilt worker: assisted (context, params) + 4 collaborators + injected dispatcher, mirrors ProcessNotificationUseCase's precedent
internal class WebhookDeliveryWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val deliveryRepo: WebhookDeliveryRepository,
    private val webhookRepo: WebhookRepository,
    private val deliveryClient: WebhookDeliveryClient,
    private val enqueuer: WebhookDeliveryEnqueuer,
    @Dispatcher(DispatcherType.IO) private val io: CoroutineDispatcher,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): WorkResult = withContext(io) {
        val deliveryId = inputData.getString(KEY_DELIVERY_ID)
        if (deliveryId.isNullOrBlank()) {
            Timber.e("WebhookDeliveryWorker started without a delivery id")
            return@withContext WorkResult.failure()
        }

        val delivery = deliveryRepo.getById(deliveryId).getOrNull()
        if (delivery == null) {
            // Row already resolved (delivered/dropped) or never persisted - nothing to do.
            Timber.d("Webhook delivery $deliveryId no longer queued, skipping")
            return@withContext WorkResult.success()
        }

        // A stale recovery request must not resend a terminal row. Manual retries clear its type.
        if (delivery.failureType == WebhookFailureType.CLIENT ||
            (delivery.failureType == WebhookFailureType.SERVER && delivery.attemptCount > SERVER_RETRY_DELAYS_MS.size)
        ) {
            return@withContext WorkResult.success()
        }

        val webhook = webhookRepo.getWebhook(delivery.webhookId).getOrNull()
        if (webhook == null) {
            Timber.w("Webhook ${delivery.webhookId} no longer exists, dropping delivery $deliveryId")
            deliveryRepo.drop(deliveryId)
            return@withContext WorkResult.failure()
        }

        when (deliveryClient.post(webhook, delivery.payload)) {
            is DeliveryResult.Delivered -> onDelivered(delivery.id, webhook.id)
            DeliveryResult.NetworkError -> onNetworkError(delivery)
            is DeliveryResult.ServerError -> onServerError(delivery, webhook.id)
            is DeliveryResult.ClientError -> onClientError(delivery, webhook.id, WebhookFailureType.CLIENT)
            DeliveryResult.LocalNetworkDenied -> onClientError(delivery, webhook.id, WebhookFailureType.LOCAL_NETWORK)
        }
    }

    private suspend fun onDelivered(deliveryId: String, webhookId: String): WorkResult {
        deliveryRepo.markDelivered(deliveryId)
        webhookRepo.updateDeliveryStatus(webhookId, WebhookDeliveryStatus.DELIVERED, System.currentTimeMillis())
            .onFailure { Timber.w("Failed to update delivery status for webhook $webhookId") }
        return WorkResult.success()
    }

    private suspend fun onNetworkError(delivery: WebhookDelivery): WorkResult {
        // The target is not reachable from here: wait on a fixed cadence without consuming the
        // server-retry budget (attemptCount unchanged). The enqueuer persists the NETWORK row.
        Timber.d("Network error delivering webhook delivery ${delivery.id}, retrying in 15 minutes")
        val scheduled = enqueuer.enqueue(
            delivery.copy(failureType = WebhookFailureType.NETWORK, lastAttemptAt = System.currentTimeMillis()),
            initialDelayMillis = NETWORK_RETRY_DELAY_MS,
            existingWorkPolicy = ExistingWorkPolicy.APPEND_OR_REPLACE,
        )
        return if (scheduled.isSuccess) WorkResult.success() else WorkResult.failure()
    }

    private suspend fun onServerError(delivery: WebhookDelivery, webhookId: String): WorkResult {
        val at = System.currentTimeMillis()
        val nextAttempt = delivery.attemptCount + 1
        val retryDelay = SERVER_RETRY_DELAYS_MS.getOrNull(delivery.attemptCount)
        return if (retryDelay != null) {
            val scheduled = enqueuer.enqueue(
                delivery.copy(failureType = WebhookFailureType.SERVER, attemptCount = nextAttempt, lastAttemptAt = at),
                initialDelayMillis = retryDelay,
                existingWorkPolicy = ExistingWorkPolicy.APPEND_OR_REPLACE,
            )
            if (scheduled.isSuccess) WorkResult.success() else WorkResult.failure()
        } else {
            deliveryRepo.markFailed(delivery.id, WebhookFailureType.SERVER, nextAttempt, at)
            webhookRepo.updateDeliveryStatus(webhookId, WebhookDeliveryStatus.UNREACHABLE, at)
                .onFailure { Timber.w("Failed to update delivery status for webhook $webhookId") }
            WorkResult.failure()
        }
    }

    private suspend fun onClientError(delivery: WebhookDelivery, webhookId: String, failureType: String): WorkResult {
        val at = System.currentTimeMillis()
        deliveryRepo.markFailed(delivery.id, failureType, delivery.attemptCount, at)
        webhookRepo.updateDeliveryStatus(webhookId, WebhookDeliveryStatus.CONFIG_ERROR, at)
            .onFailure { Timber.w("Failed to update delivery status for webhook $webhookId") }
        return WorkResult.failure()
    }

    companion object {
        /** [androidx.work.Data] key carrying the `webhook_deliveries` row id - never the payload itself. */
        const val KEY_DELIVERY_ID = "delivery_id"

        /** Fixed wait between attempts while the target is unreachable (network-classified failures). */
        const val NETWORK_RETRY_DELAY_MS = 15L * 60_000L

        /**
         * Roadmap-locked retry schedule for server-classified failures: one retry per entry (1m,
         * 5m, 30m), indexed by the row's `attemptCount`. Once every delay is used, the next server
         * failure marks the delivery failed (UNREACHABLE).
         */
        internal val SERVER_RETRY_DELAYS_MS = listOf(1L, 5L, 30L).map { it * 60_000L }
    }
}
