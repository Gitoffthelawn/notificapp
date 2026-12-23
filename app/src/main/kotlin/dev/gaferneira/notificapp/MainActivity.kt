package dev.gaferneira.notificapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dagger.hilt.android.AndroidEntryPoint
import dev.gaferneira.notificapp.core.backup.BackupFile
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.notification.EnforceRetentionUseCase
import dev.gaferneira.notificapp.core.notification.action.quickactions.EXTRA_NOTIFICATION_ID
import dev.gaferneira.notificapp.core.notification.outbound.AndroidForwardingNotifier.Companion.ACTION_OPEN_FORWARDING_RULES
import dev.gaferneira.notificapp.core.notification.outbound.AndroidForwardingNotifier.Companion.EXTRA_OUTBOUND_RULE_ID
import dev.gaferneira.notificapp.core.rulesharing.IncomingRuleFile
import dev.gaferneira.notificapp.core.ui.locale.LocaleController
import dev.gaferneira.notificapp.core.ui.messaging.AppMessenger
import dev.gaferneira.notificapp.core.ui.navigation.LocalShowCreateHint
import dev.gaferneira.notificapp.core.ui.navigation.NavOptions
import dev.gaferneira.notificapp.core.ui.navigation.NavigationCommand
import dev.gaferneira.notificapp.core.ui.navigation.NavigationHandler
import dev.gaferneira.notificapp.core.ui.navigation.Navigator
import dev.gaferneira.notificapp.core.ui.navigation.Routes
import dev.gaferneira.notificapp.core.ui.navigation.Screen
import dev.gaferneira.notificapp.core.ui.navigation.rememberNavigationState
import dev.gaferneira.notificapp.core.ui.utils.isDarkTheme
import dev.gaferneira.notificapp.domain.model.preferences.ThemePreference
import dev.gaferneira.notificapp.domain.repository.UserPreferencesRepository
import dev.gaferneira.notificapp.features.activitylog.ui.ActivityLogScreen
import dev.gaferneira.notificapp.features.appselection.ui.AppSelectionScreen
import dev.gaferneira.notificapp.features.backup.ui.BackupScreen
import dev.gaferneira.notificapp.features.databrowser.ui.DataBrowserScreen
import dev.gaferneira.notificapp.features.home.ui.HomeScreen
import dev.gaferneira.notificapp.features.inbox.ui.InboxScreen
import dev.gaferneira.notificapp.features.insights.ui.InsightsScreen
import dev.gaferneira.notificapp.features.notificationdetail.ui.NotificationDetailScreen
import dev.gaferneira.notificapp.features.onboarding.ui.OnboardingScreen
import dev.gaferneira.notificapp.features.ruledetails.ui.RuleDetailsScreen
import dev.gaferneira.notificapp.features.ruleeditor.ui.RuleEditorScreen
import dev.gaferneira.notificapp.features.rules.ui.RulesScreen
import dev.gaferneira.notificapp.features.ruletemplates.ui.RuleTemplatesScreen
import dev.gaferneira.notificapp.features.ruletrace.ui.RuleTraceScreen
import dev.gaferneira.notificapp.features.settings.ui.AboutScreen
import dev.gaferneira.notificapp.features.settings.ui.DataStorageScreen
import dev.gaferneira.notificapp.features.settings.ui.SettingsScreen
import dev.gaferneira.notificapp.features.settings.ui.licenses.OpenSourceLicensesScreen
import dev.gaferneira.notificapp.features.webhook.ui.WebhookEditorScreen
import dev.gaferneira.notificapp.features.webhook.ui.WebhookListScreen
import dev.gaferneira.notificapp.util.isNotificationListenerEnabled
import dev.gaferneira.notificapp.util.openNotificationListenerSettings
import kotlinx.coroutines.launch
import javax.inject.Inject
import android.graphics.Color as AndroidColor

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject
    lateinit var navigationHandler: NavigationHandler

    @Inject
    lateinit var appMessenger: AppMessenger

    @Inject
    lateinit var enforceRetentionUseCase: EnforceRetentionUseCase

    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    // Same instance the Notificapp composable gets from hiltViewModel() (activity-scoped).
    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Only a fresh launch: a recreation (rotation) or a relaunch from recents replays the old
        // intent and would repeat an import or open notification details again.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
            handleIncomingIntent(intent)
        }

        // Retention sweep: apply the user's retention preference once per process
        // lifetime, driven by their actual setting instead of a hardcoded window. Guarded so
        // config changes (e.g. rotation), which recreate the Activity and re-run onCreate,
        // don't re-issue the delete query every time.
        if (!hasEnforcedRetentionThisProcess) {
            hasEnforcedRetentionThisProcess = true
            lifecycleScope.launch { enforceRetentionUseCase() }
        }

        // Apply the stored language preference and keep reacting to changes made from Settings
        // while the app is running. Collected on lifecycleScope's default Main dispatcher since
        // AppCompatDelegate.setApplicationLocales must run on the main thread.
        lifecycleScope.launch {
            userPreferencesRepository.observeLanguage().collect { language ->
                LocaleController.applyLanguage(language)
            }
        }

        setContent {
            val themePreference by userPreferencesRepository.observeTheme()
                .collectAsStateWithLifecycle(initialValue = ThemePreference.SYSTEM)
            val darkTheme = themePreference.isDarkTheme()

            // Keep system bar icon contrast in sync with the forced theme (enableEdgeToEdge only follows the system).
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(
                        DefaultLightScrim,
                        DefaultDarkScrim,
                    ) { darkTheme },
                )
                onDispose {}
            }

            NotificappTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Notificapp(
                        navigationHandler = navigationHandler,
                        appMessenger = appMessenger,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent) {
        val notificationId = intent.getStringExtra(EXTRA_NOTIFICATION_ID)
        if (notificationId != null) {
            // Consume this delivery before handing it to the retained ViewModel.
            intent.removeExtra(EXTRA_NOTIFICATION_ID)
            mainViewModel.onNotificationDetailsRequested(notificationId)
        }
        if (intent.action == ACTION_OPEN_FORWARDING_RULES) {
            val ruleId = intent.getStringExtra(EXTRA_OUTBOUND_RULE_ID)
            intent.action = null
            intent.removeExtra(EXTRA_OUTBOUND_RULE_ID)
            mainViewModel.onForwardingRulesRequested(ruleId)
        }
        handleIncomingRuleFile(intent)
    }

    /**
     * "Open with" / share-target entry: hands the document uri to the rules import flow (see
     * [MainViewModel.onExternalRuleFile]) or, when it is a backup, to the Backup screen
     * ([MainViewModel.onExternalBackupFile]).
     */
    private fun handleIncomingRuleFile(intent: Intent) {
        val stream = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        val uri = IncomingRuleFile.uriFrom(intent.action, intent.data?.toString(), stream?.toString()) ?: return
        if (BackupFile.isBackup(intent.type, uri)) mainViewModel.onExternalBackupFile(uri) else mainViewModel.onExternalRuleFile(uri)
    }

    private companion object {
        var hasEnforcedRetentionThisProcess = false

        // Same scrims enableEdgeToEdge() uses by default for the 3-button navigation bar.
        val DefaultLightScrim = AndroidColor.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DefaultDarkScrim = AndroidColor.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}

