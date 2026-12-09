package com.intramap.sensors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeadingMathTest {
    @Test
    fun diffWrapsAroundNorth() {
        assertEquals(-20.0, HeadingMath.diff(350.0, 10.0), 1e-9)
        assertEquals(20.0, HeadingMath.diff(10.0, 350.0), 1e-9)
        assertEquals(180.0, HeadingMath.diff(180.0, 0.0), 1e-9)
    }

    @Test
    fun bearingUsesMapUpAsZero() {
        assertEquals(0.0, HeadingMath.bearing(0.0, 0.0, 0.0, -5.0), 1e-9)
        assertEquals(90.0, HeadingMath.bearing(0.0, 0.0, 5.0, 0.0), 1e-9)
        assertEquals(180.0, HeadingMath.bearing(0.0, 0.0, 0.0, 5.0), 1e-9)
        assertEquals(270.0, HeadingMath.bearing(0.0, 0.0, -5.0, 0.0), 1e-9)
    }

    @Test
    fun uprightPhoneUsesBackCameraDirection() {
        val north = floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f)
        val east = floatArrayOf(0f, 0f, -1f, -1f, 0f, 0f, 0f, 1f, 0f)
        assertEquals(0.0, HeadingMath.pointingHeading(north)!!, 1e-6)
        assertEquals(90.0, HeadingMath.pointingHeading(east)!!, 1e-6)
    }

    @Test
    fun flatPhoneUsesTopEdgeDirection() {
        val north = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        val east = floatArrayOf(0f, 1f, 0f, -1f, 0f, 0f, 0f, 0f, 1f)
        assertEquals(0.0, HeadingMath.pointingHeading(north)!!, 1e-6)
        assertEquals(90.0, HeadingMath.pointingHeading(east)!!, 1e-6)
    }

    @Test
    fun ambiguousOrientationReturnsNull() {
        val faceDownFlat = floatArrayOf(1f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, -1f)
        val degenerate = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        assertNull(HeadingMath.pointingHeading(degenerate))
        // Face-down flat still has a defined top-edge direction, so it must not crash.
        HeadingMath.pointingHeading(faceDownFlat)
    }
}
