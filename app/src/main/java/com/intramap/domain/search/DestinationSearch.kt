package com.intramap.domain.search

import java.text.Normalizer
import java.util.Locale

private val combiningMarks = Regex("\\p{M}+")
private val separators = Regex("[^\\p{L}\\p{N}]+")

/** Lower-cases, strips accents and turns punctuation into single spaces. */
internal fun normalizeSearchText(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(combiningMarks, "")
        .lowercase(Locale.ROOT)
        .replace(separators, " ")
        .trim()

/**
 * Every word typed must match the name, keywords or category (word order does not matter).
 * Better matches come first: whole word, word prefix, then substring, then keyword or category.
 */
fun rankedDestinationSearch(destinations: List<MapDestination>, query: String, limit: Int = 30): List<MapDestination> {
    require(limit in 1..1000)
    val q = normalizeSearchText(query)
    if (q.isEmpty()) return emptyList()
    val tokens = q.split(' ')
    return destinations
        .mapNotNull { d -> searchScore(d, q, tokens)?.let { d to it } }
        .sortedWith(
            compareBy<Pair<MapDestination, Int>>({ it.second }, { it.first.name.length }, { it.first.name.lowercase() }, { it.first.selectionId })
        )
        .map { it.first }
        .take(limit)
}

private fun searchScore(d: MapDestination, q: String, tokens: List<String>): Int? {
    val name = normalizeSearchText(d.name)
    val words = name.split(' ').filter { it.isNotEmpty() }
    val extra = (d.keywords + d.category).map { normalizeSearchText(it) }.filter { it.isNotEmpty() }
    var total = 0
    for (token in tokens) {
        total += when {
            words.any { it == token } -> 0
            words.any { it.startsWith(token) } -> 1
            name.contains(token) -> 2
            extra.any { e -> e.split(' ').any { it.startsWith(token) } } -> 3
            extra.any { it.contains(token) } -> 4
            else -> return null
        }
    }
    if (name == q) total -= 20 else if (name.startsWith("$q ")) total -= 10
    return total
}
