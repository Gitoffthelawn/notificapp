package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.domain.model.ConversationId
import dev.gaferneira.notificapp.testutil.createTestMuteRepeatTracker
import dev.gaferneira.notificapp.testutil.createTestNotification
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class MuteRepeatTrackerTest {

    private var now = 1_000_000L
    private val tracker = createTestMuteRepeatTracker { now }
    private val scope = MuteScope("rule", "action")
    private val conversation = ConversationKey("app", id = "family")

    private suspend fun claim(length: Long = 60_000L) = tracker.claim(conversation, mapOf(scope to length))

    @Test
    fun `a window is claimed once until it elapses`() = runTest {
        claim() shouldBe setOf(scope)

        now += 59_999
        claim() shouldBe emptySet()

        now += 1
        claim() shouldBe setOf(scope)
    }

    @Test
    fun `a released window can be claimed again`() = runTest {
        tracker.release(conversation, claim())

        claim() shouldBe setOf(scope)
    }

    @Test
    fun `a clock set back does not keep the conversation silent`() = runTest {
        claim()

        now -= 3_600_000

        claim() shouldBe setOf(scope)
    }

    @Test
    fun `the conversation id wins over the title`() {
        val first = createTestNotification(title = "Mia").copy(conversationId = ConversationId("chat"))

        first.conversationKey() shouldBe first.copy(title = "Leo").conversationKey()
        first.conversationKey() shouldNotBe first.copy(conversationId = ConversationId("other")).conversationKey()
    }

    @Test
    fun `without an id the normalized title is the conversation`() {
        val mia = createTestNotification(title = "Mia Lopez")

        mia.conversationKey() shouldBe mia.copy(title = "  MIA LOPEZ ").conversationKey()
        mia.conversationKey() shouldNotBe mia.copy(title = "Leo").conversationKey()
        mia.conversationKey() shouldNotBe mia.copy(packageName = "other.app").conversationKey()
    }

    @Test
    fun `numbers in a title keep conversations apart`() {
        val number = createTestNotification(title = "+34 600 111 222")

        number.conversationKey() shouldNotBe number.copy(title = "+34 600 333 444").conversationKey()
    }

    @Test
    fun `a message counter does not start a new conversation`() {
        val mia = createTestNotification(title = "Mia")

        mia.conversationKey() shouldBe mia.copy(title = "Mia (2 messages)").conversationKey()
    }

    @Test
    fun `without an id or title the app is the conversation`() {
        createTestNotification(title = null).conversationKey() shouldBe createTestNotification(title = " ").conversationKey()
    }

    @Test
    fun `a notification never prints its conversation id`() {
        createTestNotification().copy(conversationId = ConversationId("secret-chat")).toString() shouldNotContain "secret-chat"
    }
}
