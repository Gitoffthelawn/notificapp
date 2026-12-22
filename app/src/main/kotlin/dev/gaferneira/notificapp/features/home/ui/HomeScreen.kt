package dev.gaferneira.notificapp.features.home.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.AdvisoryCard
import dev.gaferneira.notificapp.core.designsystem.component.AppLogo
import dev.gaferneira.notificapp.core.designsystem.component.SectionHeader
import dev.gaferneira.notificapp.core.designsystem.component.StatTileVariant
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.rulesharing.RuleTemplateInfo
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.core.ui.navigation.AppDestinations
import dev.gaferneira.notificapp.core.ui.navigation.MainBottomNav
import dev.gaferneira.notificapp.core.ui.navigation.NavOptions
import dev.gaferneira.notificapp.core.ui.navigation.Routes
import dev.gaferneira.notificapp.core.ui.navigation.Screen
import dev.gaferneira.notificapp.core.ui.navigation.navOptions
import dev.gaferneira.notificapp.core.ui.utils.OnResumeEffect
import dev.gaferneira.notificapp.features.home.contract.HomeEffect
import dev.gaferneira.notificapp.features.home.contract.HomeEvent
import dev.gaferneira.notificapp.features.home.contract.HomeSection
import dev.gaferneira.notificapp.features.home.contract.HomeUiState
import dev.gaferneira.notificapp.features.home.contract.WeekStats
import dev.gaferneira.notificapp.features.home.viewmodel.HomeViewModel
import dev.gaferneira.notificapp.util.isIgnoringBatteryOptimizations
import dev.gaferneira.notificapp.util.openBatteryOptimizationSettings
import dev.gaferneira.notificapp.util.openNotificationListenerSettings

@Composable
fun HomeScreen(
    navigateTo: (Screen, NavOptions?) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    // Platform state read in the UI layer (keeps PowerManager out of the ViewModel); refreshed on every resume
    // because the user toggles it in system settings and comes back.
    var isBatteryOptimized by remember { mutableStateOf(false) }

    OnResumeEffect {
        isBatteryOptimized = !isIgnoringBatteryOptimizations(context)
        viewModel.onEvent(HomeEvent.OnResume)
    }

    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is HomeEffect.NavigateToRuleDetails -> navigateTo(Routes.ruleDetails(effect.ruleId), null)
            HomeEffect.NavigateToRules -> navigateTo(Routes.rules(), navOptions { clearStack() })
            is HomeEffect.NavigateToRuleEditor ->
                navigateTo(Routes.ruleEditor(ruleId = effect.ruleId, notificationId = effect.notificationId), null)

            is HomeEffect.NavigateToNotificationDetail ->
                navigateTo(Routes.notificationDetails(effect.notificationId), null)

            is HomeEffect.NavigateToInbox -> navigateTo(Routes.inbox(initialStatus = effect.initialStatus, since = effect.since), null)

            is HomeEffect.ShowError -> snackbarHostState.showSnackbar(effect.message.asString(context))
        }
    }

    HomeScreenContent(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        navigateTo = navigateTo,
        snackbarHostState = snackbarHostState,
        onEnableAccess = { openNotificationListenerSettings(context) },
        isBatteryOptimized = isBatteryOptimized,
        onOpenBatterySettings = { openBatteryOptimizationSettings(context) },
        onCreateFromTemplate = { template ->
            navigateTo(Routes.ruleEditor(templateAssetFileName = template.assetFileName), null)
        },
    )
}

/** Which top-level body Home shows; content never renders before the first emission. */
private enum class HomePhase { Loading, Error, Content }

