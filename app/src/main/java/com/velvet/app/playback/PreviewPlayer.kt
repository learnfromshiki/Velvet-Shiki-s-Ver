package com.velvet.app.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.velvet.core.SongItem

/**
 * Short song preview for pickers (Add to this playlist): plays one song for a few seconds
 * and stops, so the user can hear if they like it before adding it.
 *
 * It uses its own small ExoPlayer with the same ResolvingDataSource as normal playback
 * (fake uri = songId), so it needs no queue change in MusicService. It asks for audio
 * focus, so music that is already playing pauses while the preview runs.
 */
class PreviewPlayer(context: Context) {

    /** Song id of the preview that is loading or playing, or null when idle. */
    var previewingId by mutableStateOf<String?>(null)
        private set
    /** True while the preview is actually playing (false while loading or stopped). */
    var isPlaying by mutableStateOf(false)
        private set
    /** Plain message when the preview could not play, or null. */
    var error by mutableStateOf<String?>(null)
        private set

    private val resolver = StreamResolver()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stopRunnable = Runnable { stop() }
    private var released = false

    private val player: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(
            ProgressiveMediaSource.Factory(ResolvingDataSourceFactory(context, resolver))
        )
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(30_000, 30_000, 1_000, 3_000)
                .build()
        )
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true, // asks for audio focus: normal music pauses during the preview
        )
        .build()

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(e: androidx.media3.common.PlaybackException) {
                android.util.Log.w("PreviewPlayer", "Preview failed: ${e.message}")
                error = "Couldn't play this preview."
                previewingId = null
                isPlaying = false
            }
        })
    }

    /** Tap on the artwork: play a short preview, or stop it if this song is already previewing. */
    fun toggle(song: SongItem) {
        if (released) return
        if (previewingId == song.id) {
            stop()
            return
        }
        if (song.id.isBlank()) return
        mainHandler.removeCallbacks(stopRunnable)
        error = null
        previewingId = song.id
        // Start near the chorus (about a quarter in) when the length is known, so the
        // listener hears the part they likely remember. Short songs start from the top.
        val duration = song.durationMs ?: 0L
        val startMs = if (duration > 60_000L) {
            minOf(duration / 4, (duration - PREVIEW_MS - 5_000L).coerceAtLeast(0L))
        } else {
            0L
        }
        val item = MediaItem.Builder()
            .setMediaId(song.id)
            .setUri(song.id)
            .build()
        player.setMediaItem(item, startMs)
        player.prepare()
        player.play()
        mainHandler.postDelayed(stopRunnable, PREVIEW_MS)
    }

    /** Stop the running preview and clear the preview state. */
    fun stop() {
        mainHandler.removeCallbacks(stopRunnable)
        runCatching {
            player.stop()
            player.clearMediaItems()
        }
        previewingId = null
        isPlaying = false
    }

    /** Free the preview player (dialog closed). */
    fun release() {
        released = true
        mainHandler.removeCallbacks(stopRunnable)
        runCatching { player.release() }
        previewingId = null
        isPlaying = false
    }

    companion object {
        /** How long one preview plays. */
        const val PREVIEW_MS = 20_000L
    }
}
