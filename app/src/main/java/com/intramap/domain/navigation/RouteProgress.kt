package com.intramap.domain.navigation

import kotlin.math.hypot

data class ProgressPoint(val floorId: String, val x: Double, val y: Double)

/** Remaining distance, progress and arrival estimate along a planned route. */
object RouteProgress {
    /** Typical indoor walking speed used only for the arrival estimate. */
    const val WALKING_SPEED_MPS = 1.2

    /**
     * Mapped walking distance from the current position to the end of the route.
     * Floor transitions add no distance. Returns null when the route is empty or finished.
     */
    fun remainingMeters(
        route: List<ProgressPoint>,
        nextIndex: Int,
        x: Double,
        y: Double,
        floorId: String
    ): Double? {
        if (nextIndex !in route.indices) return null
        var total = 0.0
        var previous = ProgressPoint(floorId, x, y)
        for (i in nextIndex until route.size) {
            val point = route[i]
            if (point.floorId == previous.floorId) {
                total += hypot(point.x - previous.x, point.y - previous.y)
            }
            previous = point
        }
        return total
    }

    /** [totalM] accepts any number type because route distances are stored as Float. */
    fun fractionDone(remainingM: Double, totalM: Number): Float {
        val total = totalM.toDouble()
        return if (total <= 0.0) 0f else (1.0 - remainingM / total).coerceIn(0.0, 1.0).toFloat()
    }

    fun etaMinutes(remainingM: Double): Int =
        kotlin.math.ceil(remainingM / WALKING_SPEED_MPS / 60.0).toInt().coerceAtLeast(1)
}
