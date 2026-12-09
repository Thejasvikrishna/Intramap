package com.intramap.data.supabase

import com.intramap.domain.localization.PlanarPose
import com.intramap.domain.localization.RegisteredReferencePose
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import kotlinx.serialization.Serializable

@Serializable
data class ReferenceImageRow(
    val building_id: String, val version_id: String, val reference_key: String, val floor_id: String,
    val physical_width_m: Double, val map_x: Double, val map_y: Double, val map_heading_deg: Double,
    val storage_path: String, val content_sha256: String
)

class ReferenceImageAsset(val referenceKey: String, val widthM: Double, val bytes: ByteArray)

/**
 * Reads persisted registrations; it does not verify that the physical marker is correctly placed.
 * Rows are selected by map version (unique per building). The building id passed in is the id the
 * app uses for the published building, which is its building key, not the database UUID.
 */
class ReferenceRegistrationSource(private val client: SupabaseClient) {
    private suspend fun rows(versionId: String): List<ReferenceImageRow> =
        client.postgrest["reference_images"].select {
            filter { eq("version_id", versionId) }
        }.decodeList<ReferenceImageRow>()

    suspend fun registrations(buildingId: String, versionId: String): List<RegisteredReferencePose> =
        rows(versionId).map {
            RegisteredReferencePose(
                buildingId, versionId, it.reference_key, it.floor_id,
                PlanarPose(it.map_x, it.map_y, it.map_heading_deg)
            )
        }

    /** Downloads the registered reference photos so ARCore can build its image database. */
    suspend fun imageAssets(versionId: String): List<ReferenceImageAsset> {
        val bucket = client.storage.from("reference_images")
        return rows(versionId).map {
            ReferenceImageAsset(it.reference_key, it.physical_width_m, bucket.downloadAuthenticated(it.storage_path))
        }
    }
}
