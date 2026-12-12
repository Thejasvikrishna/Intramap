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
 * A name that is only a sub-phrase of another matched name ("Lab" inside "Computer Lab") is dropped.
 */
fun matchLandmarkText(
    building: Building,
    recognizedText: String,
    floorId: String
): List<LandmarkTextMatch> {
    val observed = normalizeSignText(recognizedText)

    if (observed.isBlank()) {
        return emptyList()
    }

    val observedWords = observed.split(' ')
    val paddedObservation = " $observed "

    val candidates = building.nodes
        .filter { node ->
            node.floorId == floorId &&
                    node.type != "JUNCTION"
        }
        .mapNotNull { node ->
            val expected = normalizeSignText(node.name)
            if (expected.length < 3) return@mapNotNull null
            val exact = paddedObservation.contains(" $expected ")
            if (exact || containsFuzzyPhrase(observedWords, expected.split(' '))) {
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

private fun containsFuzzyPhrase(observed: List<String>, expected: List<String>): Boolean {
    if (expected.isEmpty() || observed.size < expected.size) return false
    for (start in 0..observed.size - expected.size) {
        if (expected.indices.all { wordMatches(expected[it], observed[start + it]) }) return true
    }
    return false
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
