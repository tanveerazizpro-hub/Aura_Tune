package com.auratune.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

private val AuraCharcoalBg = Color(0xFF060807)
private val AuraGlowTop = Color(0xFF164A20)
private val AuraGlowMid = Color(0xFF0B2530)
private val AuraGreen = Color(0xFF39FF14)

enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

/**
 * Shared real-time high-gloss Liquid Glass optics preset.
 */
fun glossyLiquidGlassStyle(
    shape: RoundedCornerShape,
    tintColor: Color = Color(0xFF142117).copy(alpha = 0.22f)
): GlassStyle = GlassStyle.clear.then {
    tint(tintColor)
    shape(shape)
    specularIntensity(0.95f)
    ambientResponse(0.38f)
    rimHighlight(
        intensity = 1f,
        width = 1.5.dp,
        sides = 0.7f
    )
    edgeShadow(Color.Black.copy(alpha = 0.14f))
    edgeSoftness(0.5.dp)
}

@Composable
private fun SongArtwork(
    song: Song,
    size: Dp,
    cornerRadius: Dp
) {
    val scheme = song.albumArtUri.scheme?.lowercase()
    if (scheme == "http" || scheme == "https") {
        RemoteAlbumArt(
            url = song.albumArtUri.toString(),
            size = size,
            cornerRadius = cornerRadius
        )
    } else {
        AlbumArt(
            contentUri = song.contentUri,
            albumArtUri = song.albumArtUri,
            size = size,
            cornerRadius = cornerRadius
        )
    }
}

@Composable
fun MiniPlayerBar(
    song: Song,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    hazeState: HazeState,
    onOpenFullScreen: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(24.dp)
    val progress = (positionMs.toFloat() / durationMs.toFloat().coerceAtLeast(1f))
        .coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .hazeGlass(
                input = HazeInput.Sources(hazeState),
                style = glossyLiquidGlassStyle(
                    shape = shape,
                    tintColor = Color(0xFF121F15).copy(alpha = 0.26f)
                )
            )
            .clip(shape)
            .border(
                width = 0.9.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.44f),
                        Color.White.copy(alpha = 0.10f),
                        Color.White.copy(alpha = 0.22f)
                    )
                ),
                shape = shape
            )
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.08f)
                    )
                )
            )
            .clickable(onClick = onOpenFullScreen)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SongArtwork(
                    song = song,
                    size = 46.dp,
                    cornerRadius = 12.dp
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onTogglePlayPause),
                    color = AuraGreen,
                    shape = CircleShape
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (isPlaying) "II" else "▶",
                            color = Color.Black,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                Text(
                    text = "▶|",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onNext)
                        .padding(10.dp)
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = AuraGreen,
                trackColor = Color.White.copy(alpha = 0.16f)
            )
        }
    }
}

