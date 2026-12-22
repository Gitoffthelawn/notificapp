package dev.gaferneira.notificapp.features.home.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.gaferneira.notificapp.core.designsystem.component.GroupedListCard
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.rulesharing.RuleTemplates
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.RuleCoverage
import dev.gaferneira.notificapp.features.home.contract.HomeSection
import dev.gaferneira.notificapp.features.home.contract.HomeUiState
import dev.gaferneira.notificapp.features.home.contract.MonitoringStatus
import dev.gaferneira.notificapp.features.home.contract.PendingRuleReview
import dev.gaferneira.notificapp.features.home.contract.RecentActivityUi
import dev.gaferneira.notificapp.features.home.contract.RecurringSuggestionUi
import dev.gaferneira.notificapp.features.home.contract.WeekStats
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

// Previews for the Home screen: one per state the spec defines, light + dark where colors matter.

private val previewMonitoring = MonitoringStatus(isListenerEnabled = true, monitoredAppCount = 3, ruleCount = 0)

private val previewActivity = persistentListOf(
    RecentActivityUi(
        notificationId = "1",
        ruleName = "Dismiss spam",
        title = "You have a new message",
        subtitle = null,
        packageName = "com.example.messaging",
        appName = "Messaging App",
        executedAt = System.currentTimeMillis() - PREVIEW_ACTIVITY_AGE_MILLIS,
    ),
)

private const val PREVIEW_ACTIVITY_AGE_MILLIS = 5 * 60 * 1000L

