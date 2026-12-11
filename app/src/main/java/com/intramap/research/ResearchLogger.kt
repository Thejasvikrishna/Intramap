package com.intramap.research

import android.content.Context
import android.os.Build
import android.os.SystemClock
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter

/**
 * Writes one JSON object per line to a file on this phone. Nothing is uploaded.
 * Logging is off by default and only runs after the user switches it on.
 * Raw accelerometer, gyroscope and rotation data go to separate CSV files next to the session file.
 */
class ResearchLogger(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("research_prefs", Context.MODE_PRIVATE)
    private val dir = File(app.filesDir, "research")
    private var file: File? = null
    private var writer: BufferedWriter? = null
    private var startedAt = 0L
    private var sensorFileCount = 0

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(value) { prefs.edit().putBoolean("enabled", value).apply() }

    @Synchronized
    fun startSession(buildingId: String) {
        closeLocked()
        dir.mkdirs()
        val created = File(dir, "session-${System.currentTimeMillis()}.jsonl")
        file = created
        sensorFileCount = 0
        writer = BufferedWriter(FileWriter(created, true))
        startedAt = SystemClock.elapsedRealtime()
        writeLocked("session_start", listOf("building" to buildingId, "device" to Build.MODEL))
    }

    @Synchronized
    fun log(type: String, vararg fields: Pair<String, Any?>) {
        if (writer == null) return
        writeLocked(type, fields.toList())
    }

    /** A new CSV file for one tracking run, or null when no session is active. */
    @Synchronized
    fun newSensorFile(): File? {
        val session = file ?: return null
        if (writer == null) return null
        dir.mkdirs()
        sensorFileCount++
        val sensors = File(dir, "${session.nameWithoutExtension}-sensors-$sensorFileCount.csv")
        writeLocked("sensor_file", listOf("name" to sensors.name))
        return sensors
    }

    @Synchronized
    fun currentLines(): List<String> = try {
        writer?.flush()
        file?.readLines().orEmpty()
    } catch (_: Exception) {
        emptyList()
    }

    @Synchronized
    fun close() = closeLocked()

    private fun closeLocked() {
        try { writer?.close() } catch (_: Exception) {}
        writer = null
    }

    private fun writeLocked(type: String, fields: List<Pair<String, Any?>>) {
        val line = buildJsonObject {
            put("t", SystemClock.elapsedRealtime() - startedAt)
            put("type", type)
            fields.forEach { (key, value) ->
                put(key, when (value) {
                    null -> JsonNull
                    is Number -> JsonPrimitive(value)
                    is Boolean -> JsonPrimitive(value)
                    else -> JsonPrimitive(value.toString())
                })
            }
        }
        try {
            writer?.write(line.toString())
            writer?.newLine()
            writer?.flush()
        } catch (_: Exception) {
        }
    }
}
