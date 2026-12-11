package com.intramap.domain.navigation

import com.intramap.data.model.Floor
import com.intramap.data.model.LocationNode
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Picks the mapped entrance closest to a position, preferring the current floor, then the nearest floors.
 * Distance is a straight line on a floor, so this chooses a likely target; the route itself follows the mapped paths.
 * Only nodes typed ENTRANCE count as exits. The map has no separate emergency-exit type.
 */
fun nearestExitNodeId(
    nodes: List<LocationNode>,
    floors: List<Floor>,
    floorId: String,
    x: Double,
    y: Double
): String? {
    val currentNumber = floors.firstOrNull { it.floorId == floorId }?.floorNumber ?: return null
    val numbers = floors.associate { it.floorId to it.floorNumber }
    return nodes
        .filter { it.type == "ENTRANCE" && it.floorId in numbers }
        .minByOrNull { node ->
            val floorGap = abs((numbers[node.floorId] ?: currentNumber) - currentNumber)
            floorGap * 1000.0 + hypot(node.x - x, node.y - y)
        }?.nodeId
}
