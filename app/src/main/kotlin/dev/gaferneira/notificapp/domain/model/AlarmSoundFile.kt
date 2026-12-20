package dev.gaferneira.notificapp.domain.model

private const val MAX_SOUND_NAME_LENGTH = 80
private val unsafeSoundNameCharacters = Regex("""[^\p{L}\p{Nd} ._()\-]""")

fun alarmSoundNeedsLocalCopy(uri: String): Boolean = !uri.startsWith("settings:", ignoreCase = true) &&
    !uri.startsWith("content://media/internal/") &&
    !uri.startsWith("file:", ignoreCase = true)

fun sanitizeAlarmSoundFileName(displayName: String?): String {
    val name = displayName.orEmpty()
        .replace(unsafeSoundNameCharacters, "_")
        .trim()
        .trimStart { it == '.' || it == ' ' }
        .ifEmpty { "alarm_sound" }
    if (name.length <= MAX_SOUND_NAME_LENGTH) return name

    val extensionStart = name.lastIndexOf('.')
    val extensionLength = name.length - extensionStart
    val stem = if (extensionStart > 0 && extensionLength in 2 until MAX_SOUND_NAME_LENGTH) {
        name.takeWholeCharacters(MAX_SOUND_NAME_LENGTH - extensionLength)
    } else {
        ""
    }
    return if (stem.isEmpty()) name.takeWholeCharacters(MAX_SOUND_NAME_LENGTH) else stem + name.substring(extensionStart)
}

fun alarmSoundStoredFileName(id: String, displayName: String?): String = "$id-${sanitizeAlarmSoundFileName(displayName)}"

fun alarmSoundDisplayName(storedFileName: String): String = storedFileName.substringAfter('-')

private fun String.takeWholeCharacters(length: Int): String {
    val prefix = take(length)
    return if (prefix.last().isHighSurrogate()) prefix.dropLast(1) else prefix
}
