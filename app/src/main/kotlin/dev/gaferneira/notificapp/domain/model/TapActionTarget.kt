package dev.gaferneira.notificapp.domain.model

sealed interface TapActionTarget {
    data class Label(val values: List<String>, val operator: MatchingOperator, val ignoreCase: Boolean) : TapActionTarget

    data class Type(val type: ButtonSemanticType, val fallback: Label?) : TapActionTarget

    /** A one-based button position. Only indices in [MIN]..[MAX] can match. */
    data class Position(val index: Int) : TapActionTarget {
        companion object {
            const val MIN = 1
            const val MAX = 3
        }
    }
}
