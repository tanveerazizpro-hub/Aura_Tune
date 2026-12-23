package com.auratune.app

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.models.YouTubeClient
import com.metrolist.innertubex.pages.SearchFilter
import com.metrolist.innertubex.pages.SongItem
import com.metrolist.innertubex.pages.searchPage
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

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

private data class CachedStream(
    val stream: YtStream,
    val cachedAtMs: Long
)

object StreamHeaders {
    @Volatile
    var currentHeaders: Map<String, String> = emptyMap()
}

object YouTubeMusicClient {
    private const val STREAM_CACHE_TTL_MS = 2 * 60 * 60 * 1000L // 2 hours
    private val streamCache = ConcurrentHashMap<String, CachedStream>()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<YtStream?>>()

    private val httpClient by lazy {
        HttpClient(OkHttp) {
            engine {
                config {
                    connectTimeout(6, TimeUnit.SECONDS)
                    readTimeout(8, TimeUnit.SECONDS)
                }
            }
        }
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

    suspend fun searchVideos(query: String): List<YtSong> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext emptyList()

        val rawJson = client.search(
            client = YouTubeClient.WEB,
            query = cleanQuery
        ).bodyAsText()

        val root = JSONObject(rawJson)
        val results = mutableListOf<YtSong>()
        val seenIds = mutableSetOf<String>()
        collectVideoRenderers(root, results, seenIds)
        results
    }

    private fun collectVideoRenderers(
        node: Any?,
        out: MutableList<YtSong>,
        seenIds: MutableSet<String>
    ) {
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("videoRenderer")
                if (renderer != null) {
                    parseVideoRenderer(renderer)?.let { video ->
                        if (seenIds.add(video.id)) {
                            out.add(video)
                        }
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    collectVideoRenderers(node.opt(key), out, seenIds)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectVideoRenderers(node.opt(i), out, seenIds)
                }
            }
        }
    }

    private fun parseVideoRenderer(renderer: JSONObject): YtSong? {
        val videoId = renderer.optString("videoId").takeIf { it.isNotBlank() } ?: return null
        val title = extractText(renderer.optJSONObject("title")).ifBlank { "Unknown Title" }
        val channel = extractText(renderer.optJSONObject("ownerText"))
            .ifBlank { extractText(renderer.optJSONObject("longBylineText")) }
            .ifBlank { extractText(renderer.optJSONObject("shortBylineText")) }
            .ifBlank { "Unknown Artist" }
        val durationText = extractText(renderer.optJSONObject("lengthText"))
        val durationMs = parseDurationMs(durationText)
        val thumbs = renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val thumbnailUrl = if (thumbs != null && thumbs.length() > 0) {
            thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")
                ?.takeIf { it.isNotBlank() }
        } else {
            "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        }

        return YtSong(
            id = videoId,
            title = title,
            artist = channel,
            durationMs = durationMs,
            thumbnailUrl = thumbnailUrl
        )
    }

    private fun extractText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText")
        if (simple.isNotBlank()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            val part = runs.optJSONObject(i)?.optString("text").orEmpty()
            sb.append(part)
        }
        return sb.toString().trim()
    }

    private fun parseDurationMs(text: String): Long {
        if (text.isBlank()) return 0L
        val parts = text.trim().split(":").mapNotNull { it.toLongOrNull() }
        if (parts.isEmpty()) return 0L
        var seconds = 0L
        for (part in parts) {
            seconds = seconds * 60L + part
        }
        return seconds * 1000L
    }

    fun invalidateStreamCache(videoId: String) {
        streamCache.remove(videoId)
    }

    suspend fun prefetchStream(videoId: String) {
        val now = System.currentTimeMillis()
        val cached = streamCache[videoId]
        if (cached != null && now - cached.cachedAtMs < STREAM_CACHE_TTL_MS) return
        if (inFlight.containsKey(videoId)) return
        resolveStream(videoId)
    }

    suspend fun resolveStream(
        videoId: String,
        forceRefresh: Boolean = false
    ): YtStream? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val cached = streamCache[videoId]
            if (cached != null && now - cached.cachedAtMs < STREAM_CACHE_TTL_MS) {
                return@withContext cached.stream
            }
            inFlight[videoId]?.let { existing ->
                return@withContext existing.await()
            }
        }

        val deferred = CompletableDeferred<YtStream?>()
        val prev = inFlight.putIfAbsent(videoId, deferred)
        if (prev != null && !forceRefresh) {
            return@withContext prev.await()
        }

        try {
            // Try the broadest non-SABR hints first to succeed in a single round-trip
            val attempts = listOf(
                ContentHints(wantVideo = false)
                    .withStreamCapabilities(allowHls = true, allowSabr = false, allowProgressive = true),
                ContentHints(wantVideo = false)
                    .withStreamCapabilities(allowHls = false, allowSabr = false)
            )

            var resolved: YtStream? = null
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
                    resolved = YtStream(
                        audioUrl = stream.audioUrl,
                        headers = stream.headers
                    )
                    streamCache[videoId] = CachedStream(resolved, System.currentTimeMillis())
                    break
                }
            }
            deferred.complete(resolved)
            resolved
        } catch (e: Exception) {
            deferred.complete(null)
            null
        } finally {
            inFlight.remove(videoId, deferred)
        }
    }
}
