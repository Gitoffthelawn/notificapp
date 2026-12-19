package dev.gaferneira.notificapp.core.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import dev.gaferneira.notificapp.core.data.local.entity.WebhookDeliveryEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for the `webhook_deliveries` queue/journal. Mirrors [WebhookDao]'s
 * no-separate-`update`-method pattern: `updateFailure` is a targeted column update instead, since
 * a full-row REPLACE would require the caller to re-read the row first for no benefit.
 */
@Dao
internal interface WebhookDeliveryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE) // replace-ok: leaf table, no cascade children
    suspend fun insert(delivery: WebhookDeliveryEntity)

    @Query("SELECT * FROM webhook_deliveries WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): WebhookDeliveryEntity?

    // Success deletes its row (markDelivered), so every row still present is unresolved -
    // PENDING (crashed before its worker ran), waiting (NETWORK) or FAILED (SERVER/CLIENT) - and the
    // retry sweep must re-enqueue all of them (not filtered by failure_type).
    @Query("SELECT * FROM webhook_deliveries")
    suspend fun getAllUnresolved(): List<WebhookDeliveryEntity>

    /** Unresolved deliveries per webhook, re-emitting on every queue change. Webhooks with none are omitted. */
    @Query("SELECT webhook_id AS webhookId, COUNT(*) AS count FROM webhook_deliveries GROUP BY webhook_id")
    fun observeUnresolvedCounts(): Flow<List<WebhookPendingCount>>

    @Query("UPDATE webhook_deliveries SET failure_type = NULL WHERE id = :id AND failure_type IS :failureType AND attempt_count = :attemptCount AND last_attempt_at IS :lastAttemptAt")
    suspend fun claimForRetry(id: String, failureType: String?, attemptCount: Int, lastAttemptAt: Long?): Int

    @Query("DELETE FROM webhook_deliveries WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query(
        "UPDATE webhook_deliveries SET failure_type = :failureType, attempt_count = :attemptCount, " +
            "last_attempt_at = :at WHERE id = :id",
    )
    suspend fun updateFailure(id: String, failureType: String, attemptCount: Int, at: Long)
}

/** Projection for [WebhookDeliveryDao.observeUnresolvedCounts]. */
internal data class WebhookPendingCount(val webhookId: String, val count: Int)
