package dev.gaferneira.notificapp.core.notification.action.quickactions

import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionRemovalPolicy.REASON_APP_CANCEL
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionRemovalPolicy.REASON_APP_CANCEL_ALL
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionRemovalPolicy.REASON_CANCEL
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionRemovalPolicy.REASON_CANCEL_ALL
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionRemovalPolicy.REASON_CLICK
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionRemovalPolicy.REASON_GROUP_SUMMARY_CANCELED
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionRemovalPolicy.REASON_LISTENER_CANCEL
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionRemovalPolicy.REASON_LISTENER_CANCEL_ALL
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionRemovalPolicy.REASON_SNOOZED
import io.kotest.matchers.shouldBe
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class CompanionRemovalPolicyTest {
    @ParameterizedTest
    @ValueSource(ints = [REASON_CLICK, REASON_CANCEL, REASON_CANCEL_ALL, REASON_APP_CANCEL, REASON_APP_CANCEL_ALL, REASON_GROUP_SUMMARY_CANCELED])
    fun `user and source app removals cancel the companion`(reason: Int) {
        CompanionRemovalPolicy.shouldCancel(reason) shouldBe true
    }

    @ParameterizedTest
    @ValueSource(ints = [REASON_LISTENER_CANCEL, REASON_LISTENER_CANCEL_ALL, REASON_SNOOZED])
    fun `listener cancellations and snoozes keep the companion`(reason: Int) {
        CompanionRemovalPolicy.shouldCancel(reason) shouldBe false
    }

    @ParameterizedTest
    @ValueSource(ints = [-1, Int.MAX_VALUE])
    fun `unrecognized removals keep the companion`(reason: Int) {
        CompanionRemovalPolicy.shouldCancel(reason) shouldBe false
    }
}
