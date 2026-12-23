package dev.gaferneira.notificapp.core.ui.navigation

import dev.gaferneira.notificapp.domain.model.preferences.NotificationStatusFilter

/**
 * Centralized route factory for type-safe navigation.
 *
 * This object provides factory methods for creating Screen instances,
 * ensuring consistent route creation across the app.
 *
 * Benefits:
 * - Centralized route creation logic
 * - Named parameters for clarity
 * - Easy to refactor routes
 * - Consistent defaults
 *
 * Example usage:
 * ```kotlin
 * navigator.navigate(Routes.inbox())
 * navigator.navigate(Routes.notificationDetails("abc123"))
 * navigator.navigate(Routes.ruleEditor(notificationId = "abc123"))
 * ```
 */
object Routes {
    /**
     * Inbox screen - main screen showing captured notifications.
     *
     * @param initialStatus Status filter for this visit only (not persisted); null keeps the saved filter
     * @param since Date window (inclusive epoch-millis lower bound) for this visit only; null = no bound
     * @param app Package name to limit the list to for this visit only (not persisted); null = no app limit
     */
    fun inbox(initialStatus: NotificationStatusFilter? = null, since: Long? = null, app: String? = null): Screen = Screen.Inbox(initialStatus, since, app)

    /**
     * Home dashboard - the app's first bottom-nav destination.
     */
    fun home(): Screen = Screen.Home

    /**
     * Rules screen - list of extraction rules.
     */
    fun rules(): Screen = Screen.Rules

    /**
     * Data Browser screen - browse, filter, search, and export extracted rule data.
     *
     * @param ruleId Limits the browser to one rule's data; null browses everything
     * @param since Removable "from" date bound (inclusive epoch millis) for this visit only; null = no bound
     */
    fun dataBrowser(ruleId: String? = null, since: Long? = null): Screen = Screen.DataBrowser(ruleId, since)

    /**
     * Settings screen - app settings and configuration.
     */
    fun settings(): Screen = Screen.Settings

    /**
     * Backup & restore screen - create an encrypted backup or restore one.
     */
    fun backup(): Screen = Screen.Backup

    /**
     * Notification details screen - view a specific notification.
     *
     * @param notificationId The ID of the notification to display
     */
    fun notificationDetails(notificationId: String): Screen = Screen.NotificationDetails(notificationId)

    /**
     * App selection screen - select which apps to monitor.
     *
     * @param isInitialSetup Whether this is the first-time setup flow
     */
    fun appSelection(isInitialSetup: Boolean = false): Screen = Screen.AppSelection(isInitialSetup)

    /**
     * App selection screen specifically for rule creation.
     *
     * @param preSelectedApps List of apps already selected for the rule
     */
    fun appSelectionForRule(preSelectedApps: List<String> = emptyList()): Screen = Screen.AppSelectionForRule(preSelectedApps)

    /**
     * Rule details screen - read-only view of a rule with edit, share and delete actions.
     *
     * @param ruleId The ID of the rule to display
     */
    fun ruleDetails(ruleId: String): Screen = Screen.RuleDetails(ruleId)

    /**
     * Rule trace screen - why a rule did or did not run on a stored notification.
     *
     * @param ruleId The rule to replay
     * @param notificationId The stored notification to replay it against
     */
    fun ruleTrace(ruleId: String, notificationId: String): Screen = Screen.RuleTrace(ruleId, notificationId)

    /**
     * Activity log - what the rules did, newest first.
     *
     * @param ruleId Lists only this rule's runs to start with; null lists every rule
     * @param includeDryRun Whether test-mode runs are shown to start with
     */
    fun activityLog(ruleId: String? = null, includeDryRun: Boolean = false): Screen = Screen.ActivityLog(ruleId, includeDryRun)

    /**
     * Rule editor screen - create or edit extraction rules.
     *
     * @param ruleId The ID of the rule to edit (null for new rule)
     * @param notificationId Optional notification ID to pre-populate the rule
     * @param templateAssetFileName Optional starter template asset to pre-populate an unsaved new rule
     */
    fun ruleEditor(
        ruleId: String? = null,
        notificationId: String? = null,
        templateAssetFileName: String? = null,
    ): Screen = Screen.RuleEditor(ruleId, notificationId, templateAssetFileName)

    /**
     * Starter rule template gallery - browse and filter templates, or start from scratch.
     */
    fun ruleTemplates(): Screen = Screen.RuleTemplates

    /**
     * Onboarding screen - initial setup for notification permission.
     */
    fun onboarding(): Screen = Screen.Onboarding

    /**
     * Data & storage sub-screen of Settings.
     */
    fun dataStorage(): Screen = Screen.DataStorage

    /**
     * About sub-screen of Settings.
     */
    fun about(): Screen = Screen.About

    /**
     * Open-source licenses screen.
     */
    fun openSourceLicenses(): Screen = Screen.OpenSourceLicenses

    /**
     * Webhook list screen - view, edit, and delete user-defined webhooks.
     */
    fun webhookList(): Screen = Screen.WebhookList

    /**
     * Webhook editor screen - create or edit a webhook.
     *
     * @param webhookId The id of the webhook to edit (null for a new webhook)
     */
    fun webhookEditor(webhookId: String? = null): Screen = Screen.WebhookEditor(webhookId)
}

/**
 * Extension function to navigate using Routes.
 *
 * Example:
 * ```kotlin
 * navigator.navigateTo { inbox() }
 * ```
 */
fun Navigator.navigateTo(routeFactory: Routes.() -> Screen) {
    navigate(Routes.routeFactory())
}

/**
 * Extension function to clear and navigate using Routes.
 *
 * Example:
 * ```kotlin
 * navigator.clearAndNavigateTo { inbox() }
 * ```
 */
fun Navigator.clearAndNavigateTo(routeFactory: Routes.() -> Screen) {
    clearAndNavigate(Routes.routeFactory())
}
