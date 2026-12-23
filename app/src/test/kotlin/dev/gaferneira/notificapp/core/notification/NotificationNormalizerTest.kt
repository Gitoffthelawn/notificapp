package dev.gaferneira.notificapp.core.notification

import dev.gaferneira.notificapp.domain.model.ButtonSemanticType
import dev.gaferneira.notificapp.domain.model.ConversationId
import dev.gaferneira.notificapp.domain.model.NotificationButton
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.ZoneId

class NotificationNormalizerTest {

    private val normalizer = NotificationNormalizer()
    private val utc = ZoneId.of("UTC")

    @Suppress("LongParameterList")
    private fun rawData(
        packageName: String = "com.example.app",
        notificationId: Int = 42,
        postTime: Long = 1_000L,
        key: String? = "key-1",
        title: String? = null,
        text: String? = null,
        bigText: String? = null,
        textLines: List<String> = emptyList(),
        subText: String? = null,
        tickerText: String? = null,
    ) = RawNotificationData(
        packageName = packageName,
        notificationId = notificationId,
        postTime = postTime,
        key = key,
        title = title,
        text = text,
        bigText = bigText,
        textLines = textLines,
        subText = subText,
        tickerText = tickerText,
    )

    @Test
    fun `action buttons retain their capture order and semantic types`() {
        val buttons = listOf(NotificationButton("Archive", ButtonSemanticType.ARCHIVE), NotificationButton("Open", null))
        val raw = rawData().copy(actionButtons = buttons)

        val notification = normalizer.normalize(raw, appName = "App", zone = utc)

        notification.actionButtons shouldBe buttons
    }

    @Test
    fun `title is passed through unchanged`() {
        // Given: raw data with a title
        val raw = rawData(title = "ICA Kvantum")

        // When: normalizing
        val result = normalizer.normalize(raw, appName = "ICA", zone = utc)

        // Then: the title is preserved
        result.title shouldBe "ICA Kvantum"
    }

    @Test
    fun `content prefers big text over regular text, text lines, and sub text`() {
        // Given: raw data with every content source populated
        val raw = rawData(
            bigText = "big text",
            text = "regular text",
            textLines = listOf("line 1", "line 2"),
            subText = "sub text",
        )

        // When: normalizing
        val result = normalizer.normalize(raw, appName = "App", zone = utc)

        // Then: big text wins
        result.content shouldBe "big text"
    }

    @Test
    fun `content falls back to regular text when big text is absent`() {
        // Given: raw data with text, text lines, and sub text, but no big text
        val raw = rawData(text = "regular text", textLines = listOf("line 1"), subText = "sub text")

        // When: normalizing
        val result = normalizer.normalize(raw, appName = "App", zone = utc)

        // Then: regular text is used
        result.content shouldBe "regular text"
    }

    @Test
    fun `content falls back to joined text lines when big text and text are absent`() {
        // Given: raw data with only text lines and sub text
        val raw = rawData(textLines = listOf("line 1", "line 2"), subText = "sub text")

        // When: normalizing
        val result = normalizer.normalize(raw, appName = "App", zone = utc)

        // Then: text lines are joined with newlines
        result.content shouldBe "line 1\nline 2"
    }

    @Test
    fun `content falls back to sub text when no other source is present`() {
        // Given: raw data with only sub text
        val raw = rawData(subText = "sub text")

        // When: normalizing
        val result = normalizer.normalize(raw, appName = "App", zone = utc)

        // Then: sub text is used
        result.content shouldBe "sub text"
    }

    @Test
    fun `content is null when no source has any text`() {
        // Given: raw data with no title, text, big text, text lines, or sub text
        val raw = rawData()

        // When: normalizing
        val result = normalizer.normalize(raw, appName = "App", zone = utc)

        // Then: content is null - there is no bundle-dump fallback
        result.content shouldBe null
    }

    @Test
    fun `blank content sources are treated as absent`() {
        // Given: raw data where the higher-priority sources are blank, not null
        val raw = rawData(bigText = "   ", text = "", subText = "sub text")

        // When: normalizing
        val result = normalizer.normalize(raw, appName = "App", zone = utc)

        // Then: blank sources are skipped in favor of the next non-blank one
        result.content shouldBe "sub text"
    }