@Preview(name = "First run", showBackground = true)
@Preview(name = "First run (dark)", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenFirstRunPreview() {
    NotificappTheme {
        HomeScreenContent(
            uiState = HomeUiState(
                monitoring = previewMonitoring,
                section = HomeSection.StarterRules(RuleTemplates.all.take(2).toImmutableList()),
                isLoading = false,
            ),
            onEvent = {},
            navigateTo = { _, _ -> },
        )
    }
}

@Preview(name = "First run, access off", showBackground = true)
@Composable
private fun HomeScreenFirstRunAccessOffPreview() {
    NotificappTheme {
        HomeScreenContent(
            uiState = HomeUiState(
                monitoring = MonitoringStatus(isListenerEnabled = false, monitoredAppCount = 0, ruleCount = 0),
                section = HomeSection.StarterRules(RuleTemplates.all.take(2).toImmutableList()),
                isLoading = false,
            ),
            onEvent = {},
            navigateTo = { _, _ -> },
        )
    }
}

@Preview(name = "Active", showBackground = true)
@Preview(name = "Active (dark)", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenActivePreview() {
    NotificappTheme {
        HomeScreenContent(
            uiState = HomeUiState(
                monitoring = previewMonitoring.copy(ruleCount = 5),
                weekStats = WeekStats(captured = 42, handled = 12),
                recentActivity = previewActivity,
                isLoading = false,
            ),
            onEvent = {},
            navigateTo = { _, _ -> },
        )
    }
}

private val previewSuggestions = persistentListOf(
    RecurringSuggestionUi(
        packageName = "com.example.bank",
        appName = "Bank App",
        normalizedTitleKey = "card purchase",
        sampleTitle = "Card purchase approved",
        sampleContent = "You spent 12.50 at Coffee Corner. Remaining balance and a very long trailing description follow here.",
        sampleNotificationId = "n1",
        occurrences = 7,
        coverage = RuleCoverage.UNCOVERED,
    ),
)

@Preview(name = "Access off", showBackground = true)
@Preview(name = "Access off (dark)", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenAccessOffPreview() {
    NotificappTheme {
        HomeScreenContent(
            uiState = HomeUiState(
                monitoring = MonitoringStatus(isListenerEnabled = false, monitoredAppCount = 3, ruleCount = 2),
                weekStats = WeekStats(captured = 42, handled = 12),
                recentActivity = previewActivity,
                isLoading = false,
            ),
            onEvent = {},
            navigateTo = { _, _ -> },
        )
    }
}

@Preview(name = "Active with suggestions", showBackground = true)
@Preview(name = "Active with suggestions (dark)", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenSuggestionsPreview() {
    NotificappTheme {
        HomeScreenContent(
            uiState = HomeUiState(
                monitoring = previewMonitoring.copy(ruleCount = 2),
                section = HomeSection.Recurring(previewSuggestions),
                weekStats = WeekStats(captured = 42, handled = 1),
                recentActivity = previewActivity,
                isLoading = false,
            ),
            onEvent = {},
            navigateTo = { _, _ -> },
        )
    }
}

@Preview(name = "Active, empty activity", showBackground = true)
@Preview(name = "Active, empty activity (dark)", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenEmptyActivityPreview() {
    NotificappTheme {
        HomeScreenContent(
            uiState = HomeUiState(
                monitoring = previewMonitoring.copy(ruleCount = 2),
                weekStats = WeekStats(captured = 5),
                isLoading = false,
            ),
            onEvent = {},
            navigateTo = { _, _ -> },
        )
    }
}

@Preview(name = "Loading", showBackground = true)
@Preview(name = "Loading (dark)", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenLoadingPreview() {
    NotificappTheme {
        HomeScreenContent(uiState = HomeUiState(), onEvent = {}, navigateTo = { _, _ -> })
    }
}

@Preview(name = "Error", showBackground = true)
@Preview(name = "Error (dark)", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenErrorPreview() {
    NotificappTheme {
        HomeScreenContent(
            uiState = HomeUiState(isLoading = false, hasError = true),
            onEvent = {},
            navigateTo = { _, _ -> },
        )
    }
}

@Preview(name = "No apps monitored", showBackground = true)
@Preview(name = "No apps monitored (dark)", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenNoAppsPreview() {
    NotificappTheme {
        HomeScreenContent(
            uiState = HomeUiState(
                monitoring = previewMonitoring.copy(monitoredAppCount = 0, ruleCount = 2),
                isLoading = false,
            ),
            onEvent = {},
            navigateTo = { _, _ -> },
        )
    }
}

@Preview(name = "Battery hint", showBackground = true)
@Preview(name = "Battery hint (dark)", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenBatteryHintPreview() {
    NotificappTheme {
        HomeScreenContent(
            uiState = HomeUiState(
                monitoring = previewMonitoring.copy(ruleCount = 5),
                weekStats = WeekStats(captured = 42, handled = 12),
                recentActivity = previewActivity,
                isLoading = false,
            ),
            onEvent = {},
            navigateTo = { _, _ -> },
            isBatteryOptimized = true,
        )
    }
}

private val previewLongActivity = RecentActivityUi(
    notificationId = "long",
    ruleName = "Descartar notificaciones promocionales repetidas de la aplicación bancaria",
    title = "Compra con tarjeta aprobada",
    subtitle = "Pagaste 12,50 en Coffee Corner. El saldo restante y una descripción final muy larga continúan aquí",
    packageName = "com.example.bank",
    appName = "Aplicación bancaria de ejemplo",
    executedAt = System.currentTimeMillis() - PREVIEW_ACTIVITY_AGE_MILLIS,
)

@Preview(name = "Large font", showBackground = true, fontScale = 2f)
@Composable
private fun HomeScreenLargeFontPreview() {
    NotificappTheme {
        HomeScreenContent(
            uiState = HomeUiState(
                monitoring = previewMonitoring.copy(ruleCount = 5),
                weekStats = WeekStats(captured = 42, handled = 12),
                recentActivity = previewActivity,
                isLoading = false,
            ),
            onEvent = {},
            navigateTo = { _, _ -> },
        )
    }
}

@Preview(name = "Long text", showBackground = true)
@Composable
private fun LongTextRowsPreview() {
    NotificappTheme {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GroupedListCard(items = listOf(previewLongActivity)) { RecentActivityRow(activity = it, onClick = {}) }
            SuggestionCard(
                suggestion = RecurringSuggestionUi(
                    packageName = "com.example.bank",
                    appName = "Aplicación bancaria de ejemplo con nombre largo",
                    normalizedTitleKey = "compra",
                    sampleTitle = "Compra con tarjeta aprobada en un comercio con un nombre extremadamente largo",
                    sampleContent = previewLongActivity.subtitle,
                    sampleNotificationId = "n2",
                    occurrences = 7,
                    coverage = RuleCoverage.UNCOVERED,
                ),
                onCreate = {},
                onSkip = {},
            )
        }
    }
}

@Preview(name = "Paused", showBackground = true)
@Preview(name = "Paused (dark)", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenPausedPreview() {
    NotificappTheme {
        HomeScreenContent(
            uiState = HomeUiState(
                monitoring = previewMonitoring.copy(isPaused = true, ruleCount = 3),
                weekStats = WeekStats(captured = 42, handled = 12),
                recentActivity = previewActivity,
                isLoading = false,
            ),
            onEvent = {},
            navigateTo = { _, _ -> },
        )
    }
}

@Preview(name = "Pending outbound reviews", showBackground = true)
@Preview(name = "Pending outbound reviews (dark)", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomePendingReviewsPreview() {
    NotificappTheme {
        HomeScreenContent(
            uiState = HomeUiState(
                monitoring = previewMonitoring.copy(ruleCount = 3),
                pendingReviews = persistentListOf(
                    PendingRuleReview("orders", "Order updates", UiText.DynamicString("Orders server")),
                    PendingRuleReview("parcels", "Parcel alerts", UiText.DynamicString("shipping.example.com")),
                    PendingRuleReview("receipts", "Receipts", UiText.DynamicString("Receipts server")),
                ),
                isLoading = false,
            ),
            onEvent = {},
            navigateTo = { _, _ -> },
        )
    }
}
