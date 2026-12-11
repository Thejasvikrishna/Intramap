package com.intramap.ui.map

import android.content.Context
import android.content.Intent

private fun share(context: Context, subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(send, subject).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    context.startActivity(chooser)
}

/** Opens the system share sheet with a short description of a place. */
fun shareDestination(context: Context, buildingName: String, placeName: String, floorName: String) {
    share(
        context, "Share place",
        "$placeName ($floorName) in $buildingName. Open IntraMap and search for \"$placeName\" to get directions."
    )
}

/** Lets the user send a note about a wrong or outdated place to the map owners through any app. */
fun reportPlaceIssue(context: Context, buildingName: String, placeName: String, floorName: String) {
    share(
        context, "IntraMap place report",
        "IntraMap place report\nBuilding: $buildingName\nPlace: $placeName\nFloor: $floorName\nWhat is wrong: "
    )
}

/** Shares plain text such as a research session summary. */
fun shareText(context: Context, subject: String, text: String) = share(context, subject, text)
