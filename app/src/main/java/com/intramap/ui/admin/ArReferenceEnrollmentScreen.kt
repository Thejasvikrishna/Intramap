package com.intramap.ui.admin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.intramap.ar.ReferenceEnrollmentStatus
import com.intramap.ar.ReferenceImageCandidate
import com.intramap.ar.ReferenceImagePolicy
import com.intramap.ar.ReferenceImageQuality
import com.intramap.data.model.MappingBuilding
import com.intramap.data.model.MappingFloor
import com.intramap.data.model.MappingNode
import com.intramap.data.supabase.ReferenceImageRecord
import com.intramap.data.supabase.ReferenceImageSource
import com.intramap.data.supabase.WalkingMapWorkspace
import com.intramap.sensors.HeadingMath
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

/**
 * Registers a printed sign or poster as an AR reference for the open draft.
 *
 * The sign is placed at a mapped landmark. The "viewing landmark" is where a person stands to read
 * it; that fixes which way the sign faces, and therefore the direction of its right-hand edge.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArReferenceEnrollmentScreen(
    client: SupabaseClient,
    building: MappingBuilding,
    versionId: String,
    floors: List<MappingFloor>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val workspace = remember(client) { WalkingMapWorkspace(client) }
    val source = remember(client) { ReferenceImageSource(client) }
    var floorKey by rememberSaveable { mutableStateOf(floors.firstOrNull()?.floorKey.orEmpty()) }
    var nodes by remember { mutableStateOf(emptyList<MappingNode>()) }
    var existing by remember { mutableStateOf(emptyList<ReferenceImageRecord>()) }
    var signKey by remember { mutableStateOf<String?>(null) }
    var viewerKey by remember { mutableStateOf<String?>(null) }
    var widthText by rememberSaveable { mutableStateOf("0.30") }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Choose the floor, the landmark where the sign hangs, and a photo of the sign.") }
    var pendingDelete by remember { mutableStateOf<ReferenceImageRecord?>(null) }

    suspend fun reload() {
        nodes = workspace.nodes(versionId, floorKey)
        existing = source.existingRegistrations(building.id, versionId).filter { it.floor_id == floorKey }
        signKey = signKey?.takeIf { k -> nodes.any { it.nodeKey == k } }
        viewerKey = viewerKey?.takeIf { k -> nodes.any { it.nodeKey == k } }
    }

    fun task(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { status = arFailure(e) }
            finally { busy = false }
        }
    }

    LaunchedEffect(floorKey) {
        if (floorKey.isBlank()) return@LaunchedEffect
        busy = true
        try {
            reload()
            status = if (nodes.isEmpty()) "This floor has no landmarks yet. Import a walk first." else "Floor loaded. Pick the landmark where the sign hangs."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            status = arFailure(e)
        } finally {
            busy = false
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val decoded = withContext(Dispatchers.IO) { decodePhoto(context, uri, 1280) }
            if (decoded == null) {
                status = "Could not read that photo."
            } else {
                photo = decoded
                status = "Photo ready. Check that the whole sign is visible and not cropped."
            }
        }
    }

    val width = widthText.trim().toFloatOrNull()
    val widthOk = width != null && width in 0.05f..3.0f
    val canSave = !busy && signKey != null && viewerKey != null && signKey != viewerKey && photo != null && widthOk

    pendingDelete?.let { record ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove this sign?") },
            text = { Text("Visitors will no longer be able to use ${record.reference_key} for AR positioning after you publish.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    task {
                        client.postgrest["reference_images"].delete {
                            filter {
                                eq("building_id", building.id)
                                eq("version_id", versionId)
                                eq("reference_key", record.reference_key)
                            }
                        }
                        reload()
                        status = "Sign removed from the draft."
                    }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("AR reference signs") },
            navigationIcon = { TextButton(enabled = !busy, onClick = onBack) { Text("Back") } }
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(status)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            Text("Visitors scan a registered sign to correct their position. Use a flat, printed sign or poster with text or graphics, and measure its real width.", style = MaterialTheme.typography.bodySmall)

            Text("Floor", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                floors.forEach { f ->
                    FilterChip(selected = floorKey == f.floorKey, enabled = !busy, onClick = { floorKey = f.floorKey }, label = { Text(f.name) })
                }
            }

            if (nodes.isNotEmpty()) {
                NodeChips("Landmark where the sign hangs", nodes, signKey) { signKey = it }
                NodeChips("Landmark where you stand to read it", nodes.filter { it.nodeKey != signKey }, viewerKey) { viewerKey = it }
                Text("The two landmarks must be at least 0.5 m apart. They tell the app which way the sign faces.", style = MaterialTheme.typography.bodySmall)
            }

            OutlinedTextField(
                value = widthText, onValueChange = { widthText = it }, enabled = !busy, singleLine = true,
                label = { Text("Real width of the sign (metres)") }, isError = !widthOk,
                supportingText = { Text(if (widthOk) "Measure the printed area left to right." else "Enter a width between 0.05 and 3 metres.") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedButton(enabled = !busy, onClick = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, modifier = Modifier.fillMaxWidth()) { Text(if (photo == null) "Choose a photo of the sign" else "Choose a different photo") }
            photo?.let {
                Image(it.asImageBitmap(), contentDescription = "Photo of the sign", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp))
            }

            Button(enabled = canSave, modifier = Modifier.fillMaxWidth(), onClick = {
                task {
                    val sign = nodes.first { it.nodeKey == signKey }
                    val viewer = nodes.first { it.nodeKey == viewerKey }
                    val image = requireNotNull(photo) { "Choose a photo first." }
                    val metres = requireNotNull(width) { "Enter the sign width." }
                    val dx = viewer.x - sign.x
                    val dy = viewer.y - sign.y
                    require(hypot(dx, dy) >= 0.5f) { "Choose a reading landmark at least 0.5 m from the sign." }
                    status = "Checking that AR can recognise this photo…"
                    val problem = withContext(Dispatchers.Default) { ReferenceImageQuality.check(context, image, metres) }
                    require(problem == null) { problem.orEmpty() }
                    // Direction of the sign's right-hand edge as seen by a person reading it, in map x/y.
                    val heading = HeadingMath.normalize(Math.toDegrees(atan2((-dx).toDouble(), dy.toDouble())))
                    val bytes = withContext(Dispatchers.Default) { ReferenceImagePolicy.pngBytes(image) }
                    val candidate = ReferenceImageCandidate(
                        referenceKey = "ref-" + UUID.randomUUID().toString().take(8),
                        floorId = floorKey,
                        imageBytes = bytes,
                        physicalWidthM = metres,
                        mapX = sign.x.toDouble(),
                        mapY = sign.y.toDouble(),
                        mapHeadingDeg = heading
                    )
                    val verdict = ReferenceImagePolicy.validate(candidate, existing.map { it.content_sha256 }.toSet())
                    require(verdict == ReferenceEnrollmentStatus.READY) { enrollmentMessage(verdict) }
                    source.register(candidate, building.id, versionId)
                    reload()
                    photo = null
                    status = "Sign registered on the draft. Publish the map so visitors can use it."
                }
            }) { Text("Register this sign") }

            HorizontalDivider()
            Text("Registered on this floor", style = MaterialTheme.typography.titleMedium)
            if (existing.isEmpty()) Text("No signs registered on this floor yet.", style = MaterialTheme.typography.bodySmall)
            existing.forEach { record ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(record.reference_key)
                        Text("%.2f m wide \u00b7 at (%.1f, %.1f)".format(record.physical_width_m, record.map_x, record.map_y), style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(enabled = !busy, onClick = { pendingDelete = record }) { Text("Remove") }
                }
            }
        }
    }
}

@Composable
private fun NodeChips(label: String, nodes: List<MappingNode>, selected: String?, choose: (String?) -> Unit) {
    Text(label, style = MaterialTheme.typography.titleSmall)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        nodes.forEach { node ->
            FilterChip(
                selected = selected == node.nodeKey,
                onClick = { choose(if (selected == node.nodeKey) null else node.nodeKey) },
                label = { Text("${node.mappedPlaces.firstOrNull()?.name ?: node.name} \u00b7 ${node.nodeKey.takeLast(6)}") }
            )
        }
    }
}

private fun enrollmentMessage(status: ReferenceEnrollmentStatus): String = when (status) {
    ReferenceEnrollmentStatus.READY -> "Ready."
    ReferenceEnrollmentStatus.MISSING_IMAGE -> "Choose a photo first."
    ReferenceEnrollmentStatus.INVALID_IMAGE -> "The photo or floor is not valid."
    ReferenceEnrollmentStatus.INVALID_WIDTH -> "Enter a valid sign width."
    ReferenceEnrollmentStatus.INVALID_POSITION -> "The sign position is not valid."
    ReferenceEnrollmentStatus.INVALID_HEADING -> "The sign direction is not valid."
    ReferenceEnrollmentStatus.DUPLICATE_CONTENT -> "This exact photo is already registered for this draft."
}

private fun arFailure(e: Exception): String {
    val detail = generateSequence<Throwable>(e) { it.cause }.take(8).joinToString(" ") { it.message.orEmpty() }.lowercase()
    return when {
        "42501" in detail || "row-level security" in detail || "403" in detail || "unauthorized" in detail ->
            "The server denied this. Make sure this account can edit the building and the draft is still open."
        "timeout" in detail || "unable to resolve" in detail || "failed to connect" in detail ->
            "Network problem. Check the connection and retry."
        else -> e.message?.takeIf { it.isNotBlank() && it.length < 200 } ?: "Operation failed (${e.javaClass.simpleName})."
    }
}

private fun decodePhoto(context: Context, uri: Uri, maxSide: Int): Bitmap? = try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        // ImageDecoder applies the photo's rotation, which matters for AR matching.
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(info.size.width, info.size.height)
            if (longest > maxSide) decoder.setTargetSampleSize(ceil(longest.toDouble() / maxSide).toInt())
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }
} catch (_: Exception) {
    null
}
