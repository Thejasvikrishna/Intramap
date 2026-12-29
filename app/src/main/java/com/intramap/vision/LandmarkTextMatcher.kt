package com.intramap.vision

import com.intramap.data.model.Building
import java.util.Locale

data class LandmarkTextMatch(
    val nodeId: String,
    val name: String,
    val floorId: String
)

fun normalizeSignText(text: String): String {
    return text
        .uppercase(Locale.ROOT)
        .replace(Regex("[^A-Z0-9]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")
}

private data class Candidate(val match: LandmarkTextMatch, val expected: String, val exact: Boolean)

/**
 * Finds mapped signs on one floor in recognized text.
 * Exact whole-word phrases win. Only if none exist, a phrase is accepted when every word matches in order,
 * allowing one OCR character error in words of five or more letters (never in words containing digits).
 * Short names are not matched inside a longer sign with a conflicting room number.
 */
fun matchLandmarkText(
    building: Building,
    recognizedText: String,
    floorId: String
): List<LandmarkTextMatch> {
    val observed = normalizeSignText(recognizedText)
    if (observed.isBlank()) return emptyList()

    val observedWords = observed.split(' ')
    val floorNodes = building.nodes.filter { it.floorId == floorId && it.type != "JUNCTION" }
    val conflictingSpans = floorNodes.flatMap { node ->
        val expected = normalizeSignText(node.name).split(' ')
        if (expected.size < 2 || expected.none { it.any(Char::isDigit) } || expected.all { it.any(Char::isDigit) }) {
            emptyList()
        } else {
            (0..observedWords.size - expected.size).mapNotNull { start ->
                val differsOnlyInNumber = expected.indices.any { i ->
                    expected[i].any(Char::isDigit) && observedWords[start + i] != expected[i]
                } && expected.indices.all { i ->
                    val word = observedWords[start + i]
                    if (expected[i].any(Char::isDigit)) word.any(Char::isDigit) else wordMatches(expected[i], word)
                }
                if (differsOnlyInNumber) start until start + expected.size else null
            }
        }
    }

    val candidates = floorNodes.mapNotNull { node ->
        val expected = normalizeSignText(node.name)
        if (expected.length < 3) return@mapNotNull null
        val words = expected.split(' ')
        val starts = (0..observedWords.size - words.size).filter { start ->
            words.any { it.any(Char::isDigit) } || conflictingSpans.none { span ->
                start in span && start + words.lastIndex in span
            }
        }
        val exact = starts.any { start -> words.indices.all { words[it] == observedWords[start + it] } }
        if (exact || starts.any { start -> words.indices.all { wordMatches(words[it], observedWords[start + it]) } }) {
            Candidate(LandmarkTextMatch(node.nodeId, node.name, node.floorId), expected, exact)
        } else {
            null
        }
    }

    val pool = candidates.filter { it.exact }.ifEmpty { candidates }
    return pool
        .filter { a ->
            pool.none { b ->
                b !== a && b.expected.length > a.expected.length && " ${b.expected} ".contains(" ${a.expected} ")
            }
        }
        .map { it.match }
}

/** Matches on the preferred floor first; if nothing matches there, searches every other floor. */
fun matchLandmarkTextAnyFloor(
    building: Building,
    recognizedText: String,
    preferredFloorId: String
): List<LandmarkTextMatch> {
    val preferred = matchLandmarkText(building, recognizedText, preferredFloorId)
    if (preferred.isNotEmpty()) return preferred
    return building.floors.map { it.floorId }
        .filter { it != preferredFloorId }
        .flatMap { matchLandmarkText(building, recognizedText, it) }
}

private fun wordMatches(expected: String, observed: String): Boolean {
    if (expected == observed) return true
    if (expected.length < 5 || expected.any { it.isDigit() } || observed.any { it.isDigit() }) return false
    return editDistance(expected, observed) <= 1
}

private fun editDistance(a: String, b: String): Int {
    if (kotlin.math.abs(a.length - b.length) > 1) return 2
    var previous = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val current = IntArray(b.length + 1)
        current[0] = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
        }
        previous = current
    }
    return previous[b.length]
}
