package dev.gaferneira.notificapp.domain.repository

import java.time.LocalDate

/** Device-local count of outbound actions accepted for delivery on a local calendar date. */
interface OutboundSendCounter {
    suspend fun count(date: LocalDate): Result<Int>
    suspend fun increment(date: LocalDate): Result<Unit>
}
