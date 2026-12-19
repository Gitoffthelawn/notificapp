package dev.gaferneira.notificapp.core.notification.action

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gaferneira.notificapp.domain.model.WebhookDelivery
import dev.gaferneira.notificapp.domain.repository.WebhookDeliveryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Writes a new `webhook_deliveries` row (PENDING) and enqueues the [WebhookDeliveryWorker] that
 * will attempt to deliver it, referenced only by the row id (WorkManager's `Data`
 * store is uncapped-unencrypted, so the payload itself never goes through `inputData`).
 *
 * Also used by [WebhookRetrySweepWorker] to re-enqueue rows that already exist (app-open drain),
 * so [enqueue] takes the already-built [WebhookDelivery] rather than constructing one itself.
 *
 * Each delivery has one unique work name, [uniqueWorkName] (`webhook_delivery_<deliveryId>`), so at
 * most one chain of attempts exists per delivery. Delivery is **at-least-once**: re-enqueueing with
 * [ExistingWorkPolicy.REPLACE] while an attempt is in flight cancels that attempt, but a request
 * already on the wire may still reach the target, so the same payload can be received twice.
 */
class WebhookDeliveryEnqueuer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val deliveryRepository: WebhookDeliveryRepository,
) {

    /**
     * Persists [delivery] (insert-or-replace) then enqueues delivery work for its row id, gated on
     * connectivity. Persistence errors are returned to the caller.
     *
     * [initialDelayMillis] lets [WebhookDeliveryWorker] re-enqueue a server-classified failure on
     * the fixed `[1m, 5m, 30m]` schedule - WorkManager's own `EXPONENTIAL` backoff from a
     * 1-minute base can't express that curve.
     *
     * [existingWorkPolicy] decides what happens when work for this delivery already exists:
     * - [ExistingWorkPolicy.KEEP] (default): first enqueue from `SendWebhookActionExecutor`; the id is new.
     * - [ExistingWorkPolicy.REPLACE]: an immediate kick (retry sweep) that supersedes any waiting attempt.
     * - [ExistingWorkPolicy.APPEND_OR_REPLACE]: a re-enqueue made from inside the running attempt
     *   ([WebhookDeliveryWorker]); it must not cancel the attempt that is scheduling it.
     */
    suspend fun enqueue(
        delivery: WebhookDelivery,
        initialDelayMillis: Long = 0L,
        existingWorkPolicy: ExistingWorkPolicy = ExistingWorkPolicy.KEEP,
    ): Result<Unit> {
        val persisted = deliveryRepository.enqueue(delivery)
        if (persisted.isFailure) return persisted
        return scheduleExisting(delivery.id, initialDelayMillis, existingWorkPolicy)
    }

    @Suppress("TooGenericExceptionCaught") // WorkManager reports enqueue failures through Operation.await().
    suspend fun scheduleExisting(
        deliveryId: String,
        delayMillis: Long = 0L,
        policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE,
    ): Result<Unit> = try {
        enqueueWork(deliveryId, delayMillis, policy)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.e(e, "Failed to schedule webhook delivery $deliveryId")
        Result.failure(e)
    }

    suspend fun hasUnfinishedAttempt(deliveryId: String): Boolean = WorkManager.getInstance(context)
        .getWorkInfosForUniqueWorkFlow(uniqueWorkName(deliveryId))
        .first()
        .any { !it.state.isFinished }

    /**
     * True when an attempt for [deliveryId] is executing right now. The retry sweep skips such
     * rows: re-enqueueing with REPLACE would cancel the attempt while its request may already be
     * on the wire, producing a duplicate send.
     */
    suspend fun isAttemptRunning(deliveryId: String): Boolean = WorkManager.getInstance(context)
        .getWorkInfosForUniqueWorkFlow(uniqueWorkName(deliveryId))
        .first()
        .any { it.state == WorkInfo.State.RUNNING }

    private suspend fun enqueueWork(deliveryId: String, initialDelayMillis: Long, existingWorkPolicy: ExistingWorkPolicy) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<WebhookDeliveryWorker>()
            .setInputData(workDataOf(WebhookDeliveryWorker.KEY_DELIVERY_ID to deliveryId))
            .setConstraints(constraints)
            .setInitialDelay(initialDelayMillis, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(uniqueWorkName(deliveryId), existingWorkPolicy, request).await()
    }

    companion object {
        fun uniqueWorkName(deliveryId: String): String = "webhook_delivery_$deliveryId"
    }
}
