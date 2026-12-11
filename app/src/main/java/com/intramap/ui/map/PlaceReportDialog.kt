package com.intramap.ui.map

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.intramap.data.supabase.PlaceReportSource
import com.intramap.data.supabase.SupabaseClientFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Lets a visitor describe a problem with a place. Falls back to the share sheet when Supabase is not configured. */
@Composable
fun PlaceReportDialog(
    buildingKey: String,
    buildingName: String,
    nodeKey: String,
    placeName: String,
    floorName: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!sending) onDismiss() },
        title = { Text(if (sent) "Report sent" else "Report a problem") },
        text = {
            Column {
                if (sent) {
                    Text("Thank you. The map editors will see your note about $placeName.")
                } else {
                    Text("$placeName \u00b7 $floorName", style = MaterialTheme.typography.labelLarge)
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it.take(1000) },
                        label = { Text("What is wrong?") },
                        enabled = !sending,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Your note is sent to the map editors. It does not include your location.", style = MaterialTheme.typography.bodySmall)
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            }
        },
        confirmButton = {
            if (sent) {
                TextButton(onClick = onDismiss) { Text("Done") }
            } else {
                TextButton(enabled = !sending && message.isNotBlank(), onClick = {
                    val client = SupabaseClientFactory.client
                    if (client == null) {
                        reportPlaceIssue(context, buildingName, placeName, floorName)
                        onDismiss()
                    } else {
                        sending = true
                        error = null
                        scope.launch {
                            try {
                                PlaceReportSource(client).submit(buildingKey, nodeKey, placeName, message)
                                sent = true
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                error = "Could not send the report. Check your connection and try again."
                            } finally {
                                sending = false
                            }
                        }
                    }
                }) { Text(if (sending) "Sending\u2026" else "Send") }
            }
        },
        dismissButton = {
            if (!sent) TextButton(enabled = !sending, onClick = onDismiss) { Text("Cancel") }
        }
    )
}
