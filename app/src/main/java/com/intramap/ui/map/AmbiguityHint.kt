package com.intramap.ui.map

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.intramap.localization.ambiguity.AmbiguityReport
import com.intramap.localization.ambiguity.ObservationPlan

/** Tells the user the position estimate has split, and suggests which mapped sign to scan to settle it. */
@Composable
fun AmbiguityHint(report: AmbiguityReport, plan: ObservationPlan?, enabled: Boolean, onScan: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text("Location unclear", style = MaterialTheme.typography.titleSmall)
            val shares = report.hypotheses.joinToString(" / ") { "%.0f%%".format(it.mass * 100) }
            Text(
                "The estimate is split between ${report.hypotheses.size} places about %.0f m apart ($shares of the estimate).".format(report.separationM),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                if (plan != null) "Scanning the sign at ${plan.landmark.name} would help most."
                else "Scan any mapped sign to confirm where you are.",
                style = MaterialTheme.typography.bodySmall
            )
            Button(enabled = enabled, onClick = onScan) { Text("Scan a sign") }
        }
    }
}
