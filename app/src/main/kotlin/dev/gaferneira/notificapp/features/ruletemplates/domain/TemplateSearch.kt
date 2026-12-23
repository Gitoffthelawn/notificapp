package dev.gaferneira.notificapp.features.ruletemplates.domain

private val whitespace = Regex("\\s+")

/** True when every whitespace-separated word of [query] appears, ignoring case, in one of [fields]. */
fun matchesQuery(query: String, fields: List<String>): Boolean = query
    .split(whitespace)
    .filter { it.isNotEmpty() }
    .all { word -> fields.any { it.contains(word, ignoreCase = true) } }
