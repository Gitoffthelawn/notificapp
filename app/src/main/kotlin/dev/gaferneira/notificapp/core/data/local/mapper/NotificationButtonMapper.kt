package dev.gaferneira.notificapp.core.data.local.mapper

import dev.gaferneira.notificapp.core.data.local.converter.storageJson
import dev.gaferneira.notificapp.domain.model.ButtonSemanticType
import dev.gaferneira.notificapp.domain.model.NotificationButton
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

internal object NotificationButtonMapper {

    fun encode(buttons: List<NotificationButton>): String = storageJson.encodeToString(buttons.map { NotificationButtonDto(it.label, it.semanticType?.key) })

    fun decode(payload: String): List<NotificationButton> = runCatching {
        storageJson.decodeFromString<List<NotificationButtonDto>>(payload)
            .map { NotificationButton(it.label, ButtonSemanticType.fromKey(it.type)) }
    }.getOrDefault(emptyList())

    @Serializable
    private data class NotificationButtonDto(
        @SerialName("label") val label: String,
        @SerialName("type") val type: String? = null,
    )
}
