package com.intramap.sensors

import kotlin.math.atan2
import kotlin.math.hypot

/** Pure heading helpers. Map convention: 0 deg = map up (-y), 90 deg = +x. */
object HeadingMath {
    fun normalize(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    /** Signed difference a - b in the range (-180, 180]. */
    fun diff(a: Double, b: Double): Double {
        var d = (a - b) % 360.0
        if (d > 180.0) d -= 360.0
        if (d <= -180.0) d += 360.0
        return d
    }

    /** Bearing from one map point to another using the map convention. */
    fun bearing(fromX: Double, fromY: Double, toX: Double, toY: Double): Double =
        normalize(Math.toDegrees(atan2(toX - fromX, -(toY - fromY))))

    /**
     * Heading of the direction the user is pointing the phone, from a row-major 3x3
     * device-to-world rotation matrix (Android ENU). Works when the phone is held upright
     * (back camera forward) or flat (top edge forward) or tilted in between, because the
     * horizontal projections of the top edge and of the back-camera axis both point forward.
     * Returns null when the phone is nearly horizontal and face-down or otherwise ambiguous.
     */
    fun pointingHeading(r: FloatArray): Double? {
        if (r.size < 9) return null
        val east = (r[1] - r[2]).toDouble()
        val north = (r[4] - r[5]).toDouble()
        if (hypot(east, north) < 0.2) return null
        return normalize(Math.toDegrees(atan2(east, north)))
    }
}
