package dev.gaferneira.notificapp.core.di

import dev.gaferneira.notificapp.domain.model.ActionType
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

/**
 * Per ADR 010 a missing executor binding degrades to SKIPPED at runtime, which would silently
 * disable a whole action type. This guards that every action type with execution support is bound exactly once.
 */
class ActionModuleTest {

    @Test
    fun `every executable ActionType is bound to exactly one executor`() {
        val boundTypes = ActionModule::class.java.declaredMethods
            .mapNotNull { it.getAnnotation(ActionTypeKey::class.java)?.value }

        boundTypes shouldContainExactlyInAnyOrder ActionType.entries
        boundTypes.size shouldBe boundTypes.toSet().size
    }
}
