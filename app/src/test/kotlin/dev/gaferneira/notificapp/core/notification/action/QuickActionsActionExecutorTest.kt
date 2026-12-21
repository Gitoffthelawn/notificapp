package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionBodyTap
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionButton
import dev.gaferneira.notificapp.core.notification.action.quickactions.OriginalContentIntent
import dev.gaferneira.notificapp.core.notification.action.quickactions.PostResult
import dev.gaferneira.notificapp.core.notification.action.quickactions.QuickActionTarget
import dev.gaferneira.notificapp.core.notification.action.quickactions.QuickActionTargetBuilder
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ExtractedField
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_QUERY_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_TEXT_KEY
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.QuickActionKind
import dev.gaferneira.notificapp.domain.model.QuickActionsBodyTap
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.testutil.createTestNotification
import dev.gaferneira.notificapp.testutil.fakes.FakeCompanionNotifier
import dev.gaferneira.notificapp.testutil.fakes.FakeQuickActionHandlerResolver
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class QuickActionsActionExecutorTest {
    private val notifier = FakeCompanionNotifier()
    private val resolver = FakeQuickActionHandlerResolver()
    private val holder = SystemNotificationControllerHolder()
    private val executor = QuickActionsActionExecutor(QuickActionTargetBuilder(mockk()), resolver, notifier, holder)
    private val notification =
        createTestNotification(
            sbnKey = "sbn-key",
            id = "stored-id",
            appName = "Parcel App",
            title = "Delivery",
            content = "Original body",
        )
    private val fields = ExtractedFields(listOf(ExtractedField("code", "Pickup code", "482913")))
    private val copyButton = QuickActionButton(QuickActionKind.COPY, "Copy code", mapOf(QUICK_ACTION_TEXT_KEY to "{{field.code}}"))
    private val mapsButton = QuickActionButton(QuickActionKind.MAPS, " ", mapOf(QUICK_ACTION_QUERY_KEY to "{{app_name}}"))
    private val detailsButton = QuickActionButton(QuickActionKind.DETAILS)
    private val mapsTarget = QuickActionTarget.View("geo:0,0?q=Parcel%20App")
    private val details = CompanionButton(null, QuickActionKind.DETAILS, QuickActionTarget.OpenDetails)

    @Test
    fun `all resolved buttons preserve configured order and labels`() = runTest {
        val action = RuleAction.createQuickActions("quick-actions", listOf(mapsButton, detailsButton, copyButton))

        executor.execute(notification, action, fields) shouldBe ActionOutcome.SUCCESS

        val posted = notifier.postAttempts.single()
        posted.originalKey shouldBe "sbn-key"
        posted.notificationId shouldBe "stored-id"
        posted.title shouldBe "Parcel App · Delivery"
        posted.buttons shouldBe
            listOf(
                CompanionButton(null, QuickActionKind.MAPS, mapsTarget),
                details,
                CompanionButton("Copy code", QuickActionKind.COPY, QuickActionTarget.CopyText("482913")),
            )
    }

    @Test
    fun `button with blank resolved value is dropped`() = runTest {
        val action = RuleAction.createQuickActions("quick-actions", listOf(copyButton, detailsButton))

        executor.execute(notification, action, ExtractedFields.EMPTY) shouldBe ActionOutcome.SUCCESS
        notifier.postAttempts.single().buttons shouldBe listOf(details)
    }

    @Test
    fun `button without a handler is dropped`() = runTest {
        resolver.unhandledTargets += mapsTarget
        val action = RuleAction.createQuickActions("quick-actions", listOf(detailsButton, mapsButton))

        executor.execute(notification, action, fields) shouldBe ActionOutcome.SUCCESS
        notifier.postAttempts.single().buttons shouldBe listOf(details)
    }

    @Test
    fun `all dropped buttons skips posting`() = runTest {
        resolver.unhandledTargets += mapsTarget
        val action = RuleAction.createQuickActions("quick-actions", listOf(copyButton, mapsButton))

        executor.execute(notification, action, ExtractedFields.EMPTY) shouldBe ActionOutcome.SKIPPED
        notifier.postAttempts.isEmpty() shouldBe true
    }

    @Test
    fun `missing source key skips posting`() = runTest {
        val action = RuleAction.createQuickActions("quick-actions", listOf(detailsButton))

        executor.execute(notification.copy(sbnKey = null), action, fields) shouldBe ActionOutcome.SKIPPED
        notifier.postAttempts.isEmpty() shouldBe true
    }

    @Test
    fun `blocked post yields failed`() = runTest {
        notifier.result = PostResult.BLOCKED
        val action = RuleAction.createQuickActions("quick-actions", listOf(detailsButton))

        executor.execute(notification, action, fields) shouldBe ActionOutcome.FAILED
        notifier.postAttempts.size shouldBe 1
    }

    @Test
    fun `body text template resolves builtins and extracted fields`() = runTest {
        val action =
            RuleAction.createQuickActions(
                "quick-actions",
                listOf(copyButton),
                bodyTap = QuickActionsBodyTap.DETAILS,
                textTemplate = "{{title}}: {{field.code}}",
            )

        executor.execute(notification, action, fields)

        val posted = notifier.postAttempts.single()
        posted.text shouldBe "Delivery: 482913"
        posted.bodyTap shouldBe CompanionBodyTap.Details
    }

    @Test
    fun `missing template preserves body and blank title uses app name`() = runTest {
        val action = RuleAction.createQuickActions("quick-actions", listOf(detailsButton))

        executor.execute(notification.copy(title = " "), action, fields)

        val posted = notifier.postAttempts.single()
        posted.title shouldBe "Parcel App"
        posted.text shouldBe "Original body"
        posted.bodyTap shouldBe CompanionBodyTap.Original(contentIntent = null)
    }

    @Test
    fun `original body tap carries the live tap target`() = runTest {
        val contentIntent = object : OriginalContentIntent {}
        val controller = mockk<SystemNotificationController>()
        every { controller.originalContentIntent("sbn-key") } returns contentIntent
        holder.set(controller)
        val action = RuleAction.createQuickActions("quick-actions", listOf(detailsButton))

        executor.execute(notification, action, fields)

        notifier.postAttempts.single().bodyTap shouldBe CompanionBodyTap.Original(contentIntent)
    }
}
