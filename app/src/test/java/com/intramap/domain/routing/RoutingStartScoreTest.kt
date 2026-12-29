package com.intramap.domain.routing

import com.intramap.data.model.*
import org.junit.Assert.assertEquals
import org.junit.Test

class RoutingStartScoreTest {
    @Test
    fun `route length breaks the tie between similarly close starts`() {
        val nodes = listOf(
            LocationNode("near", "f", "Near", "ROOM", 9f, 5f),
            LocationNode("onward", "f", "Onward", "ROOM", 11.5f, 5f),
            LocationNode("goal", "f", "Goal", "ROOM", 30f, 5f)
        )
        // "near" is 1 m away but reaches the goal only by a long detour.
        val building = Building("b", "B", "", listOf(Floor("f", 0, "G", 40f, 10f)), nodes,
            listOf(PathEdge("long", "near", "goal", 80f), PathEdge("short", "onward", "goal", 18.5f)))
        assertEquals("onward", selectRoutingStart(building, IndoorGraph(building), "f", 10.0, 5.0, null, "goal"))
    }
}
