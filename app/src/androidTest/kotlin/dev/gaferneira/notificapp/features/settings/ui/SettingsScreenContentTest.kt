package dev.gaferneira.notificapp.features.settings.ui

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.mikepenz.aboutlibraries.entity.Library
import com.mikepenz.aboutlibraries.entity.License
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.navigation.NavOptions
import dev.gaferneira.notificapp.core.ui.navigation.Screen
import dev.gaferneira.notificapp.domain.model.SelectedApp
import dev.gaferneira.notificapp.domain.model.StorageStats
import dev.gaferneira.notificapp.domain.model.preferences.AppLanguage
import dev.gaferneira.notificapp.domain.model.preferences.RetentionPeriod
import dev.gaferneira.notificapp.domain.model.preferences.ThemePreference
import dev.gaferneira.notificapp.features.settings.contract.SettingsContract.UiEvent
import dev.gaferneira.notificapp.features.settings.contract.SettingsContract.UiState
import dev.gaferneira.notificapp.features.settings.ui.licenses.OpenSourceLicensesContent
import dev.gaferneira.notificapp.features.settings.viewmodel.LicensesUiState
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test

/**
 * Stateless Settings content composables (hub, Data & storage, About, Open-source licenses) driven by
 * fake [UiState]. Strings come from resources so the tests are locale-independent.
 */
class SettingsScreenContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources get() = InstrumentationRegistry.getInstrumentation().targetContext.resources

    private val events = mutableListOf<UiEvent>()
    private var accessOpened = 0
    private var backClicks = 0
    private var retries = 0

    private fun str(id: Int, vararg args: Any) = resources.getString(id, *args)

    private fun apps(count: Int) = List(count) { SelectedApp(packageName = "com.app$it", appName = "App $it") }

    private fun healthy(vararg overrides: (UiState) -> UiState) = overrides.fold(
        UiState(
            monitoredApps = apps(2),
            isNotificationListenerActive = true,
            isIgnoringBatteryOptimizations = true,
            isLoading = false,
        ),
    ) { state, override -> override(state) }

    private fun setHub(uiState: UiState) {
        composeRule.setContent {
            NotificappTheme {
                SettingsScreenContent(
                    uiState = uiState,
                    onEvent = { events += it },
                    navigateTo = { _: Screen, _: NavOptions? -> },
                    onOpenNotificationAccess = { accessOpened++ },
                    versionName = "9.9.9",
                )
            }
        }
    }

    private fun setDataStorage(uiState: UiState) {
        composeRule.setContent {
            NotificappTheme {
                DataStorageContent(uiState = uiState, onEvent = { events += it }, onBackClick = { backClicks++ })
            }
        }
    }

    private fun setAbout(hasCrashReport: Boolean) {
        composeRule.setContent {
            NotificappTheme {
                AboutContent(
                    hasCrashReport = hasCrashReport,
                    onEvent = { events += it },
                    onBackClick = { backClicks++ },
                    versionName = "9.9.9",
                )
            }
        }
    }

    private fun setLicenses(state: LicensesUiState) {
        composeRule.setContent {
            NotificappTheme {
                OpenSourceLicensesContent(uiState = state, onBackClick = { backClicks++ }, onRetry = { retries++ })
            }
        }
    }

    // ---- Hub: status ----

    @Test
    fun hub_activeStatus_showsActivePill_andNoAttentionRows() {
        setHub(healthy())

        composeRule.onNodeWithText(str(R.string.settings_status_active)).assertIsDisplayed()
        composeRule.onAllNodesWithTag(SettingsTestTags.ATTENTION_ACCESS).assertCountEquals(0)
        composeRule.onAllNodesWithTag(SettingsTestTags.ATTENTION_BATTERY).assertCountEquals(0)
    }

    @Test
    fun hub_pausedStatus_showsPausedPill() {
        setHub(healthy({ it.copy(monitoringPaused = true) }))

        composeRule.onNodeWithText(str(R.string.settings_status_paused)).assertIsDisplayed()
    }

    @Test
    fun hub_noListenerAccess_showsNoAccessPill_evenWhenPaused() {
        setHub(healthy({ it.copy(isNotificationListenerActive = false, monitoringPaused = true) }))

        composeRule.onNodeWithText(str(R.string.settings_status_no_access)).assertIsDisplayed()
    }

    // ---- Hub: attention rows ----

    @Test
    fun hub_accessAttentionRow_showsOnlyWhenListenerInactive_andClickOpensAccessSettings() {
        setHub(healthy({ it.copy(isNotificationListenerActive = false) }))

        composeRule.onNodeWithTag(SettingsTestTags.ATTENTION_ACCESS).assertIsDisplayed().performClick()

        accessOpened shouldBe 1
        events.shouldBeEmpty()
    }

    @Test
    fun hub_batteryAttentionRow_showsOnlyWhenRestricted_andEmitsEvent() {
        setHub(healthy({ it.copy(isIgnoringBatteryOptimizations = false) }))

        composeRule.onAllNodesWithTag(SettingsTestTags.ATTENTION_ACCESS).assertCountEquals(0)
        composeRule.onNodeWithTag(SettingsTestTags.ATTENTION_BATTERY).assertIsDisplayed().performClick()

        events.shouldContainExactly(UiEvent.OnOpenBatterySettingsClicked)
    }

    // ---- Hub: pause + monitored apps ----

    @Test
    fun hub_pauseRow_togglesAndEmitsPausedTrue() {
        setHub(healthy())

        composeRule.onNodeWithTag(SettingsTestTags.PAUSE_SWITCH).assertIsOn().performClick()

        events.shouldContainExactly(UiEvent.OnMonitoringPausedChanged(true))
    }

    @Test
    fun hub_pauseRow_whenPaused_emitsPausedFalse() {
        setHub(healthy({ it.copy(monitoringPaused = true) }))

        composeRule.onNodeWithTag(SettingsTestTags.PAUSE_SWITCH).assertIsOff().performClick()

        events.shouldContainExactly(UiEvent.OnMonitoringPausedChanged(false))
    }

    @Test
    fun hub_monitoredAppsRow_showsCount_andEmitsSelectApps() {
        setHub(healthy())

        composeRule.onNodeWithTag(SettingsTestTags.ROW_MONITORED_APPS).assert(hasText("2 apps"))
        composeRule.onNodeWithTag(SettingsTestTags.ROW_MONITORED_APPS).performClick()

        events.shouldContainExactly(UiEvent.OnSelectAppsClicked)
    }

    @Test
    fun hub_monitoredAppsRow_withoutApps_showsNone() {
        setHub(healthy({ it.copy(monitoredApps = emptyList()) }))

        composeRule.onNodeWithText(str(R.string.settings_apps_none)).assertIsDisplayed()
        composeRule.onNodeWithTag(SettingsTestTags.ROW_MONITORED_APPS).assert(hasText(str(R.string.settings_apps_value_none)))
    }

    // ---- Hub: theme and language sheets ----

    @Test
    fun hub_themeRow_showsCurrentValue_andSheetMarksSelectedOption() {
        setHub(healthy({ it.copy(themePreference = ThemePreference.LIGHT) }))

        composeRule.onNodeWithTag(SettingsTestTags.ROW_THEME).assert(hasText(str(R.string.settings_theme_light)))
        composeRule.onNodeWithTag(SettingsTestTags.ROW_THEME).performClick()

        composeRule.onNodeWithTag(SettingsTestTags.CHOICE_SHEET).assertIsDisplayed()
        composeRule.onNodeWithTag(SettingsTestTags.choiceOption("LIGHT")).assertIsSelected()
        composeRule.onNodeWithTag(SettingsTestTags.choiceOption("DARK")).assertIsNotSelected()
        composeRule.onNodeWithTag(SettingsTestTags.choiceOption("SYSTEM")).assertIsNotSelected()
    }

    @Test
    fun hub_selectingDarkTheme_emitsThemeChanged_andClosesSheet() {
        setHub(healthy())

        composeRule.onNodeWithTag(SettingsTestTags.ROW_THEME).performClick()
        composeRule.onNodeWithTag(SettingsTestTags.choiceOption("DARK")).performClick()

        events.shouldContainExactly(UiEvent.OnThemeChanged(ThemePreference.DARK))
        composeRule.onAllNodesWithTag(SettingsTestTags.CHOICE_SHEET).assertCountEquals(0)
    }

    @Test
    fun hub_languageRow_sheetMarksSelectedOption_andSelectingSpanishEmitsEvent() {
        setHub(healthy({ it.copy(appLanguage = AppLanguage.EN) }))

        composeRule.onNodeWithTag(SettingsTestTags.ROW_LANGUAGE).performClick()
        composeRule.onNodeWithTag(SettingsTestTags.choiceOption("EN")).assertIsSelected()
        composeRule.onNodeWithTag(SettingsTestTags.choiceOption("ES")).assertIsNotSelected().performClick()

        events.shouldContainExactly(UiEvent.AppLanguageChanged(AppLanguage.ES))
        composeRule.onAllNodesWithTag(SettingsTestTags.CHOICE_SHEET).assertCountEquals(0)
    }

    // ---- Hub: More card ----

    @Test
    fun hub_dataStorageRow_emitsEvent_andShowsSizeAndRetentionSubtitle() {
        setHub(healthy({ it.copy(storageStats = stats(), retentionPeriod = RetentionPeriod.DAYS_90) }))

        composeRule.onNodeWithText(str(R.string.settings_data_storage_subtitle, "2.4 MB", str(R.string.settings_retention_90_days))).assertIsDisplayed()
        composeRule.onNodeWithTag(SettingsTestTags.ROW_DATA_STORAGE).performClick()

        events.shouldContainExactly(UiEvent.OnDataStorageClicked)
    }

    @Test
    fun hub_webhooksRow_emitsEvent() {
        setHub(healthy())

        composeRule.onNodeWithTag(SettingsTestTags.ROW_WEBHOOKS).performClick()

        events.shouldContainExactly(UiEvent.OnWebhooksClicked)
    }

    @Test
    fun hub_alarmsRow_opensSheet_andToggleEmitsEvent() {
        setHub(healthy())
        composeRule.onNodeWithText(str(R.string.settings_alarms_subtitle_volume_on)).assertIsDisplayed()

        composeRule.onNodeWithTag(SettingsTestTags.ROW_ALARMS).performClick()
        composeRule.onNodeWithTag(SettingsTestTags.ALARMS_SHEET).assertIsDisplayed()
        composeRule.onNodeWithTag(SettingsTestTags.ALARM_VOLUME_SWITCH).assertIsOn().performClick()

        events.shouldContainExactly(UiEvent.OnAlarmVolumeButtonsChanged(false))
    }

    @Test
    fun hub_alarmsRow_showsDisabledVolumeButtons() {
        setHub(healthy({ it.copy(alarmVolumeButtonsEnabled = false) }))

        composeRule.onNodeWithText(str(R.string.settings_alarms_subtitle_volume_off)).assertIsDisplayed()
    }

    @Test
    fun hub_aboutRow_showsVersion_andEmitsEvent() {
        setHub(healthy())

        composeRule.onNodeWithText(str(R.string.settings_about_version, "9.9.9")).assertIsDisplayed()
        composeRule.onNodeWithTag(SettingsTestTags.ROW_ABOUT).performScrollTo().performClick()

        events.shouldContainExactly(UiEvent.OnAboutClicked)
    }

    @Test
    fun hub_crashDot_showsOnlyWhenCrashReportExists() {
        setHub(healthy())
        composeRule.onAllNodesWithTag(SettingsTestTags.ABOUT_CRASH_DOT, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun hub_crashDot_showsWhenCrashReportExists() {
        setHub(healthy({ it.copy(hasCrashReport = true) }))

        composeRule.onNodeWithTag(SettingsTestTags.ABOUT_CRASH_DOT, useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(SettingsTestTags.ROW_ABOUT).assert(hasContentDescription(str(R.string.settings_about_crash_indicator_cd)))
    }

    // ---- Hub: loading and error ----

    @Test
    fun hub_loading_showsSkeletonDescription_notTheHub() {
        setHub(UiState(isLoading = true))

        composeRule.onNodeWithContentDescription(str(R.string.settings_loading_description)).assertExists()
        composeRule.onAllNodesWithTag(SettingsTestTags.HUB).assertCountEquals(0)
    }

    @Test
    fun hub_error_showsErrorCard_andRetryEmitsRefresh() {
        setHub(UiState(isLoading = false, error = UiText.StringResource(R.string.settings_load_error_title)))

        composeRule.onNodeWithText(str(R.string.settings_load_error_title)).assertIsDisplayed()
        composeRule.onAllNodesWithTag(SettingsTestTags.HUB).assertCountEquals(0)
        composeRule.onNodeWithText(str(R.string.settings_retry)).performClick()

        events.shouldContainExactly(UiEvent.OnRefresh)
    }

    // ---- Data & storage ----

    private fun stats() = StorageStats(
        databaseSizeBytes = 2_500_000L,
        notificationCount = 1111,
        ruleCount = 22,
        ruleExecutionCount = 3333,
        extractedFieldValueCount = 444,
        selectedAppCount = 5,
    )

    @Test
    fun dataStorage_rendersStatValues() {
        setDataStorage(healthy({ it.copy(storageStats = stats()) }))

        composeRule.onNodeWithTag(SettingsTestTags.STORAGE_GRID).assertIsDisplayed()
        listOf("2.4 MB", "1111", "22", "3333", "444").forEach { composeRule.onNodeWithText(it).assertIsDisplayed() }
        composeRule.onNodeWithText(str(R.string.settings_storage_database_size)).assertIsDisplayed()
    }

    @Test
    fun dataStorage_withoutStats_showsUnavailablePlaceholders() {
        setDataStorage(healthy())

        composeRule.onAllNodesWithText(str(R.string.settings_storage_unavailable)).assertCountEquals(5)
    }

    @Test
    fun dataStorage_retentionSheet_marksCurrent_andEmitsSelection() {
        setDataStorage(healthy({ it.copy(retentionPeriod = RetentionPeriod.DAYS_90) }))

        composeRule.onNodeWithTag(SettingsTestTags.ROW_RETENTION).performScrollTo().performClick()
        composeRule.onNodeWithTag(SettingsTestTags.choiceOption("DAYS_90")).assertIsSelected()
        composeRule.onNodeWithTag(SettingsTestTags.choiceOption("DAYS_30")).assertIsNotSelected().performClick()

        events.shouldContainExactly(UiEvent.RetentionPeriodChanged(RetentionPeriod.DAYS_30))
        composeRule.onAllNodesWithTag(SettingsTestTags.CHOICE_SHEET).assertCountEquals(0)
    }

    @Test
    fun dataStorage_backupRow_emitsEvent() {
        setDataStorage(healthy())

        composeRule.onNodeWithTag(SettingsTestTags.ROW_BACKUP).performScrollTo().performClick()

        events.shouldContainExactly(UiEvent.OnBackupClicked)
    }

    @Test
    fun dataStorage_clearAllData_confirmEmitsEvent() {
        setDataStorage(healthy())

        composeRule.onNodeWithTag(SettingsTestTags.ROW_CLEAR_DATA).performScrollTo().performClick()
        composeRule.onNodeWithText(str(R.string.settings_clear_data_dialog_title)).assertIsDisplayed()
        events.shouldBeEmpty()
        composeRule.onNodeWithText(str(R.string.settings_clear_data_confirm)).performClick()

        events.shouldContainExactly(UiEvent.OnClearAllData)
        composeRule.onAllNodesWithText(str(R.string.settings_clear_data_dialog_title)).assertCountEquals(0)
    }

    @Test
    fun dataStorage_clearAllData_cancelDoesNotEmit() {
        setDataStorage(healthy())

        composeRule.onNodeWithTag(SettingsTestTags.ROW_CLEAR_DATA).performScrollTo().performClick()
        composeRule.onNodeWithText(str(R.string.settings_clear_data_cancel)).performClick()

        events.shouldBeEmpty()
        composeRule.onAllNodesWithText(str(R.string.settings_clear_data_dialog_title)).assertCountEquals(0)
    }

    @Test
    fun dataStorage_backButton_invokesCallback() {
        setDataStorage(healthy())

        composeRule.onNodeWithContentDescription(str(R.string.action_back)).performClick()

        backClicks shouldBe 1
    }

    // ---- About ----

    @Test
    fun about_withoutCrashReport_hidesCrashCard() {
        setAbout(hasCrashReport = false)

        composeRule.onNodeWithTag(SettingsTestTags.ABOUT_HERO).assertIsDisplayed()
        composeRule.onAllNodesWithTag(SettingsTestTags.CRASH_REPORT_CARD).assertCountEquals(0)
    }

    @Test
    fun about_withCrashReport_showsCard_andShareDeleteEmitEvents() {
        setAbout(hasCrashReport = true)

        composeRule.onNodeWithTag(SettingsTestTags.CRASH_REPORT_CARD).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.settings_crash_report_share)).performClick()
        composeRule.onNodeWithText(str(R.string.settings_crash_report_delete)).performClick()

        events.shouldContainExactly(UiEvent.OnShareCrashReportClicked, UiEvent.OnDeleteCrashReportClicked)
    }

    @Test
    fun about_licensesRow_emitsEvent() {
        setAbout(hasCrashReport = false)

        composeRule.onNodeWithTag(SettingsTestTags.ROW_LICENSES).performScrollTo().performClick()

        events.shouldContainExactly(UiEvent.OnLicensesClicked)
    }

    // ---- Open-source licenses ----

    private fun license(name: String, content: String? = null) = License(name = name, url = "https://example.org/$name", year = null, spdxId = name, licenseContent = content, hash = name)

    private fun library(name: String, licenses: Set<License> = emptySet()) = Library(
        uniqueId = "org.example:$name",
        artifactVersion = "1.0.0",
        name = name,
        description = "$name description",
        website = "https://example.org",
        developers = emptyList(),
        organization = null,
        scm = null,
        licenses = licenses,
    )

    private val libraries = listOf(
        library("Alpha Lib", setOf(license("Apache-2.0", "Apache license body"))),
        library("Bravo Lib", setOf(license("MIT"))),
    )

    @Test
    fun licenses_listRendersOneRowPerLibrary() {
        setLicenses(LicensesUiState(libraries, isLoading = false))

        composeRule.onNodeWithTag(SettingsTestTags.LICENSES_LIST).assertIsDisplayed()
        composeRule.onAllNodesWithTag(SettingsTestTags.LICENSE_ROW).assertCountEquals(2)
        composeRule.onNodeWithText("Alpha Lib").assertIsDisplayed()
        composeRule.onNodeWithText("Bravo Lib").assertIsDisplayed()
    }

    @Test
    fun licenses_tappingRow_opensSheetWithDetails() {
        setLicenses(LicensesUiState(libraries, isLoading = false))

        composeRule.onAllNodesWithTag(SettingsTestTags.LICENSE_ROW)[0].performClick()

        composeRule.onNodeWithTag(SettingsTestTags.LICENSE_SHEET).assertIsDisplayed()
        composeRule.onNodeWithText("Apache license body").assertIsDisplayed()
    }

    @Test
    fun licenses_error_showsErrorCard_andRetryInvokesCallback() {
        setLicenses(LicensesUiState(isLoading = false, hasError = true))

        composeRule.onNodeWithText(str(R.string.settings_licenses_error_title)).assertIsDisplayed()
        composeRule.onAllNodesWithTag(SettingsTestTags.LICENSES_LIST).assertCountEquals(0)
        composeRule.onNodeWithText(str(R.string.settings_retry)).performClick()

        retries shouldBe 1
    }
}
