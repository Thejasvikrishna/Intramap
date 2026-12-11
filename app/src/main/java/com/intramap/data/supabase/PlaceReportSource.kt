package com.intramap.data.supabase

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Sends a visitor's note about a place through the submit_place_report database function. */
class PlaceReportSource(private val client: SupabaseClient) {
    suspend fun submit(buildingKey: String, nodeKey: String, placeName: String, message: String) {
        val text = message.trim()
        require(text.length in 1..1000) { "Write between 1 and 1000 characters." }
        client.postgrest.rpc("submit_place_report", buildJsonObject {
            put("p_building_key", buildingKey)
            put("p_node_key", nodeKey)
            put("p_place_name", placeName.trim().take(120))
            put("p_message", text)
        })
    }
}
