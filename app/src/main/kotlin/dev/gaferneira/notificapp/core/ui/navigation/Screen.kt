package dev.gaferneira.notificapp.core.ui.navigation

import androidx.navigation3.runtime.NavKey
import dev.gaferneira.notificapp.domain.model.preferences.NotificationStatusFilter
import kotlinx.serialization.Serializable

/**
 * Navigation routes for the app using Navigation3.
 *
 * All screens are defined as serializable sealed classes for type-safe navigation.
 */
@Serializable
sealed class Screen : NavKey {

    /**
     * Inbox screen - main screen showing captured notifications.
     *
     * @property initialStatus Status filter applied for this visit only, overriding (and never
     * replacing) the saved inbox filter; null keeps the saved filter.
     * @property since Inclusive lower bound (epoch millis) on the notification timestamp for this
     * visit only (never persisted); null shows every notification.
     * @property app Package name the list is limited to for this visit only (never persisted); null = no app limit.
     */
    @Serializable
    data class Inbox(
        val initialStatus: NotificationStatusFilter? = null,
        val since: Long? = null,
        val app: String? = null,
    ) : Screen()

    /**
     * Home dashboard - launch summary: monitoring status, starter rules or recurring-notification
     * suggestions, weekly stats, and recent activity. Occupies the first bottom-nav slot.
     */
    @Serializable
    data object Home : Screen()

    /**
     * Rules screen - list of extraction rules.
     */
    @Serializable
    data object Rules : Screen()

    /**
     * Insights tab - dashboard of rule, action, webhook and extracted-data aggregates. (Named `Data`
     * for the bottom-nav slot it inherited from the original Data Browser tab.)
     */
    @Serializable
    data object Data : Screen()

    /**
     * Data Browser screen - browse, filter, search, and export extracted rule data.
     *
     * @property ruleId Limits the browser to one rule's data; null browses everything.
     * @property since Seeds a removable "from" date bound (inclusive epoch millis) for this visit; null = no bound.
     */
    @Serializable
    data class DataBrowser(val ruleId: String? = null, val since: Long? = null) : Screen()

    /**
     * Settings screen - app settings and configuration.
     */
    @Serializable
    data object Settings : Screen()

    /**
     * Notification details screen - view a specific notification.
     */
    @Serializable
    data class NotificationDetails(val notificationId: String) : Screen()

    /**
     * App selection screen - select which apps to monitor.
     */
    @Serializable
    data class AppSelection(val isInitialSetup: Boolean = false) : Screen()

    /**
     * App selection screen specifically for rule creation.
     */
    @Serializable
    data class AppSelectionForRule(val preSelectedApps: List<String> = emptyList()) : Screen()

    /**
     * Rule details screen - read-only view of a rule with edit, share and delete actions.
     */
    @Serializable
    data class RuleDetails(val ruleId: String) : Screen()

    /**
     * Rule trace screen - replays [ruleId] against the stored notification [notificationId] and explains,
     * step by step, why the rule did or did not run.
     */
    @Serializable
    data class RuleTrace(val ruleId: String, val notificationId: String) : Screen()

    /**
     * Activity log - what the rules did, newest first.
     *
     * @property ruleId Seeds the rule filter for this visit; null lists every rule.
     * @property includeDryRun Seeds the "show test-mode runs" filter for this visit.
     */
    @Serializable
    data class ActivityLog(val ruleId: String? = null, val includeDryRun: Boolean = false) : Screen()

    /**
     * Rule editor screen - create or edit extraction rules.
     */
    @Serializable
    data class RuleEditor(
        val ruleId: String? = null,
        val notificationId: String? = null,
        val templateAssetFileName: String? = null,
    ) : Screen()

    /**
     * Starter rule template gallery with search and goal/topic filters; the create-rule entry point.
     */
    @Serializable
    data object RuleTemplates : Screen()

    /**
     * Onboarding screen - initial setup for notification permission.
     */
    @Serializable
    data object Onboarding : Screen()

    /**
     * Backup & restore screen - create an encrypted backup or restore one.
     */
    @Serializable
    data object Backup : Screen()

    /**
     * Data & storage sub-screen of Settings - storage overview, retention, backup and clear data.
     */
    @Serializable
    data object DataStorage : Screen()

    /**
     * About sub-screen of Settings - app identity, privacy policy, licenses and crash report.
     */
    @Serializable
    data object About : Screen()

    /**
     * Open-source licenses screen, reached from About.
     */
    @Serializable
    data object OpenSourceLicenses : Screen()

    /**
     * Webhook list screen - view, edit, and delete user-defined webhooks.
     */
    @Serializable
    data object WebhookList : Screen()

    /**
     * Webhook editor screen - create or edit a webhook.
     */
    @Serializable
    data class WebhookEditor(val webhookId: String? = null) : Screen()
}
