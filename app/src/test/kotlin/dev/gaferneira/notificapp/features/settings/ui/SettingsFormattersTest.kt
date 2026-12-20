package dev.gaferneira.notificapp.features.settings.ui

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.util.Locale

class SettingsFormattersTest {

    @Test
    fun `size uses a decimal comma in Spanish`() {
        4096L.toHumanReadableSize(Locale("es")) shouldBe "4,0 KB"
    }

    @Test
    fun `size uses a decimal dot in English`() {
        4096L.toHumanReadableSize(Locale.ENGLISH) shouldBe "4.0 KB"
    }

    @Test
    fun `bytes below one KB are shown without decimals in any locale`() {
        512L.toHumanReadableSize(Locale("es")) shouldBe "512 B"
        512L.toHumanReadableSize(Locale.ENGLISH) shouldBe "512 B"
    }

    @Test
    fun `non-positive sizes show zero bytes`() {
        0L.toHumanReadableSize(Locale("es")) shouldBe "0 B"
    }
}
