package com.intramap.data.local

import android.content.Context

/** On-device favourites and recent destinations, kept per building. Nothing is sent to a server. */
class DestinationPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("destination_prefs", Context.MODE_PRIVATE)

    fun favourites(buildingId: String): List<String> = read("fav_$buildingId")

    fun recents(buildingId: String): List<String> = read("recent_$buildingId")

    fun toggleFavourite(buildingId: String, selectionId: String): List<String> {
        val current = favourites(buildingId)
        val updated = if (selectionId in current) current - selectionId else listOf(selectionId) + current
        write("fav_$buildingId", updated)
        return updated
    }

    fun addRecent(buildingId: String, selectionId: String): List<String> {
        val updated = (listOf(selectionId) + recents(buildingId).filter { it != selectionId }).take(MAX_RECENTS)
        write("recent_$buildingId", updated)
        return updated
    }

    private fun read(key: String): List<String> =
        prefs.getString(key, "").orEmpty().split(SEPARATOR).filter { it.isNotBlank() }

    private fun write(key: String, values: List<String>) {
        prefs.edit().putString(key, values.joinToString(SEPARATOR)).apply()
    }

    private companion object {
        const val SEPARATOR = "\u001F"
        const val MAX_RECENTS = 8
    }
}
