package com.intramap.localization.ambiguity

import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln

/** A mapped landmark the user could scan. */
data class LandmarkCandidate(val id: String, val name: String, val x: Double, val y: Double)

data class ObservationPlan(
    val landmark: LandmarkCandidate,
    /** Expected reduction in uncertainty about which hypothesis is true, in bits. At most log2(hypotheses). */
    val informationGainBits: Double,
    val distanceFromEstimateM: Double
)

/**
 * Picks the landmark whose scan is expected to tell the competing hypotheses apart.
 *
 * Model: if the user is really at hypothesis h, scanning landmark L succeeds with probability
 * exp(-d(h, L)^2 / (2 r^2)), where d is the distance from the group's centre to L and r is
 * [visibleRangeM]. A landmark that is easy to scan from one group but not from another splits them.
 * The score is the expected information gain about the hypothesis from the scan result (seen or not
 * seen), divided by (1 + distance from the current estimate / [walkScaleM]) so that closer landmarks win
 * ties. The visibility model is an assumption, not calibrated on real scans.
 */
object ObservationPlanner {
    fun plan(
        hypotheses: List<Hypothesis>,
        candidates: List<LandmarkCandidate>,
        estimateX: Double,
        estimateY: Double,
        visibleRangeM: Double = 3.0,
        walkScaleM: Double = 10.0,
        minGainBits: Double = 0.1
    ): ObservationPlan? {
        require(visibleRangeM > 0.0 && walkScaleM > 0.0)
        if (hypotheses.size < 2 || candidates.isEmpty()) return null
        val total = hypotheses.sumOf { it.mass }
        if (total <= 0.0) return null
        val prior = hypotheses.map { it.mass / total }
        val priorEntropy = entropy(prior)

        var best: ObservationPlan? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (c in candidates) {
            val seen = hypotheses.map {
                val d = hypot(it.centroidX - c.x, it.centroidY - c.y)
                exp(-(d * d) / (2.0 * visibleRangeM * visibleRangeM))
            }
            val pSeen = prior.indices.sumOf { prior[it] * seen[it] }
            val pMiss = 1.0 - pSeen
            val afterSeen = if (pSeen > 1e-12) entropy(prior.indices.map { prior[it] * seen[it] / pSeen }) else 0.0
            val afterMiss = if (pMiss > 1e-12) entropy(prior.indices.map { prior[it] * (1.0 - seen[it]) / pMiss }) else 0.0
            val gain = priorEntropy - (pSeen * afterSeen + pMiss * afterMiss)
            if (gain < minGainBits) continue
            val distance = hypot(estimateX - c.x, estimateY - c.y)
            val score = gain / (1.0 + distance / walkScaleM)
            if (score > bestScore) {
                bestScore = score
                best = ObservationPlan(c, gain, distance)
            }
        }
        return best
    }

    internal fun entropy(p: List<Double>): Double =
        -p.filter { it > 1e-12 }.sumOf { it * ln(it) / ln(2.0) }
}
