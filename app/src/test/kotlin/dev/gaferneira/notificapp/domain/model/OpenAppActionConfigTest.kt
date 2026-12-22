package dev.gaferneira.notificapp.domain.model

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class OpenAppActionConfigTest {
    private val app = AppInfo("com.example.auth", "Authenticator")

    @Test
    fun `factory writes the app and lock option and reads them back`() {
        val action = RuleAction.createOpenApp("open", app, LockedBehavior.SKIP, isEnabled = false)

        action.config shouldBe mapOf("open_app_package" to app.packageName, "open_app_label" to app.name, "locked_behavior" to "skip")
        action.getOpenAppPackage() shouldBe app.packageName
        action.getOpenAppName() shouldBe app.name
        action.getLockedBehavior() shouldBe LockedBehavior.SKIP
        action.isEnabled shouldBe false
    }

    @Test
    fun `a missing label falls back to the package and a blank package is no app`() {
        RuleAction("a", ActionType.OPEN_APP, config = mapOf("open_app_package" to "com.a")).getOpenAppName() shouldBe "com.a"
        RuleAction("a", ActionType.OPEN_APP, config = mapOf("open_app_package" to " ")).getOpenAppPackage() shouldBe null
    }

    @Test
    fun `open app is beta and runs in phase one without outbound authorization`() {
        val type = ActionType.OPEN_APP

        type.isBeta shouldBe true
        type.isTerminal shouldBe false
        type.isOutbound shouldBe false
    }
}