@Composable
fun FullScreenNowPlaying(
    song: Song,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    isFavorite: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    sleepTimerLabel: String? = null,
    onClose: () -> Unit,
    onSeek: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenSleepTimer: () -> Unit = {}
) {
    val playerHazeState = rememberHazeState()
    val infoCardShape = RoundedCornerShape(26.dp)
    val deckShape = RoundedCornerShape(30.dp)
    val artFrameShape = RoundedCornerShape(32.dp)
    val pillShape = RoundedCornerShape(50)

    Box(modifier = Modifier.fillMaxSize()) {
        // Rich, high-contrast ambient layer captured by every Liquid Glass surface
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(playerHazeState)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(AuraGlowTop, AuraGlowMid, AuraCharcoalBg)
                    )
                )
        ) {
            Box(
                modifier = Modifier
                    .size(360.dp)
                    .align(Alignment.TopCenter)
                    .offset(y = (-40).dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                AuraGreen.copy(alpha = 0.34f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .align(Alignment.CenterStart)
                    .offset(x = (-80).dp, y = 40.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF00D4FF).copy(alpha = 0.24f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .align(Alignment.BottomEnd)
                    .offset(x = 60.dp, y = 40.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                AuraGreen.copy(alpha = 0.22f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .widthIn(max = 520.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar with glass close button & glass status pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .hazeGlass(
                            input = HazeInput.Sources(playerHazeState),
                            style = glossyLiquidGlassStyle(
                                shape = pillShape,
                                tintColor = Color.White.copy(alpha = 0.08f)
                            )
                        )
                        .clip(pillShape)
                        .border(
                            width = 0.9.dp,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.48f),
                                    Color.White.copy(alpha = 0.12f)
                                )
                            ),
                            shape = pillShape
                        )
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "⌄",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .hazeGlass(
                            input = HazeInput.Sources(playerHazeState),
                            style = glossyLiquidGlassStyle(
                                shape = pillShape,
                                tintColor = Color.White.copy(alpha = 0.07f)
                            )
                        )
                        .clip(pillShape)
                        .border(
                            width = 0.8.dp,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.40f),
                                    Color.White.copy(alpha = 0.10f)
                                )
                            ),
                            shape = pillShape
                        )
                        .padding(horizontal = 16.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "NOW PLAYING",
                        style = MaterialTheme.typography.labelSmall,
                        color = AuraGreen,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .hazeGlass(
                            input = HazeInput.Sources(playerHazeState),
                            style = glossyLiquidGlassStyle(
                                shape = pillShape,
                                tintColor = Color.White.copy(alpha = 0.08f)
                            )
                        )
                        .clip(pillShape)
                        .border(
                            width = 0.9.dp,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.44f),
                                    Color.White.copy(alpha = 0.12f)
                                )
                            ),
                            shape = pillShape
                        )
                        .clickable(onClick = onAddToPlaylist),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            // Liquid Glass framed artwork
            Box(
                modifier = Modifier
                    .hazeGlass(
                        input = HazeInput.Sources(playerHazeState),
                        style = glossyLiquidGlassStyle(
                            shape = artFrameShape,
                            tintColor = Color.White.copy(alpha = 0.08f)
                        )
                    )
                    .clip(artFrameShape)
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.48f),
                                Color.White.copy(alpha = 0.10f),
                                Color.White.copy(alpha = 0.24f)
                            )
                        ),
                        shape = artFrameShape
                    )
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.14f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.12f)
                            )
                        )
                    )
                    .padding(10.dp)
            ) {
                SongArtwork(
                    song = song,
                    size = 248.dp,
                    cornerRadius = 24.dp
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Liquid Glass song info card with Like & Save actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .hazeGlass(
                        input = HazeInput.Sources(playerHazeState),
                        style = glossyLiquidGlassStyle(
                            shape = infoCardShape,
                            tintColor = Color.White.copy(alpha = 0.07f)
                        )
                    )
                    .clip(infoCardShape)
                    .border(
                        width = 0.9.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.42f),
                                Color.White.copy(alpha = 0.10f),
                                Color.White.copy(alpha = 0.20f)
                            )
                        ),
                        shape = infoCardShape
                    )
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.12f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.08f)
                            )
                        )
                    )
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.76f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (isFavorite) AuraGreen.copy(alpha = 0.22f)
                            else Color.White.copy(alpha = 0.10f)
                        )
                        .border(
                            width = 0.8.dp,
                            color = if (isFavorite) AuraGreen.copy(alpha = 0.65f)
                            else Color.White.copy(alpha = 0.24f),
                            shape = CircleShape
                        )
                        .clickable(onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isFavorite) "♥" else "♡",
                        color = if (isFavorite) AuraGreen else Color.White,
                        fontSize = 22.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // High-gloss Liquid Glass control deck with Seek, Shuffle, Prev, Play, Next, Repeat & Sleep Timer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .hazeGlass(
                        input = HazeInput.Sources(playerHazeState),
                        style = glossyLiquidGlassStyle(
                            shape = deckShape,
                            tintColor = Color.White.copy(alpha = 0.08f)
                        )
                    )
                    .clip(deckShape)
                    .border(
                        width = 0.9.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.45f),
                                Color.White.copy(alpha = 0.10f),
                                Color.White.copy(alpha = 0.24f)
                            )
                        ),
                        shape = deckShape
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
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                Slider(
                    value = positionMs.toFloat(),
                    onValueChange = { onSeek(it.toLong()) },
                    valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = AuraGreen,
                        activeTrackColor = AuraGreen,
                        inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatDuration(positionMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Text(
                        text = formatDuration(durationMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Shuffle button
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(
                                if (shuffleEnabled) AuraGreen.copy(alpha = 0.22f)
                                else Color.White.copy(alpha = 0.08f)
                            )
                            .border(
                                width = 0.8.dp,
                                color = if (shuffleEnabled) AuraGreen.copy(alpha = 0.65f)
                                else Color.White.copy(alpha = 0.18f),
                                shape = CircleShape
                            )
                            .clickable(onClick = onToggleShuffle),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "⇄",
                            color = if (shuffleEnabled) AuraGreen else Color.White.copy(alpha = 0.8f),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "|◀",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onPrevious)
                            .padding(12.dp)
                    )

                    Surface(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onTogglePlayPause),
                        color = AuraGreen,
                        shape = CircleShape
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (isPlaying) "II" else "▶",
                                color = Color.Black,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Text(
                        text = "▶|",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onNext)
                            .padding(12.dp)
                    )

                    // Repeat button
                    val repeatActive = repeatMode != RepeatMode.OFF
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(
                                if (repeatActive) AuraGreen.copy(alpha = 0.22f)
                                else Color.White.copy(alpha = 0.08f)
                            )
                            .border(
                                width = 0.8.dp,
                                color = if (repeatActive) AuraGreen.copy(alpha = 0.65f)
                                else Color.White.copy(alpha = 0.18f),
                                shape = CircleShape
                            )
                            .clickable(onClick = onCycleRepeat),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (repeatMode == RepeatMode.ONE) "↻1" else "↻",
                            color = if (repeatActive) AuraGreen else Color.White.copy(alpha = 0.8f),
                            fontSize = if (repeatMode == RepeatMode.ONE) 13.sp else 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Sleep Timer pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    val timerActive = sleepTimerLabel != null
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (timerActive) AuraGreen.copy(alpha = 0.18f)
                                else Color.White.copy(alpha = 0.08f)
                            )
                            .border(
                                width = 0.75.dp,
                                color = if (timerActive) AuraGreen.copy(alpha = 0.55f)
                                else Color.White.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(50)
                            )
                            .clickable(onClick = onOpenSleepTimer)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "⏾",
                            color = if (timerActive) AuraGreen else Color.White.copy(alpha = 0.8f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = sleepTimerLabel ?: "Sleep Timer",
                            color = if (timerActive) AuraGreen else Color.White.copy(alpha = 0.82f),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (timerActive) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
