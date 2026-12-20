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
    ALL("All"),
    FAVORITES("Favourites"),
    RECENT("Recent"),
    PLAYLISTS("Playlists"),
    YT_MUSIC("YT Music")
}

private enum class SortOption(val label: String) {
    TITLE("Title"),
    ARTIST("Artist"),
    DURATION("Duration")
}

private enum class YtSubTab(val label: String) {
    SONGS("Songs"),
    VIDEOS("Videos")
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
    var activeFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var activeSort by remember { mutableStateOf(SortOption.TITLE) }

    // YT Music state
    var ytQuery by remember { mutableStateOf("") }
    var ytSubTab by remember { mutableStateOf(YtSubTab.SONGS) }
    var ytResults by remember { mutableStateOf<List<YtSong>>(emptyList()) }
    var ytLoading by remember { mutableStateOf(false) }
    var ytResolvingId by remember { mutableStateOf<String?>(null) }
    var ytVideoResolvingId by remember { mutableStateOf<String?>(null) }
    var ytError by remember { mutableStateOf<String?>(null) }
    var ytStatusMessage by remember { mutableStateOf<String?>(null) }
    var activeOnlineSong by remember { mutableStateOf<Song?>(null) }
    var activeVideoStream by remember { mutableStateOf<Pair<YtSong, YtVideoStream>?>(null) }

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

