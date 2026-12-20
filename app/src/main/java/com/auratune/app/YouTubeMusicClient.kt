package com.auratune.app

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.pages.SearchFilter
import com.metrolist.innertubex.pages.SongItem
import com.metrolist.innertubex.pages.searchPage
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class YtSong(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val thumbnailUrl: String?
)

object YouTubeMusicClient {
    private val httpClient by lazy {
        HttpClient(OkHttp)
    }

    private val client by lazy {
        InnerTube(httpClient = httpClient)
    }

    suspend fun searchSongs(query: String): List<YtSong> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext emptyList()

        val page = client.searchPage(cleanQuery, SearchFilter.SONGS)
        page.items
            .filterIsInstance<SongItem>()
            .map { item ->
                val artistText = item.artists
                    .mapNotNull { it.name.takeIf { name -> name.isNotBlank() } }
                    .joinToString(", ")
                    .ifBlank { "Unknown Artist" }

                YtSong(
                    id = item.id,
                    title = item.title.ifBlank { "Unknown Title" },
                    artist = artistText,
                    durationMs = (item.durationSeconds?.toLong() ?: 0L) * 1000L,
                    thumbnailUrl = item.thumbnail
                )
            }
    }
}
