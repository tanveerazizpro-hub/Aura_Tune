package com.auratune.app

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.random.Random

private val AuraCharcoal = Color(0xFF070908)
private val AuraCard = Color(0xFF171C18)
private val AuraNeonGreen = Color(0xFF39FF14)

private val AuraTuneColorScheme = darkColorScheme(
    primary = AuraNeonGreen,
    background = AuraCharcoal,
    surface = AuraCard,
    onPrimary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White
)

private enum class MainTab(val label: String, val icon: String) {
    FOR_YOU("For You", "✦"),
    SEARCH("Search", "⌕"),
    LIBRARY("Library", "♫")
}

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    FAVORITES("Favourites"),
    RECENT("Recent"),
    PLAYLISTS("Playlists")
}

private enum class SortOption(val label: String) {
    TITLE("Title"),
    ARTIST("Artist"),
    DURATION("Duration")
}

private enum class OnlineSubTab(val label: String) {
    MUSIC("Music"),
    CLIPS("Clips")
}

private fun timeGreeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Late night vibes"
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = AuraTuneColorScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AuraTunePlayerScreen()
                }
            }
        }
    }
}

@Composable
private fun AuraTunePlayerScreen() {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val libraryPrefs = remember { LibraryPrefs(context) }
    val forYouPrefs = remember { ForYouPrefs(context) }
    val scope = rememberCoroutineScope()
    val hazeState = rememberHazeState()

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var favoriteIds by remember { mutableStateOf(libraryPrefs.loadFavorites()) }
    var recentIds by remember { mutableStateOf(libraryPrefs.loadRecent()) }
    var playlists by remember { mutableStateOf(libraryPrefs.loadPlaylists()) }
    var selectedPlaylistName by remember { mutableStateOf<String?>(playlists.keys.firstOrNull()) }

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var songForPlaylistDialog by remember { mutableStateOf<Song?>(null) }

    // Online Favourites & Playlists state
    var onlineFavorites by remember { mutableStateOf(forYouPrefs.loadOnlineFavorites()) }
    var onlinePlaylists by remember { mutableStateOf(forYouPrefs.loadOnlinePlaylists()) }
    var selectedOnlinePlaylistName by remember {
        mutableStateOf<String?>(onlinePlaylists.keys.firstOrNull())
    }
    var showCreateOnlinePlaylistDialog by remember { mutableStateOf(false) }
    var newOnlinePlaylistName by remember { mutableStateOf("") }
    var onlineSongForPlaylistDialog by remember { mutableStateOf<YtSong?>(null) }

    // Exportify CSV / ZIP Import state
    var showCsvImportGuide by remember { mutableStateOf(false) }
    var isImportingCsv by remember { mutableStateOf(false) }
    var csvImportStatus by remember { mutableStateOf<String?>(null) }

    var activeMainTab by remember { mutableStateOf(MainTab.FOR_YOU) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var activeSort by remember { mutableStateOf(SortOption.TITLE) }

    // For You state
    var onlineHistory by remember { mutableStateOf(forYouPrefs.loadOnlineHistory()) }
    var recentSearchChips by remember { mutableStateOf(forYouPrefs.loadSeedQueries().take(5)) }
    var forYouRecommended by remember { mutableStateOf<List<YtSong>>(emptyList()) }
    var forYouDiscover by remember { mutableStateOf<List<YtSong>>(emptyList()) }
    var forYouBasisLabel by remember { mutableStateOf("Based on your listening") }
    var forYouLoading by remember { mutableStateOf(false) }
    var forYouError by remember { mutableStateOf<String?>(null) }
    var forYouLoadedOnce by remember { mutableStateOf(false) }

    // Online audio & queue state
    var onlineQuery by remember { mutableStateOf("") }
    var onlineSubTab by remember { mutableStateOf(OnlineSubTab.MUSIC) }
    var onlineResults by remember { mutableStateOf<List<YtSong>>(emptyList()) }
    var onlineLoading by remember { mutableStateOf(false) }
    var onlineResolvingId by remember { mutableStateOf<String?>(null) }
    var onlineError by remember { mutableStateOf<String?>(null) }
    var onlineStatusMessage by remember { mutableStateOf<String?>(null) }
    var activeOnlineSong by remember { mutableStateOf<Song?>(null) }
    var activeOnlineYtSong by remember { mutableStateOf<YtSong?>(null) }
    var onlineQueue by remember { mutableStateOf<List<YtSong>>(emptyList()) }
    var onlineQueueIndex by remember { mutableIntStateOf(-1) }
    var pendingAutoNext by remember { mutableStateOf(false) }
    var pendingStreamRetry by remember { mutableStateOf(false) }
    var consecutiveStreamFailures by remember { mutableIntStateOf(0) }

    // Playback modes & Sleep Timer
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableStateOf(RepeatMode.OFF) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var sleepTimerEndAtMs by remember { mutableLongStateOf(0L) }
    var sleepAtEndOfTrack by remember { mutableStateOf(false) }
    var sleepTimerRemainingSec by remember { mutableLongStateOf(0L) }

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var currentIndex by remember { mutableIntStateOf(-1) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var totalDurationMs by remember { mutableLongStateOf(0L) }
    var showFullScreen by remember { mutableStateOf(false) }

    val isOnlineActive by rememberUpdatedState(activeOnlineSong != null)
    val stopAtEndOfTrack by rememberUpdatedState(sleepAtEndOfTrack)
    val onlineFavoriteIds = remember(onlineFavorites) {
        onlineFavorites.map { it.id }.toSet()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val csvPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && !isImportingCsv) {
            scope.launch {
                isImportingCsv = true
                csvImportStatus = "Reading file..."
                try {
                    val importedPlaylists = CsvPlaylistImporter.importFromUri(context, uri)
                    if (importedPlaylists.isEmpty()) {
                        csvImportStatus = "No playlist tracks found in file."
                        return@launch
                    }

                    val updated = LinkedHashMap(onlinePlaylists)
                    var totalImportedTracks = 0
                    var lastPlaylistName: String? = null

                    importedPlaylists.forEachIndexed { pIndex, playlist ->
                        val matched = mutableListOf<YtSong>()
                        playlist.tracks.forEachIndexed { tIndex, entry ->
                            csvImportStatus = if (importedPlaylists.size > 1) {
                                "Playlist ${pIndex + 1}/${importedPlaylists.size} (${playlist.name}): ${tIndex + 1}/${playlist.tracks.size}"
                            } else {
                                "Importing ${tIndex + 1} / ${playlist.tracks.size}: ${entry.title}"
                            }
                            val query = "${entry.title} ${entry.artist}".trim()
                            val hit = try {
                                YouTubeMusicClient.searchSongs(query).firstOrNull()
                            } catch (_: Exception) {
                                null
                            }
                            if (hit != null && matched.none { it.id == hit.id }) {
                                matched.add(hit)
                            }
                        }

                        if (matched.isNotEmpty()) {
                            val existing = updated[playlist.name].orEmpty()
                            val existingIds = existing.map { it.id }.toSet()
                            updated[playlist.name] = existing + matched.filterNot { existingIds.contains(it.id) }
                            totalImportedTracks += matched.size
                            lastPlaylistName = playlist.name
                        }
                    }

                    if (totalImportedTracks > 0) {
                        onlinePlaylists = updated
                        selectedOnlinePlaylistName = lastPlaylistName
                        forYouPrefs.saveOnlinePlaylists(updated)
                        csvImportStatus = "Imported $totalImportedTracks tracks across ${importedPlaylists.size} playlist(s)."
                    } else {
                        csvImportStatus = "Could not match any tracks."
                    }
                } catch (e: Exception) {
                    csvImportStatus = "Import failed: ${e.message ?: "Unknown error"}"
                } finally {
                    isImportingCsv = false
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    DisposableEffect(context) {
        val sessionToken = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java)
        )
        val controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture.addListener(
            {
                val mediaController = controllerFuture.get()
                controller = mediaController
                if (mediaController.mediaItemCount > 0) {
                    currentIndex = mediaController.currentMediaItemIndex
                    isPlaying = mediaController.isPlaying
                    currentPositionMs = mediaController.currentPosition.coerceAtLeast(0L)
                    val dur = mediaController.duration
                    totalDurationMs = if (dur > 0L) dur else 0L
                }
            },
            ContextCompat.getMainExecutor(context)
        )

        onDispose {
            MediaController.releaseFuture(controllerFuture)
            controller = null
        }
    }

    DisposableEffect(controller) {
        val activeController = controller ?: return@DisposableEffect onDispose { }
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (activeController.mediaItemCount > 0) {
                    currentIndex = activeController.currentMediaItemIndex
                    currentPositionMs = activeController.currentPosition.coerceAtLeast(0L)
                    val dur = activeController.duration
                    totalDurationMs = if (dur > 0L) dur else 0L
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val dur = activeController.duration
                if (dur > 0L) {
                    totalDurationMs = dur
                }
                if (playbackState == Player.STATE_READY && isOnlineActive) {
                    consecutiveStreamFailures = 0
                }
                if (playbackState == Player.STATE_ENDED) {
                    if (stopAtEndOfTrack) {
                        sleepAtEndOfTrack = false
                        activeController.pause()
                    } else if (isOnlineActive) {
                        pendingAutoNext = true
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (isOnlineActive) {
                    pendingStreamRetry = true
                }
            }
        }
        activeController.addListener(listener)
        onDispose {
            activeController.removeListener(listener)
        }
    }

    LaunchedEffect(controller, isPlaying, currentIndex, activeOnlineSong) {
        val activeController = controller ?: return@LaunchedEffect
        while (isPlaying) {
            currentPositionMs = activeController.currentPosition.coerceAtLeast(0L)
            val dur = activeController.duration
            if (dur > 0L) {
                totalDurationMs = dur
            }
            delay(500L)
        }
    }

    // Sleep timer countdown
    LaunchedEffect(sleepTimerEndAtMs, controller) {
        if (sleepTimerEndAtMs <= 0L) {
            sleepTimerRemainingSec = 0L
            return@LaunchedEffect
        }
        while (sleepTimerEndAtMs > 0L) {
            val remainingMs = sleepTimerEndAtMs - System.currentTimeMillis()
            if (remainingMs <= 0L) {
                sleepTimerEndAtMs = 0L
                sleepTimerRemainingSec = 0L
                controller?.pause()
                break
            }
            sleepTimerRemainingSec = (remainingMs + 999L) / 1000L
            delay(1000L)
        }
    }

    LaunchedEffect(controller, shuffleEnabled, repeatMode, activeOnlineSong) {
        val activeController = controller ?: return@LaunchedEffect
        if (activeOnlineSong == null) {
            activeController.shuffleModeEnabled = shuffleEnabled
            activeController.repeatMode = when (repeatMode) {
                RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                RepeatMode.ALL -> Player.REPEAT_MODE_ALL
                RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            }
        } else {
            activeController.shuffleModeEnabled = false
            activeController.repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    LaunchedEffect(hasPermission, controller) {
        val activeController = controller ?: return@LaunchedEffect
        if (hasPermission) {
            val loadedSongs = loadLocalSongs(context)
            songs = loadedSongs
            if (loadedSongs.isNotEmpty() && activeController.mediaItemCount == 0 && activeOnlineSong == null) {
                val mediaItems = loadedSongs.map { song ->
                    val metadata = MediaMetadata.Builder()
                        .setTitle(song.title)
                        .setArtist(song.artist)
                        .setArtworkUri(song.albumArtUri)
                        .build()
                    MediaItem.Builder()
                        .setMediaId(song.id.toString())
                        .setUri(song.contentUri)
                        .setMediaMetadata(metadata)
                        .build()
                }
                activeController.setMediaItems(mediaItems)
                activeController.prepare()
            } else if (loadedSongs.isNotEmpty() && activeController.mediaItemCount > 0 && activeOnlineSong == null) {
                currentIndex = activeController.currentMediaItemIndex
            }
        }
    }

    fun pickPersonalSeed(): Pair<String, String> {
        val seeds = forYouPrefs.loadSeedQueries()
        if (seeds.isNotEmpty()) {
            val chosen = seeds.random()
            val label = chosen.removeSuffix(" mix").replaceFirstChar { it.uppercase() }
            return chosen to "Because you listened to $label"
        }

        val favArtist = songs
            .filter { favoriteIds.contains(it.id) }
            .map { it.artist }
            .firstOrNull {
                it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true)
            }
        if (favArtist != null) {
            return "$favArtist songs" to "Because you like $favArtist"
        }

        return "top trending songs 2026" to "Picked from trending tracks"
    }

    fun loadForYouFeed(refreshSeed: Boolean = false) {
        scope.launch {
            forYouLoading = true
            forYouError = null
            try {
                val (personalQuery, basisLabel) = if (refreshSeed || forYouRecommended.isEmpty()) {
                    pickPersonalSeed()
                } else {
                    pickPersonalSeed().first to forYouBasisLabel
                }
                forYouBasisLabel = basisLabel

                val fetched = YouTubeMusicClient.searchSongs(personalQuery).shuffled()
                val recommended = fetched.take(10)
                val recIds = recommended.map { it.id }.toSet()
                val morePicks = fetched.filterNot { recIds.contains(it.id) }
                    .ifEmpty {
                        YouTubeMusicClient.searchSongs("top trending songs 2026")
                            .filterNot { recIds.contains(it.id) }
                    }
                    .take(12)

                forYouRecommended = recommended
                forYouDiscover = morePicks
                forYouLoadedOnce = true
                if (recommended.isEmpty() && morePicks.isEmpty()) {
                    forYouError = "Could not load recommendations right now."
                }
            } catch (e: Exception) {
                forYouError = "Could not refresh feed: ${e.message ?: "Check your connection"}"
            } finally {
                forYouLoading = false
            }
        }
    }

    LaunchedEffect(activeMainTab) {
        if (activeMainTab == MainTab.FOR_YOU && !forYouLoadedOnce && !forYouLoading) {
            loadForYouFeed()
        }
    }

    fun recordRecent(songId: Long) {
        val updated = listOf(songId) + recentIds.filterNot { it == songId }
        recentIds = updated
        libraryPrefs.saveRecent(updated)
    }

    fun toggleFavorite(songId: Long) {
        val updated = if (favoriteIds.contains(songId)) {
            favoriteIds - songId
        } else {
            favoriteIds + songId
        }
        favoriteIds = updated
        libraryPrefs.saveFavorites(updated)
    }

    fun toggleOnlineFavorite(song: YtSong) {
        val updated = if (onlineFavorites.any { it.id == song.id }) {
            onlineFavorites.filterNot { it.id == song.id }
        } else {
            listOf(song) + onlineFavorites
        }
        onlineFavorites = updated
        forYouPrefs.saveOnlineFavorites(updated)
    }

    fun createPlaylist(rawName: String) {
        val cleanName = rawName.replace(";", " ").replace("|", " ").trim()
        if (cleanName.isNotEmpty() && !playlists.containsKey(cleanName)) {
            val updated = LinkedHashMap(playlists)
            updated[cleanName] = emptySet()
            playlists = updated
            selectedPlaylistName = cleanName
            libraryPrefs.savePlaylists(updated)
        }
    }

    fun deletePlaylist(name: String) {
        val updated = LinkedHashMap(playlists)
        updated.remove(name)
        playlists = updated
        selectedPlaylistName = updated.keys.firstOrNull()
        libraryPrefs.savePlaylists(updated)
    }

    fun toggleSongInPlaylist(playlistName: String, songId: Long) {
        val currentSet = playlists[playlistName] ?: return
        val updatedSet = if (currentSet.contains(songId)) {
            currentSet - songId
        } else {
            currentSet + songId
        }
        val updated = LinkedHashMap(playlists)
        updated[playlistName] = updatedSet
        playlists = updated
        libraryPrefs.savePlaylists(updated)
    }

    fun createOnlinePlaylist(rawName: String) {
        val cleanName = rawName
            .replace("|||", " ")
            .replace(";;;", " ")
            .replace(":::", " ")
            .replace("###", " ")
            .trim()
        if (cleanName.isNotEmpty() && !onlinePlaylists.containsKey(cleanName)) {
            val updated = LinkedHashMap(onlinePlaylists)
            updated[cleanName] = emptyList()
            onlinePlaylists = updated
            selectedOnlinePlaylistName = cleanName
            forYouPrefs.saveOnlinePlaylists(updated)
        }
    }

    fun deleteOnlinePlaylist(name: String) {
        val updated = LinkedHashMap(onlinePlaylists)
        updated.remove(name)
        onlinePlaylists = updated
        selectedOnlinePlaylistName = updated.keys.firstOrNull()
        forYouPrefs.saveOnlinePlaylists(updated)
    }

    fun toggleSongInOnlinePlaylist(playlistName: String, song: YtSong) {
        val currentList = onlinePlaylists[playlistName] ?: return
        val updatedList = if (currentList.any { it.id == song.id }) {
            currentList.filterNot { it.id == song.id }
        } else {
            currentList + song
        }
        val updated = LinkedHashMap(onlinePlaylists)
        updated[playlistName] = updatedList
        onlinePlaylists = updated
        forYouPrefs.saveOnlinePlaylists(updated)
    }

    fun playOnlineAudio(
        song: YtSong,
        queueSource: List<YtSong>? = null
    ) {
        val activeController = controller ?: return

        if (queueSource != null && queueSource.isNotEmpty()) {
            onlineQueue = queueSource
            val idx = queueSource.indexOfFirst { it.id == song.id }
            onlineQueueIndex = if (idx >= 0) idx else 0
        } else if (onlineQueue.isEmpty() || onlineQueue.none { it.id == song.id }) {
            onlineQueue = listOf(song)
            onlineQueueIndex = 0
        } else {
            onlineQueueIndex = onlineQueue.indexOfFirst { it.id == song.id }
        }

        scope.launch {
            onlineResolvingId = song.id
            onlineError = null
            onlineStatusMessage = "Loading \"${song.title}\"..."
            try {
                val stream = YouTubeMusicClient.resolveStream(song.id)
                if (stream == null) {
                    onlineStatusMessage = null
                    onlineError = "Could not load audio for \"${song.title}\"."
                    return@launch
                }

                StreamHeaders.currentHeaders = stream.headers

                val streamUri = Uri.parse(stream.audioUrl)
                val artUri = song.thumbnailUrl?.let { Uri.parse(it) }
                val metadata = MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setArtworkUri(artUri)
                    .build()

                val mediaItem = MediaItem.Builder()
                    .setMediaId("online:${song.id}")
                    .setUri(streamUri)
                    .setMediaMetadata(metadata)
                    .build()

                activeOnlineYtSong = song
                activeOnlineSong = Song(
                    id = -kotlin.math.abs(song.id.hashCode().toLong()),
                    title = song.title,
                    artist = song.artist,
                    durationMs = song.durationMs,
                    contentUri = streamUri,
                    albumArtUri = artUri ?: Uri.EMPTY
                )
                currentPositionMs = 0L
                totalDurationMs = song.durationMs

                forYouPrefs.recordOnlinePlay(song)
                onlineHistory = forYouPrefs.loadOnlineHistory()
                recentSearchChips = forYouPrefs.loadSeedQueries().take(5)

                activeController.setMediaItem(mediaItem)
                activeController.prepare()
                activeController.play()
                onlineStatusMessage = "Playing \"${song.title}\""
            } catch (e: Exception) {
                onlineStatusMessage = null
                onlineError = "Playback failed: ${e.message ?: "Unknown error"}"
            } finally {
                onlineResolvingId = null
            }
        }
    }

    fun playNextOnline(fromAutoEnd: Boolean = false) {
        if (onlineResolvingId != null) return
        val activeController = controller

        if (fromAutoEnd && repeatMode == RepeatMode.ONE && activeController != null) {
            activeController.seekTo(0L)
            currentPositionMs = 0L
            activeController.play()
            return
        }

        if (shuffleEnabled && onlineQueue.size > 1) {
            val candidates = onlineQueue.indices.filter { it != onlineQueueIndex }
            val randomIdx = candidates[Random.nextInt(candidates.size)]
            onlineQueueIndex = randomIdx
            playOnlineAudio(onlineQueue[randomIdx], queueSource = onlineQueue)
            return
        }

        val nextIdx = onlineQueueIndex + 1
        if (nextIdx in onlineQueue.indices) {
            onlineQueueIndex = nextIdx
            playOnlineAudio(onlineQueue[nextIdx], queueSource = onlineQueue)
            return
        }

        if (repeatMode == RepeatMode.ALL && onlineQueue.isNotEmpty()) {
            onlineQueueIndex = 0
            playOnlineAudio(onlineQueue[0], queueSource = onlineQueue)
            return
        }

        // End of queue — fetch related tracks for endless autoplay
        val current = activeOnlineSong ?: return
        scope.launch {
            onlineResolvingId = "autoplay_next"
            onlineStatusMessage = "Finding next track..."
            try {
                val seed = when {
                    current.artist.isNotBlank() &&
                        !current.artist.equals("Unknown Artist", ignoreCase = true) &&
                        !current.artist.equals("Online", ignoreCase = true) -> "${current.artist} mix"
                    current.title.isNotBlank() &&
                        !current.title.equals("Online Audio", ignoreCase = true) -> "${current.title} songs"
                    else -> "top trending songs 2026"
                }
                val fetched = YouTubeMusicClient.searchSongs(seed)
                val existingIds = onlineQueue.map { it.id }.toSet()
                val fresh = fetched.filterNot { existingIds.contains(it.id) }
                if (fresh.isNotEmpty()) {
                    val updatedQueue = onlineQueue + fresh
                    onlineQueue = updatedQueue
                    val newIndex = updatedQueue.size - fresh.size
                    onlineQueueIndex = newIndex
                    onlineResolvingId = null
                    playOnlineAudio(updatedQueue[newIndex], queueSource = updatedQueue)
                } else {
                    onlineStatusMessage = null
                }
            } catch (_: Exception) {
                onlineStatusMessage = null
            } finally {
                if (onlineResolvingId == "autoplay_next") {
                    onlineResolvingId = null
                }
            }
        }
    }

    fun playPreviousOnline() {
        if (onlineResolvingId != null) return
        val activeController = controller ?: return

        if (activeController.currentPosition > 3000L || onlineQueueIndex <= 0) {
            activeController.seekTo(0L)
            currentPositionMs = 0L
            return
        }

        val prevIdx = onlineQueueIndex - 1
        if (prevIdx in onlineQueue.indices) {
            onlineQueueIndex = prevIdx
            playOnlineAudio(onlineQueue[prevIdx], queueSource = onlineQueue)
        } else {
            activeController.seekTo(0L)
            currentPositionMs = 0L
        }
    }

    // Keep system notification / lock-screen / headset controls synced with the online queue
    SideEffect {
        OnlineQueueBridge.isOnlineActive = activeOnlineSong != null
        OnlineQueueBridge.onNext = { playNextOnline(fromAutoEnd = false) }
        OnlineQueueBridge.onPrevious = { playPreviousOnline() }
    }

    DisposableEffect(Unit) {
        onDispose {
            OnlineQueueBridge.onNext = null
            OnlineQueueBridge.onPrevious = null
        }
    }

    LaunchedEffect(pendingAutoNext) {
        if (pendingAutoNext) {
            pendingAutoNext = false
            if (activeOnlineSong != null && onlineResolvingId == null) {
                playNextOnline(fromAutoEnd = true)
            }
        }
    }

    // Single skip on ExoPlayer stream error without stalling on double-extraction
    LaunchedEffect(pendingStreamRetry) {
        if (pendingStreamRetry) {
            pendingStreamRetry = false
            if (consecutiveStreamFailures < 2 && onlineResolvingId == null) {
                consecutiveStreamFailures++
                onlineStatusMessage = "Stream error — skipping to next..."
                playNextOnline(fromAutoEnd = false)
            } else {
                onlineStatusMessage = null
                onlineError = "Playback stopped after repeated stream errors."
            }
        }
    }

    fun runOnlineSearch(queryOverride: String? = null) {
        val q = (queryOverride ?: onlineQuery).trim()
        if (q.isEmpty()) return
        if (queryOverride != null) {
            onlineQuery = q
        }
        focusManager.clearFocus()

        val directId = YouTubeMusicClient.extractVideoId(q)
        if (directId != null) {
            val single = YtSong(
                id = directId,
                title = "Online Audio",
                artist = "Online",
                durationMs = 0L,
                thumbnailUrl = "https://i.ytimg.com/vi/$directId/hqdefault.jpg"
            )
            playOnlineAudio(single, queueSource = listOf(single))
            return
        }

        forYouPrefs.recordSeedQuery(q)
        recentSearchChips = forYouPrefs.loadSeedQueries().take(5)

        scope.launch {
            onlineLoading = true
            onlineError = null
            onlineStatusMessage = null
            try {
                onlineResults = when (onlineSubTab) {
                    OnlineSubTab.MUSIC -> YouTubeMusicClient.searchSongs(q)
                    OnlineSubTab.CLIPS -> YouTubeMusicClient.searchVideos(q)
                }
                if (onlineResults.isEmpty()) {
                    onlineError = "No results found for \"$q\"."
                }
            } catch (e: Exception) {
                onlineError = "Search failed: ${e.message ?: "Unknown error"}"
                onlineResults = emptyList()
            } finally {
                onlineLoading = false
            }
        }
    }

    val displayedSongs = remember(
        songs,
        searchQuery,
        activeFilter,
        activeSort,
        favoriteIds,
        recentIds,
        playlists,
        selectedPlaylistName
    ) {
        val filteredByTab = when (activeFilter) {
            LibraryFilter.ALL -> songs
            LibraryFilter.FAVORITES -> songs.filter { favoriteIds.contains(it.id) }
            LibraryFilter.RECENT -> {
                val byId = songs.associateBy { it.id }
                recentIds.mapNotNull { byId[it] }
            }
            LibraryFilter.PLAYLISTS -> {
                val activeIds = selectedPlaylistName?.let { playlists[it] }.orEmpty()
                songs.filter { activeIds.contains(it.id) }
            }
        }

        val query = searchQuery.trim()
        val filteredBySearch = if (query.isEmpty()) {
            filteredByTab
        } else {
            filteredByTab.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.artist.contains(query, ignoreCase = true)
            }
        }

        if (activeFilter == LibraryFilter.RECENT) {
            filteredBySearch
        } else {
            when (activeSort) {
                SortOption.TITLE -> filteredBySearch.sortedBy { it.title.lowercase() }
                SortOption.ARTIST -> filteredBySearch.sortedBy { it.artist.lowercase() }
                SortOption.DURATION -> filteredBySearch.sortedByDescending { it.durationMs }
            }
        }
    }

    val filteredOnlineFavorites = remember(onlineFavorites, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) onlineFavorites
        else onlineFavorites.filter {
            it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
        }
    }

    val displayedOnlinePlaylistSongs = remember(
        onlinePlaylists,
        selectedOnlinePlaylistName,
        searchQuery
    ) {
        val list = selectedOnlinePlaylistName?.let { onlinePlaylists[it] }.orEmpty()
        val q = searchQuery.trim()
        if (q.isEmpty()) list
        else list.filter {
            it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
        }
    }

    val currentSong = activeOnlineSong ?: songs.getOrNull(currentIndex)
    val effectiveDuration = if (totalDurationMs > 0L) {
        totalDurationMs
    } else {
        currentSong?.durationMs?.coerceAtLeast(1L) ?: 1L
    }
    val currentIsFavorite = if (activeOnlineYtSong != null) {
        onlineFavoriteIds.contains(activeOnlineYtSong!!.id)
    } else {
        currentSong?.let { favoriteIds.contains(it.id) } ?: false
    }

    val sleepTimerLabel = when {
        sleepAtEndOfTrack -> "End of track"
        sleepTimerRemainingSec > 0L -> {
            val mins = sleepTimerRemainingSec / 60L
            val secs = sleepTimerRemainingSec % 60L
            String.format("%d:%02d left", mins, secs)
        }
        else -> null
    }

    val bottomScrollPadding = if (currentSong != null) 168.dp else 98.dp

    Box(modifier = Modifier.fillMaxSize()) {
        // Captured background + scrolling content layer for true Liquid Glass refraction on the floating dock
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF142E18), Color(0xFF0C1816), AuraCharcoal)
                    )
                )
        ) {
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .align(Alignment.TopEnd)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(AuraNeonGreen.copy(alpha = 0.22f), Color.Transparent)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .size(280.dp)
                    .align(Alignment.BottomStart)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF00D4FF).copy(alpha = 0.14f), Color.Transparent)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .size(260.dp)
                    .align(Alignment.BottomEnd)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(AuraNeonGreen.copy(alpha = 0.14f), Color.Transparent)
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(modifier = Modifier.height(10.dp))

                // Compact, clean header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = when (activeMainTab) {
                                MainTab.FOR_YOU -> timeGreeting()
                                MainTab.SEARCH -> "Search"
                                MainTab.LIBRARY -> "Library"
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = when (activeMainTab) {
                                MainTab.FOR_YOU -> "AuraTune"
                                MainTab.SEARCH -> "${onlineResults.size} results"
                                MainTab.LIBRARY -> when (activeFilter) {
                                    LibraryFilter.FAVORITES -> "${onlineFavorites.size} online · ${displayedSongs.size} local"
                                    LibraryFilter.PLAYLISTS -> "${onlinePlaylists.size} online · ${playlists.size} local"
                                    else -> if (hasPermission) "${displayedSongs.size} of ${songs.size} songs" else "Permission needed"
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = AuraNeonGreen.copy(alpha = 0.9f),
                            fontWeight = FontWeight.Medium
                        )
                    }

                    if (activeMainTab == MainTab.FOR_YOU) {
                        val refreshShape = RoundedCornerShape(50)
                        Text(
                            text = if (forYouLoading) "Updating..." else "↻ Refresh",
                            color = if (forYouLoading) Color.White.copy(alpha = 0.55f) else AuraNeonGreen,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .hazeGlass(
                                    input = HazeInput.Sources(hazeState),
                                    style = glossyLiquidGlassStyle(
                                        shape = refreshShape,
                                        tintColor = Color.White.copy(alpha = 0.06f)
                                    )
                                )
                                .clip(refreshShape)
                                .border(
                                    width = 0.8.dp,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.40f),
                                            Color.White.copy(alpha = 0.12f)
                                        )
                                    ),
                                    shape = refreshShape
                                )
                                .clickable(enabled = !forYouLoading) {
                                    loadForYouFeed(refreshSeed = true)
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                when (activeMainTab) {
                    MainTab.FOR_YOU -> {
                        ForYouSection(
                            history = onlineHistory,
                            basisLabel = forYouBasisLabel,
                            recommended = forYouRecommended,
                            discover = forYouDiscover,
                            favoriteIds = onlineFavoriteIds,
                            isLoading = forYouLoading,
                            errorMessage = forYouError,
                            resolvingId = onlineResolvingId,
                            bottomPadding = bottomScrollPadding,
                            onPlayTrack = { song, queue ->
                                consecutiveStreamFailures = 0
                                playOnlineAudio(song, queueSource = queue)
                            },
                            onToggleFavorite = { toggleOnlineFavorite(it) },
                            onAddToPlaylist = { onlineSongForPlaylistDialog = it },
                            onRetry = { loadForYouFeed(refreshSeed = true) }
                        )
                    }

                    MainTab.SEARCH -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OnlineSubTab.entries.forEach { tab ->
                                    AuraChip(
                                        label = tab.label,
                                        selected = onlineSubTab == tab,
                                        onClick = {
                                            if (onlineSubTab != tab) {
                                                onlineSubTab = tab
                                                if (onlineQuery.isNotBlank()) {
                                                    runOnlineSearch()
                                                }
                                            }
                                        }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = onlineQuery,
                                    onValueChange = { onlineQuery = it },
                                    placeholder = {
                                        Text(
                                            text = "Search music or paste link...",
                                            color = Color.White.copy(alpha = 0.45f)
                                        )
                                    },
                                    trailingIcon = {
                                        if (onlineQuery.isNotEmpty()) {
                                            Text(
                                                text = "✕",
                                                color = Color.White.copy(alpha = 0.7f),
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable { onlineQuery = "" }
                                                    .padding(8.dp)
                                            )
                                        }
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = { runOnlineSearch() }
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = AuraNeonGreen,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        cursorColor = AuraNeonGreen,
                                        focusedContainerColor = Color.White.copy(alpha = 0.08f),
                                        unfocusedContainerColor = Color.White.copy(alpha = 0.06f)
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = { runOnlineSearch() },
                                    enabled = !onlineLoading,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AuraNeonGreen,
                                        contentColor = Color.Black
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 15.dp)
                                ) {
                                    Text(
                                        text = "Go",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Recent search history chips
                            if (recentSearchChips.isNotEmpty() && onlineQuery.isBlank() && onlineResults.isEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Recent Searches",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.6f)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    recentSearchChips.forEach { chip ->
                                        AuraChip(
                                            label = chip,
                                            selected = false,
                                            onClick = { runOnlineSearch(queryOverride = chip) }
                                        )
                                    }
                                }
                            }

                            onlineStatusMessage?.let { msg ->
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AuraNeonGreen
                                )
                            }

                            onlineError?.let { err ->
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFF8A8A)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            when {
                                onlineLoading -> {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        CircularProgressIndicator(color = AuraNeonGreen)
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = "Searching...",
                                            color = Color.White.copy(alpha = 0.7f)
                                        )
                                    }
                                }

                                onlineResults.isEmpty() -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(bottom = bottomScrollPadding),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "Find songs, artists, or paste a link.",
                                            color = Color.White.copy(alpha = 0.65f),
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    }
                                }

                                else -> {
                                    LazyColumn(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        contentPadding = PaddingValues(bottom = bottomScrollPadding)
                                    ) {
                                        items(onlineResults, key = { it.id }) { song ->
                                            OnlineAudioRow(
                                                song = song,
                                                isLoading = onlineResolvingId == song.id,
                                                isFavorite = onlineFavoriteIds.contains(song.id),
                                                onToggleFavorite = { toggleOnlineFavorite(song) },
                                                onAddToPlaylist = { onlineSongForPlaylistDialog = song },
                                                onClick = {
                                                    consecutiveStreamFailures = 0
                                                    playOnlineAudio(song, queueSource = onlineResults)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    MainTab.LIBRARY -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LibraryFilter.entries.forEach { filter ->
                                    AuraChip(
                                        label = filter.label,
                                        selected = activeFilter == filter,
                                        onClick = { activeFilter = filter }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = {
                                    Text(
                                        text = "Filter your library...",
                                        color = Color.White.copy(alpha = 0.45f)
                                    )
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        Text(
                                            text = "✕",
                                            color = Color.White.copy(alpha = 0.7f),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { searchQuery = "" }
                                                .padding(8.dp)
                                        )
                                    }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = { focusManager.clearFocus() }
                                ),
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AuraNeonGreen,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    cursorColor = AuraNeonGreen,
                                    focusedContainerColor = Color.White.copy(alpha = 0.08f),
                                    unfocusedContainerColor = Color.White.copy(alpha = 0.06f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            when (activeFilter) {
                                LibraryFilter.FAVORITES -> {
                                    val showEmpty = filteredOnlineFavorites.isEmpty() && displayedSongs.isEmpty()
                                    if (showEmpty) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(bottom = bottomScrollPadding),
                                            verticalArrangement = Arrangement.Center,
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = "Tap ♡ on any song to save it to Favourites.",
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = Color.White.copy(alpha = 0.7f)
                                            )
                                        }
                                    } else {
                                        LazyColumn(
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                            contentPadding = PaddingValues(bottom = bottomScrollPadding)
                                        ) {
                                            if (filteredOnlineFavorites.isNotEmpty()) {
                                                item {
                                                    Text(
                                                        text = "Online Favourites",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = AuraNeonGreen
                                                    )
                                                }
                                                items(
                                                    filteredOnlineFavorites,
                                                    key = { "fav_online_${it.id}" }
                                                ) { song ->
                                                    OnlineAudioRow(
                                                        song = song,
                                                        isLoading = onlineResolvingId == song.id,
                                                        isFavorite = true,
                                                        onToggleFavorite = { toggleOnlineFavorite(song) },
                                                        onAddToPlaylist = { onlineSongForPlaylistDialog = song },
                                                        onClick = {
                                                            consecutiveStreamFailures = 0
                                                            playOnlineAudio(
                                                                song,
                                                                queueSource = filteredOnlineFavorites
                                                            )
                                                        }
                                                    )
                                                }
                                            }

                                            if (hasPermission && displayedSongs.isNotEmpty()) {
                                                item {
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = "Local Favourites",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White.copy(alpha = 0.85f)
                                                    )
                                                }
                                                items(displayedSongs, key = { "fav_local_${it.id}" }) { song ->
                                                    val queueIndex = songs.indexOfFirst { it.id == song.id }
                                                    SongRow(
                                                        song = song,
                                                        isCurrent = activeOnlineSong == null && queueIndex == currentIndex,
                                                        isFavorite = favoriteIds.contains(song.id),
                                                        onToggleFavorite = { toggleFavorite(song.id) },
                                                        onAddToPlaylist = { songForPlaylistDialog = song },
                                                        onClick = {
                                                            val activeController = controller
                                                            if (activeController != null && queueIndex >= 0) {
                                                                if (activeOnlineSong != null) {
                                                                    activeOnlineSong = null
                                                                    activeOnlineYtSong = null
                                                                    onlineQueue = emptyList()
                                                                    onlineQueueIndex = -1
                                                                    StreamHeaders.currentHeaders = emptyMap()
                                                                    val mediaItems = songs.map { localSong ->
                                                                        val metadata = MediaMetadata.Builder()
                                                                            .setTitle(localSong.title)
                                                                            .setArtist(localSong.artist)
                                                                            .setArtworkUri(localSong.albumArtUri)
                                                                            .build()
                                                                        MediaItem.Builder()
                                                                            .setMediaId(localSong.id.toString())
                                                                            .setUri(localSong.contentUri)
                                                                            .setMediaMetadata(metadata)
                                                                            .build()
                                                                    }
                                                                    activeController.setMediaItems(mediaItems, queueIndex, 0L)
                                                                    activeController.prepare()
                                                                } else {
                                                                    activeController.seekTo(queueIndex, 0L)
                                                                }
                                                                currentIndex = queueIndex
                                                                currentPositionMs = 0L
                                                                totalDurationMs = song.durationMs
                                                                recordRecent(song.id)
                                                                activeController.play()
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                LibraryFilter.PLAYLISTS -> {
                                    LazyColumn(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        contentPadding = PaddingValues(bottom = bottomScrollPadding)
                                    ) {
                                        item {
                                            Text(
                                                text = "Online Playlists",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = AuraNeonGreen
                                            )
                                        }
                                        item {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                AuraChip(
                                                    label = "+ New",
                                                    selected = false,
                                                    onClick = {
                                                        newOnlinePlaylistName = ""
                                                        showCreateOnlinePlaylistDialog = true
                                                    }
                                                )
                                                AuraChip(
                                                    label = if (isImportingCsv) "Importing..." else "Import CSV / ZIP",
                                                    selected = false,
                                                    onClick = {
                                                        if (!isImportingCsv) {
                                                            showCsvImportGuide = true
                                                        }
                                                    }
                                                )
                                                onlinePlaylists.keys.forEach { name ->
                                                    val count = onlinePlaylists[name]?.size ?: 0
                                                    AuraChip(
                                                        label = "$name ($count)",
                                                        selected = selectedOnlinePlaylistName == name,
                                                        onClick = { selectedOnlinePlaylistName = name }
                                                    )
                                                }
                                                selectedOnlinePlaylistName?.let { activeName ->
                                                    Text(
                                                        text = "Delete",
                                                        color = Color(0xFFFF6B6B),
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Medium,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(50))
                                                            .background(Color(0xFF2B1C1C))
                                                            .clickable { deleteOnlinePlaylist(activeName) }
                                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                                    )
                                                }
                                            }
                                        }

                                        csvImportStatus?.let { status ->
                                            item {
                                                Text(
                                                    text = status,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = AuraNeonGreen,
                                                    modifier = Modifier.padding(top = 4.dp)
                                                )
                                            }
                                        }

                                        if (displayedOnlinePlaylistSongs.isEmpty()) {
                                            item {
                                                Text(
                                                    text = if (onlinePlaylists.isEmpty()) {
                                                        "Tap + New or Import CSV / ZIP to add an online playlist."
                                                    } else {
                                                        "Tap + on any online song to add it here."
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color.White.copy(alpha = 0.6f),
                                                    modifier = Modifier.padding(vertical = 8.dp)
                                                )
                                            }
                                        } else {
                                            items(
                                                displayedOnlinePlaylistSongs,
                                                key = { "pl_online_${selectedOnlinePlaylistName}_${it.id}" }
                                            ) { song ->
                                                OnlineAudioRow(
                                                    song = song,
                                                    isLoading = onlineResolvingId == song.id,
                                                    isFavorite = onlineFavoriteIds.contains(song.id),
                                                    onToggleFavorite = { toggleOnlineFavorite(song) },
                                                    onAddToPlaylist = { onlineSongForPlaylistDialog = song },
                                                    onClick = {
                                                        consecutiveStreamFailures = 0
                                                        playOnlineAudio(
                                                            song,
                                                            queueSource = displayedOnlinePlaylistSongs
                                                        )
                                                    }
                                                )
                                            }
                                        }

                                        if (hasPermission) {
                                            item {
                                                Spacer(modifier = Modifier.height(10.dp))
                                                Text(
                                                    text = "Local Playlists",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White.copy(alpha = 0.85f)
                                                )
                                            }
                                            item {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .horizontalScroll(rememberScrollState()),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    AuraChip(
                                                        label = "+ New",
                                                        selected = false,
                                                        onClick = {
                                                            newPlaylistName = ""
                                                            showCreatePlaylistDialog = true
                                                        }
                                                    )
                                                    playlists.keys.forEach { name ->
                                                        val count = playlists[name]?.size ?: 0
                                                        AuraChip(
                                                            label = "$name ($count)",
                                                            selected = selectedPlaylistName == name,
                                                            onClick = { selectedPlaylistName = name }
                                                        )
                                                    }
                                                    selectedPlaylistName?.let { activeName ->
                                                        Text(
                                                            text = "Delete",
                                                            color = Color(0xFFFF6B6B),
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = FontWeight.Medium,
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(50))
                                                                .background(Color(0xFF2B1C1C))
                                                                .clickable { deletePlaylist(activeName) }
                                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                                        )
                                                    }
                                                }
                                            }

                                            if (displayedSongs.isEmpty()) {
                                                item {
                                                    Text(
                                                        text = if (playlists.isEmpty()) {
                                                            "Tap + New to create a local playlist."
                                                        } else {
                                                            "Tap + on any local song in All to add it here."
                                                        },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = Color.White.copy(alpha = 0.6f),
                                                        modifier = Modifier.padding(vertical = 8.dp)
                                                    )
                                                }
                                            } else {
                                                items(displayedSongs, key = { "pl_local_${it.id}" }) { song ->
                                                    val queueIndex = songs.indexOfFirst { it.id == song.id }
                                                    SongRow(
                                                        song = song,
                                                        isCurrent = activeOnlineSong == null && queueIndex == currentIndex,
                                                        isFavorite = favoriteIds.contains(song.id),
                                                        onToggleFavorite = { toggleFavorite(song.id) },
                                                        onAddToPlaylist = { songForPlaylistDialog = song },
                                                        onClick = {
                                                            val activeController = controller
                                                            if (activeController != null && queueIndex >= 0) {
                                                                if (activeOnlineSong != null) {
                                                                    activeOnlineSong = null
                                                                    activeOnlineYtSong = null
                                                                    onlineQueue = emptyList()
                                                                    onlineQueueIndex = -1
                                                                    StreamHeaders.currentHeaders = emptyMap()
                                                                    val mediaItems = songs.map { localSong ->
                                                                        val metadata = MediaMetadata.Builder()
                                                                            .setTitle(localSong.title)
                                                                            .setArtist(localSong.artist)
                                                                            .setArtworkUri(localSong.albumArtUri)
                                                                            .build()
                                                                        MediaItem.Builder()
                                                                            .setMediaId(localSong.id.toString())
                                                                            .setUri(localSong.contentUri)
                                                                            .setMediaMetadata(metadata)
                                                                            .build()
                                                                    }
                                                                    activeController.setMediaItems(mediaItems, queueIndex, 0L)
                                                                    activeController.prepare()
                                                                } else {
                                                                    activeController.seekTo(queueIndex, 0L)
                                                                }
                                                                currentIndex = queueIndex
                                                                currentPositionMs = 0L
                                                                totalDurationMs = song.durationMs
                                                                recordRecent(song.id)
                                                                activeController.play()
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                LibraryFilter.ALL, LibraryFilter.RECENT -> {
                                    if (!hasPermission) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(bottom = bottomScrollPadding),
                                            verticalArrangement = Arrangement.Center,
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = "Allow access to your audio files to show your local songs.",
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = Color.White.copy(alpha = 0.85f)
                                            )
                                            Spacer(modifier = Modifier.height(16.dp))
                                            Button(
                                                onClick = { permissionLauncher.launch(audioPermission) },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = AuraNeonGreen,
                                                    contentColor = Color.Black
                                                ),
                                                shape = RoundedCornerShape(16.dp)
                                            ) {
                                                Text(
                                                    text = "Allow Music Access",
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    } else {
                                        if (activeFilter != LibraryFilter.RECENT) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = "Sort:",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = Color.White.copy(alpha = 0.55f)
                                                )
                                                SortOption.entries.forEach { sort ->
                                                    AuraChip(
                                                        label = sort.label,
                                                        selected = activeSort == sort,
                                                        onClick = { activeSort = sort }
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(10.dp))
                                        }

                                        if (displayedSongs.isEmpty()) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(bottom = bottomScrollPadding),
                                                verticalArrangement = Arrangement.Center,
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                val emptyMessage = when {
                                                    songs.isEmpty() -> "No music files found on this device."
                                                    searchQuery.isNotBlank() -> "No songs match \"$searchQuery\"."
                                                    activeFilter == LibraryFilter.RECENT -> "Play a song to see it in Recent."
                                                    else -> "No songs to show."
                                                }
                                                Text(
                                                    text = emptyMessage,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = Color.White.copy(alpha = 0.7f)
                                                )
                                            }
                                        } else {
                                            LazyColumn(
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                                contentPadding = PaddingValues(bottom = bottomScrollPadding)
                                            ) {
                                                items(displayedSongs, key = { it.id }) { song ->
                                                    val queueIndex = songs.indexOfFirst { it.id == song.id }
                                                    SongRow(
                                                        song = song,
                                                        isCurrent = activeOnlineSong == null && queueIndex == currentIndex,
                                                        isFavorite = favoriteIds.contains(song.id),
                                                        onToggleFavorite = { toggleFavorite(song.id) },
                                                        onAddToPlaylist = { songForPlaylistDialog = song },
                                                        onClick = {
                                                            val activeController = controller
                                                            if (activeController != null && queueIndex >= 0) {
                                                                if (activeOnlineSong != null) {
                                                                    activeOnlineSong = null
                                                                    activeOnlineYtSong = null
                                                                    onlineQueue = emptyList()
                                                                    onlineQueueIndex = -1
                                                                    StreamHeaders.currentHeaders = emptyMap()
                                                                    val mediaItems = songs.map { localSong ->
                                                                        val metadata = MediaMetadata.Builder()
                                                                            .setTitle(localSong.title)
                                                                            .setArtist(localSong.artist)
                                                                            .setArtworkUri(localSong.albumArtUri)
                                                                            .build()
                                                                        MediaItem.Builder()
                                                                            .setMediaId(localSong.id.toString())
                                                                            .setUri(localSong.contentUri)
                                                                            .setMediaMetadata(metadata)
                                                                            .build()
                                                                    }
                                                                    activeController.setMediaItems(mediaItems, queueIndex, 0L)
                                                                    activeController.prepare()
                                                                } else {
                                                                    activeController.seekTo(queueIndex, 0L)
                                                                }
                                                                currentIndex = queueIndex
                                                                currentPositionMs = 0L
                                                                totalDurationMs = song.durationMs
                                                                recordRecent(song.id)
                                                                activeController.play()
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating high-gloss Liquid Glass bottom dock (Mini-Player + Navigation Pill)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(
                visible = currentSong != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                currentSong?.let { song ->
                    MiniPlayerBar(
                        song = song,
                        isPlaying = isPlaying,
                        positionMs = currentPositionMs.coerceAtMost(effectiveDuration),
                        durationMs = effectiveDuration,
                        hazeState = hazeState,
                        onOpenFullScreen = { showFullScreen = true },
                        onTogglePlayPause = {
                            controller?.let { activeController ->
                                if (activeController.isPlaying) {
                                    activeController.pause()
                                } else {
                                    activeController.play()
                                }
                            }
                        },
                        onNext = {
                            if (activeOnlineSong != null) {
                                consecutiveStreamFailures = 0
                                playNextOnline(fromAutoEnd = false)
                            } else {
                                controller?.let { activeController ->
                                    if (activeController.hasNextMediaItem()) {
                                        activeController.seekToNextMediaItem()
                                        activeController.play()
                                        songs.getOrNull(activeController.currentMediaItemIndex)?.let {
                                            recordRecent(it.id)
                                        }
                                    }
                                }
                            }
                        }
                    )
                }
            }

            LiquidGlassNavBar(
                activeTab = activeMainTab,
                hazeState = hazeState,
                onSelectTab = { activeMainTab = it }
            )
        }

        AnimatedVisibility(
            visible = showFullScreen && currentSong != null,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(durationMillis = 300)
            ) + fadeIn(animationSpec = tween(durationMillis = 250)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(durationMillis = 260)
            ) + fadeOut(animationSpec = tween(durationMillis = 200))
        ) {
            currentSong?.let { song ->
                FullScreenNowPlaying(
                    song = song,
                    isPlaying = isPlaying,
                    positionMs = currentPositionMs.coerceAtMost(effectiveDuration),
                    durationMs = effectiveDuration,
                    isFavorite = currentIsFavorite,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    sleepTimerLabel = sleepTimerLabel,
                    onClose = { showFullScreen = false },
                    onSeek = { targetMs ->
                        currentPositionMs = targetMs
                        controller?.seekTo(targetMs)
                    },
                    onTogglePlayPause = {
                        controller?.let { activeController ->
                            if (activeController.isPlaying) {
                                activeController.pause()
                            } else {
                                activeController.play()
                            }
                        }
                    },
                    onPrevious = {
                        if (activeOnlineSong != null) {
                            consecutiveStreamFailures = 0
                            playPreviousOnline()
                        } else {
                            controller?.let { activeController ->
                                if (activeController.hasPreviousMediaItem()) {
                                    activeController.seekToPreviousMediaItem()
                                    activeController.play()
                                    songs.getOrNull(activeController.currentMediaItemIndex)?.let {
                                        recordRecent(it.id)
                                    }
                                } else {
                                    activeController.seekTo(0L)
                                }
                            }
                        }
                    },
                    onNext = {
                        if (activeOnlineSong != null) {
                            consecutiveStreamFailures = 0
                            playNextOnline(fromAutoEnd = false)
                        } else {
                            controller?.let { activeController ->
                                if (activeController.hasNextMediaItem()) {
                                    activeController.seekToNextMediaItem()
                                    activeController.play()
                                    songs.getOrNull(activeController.currentMediaItemIndex)?.let {
                                        recordRecent(it.id)
                                    }
                                }
                            }
                        }
                    },
                    onToggleFavorite = {
                        val onlineSong = activeOnlineYtSong
                        if (onlineSong != null) {
                            toggleOnlineFavorite(onlineSong)
                        } else {
                            toggleFavorite(song.id)
                        }
                    },
                    onAddToPlaylist = {
                        val onlineSong = activeOnlineYtSong
                        if (onlineSong != null) {
                            onlineSongForPlaylistDialog = onlineSong
                        } else {
                            songForPlaylistDialog = song
                        }
                    },
                    onToggleShuffle = {
                        shuffleEnabled = !shuffleEnabled
                    },
                    onCycleRepeat = {
                        repeatMode = when (repeatMode) {
                            RepeatMode.OFF -> RepeatMode.ALL
                            RepeatMode.ALL -> RepeatMode.ONE
                            RepeatMode.ONE -> RepeatMode.OFF
                        }
                    },
                    onOpenSleepTimer = {
                        showSleepTimerDialog = true
                    }
                )
            }
        }

        // Exportify CSV / ZIP Import Guide Dialog
        if (showCsvImportGuide) {
            AlertDialog(
                onDismissRequest = { showCsvImportGuide = false },
                containerColor = AuraCard,
                title = {
                    Text(
                        text = "Import Playlist (CSV / ZIP)",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "1. Tap Open Exportify below and sign in with your account.",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "2. Tap Export (single .csv) or Export All (.zip) to download your playlists.",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "3. Come back here and tap Choose File to import every track into AuraTune.",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://exportify.net"))
                                context.startActivity(intent)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AuraCharcoal,
                                contentColor = AuraNeonGreen
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Open Exportify ↗",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showCsvImportGuide = false
                            csvPickerLauncher.launch(
                                arrayOf(
                                    "application/zip",
                                    "text/csv",
                                    "text/comma-separated-values",
                                    "application/csv",
                                    "*/*"
                                )
                            )
                        }
                    ) {
                        Text("Choose File", color = AuraNeonGreen, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCsvImportGuide = false }) {
                        Text("Cancel", color = Color.White.copy(alpha = 0.7f))
                    }
                }
            )
        }

        // Sleep Timer Dialog
        if (showSleepTimerDialog) {
            AlertDialog(
                onDismissRequest = { showSleepTimerDialog = false },
                containerColor = AuraCard,
                title = {
                    Text(text = "Sleep Timer", color = Color.White, fontWeight = FontWeight.Bold)
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 45, 60).forEach { minutes ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AuraCharcoal)
                                    .clickable {
                                        sleepAtEndOfTrack = false
                                        sleepTimerEndAtMs = System.currentTimeMillis() + minutes * 60_000L
                                        showSleepTimerDialog = false
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = "$minutes minutes", color = Color.White)
                                Text(text = "⏾", color = AuraNeonGreen)
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sleepAtEndOfTrack) Color(0xFF253322) else AuraCharcoal)
                                .clickable {
                                    sleepTimerEndAtMs = 0L
                                    sleepTimerRemainingSec = 0L
                                    sleepAtEndOfTrack = true
                                    showSleepTimerDialog = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "End of current track",
                                color = if (sleepAtEndOfTrack) AuraNeonGreen else Color.White,
                                fontWeight = if (sleepAtEndOfTrack) FontWeight.SemiBold else FontWeight.Normal
                            )
                            Text(text = if (sleepAtEndOfTrack) "✓" else "⏾", color = AuraNeonGreen)
                        }

                        if (sleepTimerLabel != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF2B1C1C))
                                    .clickable {
                                        sleepTimerEndAtMs = 0L
                                        sleepTimerRemainingSec = 0L
                                        sleepAtEndOfTrack = false
                                        showSleepTimerDialog = false
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "Turn Off Timer",
                                    color = Color(0xFFFF8A8A),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSleepTimerDialog = false }) {
                        Text("Close", color = AuraNeonGreen, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        // Create Local Playlist Dialog
        if (showCreatePlaylistDialog) {
            AlertDialog(
                onDismissRequest = { showCreatePlaylistDialog = false },
                containerColor = AuraCard,
                title = {
                    Text(text = "New Local Playlist", color = Color.White, fontWeight = FontWeight.Bold)
                },
                text = {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        placeholder = { Text("Playlist name", color = Color.White.copy(alpha = 0.45f)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AuraNeonGreen,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = AuraNeonGreen
                        )
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            createPlaylist(newPlaylistName)
                            showCreatePlaylistDialog = false
                        }
                    ) {
                        Text("Create", color = AuraNeonGreen, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCreatePlaylistDialog = false }) {
                        Text("Cancel", color = Color.White.copy(alpha = 0.7f))
                    }
                }
            )
        }

        // Add Local Song to Playlist Dialog
        songForPlaylistDialog?.let { targetSong ->
            AlertDialog(
                onDismissRequest = { songForPlaylistDialog = null },
                containerColor = AuraCard,
                title = {
                    Text(
                        text = "Add to Playlist",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = targetSong.title,
                            color = Color.White.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (playlists.isEmpty()) {
                            Text(
                                text = "No local playlists yet. Create one first.",
                                color = Color.White.copy(alpha = 0.55f)
                            )
                        } else {
                            playlists.forEach { (name, ids) ->
                                val isInPlaylist = ids.contains(targetSong.id)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isInPlaylist) Color(0xFF253322) else AuraCharcoal
                                        )
                                        .clickable { toggleSongInPlaylist(name, targetSong.id) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = name,
                                        color = if (isInPlaylist) AuraNeonGreen else Color.White,
                                        fontWeight = if (isInPlaylist) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    Text(
                                        text = if (isInPlaylist) "✓" else "+",
                                        color = if (isInPlaylist) AuraNeonGreen else Color.White.copy(alpha = 0.6f),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            songForPlaylistDialog = null
                            newPlaylistName = ""
                            showCreatePlaylistDialog = true
                        }
                    ) {
                        Text("+ New", color = AuraNeonGreen, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { songForPlaylistDialog = null }) {
                        Text("Done", color = Color.White.copy(alpha = 0.8f))
                    }
                }
            )
        }

        // Create Online Playlist Dialog
        if (showCreateOnlinePlaylistDialog) {
            AlertDialog(
                onDismissRequest = { showCreateOnlinePlaylistDialog = false },
                containerColor = AuraCard,
                title = {
                    Text(text = "New Online Playlist", color = Color.White, fontWeight = FontWeight.Bold)
                },
                text = {
                    OutlinedTextField(
                        value = newOnlinePlaylistName,
                        onValueChange = { newOnlinePlaylistName = it },
                        placeholder = { Text("Playlist name", color = Color.White.copy(alpha = 0.45f)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AuraNeonGreen,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = AuraNeonGreen
                        )
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            createOnlinePlaylist(newOnlinePlaylistName)
                            showCreateOnlinePlaylistDialog = false
                        }
                    ) {
                        Text("Create", color = AuraNeonGreen, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCreateOnlinePlaylistDialog = false }) {
                        Text("Cancel", color = Color.White.copy(alpha = 0.7f))
                    }
                }
            )
        }

        // Add Online Song to Playlist Dialog (includes default Favourites)
        onlineSongForPlaylistDialog?.let { targetSong ->
            val isFav = onlineFavoriteIds.contains(targetSong.id)
            AlertDialog(
                onDismissRequest = { onlineSongForPlaylistDialog = null },
                containerColor = AuraCard,
                title = {
                    Text(
                        text = "Save Song",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = targetSong.title,
                            color = Color.White.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isFav) Color(0xFF253322) else AuraCharcoal
                                )
                                .clickable { toggleOnlineFavorite(targetSong) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "♥ Favourites (Default)",
                                color = if (isFav) AuraNeonGreen else Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isFav) "✓" else "+",
                                color = if (isFav) AuraNeonGreen else Color.White.copy(alpha = 0.6f),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (onlinePlaylists.isNotEmpty()) {
                            onlinePlaylists.forEach { (name, items) ->
                                val isInPlaylist = items.any { it.id == targetSong.id }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isInPlaylist) Color(0xFF253322) else AuraCharcoal
                                        )
                                        .clickable { toggleSongInOnlinePlaylist(name, targetSong) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = name,
                                        color = if (isInPlaylist) AuraNeonGreen else Color.White,
                                        fontWeight = if (isInPlaylist) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    Text(
                                        text = if (isInPlaylist) "✓" else "+",
                                        color = if (isInPlaylist) AuraNeonGreen else Color.White.copy(alpha = 0.6f),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Tap + New to create a custom playlist.",
                                color = Color.White.copy(alpha = 0.55f),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onlineSongForPlaylistDialog = null
                            newOnlinePlaylistName = ""
                            showCreateOnlinePlaylistDialog = true
                        }
                    ) {
                        Text("+ New", color = AuraNeonGreen, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { onlineSongForPlaylistDialog = null }) {
                        Text("Done", color = Color.White.copy(alpha = 0.8f))
                    }
                }
            )
        }
    }
}

@Composable
private fun LiquidGlassNavBar(
    activeTab: MainTab,
    hazeState: HazeState,
    onSelectTab: (MainTab) -> Unit
) {
    val pillShape = RoundedCornerShape(32.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .hazeGlass(
                input = HazeInput.Sources(hazeState),
                style = glossyLiquidGlassStyle(
                    shape = pillShape,
                    tintColor = Color(0xFF101C13).copy(alpha = 0.28f)
                )
            )
            .clip(pillShape)
            .border(
                width = 0.9.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.45f),
                        Color.White.copy(alpha = 0.10f),
                        Color.White.copy(alpha = 0.24f)
                    )
                ),
                shape = pillShape
            )
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.16f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.10f)
                    )
                )
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MainTab.entries.forEach { tab ->
            val selected = activeTab == tab
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        if (selected) {
                            Brush.verticalGradient(
                                colors = listOf(
                                    AuraNeonGreen.copy(alpha = 0.28f),
                                    AuraNeonGreen.copy(alpha = 0.14f)
                                )
                            )
                        } else {
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Transparent)
                            )
                        }
                    )
                    .then(
                        if (selected) {
                            Modifier.border(
                                width = 0.7.dp,
                                color = AuraNeonGreen.copy(alpha = 0.42f),
                                shape = RoundedCornerShape(24.dp)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clickable { onSelectTab(tab) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = tab.icon,
                    fontSize = 18.sp,
                    color = if (selected) AuraNeonGreen else Color.White.copy(alpha = 0.80f),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) AuraNeonGreen else Color.White.copy(alpha = 0.80f),
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ForYouSection(
    history: List<YtSong>,
    basisLabel: String,
    recommended: List<YtSong>,
    discover: List<YtSong>,
    favoriteIds: Set<String>,
    isLoading: Boolean,
    errorMessage: String?,
    resolvingId: String?,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onPlayTrack: (YtSong, List<YtSong>) -> Unit,
    onToggleFavorite: (YtSong) -> Unit,
    onAddToPlaylist: (YtSong) -> Unit,
    onRetry: () -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = bottomPadding)
    ) {
        if (history.isNotEmpty()) {
            item {
                val quickPicks = history.take(6).chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Jump Back In",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    quickPicks.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { song ->
                                QuickPickCard(
                                    song = song,
                                    isLoading = resolvingId == song.id,
                                    onClick = { onPlayTrack(song, history) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        if (isLoading && recommended.isEmpty() && discover.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = AuraNeonGreen)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Curating your feed...",
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }

        errorMessage?.let { err ->
            item {
                val shape = RoundedCornerShape(16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.18f), shape)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = err,
                        color = Color(0xFFFF8A8A),
                        style = MaterialTheme.typography.bodySmall
                    )
                    TextButton(onClick = onRetry) {
                        Text("Try again", color = AuraNeonGreen, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (recommended.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column {
                        Text(
                            text = "Made For You",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = basisLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = AuraNeonGreen.copy(alpha = 0.88f)
                        )
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(recommended, key = { "rec_${it.id}" }) { song ->
                            ForYouPosterCard(
                                song = song,
                                isLoading = resolvingId == song.id,
                                onClick = { onPlayTrack(song, recommended) }
                            )
                        }
                    }
                }
            }
        }

        if (discover.isNotEmpty()) {
            item {
                Text(
                    text = "More Picks",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            items(discover, key = { "disc_${it.id}" }) { song ->
                OnlineAudioRow(
                    song = song,
                    isLoading = resolvingId == song.id,
                    isFavorite = favoriteIds.contains(song.id),
                    onToggleFavorite = { onToggleFavorite(song) },
                    onAddToPlaylist = { onAddToPlaylist(song) },
                    onClick = { onPlayTrack(song, discover) }
                )
            }
        }
    }
}

@Composable
private fun QuickPickCard(
    song: YtSong,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.06f)
                    )
                )
            )
            .border(
                width = 0.8.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.30f),
                        Color.White.copy(alpha = 0.10f)
                    )
                ),
                shape = shape
            )
            .clickable(enabled = !isLoading, onClick = onClick)
            .padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(52.dp),
            contentAlignment = Alignment.Center
        ) {
            RemoteAlbumArt(
                url = song.thumbnailUrl,
                size = 52.dp,
                cornerRadius = 14.dp
            )
            if (isLoading) {
                CircularProgressIndicator(
                    color = AuraNeonGreen,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = song.title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ForYouPosterCard(
    song: YtSong,
    isLoading: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .width(140.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.05f)
                    )
                )
            )
            .border(
                width = 0.8.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.32f),
                        Color.White.copy(alpha = 0.10f)
                    )
                ),
                shape = shape
            )
            .clickable(enabled = !isLoading, onClick = onClick)
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier.size(120.dp),
            contentAlignment = Alignment.Center
        ) {
            RemoteAlbumArt(
                url = song.thumbnailUrl,
                size = 120.dp,
                cornerRadius = 12.dp
            )
            if (isLoading) {
                CircularProgressIndicator(
                    color = AuraNeonGreen,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = song.title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = song.artist,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.68f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AuraChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    val bgBrush = if (selected) {
        Brush.verticalGradient(listOf(AuraNeonGreen, Color(0xFF28CC0E)))
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.06f))
        )
    }
    val textColor = if (selected) Color.Black else Color.White.copy(alpha = 0.90f)
    val borderBrush = if (selected) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent))
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.10f))
        )
    }

    Text(
        text = label,
        color = textColor,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier
            .clip(shape)
            .background(bgBrush)
            .border(0.75.dp, borderBrush, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

@Composable
private fun OnlineAudioRow(
    song: YtSong,
    isLoading: Boolean,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.12f),
                        Color.White.copy(alpha = 0.05f)
                    )
                )
            )
            .border(
                width = 0.75.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.28f),
                        Color.White.copy(alpha = 0.08f)
                    )
                ),
                shape = shape
            )
            .clickable(enabled = !isLoading, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center
        ) {
            RemoteAlbumArt(
                url = song.thumbnailUrl,
                size = 48.dp,
                cornerRadius = 10.dp
            )
            if (isLoading) {
                CircularProgressIndicator(
                    color = AuraNeonGreen,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = "+",
            color = Color.White.copy(alpha = 0.75f),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onAddToPlaylist)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        )
        Text(
            text = if (isFavorite) "♥" else "♡",
            color = if (isFavorite) AuraNeonGreen else Color.White.copy(alpha = 0.58f),
            fontSize = 20.sp,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onToggleFavorite)
                .padding(horizontal = 6.dp, vertical = 6.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = if (song.durationMs > 0L) formatDuration(song.durationMs) else "--:--",
            style = MaterialTheme.typography.labelMedium,
            color = AuraNeonGreen
        )
    }
}

