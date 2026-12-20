package dev.gaferneira.notificapp.i18n

import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Guards the English and Spanish string resources against drift: same keys, same format
 * placeholders, complete ES plurals, and no unescaped apostrophes (aapt rejects those).
 */
class StringResourceParityTest {

    private val en: Map<String, Resource> = parseResources(resFile("values/strings.xml"))
    private val es: Map<String, Resource> = parseResources(resFile("values-es/strings.xml"))

    @Test
    fun `EN and ES define the same translatable keys`() {
        // Given the EN and ES resource files, when comparing their key sets
        val missingInEs = en.keys - es.keys
        val extraInEs = es.keys - en.keys

        // Then no key is missing from or extra in ES
        withClue(
            "Missing in ES: ${missingInEs.sorted()}\nExtra in ES (not in EN): ${extraInEs.sorted()}",
        ) {
            (missingInEs + extraInEs).shouldBeEmpty()
        }
    }

    @Test
    fun `EN and ES format placeholders match for every key`() {
        // Given keys present in both files, when comparing format specifiers per item
        val problems = en.flatMap { (name, enResource) ->
            es[name]?.let { esResource -> compareKind(name, enResource, esResource) }.orEmpty()
        }

        // Then every offending key is reported
        withClue(problems.joinToString("\n")) { problems.shouldBeEmpty() }
    }

    @Test
    fun `ES plurals define at least one and other`() {
        // Given the ES plurals, when checking the required quantities
        val problems = es
            .filterValues { it is Resource.Plural }
            .flatMap { (name, resource) ->
                listOf("one", "other")
                    .filter { it !in (resource as Resource.Plural).items }
                    .map { "$name: ES plurals lack '$it'" }
            }

        // Then each ES plural has both quantities
        withClue(problems.joinToString("\n")) { problems.shouldBeEmpty() }
    }

    @ParameterizedTest
    @ValueSource(strings = ["%d", "%1\$d"])
    fun `ES singular can omit one count specifier`(count: String) {
        singularPlaceholderProblems("sample[one]", "$count rule for %2\$s", "Una regla para %2\$s").shouldBeEmpty()
    }

    @Test
    fun `ES singular cannot omit a string specifier`() {
        singularPlaceholderProblems("sample[one]", "%d rule for %s", "%d regla").shouldNotBeEmpty()
    }

    @Test
    fun `ES singular cannot omit two integer specifiers`() {
        singularPlaceholderProblems("sample[one]", "%d rule with %d actions", "Una regla con acciones").shouldNotBeEmpty()
    }

    @Test
    fun `ES singular cannot add a placeholder`() {
        singularPlaceholderProblems("sample[one]", "%d rule", "%d regla para %s").shouldNotBeEmpty()
    }

    @Test
    fun `no unescaped apostrophe in EN or ES text`() {
        // Given every translatable text item in both files, when scanning for a bare apostrophe
        val problems = listOf("EN" to en, "ES" to es).flatMap { (locale, resources) ->
            resources.flatMap { (name, resource) ->
                resource.texts().flatMap { (label, text) ->
                    val trimmed = text.trim()
                    val wrappedInQuotes = trimmed.length >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")
                    if (!wrappedInQuotes && UNESCAPED_APOSTROPHE.containsMatchIn(text)) {
                        listOf("$locale $name${label.orEmpty()}: unescaped apostrophe in \"$text\"")
                    } else {
                        emptyList()
                    }
                }
            }
        }

        // Then no text contains a bare apostrophe
        withClue(problems.joinToString("\n")) { problems.shouldBeEmpty() }
    }

    private sealed interface Resource {
        val kindName: String

        fun texts(): List<Pair<String?, String>>

        data class Text(val text: String) : Resource {
            override val kindName = "a string"

            override fun texts() = listOf(null to text)
        }

        data class Plural(val items: Map<String, String>) : Resource {
            override val kindName = "plurals"

            override fun texts() = items.map { (quantity, text) -> "[$quantity]" to text }
        }

        data class StringArray(val items: List<String>) : Resource {
            override val kindName = "a string-array"

            override fun texts() = items.mapIndexed { index, text -> "[$index]" to text }
        }
    }

