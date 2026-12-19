package com.auratune.app

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay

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
    RECENT("Recent")
}

private enum class SortOption(val label: String) {
    TITLE("Title"),
    ARTIST("Artist"),
    DURATION("Duration")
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

    val requiredPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, requiredPermission) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var favoriteIds by remember { mutableStateOf(libraryPrefs.loadFavorites()) }
    var recentIds by remember { mutableStateOf(libraryPrefs.loadRecent()) }

    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var activeSort by remember { mutableStateOf(SortOption.TITLE) }

    var currentIndex by remember { mutableIntStateOf(-1) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var totalDurationMs by remember { mutableLongStateOf(0L) }
    var showFullScreen by remember { mutableStateOf(false) }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (exoPlayer.mediaItemCount > 0) {
                    currentIndex = exoPlayer.currentMediaItemIndex
                    currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val dur = exoPlayer.duration
                    totalDurationMs = if (dur > 0L) dur else 0L
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val dur = exoPlayer.duration
                if (dur > 0L) {
                    totalDurationMs = dur
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(isPlaying, currentIndex) {
        while (isPlaying) {
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration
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

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            val loadedSongs = loadLocalSongs(context)
            songs = loadedSongs
            if (loadedSongs.isNotEmpty()) {
                val mediaItems = loadedSongs.map { MediaItem.fromUri(it.contentUri) }
                exoPlayer.setMediaItems(mediaItems)
                exoPlayer.prepare()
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

    val displayedSongs = remember(songs, searchQuery, activeFilter, activeSort, favoriteIds, recentIds) {
        val filteredByTab = when (activeFilter) {
            LibraryFilter.ALL -> songs
            LibraryFilter.FAVORITES -> songs.filter { favoriteIds.contains(it.id) }
            LibraryFilter.RECENT -> {
                val byId = songs.associateBy { it.id }
                recentIds.mapNotNull { byId[it] }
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

    val currentSong = songs.getOrNull(currentIndex)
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
                    text = if (hasPermission) "${displayedSongs.size} of ${songs.size} songs" else "Permission required",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.65f)
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (!hasPermission) {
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
                            onClick = { permissionLauncher.launch(requiredPermission) },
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
                    // Search bar
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = "Search title or artist...",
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

                    Spacer(modifier = Modifier.height(10.dp))

                    // Library filter tabs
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

                    // Sort chips (hidden on Recent so newest played stays on top)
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
                                    isCurrent = queueIndex == currentIndex,
                                    isFavorite = favoriteIds.contains(song.id),
                                    onToggleFavorite = { toggleFavorite(song.id) },
                                    onClick = {
                                        if (queueIndex >= 0) {
                                            currentIndex = queueIndex
                                            currentPositionMs = 0L
                                            totalDurationMs = song.durationMs
                                            recordRecent(song.id)
                                            exoPlayer.seekTo(queueIndex, 0L)
                                            exoPlayer.play()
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
                            if (exoPlayer.isPlaying) {
                                exoPlayer.pause()
                            } else {
                                exoPlayer.play()
                            }
                        },
                        onNext = {
                            if (exoPlayer.hasNextMediaItem()) {
                                exoPlayer.seekToNextMediaItem()
                                exoPlayer.play()
                                songs.getOrNull(exoPlayer.currentMediaItemIndex)?.let {
                                    recordRecent(it.id)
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
                        exoPlayer.seekTo(targetMs)
                    },
                    onTogglePlayPause = {
                        if (exoPlayer.isPlaying) {
                            exoPlayer.pause()
                        } else {
                            exoPlayer.play()
                        }
                    },
                    onPrevious = {
                        if (exoPlayer.hasPreviousMediaItem()) {
                            exoPlayer.seekToPreviousMediaItem()
                            exoPlayer.play()
                            songs.getOrNull(exoPlayer.currentMediaItemIndex)?.let {
                                recordRecent(it.id)
                            }
                        } else {
                            exoPlayer.seekTo(0L)
                        }
                    },
                    onNext = {
                        if (exoPlayer.hasNextMediaItem()) {
                            exoPlayer.seekToNextMediaItem()
                            exoPlayer.play()
                            songs.getOrNull(exoPlayer.currentMediaItemIndex)?.let {
                                recordRecent(it.id)
                            }
                        }
                    }
                )
            }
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
private fun SongRow(
    song: Song,
    isCurrent: Boolean,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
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
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = if (isFavorite) "♥" else "♡",
            color = if (isFavorite) AuraNeonGreen else Color.White.copy(alpha = 0.55f),
            fontSize = 20.sp,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onToggleFavorite)
                .padding(8.dp)
        )
        Text(
            text = formatDuration(song.durationMs),
            style = MaterialTheme.typography.labelMedium,
            color = AuraNeonGreen
        )
    }
}
