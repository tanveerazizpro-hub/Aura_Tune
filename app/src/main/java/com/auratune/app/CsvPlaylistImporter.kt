package com.auratune.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.util.zip.ZipInputStream

data class CsvTrackEntry(
    val title: String,
    val artist: String
)

data class ImportedPlaylistCsv(
    val name: String,
    val tracks: List<CsvTrackEntry>
)

object CsvPlaylistImporter {

    fun importFromUri(context: Context, uri: Uri): List<ImportedPlaylistCsv> {
        val displayName = getRawFileName(context, uri)
        val isZip = displayName.lowercase().endsWith(".zip") ||
            context.contentResolver.getType(uri)?.contains("zip") == true

        return if (isZip) {
            parseZip(context, uri)
        } else {
            val playlistName = cleanPlaylistName(displayName)
            val tracks = context.contentResolver.openInputStream(uri)
                ?.bufferedReader()
                ?.use { parseCsvText(it.readText()) }
                .orEmpty()
            if (tracks.isEmpty()) emptyList() else listOf(ImportedPlaylistCsv(playlistName, tracks))
        }
    }

    private fun parseZip(context: Context, uri: Uri): List<ImportedPlaylistCsv> {
        val playlists = mutableListOf<ImportedPlaylistCsv>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input.buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val entryName = entry.name.substringAfterLast('/')
                    if (!entry.isDirectory &&
                        entryName.lowercase().endsWith(".csv") &&
                        !entryName.equals("saved_albums.csv", ignoreCase = true)
                    ) {
                        val csvText = zip.bufferedReader().readText()
                        val tracks = parseCsvText(csvText)
                        if (tracks.isNotEmpty()) {
                            playlists.add(ImportedPlaylistCsv(cleanPlaylistName(entryName), tracks))
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        return playlists
    }

    private fun getRawFileName(context: Context, uri: Uri): String {
        var name = "Imported Playlist"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                val raw = cursor.getString(idx).orEmpty()
                if (raw.isNotBlank()) name = raw
            }
        }
        return name
    }

    private fun cleanPlaylistName(raw: String): String {
        return raw
            .removeSuffix(".csv")
            .removeSuffix(".CSV")
            .removeSuffix(".zip")
            .replace("_", " ")
            .replace("|||", " ")
            .replace(";;;", " ")
            .replace(":::", " ")
            .replace("###", " ")
            .trim()
            .ifBlank { "Imported Playlist" }
    }

    private fun parseCsvText(text: String): List<CsvTrackEntry> {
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
