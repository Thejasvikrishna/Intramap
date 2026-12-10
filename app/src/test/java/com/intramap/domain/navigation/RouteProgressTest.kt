package com.intramap.domain.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RouteProgressTest {
    private val route = listOf(
        ProgressPoint("f1", 0.0, 0.0),
        ProgressPoint("f1", 10.0, 0.0),
        ProgressPoint("f1", 10.0, 5.0)
    )

    @Test
    fun sumsRemainingSegmentsFromCurrentPosition() {
        val left = RouteProgress.remainingMeters(route, 1, 4.0, 0.0, "f1")
        assertEquals(11.0, left!!, 1e-9)
    }

    @Test
    fun floorTransitionAddsNoDistance() {
        val twoFloors = route + ProgressPoint("f2", 10.0, 5.0) + ProgressPoint("f2", 10.0, 9.0)
        val left = RouteProgress.remainingMeters(twoFloors, 2, 10.0, 2.0, "f1")
        assertEquals(3.0 + 4.0, left!!, 1e-9)
    }

    @Test
    fun returnsNullWhenRouteIsFinished() {
        assertNull(RouteProgress.remainingMeters(route, 3, 10.0, 5.0, "f1"))
    }

    @Test
    fun fractionAndEtaAreBounded() {
        assertEquals(0.5f, RouteProgress.fractionDone(10.0, 20.0), 1e-6f)
        assertEquals(0f, RouteProgress.fractionDone(30.0, 20.0), 1e-6f)
        assertEquals(1, RouteProgress.etaMinutes(3.0))
        assertEquals(2, RouteProgress.etaMinutes(100.0))
    }
}
