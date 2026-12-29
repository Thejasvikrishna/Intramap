package com.intramap.data.repository

import com.intramap.data.model.PublishedMap
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Persists published maps in app-private storage for offline access. */
class OfflineMapCache(
    private val directory: File,
    private val json: Json
) {
    fun load(): List<PublishedMap> {
        if (!directory.exists()) return emptyList()

        return directory.listFiles()
            .orEmpty()
            .filter { it.isFile && it.extension == "json" }
            .mapNotNull { file ->
                runCatching {
                    json.decodeFromString<PublishedMap>(file.readText())
                }.getOrNull()
            }
    }

    fun save(maps: List<PublishedMap>) {
        directory.mkdirs()

        val validFileNames = maps.map { fileName(it) }.toSet()

        directory.listFiles()
            .orEmpty()
            .filter { it.isFile && it.extension == "json" && it.name !in validFileNames }
            .forEach { it.delete() }

        maps.forEach { map ->
            runCatching {
                // Write beside the target and rename, so an interrupted write keeps the old map.
                val target = File(directory, fileName(map))
                val pending = File(directory, "${target.name}.pending")
                pending.writeText(json.encodeToString(PublishedMap.serializer(), map))
                Files.move(pending.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            }
        }
    }

    /** Building keys come from the server, so they must not be able to name another path. */
    private fun fileName(map: PublishedMap) =
        map.building.buildingId.replace(Regex("[^A-Za-z0-9._-]")) { "%%%04x".format(it.value[0].code) } + ".json"

    fun clear() {
        directory.listFiles()
            .orEmpty()
            .forEach { it.delete() }
    }
}
