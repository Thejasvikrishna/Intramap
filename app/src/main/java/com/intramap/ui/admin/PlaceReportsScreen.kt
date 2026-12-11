package com.intramap.ui.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.intramap.data.model.MappingBuilding
import com.intramap.data.supabase.PlaceReportAdminSource
import com.intramap.data.supabase.PlaceReportRow
import io.github.jan.supabase.SupabaseClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Lists open visitor reports for a building and lets an editor resolve or dismiss each one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceReportsScreen(client: SupabaseClient, building: MappingBuilding, onBack: () -> Unit) {
    val source = remember(client) { PlaceReportAdminSource(client) }
    val scope = rememberCoroutineScope()
    var reports by remember { mutableStateOf(emptyList<PlaceReportRow>()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(source, building.id, refresh) {
        busy = true
        try {
            reports = source.open(building.id)
            message = if (reports.isEmpty()) "No open reports." else null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            message = "Could not load reports. Check your connection and that you can edit this building."
        } finally {
            busy = false
        }
    }

    fun close(report: PlaceReportRow, status: String) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                source.close(report.id, status)
                reports = reports.filterNot { it.id == report.id }
                message = if (reports.isEmpty()) "No open reports." else null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = "Could not update the report. Refresh and try again."
            } finally {
                busy = false
            }
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Visitor reports") },
            navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            actions = { TextButton(enabled = !busy, onClick = { refresh++ }) { Text("Refresh") } }
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(building.name, style = MaterialTheme.typography.titleLarge)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            message?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            reports.forEach { report ->
                key(report.id) {
                    Surface(tonalElevation = 1.dp, shape = MaterialTheme.shapes.medium) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(report.place_name, style = MaterialTheme.typography.titleMedium)
                            Text(report.message)
                            Text(
                                "${report.created_at.take(16).replace('T', ' ')} UTC \u00b7 ${if (report.reporter_id == null) "signed-out visitor" else "signed-in visitor"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(enabled = !busy, onClick = { close(report, "resolved") }) { Text("Resolved") }
                                OutlinedButton(enabled = !busy, onClick = { close(report, "dismissed") }) { Text("Dismiss") }
                            }
                        }
                    }
                }
            }
        }
    }
}
