package dev.gaferneira.notificapp.features.settings.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.SelectedApp
import dev.gaferneira.notificapp.domain.model.StorageStats
import dev.gaferneira.notificapp.domain.model.preferences.RetentionPeriod
import dev.gaferneira.notificapp.features.settings.contract.SettingsContract.UiState

private val previewStats = StorageStats(
    databaseSizeBytes = 2_400_000,
    notificationCount = 1284,
    ruleCount = 6,
    ruleExecutionCount = 932,
    extractedFieldValueCount = 2210,
    selectedAppCount = 4,
)

private val healthyState = UiState(
    monitoredApps = listOf(
        SelectedApp("com.test", "Test App", true),
        SelectedApp("com.test2", "Test App 2", true),
    ),
    isNotificationListenerActive = true,
    storageStats = previewStats,
    retentionPeriod = RetentionPeriod.NEVER,
    isLoading = false,
)

private val needsAttentionState = healthyState.copy(
    isNotificationListenerActive = false,
    isIgnoringBatteryOptimizations = false,
    monitoringPaused = true,
    hasCrashReport = true,
)

private const val PIXEL_7 = "spec:width=411dp,height=914dp"

@Composable
private fun HubPreviewContent(state: UiState) {
    NotificappTheme {
        SettingsScreenContent(uiState = state, onEvent = {}, navigateTo = { _, _ -> }, versionName = "1.0.0")
    }
}

@Preview(showBackground = true, device = PIXEL_7)
@Composable
internal fun SettingsHubPreview() = HubPreviewContent(healthyState)

@Preview(showBackground = true, device = PIXEL_7, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsHubPreviewDark() = HubPreviewContent(healthyState)

@Preview(showBackground = true, device = PIXEL_7)
@Composable
private fun SettingsHubAttentionPreview() = HubPreviewContent(needsAttentionState)

@Preview(showBackground = true, device = PIXEL_7, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsHubAttentionPreviewDark() = HubPreviewContent(needsAttentionState)

@Preview(showBackground = true, device = PIXEL_7, fontScale = 1.6f)
@Composable
private fun SettingsHubLargeFontPreview() = HubPreviewContent(healthyState)

@Preview(showBackground = true, device = PIXEL_7)
@Composable
private fun SettingsHubLoadingPreview() = HubPreviewContent(UiState(isLoading = true))

@Preview(showBackground = true, device = PIXEL_7, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsHubErrorPreviewDark() = HubPreviewContent(UiState(isLoading = false, error = UiText.StringResource(R.string.settings_load_error_title)))

@Composable
private fun DataStoragePreviewContent(state: UiState) {
    NotificappTheme {
        DataStorageContent(uiState = state, onEvent = {}, onBackClick = {})
    }
}

@Preview(showBackground = true, device = PIXEL_7)
@Composable
private fun DataStoragePreview() = DataStoragePreviewContent(healthyState)

@Preview(showBackground = true, device = PIXEL_7, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DataStoragePreviewDark() = DataStoragePreviewContent(UiState(isLoading = false))

@Composable
private fun AboutPreviewContent(hasCrashReport: Boolean) {
    NotificappTheme {
        AboutContent(hasCrashReport = hasCrashReport, onEvent = {}, onBackClick = {}, versionName = "1.0.0")
    }
}

@Preview(showBackground = true, device = PIXEL_7)
@Composable
private fun AboutPreview() = AboutPreviewContent(hasCrashReport = false)

@Preview(showBackground = true, device = PIXEL_7, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AboutPreviewDark() = AboutPreviewContent(hasCrashReport = true)