/**
 * App flow states. Initial setup is "listener enabled + at least one saved app":
 * 1. ONBOARDING - First-time user (no saved apps) without notification access
 * 2. APP_SELECTION - Access granted but no apps saved yet (initial setup, opt-in selection)
 * 3. MAIN_APP - At least one saved app. Access may have been revoked since; Home's access-off
 *    banner handles that.
 */
enum class AppFlowState {
    ONBOARDING,
    APP_SELECTION,
    MAIN_APP,
}

@Composable
fun Notificapp(
    navigationHandler: NavigationHandler,
    appMessenger: AppMessenger,
    viewModel: MainViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val appFlowState by viewModel.appFlowState.collectAsStateWithLifecycle()

    // Resolve the initial flow state, then re-check on every resume - but only during onboarding
    // (waiting for notification access).
    // APP_SELECTION is left via its own Continue action: selections persist on toggle, so a
    // resume mid-selection would otherwise jump to MAIN_APP after the first app. Once past,
    // re-deriving the flow state on every resume would tear down and recreate the NavDisplay
    // below (rememberNavigationState resets its back stack whenever it's freshly composed),
    // wiping the user's navigation stack and any in-progress screen state every time the
    // activity resumes - including after returning from an external activity launched via an
    // ActivityResultContract (e.g. a system picker).
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    LaunchedEffect(lifecycleState) {
        // null = initial check still pending, so it must also pass or the state never resolves.
        val needsCheck = appFlowState == null || appFlowState == AppFlowState.ONBOARDING
        if (lifecycleState == Lifecycle.State.RESUMED && needsCheck) {
            viewModel.recheckFlowState(isNotificationListenerEnabled(context))
        }
    }

    // null = still checking; keep the splash/blank frame until the first check resolves
    val currentFlowState = appFlowState ?: return

    // Navigation setup
    val startRoute: Screen = when (currentFlowState) {
        AppFlowState.ONBOARDING -> Routes.onboarding()
        AppFlowState.APP_SELECTION -> Routes.appSelection(isInitialSetup = true)
        AppFlowState.MAIN_APP -> Routes.home()
    }

    val navigationState = rememberNavigationState(startRoute = startRoute)
    val navigator = remember(navigationState) { Navigator(navigationState) }

    // Handle navigation commands from ViewModels. Lifecycle-gated so the back stack is never
    // mutated while the Activity is stopped; commands emitted during a stop/gap queue in the
    // NavigationHandler's Channel and deliver once collection resumes, instead of being dropped.
    LaunchedEffect(navigationHandler, navigator, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            navigationHandler.navigationFlow.collect { command ->
                when (command) {
                    is NavigationCommand.Navigate -> navigate(navigator, command.screen)
                    is NavigationCommand.GoBack -> navigator.goBack()
                    // Already showing that destination (e.g. a file opened while on Rules): keep it
                    // and its state instead of re-adding it.
                    is NavigationCommand.ClearAndNavigate -> clearAndNavigate(navigator, viewModel, command.screen)
                }
            }
        }
    }

    // Handle back button
    BackHandler(enabled = navigator.canGoBack() || navigator.isNonHomeRootTab()) {
        if (navigator.isNonHomeRootTab()) navigator.clearAndNavigate(Routes.home()) else navigator.goBack()
    }

    // App-level snackbar: shows one-shot messages that outlive the screen that posted them
    // (e.g. "Rule saved" from the editor, which pops itself right after). Lifecycle-gated like
    // navigation so queued messages wait while the Activity is stopped.
    val messageHostState = remember { SnackbarHostState() }
    LaunchedEffect(appMessenger, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            appMessenger.messages.collect { message ->
                messageHostState.showSnackbar(message.asString(context))
            }
        }
    }

    // No rules yet: every tab's bottom bar points an arrow at the create button.
    val showCreateHint by viewModel.showCreateHint.collectAsStateWithLifecycle()
    CompositionLocalProvider(LocalShowCreateHint provides showCreateHint) {
        NotificappNavHost(navigator = navigator, context = context, messageHostState = messageHostState)
    }
}

