package dev.gaferneira.notificapp.core.di

import dagger.Binds
import dagger.MapKey
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dev.gaferneira.notificapp.core.notification.action.AndroidBroadcastSender
import dev.gaferneira.notificapp.core.notification.action.AndroidBroadcastTargetLookup
import dev.gaferneira.notificapp.core.notification.action.AndroidClipboardController
import dev.gaferneira.notificapp.core.notification.action.AndroidTorchController
import dev.gaferneira.notificapp.core.notification.action.AndroidTtsController
import dev.gaferneira.notificapp.core.notification.action.BroadcastSender
import dev.gaferneira.notificapp.core.notification.action.BroadcastTargetLookup
import dev.gaferneira.notificapp.core.notification.action.ClipboardActionExecutor
import dev.gaferneira.notificapp.core.notification.action.ClipboardController
import dev.gaferneira.notificapp.core.notification.action.CurrentTimeProvider
import dev.gaferneira.notificapp.core.notification.action.DismissActionExecutor
import dev.gaferneira.notificapp.core.notification.action.FlashAlertActionExecutor
import dev.gaferneira.notificapp.core.notification.action.KeepLatestActionExecutor
import dev.gaferneira.notificapp.core.notification.action.MuteActionExecutor
import dev.gaferneira.notificapp.core.notification.action.NotificationReplyActionExecutor
import dev.gaferneira.notificapp.core.notification.action.QuickActionsActionExecutor
import dev.gaferneira.notificapp.core.notification.action.ReadAloudActionExecutor
import dev.gaferneira.notificapp.core.notification.action.SaveDataActionExecutor
import dev.gaferneira.notificapp.core.notification.action.SendBroadcastActionExecutor
import dev.gaferneira.notificapp.core.notification.action.SendWebhookActionExecutor
import dev.gaferneira.notificapp.core.notification.action.SnoozeActionExecutor
import dev.gaferneira.notificapp.core.notification.action.SystemCurrentTimeProvider
import dev.gaferneira.notificapp.core.notification.action.TapNotificationActionExecutor
import dev.gaferneira.notificapp.core.notification.action.TorchController
import dev.gaferneira.notificapp.core.notification.action.TtsController
import dev.gaferneira.notificapp.core.notification.action.WebhookRetryTrigger
import dev.gaferneira.notificapp.core.notification.action.alarm.AlarmActionExecutor
import dev.gaferneira.notificapp.core.notification.action.alarm.AlarmController
import dev.gaferneira.notificapp.core.notification.action.alarm.AlarmPlayer
import dev.gaferneira.notificapp.core.notification.action.alarm.AlarmUiIntentFactory
import dev.gaferneira.notificapp.core.notification.action.alarm.AndroidAlarmController
import dev.gaferneira.notificapp.core.notification.action.alarm.AndroidAlarmPlayer
import dev.gaferneira.notificapp.core.notification.action.opennotification.AndroidAppLaunchTargets
import dev.gaferneira.notificapp.core.notification.action.opennotification.AndroidOpenNotificationCapability
import dev.gaferneira.notificapp.core.notification.action.opennotification.AndroidOpenNotificationPlatform
import dev.gaferneira.notificapp.core.notification.action.opennotification.AndroidOpenNotificationPromptNotifier
import dev.gaferneira.notificapp.core.notification.action.opennotification.AppLaunchTargets
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenAppActionExecutor
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationActionExecutor
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationCapability
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationDirectLauncher
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationPlatform
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationPromptNotifier
import dev.gaferneira.notificapp.core.notification.action.quickactions.AndroidCompanionNotifier
import dev.gaferneira.notificapp.core.notification.action.quickactions.AndroidQuickActionHandlerResolver
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionNotifier
import dev.gaferneira.notificapp.core.notification.action.quickactions.QuickActionHandlerResolver
import dev.gaferneira.notificapp.domain.action.ActionExecutor
import dev.gaferneira.notificapp.domain.action.WebhookRetryScheduler
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.features.alarm.AlarmUiIntentFactoryImpl
import dev.gaferneira.notificapp.features.opennotification.OpenNotificationDirectLauncherImpl
import javax.inject.Singleton

