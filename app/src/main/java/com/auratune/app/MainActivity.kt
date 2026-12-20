package com.auratune.app

import android.Manifest
import android.content.ComponentName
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

private val AuraCharcoal = Color(0xFF121212)
private val AuraCard = Color(0xFF1E1E1E)
private val AuraChipInactive = Color(0xFF232323)
private val AuraNeonGreen = Color(0xFF39FF14)

private val AuraTuneColorScheme = darkColorScheme(
    primary = AuraNeonGreen,
    background = AuraCharcoal,
    surface = AuraCard,
    onPrimary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White
)

private enum class LibraryFilter(val label: String) {
    FOR_YOU("For You"),
    ALL("All"),
    FAVORITES("Favourites"),
    RECENT("Recent"),
    PLAYLISTS("Playlists"),
    ONLINE("Online")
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

private data class MoodMix(
    val label: String,
    val query: String
)

private val AuraMoodMixes = listOf(
    MoodMix("Trending", "top trending songs 2026"),
    MoodMix("Chill", "chill lofi beats relax"),
    MoodMix("Focus", "deep focus instrumental study"),
    MoodMix("Energy", "high energy workout hits"),
    MoodMix("Late Night", "late night vibes ambient songs")
)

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
    val libraryPrefs = remember { LibraryPrefs(context) }
    val forYouPrefs = remember { ForYouPrefs(context) }
    val scope = rememberCoroutineScope()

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

    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(LibraryFilter.FOR_YOU) }
    var activeSort by remember { mutableStateOf(SortOption.TITLE) }

    // For You state
    var onlineHistory by remember { mutableStateOf(forYouPrefs.loadOnlineHistory()) }
    var selectedMood by remember { mutableStateOf(AuraMoodMixes.first()) }
    var forYouRecommended by remember { mutableStateOf<List<YtSong>>(emptyList()) }
    var forYouDiscover by remember { mutableStateOf<List<YtSong>>(emptyList()) }
    var forYouBasisLabel by remember { mutableStateOf("Based on trending picks") }
    var forYouLoading by remember { mutableStateOf(false) }
    var forYouError by remember { mutableStateOf<String?>(null) }
    var forYouLoadedOnce by remember { mutableStateOf(false) }

    // Online audio state
    var onlineQuery by remember { mutableStateOf("") }
    var onlineSubTab by remember { mutableStateOf(OnlineSubTab.MUSIC) }
    var onlineResults by remember { mutableStateOf<List<YtSong>>(emptyList()) }
    var onlineLoading by remember { mutableStateOf(false) }
    var onlineResolvingId by remember { mutableStateOf<String?>(null) }
    var onlineError by remember { mutableStateOf<String?>(null) }
    var onlineStatusMessage by remember { mutableStateOf<String?>(null) }
    var activeOnlineSong by remember { mutableStateOf<Song?>(null) }

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var currentIndex by remember { mutableIntStateOf(-1) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var totalDurationMs by remember { mutableLongStateOf(0L) }
    var showFullScreen by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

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

    fun loadForYouFeed(mood: MoodMix = selectedMood, refreshSeed: Boolean = false) {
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

                val recommended = YouTubeMusicClient.searchSongs(personalQuery).shuffled().take(10)
                val discoverRaw = YouTubeMusicClient.searchSongs(mood.query)
                val recIds = recommended.map { it.id }.toSet()
                val discover = discoverRaw.filterNot { recIds.contains(it.id) }
                    .ifEmpty { discoverRaw }
                    .take(12)

                forYouRecommended = recommended
                forYouDiscover = discover
                forYouLoadedOnce = true
                if (recommended.isEmpty() && discover.isEmpty()) {
                    forYouError = "Could not load recommendations right now."
                }
            } catch (e: Exception) {
                forYouError = "Could not refresh feed: ${e.message ?: "Check your connection"}"
            } finally {
                forYouLoading = false
            }
        }
    }

    LaunchedEffect(activeFilter) {
        if (activeFilter == LibraryFilter.FOR_YOU && !forYouLoadedOnce && !forYouLoading) {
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

    fun playOnlineAudio(song: YtSong) {
        val activeController = controller ?: return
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

    fun runOnlineSearch() {
        val q = onlineQuery.trim()
        if (q.isEmpty()) return

        val directId = YouTubeMusicClient.extractVideoId(q)
        if (directId != null) {
            playOnlineAudio(
                YtSong(
                    id = directId,
                    title = "Online Audio",
                    artist = "Online",
                    durationMs = 0L,
                    thumbnailUrl = "https://i.ytimg.com/vi/$directId/hqdefault.jpg"
                )
            )
            return
        }

        forYouPrefs.recordSeedQuery(q)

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
            LibraryFilter.FOR_YOU, LibraryFilter.ONLINE -> emptyList()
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

    val currentSong = activeOnlineSong ?: songs.getOrNull(currentIndex)
    val effectiveDuration = if (totalDurationMs > 0L) {
        totalDurationMs
    } else {
        currentSong?.durationMs?.coerceAtLeast(1L) ?: 1L
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "AuraTune",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = when {
                                activeFilter == LibraryFilter.FOR_YOU -> timeGreeting()
                                activeFilter == LibraryFilter.ONLINE -> "${onlineResults.size} results"
                                hasPermission -> "${displayedSongs.size} of ${songs.size} songs"
                                else -> "Permission required"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }

                    if (activeFilter == LibraryFilter.FOR_YOU) {
                        Text(
                            text = if (forYouLoading) "Loading..." else "↻ Refresh",
                            color = if (forYouLoading) Color.White.copy(alpha = 0.5f) else AuraNeonGreen,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(AuraCard)
                                .clickable(enabled = !forYouLoading) {
                                    loadForYouFeed(selectedMood, refreshSeed = true)
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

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

                Spacer(modifier = Modifier.height(12.dp))

                when {
                    activeFilter == LibraryFilter.FOR_YOU -> {
                        ForYouSection(
                            history = onlineHistory,
                            selectedMood = selectedMood,
                            basisLabel = forYouBasisLabel,
                            recommended = forYouRecommended,
                            discover = forYouDiscover,
                            isLoading = forYouLoading,
                            errorMessage = forYouError,
                            resolvingId = onlineResolvingId,
                            onSelectMood = { mood ->
                                selectedMood = mood
                                loadForYouFeed(mood, refreshSeed = false)
                            },
                            onPlayTrack = { playOnlineAudio(it) },
                            onRetry = { loadForYouFeed(selectedMood, refreshSeed = true) }
                        )
                    }

                    activeFilter == LibraryFilter.ONLINE -> {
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

                        Spacer(modifier = Modifier.height(8.dp))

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
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AuraNeonGreen,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    cursorColor = AuraNeonGreen,
                                    focusedContainerColor = AuraCard,
                                    unfocusedContainerColor = AuraCard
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
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(
                                    text = "Search",
                                    fontWeight = FontWeight.Bold
                                )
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
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Type a title and tap Search.",
                                        color = Color.White.copy(alpha = 0.7f),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                            }

                            else -> {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(onlineResults, key = { it.id }) { song ->
                                        OnlineAudioRow(
                                            song = song,
                                            isLoading = onlineResolvingId == song.id,
                                            onClick = { playOnlineAudio(song) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    !hasPermission -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Allow access to your audio files to show your music library.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = { permissionLauncher.launch(audioPermission) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AuraNeonGreen,
                                    contentColor = Color.Black
                                )
                            ) {
                                Text(
                                    text = "Allow Music Access",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    else -> {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    text = "Filter local songs...",
                                    color = Color.White.copy(alpha = 0.45f)
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AuraNeonGreen,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                cursorColor = AuraNeonGreen,
                                focusedContainerColor = AuraCard,
                                unfocusedContainerColor = AuraCard
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (activeFilter == LibraryFilter.PLAYLISTS) {
                            Spacer(modifier = Modifier.height(8.dp))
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

                        if (activeFilter != LibraryFilter.RECENT) {
                            Spacer(modifier = Modifier.height(8.dp))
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
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        if (displayedSongs.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                val emptyMessage = when {
                                    songs.isEmpty() -> "No music files found on this device."
                                    searchQuery.isNotBlank() -> "No songs match \"$searchQuery\"."
                                    activeFilter == LibraryFilter.FAVORITES -> "Tap ♡ on a song to save it to Favourites."
                                    activeFilter == LibraryFilter.RECENT -> "Play a song to see it in Recent."
                                    activeFilter == LibraryFilter.PLAYLISTS && playlists.isEmpty() ->
                                        "Tap + New to create your first playlist."
                                    activeFilter == LibraryFilter.PLAYLISTS ->
                                        "Tap + on any song in All to add it here."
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
                                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                            controller?.let { activeController ->
                                if (activeController.hasNextMediaItem()) {
                                    activeController.seekToNextMediaItem()
                                    activeController.play()
                                    if (activeOnlineSong == null) {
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
                        controller?.let { activeController ->
                            if (activeController.hasPreviousMediaItem()) {
                                activeController.seekToPreviousMediaItem()
                                activeController.play()
                                if (activeOnlineSong == null) {
                                    songs.getOrNull(activeController.currentMediaItemIndex)?.let {
                                        recordRecent(it.id)
                                    }
                                }
                            } else {
                                activeController.seekTo(0L)
                            }
                        }
                    },
                    onNext = {
                        controller?.let { activeController ->
                            if (activeController.hasNextMediaItem()) {
                                activeController.seekToNextMediaItem()
                                activeController.play()
                                if (activeOnlineSong == null) {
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

        if (showCreatePlaylistDialog) {
            AlertDialog(
                onDismissRequest = { showCreatePlaylistDialog = false },
                containerColor = AuraCard,
                title = {
                    Text(text = "New Playlist", color = Color.White, fontWeight = FontWeight.Bold)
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
                                text = "No playlists yet. Create one first.",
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
    }
}

@Composable
private fun ForYouSection(
    history: List<YtSong>,
    selectedMood: MoodMix,
    basisLabel: String,
    recommended: List<YtSong>,
    discover: List<YtSong>,
    isLoading: Boolean,
    errorMessage: String?,
    resolvingId: String?,
    onSelectMood: (MoodMix) -> Unit,
    onPlayTrack: (YtSong) -> Unit,
    onRetry: () -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        // Mood Mixes strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Vibe Mixes",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AuraMoodMixes.forEach { mood ->
                        AuraChip(
                            label = mood.label,
                            selected = selectedMood == mood,
                            onClick = { onSelectMood(mood) }
                        )
                    }
                }
            }
        }

        // Quick Picks from recent online plays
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
                                    onClick = { onPlayTrack(song) },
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

        // Loading / Error state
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(AuraCard)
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

        // Recommended horizontal carousel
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
                            color = AuraNeonGreen.copy(alpha = 0.85f)
                        )
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(recommended, key = { "rec_${it.id}" }) { song ->
                            ForYouPosterCard(
                                song = song,
                                isLoading = resolvingId == song.id,
                                onClick = { onPlayTrack(song) }
                            )
                        }
                    }
                }
            }
        }

        // Mood discovery list
        if (discover.isNotEmpty()) {
            item {
                Text(
                    text = "${selectedMood.label} Picks",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            items(discover, key = { "disc_${it.id}" }) { song ->
                OnlineAudioRow(
                    song = song,
                    isLoading = resolvingId == song.id,
                    onClick = { onPlayTrack(song) }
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
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(Color(0xFF232C22), AuraCard)
                )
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
                cornerRadius = 8.dp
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
    Column(
        modifier = Modifier
            .width(136.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(AuraCard)
            .clickable(enabled = !isLoading, onClick = onClick)
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier.size(116.dp),
            contentAlignment = Alignment.Center
        ) {
            RemoteAlbumArt(
                url = song.thumbnailUrl,
                size = 116.dp,
                cornerRadius = 10.dp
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
            color = Color.White.copy(alpha = 0.6f),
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
    val bgColor = if (selected) AuraNeonGreen else AuraChipInactive
    val textColor = if (selected) Color.Black else Color.White.copy(alpha = 0.85f)

    Text(
        text = label,
        color = textColor,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

@Composable
private fun OnlineAudioRow(
    song: YtSong,
    isLoading: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AuraCard)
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
                cornerRadius = 8.dp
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
                color = Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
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
    val containerColor = if (isCurrent) Color(0xFF253322) else AuraCard
    val titleColor = if (isCurrent) AuraNeonGreen else Color.White

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(
            contentUri = song.contentUri,
            albumArtUri = song.albumArtUri,
            size = 48.dp,
            cornerRadius = 8.dp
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
                color = Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = "+",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onAddToPlaylist)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        )
        Text(
            text = if (isFavorite) "♥" else "♡",
            color = if (isFavorite) AuraNeonGreen else Color.White.copy(alpha = 0.55f),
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
