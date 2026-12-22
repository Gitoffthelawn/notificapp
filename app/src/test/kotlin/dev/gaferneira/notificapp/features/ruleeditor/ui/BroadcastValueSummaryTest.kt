package dev.gaferneira.notificapp.features.ruleeditor.ui

import android.content.res.Configuration
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BroadcastValueSummaryTest {
    @Test
    fun englishSummaryUsesReadableLabelsAndPreservesLiteralText() {
        summary(Locale.ENGLISH) shouldBe
            "Info: Notification title | Notification text | App name | App package | Time | Full text | Total | {{field.missing}} | {{unknown}}."
    }

    @Test
    fun spanishSummaryUsesLocalizedLabels() {
        summary(Locale.forLanguageTag("es")) shouldBe
            "Info: Título de la notificación | Texto de la notificación | Nombre de la app | Paquete de la app | Hora | Texto completo | Total | {{field.missing}} | {{unknown}}."
    }

    private fun summary(locale: Locale): String {
        val context = RuntimeEnvironment.getApplication()
        val configuration = Configuration(context.resources.configuration).apply { setLocale(locale) }
        val localized = context.createConfigurationContext(configuration)
        return broadcastValueSummary(
            "Info: {{title}} | {{content}} | {{app_name}} | {{package_name}} | {{timestamp}} | {{raw_content}} | {{field.total}} | {{field.missing}} | {{unknown}}.",
            mapOf("total" to "Total"),
            localized::getString,
        )
    }
}
