package dev.gaferneira.notificapp.core.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack

/**
 * Create a navigation state that persists config changes and process death.
 *
 * For Ask71: We have a single top-level route (Home) with a linear back stack.
 *
 * @param startRoute The initial route when the app starts
 */
@Composable
fun rememberNavigationState(
    startRoute: Screen,
): NavigationState {
    val backStack: NavBackStack<NavKey> = rememberNavBackStack(startRoute)

    // Survives Activity recreation together with the restored back stack: a config change (e.g. a
    // per-app language switch) re-runs this composable with the same startRoute, and must keep the
    // restored stack instead of collapsing it back to the start route.
    var appliedStartKey by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(startRoute) {
        if (needsBackStackReset(appliedStartKey, startRoute)) {
            resetBackStack(backStack, startRoute)
            appliedStartKey = startRoute.toString()
        }
    }
    return remember(startRoute) {
        NavigationState(
            startRoute = startRoute,
            backStack = backStack,
        )
    }
}

/**
 * State holder for navigation state.
 *
 * Simplified for Ask71's single-stack architecture.
 *
 * @param startRoute The initial route that starts the back stack
 * @param backStack The back stack containing the navigation history
 */
class NavigationState(
    val startRoute: NavKey,
    val backStack: NavBackStack<NavKey>,
)

/**
 * Whether the back stack must be collapsed to [startRoute]: only when the start route actually
 * changed since it was last applied (e.g. onboarding -> app selection), never on re-composition
 * after Activity recreation.
 */
internal fun needsBackStackReset(appliedStartKey: String?, startRoute: NavKey): Boolean = appliedStartKey != startRoute.toString()

/**
 * Collapses the back stack to [startRoute], unless its first entry already is [startRoute]: the
 * stack is then kept as is.
 */
internal fun resetBackStack(backStack: MutableList<NavKey>, startRoute: NavKey) {
    // Initial app selection can already have navigated Home before updating the start route.
    if (backStack.firstOrNull() == startRoute) return
    backStack.clear()
    backStack.add(startRoute)
}