    private companion object {
        val FORMAT_SPECIFIER = Regex("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[sdfxXc%]")
        val COUNT_SPECIFIER = Regex("""%(?:\d+\$)?d""")
        val UNESCAPED_APOSTROPHE = Regex("(?<!\\\\)'")

        fun resFile(relative: String): File {
            val candidates = listOf(File("src/main/res/$relative"), File("app/src/main/res/$relative"))
            return candidates.firstOrNull { it.exists() }
                ?: error("Resource $relative not found from ${File(".").absolutePath}")
        }

        fun parseResources(file: File): Map<String, Resource> {
            val root = DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(file)
                .documentElement
            val result = linkedMapOf<String, Resource>()
            root.childElements().forEach { element ->
                if (element.getAttribute("translatable") == "false") return@forEach
                val name = element.getAttribute("name")
                val resource = when (element.tagName) {
                    "string" -> Resource.Text(element.textContent)
                    "plurals" -> Resource.Plural(
                        element.childElements("item").associate { it.getAttribute("quantity") to it.textContent },
                    )
                    "string-array" -> Resource.StringArray(element.childElements("item").map { it.textContent })
                    else -> return@forEach
                }
                check(result.put(name, resource) == null) { "Duplicate resource name '$name' in ${file.path}" }
            }
            return result
        }

        fun Element.childElements(tag: String? = null): List<Element> = generateSequence(firstChild) { it.nextSibling }
            .filterIsInstance<Element>()
            .filter { tag == null || it.tagName == tag }
            .toList()

        fun specifiers(text: String): List<String> = FORMAT_SPECIFIER.findAll(text.replace("%%", ""))
            .map { it.value }
            .sorted()
            .toList()

        fun compareKind(name: String, enResource: Resource, esResource: Resource): List<String> = when (enResource) {
            is Resource.Text -> compareText(name, enResource, esResource)
            is Resource.Plural -> comparePlural(name, enResource, esResource)
            is Resource.StringArray -> compareArray(name, enResource, esResource)
        }

        fun compareText(name: String, en: Resource.Text, es: Resource): List<String> = if (es is Resource.Text) {
            placeholderProblems(name, en.text, es.text)
        } else {
            listOf("$name: EN is a string, ES is ${es.kindName}")
        }

        fun comparePlural(name: String, en: Resource.Plural, es: Resource): List<String> = when {
            es !is Resource.Plural -> listOf("$name: EN is plurals, ES is ${es.kindName}")
            "other" !in en.items -> listOf("$name: EN plurals lack an 'other' item")
            // Each ES item is checked against the same EN quantity (falling back to `other`). A `one`
            // item may omit a single count placeholder ("una regla" for "1 rule").
            else -> es.items.flatMap { (quantity, text) ->
                val enText = en.items[quantity] ?: en.items.getValue("other")
                if (quantity == "one") {
                    singularPlaceholderProblems("$name[$quantity]", enText, text)
                } else {
                    placeholderProblems("$name[$quantity]", enText, text)
                }
            }
        }

        fun singularPlaceholderProblems(label: String, enText: String, esText: String): List<String> {
            val missing = specifiers(enText).toMutableList()
            val extra = specifiers(esText).filterNot { missing.remove(it) }
            val allowedMissing = missing.isEmpty() || missing.singleOrNull()?.let(COUNT_SPECIFIER::matches) == true
            return if (extra.isEmpty() && allowedMissing) {
                emptyList()
            } else {
                listOf("$label: ES placeholders differ from EN: missing $missing, extra $extra")
            }
        }

        fun compareArray(name: String, en: Resource.StringArray, es: Resource): List<String> {
            if (es !is Resource.StringArray) return listOf("$name: EN is string-array, ES is ${es.kindName}")
            val sizeProblem = if (en.items.size != es.items.size) {
                listOf("$name: EN has ${en.items.size} items, ES has ${es.items.size}")
            } else {
                emptyList()
            }
            return sizeProblem + en.items.zip(es.items).flatMapIndexed { index, (enText, esText) ->
                placeholderProblems("$name[$index]", enText, esText)
            }
        }

        fun placeholderProblems(label: String, enText: String, esText: String): List<String> {
            val enSpecs = specifiers(enText)
            val esSpecs = specifiers(esText)
            return if (enSpecs == esSpecs) {
                emptyList()
            } else {
                listOf("$label: EN $enSpecs vs ES $esSpecs")
            }
        }
    }
}
