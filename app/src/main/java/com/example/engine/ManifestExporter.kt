package com.example.engine

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class ManifestEntry(
    val origFileName: String,
    val driveFileId: String? = null,
    val hash12: String,
    val dateTimeOriginal: String? = null,
    val subSecTimeOriginal: String? = null,
    val nameCollision: Boolean = false,
    val status: String
)

object ManifestExporter {

    /**
     * Marks nameCollision=true whenever multiple distinct hash12 entries share the same
     * origFileName in a session, and sorts strictly ascending by dateTimeOriginal then
     * subSecTimeOriginal (never alphabetically by filename).
     */
    fun sortAndMarkCollisions(entries: List<ManifestEntry>): List<ManifestEntry> {
        val hashesByName = entries
            .groupBy { it.origFileName.lowercase(Locale.ROOT) }
            .mapValues { (_, group) -> group.map { it.hash12 }.filter { it.isNotBlank() }.toSet().size }

        return entries
            .map { entry ->
                val distinctCount = hashesByName[entry.origFileName.lowercase(Locale.ROOT)] ?: 1
                entry.copy(nameCollision = entry.nameCollision || distinctCount > 1)
            }
            .sortedWith(
                compareBy<ManifestEntry>(
                    { FormatUtils.parseExifDateTime(it.dateTimeOriginal) ?: Long.MAX_VALUE },
                    { subSecSortValue(it.subSecTimeOriginal) },
                    { it.dateTimeOriginal.orEmpty() },
                    { it.hash12 }
                )
            )
    }

    fun toJsonString(entries: List<ManifestEntry>, sessionId: String? = null): String {
        val ordered = sortAndMarkCollisions(entries)
        val arr = JSONArray()
        ordered.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("origFileName", entry.origFileName)
                    put("driveFileId", entry.driveFileId ?: JSONObject.NULL)
                    put("hash12", entry.hash12)
                    put("dateTimeOriginal", entry.dateTimeOriginal ?: "")
                    put("subSecTimeOriginal", entry.subSecTimeOriginal ?: "")
                    put("nameCollision", entry.nameCollision)
                    put("status", entry.status)
                }
            )
        }
        return JSONObject().apply {
            if (!sessionId.isNullOrBlank()) put("sessionId", sessionId)
            put("totalFiles", ordered.size)
            put("files", arr)
        }.toString(2)
    }

    fun toCsvString(entries: List<ManifestEntry>): String {
        val ordered = sortAndMarkCollisions(entries)
        return buildString {
            appendLine("origFileName,driveFileId,hash12,dateTimeOriginal,subSecTimeOriginal,nameCollision,status")
            ordered.forEach { entry ->
                append(escapeCsv(entry.origFileName)).append(',')
                append(escapeCsv(entry.driveFileId.orEmpty())).append(',')
                append(escapeCsv(entry.hash12)).append(',')
                append(escapeCsv(entry.dateTimeOriginal.orEmpty())).append(',')
                append(escapeCsv(entry.subSecTimeOriginal.orEmpty())).append(',')
                append(entry.nameCollision).append(',')
                append(escapeCsv(entry.status))
                append('\n')
            }
        }
    }

    fun writeSessionManifestFiles(
        sessionDir: File,
        entries: List<ManifestEntry>,
        sessionId: String
    ): Pair<File, File> {
        if (!sessionDir.exists()) sessionDir.mkdirs()
        val jsonFile = File(sessionDir, "manifest.json")
        val csvFile = File(sessionDir, "manifest.csv")
        jsonFile.writeText(toJsonString(entries, sessionId), Charsets.UTF_8)
        csvFile.writeText(toCsvString(entries), Charsets.UTF_8)
        return jsonFile to csvFile
    }

    private fun subSecSortValue(raw: String?): Int {
        return raw
            ?.filter { it.isDigit() }
            ?.take(3)
            ?.padEnd(3, '0')
            ?.toIntOrNull() ?: 0
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        if (!needsQuotes) return value
        return "\"${value.replace("\"", "\"\"")}\""
    }
}
