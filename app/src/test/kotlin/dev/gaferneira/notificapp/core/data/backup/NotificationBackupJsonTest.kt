package dev.gaferneira.notificapp.core.data.backup

import dev.gaferneira.notificapp.core.data.local.entity.NotificationEntity
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class NotificationBackupJsonTest {

    private val jsonWithoutOffset = """
        {"id":"n1","packageName":"com.bank","appName":"Bank","title":"t","content":"c","rawContent":"raw","timestamp":100}
    """.trimIndent()

    @Test
    fun `a backup row without utcOffsetMinutes restores with the default offset`() {
        val entity = BackupArchive.json.decodeFromString<NotificationEntity>(jsonWithoutOffset)

        entity.utcOffsetMinutes shouldBe 0
    }

    @Test
    fun `utcOffsetMinutes survives a backup round trip`() {
        val entity = BackupArchive.json.decodeFromString<NotificationEntity>(jsonWithoutOffset).copy(utcOffsetMinutes = -210)

        val encoded = BackupArchive.json.encodeToString(NotificationEntity.serializer(), entity)

        BackupArchive.json.decodeFromString<NotificationEntity>(encoded).utcOffsetMinutes shouldBe -210
    }

    @Test
    fun `a backup row without a category restores as unknown`() {
        BackupArchive.json.decodeFromString<NotificationEntity>(jsonWithoutOffset).category shouldBe null
    }

    @Test
    fun `category survives a backup round trip, none declared included`() {
        listOf("msg", "", null).forEach { category ->
            val entity = BackupArchive.json.decodeFromString<NotificationEntity>(jsonWithoutOffset).copy(category = category)

            val encoded = BackupArchive.json.encodeToString(NotificationEntity.serializer(), entity)

            BackupArchive.json.decodeFromString<NotificationEntity>(encoded).category shouldBe category
        }
    }
}
