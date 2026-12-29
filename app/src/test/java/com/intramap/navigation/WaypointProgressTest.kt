package com.intramap.navigation

import com.intramap.data.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class WaypointProgressTest {
    private fun corridor(vararg points: Pair<Float, Float>): Building {
        val nodes = points.mapIndexed { i, p -> LocationNode("n$i", "f", "N$i", "ROOM", p.first, p.second) }
        val edges = nodes.zipWithNext().mapIndexed { i, (a, b) ->
            PathEdge("e$i", a.nodeId, b.nodeId, hypot(a.x - b.x, a.y - b.y))
        }
        return Building("b", "B", "", listOf(Floor("f", 0, "G", 40f, 40f)), nodes, edges)
    }

    private fun session(building: Building) = NavigationSession(building) { 0L }.apply {
        chooseStart("n0")
        confirmStart()
        setDestination(building.nodes.last().nodeId)
    }

    @Test
    fun `long steps past closely spaced waypoints keep progress moving`() {
        val s = session(corridor(2f to 5f, 4f to 5f, 6f to 5f, 8f to 5f, 20f to 5f))
        repeat(6) { s.walk(2.0, 90.0) }
        assertTrue("stuck at waypoint ${s.nextIndex}: ${s.status}", s.nextIndex >= 3)
    }

    @Test
    fun `walking to the destination announces arrival`() {
        val s = session(corridor(2f to 5f, 22f to 5f))
        repeat(29) { s.walk(0.7, 90.0) }
        assertTrue(s.status, s.arrived)
    }

    @Test
    fun `arrival is not announced while still far away`() {
        val s = session(corridor(2f to 5f, 22f to 5f))
        repeat(20) { s.walk(0.7, 90.0) }
        assertEquals(false, s.arrived)
    }
}
