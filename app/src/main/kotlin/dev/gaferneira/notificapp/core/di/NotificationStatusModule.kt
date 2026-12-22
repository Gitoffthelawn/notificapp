package dev.gaferneira.notificapp.core.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.gaferneira.notificapp.core.notification.AndroidBatteryOptimizationStatusProvider
import dev.gaferneira.notificapp.core.notification.AndroidNotificationListenerStatusProvider
import dev.gaferneira.notificapp.core.notification.outbound.AndroidForwardingNotifier
import dev.gaferneira.notificapp.core.notification.outbound.ForwardingIndicatorNotifier
import dev.gaferneira.notificapp.core.notification.outbound.ForwardingNotificationStatus
import dev.gaferneira.notificapp.core.notification.outbound.OutboundReviewNotifier
import dev.gaferneira.notificapp.core.ui.security.AndroidDeviceCredentialStatus
import dev.gaferneira.notificapp.domain.BatteryOptimizationStatusProvider
import dev.gaferneira.notificapp.domain.DeviceCredentialStatus
import dev.gaferneira.notificapp.domain.NotificationListenerStatusProvider

/**
 * Dagger module for binding the notification-listener status seam, shared by the Inbox,
 * Settings, and Onboarding ViewModels.
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class NotificationStatusModule {

    @Binds
    abstract fun bindDeviceCredentialStatus(impl: AndroidDeviceCredentialStatus): DeviceCredentialStatus

    @Binds
    abstract fun bindForwardingNotificationStatus(impl: AndroidForwardingNotifier): ForwardingNotificationStatus

    @Binds
    abstract fun bindForwardingIndicatorNotifier(impl: AndroidForwardingNotifier): ForwardingIndicatorNotifier

    @Binds
    abstract fun bindOutboundReviewNotifier(impl: AndroidForwardingNotifier): OutboundReviewNotifier

    /**
     * Binds NotificationListenerStatusProvider interface to its Settings.Secure-backed implementation.
     */
    @Binds
    abstract fun bindNotificationListenerStatusProvider(
        impl: AndroidNotificationListenerStatusProvider,
    ): NotificationListenerStatusProvider

    /**
     * Binds BatteryOptimizationStatusProvider interface to its PowerManager-backed implementation.
     */
    @Binds
    abstract fun bindBatteryOptimizationStatusProvider(
        impl: AndroidBatteryOptimizationStatusProvider,
    ): BatteryOptimizationStatusProvider
}
