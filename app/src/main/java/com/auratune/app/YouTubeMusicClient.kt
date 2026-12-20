package com.auratune.app

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.YtConfigParserImpl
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

data class YtStream(
    val audioUrl: String,
    val headers: Map<String, String>
)

data class YtVideoStream(
    val audioUrl: String,
    val videoUrl: String?,
    val headers: Map<String, String>
)

object StreamHeaders {
    @Volatile
    var currentHeaders: Map<String, String> = emptyMap()
}

object YouTubeMusicClient {
    private val httpClient by lazy {
        HttpClient(OkHttp)
    }

    private val client by lazy {
        InnerTube(httpClient = httpClient)
    }

    private val configStore by lazy {
        RemotePlayerConfigStore(
            httpClient = httpClient,
            repository = PlayerConfigRepository.disabled()
        )
    }

    private val cipherService by lazy {
        YouTubeCipherService(httpClient, configStore)
    }

    private val extractor by lazy {
        InnerTubeExtractor(
            configParser = YtConfigParserImpl(
                httpClient,
                client,
                configStore,
                cipherService = cipherService
            ),
            cipherService = cipherService,
            innerTube = client
        )
    }

    private val videoIdRegex = Regex(
        """(?:v=|youtu\.be/|shorts/|embed/)([A-Za-z0-9_-]{11})"""
    )
    private val rawIdRegex = Regex("""^[A-Za-z0-9_-]{11}$""")

    fun extractVideoId(input: String): String? {
        val trimmed = input.trim()
        if (rawIdRegex.matches(trimmed)) return trimmed
        return videoIdRegex.find(trimmed)?.groupValues?.getOrNull(1)
    }

    suspend fun searchSongs(query: String): List<YtSong> =
        searchByFilter(query, SearchFilter.SONGS)

    suspend fun searchVideos(query: String): List<YtSong> =
        searchByFilter(query, SearchFilter.VIDEOS)

    private suspend fun searchByFilter(
        query: String,
        filter: SearchFilter
    ): List<YtSong> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext emptyList()

        val page = client.searchPage(cleanQuery, filter)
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

    suspend fun resolveStream(videoId: String): YtStream? = withContext(Dispatchers.IO) {
        val attempts = listOf(
            ContentHints(wantVideo = false)
                .withStreamCapabilities(allowHls = false, allowSabr = false),
            ContentHints(wantVideo = false)
                .withStreamCapabilities(allowHls = true, allowSabr = false),
            ContentHints(wantVideo = false)
                .withStreamCapabilities(allowHls = true, allowSabr = false, allowProgressive = true)
        )

        for (hints in attempts) {
            val stream = try {
                extractor.extract(
                    videoId = videoId,
                    hints = hints,
                    audioQuality = AudioQuality.HIGH
                )
            } catch (_: Exception) {
                null
            }
            if (stream != null && !stream.audioUrl.startsWith("sabr://", ignoreCase = true)) {
                return@withContext YtStream(
                    audioUrl = stream.audioUrl,
                    headers = stream.headers
                )
            }
        }
        null
    }

    suspend fun resolveVideoStream(videoId: String): YtVideoStream? = withContext(Dispatchers.IO) {
        val attempts = listOf(
            ContentHints(wantVideo = true)
                .withStreamCapabilities(allowHls = false, allowSabr = false),
            ContentHints(wantVideo = true)
                .withStreamCapabilities(allowHls = true, allowSabr = false),
            ContentHints(wantVideo = false)
                .withStreamCapabilities(allowHls = false, allowSabr = false, allowProgressive = true)
        )

        for (hints in attempts) {
            val stream = try {
                extractor.extract(
                    videoId = videoId,
                    hints = hints,
                    audioQuality = AudioQuality.HIGH
                )
            } catch (_: Exception) {
                null
            }
            if (stream != null &&
                !stream.audioUrl.startsWith("sabr://", ignoreCase = true) &&
                stream.videoUrl?.startsWith("sabr://", ignoreCase = true) != true
            ) {
                return@withContext YtVideoStream(
                    audioUrl = stream.audioUrl,
                    videoUrl = stream.videoUrl,
                    headers = stream.headers
                )
            }
        }
        null
    }
}
