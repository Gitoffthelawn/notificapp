package dev.gaferneira.notificapp.features.webhook.contract

import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.WebhookTestResult
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Contract for the Webhook Editor screen: create or edit a webhook, and send a test payload.
 */
object WebhookEditorContract {

    /** Auth mechanism choice surfaced in the UI, mirroring [dev.gaferneira.notificapp.domain.model.WebhookAuth]. */
    enum class AuthTypeUi { NONE, API_KEY_HEADER, BEARER_TOKEN }

    /** HTTP method choice surfaced in the UI, mirroring [dev.gaferneira.notificapp.domain.model.HttpMethod]. */
    enum class HttpMethodUi { GET, POST, PUT, PATCH, DELETE }

    data class PendingSave(val webhook: Webhook, val reviewIds: Set<String>)

    data class UiState(
        /** Loaded webhook id in edit mode, null when creating a new webhook. MUST be preserved
         * on save. */
        val id: String? = null,
        val name: String = "",
        val url: String = "",
        /** Ordered header key/value rows, kept pre-collapse so duplicate-key detection can run
         * against them before they become a `Map`. */
        val headerRows: ImmutableList<Pair<String, String>> = persistentListOf(),
        val authType: AuthTypeUi = AuthTypeUi.NONE,
        val authHeaderName: String = "X-API-Key",
        val authValue: String = "",
        val method: HttpMethodUi = HttpMethodUi.POST,
        /** Ordered query parameter key/value rows, kept pre-collapse so duplicate-key detection can run
         * against them before they become a `Map`. */
        val queryParamRows: ImmutableList<Pair<String, String>> = persistentListOf(),
        val isLoading: Boolean = false,
        val isSending: Boolean = false,
        val isSaving: Boolean = false,
        val pendingCredentialSave: PendingSave? = null,
        val pendingLocalNetworkSave: PendingSave? = null,
        val errors: ImmutableList<UiText> = persistentListOf(),
    )

    /** Network call that was interrupted to ask for the local-network permission. */
    enum class PendingNetworkAction { TEST, SAVE }

    sealed class UiEvent {
        /** Triggers loading an existing webhook by id; a null id is a no-op (create mode). */
        data class LoadWebhook(val webhookId: String?) : UiEvent()
        data class OnNameChanged(val name: String) : UiEvent()
        data class OnUrlChanged(val url: String) : UiEvent()
        data class OnMethodChanged(val method: HttpMethodUi) : UiEvent()
        data class OnAuthTypeChanged(val authType: AuthTypeUi) : UiEvent()
        data class OnAuthHeaderNameChanged(val headerName: String) : UiEvent()
        data class OnAuthValueChanged(val value: String) : UiEvent()
        data object OnAddHeaderRow : UiEvent()
        data class OnHeaderRowKeyChanged(val index: Int, val key: String) : UiEvent()
        data class OnHeaderRowValueChanged(val index: Int, val value: String) : UiEvent()
        data class OnRemoveHeaderRow(val index: Int) : UiEvent()
        data object OnAddQueryParamRow : UiEvent()
        data class OnQueryParamRowKeyChanged(val index: Int, val key: String) : UiEvent()
        data class OnQueryParamRowValueChanged(val index: Int, val value: String) : UiEvent()
        data class OnRemoveQueryParamRow(val index: Int) : UiEvent()
        data object OnSave : UiEvent()
        data object OnSendTestClicked : UiEvent()
        data object OnBackClicked : UiEvent()
        data object OnDismissError : UiEvent()

        data class OnDeviceCredentialResult(val granted: Boolean) : UiEvent()

        /** Result of the local-network permission prompt launched for [UiEffect.RequestLocalNetworkPermission]. */
        data class OnLocalNetworkPermissionResult(val granted: Boolean) : UiEvent()
    }

    sealed class UiEffect {
        data class ShowTestResult(val result: WebhookTestResult) : UiEffect()
        data class ShowError(val message: UiText) : UiEffect()
        data object NavigateBack : UiEffect()
        data object RequestDeviceCredential : UiEffect()

        /** Ask the user for the Android 17 local-network permission; [pending] is the action to resume. */
        data class RequestLocalNetworkPermission(val pending: PendingNetworkAction) : UiEffect()
    }
}
