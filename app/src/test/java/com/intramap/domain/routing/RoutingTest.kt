package com.intramap.domain.routing

import com.intramap.data.model.Building
import com.intramap.data.model.Floor
import com.intramap.data.model.LocationNode
import com.intramap.data.model.PathEdge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RoutingTest {
    private fun node(id: String, x: Float, y: Float) = LocationNode(id, "f1", id, "JUNCTION", x, y)

    private fun building(edges: List<PathEdge>) = Building(
        "test", "Test", "",
        listOf(Floor("f1", 1, "Floor 1", 50f, 50f)),
        listOf(node("A", 0f, 0f), node("B", 10f, 0f), node("C", 20f, 0f), node("D", 10f, 10f)),
        edges
    )

    private fun edge(id: String, from: String, to: String, metres: Float, type: String = "NORMAL", available: Boolean = true) =
        PathEdge(id, from, to, metres, type, available)

    @Test
    fun choosesTheShorterOfTwoRoutes() {
        val b = building(listOf(
            edge("ab", "A", "B", 10f),
            edge("bc", "B", "C", 10f),
            edge("ac", "A", "C", 50f)
        ))
        val route = findRoute(IndoorGraph(b), "A", "C", AccessibilityMode.STANDARD, useAStar = false)
        assertNotNull(route)
        assertEquals(listOf("A", "B", "C"), route!!.nodeIds)
        assertEquals(20.0, route.totalDistance.toDouble(), 1e-3)
    }

    @Test
    fun returnsNullWhenTheOnlyPathIsBlocked() {
        val b = building(listOf(
            edge("ab", "A", "B", 10f),
            edge("bc", "B", "C", 10f, available = false)
        ))
        assertNull(findRoute(IndoorGraph(b), "A", "C", AccessibilityMode.STANDARD, useAStar = false))
    }

    @Test
    fun stepFreeModeAvoidsStairsOnlyEdges() {
        val b = building(listOf(
            edge("ab", "A", "B", 10f),
            edge("bc", "B", "C", 10f, "STAIRS_ONLY"),
            edge("bd", "B", "D", 15f),
            edge("dc", "D", "C", 15f)
        ))
        val standard = findRoute(IndoorGraph(b), "A", "C", AccessibilityMode.STANDARD, useAStar = false)
        val stepFree = findRoute(IndoorGraph(b), "A", "C", AccessibilityMode.STEP_FREE, useAStar = false)
        assertEquals(listOf("A", "B", "C"), standard!!.nodeIds)
        assertEquals(listOf("A", "B", "D", "C"), stepFree!!.nodeIds)
    }
}