/**
 * Map key annotation for binding [ActionExecutor] implementations by [ActionType].
 */
@MapKey
annotation class ActionTypeKey(val value: ActionType)

/**
 * Dagger module for binding [ActionExecutor] implementations into a multibinding map, keyed by
 * [ActionType]. `ActionDispatcher` looks up the executor for each action's type. Per ADR 010, a
 * future action type without a registered binding yields `SKIPPED` rather than a silent no-op or
 * a crash.
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class ActionModule {

    /**
     * Binds the executor for [ActionType.DISMISS_NOTIFICATION].
     */
    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.DISMISS_NOTIFICATION)
    abstract fun bindDismiss(impl: DismissActionExecutor): ActionExecutor

    /** Binds the executor for [ActionType.MUTE_NOTIFICATION] (BETA). */
    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.MUTE_NOTIFICATION)
    abstract fun bindMute(impl: MuteActionExecutor): ActionExecutor

    /** Binds the executor for [ActionType.KEEP_LATEST]. */
    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.KEEP_LATEST)
    abstract fun bindKeepLatest(impl: KeepLatestActionExecutor): ActionExecutor

    /**
     * Binds the executor for [ActionType.SNOOZE_NOTIFICATION].
     */
    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.SNOOZE_NOTIFICATION)
    abstract fun bindSnooze(impl: SnoozeActionExecutor): ActionExecutor

    /**
     * Binds the [CurrentTimeProvider] used by [SnoozeActionExecutor] for scheduled-mode snoozing.
     */
    @Binds
    abstract fun bindCurrentTimeProvider(impl: SystemCurrentTimeProvider): CurrentTimeProvider

    /**
     * Binds the executor for [ActionType.SAVE_DATA].
     */
    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.SAVE_DATA)
    abstract fun bindSaveData(impl: SaveDataActionExecutor): ActionExecutor

    /**
     * Binds the executor for [ActionType.CREATE_ALARM].
     */
    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.CREATE_ALARM)
    abstract fun bindAlarm(impl: AlarmActionExecutor): ActionExecutor

    /**
     * Binds the [AlarmController] used by [AlarmActionExecutor] to start the alarm foreground
     * service.
     */
    @Binds
    abstract fun bindAlarmController(impl: AndroidAlarmController): AlarmController

    /**
     * Binds the real Android-backed [AlarmPlayer], used by `AlarmService`. Scoped [Singleton] so
     * `stop()` (on dismiss/snooze) acts on the same player instance that `play()` started.
     */
    @Binds
    @Singleton
    abstract fun bindAlarmPlayer(impl: AndroidAlarmPlayer): AlarmPlayer

    /**
     * Binds the [AlarmUiIntentFactory] used by `AlarmService` to raise the full-screen alarm UI,
     * without `core/notification` depending on `core/ui`/Compose directly.
     */
    @Binds
    abstract fun bindAlarmUiIntentFactory(impl: AlarmUiIntentFactoryImpl): AlarmUiIntentFactory

    /**
     * Binds the executor for [ActionType.FLASH_ALERT].
     */
    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.FLASH_ALERT)
    abstract fun bindFlashAlert(impl: FlashAlertActionExecutor): ActionExecutor

    /**
     * Binds the real Android-backed [TorchController] used by [FlashAlertActionExecutor].
     */
    @Binds
    abstract fun bindTorchController(impl: AndroidTorchController): TorchController

    /**
     * Binds the executor for [ActionType.SEND_WEBHOOK].
     */
    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.SEND_WEBHOOK)
    abstract fun bindSendWebhook(impl: SendWebhookActionExecutor): ActionExecutor

    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.SEND_BROADCAST)
    abstract fun bindSendBroadcast(impl: SendBroadcastActionExecutor): ActionExecutor

    @Binds
    abstract fun bindBroadcastSender(impl: AndroidBroadcastSender): BroadcastSender

    @Binds
    abstract fun bindBroadcastTargetLookup(impl: AndroidBroadcastTargetLookup): BroadcastTargetLookup

    /**
     * Binds the executor for [ActionType.READ_ALOUD].
     */
    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.READ_ALOUD)
    abstract fun bindReadAloud(impl: ReadAloudActionExecutor): ActionExecutor

    /**
     * Binds the real Android-backed [TtsController] used by [ReadAloudActionExecutor].
     * [Singleton]-scoped so every call reuses the same underlying `TextToSpeech` instance instead
     * of re-initializing it (async, non-trivial cost) on every rule match.
     */
    @Binds
    @Singleton
    abstract fun bindTtsController(impl: AndroidTtsController): TtsController

    /**
     * Binds the executor for [ActionType.COPY_TO_CLIPBOARD].
     */
    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.COPY_TO_CLIPBOARD)
    abstract fun bindCopyToClipboard(impl: ClipboardActionExecutor): ActionExecutor

    /**
     * Binds the real Android-backed [ClipboardController] used by [ClipboardActionExecutor].
     */
    @Binds
    abstract fun bindClipboardController(impl: AndroidClipboardController): ClipboardController

    /**
     * Binds the executor for [ActionType.SEND_REPLY] (BETA).
     */
    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.SEND_REPLY)
    abstract fun bindSendReply(impl: NotificationReplyActionExecutor): ActionExecutor

    /**
     * Binds the executor for [ActionType.TAP_NOTIFICATION_ACTION] (BETA).
     */
    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.TAP_NOTIFICATION_ACTION)
    abstract fun bindTapNotificationAction(impl: TapNotificationActionExecutor): ActionExecutor

    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.OPEN_NOTIFICATION)
    abstract fun bindOpenNotification(impl: OpenNotificationActionExecutor): ActionExecutor

    /** Binds the executor for [ActionType.OPEN_APP] (BETA). */
    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.OPEN_APP)
    abstract fun bindOpenApp(impl: OpenAppActionExecutor): ActionExecutor

    @Binds
    abstract fun bindAppLaunchTargets(impl: AndroidAppLaunchTargets): AppLaunchTargets

    @Binds
    abstract fun bindOpenNotificationCapability(impl: AndroidOpenNotificationCapability): OpenNotificationCapability

    @Binds
    abstract fun bindOpenNotificationPlatform(impl: AndroidOpenNotificationPlatform): OpenNotificationPlatform

    @Binds
    abstract fun bindOpenNotificationDirectLauncher(impl: OpenNotificationDirectLauncherImpl): OpenNotificationDirectLauncher

    @Binds
    abstract fun bindOpenNotificationPromptNotifier(impl: AndroidOpenNotificationPromptNotifier): OpenNotificationPromptNotifier

    /** Binds the executor for [ActionType.QUICK_ACTIONS]. */
    @Binds
    @IntoMap
    @ActionTypeKey(ActionType.QUICK_ACTIONS)
    abstract fun bindQuickActions(impl: QuickActionsActionExecutor): ActionExecutor

    @Binds
    abstract fun bindCompanionNotifier(impl: AndroidCompanionNotifier): CompanionNotifier

    @Binds
    abstract fun bindQuickActionHandlerResolver(impl: AndroidQuickActionHandlerResolver): QuickActionHandlerResolver

    /**
     * Binds the [WebhookRetryScheduler] port (used by the webhook list's "Retry" action) to the
     * WorkManager-backed [WebhookRetryTrigger].
     */
    @Binds
    abstract fun bindWebhookRetryScheduler(impl: WebhookRetryTrigger): WebhookRetryScheduler
}