private val HomeUiState.phase: HomePhase
    get() = when {
        // A retry keeps the error card up (isLoading + hasError): its button shows the progress.
        hasError -> HomePhase.Error
        isLoading -> HomePhase.Loading
        else -> HomePhase.Content
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreenContent(
    uiState: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    navigateTo: (Screen, NavOptions?) -> Unit,
    onCreateFromTemplate: (RuleTemplateInfo) -> Unit = {},
    onEnableAccess: () -> Unit = {},
    isBatteryOptimized: Boolean = false,
    onOpenBatterySettings: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val tokens = NotificappTheme.tokens
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = tokens.colors.canvas,
        topBar = { HomeTopBar(scrollBehavior) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = { MainBottomNav(selectedDestination = AppDestinations.HOME, navigateTo = navigateTo) },
    ) { innerPadding ->
        Crossfade(targetState = uiState.phase, label = "homePhase") { phase ->
            val bodyModifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = tokens.spacing.gutter)
            when (phase) {
                HomePhase.Loading -> HomeLoadingState(modifier = bodyModifier)
                HomePhase.Error -> HomeErrorState(onRetry = { onEvent(HomeEvent.OnRetry) }, isRetrying = uiState.isLoading, modifier = bodyModifier)
                HomePhase.Content -> HomeContentList(
                    uiState = uiState,
                    contentPadding = innerPadding,
                    callbacks = HomeContentCallbacks(
                        onEvent = onEvent,
                        navigateTo = navigateTo,
                        onCreateFromTemplate = onCreateFromTemplate,
                        onEnableAccess = onEnableAccess,
                        onOpenBatterySettings = onOpenBatterySettings,
                    ),
                    isBatteryOptimized = isBatteryOptimized,
                )
            }
        }
    }
}

/** Everything the content list can trigger, grouped to keep signatures short. */
private class HomeContentCallbacks(
    val onEvent: (HomeEvent) -> Unit,
    val navigateTo: (Screen, NavOptions?) -> Unit,
    val onCreateFromTemplate: (RuleTemplateInfo) -> Unit,
    val onEnableAccess: () -> Unit,
    val onOpenBatterySettings: () -> Unit,
) {
    val heroActions = HomeHeroActions(
        onResumeMonitoring = { onEvent(HomeEvent.OnResumeMonitoring) },
        onManageApps = { navigateTo(Routes.appSelection(), null) },
        onEnableAccess = onEnableAccess,
        onCapturedClick = { onEvent(HomeEvent.OnCapturedClick) },
        onHandledClick = { onEvent(HomeEvent.OnHandledClick) },
    )
}

@Composable
private fun HomeContentList(
    uiState: HomeUiState,
    contentPadding: PaddingValues,
    callbacks: HomeContentCallbacks,
    isBatteryOptimized: Boolean,
) {
    val tokens = NotificappTheme.tokens
    // First run: the checklist is the whole story, so hide the empty stats and activity below it.
    val isFirstRun = uiState.isFirstRun()
    val listState = rememberLazyListState()
    val reviewIds = uiState.pendingReviews.map { it.id }
    var shownReviewIds by rememberSaveable { mutableStateOf(reviewIds) }
    // The list keeps its place when a card is added above it, which would leave a new review out of sight.
    LaunchedEffect(reviewIds) {
        if (reviewIds.any { it !in shownReviewIds }) listState.scrollToItem(0)
        shownReviewIds = reviewIds
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(
            start = tokens.spacing.gutter,
            end = tokens.spacing.gutter,
            top = tokens.spacing.sm,
            bottom = tokens.spacing.xl,
        ),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.sectionGap),
    ) {
        items(uiState.pendingReviews.take(MAX_VISIBLE_REVIEWS), key = { "review_${it.id}" }) { review ->
            AdvisoryCard(
                icon = Icons.Outlined.Warning,
                title = stringResource(R.string.outbound_review_card_title, review.name),
                message = stringResource(R.string.outbound_review_card_message, review.destinationLabel.asString()),
                actionLabel = stringResource(R.string.outbound_review_card_action),
                onAction = { callbacks.onEvent(HomeEvent.OnReviewRule(review.id)) },
            )
        }
        val remaining = uiState.pendingReviews.size - MAX_VISIBLE_REVIEWS
        if (remaining > 0) {
            item(key = "more_reviews") {
                TextButton(onClick = { callbacks.onEvent(HomeEvent.OnSeeAllPendingReviews) }) {
                    Text(stringResource(R.string.outbound_review_more, remaining))
                }
            }
        }
        // The checklist reports access/apps status itself, so the hero stands aside while it shows.
        if (uiState.section !is HomeSection.StarterRules) {
            item(key = "hero") {
                HomeHero(
                    monitoring = uiState.monitoring,
                    weekStats = uiState.weekStats,
                    showStats = !isFirstRun,
                    actions = callbacks.heroActions,
                    modifier = Modifier.animateItem(),
                )
            }
        }
        if (isBatteryOptimized && !isFirstRun && uiState.monitoring.isListenerEnabled) {
            item(key = "battery") {
                BatteryHintCard(onOpenSettings = callbacks.onOpenBatterySettings, modifier = Modifier.animateItem())
            }
        }
        sectionItem(uiState, callbacks)
        if (!isFirstRun) activityItems(uiState, callbacks)
    }
}