    fun playYtSong(song: YtSong) {
        val activeController = controller ?: return
        scope.launch {
            ytResolvingId = song.id
            ytError = null
            ytStatusMessage = "Loading stream for \"${song.title}\"..."
            try {
                val stream = YouTubeMusicClient.resolveStream(song.id)
                if (stream == null) {
                    ytStatusMessage = null
                    ytError = "Could not extract audio stream for \"${song.title}\"."
                    return@launch
                }

                if (stream.audioUrl.startsWith("sabr://", ignoreCase = true)) {
                    ytStatusMessage = null
                    ytError = "Stream returned SABR format (sabr://), which ExoPlayer cannot play directly."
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
                    .setMediaId("yt:${song.id}")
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

                activeController.setMediaItem(mediaItem)
                activeController.prepare()
                activeController.play()
                ytStatusMessage = "Playing \"${song.title}\""
            } catch (e: Exception) {
                ytStatusMessage = null
                ytError = "Stream failed: ${e.message ?: "Unknown error"}"
            } finally {
                ytResolvingId = null
            }
        }
    }

    fun watchYtVideo(song: YtSong) {
        scope.launch {
            ytVideoResolvingId = song.id
            ytError = null
            ytStatusMessage = "Loading video for \"${song.title}\"..."
            try {
                val stream = YouTubeMusicClient.resolveVideoStream(song.id)
                if (stream == null) {
                    ytStatusMessage = null
                    ytError = "Could not extract video stream for \"${song.title}\"."
                    return@launch
                }

                if (stream.audioUrl.startsWith("sabr://", ignoreCase = true) ||
                    stream.videoUrl?.startsWith("sabr://", ignoreCase = true) == true
                ) {
                    ytStatusMessage = null
                    ytError = "Video returned SABR format (sabr://), which ExoPlayer cannot play directly."
                    return@launch
                }

                if (stream.videoUrl.isNullOrBlank()) {
                    ytStatusMessage = null
                    ytError = "No video track available for \"${song.title}\". Tap the row to play audio."
                    return@launch
                }

                controller?.pause()
                ytStatusMessage = null
                activeVideoStream = song to stream
            } catch (e: Exception) {
                ytStatusMessage = null
                ytError = "Video failed: ${e.message ?: "Unknown error"}"
            } finally {
                ytVideoResolvingId = null
            }
        }
    }

    fun runYtSearch() {
        val q = ytQuery.trim()
        if (q.isEmpty()) return

        val directVideoId = YouTubeMusicClient.extractVideoId(q)
        if (directVideoId != null) {
            val directItem = YtSong(
                id = directVideoId,
                title = "YouTube Video ($directVideoId)",
                artist = "YouTube",
                durationMs = 0L,
                thumbnailUrl = "https://i.ytimg.com/vi/$directVideoId/hqdefault.jpg"
            )
            if (ytSubTab == YtSubTab.VIDEOS) {
                watchYtVideo(directItem)
            } else {
                playYtSong(directItem)
            }
            return
        }

        scope.launch {
            ytLoading = true
            ytError = null
            ytStatusMessage = null
            try {
                ytResults = when (ytSubTab) {
                    YtSubTab.SONGS -> YouTubeMusicClient.searchSongs(q)
                    YtSubTab.VIDEOS -> YouTubeMusicClient.searchVideos(q)
                }
                if (ytResults.isEmpty()) {
                    ytError = "No results found for \"$q\"."
                }
            } catch (e: Exception) {
                ytError = "Search failed: ${e.message ?: "Unknown error"}"
                ytResults = emptyList()
            } finally {
                ytLoading = false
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
            LibraryFilter.YT_MUSIC -> emptyList()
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
                Text(
                    text = "AuraTune",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = when {
                        activeFilter == LibraryFilter.YT_MUSIC -> "${ytResults.size} YT Music results"
                        hasPermission -> "${displayedSongs.size} of ${songs.size} songs"
                        else -> "Permission required"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.65f)
                )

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

                Spacer(modifier = Modifier.height(10.dp))

                if (activeFilter == LibraryFilter.YT_MUSIC) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        YtSubTab.entries.forEach { tab ->
                            AuraChip(
                                label = tab.label,
                                selected = ytSubTab == tab,
                                onClick = {
                                    if (ytSubTab != tab) {
                                        ytSubTab = tab
                                        if (ytQuery.isNotBlank()) {
                                            runYtSearch()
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
                            value = ytQuery,
                            onValueChange = { ytQuery = it },
                            placeholder = {
                                Text(
                                    text = "Search song or paste YT link...",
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
                            onClick = { runYtSearch() },
                            enabled = !ytLoading,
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

                    ytStatusMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = AuraNeonGreen
                        )
                    }

                    ytError?.let { err ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFF8A8A)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    when {
                        ytLoading -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(color = AuraNeonGreen)
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Searching YouTube Music...",
                                    color = Color.White.copy(alpha = 0.7f)
                                )
                            }
                        }

                        ytResults.isEmpty() -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Type a song name and tap Search.",
                                    color = Color.White.copy(alpha = 0.7f),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }

                        else -> {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(ytResults, key = { it.id }) { song ->
                                    YtSongRow(
                                        song = song,
                                        isLoading = ytResolvingId == song.id,
                                        showWatchButton = ytSubTab == YtSubTab.VIDEOS,
                                        isVideoLoading = ytVideoResolvingId == song.id,
                                        onWatchVideo = { watchYtVideo(song) },
                                        onClick = { playYtSong(song) }
                                    )
                                }
                            }
                        }
                    }
                } else if (!hasPermission) {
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
                } else {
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

        activeVideoStream?.let { (videoSong, videoStream) ->
            VideoPlayerOverlay(
                song = videoSong,
                stream = videoStream,
                onClose = { activeVideoStream = null }
            )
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
private fun YtSongRow(
    song: YtSong,
    isLoading: Boolean,
    showWatchButton: Boolean,
    isVideoLoading: Boolean,
    onWatchVideo: () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AuraCard)
            .clickable(enabled = !isLoading && !isVideoLoading, onClick = onClick)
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
        if (showWatchButton) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(AuraNeonGreen)
                    .clickable(enabled = !isVideoLoading, onClick = onWatchVideo)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isVideoLoading) {
                    CircularProgressIndicator(
                        color = Color.Black,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                } else {
                    Text(
                        text = "Watch",
                        color = Color.Black,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
        }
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