@Composable
private fun SongRow(
    song: Song,
    isCurrent: Boolean,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val bgBrush = if (isCurrent) {
        Brush.verticalGradient(
            listOf(AuraNeonGreen.copy(alpha = 0.24f), AuraNeonGreen.copy(alpha = 0.10f))
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.05f))
        )
    }
    val borderBrush = if (isCurrent) {
        Brush.verticalGradient(
            listOf(AuraNeonGreen.copy(alpha = 0.65f), AuraNeonGreen.copy(alpha = 0.25f))
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))
        )
    }
    val titleColor = if (isCurrent) AuraNeonGreen else Color.White

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgBrush)
            .border(0.75.dp, borderBrush, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(
            contentUri = song.contentUri,
            albumArtUri = song.albumArtUri,
            size = 48.dp,
            cornerRadius = 10.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = "+",
            color = Color.White.copy(alpha = 0.75f),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onAddToPlaylist)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        )
        Text(
            text = if (isFavorite) "♥" else "♡",
            color = if (isFavorite) AuraNeonGreen else Color.White.copy(alpha = 0.58f),
            fontSize = 20.sp,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onToggleFavorite)
                .padding(horizontal = 6.dp, vertical = 6.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = formatDuration(song.durationMs),
            style = MaterialTheme.typography.labelMedium,
            color = AuraNeonGreen
        )
    }
}
