package dev.gaferneira.notificapp.e2e

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.io.File

class E2eMapTest {

    @Test
    fun `map names every E2E test class and only existing classes`() {
        val testDir = File("src/androidTest/kotlin/dev/gaferneira/notificapp/e2e")
        val classes = testDir.walkTopDown()
            .filter { it.isFile && it.name.endsWith("E2ETest.kt") }
            .flatMap { file -> CLASS_DECLARATION.findAll(file.readText()).map { it.groupValues[1] } }
            .toSet()
        val mapped = testDir.resolve("e2e-map.txt").readLines()
            .map { it.substringBefore('#').trim() }
            .filter { it.isNotEmpty() }
            .flatMap { it.split(WHITESPACE, limit = 2).last().split(',') }
            .filterNot { it == "@smoke" }
            .toSet()

        (classes - mapped) shouldBe emptySet()
        (mapped - classes) shouldBe emptySet()
    }

    private companion object {
        val CLASS_DECLARATION = Regex("""\bclass\s+(\w+E2ETest)\b""")
        val WHITESPACE = Regex("""\s+""")
    }
}
