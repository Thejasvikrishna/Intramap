package com.intramap.ui.admin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.intramap.data.supabase.IndependentRouteSource
import com.intramap.data.supabase.IndependentRouteSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun IndependentImportPanel(source: IndependentRouteSource, draftId: String, floorKey: String, floorName: String, floorNumber: Int?, unanchoredRecordingIds: List<String>, enabled: Boolean) {
    key(source, draftId, floorKey) {
        val scope = rememberCoroutineScope()
        var routes by remember { mutableStateOf(emptyList<IndependentRouteSnapshot>()) }
        var busy by remember { mutableStateOf(true) }
        var error by remember { mutableStateOf<String?>(null) }
        var pendingDelete by remember { mutableStateOf<String?>(null) }
        var removed by remember { mutableStateOf(emptySet<String>()) }
        suspend fun refresh() { routes = source.list(draftId, floorKey) }
        suspend fun runRequest(block: suspend () -> Unit) {
            busy = true
            error = null
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = "The request could not be confirmed. Reload before retrying. No routes were joined." }
            finally { busy = false }
        }
        LaunchedEffect(Unit) { runRequest { refresh() } }
        Text("Independent routes", style = MaterialTheme.typography.titleMedium)
        Text("Preview separately before placement. This does not change the floor map.")
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        OutlinedButton(enabled = enabled && !busy, onClick = {
            busy = true
            scope.launch { runRequest { refresh() } }
        }) { Text("Reload independent routes") }
        val staged = routes.map { it.recordingId }.toSet()
        for (id in unanchoredRecordingIds.distinct().filterNot { it in staged || it in removed }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(enabled = enabled && !busy && floorName.trim().length in 1..120 && floorNumber != null, onClick = {
                    val number = floorNumber ?: return@OutlinedButton
                    busy = true
                    scope.launch { runRequest { source.stage(id, draftId, floorName, number); refresh() } }
                }, modifier = Modifier.weight(1f)) { Text("Import independently · ${id.take(8)}") }
                TextButton(enabled = enabled && !busy, onClick = { pendingDelete = id }) { Text("Delete") }
            }
        }
        pendingDelete?.let { id ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text("Delete recording ${id.take(8)}?") },
                text = { Text("This permanently deletes this unimported, unstaged recording and its points. It cannot be undone.") },
                confirmButton = {
                    TextButton(onClick = {
                        pendingDelete = null
                        busy = true
                        scope.launch { runRequest { source.deleteUnimported(id); removed = removed + id } }
                    }) { Text("Delete permanently") }
                },
                dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
            )
        }
        for (route in routes) IndependentRoutePreview(route)
    }
}

@Composable
private fun IndependentRoutePreview(route: IndependentRouteSnapshot) {
    val points = remember(route) { route.points.sortedBy { it.seq } }
    val marks = remember(route) { route.places.map { it.sampleSeq }.toSet() }
    val lineColor = MaterialTheme.colorScheme.primary
    val markColor = MaterialTheme.colorScheme.tertiary
    val startColor = Color(0xFF4CAF50)
    val endColor = Color(0xFFFF9800)
    Surface(tonalElevation = 2.dp, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${route.recordingId.take(8)} · ${points.size} points")
            Text("Staged snapshot · unpositioned, not on the floor map")
            if (points.size >= 2) Canvas(Modifier.fillMaxWidth().height(160.dp)) {
                val pad = 12.dp.toPx()
                if (size.width <= 2 * pad || size.height <= 2 * pad) return@Canvas
                val left = points.minOf { it.x }; val right = points.maxOf { it.x }
                val top = points.minOf { it.y }; val bottom = points.maxOf { it.y }
                val scale = minOf((size.width - 2 * pad) / (right - left).coerceAtLeast(0.01), (size.height - 2 * pad) / (bottom - top).coerceAtLeast(0.01))
                fun position(x: Double, y: Double) = Offset((size.width / 2 + (x - (left + right) / 2) * scale).toFloat(), (size.height / 2 + (y - (top + bottom) / 2) * scale).toFloat())
                points.zipWithNext().forEach { (a, b) -> drawLine(lineColor, position(a.x, a.y), position(b.x, b.y), strokeWidth = 3.dp.toPx()) }
                points.filter { it.seq in marks }.forEach { drawCircle(markColor, 5.dp.toPx(), position(it.x, it.y)) }
                points.first().let { drawCircle(startColor, 7.dp.toPx(), position(it.x, it.y)) }
                points.last().let { drawCircle(endColor, 7.dp.toPx(), position(it.x, it.y)) }
            }
            Text("Green: start · Orange: end · Other dots: named places", style = MaterialTheme.typography.bodySmall)
            route.places.sortedBy { it.sampleSeq }.forEach { Text("${it.name} · Point ${it.sampleSeq + 1}") }
        }
    }
}
