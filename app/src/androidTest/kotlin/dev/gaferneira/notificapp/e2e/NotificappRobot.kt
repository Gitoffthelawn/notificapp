package dev.gaferneira.notificapp.e2e

import android.app.Instrumentation
import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import dev.gaferneira.notificapp.MainActivity
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.rulesharing.RuleFile
import dev.gaferneira.notificapp.core.rulesharing.RuleJsonCodec
import org.junit.AssumptionViolatedException
import java.util.regex.Pattern
import dev.gaferneira.notificapp.domain.model.Rule as NotificationRule

/** Drives Notificapp's real UI (via accessibility text resolved from string resources) for the E2E flows. */
internal class NotificappRobot(
    private val instrumentation: Instrumentation,
    private val device: UiDevice,
    private val ui: E2eUi,
) {
    private var openedTestEditor = false

    /** Seeds the action configuration through the app’s rule-file import. */
    fun importAndActivate(rule: NotificationRule) {
        val context = ui.targetContext
        val directory = context.cacheDir.resolve("rule-exports").apply { mkdirs() }
        val file = directory.resolve(RuleFile.fileName(rule.name))
        try {
            file.writeText(RuleJsonCodec.encode(rule))
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            context.startActivity(
                Intent(Intent.ACTION_VIEW).setClass(context, MainActivity::class.java)
                    .setDataAndType(uri, RuleFile.MIME_TYPE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
            ui.require(ui.text(R.string.rules_import_title, rule.name), "the rule import confirmation")
            ui.click(ui.text(R.string.rules_import_confirm), "Import rule")
            ui.clickUntil(
                target = { ui.scrollTo(By.text(rule.name), "the imported rule") },
                expected = ui.text(R.string.rule_details_go_live),
                description = "the imported rule's details",
            )
            activateImportedRule()
        } finally {
            file.delete()
        }
    }

    private fun activateImportedRule() {
        val goLive = ui.text(R.string.rule_details_go_live)
        val dialog = ui.text(R.string.rule_details_go_live_dialog_title)
        ui.clickUntil(
            target = { ui.require(goLive, "Go live on rule details") },
            expected = dialog,
            description = "the Go live confirmation",
        )
        // The first tap can be swallowed while the dialog is still animating in.
        ui.clickUntil(
            target = { ui.bottomMost(goLive, "Go live in the confirmation dialog") },
            expected = ui.text(R.string.rule_details_status_active),
            description = "the live rule status",
        )
    }

    /**
     * Resumes the current task and returns to the main tabs. A pre-existing editor is left open so
     * the test cannot discard a user's draft.
     */
    fun launch() {
        val intent = Intent().setClassName(QaFixture.APP_PACKAGE, "${QaFixture.APP_PACKAGE}.MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // A Home press from the previous step can land after this start and send the app back to the background, so
        // re-send the intent a few times before giving up.
        val foreground = (1..LAUNCH_ATTEMPTS).any {
            instrumentation.context.startActivity(intent)
            ui.find(By.pkg(QaFixture.APP_PACKAGE), LAUNCH_ATTEMPT_TIMEOUT_MS) != null
        }
        if (!foreground) throw AssertionError("Timed out waiting for Notificapp to come to the foreground")
        ui.poll("Notificapp to reach its main tabs", ONBOARDING_TIMEOUT_MS) {
            when {
                ui.has(ui.text(R.string.rule_editor_discard_title)) -> {
                    preserveExistingEditor()
                    ui.click(ui.text(R.string.rule_editor_discard_confirm), "discard this run's test draft")
                    openedTestEditor = false
                    false
                }
                isRuleEditorScreen() -> {
                    preserveExistingEditor()
                    backWithinApp()
                }
                ui.has(ui.text(R.string.nav_home)) && ui.has(ui.text(R.string.settings_title)) -> {
                    openedTestEditor = false
                    true
                }
                ui.has(ui.text(R.string.onboarding_get_started)) -> {
                    ui.find(ui.text(R.string.onboarding_get_started))?.click()
                    false
                }
                ui.has(ui.text(R.string.app_selection_search_hint)) -> {
                    selectFixtureInPicker()
                    false
                }
                openedTestEditor || isTestNavigationScreen() -> backWithinApp()
                else -> false
            }
        }
    }

    private fun preserveExistingEditor() {
        if (!openedTestEditor) throw AssumptionViolatedException("Notificapp already has a rule editor open. Its draft was preserved.")
    }

    private fun isRuleEditorScreen(): Boolean = !isTestNavigationScreen() &&
        (ui.has(ui.text(R.string.rule_editor_title_new)) || ui.has(ui.text(R.string.rule_editor_title_edit)))

    private fun isTestNavigationScreen(): Boolean = listOf(
        R.string.inbox_title,
        R.string.notification_detail_title,
        R.string.notification_detail_menu_delete,
        R.string.rule_trace_title,
        R.string.data_title,
    ).any { ui.has(ui.text(it)) } ||
        ui.has(By.desc(ui.str(R.string.rule_details_more_options)))

    private fun backWithinApp(): Boolean {
        device.pressBack()
        device.waitForIdle()
        return false
    }

    /** Makes sure "Notificapp QA Fixture" is a monitored app, choosing it in the real app picker. Idempotent. */
    fun ensureFixtureMonitored() {
        openTab(R.string.settings_title)
        ui.require(ui.text(R.string.settings_monitored_apps_title), "the monitored-apps row in Settings")
        ui.click(ui.text(R.string.settings_monitored_apps_title), "monitored-apps row")
        selectFixtureInPicker()
        // Back on the hub, the row's value no longer reads "None" once an app is monitored.
        ui.waitGone(ui.text(R.string.settings_apps_value_none), "Settings showing the monitored apps after saving")
    }

    private fun selectFixtureInPicker() {
        val search = ui.require(By.clazz("android.widget.EditText"), "app picker search field")
        search.text = FIXTURE_SEARCH
        ui.require(By.text(QaFixture.FIXTURE_LABEL), "fixture in the app picker")
        if (!fixtureRowChecked()) {
            ui.retryOnStale { fixtureRow().click() }
            ui.poll("the fixture row to be selected") { fixtureRowChecked() }
        }
        val confirm = ui.waitForAny(
            "the picker's Save/Continue button",
            By.text(ui.numberPattern(R.string.app_selection_save_count)),
            ui.text(R.string.app_selection_continue),
        )
        val button = if (confirm == 0) By.text(ui.numberPattern(R.string.app_selection_save_count)) else ui.text(R.string.app_selection_continue)
        ui.click(button, "picker Save/Continue")
        ui.waitGone(By.text(QaFixture.FIXTURE_LABEL), "the app picker")
    }

    /** The selectable picker row containing the fixture's label (re-resolved: the list recomposes while filtering). */
    private fun fixtureRow(): UiObject2 {
        var row: UiObject2? = null
        // The picker recomposes while filtering, so the selectable row can be briefly missing from the tree.
        ui.poll("a selectable row around '${QaFixture.FIXTURE_LABEL}'") {
            row = ui.retryOnStale {
                val centre = ui.require(By.text(QaFixture.FIXTURE_LABEL), "fixture in the app picker").visibleCenter
                device.findObjects(By.checkable(true)).firstOrNull { it.visibleBounds.contains(centre.x, centre.y) }
            }
            row != null
        }
        return row!!
    }

    private fun fixtureRowChecked(): Boolean = ui.retryOnStale { fixtureRow().isChecked }

    fun openTab(@StringRes label: Int) {
        ui.bottomMost(ui.text(label), "bottom tab '${ui.str(label)}'").click()
        device.waitForIdle()
    }

    /**
     * A stat of the Insights stats card. Each cell is one merged node whose accessibility description
     * is "<full number>, <label>", so it is matched by that suffix (the label alone also names a tab).
     */
    private fun statCell(@StringRes label: Int): BySelector = By.descEndsWith(", ${ui.str(label)}")

    /** Insights tab, then the "Captured" stat: the Inbox. */
    fun openInbox() {
        openTab(R.string.insights_title)
        // A tap while the tab is still settling is swallowed, so re-tap until the Inbox shows.
        ui.clickUntil(
            { ui.require(statCell(R.string.insights_tile_captured), "Captured stat", E2eUi.CAPTURE_TIMEOUT_MS) },
            ui.text(R.string.inbox_title),
            "the Inbox screen",
        )
    }

    /** Insights tab, then the "Values" stat: the Data tab. */
    fun openDataBrowser() {
        openTab(R.string.insights_title)
        ui.clickUntil(
            { ui.require(statCell(R.string.insights_tile_values_extracted), "Values stat", E2eUi.CAPTURE_TIMEOUT_MS) },
            ui.text(R.string.data_title),
            "the Extracted data screen",
        )
    }

    /**
     * The Inbox folds consecutive notifications of one app into a summary row ("N notifications · title"); the rows
     * inside only exist once it is expanded. Collapsed summaries read "<count> · <preview>", expanded ones end in "Show less".
     */
    private fun collapsedRunPattern(): String {
        val sentinel = 987_654_321
        val count = ui.targetContext.resources.getQuantityString(R.plurals.inbox_run_count, sentinel, sentinel)
        val (prefix, suffix) = count.split(sentinel.toString(), limit = 2)
        val showLess = ui.str(R.string.inbox_run_show_less, "")
        // "<count> · <preview>", but not the expanded form "<count> · Show less".
        return "${Pattern.quote(prefix)}\\d+${Pattern.quote(suffix)}(?!${Pattern.quote(showLess)}).*"
    }

    private fun collapsedRunSelector(): BySelector = By.text(Pattern.compile(collapsedRunPattern()))

    private fun inboxEntrySelector(pattern: Pattern): BySelector = By.text(Pattern.compile("(?!${collapsedRunPattern()}$)${pattern.pattern()}"))

    private fun inboxMarkerSelector(marker: String): BySelector = inboxEntrySelector(Pattern.compile(".*${Pattern.quote(marker)}.*"))

    /**
     * Finds the Inbox row matching [selector], expanding collapsed same-app runs (top to bottom) when it is hidden in
     * one. Returns null when it is nowhere in the list.
     */
    private fun findInboxEntry(selector: BySelector): UiObject2? {
        ui.scrollToTop()
        var found: UiObject2? = null
        var expansions = 0
        while (found == null && expansions < MAX_RUN_EXPANSIONS) {
            found = ui.scrollToOrNull(selector)
            if (found == null) {
                ui.scrollToTop()
                val run = ui.scrollToOrNull(collapsedRunSelector())
                if (run == null) {
                    expansions = MAX_RUN_EXPANSIONS
                } else {
                    ui.retryOnStale { run.click() }
                    device.waitForIdle()
                    expansions++
                }
            }
        }
        return found
    }

    /** From the Inbox, waits for the captured notification carrying [marker] (expanding its run) and opens its detail screen. */
    fun openNotificationDetail(marker: String) {
        searchInbox(marker.replace('-', ' '))
        val entry = inboxMarkerSelector(marker)
        ui.waitForAny("the inbox entry or run for $marker", entry, collapsedRunSelector(), timeoutMs = E2eUi.CAPTURE_TIMEOUT_MS)
        ui.retryOnStale {
            (findInboxEntry(entry) ?: throw AssertionError("Inbox entry for $marker not found, even after expanding runs; on screen: ${ui.visibleTexts()}")).click()
        }
        ui.waitForAny(
            "the notification detail screen",
            *detailScreenAnchors(),
        )
    }

    /**
     * Opens the rule editor from the notification detail. When no rule ran on the notification the summary card shows
     * "Create rule from this notification" (and the overflow hides its entry); otherwise "Create rule from this" is in
     * the overflow menu.
     */
    private fun clickCreateRule() {
        val button = ui.text(R.string.notification_detail_create_rule_from_notification)
        val create = ui.find(button, MENU_TIMEOUT_MS) ?: ui.scrollToOrNull(button, maxSwipes = 2)
        if (create != null) {
            ui.retryOnStale { ui.require(button, "'Create rule from this notification' button").click() }
            return
        }
        openDetailOverflowMenu()
        val label = ui.text(R.string.notification_detail_create_rule)
        ui.require(label, "'Create rule from this' in the notification menu")
        ui.retryOnStale { device.findObjects(label).minByOrNull { it.visibleBounds.top }?.click() }
    }

    /**
     * Opens the guided editor from a notification detail screen and advances to its Do step. The editor starts on
     * When with the app, a condition and (when the notification has values) an Extract data action prefilled.
     */
    fun startRuleFromNotification(addTextCondition: String? = null) {
        clickCreateRule()
        ui.require(ui.text(R.string.rule_editor_action_next), "the guided editor's When step (Next button)")
        openedTestEditor = true
        if (addTextCondition != null) addTextCondition(addTextCondition)
        ui.click(ui.text(R.string.rule_editor_action_next), "Next to the Do step")
        ui.scrollTo(ui.text(R.string.rule_editor_add_action), "the Do step (Add action button)")
    }

    private fun addTextCondition(value: String) {
        ui.scrollTo(ui.text(R.string.rule_editor_add_condition), "Add condition").click()
        val title = ui.text(R.string.matching_logic_title_add)
        ui.require(title, "the condition sheet")
        val valueField = By.clazz("android.widget.EditText").hasDescendant(ui.text(R.string.matching_logic_value_label))
        ui.scrollTo(valueField, "the condition value").text = value
        ui.require(By.text(value), "the entered condition value")
        ui.click(ui.text(R.string.rule_editor_action_add), "save the condition")
        ui.waitGone(title, "the condition sheet")
    }

    /** Adds the action [labelRes] from the editor's action picker; the config sheet (if any) is left to the caller. */
    fun pickAction(@StringRes labelRes: Int, expectedConfig: BySelector? = null) {
        ui.clickUntil(
            target = { ui.scrollTo(ui.text(R.string.rule_editor_add_action), "Add action") },
            expected = ui.text(R.string.rule_editor_action_group_handle_notification),
            description = "the action picker sheet",
        )
        val label = ui.text(labelRes)
        val description = "action '${ui.str(labelRes)}' in the picker"
        if (expectedConfig == null) {
            ui.scrollTo(label, description).click()
        } else {
            val row = By.clickable(true).hasDescendant(label)
            ui.clickUntil({ ui.scrollTo(row, description) }, expectedConfig, "the configuration sheet for $description")
        }
    }

    /** Configures a duration snooze at the slider's one-minute minimum. */
    fun configureOneMinuteSnooze() {
        pickAction(R.string.action_type_snooze_label)
        ui.scrollTo(ui.text(R.string.rule_editor_custom), "custom snooze duration").click()
        ui.scrollTo(By.clazz(SLIDER_CLASS), "snooze duration slider")
        val slider = checkNotNull(findSlider(instrumentation.uiAutomation.rootInActiveWindow))
        val arguments = Bundle().apply { putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, 1f) }
        check(slider.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id, arguments)) {
            "The snooze slider did not accept a one-minute duration"
        }
        ui.poll("snooze slider to report one minute") {
            findSlider(instrumentation.uiAutomation.rootInActiveWindow)?.rangeInfo?.current == 1f
        }
        ui.click(ui.text(R.string.rule_editor_action_add_action), "confirm snooze action")
    }

    private fun findSlider(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? = when {
        node == null -> null
        node.className == SLIDER_CLASS -> node
        else -> (0 until node.childCount).firstNotNullOfOrNull { findSlider(node.getChild(it)) }
    }

    /** Count captured entries for this marker, expanding same-app runs first. */
    fun countInboxEntries(marker: String): Int {
        searchInbox(marker.replace('-', ' '))
        ui.waitForAny("the inbox entry or run for $marker", By.textContains(marker), collapsedRunSelector())
        findInboxEntry(inboxMarkerSelector(marker))
        return device.findObjects(By.textContains(marker)).size
    }

    private fun searchInbox(query: String) {
        ui.require(By.clazz("android.widget.EditText"), "the Inbox search field").text = query
    }

    /**
     * Opens the prefilled "Extract data" action (the editor adds it with the notification's amount) and adds a
     * merchant field between "at " and ". Ref".
     */
    fun addMerchantToExtractionAction() {
        ui.clickUntil(
            target = { ui.scrollTo(ui.text(R.string.action_type_save_data_label), "the prefilled Extract data action") },
            expected = ui.text(R.string.extract_data_add_field),
            description = "the Extract data sheet",
        )
        addTextField("Merchant", "at ", ". Ref")
        val confirm = ui.waitForAny(
            "the Extract data sheet's confirm button",
            ui.text(R.string.rule_editor_action_update),
            ui.text(R.string.rule_editor_action_add_action),
        )
        ui.click(
            if (confirm == 0) ui.text(R.string.rule_editor_action_update) else ui.text(R.string.rule_editor_action_add_action),
            "confirm Extract data action",
        )
    }

    private fun addTextField(name: String, startAnchor: String, endAnchor: String) {
        ui.click(ui.text(R.string.extract_data_add_field), "Add field")
        ui.require(ui.text(R.string.add_field_title), "Add Field sheet")
        // The name field sits above "Extract from"; the two anchors are the last two fields once scrolled into view.
        ui.fieldAbove(ui.text(R.string.add_field_source), "the field name input").text = name
        ui.scrollTo(ui.text(R.string.config_match_case), "the anchor fields")
        val (startField, endField) = ui.editTexts().takeLast(2)
        startField.text = startAnchor
        endField.text = endAnchor
        // Save only takes effect once the live preview has settled, so retry the tap until the sheet closes.
        ui.clickUntil(
            target = { ui.require(ui.text(R.string.add_field_save), "Save in the Add Field sheet") },
            expected = ui.text(R.string.extract_data_add_field),
            description = "the Extract data sheet after saving field $name",
        )
        ui.require(By.text(name), "field '$name' in the Extract data sheet")
    }

    private fun requireNoScreenLock() {
        val keyguard = checkNotNull(ui.targetContext.getSystemService(KeyguardManager::class.java))
        if (keyguard.isDeviceSecure || ui.has(ui.text(R.string.outbound_credential_title))) {
            throw AssertionError("E2E devices must not have a screen lock")
        }
    }

    /** From the Do step: goes to Review, names the rule [name], saves it and waits for the editor to close. */
    fun nameAndSaveRule(name: String, outbound: Boolean = false) {
        ui.click(ui.text(R.string.rule_editor_action_next), "Next to the Review step")
        ui.require(ui.text(R.string.rule_editor_field_name), "rule name field")
        ui.editTexts().first().text = name
        if (outbound) requireNoScreenLock()
        ui.click(ui.text(R.string.rule_editor_action_save), "Save rule")
        ui.poll("the rule editor to close after saving") {
            if (outbound) requireNoScreenLock()
            !ui.has(ui.text(R.string.rule_editor_field_name))
        }
        openedTestEditor = false
    }

    /**
     * Deletes, through the Rules screen and the rule details menu, every rule whose name starts with
     * [RULE_NAME_PREFIX] (rules these tests created). Other rules are never touched. Returns how many were deleted.
     */
    fun deleteTestRules(): Int {
        var deleted = 0
        openTab(R.string.rules_title)
        var anyRulesLeft = awaitRulesList("rules list")
        if (anyRulesLeft) clearRuleCategoryFilters()
        while (anyRulesLeft) {
            // The search field shows before the rule cards are composed, so give a leftover rule a moment to appear.
            val rule = ui.find(By.textStartsWith(RULE_NAME_PREFIX), RULES_SETTLE_MS)
                ?: ui.scrollToOrNull(By.textStartsWith(RULE_NAME_PREFIX))
                ?: break
            val name = rule.text
            rule.click()
            ui.require(By.desc(ui.str(R.string.rule_details_more_options)), "rule details screen")
            // The menu tap can be swallowed while the details screen settles; re-tap until Delete shows.
            ui.clickUntil(
                { ui.require(By.desc(ui.str(R.string.rule_details_more_options)), "rule details menu") },
                ui.text(R.string.rule_details_delete),
                "Delete in the rule menu",
            )
            ui.click(ui.text(R.string.rule_details_delete), "Delete in the rule menu")
            ui.require(ui.text(R.string.rule_details_delete_title), "the delete confirmation")
            ui.bottomMost(ui.text(R.string.rule_details_delete), "Delete in the confirmation dialog").click()
            ui.waitGone(ui.text(R.string.rule_details_delete_title), "the delete confirmation")
            anyRulesLeft = awaitRulesList("rules list after deleting")
            if (anyRulesLeft) ui.waitGone(By.text(name), "deleted rule '$name' in the rules list")
            deleted++
        }
        return deleted
    }

    /**
     * Deletes, through the Inbox and each notification's detail menu, every notification that carries a QA marker
     * (see [MARKER_PATTERN]) and was posted by the QA fixture app. The app deletes a notification together with its
     * rule executions and extracted values, so this removes the history that deleting a rule leaves behind
     * (Insights, Data browser). Other notifications are never touched: an entry whose detail screen is not the
     * fixture's is left alone and ends the sweep. Returns how many were deleted.
     */
    fun deleteTestNotifications(): Int = if (insightsShowsEmptyState()) 0 else deleteTestNotificationsFromInbox()

    /**
     * With no rules and nothing captured, Insights shows its empty state instead of the stats, so the Inbox is
     * unreachable from there; there is nothing to delete either (a fresh or wiped install).
     */
    private fun insightsShowsEmptyState(): Boolean {
        openTab(R.string.insights_title)
        val shown = ui.waitForAny(
            "the Insights stats or empty state",
            statCell(R.string.insights_tile_captured),
            ui.text(R.string.insights_empty_title),
            timeoutMs = E2eUi.CAPTURE_TIMEOUT_MS,
        )
        return shown == 1
    }

    private fun deleteTestNotificationsFromInbox(): Int {
        var deleted = 0
        openInbox()
        clearInboxFilters()
        searchInbox(QaFixture.MARKER_PREFIX.replace('-', ' '))
        awaitInboxLoaded()
        while (deleted < MAX_NOTIFICATION_DELETIONS) {
            val opened = ui.retryOnStale {
                val entry = findInboxEntry(inboxEntrySelector(MARKER_PATTERN)) ?: return@retryOnStale false
                entry.click()
                true
            }
            if (!opened) break
            ui.waitForAny(
                "the notification detail screen",
                *detailScreenAnchors(),
            )
            if (!ui.has(By.text(QaFixture.FIXTURE_LABEL))) {
                device.pressBack()
                ui.require(ui.text(R.string.inbox_title), "Inbox screen")
                return deleted
            }
            deleteOpenNotification()
            deleted++
        }
        return deleted
    }

    /**
     * A persisted category quick filter (e.g. only "Finance") hides the uncategorized `QA E2E` rules from the sweep.
     * Quick-filter chips report `checked` when selected; deselecting every checked chip that is not a status chip
     * (All / Active / Dry run / Off) shows all categories again. Rule-row switches carry no label, so they never match.
     */
    private fun clearRuleCategoryFilters() {
        val statusLabels = listOf(
            R.string.status_all,
            R.string.rules_quick_status_active,
            R.string.status_dry_run,
            R.string.rules_quick_status_off,
        ).map(ui::str).toSet()
        val checkedChip = By.checkable(true).checked(true).hasChild(By.clazz("android.widget.TextView"))
        repeat(MAX_FILTER_CHIPS) {
            // Find and click in one retry: a stale chip must be looked up again, not clicked again.
            val clicked = ui.retryOnStale {
                device.findObjects(checkedChip).firstOrNull { chip ->
                    chip.findObject(By.clazz("android.widget.TextView"))?.text?.let { it !in statusLabels } == true
                }?.click() != null
            }
            if (!clicked) return
            device.waitForIdle()
        }
    }

    /**
     * Inbox opened from Insights starts with a "since" filter; drop every dismissible filter chip (since, app) so older
     * entries show, then select the "All" status chip (the status filter has no remove chip, it is a quick-filter radio).
     */
    private fun clearInboxFilters() {
        val removeChip = By.descStartsWith(ui.str(R.string.rules_filter_chip_remove_cd, ""))
        var removed = 0
        while (removed < MAX_FILTER_CHIPS && ui.find(removeChip, FILTER_CHIP_TIMEOUT_MS) != null) {
            ui.retryOnStale { ui.find(removeChip, FILTER_CHIP_TIMEOUT_MS)?.click() }
            device.waitForIdle()
            removed++
        }
        ui.retryOnStale { ui.find(ui.text(R.string.status_all), FILTER_CHIP_TIMEOUT_MS)?.click() }
        device.waitForIdle()
    }

    /**
     * What identifies the notification detail screen. The toolbar title is the stable anchor: after a long sweep the
     * accessibility tree can omit the "More options" button for a while (see [openDetailOverflowMenu]).
     */
    private fun detailScreenAnchors(): Array<BySelector> = arrayOf(
        ui.text(R.string.notification_detail_title),
        By.desc(ui.str(R.string.notification_detail_more_options_cd)),
    )

    /** Waits for the Inbox to leave its loading state: a notification row or one of the (unlocalised) empty states. */
    private fun awaitInboxLoaded() {
        ui.find(By.text(MARKER_PATTERN), FILTER_CHIP_TIMEOUT_MS) ?: ui.find(collapsedRunSelector(), FILTER_CHIP_TIMEOUT_MS)
    }

    /**
     * Opens the detail screen's overflow menu. After a long sweep the accessibility tree sometimes lags behind what is
     * drawn and omits the toolbar's "More options" button for a while, so when it is not exposed the button is tapped
     * where the toolbar draws it (top-right corner).
     */
    private fun openDetailOverflowMenu() {
        val button = ui.find(By.desc(ui.str(R.string.notification_detail_more_options_cd)), MENU_TIMEOUT_MS)
        if (button != null) {
            ui.retryOnStale { button.click() }
        } else {
            device.click((device.displayWidth * OVERFLOW_X_FRACTION).toInt(), (device.displayHeight * OVERFLOW_Y_FRACTION).toInt())
        }
    }

    /**
     * From an open notification detail screen: scrolls to the row of the rule named [ruleName] (in "Rules that didn't
     * run" or "Rules that ran"), taps it and waits for the rule check (trace) screen.
     */
    fun openRuleTraceFromRow(ruleName: String) {
        ui.scrollTo(By.textContains(ruleName), "row of rule '$ruleName' on the notification detail").click()
        ui.require(ui.text(R.string.rule_trace_title), "the rule check screen")
    }

    private fun deleteOpenNotification() {
        openDetailOverflowMenu()
        ui.click(ui.text(R.string.notification_detail_menu_delete), "Delete in the notification menu")
        ui.require(ui.text(R.string.notification_detail_delete_title), "the delete confirmation")
        ui.click(ui.text(R.string.notification_detail_delete_confirm), "Delete in the confirmation dialog")
        ui.waitGone(ui.text(R.string.notification_detail_delete_title), "the delete confirmation")
        ui.require(ui.text(R.string.inbox_title), "Inbox screen after deleting")
    }

    /**
     * Fails when a rule outside this suite is still active (dry-run rules count as active). Such a rule also acts on
     * fixture notifications, so checks that count rule executions fail for a reason unrelated to the app. Run after
     * [deleteTestRules], so every rule left is one this suite does not own.
     */
    fun requireNoOtherActiveRules() {
        openTab(R.string.rules_title)
        if (!awaitRulesList("rules list")) return
        val active = activeRuleCount()
        if (active > 0) {
            throw AssertionError(
                "$active rule(s) not created by the E2E suite are active and would also act on fixture notifications. " +
                    "Turn them off in the Rules tab of the test device, then rerun.",
            )
        }
    }

    /**
     * The count on the Active filter. That filter only shows from two rules on, so with a single rule left the checked
     * rule toggles are counted instead.
     */
    private fun activeRuleCount(): Int {
        if (ui.find(ui.text(R.string.rules_quick_status_active), RULES_SETTLE_MS) == null) {
            return device.findObjects(By.descStartsWith(ui.str(R.string.rules_card_toggle_cd, "")).checked(true)).size
        }
        return ui.retryOnStale {
            ui.require(ui.text(R.string.rules_quick_status_active), "the Active rules filter").parent
                ?.findObject(By.text(COUNT_PATTERN))?.text?.toIntOrNull()
        } ?: throw AssertionError("Could not read the count of the Active rules filter")
    }

    /**
     * Waits for the Rules tab to settle and returns whether any rule exists: the search field only shows once there
     * is at least one rule, otherwise the first-run empty state is shown instead.
     */
    private fun awaitRulesList(description: String): Boolean = ui.waitForAny(
        "$description (search field or empty state)",
        // The Rules search field, by its placeholder: any EditText would also match the search field of the screen
        // just left (cleanup types into the Inbox search) before the tab switch lands. The suite never types here.
        ui.text(R.string.rules_search_placeholder),
        ui.text(R.string.rules_explainer_hero_title),
    ) == 0

    companion object {
        private const val ONBOARDING_TIMEOUT_MS = 60_000L
        private const val LAUNCH_ATTEMPTS = 3
        private const val LAUNCH_ATTEMPT_TIMEOUT_MS = 5_000L
        private const val SLIDER_CLASS = "android.widget.SeekBar"
        const val RULE_NAME_PREFIX = "QA E2E"

        /** Match E2E posts and leave manually posted fixture data alone. */
        private val MARKER_PATTERN: Pattern = Pattern.compile(".*\\b${QaFixture.MARKER_PREFIX}-[0-9A-F]{6}\\b.*")
        private val COUNT_PATTERN: Pattern = Pattern.compile("\\d+")
        private const val MAX_NOTIFICATION_DELETIONS = 500
        private const val MAX_FILTER_CHIPS = 5
        private const val MAX_RUN_EXPANSIONS = 40
        private const val MENU_TIMEOUT_MS = 3_000L
        private const val RULES_SETTLE_MS = 3_000L
        private const val OVERFLOW_X_FRACTION = 0.93
        private const val OVERFLOW_Y_FRACTION = 0.092
        private const val FILTER_CHIP_TIMEOUT_MS = 3_000L
        private const val FIXTURE_SEARCH = "Notificapp QA"
    }
}
