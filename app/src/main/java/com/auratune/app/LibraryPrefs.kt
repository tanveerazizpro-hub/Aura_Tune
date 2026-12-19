package com.auratune.app

import android.content.Context

class LibraryPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("auratune_library", Context.MODE_PRIVATE)

    fun loadFavorites(): Set<Long> {
        val raw = prefs.getString(KEY_FAVORITES, "") ?: ""
        return raw.split(",")
            .mapNotNull { it.toLongOrNull() }
            .toSet()
    }

    fun saveFavorites(ids: Set<Long>) {
        prefs.edit().putString(KEY_FAVORITES, ids.joinToString(",")).apply()
    }

    fun loadRecent(): List<Long> {
        val raw = prefs.getString(KEY_RECENT, "") ?: ""
        return raw.split(",")
            .mapNotNull { it.toLongOrNull() }
    }

    fun saveRecent(ids: List<Long>) {
        prefs.edit().putString(KEY_RECENT, ids.take(MAX_RECENT).joinToString(",")).apply()
    }

    fun loadPlaylists(): Map<String, Set<Long>> {
        val raw = prefs.getString(KEY_PLAYLISTS, "") ?: ""
        if (raw.isBlank()) return emptyMap()
        val result = linkedMapOf<String, Set<Long>>()
        raw.split(";").forEach { entry ->
            val parts = entry.split("|", limit = 2)
            val name = parts.getOrNull(0)?.trim().orEmpty()
            if (name.isNotEmpty()) {
                val ids = parts.getOrNull(1)
                    ?.split(",")
                    ?.mapNotNull { it.toLongOrNull() }
                    ?.toSet()
                    ?: emptySet()
                result[name] = ids
            }
        }
        return result
    }

    fun savePlaylists(playlists: Map<String, Set<Long>>) {
        val encoded = playlists.entries.joinToString(";") { (name, ids) ->
            val safeName = name.replace(";", " ").replace("|", " ").trim()
            "$safeName|${ids.joinToString(",")}"
        }
        prefs.edit().putString(KEY_PLAYLISTS, encoded).apply()
    }

    private companion object {
        const val KEY_FAVORITES = "favorite_ids"
        const val KEY_RECENT = "recent_ids"
        const val KEY_PLAYLISTS = "playlists_data"
        const val MAX_RECENT = 25
    }
}
