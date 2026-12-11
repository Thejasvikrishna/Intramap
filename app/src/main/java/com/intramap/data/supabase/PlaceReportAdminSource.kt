package com.intramap.data.supabase

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
data class PlaceReportRow(
    val id: String,
    val building_id: String,
    val node_key: String,
    val place_name: String,
    val message: String,
    val status: String,
    val created_at: String,
    val reporter_id: String? = null,
    val resolved_at: String? = null
)

/** Reads and closes visitor reports. Row-level security limits this to people who can edit the building. */
class PlaceReportAdminSource(private val client: SupabaseClient) {
    suspend fun open(buildingId: String): List<PlaceReportRow> =
        client.postgrest["place_reports"].select {
            filter {
                eq("building_id", buildingId)
                eq("status", "open")
            }
            order("created_at", Order.DESCENDING)
            limit(100)
        }.decodeList<PlaceReportRow>()

    suspend fun close(reportId: String, status: String) {
        require(status == "resolved" || status == "dismissed") { "Unsupported status." }
        client.postgrest["place_reports"].update({
            set("status", status)
            set("resolved_at", Instant.now().toString())
        }) {
            filter { eq("id", reportId) }
        }
    }
}
