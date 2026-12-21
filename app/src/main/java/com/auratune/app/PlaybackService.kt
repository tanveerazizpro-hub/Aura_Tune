package com.auratune.app

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

object OnlineQueueBridge {
    @Volatile
    var isOnlineActive: Boolean = false

    @Volatile
    var onNext: (() -> Unit)? = null

    @Volatile
    var onPrevious: (() -> Unit)? = null
}

class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        val httpFactory = DataSource.Factory {
            val headers = StreamHeaders.currentHeaders
            val factory = DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
            if (headers.isNotEmpty()) {
                factory.setDefaultRequestProperties(headers)
            }
            factory.createDataSource()
        }

        val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        val player = object : ForwardingPlayer(exoPlayer) {
            override fun getAvailableCommands(): Player.Commands {
                val base = super.getAvailableCommands()
                return if (OnlineQueueBridge.isOnlineActive) {
                    base.buildUpon()
                        .add(Player.COMMAND_SEEK_TO_NEXT)
                        .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                        .build()
                } else {
                    base
                }
            }

            override fun isCommandAvailable(command: Int): Boolean {
                if (OnlineQueueBridge.isOnlineActive && (
                        command == Player.COMMAND_SEEK_TO_NEXT ||
                            command == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ||
                            command == Player.COMMAND_SEEK_TO_PREVIOUS ||
                            command == Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
                        )
                ) {
                    return true
                }
                return super.isCommandAvailable(command)
            }

            override fun hasNextMediaItem(): Boolean {
                return if (OnlineQueueBridge.isOnlineActive) true else super.hasNextMediaItem()
            }

            override fun hasPreviousMediaItem(): Boolean {
                return if (OnlineQueueBridge.isOnlineActive) true else super.hasPreviousMediaItem()
            }

            override fun seekToNext() {
                if (OnlineQueueBridge.isOnlineActive && OnlineQueueBridge.onNext != null) {
                    OnlineQueueBridge.onNext?.invoke()
                } else {
                    super.seekToNext()
                }
            }

            override fun seekToNextMediaItem() {
                if (OnlineQueueBridge.isOnlineActive && OnlineQueueBridge.onNext != null) {
                    OnlineQueueBridge.onNext?.invoke()
                } else {
                    super.seekToNextMediaItem()
                }
            }

            override fun seekToPrevious() {
                if (OnlineQueueBridge.isOnlineActive && OnlineQueueBridge.onPrevious != null) {
                    OnlineQueueBridge.onPrevious?.invoke()
                } else {
                    super.seekToPrevious()
                }
            }

            override fun seekToPreviousMediaItem() {
                if (OnlineQueueBridge.isOnlineActive && OnlineQueueBridge.onPrevious != null) {
                    OnlineQueueBridge.onPrevious?.invoke()
                } else {
                    super.seekToPreviousMediaItem()
                }
            }
        }

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 ||
            player.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
