package dev.gaferneira.notificapp.domain.model

/** The label to show for a selected alarm sound. */
sealed interface AlarmSoundLabel {
    /** The resolved sound title. */
    data class Named(val title: String) : AlarmSoundLabel

    /** No title could be resolved, so show the default-sound label. */
    data object Default : AlarmSoundLabel

    /** A custom sound that can no longer be opened. */
    data object Unavailable : AlarmSoundLabel
}
