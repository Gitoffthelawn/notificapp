package dev.gaferneira.notificapp.testutil

import dev.gaferneira.notificapp.core.notification.action.CurrentTimeProvider
import dev.gaferneira.notificapp.core.notification.action.MuteRepeatTracker
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** A tracker on a clock the test moves. */
fun createTestMuteRepeatTracker(nowMillis: () -> Long = { 0L }): MuteRepeatTracker = MuteRepeatTracker(
    object : CurrentTimeProvider {
        override fun now(): LocalDateTime = LocalDateTime.ofEpochSecond(nowMillis() / 1000, 0, ZoneOffset.UTC)

        override fun nowEpochMillis(): Long = nowMillis()

        override fun zone(): ZoneId = ZoneId.of("UTC")
    },
)
