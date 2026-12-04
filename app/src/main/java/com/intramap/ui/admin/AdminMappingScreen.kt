package com.intramap.ui.admin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.intramap.data.model.*
import com.intramap.data.supabase.IndependentRouteSource
import com.intramap.data.supabase.SupabaseClientFactory
import com.intramap.data.supabase.SupabaseMappingDataSource
import com.intramap.data.supabase.WalkingMapWorkspace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminMappingScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val client = SupabaseClientFactory.client
    val workspace = remember(client) { client?.let { WalkingMapWorkspace(it) } }
    val writer = remember(client) { client?.let { SupabaseMappingDataSource(it) } }
    val independentSource = remember(client) { client?.let { IndependentRouteSource(it) } }
    var buildings by remember { mutableStateOf(emptyList<MappingBuilding>()) }
    var building by remember { mutableStateOf<MappingBuilding?>(null) }
    var version by remember { mutableStateOf<MappingVersion?>(null) }
    var floors by remember { mutableStateOf(emptyList<MappingFloor>()) }
    var nodes by remember { mutableStateOf(emptyList<MappingNode>()) }
    var recordings by remember { mutableStateOf(emptyList<PathRecording>()) }
    var key by rememberSaveable { mutableStateOf(UUID.randomUUID().toString()) }
    var name by rememberSaveable { mutableStateOf("") }
    var floorKey by remember { mutableStateOf("") }
    var floorName by remember { mutableStateOf("") }
    var floorNumber by remember { mutableStateOf("0") }
    var start by remember { mutableStateOf<String?>(null) }
    var facing by remember { mutableStateOf<String?>(null) }
    var end by remember { mutableStateOf<String?>(null) }
    var recording by remember { mutableStateOf(false) }
    var recordingAnchor by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var loadedFloor by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Open a building, record a route, submit, import, then review and publish.") }
    var reviewing by remember { mutableStateOf(false) }
    var managingPlaces by remember { mutableStateOf(false) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var buildingSetupOpen by rememberSaveable { mutableStateOf(true) }
    var floorSetupOpen by rememberSaveable { mutableStateOf(true) }
    fun perform(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { status = studioFailure(e) }
            finally { busy = false }
        }
    }
    fun clearSelection() {
        version = null; floors = emptyList(); nodes = emptyList(); recordings = emptyList(); loadedFloor = null
        start = null; facing = null; end = null; recordingAnchor = null; floorKey = ""; floorName = ""; floorNumber = "0"
    }
    suspend fun refreshFloor() {
        val w = requireNotNull(workspace); val v = requireNotNull(version); val b = requireNotNull(building)
        val freshNodes = w.nodes(v.id,floorKey.trim())
        val freshRecordings = w.recordings(b.id,floorKey.trim())
        val freshFloors = w.floors(v.id)
        nodes = freshNodes; recordings = freshRecordings; floors = freshFloors
        val validKeys = freshNodes.map { it.nodeKey }.toSet()
        start = start?.takeIf { it in validKeys }; facing = facing?.takeIf { it in validKeys && it != start }
        end = end?.takeIf { it in validKeys }; loadedFloor = floorKey.trim()
    }
    fun open(selected: MappingBuilding) = perform {
        clearSelection(); building = selected
        version = requireNotNull(workspace).draft(selected.id)
        floors = workspace.floors(requireNotNull(version).id)
        status = if (floors.isEmpty()) "Empty draft: record and submit a walk, then import it to create the first floor." else "Draft ready. Manage rooms and shops, then review every floor before publishing."
    }
    LaunchedEffect(workspace,refreshToken) {
        if (workspace != null) {
            busy = true
            try {
                buildings = workspace.editableBuildings()
                if (version != null) {
                    floors = workspace.floors(requireNotNull(version).id)
                    if (floorKey.isNotBlank()) refreshFloor()
                }
                status = "Workspace refresh succeeded. Recording submission and import are separate steps."
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { status = studioFailure(e) }
            finally { busy = false }
        }
    }
    if (recording) {
        PathRecordingScreen(requireNotNull(building).id,floorKey.trim(),recordingAnchor,onBack = { recording = false; loadedFloor = null; refreshToken++ })
        return
    }
    if (managingPlaces && client != null && building != null && version != null) {
        DraftPlaceManagementScreen(client,requireNotNull(building),requireNotNull(version).id,onBack = { managingPlaces = false; loadedFloor = null; refreshToken++ })
        return
    }
    if (reviewing && client != null && building != null && version != null) {
        DraftMapReviewScreen(client,requireNotNull(building),requireNotNull(version).id,
            onBack = { reviewing = false; loadedFloor = null; refreshToken++ },
            onPublished = { reviewing = false; clearSelection(); status = "Published reviewed map. Visitors can refresh to download it." })
        return
    }
    Scaffold(topBar = { TopAppBar(title = { Text("Walking map studio") },navigationIcon = { TextButton(enabled = !busy,onClick = onBack) { Text("Back") } }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (workspace == null) { Text("Supabase is not configured. Check this build's Supabase URL and publishable key."); return@Column }
            Text(status)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            OutlinedButton(enabled = !busy,onClick = { refreshToken++ }) { Text("Refresh workspace / retry connection") }
            CollapsibleSection("Building setup",buildingSetupOpen,{ buildingSetupOpen = it }) {
                Text("Editable buildings · owned or shared",style = MaterialTheme.typography.titleMedium)
                buildings.forEach { item -> OutlinedButton(enabled = !busy,onClick = { open(item) },modifier = Modifier.fillMaxWidth()) { Text(item.name) } }
                OutlinedTextField(name,{ name = it },label = { Text("New building name") },enabled = !busy,modifier = Modifier.fillMaxWidth())
                Text("Building ID is assigned automatically.",style = MaterialTheme.typography.bodySmall)
                Button(enabled = !busy && name.isNotBlank(),onClick = { perform {
                    clearSelection()
                    val current = workspace.editableBuildings()
                    val created = current.firstOrNull { it.buildingKey == key } ?: requireNotNull(writer).createBuilding(key,name.trim(),"")
                    building = created; buildings = workspace.editableBuildings(); version = workspace.draft(created.id)
                    floors = workspace.floors(requireNotNull(version).id)
                    key = UUID.randomUUID().toString(); name = ""
                    status = "Building ready. Record, submit and import a route to create a floor."
                } }) { Text("Create building") }
            }
            if (version != null) {
                HorizontalDivider()
                Text("${building?.name} · draft ${version?.versionNo}",style = MaterialTheme.typography.titleMedium)
                if (floors.isEmpty()) Text("Publication blocked: no imported floors yet. Record, submit and import a route first.")
                else Text("${floors.size} saved floors. Manage destinations, then review saved geometry and every floor before publication.")
                OutlinedButton(enabled = !busy && floors.isNotEmpty(),onClick = { managingPlaces = true }) { Text("Manage rooms and shops") }
                OutlinedButton(enabled = !busy,onClick = { reviewing = true }) { Text("Open draft review / publication checklist") }
                floors.forEach { floor -> TextButton(enabled = !busy,onClick = { floorKey = floor.floorKey; floorName = floor.name; floorNumber = floor.floorNumber.toString(); loadedFloor = null; start = null; facing = null; end = null }) { Text(floor.name) } }
                CollapsibleSection("Floor setup",floorSetupOpen,{ floorSetupOpen = it }) {
                    OutlinedTextField(floorKey,{ floorKey = it; loadedFloor = null; start = null; facing = null; end = null },label = { Text("Floor ID") },enabled = !busy,modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(floorName,{ floorName = it },label = { Text("Floor name") },enabled = !busy,modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(floorNumber,{ floorNumber = it },label = { Text("Floor number") },enabled = !busy,modifier = Modifier.fillMaxWidth())
                    Text("Floor geometry is created from imported walking traces, not by entering these labels.")
                    OutlinedButton(enabled = !busy && floorKey.isNotBlank(),onClick = { perform { refreshFloor(); status = "Floor refreshed from server." } }) { Text("Load / refresh floor") }
                    Button(enabled = !busy && floorKey.isNotBlank() && floorName.isNotBlank() && floorNumber.toIntOrNull() != null,onClick = { recordingAnchor = null; recording = true }) { Text("Walk and record a route") }
                }
                if (loadedFloor == floorKey.trim()) {
                    if (nodes.isNotEmpty()) {
                        Text("Select the physical start and facing landmarks before importing a joining route. Proximity alone never joins paths.")
                        WorkspaceNodePicker("Starting landmark",nodes,start) { start = it; if (facing == it) facing = null }
                        WorkspaceNodePicker("Facing landmark",nodes.filter { it.nodeKey != start },facing) { facing = it }
                        WorkspaceNodePicker("Optional end join: only if physically reached",nodes,end) { end = it }
                        val selectedOwner = building
                        val selectedVersion = version
                        if (client != null && selectedOwner != null && selectedVersion != null) key(selectedVersion.id,floorKey.trim()) {
                            DraftBranchRecordingLauncher(client,selectedOwner,selectedVersion.id,floorKey.trim(),enabled = !busy && floorName.isNotBlank() && floorNumber.toIntOrNull() != null,onReady = { anchor,direction ->
                                start = anchor; facing = direction; end = null; recordingAnchor = anchor; recording = true
                            })
                        }
                    } else Text("First route: its start and Forward direction define the floor's local frame.")
                    Text("Submitted recordings awaiting import",style = MaterialTheme.typography.titleMedium)
                    Text("Import requires the place-aware backend migrations 0011–0014. No legacy import fallback will discard destinations.",style = MaterialTheme.typography.bodySmall)
                    recordings.forEach { item -> OutlinedButton(enabled = !busy && floorName.isNotBlank() && floorNumber.toIntOrNull() != null && (nodes.isEmpty() || (start != null && facing != null && start != facing)),onClick = { perform {
                        workspace.importRecording(item.id,requireNotNull(version).id,floorName.trim(),floorNumber.toInt(),start,facing,end)
                        refreshFloor(); status = "Route and destinations imported. Review all floors before publishing."
                    } },modifier = Modifier.fillMaxWidth()) { Text("Import route and places ${item.id.take(8)}") } }
                    if (recordings.isEmpty()) Text("No submitted recordings waiting on this floor. Stop and submit your recording before returning here.")
                    val draftForPanel = version
                    if (independentSource != null && draftForPanel != null) {
                        IndependentImportPanel(independentSource,draftForPanel.id,floorKey.trim(),floorName,floorNumber.toIntOrNull(),recordings.filter { it.startAnchorKey == null }.map { it.id },!busy,{ refreshToken++ })
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsibleSection(title: String,expanded: Boolean,setExpanded: (Boolean) -> Unit,content: @Composable ColumnScope.() -> Unit) {
    Surface(tonalElevation = 1.dp,shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title,style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { setExpanded(!expanded) }) { Text(if (expanded) "Hide" else "Show") }
            }
            AnimatedVisibility(visible = expanded) { Column(verticalArrangement = Arrangement.spacedBy(8.dp),content = content) }
        }
    }
}

private fun studioFailure(error: Exception): String {
    val causes = generateSequence<Throwable>(error) { it.cause }.take(8).toList()
    val detail = causes.joinToString(" ") { it.message.orEmpty() }.lowercase()
    return when {
        "pgrst202" in detail || "42883" in detail || "migrations" in detail -> "Required backend workflow is unavailable. Apply and verify migrations 0011–0014 before importing route places. No fallback import was attempted."
        "42501" in detail || "row-level security" in detail || "permission denied" in detail || "403" in detail -> "Server denied this operation. Verify this account can edit the selected building; refresh before retrying."
        "401" in detail || "jwt expired" in detail || "refresh token" in detail -> "Session expired or rejected. Sign in again, then refresh the workspace."
        causes.any { it is java.net.UnknownHostException } -> "Cannot resolve the server address. Check your network and DNS, then refresh."
        causes.any { it is java.net.SocketTimeoutException } || "timeout" in detail -> "Request timed out. Refresh and verify server state before repeating a write."
        causes.any { it is javax.net.ssl.SSLException } -> "Secure connection failed. Check device time and network interception; TLS verification remains enabled."
        causes.any { it is java.io.IOException } -> "Network request failed. Restore the connection, then refresh before retrying a write."
        else -> "Workspace operation failed (${error.javaClass.simpleName}). Refresh to reconcile server state and check backend/application logs if it persists."
    }
}

@Composable
private fun WorkspaceNodePicker(label: String,nodes: List<MappingNode>,selected: String?,choose: (String?) -> Unit) {
    Text(label,style = MaterialTheme.typography.labelLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = selected == null,onClick = { choose(null) },label = { Text("None") })
        nodes.forEach { node -> FilterChip(selected = selected == node.nodeKey,onClick = { choose(node.nodeKey) },label = { Text("${node.mappedPlaces.firstOrNull()?.name ?: node.name} · ${node.nodeKey.takeLast(8)}") }) }
    }
}
