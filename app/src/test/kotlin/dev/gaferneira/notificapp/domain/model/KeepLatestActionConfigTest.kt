package dev.gaferneira.notificapp.domain.model

import dev.gaferneira.notificapp.testutil.createTestAction
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class KeepLatestActionConfigTest {

    private fun keep(vararg config: Pair<String, String>) = createTestAction(type = ActionType.KEEP_LATEST, config = mapOf(*config))

    @Test
    fun `an absent scope means the conversation`() {
        keep().getKeepLatestScope() shouldBe KeepLatestScope.CONVERSATION
    }

    @Test
    fun `an unknown scope means the conversation`() {
        keep(KEEP_LATEST_SCOPE_KEY to "everything").getKeepLatestScope() shouldBe KeepLatestScope.CONVERSATION
    }

    @Test
    fun `the app scope is read`() {
        keep(KEEP_LATEST_SCOPE_KEY to "app").getKeepLatestScope() shouldBe KeepLatestScope.APP
    }

    @Test
    fun `the conversation scope stores no config and the app scope round trips`() {
        RuleAction.createKeepLatest("k").config shouldBe emptyMap()
        RuleAction.createKeepLatest("k", KeepLatestScope.APP).getKeepLatestScope() shouldBe KeepLatestScope.APP
    }
}
