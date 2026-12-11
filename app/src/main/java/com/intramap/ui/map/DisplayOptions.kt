package com.intramap.ui.map

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.intramap.ui.theme.AccessibilityPrefs

/** Two switches for the display options. Changes apply to the whole app immediately. */
@Composable
fun DisplayOptionButtons() {
    val context = LocalContext.current
    TextButton(onClick = { AccessibilityPrefs.updateHighContrast(context, !AccessibilityPrefs.highContrast) }) {
        Text(if (AccessibilityPrefs.highContrast) "High contrast: on" else "High contrast: off")
    }
    TextButton(onClick = { AccessibilityPrefs.updateLargeText(context, !AccessibilityPrefs.largeText) }) {
        Text(if (AccessibilityPrefs.largeText) "Large text: on" else "Large text: off")
    }
}
