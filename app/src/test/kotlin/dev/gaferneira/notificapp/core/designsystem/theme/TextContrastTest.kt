package dev.gaferneira.notificapp.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.kotest.matchers.comparables.shouldBeGreaterThanOrEqualTo
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/** Text colors must reach the WCAG AA ratio (4.5:1) on the surfaces they are drawn on. */
class TextContrastTest {

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `text colors are readable on the canvas and on cards`(dark: Boolean) {
        val colors = if (dark) DarkNotificappColors else LightNotificappColors
        val error = if (dark) DarkColorScheme.error else LightColorScheme.error
        val canvas = if (dark) DarkColorScheme.background else LightColorScheme.background
        val texts = listOf(colors.textPrimary, colors.textSecondary, colors.textMuted, colors.success, colors.warning, error)

        texts.forEach { text ->
            listOf(canvas, colors.card).forEach { surface -> contrast(text, surface) shouldBeGreaterThanOrEqualTo MIN_RATIO }
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + OFFSET) / (dark + OFFSET)
    }

    private companion object {
        const val MIN_RATIO = 4.5f
        const val OFFSET = 0.05f
    }
}
