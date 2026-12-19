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

    private companion object {
        const val KEY_FAVORITES = "favorite_ids"
        const val KEY_RECENT = "recent_ids"
        const val MAX_RECENT = 25
    }
}
