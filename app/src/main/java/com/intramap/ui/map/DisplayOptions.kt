package com.intramap.ui.map

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.intramap.research.exportResearchFiles
import com.intramap.research.researchFileCount
import com.intramap.ui.theme.AccessibilityPrefs

/** Display switches and research file export for the Tools sheet. Display changes apply immediately. */
@Composable
fun DisplayOptionButtons() {
    val context = LocalContext.current
    TextButton(onClick = { AccessibilityPrefs.updateHighContrast(context, !AccessibilityPrefs.highContrast) }) {
        Text(if (AccessibilityPrefs.highContrast) "High contrast: on" else "High contrast: off")
    }
    TextButton(onClick = { AccessibilityPrefs.updateLargeText(context, !AccessibilityPrefs.largeText) }) {
        Text(if (AccessibilityPrefs.largeText) "Large text: on" else "Large text: off")
    }
    val saved = researchFileCount(context)
    TextButton(enabled = saved > 0, onClick = { exportResearchFiles(context) }) {
        Text(if (saved > 0) "Export research files ($saved saved)" else "Export research files (none saved yet)")
    }
}
