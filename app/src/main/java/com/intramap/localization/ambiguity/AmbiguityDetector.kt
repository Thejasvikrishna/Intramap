package com.intramap.localization.ambiguity

import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sqrt

/** One particle position on the current floor. */
data class CloudPoint(val x: Double, val y: Double)

/** A group of particles that sit together, treated as one possible place the user could be. */
data class Hypothesis(
    val centroidX: Double,
    val centroidY: Double,
    /** Share of the whole cloud in this group, 0 to 1. */
    val mass: Double,
    /** Root-mean-square distance of the group's particles from its centre, in metres. */
    val spreadM: Double,
    val count: Int
)

data class AmbiguityReport(
    /** Groups large enough to matter, biggest first. Masses are shares of the whole cloud. */
    val hypotheses: List<Hypothesis>,
    /** Distance between the two biggest groups, or 0 when there is only one. */
    val separationM: Double,
    val ambiguous: Boolean
) {
    companion object {
        val NONE = AmbiguityReport(emptyList(), 0.0, false)
    }
}

/**
 * Finds whether the particle cloud has split into several separate groups.
 *
 * Particles closer than [linkM] are joined into one group. A group counts only if it holds at
 * least [minMass] of the cloud. The cloud is ambiguous when two or more groups count and the two
 * biggest centres are at least [minSeparationM] apart. This says the filter is torn between places;
 * it does not say which one is right, and it is not a calibrated probability.
 *
 * Points are treated as being on one floor. The caller should pass only the current floor's particles.
 */
object AmbiguityDetector {
    fun analyze(
        points: List<CloudPoint>,
        linkM: Double = 1.5,
        minMass: Double = 0.15,
        minSeparationM: Double = 4.0
    ): AmbiguityReport {
        require(linkM > 0.0 && minMass in 0.0..1.0 && minSeparationM >= 0.0)
        val usable = points.filter { it.x.isFinite() && it.y.isFinite() }
        if (usable.isEmpty()) return AmbiguityReport.NONE
        val n = usable.size

        val parent = IntArray(n) { it }
        fun find(i: Int): Int {
            var r = i
            while (parent[r] != r) r = parent[r]
            var c = i
            while (parent[c] != r) { val next = parent[c]; parent[c] = r; c = next }
            return r
        }
        fun union(a: Int, b: Int) {
            val ra = find(a); val rb = find(b)
            if (ra != rb) parent[ra] = rb
        }

        fun cellX(p: CloudPoint) = floor(p.x / linkM).toLong()
        fun cellY(p: CloudPoint) = floor(p.y / linkM).toLong()
        fun key(cx: Long, cy: Long) = (cx shl 32) xor (cy and 0xffffffffL)

        val grid = HashMap<Long, MutableList<Int>>()
        usable.forEachIndexed { i, p -> grid.getOrPut(key(cellX(p), cellY(p))) { mutableListOf() }.add(i) }
        usable.forEachIndexed { i, p ->
            val cx = cellX(p); val cy = cellY(p)
            for (dx in -1L..1L) for (dy in -1L..1L) {
                grid[key(cx + dx, cy + dy)]?.forEach { j ->
                    if (j > i && hypot(p.x - usable[j].x, p.y - usable[j].y) <= linkM) union(i, j)
                }
            }
        }

        val groups = HashMap<Int, MutableList<Int>>()
        for (i in 0 until n) groups.getOrPut(find(i)) { mutableListOf() }.add(i)

        val hypotheses = groups.values.mapNotNull { members ->
            val mass = members.size.toDouble() / n
            if (mass < minMass) return@mapNotNull null
            val cx = members.sumOf { usable[it].x } / members.size
            val cy = members.sumOf { usable[it].y } / members.size
            val meanSq = members.sumOf { val p = usable[it]; (p.x - cx) * (p.x - cx) + (p.y - cy) * (p.y - cy) } / members.size
            Hypothesis(cx, cy, mass, sqrt(meanSq), members.size)
        }.sortedByDescending { it.mass }

        if (hypotheses.size < 2) return AmbiguityReport(hypotheses, 0.0, false)
        val separation = hypot(hypotheses[0].centroidX - hypotheses[1].centroidX, hypotheses[0].centroidY - hypotheses[1].centroidY)
        return AmbiguityReport(hypotheses, separation, separation >= minSeparationM)
    }
}
