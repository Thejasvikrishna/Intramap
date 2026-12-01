package com.intramap.data.supabase

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
internal data class IndependentRoutePoint(val seq: Int, val x: Double, val y: Double)

@Serializable
internal data class IndependentRoutePlace(
    @SerialName("sample_seq") val sampleSeq: Int,
    val name: String,
    val category: String
)

@Serializable
internal data class IndependentRouteSnapshot(
    @SerialName("recording_id") val recordingId: String,
    @SerialName("placement_status") val placementStatus: String,
    val points: List<IndependentRoutePoint>,
    val places: List<IndependentRoutePlace>
)

internal class IndependentRouteSource(private val client: SupabaseClient) {
    suspend fun stage(recordingId: String, draftId: String, floorName: String, floorNumber: Int) {
        val name = floorName.trim()
        require(name.length in 1..120) { "Enter a floor name between 1 and 120 characters." }
        client.postgrest.rpc("stage_independent_walking_recording", buildJsonObject {
            put("p_recording", recordingId)
            put("p_draft", draftId)
            put("p_floor_name", name)
            put("p_floor_number", floorNumber)
        })
    }

    suspend fun deleteUnimported(recordingId: String) {
        client.postgrest.rpc("delete_unimported_walking_recording", buildJsonObject {
            put("p_recording", recordingId)
        })
    }

    suspend fun list(draftId: String, floorKey: String): List<IndependentRouteSnapshot> =
        client.from("independent_route_imports").select {
            filter { eq("version_id", draftId); eq("floor_key", floorKey) }
        }.decodeList<IndependentRouteSnapshot>()
}
