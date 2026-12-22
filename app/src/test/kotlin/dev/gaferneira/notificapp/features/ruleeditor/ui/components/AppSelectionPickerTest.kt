package dev.gaferneira.notificapp.features.ruleeditor.ui.components

import dev.gaferneira.notificapp.domain.model.AppInfo
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class AppSelectionPickerTest {

    private val bank = AppInfo("com.bank", "Bank")
    private val other = AppInfo("com.other", "com.other")

    @Test
    fun `selected apps that are not monitored stay in the picker once`() {
        listOf(bank).includingSelected(listOf(bank, other)) shouldBe listOf(bank, other)
    }
}
