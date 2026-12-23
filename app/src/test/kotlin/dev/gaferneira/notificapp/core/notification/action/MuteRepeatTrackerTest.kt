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

    private val other = ConversationKey("app", id = "work")

    private suspend fun claim(
        length: Long = 60_000L,
        endsOnRead: Boolean = true,
        chat: ConversationKey = conversation,
        sbnKey: String? = "key",
        muteScope: MuteScope = scope,
    ) = tracker.claim(chat, mapOf(muteScope to MuteWindowSpec(length, endsOnRead)), sbnKey)

    private suspend fun read(sbnKey: String = "key") = tracker.onRemoved(sbnKey, MuteRemovalSignal.READ_BY_USER)

    private suspend fun appRemoves(sbnKey: String = "key") = tracker.onRemoved(sbnKey, MuteRemovalSignal.REMOVED_BY_APP)

    @Test
    fun `a user read closes the window at once`() = runTest {
        claim()

        read()

        claim() shouldBe setOf(scope)
    }

    @Test
    fun `a post within a second of an app removal is a refresh`() = runTest {
        claim()
        appRemoves()

        now += 1_000
        claim() shouldBe emptySet()

        now += 5_000
        claim() shouldBe emptySet()
    }

    @Test
    fun `a post later than a second after an app removal opens a new window`() = runTest {
        claim()
        appRemoves()

        now += 1_001

        claim() shouldBe setOf(scope)
    }

    @Test
    fun `a post that is not claimed clears the mark`() = runTest {
        claim()
        appRemoves()
        now += 500
        tracker.onPosted(conversation, "key")

        now += 5_000

        claim() shouldBe emptySet()
    }

    @Test
    fun `a second app removal does not restart the second`() = runTest {
        claim()
        appRemoves()
        now += 900
        appRemoves()

        now += 200

        claim() shouldBe setOf(scope)
    }

    @Test
    fun `a window that does not end on read ignores removals`() = runTest {
        claim(endsOnRead = false)

        read()
        appRemoves()
        now += 2_000

        claim(endsOnRead = false) shouldBe emptySet()
    }

    @Test
    fun `a changed flag applies to the open window without restarting it`() = runTest {
        claim(endsOnRead = false)
        now += 30_000
        claim(endsOnRead = true) shouldBe emptySet()

        now += 30_000
        claim() shouldBe setOf(scope)

        claim(endsOnRead = false) shouldBe emptySet()
        read()
        claim(endsOnRead = false) shouldBe emptySet()
    }

    @Test
    fun `a removal leaves another conversation alone`() = runTest {
        claim()
        claim(chat = other, sbnKey = "other-key")

        read()

        claim(chat = other, sbnKey = "other-key") shouldBe emptySet()
    }

    @Test
    fun `an sbnKey shared by several conversations closes all of them`() = runTest {
        claim()
        claim(chat = other)

        read()

        claim() shouldBe setOf(scope)
        claim(chat = other) shouldBe setOf(scope)
    }

    @Test
    fun `reading a repeat's sbnKey closes the window`() = runTest {
        claim()
        claim(sbnKey = "second")

        read("second")

        claim() shouldBe setOf(scope)
    }

    @Test
    fun `rules with different flags are closed apart`() = runTest {
        val kept = MuteScope("other-rule", "action")
        claim()
        claim(endsOnRead = false, muteScope = kept)

        read()

        claim() shouldBe setOf(scope)
        claim(endsOnRead = false, muteScope = kept) shouldBe emptySet()
    }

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
