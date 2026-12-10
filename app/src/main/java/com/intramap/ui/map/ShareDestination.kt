package com.intramap.ui.map

import android.content.Context
import android.content.Intent

/** Opens the system share sheet with a short description of a place. */
fun shareDestination(context: Context, buildingName: String, placeName: String, floorName: String) {
    val text = "$placeName ($floorName) in $buildingName. Open IntraMap and search for \"$placeName\" to get directions."
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(send, "Share place").apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    context.startActivity(chooser)
}
