package com.intramap.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Display options chosen in the app, kept on the device and applied to the whole theme. */
object AccessibilityPrefs {
    var highContrast by mutableStateOf(false)
        private set
    var largeText by mutableStateOf(false)
        private set

    private const val FILE = "accessibility_prefs"

    fun load(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        highContrast = prefs.getBoolean("high_contrast", false)
        largeText = prefs.getBoolean("large_text", false)
    }

    fun updateHighContrast(context: Context, value: Boolean) {
        highContrast = value
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("high_contrast", value).apply()
    }

    fun updateLargeText(context: Context, value: Boolean) {
        largeText = value
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("large_text", value).apply()
    }
}
