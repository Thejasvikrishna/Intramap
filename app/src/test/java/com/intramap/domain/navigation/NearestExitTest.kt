package com.intramap.domain.navigation

import com.intramap.data.model.Floor
import com.intramap.data.model.LocationNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NearestExitTest {
    private val floors = listOf(Floor("g", 0, "Ground", 40f, 20f), Floor("u", 1, "First", 40f, 20f))
    private val nodes = listOf(
        LocationNode("far", "g", "Rear door", "ENTRANCE", 38f, 10f),
        LocationNode("near", "g", "Main Entrance", "ENTRANCE", 2f, 10f),
        LocationNode("room", "g", "Library", "ROOM", 5f, 10f),
        LocationNode("upper", "u", "Balcony door", "ENTRANCE", 10f, 10f)
    )

    @Test
    fun choosesClosestEntranceOnSameFloor() {
        assertEquals("near", nearestExitNodeId(nodes, floors, "g", 5.0, 10.0))
        assertEquals("far", nearestExitNodeId(nodes, floors, "g", 35.0, 10.0))
    }

    @Test
    fun prefersSameFloorOverCloserOtherFloor() {
        assertEquals("near", nearestExitNodeId(nodes, floors, "g", 10.0, 10.0))
    }

    @Test
    fun usesOtherFloorWhenNoEntranceOnCurrentFloor() {
        val onlyUpper = nodes.filter { it.floorId == "u" || it.type != "ENTRANCE" }
        assertEquals("upper", nearestExitNodeId(onlyUpper, floors, "g", 5.0, 10.0))
    }

    @Test
    fun returnsNullWithoutEntrancesOrKnownFloor() {
        assertNull(nearestExitNodeId(nodes.filter { it.type != "ENTRANCE" }, floors, "g", 0.0, 0.0))
        assertNull(nearestExitNodeId(nodes, floors, "missing", 0.0, 0.0))
    }
}
