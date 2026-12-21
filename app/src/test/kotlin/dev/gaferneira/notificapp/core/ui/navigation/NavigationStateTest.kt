package dev.gaferneira.notificapp.core.ui.navigation

import androidx.navigation3.runtime.NavKey
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class NavigationStateTest {

    @Test
    fun `only non-home root tabs return home on back`() {
        listOf(Screen.Data, Screen.Rules, Screen.Settings).forEach { tab ->
            isNonHomeRootTab(listOf(tab)) shouldBe true
            isNonHomeRootTab(listOf(tab, Screen.Inbox())) shouldBe false
        }
        isNonHomeRootTab(listOf(Screen.Home)) shouldBe false
        isNonHomeRootTab(listOf(Screen.Onboarding)) shouldBe false
        isNonHomeRootTab(emptyList()) shouldBe false
    }

    @Test
    fun `first composition applies the start route`() {
        needsBackStackReset(appliedStartKey = null, startRoute = Routes.home()) shouldBe true
    }

    @Test
    fun `recreation with the same start route keeps the restored back stack`() {
        // Given: the start route applied before an Activity recreation (e.g. per-app language change)
        val applied = Routes.appSelection(isInitialSetup = true).toString()

        // When/Then: the same start route after recreation does not reset the stack
        needsBackStackReset(applied, Routes.appSelection(isInitialSetup = true)) shouldBe false
    }

    @Test
    fun `a different start route resets the stack`() {
        needsBackStackReset(Routes.onboarding().toString(), Routes.appSelection(isInitialSetup = true)) shouldBe true
    }

    @Test
    fun `reset collapses the stack to exactly the start route`() {
        val stack = mutableListOf<NavKey>(Routes.home(), Routes.settings())

        resetBackStack(stack, Routes.appSelection(isInitialSetup = true))

        stack shouldBe listOf(Routes.appSelection(isInitialSetup = true))
    }

    @Test
    fun `reset keeps a stack that already starts at the start route`() {
        val stack = mutableListOf<NavKey>(Routes.home(), Routes.settings())

        resetBackStack(stack, Routes.home())

        stack shouldBe listOf(Routes.home(), Routes.settings())
    }

    @Test
    fun `reset replaces a stack that starts elsewhere with the start route`() {
        val stack = mutableListOf<NavKey>(Routes.appSelection(isInitialSetup = true))

        resetBackStack(stack, Routes.home())

        stack shouldBe listOf(Routes.home())
    }
}
