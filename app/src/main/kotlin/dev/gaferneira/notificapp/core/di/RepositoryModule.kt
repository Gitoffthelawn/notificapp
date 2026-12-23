package dev.gaferneira.notificapp.core.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.gaferneira.notificapp.core.data.repository.ActivityLogRepositoryImpl
import dev.gaferneira.notificapp.core.data.repository.AlarmSoundRepositoryImpl
import dev.gaferneira.notificapp.core.data.repository.DataBrowserRepositoryImpl
import dev.gaferneira.notificapp.core.data.repository.InsightsRepositoryImpl
import dev.gaferneira.notificapp.core.data.repository.InstalledAppsRepositoryImpl
import dev.gaferneira.notificapp.core.data.repository.NotificationRepositoryImpl
import dev.gaferneira.notificapp.core.data.repository.OutboundReviewRepositoryImpl
import dev.gaferneira.notificapp.core.data.repository.RuleExecutionRepositoryImpl
import dev.gaferneira.notificapp.core.data.repository.RuleRepositoryImpl
import dev.gaferneira.notificapp.core.data.repository.RuleTemplateRepositoryImpl
import dev.gaferneira.notificapp.core.data.repository.SelectedAppRepositoryImpl
import dev.gaferneira.notificapp.core.data.repository.StorageStatsRepositoryImpl
import dev.gaferneira.notificapp.core.data.repository.SuggestionDismissalRepositoryImpl
import dev.gaferneira.notificapp.core.data.repository.UserPreferencesRepositoryImpl
import dev.gaferneira.notificapp.core.data.repository.WebhookDeliveryRepositoryImpl
import dev.gaferneira.notificapp.core.data.repository.WebhookRepositoryImpl
import dev.gaferneira.notificapp.domain.repository.ActivityLogRepository
import dev.gaferneira.notificapp.domain.repository.AlarmSoundRepository
import dev.gaferneira.notificapp.domain.repository.DataBrowserRepository
import dev.gaferneira.notificapp.domain.repository.InsightsRepository
import dev.gaferneira.notificapp.domain.repository.InstalledAppsRepository
import dev.gaferneira.notificapp.domain.repository.NotificationRepository
import dev.gaferneira.notificapp.domain.repository.OutboundReviewRepository
import dev.gaferneira.notificapp.domain.repository.OutboundSendCounter
import dev.gaferneira.notificapp.domain.repository.RuleExecutionRepository
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import dev.gaferneira.notificapp.domain.repository.RuleTemplateRepository
import dev.gaferneira.notificapp.domain.repository.SelectedAppRepository
import dev.gaferneira.notificapp.domain.repository.StorageStatsRepository
import dev.gaferneira.notificapp.domain.repository.SuggestionDismissalRepository
import dev.gaferneira.notificapp.domain.repository.UserPreferencesRepository
import dev.gaferneira.notificapp.domain.repository.WebhookDeliveryRepository
import dev.gaferneira.notificapp.domain.repository.WebhookRepository

/**
 * Dagger module for binding repository interfaces to their implementations.
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class RepositoryModule {

    @Binds
    abstract fun bindOutboundReviewRepository(impl: OutboundReviewRepositoryImpl): OutboundReviewRepository

    @Binds
    abstract fun bindOutboundSendCounter(impl: OutboundReviewRepositoryImpl): OutboundSendCounter

    @Binds
    abstract fun bindAlarmSoundRepository(impl: AlarmSoundRepositoryImpl): AlarmSoundRepository

    /**
     * Binds InstalledAppsRepository (the shared installed-apps source for both app pickers).
     */
    @Binds
    abstract fun bindInstalledAppsRepository(impl: InstalledAppsRepositoryImpl): InstalledAppsRepository

    /**
     * Binds SelectedAppRepository interface to its implementation.
     */
    @Binds
    abstract fun bindSelectedAppRepository(impl: SelectedAppRepositoryImpl): SelectedAppRepository

    /**
     * Binds NotificationRepository interface to its implementation.
     */
    @Binds
    abstract fun bindNotificationRepository(impl: NotificationRepositoryImpl): NotificationRepository

    /**
     * Binds RuleRepository interface to its implementation.
     */
    @Binds
    abstract fun bindRuleRepository(impl: RuleRepositoryImpl): RuleRepository

    /**
     * Binds RuleTemplateRepository interface to its implementation.
     */
    @Binds
    abstract fun bindRuleTemplateRepository(impl: RuleTemplateRepositoryImpl): RuleTemplateRepository

    /**
     * Binds UserPreferencesRepository interface to its implementation.
     */
    @Binds
    abstract fun bindUserPreferencesRepository(impl: UserPreferencesRepositoryImpl): UserPreferencesRepository

    /**
     * Binds RuleExecutionRepository interface to its implementation.
     */
    @Binds
    abstract fun bindRuleExecutionRepository(impl: RuleExecutionRepositoryImpl): RuleExecutionRepository

    /**
     * Binds ActivityLogRepository interface to its implementation.
     */
    @Binds
    abstract fun bindActivityLogRepository(impl: ActivityLogRepositoryImpl): ActivityLogRepository

    /**
     * Binds DataBrowserRepository interface to its implementation.
     */
    @Binds
    abstract fun bindDataBrowserRepository(impl: DataBrowserRepositoryImpl): DataBrowserRepository

    /**
     * Binds StorageStatsRepository interface to its implementation.
     */
    @Binds
    abstract fun bindStorageStatsRepository(impl: StorageStatsRepositoryImpl): StorageStatsRepository

    /**
     * Binds SuggestionDismissalRepository interface to its implementation.
     */
    @Binds
    abstract fun bindSuggestionDismissalRepository(impl: SuggestionDismissalRepositoryImpl): SuggestionDismissalRepository

    /**
     * Binds WebhookRepository interface to its implementation.
     */
    @Binds
    abstract fun bindWebhookRepository(impl: WebhookRepositoryImpl): WebhookRepository

    /**
     * Binds WebhookDeliveryRepository interface to its implementation.
     */
    @Binds
    abstract fun bindWebhookDeliveryRepository(impl: WebhookDeliveryRepositoryImpl): WebhookDeliveryRepository

    /**
     * Binds InsightsRepository interface to its implementation.
     */
    @Binds
    abstract fun bindInsightsRepository(impl: InsightsRepositoryImpl): InsightsRepository
}
