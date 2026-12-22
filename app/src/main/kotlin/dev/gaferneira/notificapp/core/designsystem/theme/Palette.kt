package dev.gaferneira.notificapp.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/**
 * Raw swatches derived from the launcher icon (ADR 017): the indigo gradient background
 * (`#6157F5` → `#312A9E`), the white bell and the coral notification dot (`#FF7A59`).
 *
 * This is the only file that may hold hex color literals. Screens and components never read
 * these directly; they go through the semantic roles in [NotificappColors].
 */
internal object Palette {
    // Brand: indigo (icon background) and coral (icon dot).
    val Indigo500 = Color(0xFF6157F5)
    val Indigo800 = Color(0xFF312A9E)
    val Indigo900 = Color(0xFF16123F)
    val Indigo300 = Color(0xFF8F88FF)
    val Indigo100 = Color(0xFFE4E1FF)
    val Indigo700 = Color(0xFF3F37C9)
    val Coral500 = Color(0xFFFF7A59)
    val Coral100 = Color(0xFFFFE3DA)
    val Coral900 = Color(0xFF5C1A08)

    // Indigo-tinted neutrals, light.
    val NeutralLightCanvas = Color(0xFFF4F3FB)
    val NeutralLightCard = Color(0xFFFFFFFF)
    val NeutralLightTile = Color(0xFFF0EFF8)
    val NeutralLightTileHigh = Color(0xFFE9E8F3)
    val NeutralLightTileHighest = Color(0xFFE3E2EE)
    val NeutralLightHairline = Color(0xFFE4E2F0)
    val NeutralLightOutline = Color(0xFFB9B7CC)
    val NeutralLightTextPrimary = Color(0xFF16152B)
    val NeutralLightTextSecondary = Color(0xFF55546E)
    val NeutralLightTextMuted = Color(0xFF6C6B84)

    // Indigo-tinted neutrals, dark.
    val NeutralDarkCanvas = Color(0xFF0E0D1A)
    val NeutralDarkCardLow = Color(0xFF151426)
    val NeutralDarkCard = Color(0xFF1A1930)
    val NeutralDarkTile = Color(0xFF242340)
    val NeutralDarkTileHigh = Color(0xFF2B2A4A)
    val NeutralDarkTileHighest = Color(0xFF333254)
    val NeutralDarkHairline = Color(0xFF2E2D4A)
    val NeutralDarkOutline = Color(0xFF5A5978)
    val NeutralDarkTextPrimary = Color(0xFFEEEDF7)
    val NeutralDarkTextSecondary = Color(0xFFB4B3C9)
    val NeutralDarkTextMuted = Color(0xFF918FAA)

    // Secondary: a desaturated indigo slate, for low-emphasis brand accents (chips, toggles).
    val Slate600 = Color(0xFF4E4C7A)
    val Slate200 = Color(0xFFC4C2E8)
    val Slate100 = Color(0xFFE3E2F5)
    val Slate800 = Color(0xFF2A2950)
    val Slate950 = Color(0xFF14132E)

    // Status: error is a deeper red than coral so "act here" and "broken" never look alike.
    val Red600 = Color(0xFFC92C2C)
    val Red100 = Color(0xFFFFDAD6)
    val Red900 = Color(0xFF410002)
    val Red300 = Color(0xFFFF8A80)
    val Red800 = Color(0xFF8C1D1D)
    val Green600 = Color(0xFF18774D)
    val Green100 = Color(0xFFD5F2E3)
    val Green300 = Color(0xFF6FD3A2)
    val Green900 = Color(0xFF0B3A25)
    val Amber700 = Color(0xFFA15C00)
    val Amber100 = Color(0xFFFFE6C2)
    val Amber300 = Color(0xFFF5B85A)
    val Amber900 = Color(0xFF3D2300)
    val Amber800 = Color(0xFF6B4300)

    val White = Color(0xFFFFFFFF)
    val Black = Color(0xFF000000)
}
