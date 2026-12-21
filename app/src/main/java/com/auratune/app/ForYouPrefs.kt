package com.auratune.app

import android.content.Context

class ForYouPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("auratune_for_you", Context.MODE_PRIVATE)

    private val keyHistory = "online_history"
    private val keySeedQueries = "seed_queries"
    private val keyOnlineFavorites = "online_favorites"
    private val keyOnlinePlaylists = "online_playlists"

    private fun clean(value: String): String {
        return value
            .replace("|||", " ")
            .replace(";;;", " ")
            .replace(":::", " ")
            .replace("###", " ")
            .trim()
    }

    private fun encodeSong(song: YtSong): String {
        return listOf(
            clean(song.id),
            clean(song.title),
            clean(song.artist),
            song.durationMs.toString(),
            clean(song.thumbnailUrl.orEmpty())
        ).joinToString("|||")
    }

    private fun decodeSong(raw: String): YtSong? {
        val parts = raw.split("|||")
        if (parts.size < 5) return null
        val id = parts[0].takeIf { it.isNotBlank() } ?: return null
        return YtSong(
            id = id,
            title = parts[1].ifBlank { "Unknown Title" },
            artist = parts[2].ifBlank { "Unknown Artist" },
            durationMs = parts[3].toLongOrNull() ?: 0L,
            thumbnailUrl = parts[4].takeIf { it.isNotBlank() }
        )
    }

    fun recordOnlinePlay(song: YtSong) {
        val current = loadOnlineHistory().filterNot { it.id == song.id }
        val updated = (listOf(song) + current).take(12)
        val encoded = updated.joinToString(";;;") { encodeSong(it) }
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
        return raw.split(";;;").mapNotNull { decodeSong(it) }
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

    fun loadOnlineFavorites(): List<YtSong> {
        val raw = prefs.getString(keyOnlineFavorites, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(";;;").mapNotNull { decodeSong(it) }
    }

    fun saveOnlineFavorites(favorites: List<YtSong>) {
        val encoded = favorites.joinToString(";;;") { encodeSong(it) }
        prefs.edit().putString(keyOnlineFavorites, encoded).apply()
    }

    fun loadOnlinePlaylists(): LinkedHashMap<String, List<YtSong>> {
        val result = LinkedHashMap<String, List<YtSong>>()
        val raw = prefs.getString(keyOnlinePlaylists, null).orEmpty()
        if (raw.isBlank()) return result

        raw.split("###").forEach { entry ->
            val nameAndSongs = entry.split(":::", limit = 2)
            val name = nameAndSongs.getOrNull(0)?.trim().orEmpty()
            if (name.isBlank()) return@forEach
            val songsRaw = nameAndSongs.getOrNull(1).orEmpty()
            val songs = if (songsRaw.isBlank()) {
                emptyList()
            } else {
                songsRaw.split(";;;").mapNotNull { decodeSong(it) }
            }
            result[name] = songs
        }
        return result
    }

    fun saveOnlinePlaylists(playlists: Map<String, List<YtSong>>) {
        val encoded = playlists.entries.joinToString("###") { (name, songs) ->
            val cleanName = clean(name)
            val songsEncoded = songs.joinToString(";;;") { encodeSong(it) }
            "$cleanName:::$songsEncoded"
        }
        prefs.edit().putString(keyOnlinePlaylists, encoded).apply()
    }
}