/** Rule details already on top (e.g. its review alert was tapped) stay put instead of stacking a duplicate. */
private fun navigate(navigator: Navigator, screen: Screen) {
    if (screen is Screen.RuleDetails && screen == navigator.currentRoute()) return
    navigator.navigate(screen, NavOptions(launchSingleTop = screen == Screen.Rules))
}

private fun clearAndNavigate(navigator: Navigator, viewModel: MainViewModel, screen: Screen) {
    val currentRoute = navigator.currentRoute()
    if (currentRoute != screen) navigator.clearAndNavigate(screen)
    if (currentRoute == Routes.appSelection(isInitialSetup = true) && screen == Screen.Home) {
        viewModel.onInitialAppSelectionComplete()
    }
}

@Composable
private fun NotificappNavHost(navigator: Navigator, context: Context, messageHostState: SnackbarHostState) {
    Box(modifier = Modifier.fillMaxSize()) {
        NavDisplay(
            backStack = navigator.state.backStack,
            onBack = { navigator.goBack() },
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = notificappEntryProvider(navigator, context),
        )

        SnackbarHost(
            hostState = messageHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding(),
        )

        // Debug overlay (only in debug builds)
        DebugNavOverlay(navigator = navigator)
    }
}

/** Builds the `entryProvider` mapping every [Screen] to its Composable, split out of
 * [NotificappNavHost] to keep that function within the LongMethod threshold. */
