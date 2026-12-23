package com.auratune.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

data class CsvTrackEntry(
    val title: String,
    val artist: String
)

object CsvPlaylistImporter {

    fun getFileName(context: Context, uri: Uri): String {
        var name = "Imported Playlist"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                val raw = cursor.getString(idx).orEmpty()
                if (raw.isNotBlank()) {
                    name = raw.removeSuffix(".csv").replace("_", " ").trim()
                }
            }
        }
        return name.ifBlank { "Imported Playlist" }
    }

    fun parseExportifyCsv(context: Context, uri: Uri): List<CsvTrackEntry> {
        val text = context.contentResolver.openInputStream(uri)
            ?.bufferedReader()
            ?.use { it.readText() }
            ?: return emptyList()

        val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.size < 2) return emptyList()

        val headers = splitCsvLine(lines[0]).map { it.trim().removePrefix("\uFEFF").lowercase() }
        val titleIdx = headers.indexOfFirst { it == "track name" || it == "title" || it == "song" }
        val artistIdx = headers.indexOfFirst { it.startsWith("artist name") || it == "artist" }

        if (titleIdx < 0) return emptyList()

        return lines.drop(1).mapNotNull { line ->
            val cols = splitCsvLine(line)
            val title = cols.getOrNull(titleIdx)?.trim().orEmpty()
            val artist = if (artistIdx >= 0) {
                cols.getOrNull(artistIdx)?.trim()?.replace(";", ", ").orEmpty()
            } else ""
            if (title.isBlank()) null else CsvTrackEntry(title, artist)
        }
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }
}
