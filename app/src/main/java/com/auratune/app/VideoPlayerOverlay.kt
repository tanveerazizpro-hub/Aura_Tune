package com.auratune.app

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.launch

private val VideoBg = Color(0xFF0A0A0A)
private val VideoSurface = Color(0xFF1A1A1A)
private val VideoAccent = Color(0xFF39FF14)

private val QualityOptions = listOf<Pair<String, Int?>>(
    "Auto" to null,
    "1080p" to 1080,
    "720p" to 720,
    "480p" to 480,
    "360p" to 360
)

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerOverlay(
    song: YtSong,
    stream: YtVideoStream,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentStream by remember(stream) { mutableStateOf(stream) }
    var selectedQualityLabel by remember { mutableStateOf("Auto") }
    var qualityMenuExpanded by remember { mutableStateOf(false) }
    var isSwitchingQuality by remember { mutableStateOf(false) }
    var pendingSeekMs by remember { mutableLongStateOf(0L) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    BackHandler(onBack = onClose)

    val exoPlayer = remember {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    LaunchedEffect(currentStream) {
        errorMessage = null
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
        if (currentStream.headers.isNotEmpty()) {
            httpFactory.setDefaultRequestProperties(currentStream.headers)
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(httpFactory)

        val videoUrl = currentStream.videoUrl
        val mediaSource = if (!videoUrl.isNullOrBlank()) {
            val videoSource = mediaSourceFactory.createMediaSource(
                MediaItem.fromUri(Uri.parse(videoUrl))
            )
            val audioSource = mediaSourceFactory.createMediaSource(
                MediaItem.fromUri(Uri.parse(currentStream.audioUrl))
            )
            MergingMediaSource(videoSource, audioSource)
        } else {
            mediaSourceFactory.createMediaSource(
                MediaItem.fromUri(Uri.parse(currentStream.audioUrl))
            )
        }

        val seekTarget = pendingSeekMs
        pendingSeekMs = 0L
        exoPlayer.setMediaSource(mediaSource)
        exoPlayer.prepare()
        if (seekTarget > 0L) {
            exoPlayer.seekTo(seekTarget)
        }
        exoPlayer.playWhenReady = true
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                errorMessage = "Video error: ${error.errorCodeName}"
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    fun switchQuality(label: String, maxHeight: Int?) {
        qualityMenuExpanded = false
        if (label == selectedQualityLabel || isSwitchingQuality) return
        scope.launch {
            isSwitchingQuality = true
            errorMessage = null
            try {
                val updated = YouTubeMusicClient.resolveVideoStream(
                    videoId = song.id,
                    maxVideoHeight = maxHeight
                )
                if (updated != null) {
                    pendingSeekMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                    selectedQualityLabel = label
                    currentStream = updated
                } else {
                    errorMessage = "Quality $label not available for this video."
                }
            } catch (e: Exception) {
                errorMessage = "Quality switch failed: ${e.message ?: "Unknown error"}"
            } finally {
                isSwitchingQuality = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VideoBg)
            .safeDrawingPadding()
    ) {
        // Top bar — stays strictly above the video frame
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(VideoBg)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "✕",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(VideoSurface)
                    .clickable(onClick = onClose)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )

            Text(
                text = "VIDEO PLAYER",
                style = MaterialTheme.typography.labelMedium,
                color = VideoAccent,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )

            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(VideoSurface)
                        .clickable(enabled = !isSwitchingQuality) { qualityMenuExpanded = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isSwitchingQuality) {
                        CircularProgressIndicator(
                            color = VideoAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = "$selectedQualityLabel ▾",
                        color = VideoAccent,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                DropdownMenu(
                    expanded = qualityMenuExpanded,
                    onDismissRequest = { qualityMenuExpanded = false },
                    modifier = Modifier.background(VideoSurface)
                ) {
                    QualityOptions.forEach { (label, height) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = label,
                                    color = if (label == selectedQualityLabel) VideoAccent else Color.White,
                                    fontWeight = if (label == selectedQualityLabel) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = { switchQuality(label, height) }
                        )
                    }
                }
            }
        }

        // Video container — fills remaining space and clips strictly to bounds
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = true
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { view ->
                    view.player = exoPlayer
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Title bar — stays strictly below the video frame & seekbar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(VideoBg)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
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
            errorMessage?.let { msg ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFF8A8A)
                )
            }
        }
    }
}
