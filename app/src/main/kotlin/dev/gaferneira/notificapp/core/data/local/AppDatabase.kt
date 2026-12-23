package dev.gaferneira.notificapp.core.data.local

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import dev.gaferneira.notificapp.core.data.local.converter.RuleTypeConverters
import dev.gaferneira.notificapp.core.data.local.dao.BackupDao
import dev.gaferneira.notificapp.core.data.local.dao.DataBrowserDao
import dev.gaferneira.notificapp.core.data.local.dao.ExtractedFieldValueDao
import dev.gaferneira.notificapp.core.data.local.dao.NotificationDao
import dev.gaferneira.notificapp.core.data.local.dao.RuleDao
import dev.gaferneira.notificapp.core.data.local.dao.RuleExecutionDao
import dev.gaferneira.notificapp.core.data.local.dao.SelectedAppDao
import dev.gaferneira.notificapp.core.data.local.dao.SuggestionDismissalDao
import dev.gaferneira.notificapp.core.data.local.dao.WebhookDao
import dev.gaferneira.notificapp.core.data.local.dao.WebhookDeliveryDao
import dev.gaferneira.notificapp.core.data.local.entity.ExtractedFieldValueEntity
import dev.gaferneira.notificapp.core.data.local.entity.ExtractedFieldValueFtsEntity
import dev.gaferneira.notificapp.core.data.local.entity.NotificationEntity
import dev.gaferneira.notificapp.core.data.local.entity.NotificationFtsEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleActionEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleConditionEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleExecutionEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleFieldEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleTargetAppEntity
import dev.gaferneira.notificapp.core.data.local.entity.SelectedAppEntity
import dev.gaferneira.notificapp.core.data.local.entity.SuggestionDismissalEntity
import dev.gaferneira.notificapp.core.data.local.entity.WebhookDeliveryEntity
import dev.gaferneira.notificapp.core.data.local.entity.WebhookEntity

/**
 * Room database for Notificapp.
 *
 * Evolution policy (ADR 015): v1 is the baseline schema. Every later version bump must be additive, ship an `@AutoMigration` or a hand-written `Migration` in
 * `APP_DATABASE_MIGRATIONS`, commit the exported `app/schemas/**/N.json`, and add a case to
 * `DatabaseMigrationTest`. Never use `OnConflictStrategy.REPLACE` on tables with cascade children.
 */
@Database(
    entities = [
        SelectedAppEntity::class,
        NotificationEntity::class,
        RuleEntity::class,
        RuleTargetAppEntity::class,
        RuleFieldEntity::class,
        RuleConditionEntity::class,
        RuleActionEntity::class,
        RuleExecutionEntity::class,
        ExtractedFieldValueEntity::class,
        NotificationFtsEntity::class,
        ExtractedFieldValueFtsEntity::class,
        WebhookEntity::class,
        WebhookDeliveryEntity::class,
        SuggestionDismissalEntity::class,
    ],
    version = AppDatabase.CURRENT_VERSION,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
@TypeConverters(RuleTypeConverters::class)
internal abstract class AppDatabase : RoomDatabase() {
    abstract fun selectedAppDao(): SelectedAppDao
    abstract fun notificationDao(): NotificationDao
    abstract fun ruleDao(): RuleDao
    abstract fun ruleExecutionDao(): RuleExecutionDao
    abstract fun extractedFieldValueDao(): ExtractedFieldValueDao
    abstract fun dataBrowserDao(): DataBrowserDao
    abstract fun webhookDao(): WebhookDao
    abstract fun webhookDeliveryDao(): WebhookDeliveryDao
    abstract fun suggestionDismissalDao(): SuggestionDismissalDao
    abstract fun backupDao(): BackupDao

    companion object {
        /**
         * Single source of truth for the `@Database(version = ...)` above, for tests/tooling.
         */
        const val CURRENT_VERSION = 3
    }
}
