package dev.gaferneira.notificapp.core.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Room entity representing a captured notification.
 *
 * @property id Unique identifier
 * @property packageName Package name of the app
 * @property appName Display name of the app
 * @property title Notification title
 * @property content Notification content text
 * @property rawContent Full raw text representation
 * @property timestamp When notification was received
 * @property isProcessed Whether processed by rules
 * @property appliedRulesCount Number of rules applied to this notification
 * @property utcOffsetMinutes Zone offset from UTC in minutes at capture time (see `Notification.utcOffsetMinutes`)
 * @property contentHash MD5 hash of package/title/content, precomputed at write time so
 *   deduplication can be answered by a `SELECT EXISTS(...)` query instead of re-hashing rows (PERF-006)
 * @property category Declared category (see `Notification.category`); null for rows and backups from before
 *   schema 3, which is different from `""` (the app declared none)
 */
@Entity(
    tableName = "notifications",
    indices = [
        Index(value = ["package_name", "timestamp"]), // For filtering by app and sorting
        Index(value = ["is_processed", "timestamp"]), // Unprocessed queue (oldest first) and processed-in-window counts
        Index(value = ["timestamp"]), // For time-based queries
        Index(value = ["package_name", "content_hash", "timestamp"]), // For dedup existence checks
    ],
)
@Serializable
internal data class NotificationEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "package_name")
    val packageName: String,

    @ColumnInfo(name = "app_name")
    val appName: String,

    @ColumnInfo(name = "title")
    val title: String?,

    @ColumnInfo(name = "content")
    val content: String?,

    @ColumnInfo(name = "raw_content")
    val rawContent: String,

    @ColumnInfo(name = "timestamp")
    val timestamp: Long,

    @ColumnInfo(name = "is_processed")
    val isProcessed: Boolean = false,

    @ColumnInfo(name = "applied_rules_count", defaultValue = "0")
    val appliedRulesCount: Int = 0,

    @ColumnInfo(name = "sbn_key")
    val sbnKey: String? = null,

    @ColumnInfo(name = "content_hash", defaultValue = "''")
    val contentHash: String = "",

    @ColumnInfo(name = "utc_offset_minutes", defaultValue = "0")
    val utcOffsetMinutes: Int = 0,

    @ColumnInfo(name = "action_buttons", defaultValue = "'[]'")
    val actionButtons: String = "[]",

    @ColumnInfo(name = "category")
    val category: String? = null,
)