private fun HomeUiState.isFirstRun(): Boolean = section is HomeSection.StarterRules && weekStats == WeekStats() && recentActivity.isEmpty()

/** The state-dependent section: first-run checklist, recurring suggestions, or nothing. */
private fun LazyListScope.sectionItem(uiState: HomeUiState, callbacks: HomeContentCallbacks) {
    when (val section = uiState.section) {
        is HomeSection.StarterRules -> item(key = "checklist") {
            GetStartedSection(
                monitoring = uiState.monitoring,
                templates = section.templates,
                onEnableAccess = callbacks.onEnableAccess,
                onManageApps = { callbacks.navigateTo(Routes.appSelection(), null) },
                onCreateFromTemplate = callbacks.onCreateFromTemplate,
                modifier = Modifier.animateItem(),
            )
        }

        is HomeSection.Recurring -> item(key = "suggestions") {
            Column(modifier = Modifier.animateItem()) {
                RecurringSuggestionsSection(
                    suggestions = section.suggestions,
                    onCreateFromSuggestion = { callbacks.onEvent(HomeEvent.OnCreateRuleFromSuggestion(it)) },
                    onSkipSimilar = { callbacks.onEvent(HomeEvent.OnSkipSimilar(it)) },
                )
            }
        }

        HomeSection.None -> Unit
    }
}

private fun LazyListScope.activityItems(uiState: HomeUiState, callbacks: HomeContentCallbacks) {
    // Outside the hero (checklist still showing but the user already has activity), the stats get their own row.
    if (uiState.section is HomeSection.StarterRules) {
        item(key = "stats") {
            StandaloneWeekStats(weekStats = uiState.weekStats, actions = callbacks.heroActions, modifier = Modifier.animateItem())
        }
    }
    item(key = "activity") {
        Column(modifier = Modifier.animateItem()) {
            RecentActivitySection(
                recentActivity = uiState.recentActivity,
                onRowClick = { callbacks.onEvent(HomeEvent.OnRecentActivityClick(it)) },
                onSeeAll = { callbacks.onEvent(HomeEvent.OnSeeAllActivity) },
            )
        }
    }
}

@Composable
private fun StandaloneWeekStats(weekStats: WeekStats, actions: HomeHeroActions, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.headerGap)) {
        SectionHeader(title = stringResource(R.string.home_last_7_days_title))
        if (weekStats.handled > 0) {
            Text(
                text = pluralStringResource(R.plurals.home_week_summary, weekStats.handled, weekStats.handled),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textSecondary,
            )
        }
        WeekStatTiles(weekStats = weekStats, variant = StatTileVariant.Card, actions = actions)
    }
}

/** Canvas-colored app bar that lifts to the card color once content scrolls under it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeTopBar(scrollBehavior: TopAppBarScrollBehavior) {
    val tokens = NotificappTheme.tokens
    TopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
                AppLogo(size = tokens.sizes.icon + tokens.spacing.xs)
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = tokens.colors.textPrimary,
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = tokens.colors.canvas,
            scrolledContainerColor = tokens.colors.card,
        ),
        scrollBehavior = scrollBehavior,
    )
}

private const val MAX_VISIBLE_REVIEWS = 2
