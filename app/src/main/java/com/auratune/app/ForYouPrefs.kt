package com.auratune.app

import android.content.Context

class ForYouPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("auratune_for_you", Context.MODE_PRIVATE)

    private val keyHistory = "online_history"
    private val keySeedQueries = "seed_queries"

    private fun clean(value: String): String {
        return value.replace("|||", " ").replace(";;;", " ").trim()
    }

    fun recordOnlinePlay(song: YtSong) {
        val current = loadOnlineHistory().filterNot { it.id == song.id }
        val updated = (listOf(song) + current).take(12)
        val encoded = updated.joinToString(";;;") { item ->
            listOf(
                clean(item.id),
                clean(item.title),
                clean(item.artist),
                item.durationMs.toString(),
                clean(item.thumbnailUrl.orEmpty())
            ).joinToString("|||")
        }
        prefs.edit().putString(keyHistory, encoded).apply()

        val artistSeed = song.artist.split(",").firstOrNull()?.trim().orEmpty()
        if (artistSeed.isNotBlank() &&
            !artistSeed.equals("Unknown Artist", ignoreCase = true) &&
            !artistSeed.equals("Online", ignoreCase = true)
        ) {
            recordSeedQuery("$artistSeed mix")
        }
    }

    fun loadOnlineHistory(): List<YtSong> {
        val raw = prefs.getString(keyHistory, null).orEmpty()
        if (raw.isBlank()) return emptyList()

        return raw.split(";;;").mapNotNull { entry ->
            val parts = entry.split("|||")
            if (parts.size < 5) return@mapNotNull null
            val id = parts[0].takeIf { it.isNotBlank() } ?: return@mapNotNull null
            YtSong(
                id = id,
                title = parts[1].ifBlank { "Unknown Title" },
                artist = parts[2].ifBlank { "Unknown Artist" },
                durationMs = parts[3].toLongOrNull() ?: 0L,
                thumbnailUrl = parts[4].takeIf { it.isNotBlank() }
            )
        }
    }

    fun recordSeedQuery(rawQuery: String) {
        val cleaned = clean(rawQuery)
        if (cleaned.length < 2) return
        val current = loadSeedQueries().filterNot { it.equals(cleaned, ignoreCase = true) }
        val updated = (listOf(cleaned) + current).take(8)
        prefs.edit().putString(keySeedQueries, updated.joinToString(";;;")).apply()
    }

    fun loadSeedQueries(): List<String> {
        val raw = prefs.getString(keySeedQueries, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(";;;").map { it.trim() }.filter { it.isNotBlank() }
    }
}