    @Test
    fun `raw content joins title, content, and ticker with newlines`() {
        // Given: raw data with title, content, and a distinct ticker text
        val raw = rawData(title = "Title", text = "Content", tickerText = "Ticker")

        // When: normalizing
        val result = normalizer.normalize(raw, appName = "App", zone = utc)

        // Then: all three are joined in order, each labeled
        result.rawContent shouldBe "Title: Title\nContent: Content\nTicker: Ticker"
    }

    @Test
    fun `raw content omits missing parts`() {
        // Given: raw data with only content, no title or ticker
        val raw = rawData(text = "Content only")

        // When: normalizing
        val result = normalizer.normalize(raw, appName = "App", zone = utc)

        // Then: only the content line is present
        result.rawContent shouldBe "Content: Content only"
    }

    @Test
    fun `ticker text is not duplicated when it exactly matches an existing part`() {
        // Given: ticker text that happens to exactly match the formatted title part
        val raw = rawData(title = "Title", tickerText = "Title: Title")

        // When: normalizing
        val result = normalizer.normalize(raw, appName = "App", zone = utc)

        // Then: the ticker is not appended a second time
        result.rawContent shouldBe "Title: Title"
    }

    @Test
    fun `notification id is package name, notification id, and post time joined by underscores`() {
        // Given: raw data with specific identity fields
        val raw = rawData(packageName = "com.example.app", notificationId = 42, postTime = 123456L)

        // When: normalizing
        val result = normalizer.normalize(raw, appName = "App", zone = utc)

        // Then: the id format is stable - dedup and DB identity depend on this exact shape
        result.id shouldBe "com.example.app_42_123456"
    }

    @Test
    fun `resolved app name and package name are carried through`() {
        // Given: raw data for a specific package
        val raw = rawData(packageName = "com.example.app")

        // When: normalizing with a resolved app name
        val result = normalizer.normalize(raw, appName = "Example App", zone = utc)

        // Then: both fields are set from their respective inputs
        result.packageName shouldBe "com.example.app"
        result.appName shouldBe "Example App"
    }

    @Test
    fun `sbn key and post time are carried through`() {
        // Given: raw data with a specific key and post time
        val raw = rawData(key = "sbn-key", postTime = 999L)

        // When: normalizing
        val result = normalizer.normalize(raw, appName = "App", zone = utc)

        // Then: both are preserved on the domain model
        result.sbnKey shouldBe "sbn-key"
        result.timestamp shouldBe 999L
    }

    @Test
    fun `utc offset is the zone offset at the post time`() {
        // Given: a notification posted in Stockholm in July (CEST, +02:00)
        val postTime = java.time.Instant.parse("2026-07-06T10:00:00Z").toEpochMilli()

        // When: normalizing with the Stockholm zone
        val result = normalizer.normalize(rawData(postTime = postTime), appName = "App", zone = ZoneId.of("Europe/Stockholm"))

        // Then: the stored offset is +120 minutes
        result.utcOffsetMinutes shouldBe 120
    }

    @Test
    fun `utc offset follows daylight saving at the post time not the current date`() {
        // Given: the same zone in winter (CET, +01:00) and a half-hour zone
        val winter = java.time.Instant.parse("2026-01-06T10:00:00Z").toEpochMilli()

        // When / Then
        normalizer.normalize(rawData(postTime = winter), "App", ZoneId.of("Europe/Stockholm")).utcOffsetMinutes shouldBe 60
        normalizer.normalize(rawData(postTime = winter), "App", ZoneId.of("Asia/Kolkata")).utcOffsetMinutes shouldBe 330
        normalizer.normalize(rawData(postTime = winter), "App", ZoneId.of("America/St_Johns")).utcOffsetMinutes shouldBe -210
    }

    @Test
    fun `the conversation id is carried on the notification`() {
        val raw = rawData().copy(conversationId = ConversationId("chat"))

        normalizer.normalize(raw, "App", utc).conversationId shouldBe ConversationId("chat")
    }

    @Test
    fun `the declared category is kept as is`() {
        normalizer.normalize(rawData().copy(category = "msg"), appName = "App", zone = utc).category shouldBe "msg"
    }

    @Test
    fun `a notification without a category is stored as none declared, not as unknown`() {
        normalizer.normalize(rawData(), appName = "App", zone = utc).category shouldBe ""
    }
}