private fun notificappEntryProvider(navigator: Navigator, context: Context): (NavKey) -> NavEntry<NavKey> = entryProvider {
    entry<Screen.Onboarding> {
        OnboardingScreen(
            onOpenNotificationSettings = { openNotificationListenerSettings(context) },
        )
    }

    entry<Screen.AppSelection> { screen ->
        AppSelectionScreen(isInitialSetup = screen.isInitialSetup)
    }

    mainTabEntries(navigator)
    settingsEntries(navigator)
    ruleEntries(navigator)

    // Detail screens with slide transitions
    entry<Screen.NotificationDetails> { screen ->
        NotificationDetailScreen(
            notificationId = screen.notificationId,
        )
    }

    entry<Screen.DataBrowser> { screen ->
        DataBrowserScreen(
            navigateTo = navigator::navigate,
            navigateBack = navigator::goBack,
            initialRuleId = screen.ruleId,
            initialSince = screen.since,
        )
    }

    entry<Screen.Backup> {
        BackupScreen()
    }

    entry<Screen.WebhookList> {
        WebhookListScreen(
            onBackClick = navigator::goBack,
        )
    }

    entry<Screen.WebhookEditor> { screen ->
        WebhookEditorScreen(
            webhookId = screen.webhookId,
            onBackClick = navigator::goBack,
        )
    }
}

/** Entries for the rule screens: details, trace, editor and the template gallery. */
private fun EntryProviderScope<NavKey>.ruleEntries(navigator: Navigator) {
    entry<Screen.RuleDetails> { screen ->
        RuleDetailsScreen(
            ruleId = screen.ruleId,
        )
    }

    entry<Screen.RuleTrace> { screen ->
        RuleTraceScreen(
            ruleId = screen.ruleId,
            notificationId = screen.notificationId,
        )
    }

    entry<Screen.ActivityLog> { screen ->
        ActivityLogScreen(
            ruleId = screen.ruleId,
            includeDryRun = screen.includeDryRun,
            navigateTo = navigator::navigate,
            navigateBack = navigator::goBack,
        )
    }

    entry<Screen.RuleEditor> { screen ->
        RuleEditorScreen(
            ruleId = screen.ruleId,
            notificationId = screen.notificationId,
            templateAssetFileName = screen.templateAssetFileName,
        )
    }

    entry<Screen.RuleTemplates> {
        RuleTemplatesScreen(
            navigateTo = navigator::navigate,
            navigateBack = navigator::goBack,
        )
    }
}

/** Entries for the Settings sub-screens (reached from the Settings hub, no bottom navigation). */
private fun EntryProviderScope<NavKey>.settingsEntries(navigator: Navigator) {
    entry<Screen.DataStorage> {
        DataStorageScreen(
            onBackClick = navigator::goBack,
            navigateTo = navigator::navigate,
        )
    }

    entry<Screen.About> {
        AboutScreen(
            onBackClick = navigator::goBack,
            navigateTo = navigator::navigate,
        )
    }

    entry<Screen.OpenSourceLicenses> {
        OpenSourceLicensesScreen(
            onBackClick = navigator::goBack,
        )
    }
}

/** Entries for the destinations reachable from the bottom navigation bar. */
private fun EntryProviderScope<NavKey>.mainTabEntries(navigator: Navigator) {
    entry<Screen.Home> {
        HomeScreen(
            navigateTo = navigator::navigate,
        )
    }

    entry<Screen.Inbox> { screen ->
        InboxScreen(
            initialStatus = screen.initialStatus,
            since = screen.since,
            app = screen.app,
            navigateTo = navigator::navigate,
            navigateBack = navigator::goBack,
        )
    }

    entry<Screen.Data> {
        InsightsScreen(
            navigateTo = navigator::navigate,
        )
    }

    entry<Screen.Rules> {
        RulesScreen(
            navigateTo = navigator::navigate,
        )
    }

    entry<Screen.Settings> {
        SettingsScreen(
            navigateTo = navigator::navigate,
        )
    }
}

/**
 * Debug overlay for navigation debugging.
 * Only shown in debug builds.
 *
 * @param navigator The navigator to observe
 */
@Composable
private fun DebugNavOverlay(navigator: Navigator, showDebugOverlay: Boolean = false) {
    // Show only in debug builds
    if (BuildConfig.DEBUG && showDebugOverlay) {
        Column(
            modifier = Modifier
                .padding(8.dp)
                .background(Color.Black.copy(alpha = 0.4f))
                .padding(8.dp),
        ) {
            Text(
                text = "Stack: ${navigator.backStackSize()}",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "Current: ${navigator.currentRoute()?.javaClass?.simpleName ?: "None"}",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun NotificappPreview() {
    NotificappTheme {
        // Preview without dependencies
        Text("Notificapp Preview")
    }
}
