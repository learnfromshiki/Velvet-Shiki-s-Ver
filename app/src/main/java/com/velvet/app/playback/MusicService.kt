package com.velvet.app.playback

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.velvet.app.data.AppContainer
import com.velvet.app.data.VelvetDatabase
import com.velvet.app.data.ListeningSessionEntity
import com.velvet.app.data.PlayEventEntity
import com.velvet.core.SongItem
import com.velvet.core.completionPercent
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Owns ExoPlayer + the media session (M2 playback core).
 * Background playback and lock-screen/notification controls come from MediaLibraryService:
 * while playing, Android shows the media notification automatically.
 * Extractors: ProgressiveMediaSource's defaults already include Matroska (webm/opus)
 * and FragmentedMp4 (m4a) — see docs/features/player.md.
 * Note Media3 1.5.1 API: the session type is nested — MediaLibraryService.MediaLibrarySession.
 */
class MusicService : MediaLibraryService() {

    private var session: MediaLibraryService.MediaLibrarySession? = null
    private var player: ExoPlayer? = null
    private lateinit var container: AppContainer
    private lateinit var resolver: StreamResolver
    private val statsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Video mode runs on the main thread (player queue rebuilds) after IO resolution. */
    private val videoScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Custom session command behind the notification heart button. */
    private val likeCommand = SessionCommand(ACTION_LIKE, Bundle.EMPTY)

    /** Custom session command for the Now Playing Audio/Video toggle. */
    private val videoCommand = SessionCommand(ACTION_SET_VIDEO, Bundle.EMPTY)

    // Video mode: the user wants the music video, and the song whose queue item currently
    // carries the video track (merged into the audio source). Null while in audio mode.
    private var videoRequested = false
    private var videoEnabledSongId: String? = null
    private var videoApplyJob: kotlinx.coroutines.Job? = null

    /** Liked song ids mirrored from Room, so the heart state needs no DB read on the main thread. */
    private var likedIds: Set<String> = emptySet()

    // Stats tracking: accumulate actual playing time per song, then persist a listening
    // session (>= 5 s, skips included) plus the legacy play event (>= 30 s, Library stats).
    private var statsSongId: String? = null
    private var statsTitle: String = ""
    private var statsSubtitle: String = ""
    private var statsThumbnail: String? = null
    private var statsArtistBrowseId: String? = null
    private var statsTrackDurationMs: Long = 0
    private var statsAccumulatedMs: Long = 0
    private var statsSegmentStartMs: Long? = null
    private var statsStartedAtMs: Long = 0
    private var statsHadError = false
    private var statsIsReplay = false
    private var lastFinishedSongId: String? = null
    private var lastFinishedAtMs: Long = 0

    /** Set in onDestroy: the final session write must outlive the cancelled stats scope. */
    private var destroying = false

    override fun onCreate() {
        super.onCreate()
        container = AppContainer.get(applicationContext)
        resolver = StreamResolver(
            qualityProvider = { container.audioQuality() },
        )
        // Persistent chunk cache in front of the network resolver: downloaded
        // regions (the seek bar's white buffered segment) survive seeks, track
        // changes and restarts instead of being re-fetched (and re-failing at
        // segment boundaries) every time.
        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(PlayerCacheHolder.get(this))
            // A5: downloaded songs are served from disk (offline) ahead of any streaming.
            .setUpstreamDataSourceFactory(
                ResolvingDataSourceFactory(
                    context = this,
                    resolver = resolver,
                    localSourceProvider = { songId -> container.downloader.localSource(songId) },
                )
            )
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        // Video track source: separate resolving factory (video-only formats) and a
        // separate cache key, so it never collides with the audio chunks of the song.
        val videoCacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(PlayerCacheHolder.get(this))
            .setUpstreamDataSourceFactory(
                ResolvingDataSourceFactory(
                    context = this,
                    resolver = resolver,
                    video = true,
                )
            )
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val audioMediaSourceFactory = ProgressiveMediaSource.Factory(cacheDataSourceFactory)
        val videoMediaSourceFactory = ProgressiveMediaSource.Factory(videoCacheDataSourceFactory)
        // Queue items stay the same audio items (uri = songId). Only the current item gets
        // EXTRA_VIDEO_MODE=true; this factory then merges its video-only track with the
        // normal audio source (audio first: MergingMediaSource keeps the first item).
        // Bigger AudioTrack buffer (750ms of audio): the default (~250ms) pops when the
        // renderer thread is delayed (GC, disk cache writes, network windows), heard as
        // rhythmic crackle. Latency cost is irrelevant for music.
        val bufferSizeProvider = DefaultAudioSink.AudioTrackBufferSizeProvider {
                minBufferSize, pcmFrameSize, sampleRate, _, _, bufferSizeIncrement, _ ->
            val target = maxOf(minBufferSize.toLong(), pcmFrameSize.toLong() * sampleRate * 3L / 4L)
            if (bufferSizeIncrement > 0) {
                (((target + bufferSizeIncrement - 1) / bufferSizeIncrement) * bufferSizeIncrement).toInt()
            } else {
                target.toInt()
            }
        }
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setAudioTrackBufferSizeProvider(bufferSizeProvider)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .build()
        }
        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(VideoMediaSourceFactory(audioMediaSourceFactory, videoMediaSourceFactory))
            .setRenderersFactory(renderersFactory)
            // Start (or restart after a source switch) once ~1s of media is buffered instead
            // of the 2.5s default. The audio->video switch has to load the video track, and
            // a shorter start threshold keeps that pause short. The 50s maximum buffer and
            // the 5s after-rebuffer threshold are unchanged.
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(50_000, 50_000, 1_000, 5_000)
                    .build()
            )
            // Keep the CPU and Wi-Fi awake while playing, so music and song changes
            // keep working when the phone is locked and the screen is off.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        exoPlayer.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true, // handle audio focus (pause on calls/other apps)
        )
        exoPlayer.addListener(object : androidx.media3.common.Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                // UI shows its own message via controller listener; log the cause here for logcat.
                Log.e(TAG, "Playback error: ${error.errorCodeName}: ${error.message}", error.cause)
            }
        })
        exoPlayer.addListener(statsListener())
        // Video mode follows the current song: a new current item without the video flag
        // (next/previous, natural advance, new queue) gets the video track when the user
        // is still in video mode. Rebuilds triggered by our own queue edits already carry
        // the flag on the current item, so they are skipped here.
        exoPlayer.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val hasVideoFlag =
                    mediaItem?.mediaMetadata?.extras?.getBoolean(PlayerConnection.EXTRA_VIDEO_MODE, false) == true
                if (!hasVideoFlag) videoEnabledSongId = null
                if (videoRequested && !hasVideoFlag && mediaItem != null) {
                    applyVideoToCurrent()
                }
            }
        })
        player = exoPlayer
        val callback = object : MediaLibraryService.MediaLibrarySession.Callback {
            /** Keep the defaults (transport + library browsing) and expose the like command. */
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                // The service is exported so the system (notification, lock screen, Android Auto,
                // Assistant) and Velvet itself can reach it. Every other installed app is
                // rejected here, so no third-party app can play, pause, skip or change likes.
                if (!isAllowedController(controller)) {
                    return MediaSession.ConnectionResult.reject()
                }
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(
                        MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                            .buildUpon()
                            .add(likeCommand)
                            .add(videoCommand)
                            .build()
                    )
                    // Do NOT restrict the player commands here. The default
                    // (DEFAULT_PLAYER_COMMANDS, all commands) is intersected live with
                    // the player's commands. A snapshot of player.availableCommands taken
                    // at connect time misses the seek commands (no item loaded yet), so
                    // next/previous and the seek bar silently did nothing. The video
                    // surface command is already in ExoPlayer's permanent commands.
                    .build()
            }

            /** Notification heart tap: toggle the like for the track being played. */
            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                if (customCommand.customAction == ACTION_LIKE) {
                    toggleLikeCurrentSong()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                if (customCommand.customAction == ACTION_SET_VIDEO) {
                    if (args.getBoolean(EXTRA_VIDEO_ENABLED, false)) requestVideoMode() else leaveVideoMode()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }
        }
        session = MediaLibraryService.MediaLibrarySession.Builder(this, exoPlayer, callback)
            // Notification/lock-screen artwork: sharpened urls from PlayerConnection, with a
            // known-good fallback when the requested variant does not exist.
            .setBitmapLoader(CacheBitmapLoader(ArtworkBitmapLoader(DataSourceBitmapLoader(this))))
            .build()
        // Heart state follows the likes table (changed here or anywhere in the UI).
        statsScope.launch {
            container.likeDao.observeLikedIds()
                .catch { }
                .collect { ids ->
                    likedIds = ids.toSet()
                    withContext(Dispatchers.Main) { updateLikeButton() }
                }
        }
    }

    /**
     * Trusted controllers (system, notification listeners, Velvet itself) and system media
     * controllers (lock screen / System UI, including legacy platform controllers) may control
     * playback. Other installed third-party apps are rejected.
     */
    private fun isAllowedController(controller: MediaSession.ControllerInfo): Boolean {
        if (controller.isTrusted) return true
        val pkg = controller.packageName
        if (pkg == packageName) return true
        if (pkg == LEGACY_MEDIA_CONTROLLER || pkg == SYSTEM_UI_PACKAGE) return true
        if (controller.uid == android.os.Process.SYSTEM_UID || controller.uid == 1000) return true
        return runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            val systemFlags = android.content.pm.ApplicationInfo.FLAG_SYSTEM or
                android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
            (info.flags and systemFlags) != 0
        }.getOrDefault(false)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibraryService.MediaLibrarySession? = session

    /**
     * Swiping the app out of Recents stops playback by default (Settings has a
     * "Keep playing after closing the app" toggle). The persisted queue snapshot
     * stays, so the next launch restores the queue paused instead of auto-playing.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        statsScope.launch {
            val keepPlaying = runCatching { container.keepPlayingAfterClose() }.getOrDefault(false)
            if (!keepPlaying) {
                withContext(Dispatchers.Main) {
                    player?.let {
                        it.pause()
                        it.stop()
                    }
                    videoRequested = false
                    videoEnabledSongId = null
                    videoApplyJob?.cancel()
                    VideoModeState.setOff()
                    stopSelf()
                }
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun statsListener() = object : androidx.media3.common.Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            if (playing) {
                statsSegmentStartMs = System.currentTimeMillis()
            } else {
                accumulateSegment()
            }
        }

        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            // Playlist edits around the current item (radio append, reorder) can re-emit
            // the same item: that is not a new listening session.
            // The media id is the song id even when the item's URI points at the song's
            // official music video streams, so the same song keeps one session.
            val newId = mediaItem?.let { item ->
                item.mediaId.takeIf { it.isNotBlank() }
                    ?: item.requestMetadata.mediaUri?.toString()
                    ?: item.localConfiguration?.uri?.toString()
            }
            if (reason == androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                newId != null && newId == statsSongId
            ) return
            finishCurrentSong(reason)
            beginSession(mediaItem, reason)
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == androidx.media3.common.Player.STATE_READY) {
                // Capture the real duration while this item is still current.
                player?.duration?.takeIf { it > 0 && it != androidx.media3.common.C.TIME_UNSET }
                    ?.let { statsTrackDurationMs = it }
            }
            if (state == androidx.media3.common.Player.STATE_ENDED) finishCurrentSong(null)
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            // An auto-skip after an error is not a user skip: never a negative taste signal.
            statsHadError = true
        }
    }

    /** Start tracking the item that just became current. */
    private fun beginSession(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
        if (mediaItem == null) {
            statsSongId = null
            return
        }
        val metadata = mediaItem.mediaMetadata
        statsSongId = mediaItem.requestMetadata.mediaUri?.toString()
            ?: mediaItem.localConfiguration?.uri?.toString()
        statsTitle = metadata.title?.toString().orEmpty()
        statsSubtitle = metadata.artist?.toString().orEmpty()
        statsThumbnail = metadata.artworkUri?.toString()
        statsArtistBrowseId = metadata.extras?.getString(PlayerConnection.EXTRA_ARTIST_BROWSE_ID)
        statsTrackDurationMs = metadata.extras?.getLong(PlayerConnection.EXTRA_DURATION_MS, 0L) ?: 0L
        statsAccumulatedMs = 0
        statsStartedAtMs = System.currentTimeMillis()
        statsHadError = false
        statsIsReplay = reason == androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT ||
            (statsSongId != null && statsSongId == lastFinishedSongId &&
                statsStartedAtMs - lastFinishedAtMs < 30 * 60_000L)
        statsSegmentStartMs = if (player?.isPlaying == true) System.currentTimeMillis() else null
        updateLikeButton()
    }

    private fun accumulateSegment() {
        val start = statsSegmentStartMs ?: return
        statsAccumulatedMs += System.currentTimeMillis() - start
        statsSegmentStartMs = null
    }

    /**
     * Persist the session that just ended (if anything was heard) and keep the legacy
     * >= 30 s play event for Library stats. [transitionReason] is the Media3 reason when
     * called from a media-item transition, null when playback ended or the service is
     * being destroyed. The reason is what separates a natural end from a skip, a queue
     * edit, a repeat (replay) and an error auto-skip.
     */
    private fun finishCurrentSong(transitionReason: Int?) {
        accumulateSegment()
        val songId = statsSongId ?: run {
            statsAccumulatedMs = 0
            return
        }
        val total = statsAccumulatedMs
        val endedAt = System.currentTimeMillis()
        // Snapshot NOW: the coroutine below runs later, after the next track's
        // transition may already have overwritten these fields.
        val title = statsTitle
        val subtitle = statsSubtitle
        val thumbnail = statsThumbnail
        val artistBrowseId = statsArtistBrowseId
        val trackDuration = statsTrackDurationMs
        val hadError = statsHadError
        val isReplay = statsIsReplay
        // Reset immediately: a second callback (STATE_ENDED then transition) must not double-log.
        statsSongId = null
        statsAccumulatedMs = 0
        statsSegmentStartMs = null
        if (total < 5_000L) return
        lastFinishedSongId = songId
        lastFinishedAtMs = endedAt
        val endReason = when {
            hadError -> "ERROR"
            player?.playbackState == androidx.media3.common.Player.STATE_ENDED -> "COMPLETED"
            transitionReason == androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> "COMPLETED"
            transitionReason == androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> "COMPLETED"
            transitionReason == androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED -> "QUEUE_CHANGED"
            transitionReason == androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> "SKIPPED"
            else -> "STOPPED"
        }
        val session = ListeningSessionEntity(
            songId = songId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumbnail,
            artistBrowseId = artistBrowseId,
            startedAtMs = statsStartedAtMs.takeIf { it > 0 } ?: endedAt,
            endedAtMs = endedAt,
            listenedMs = total,
            trackDurationMs = trackDuration,
            completionPct = completionPercent(total, trackDuration),
            endReason = endReason,
            source = "QUEUE",
            isReplay = isReplay,
        )
        val event = if (total >= 30_000L) PlayEventEntity(
            songId = songId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumbnail,
            playedAtMs = endedAt,
            durationMs = total,
        ) else null
        val db = VelvetDatabase.get(applicationContext)
        // The final write on destroy must survive statsScope.cancel().
        val scope = if (destroying) CoroutineScope(Dispatchers.IO) else statsScope
        scope.launch {
            runCatching { db.listeningSessionDao().insert(session) }
                .onFailure { Log.w(TAG, "Listening session insert failed: ${it.message}") }
            if (event != null) {
                runCatching { db.playEventDao().insert(event) }
                // A2: catalogue the played song so likes/playlists can reference it (FK target).
                runCatching {
                    db.songDao().upsert(
                        com.velvet.app.data.SongEntity(
                            songId = songId,
                            title = title,
                            artistName = subtitle,
                            thumbnailUrl = thumbnail,
                            durationMs = trackDuration.takeIf { it > 0 },
                            updatedAtMs = System.currentTimeMillis(),
                        )
                    )
                }
                Log.i(TAG, "Logged play event: $songId (${total}ms)")
            }
            // The persistent mirror must include the last session of a dying service.
            if (destroying) runCatching { container.persistence.flushNow() }
        }
    }

    /** Refresh the notification heart: filled when the current track is liked. */
    private fun updateLikeButton() {
        val s = session ?: return
        val songId = s.player.currentMediaItem?.mediaId ?: return
        val liked = songId in likedIds
        s.setMediaButtonPreferences(
            listOf(
                CommandButton.Builder(
                    if (liked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
                )
                    .setSessionCommand(likeCommand)
                    .setDisplayName(if (liked) "Unlike" else "Like")
                    .build()
            )
        )
    }

    /** Toggle the like for the current track (notification action); catalogues it first. */
    private fun toggleLikeCurrentSong() {
        val item = session?.player?.currentMediaItem ?: return
        val metadata = item.mediaMetadata
        val songId = item.mediaId.takeIf { it.isNotBlank() }
            ?: item.localConfiguration?.uri?.toString().orEmpty()
        if (songId.isBlank()) return
        val song = SongItem(
            id = songId,
            title = metadata.title?.toString().orEmpty(),
            subtitle = metadata.artist?.toString().orEmpty(),
            thumbnailUrl = metadata.artworkUri?.toString(),
            durationMs = metadata.extras?.getLong(PlayerConnection.EXTRA_DURATION_MS, -1L)
                ?.takeIf { it > 0 },
        )
        statsScope.launch {
            runCatching { container.libraryRepository.toggleLike(song) }
                .onFailure { Log.w(TAG, "Notification like toggle failed: ${it.message}") }
        }
    }

    /**
     * Video mode on: resolve the current song's video track in the background, then rebuild
     * the queue with only the current item flagged for the merged video+audio source. The
     * position and play state are kept so the switch happens in place.
     */
    private fun requestVideoMode() {
        val p = player ?: return
        if (p.currentMediaItem == null) return
        videoRequested = true
        applyVideoToCurrent()
    }

    /** Video mode off: turn the current song's video track off and stay on the same source. */
    private fun leaveVideoMode() {
        videoRequested = false
        videoApplyJob?.cancel()
        videoApplyJob = null
        val hadActive = videoEnabledSongId != null
        videoEnabledSongId = null
        val p = player
        val currentItem = p?.currentMediaItem
        val currentHasVideo =
            currentItem?.mediaMetadata?.extras?.getBoolean(PlayerConnection.EXTRA_VIDEO_MODE, false) == true
        if (p != null && currentHasVideo) {
            // Keep the already loaded audio+video item playing and switch its video track
            // off in place. Rebuilding the queue to the audio-only item stopped the player
            // and buffered the song again (a pause with a loading spinner).
            setVideoTrackEnabled(p, false)
        } else if (hadActive) {
            rebuildQueueWithoutVideo()
        }
        VideoModeState.setOff()
    }

    /** Switch the current item's video track on or off in place (no queue rebuild). */
    private fun setVideoTrackEnabled(p: Player, enabled: Boolean) {
        val wanted = p.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled)
            .build()
        if (wanted != p.trackSelectionParameters) p.trackSelectionParameters = wanted
    }

    private fun applyVideoToCurrent() {
        val p = player ?: return
        val item = p.currentMediaItem ?: return
        val songId = item.mediaId.takeIf { it.isNotBlank() }
            ?: item.localConfiguration?.uri?.toString()?.takeIf { it.isNotBlank() }
            ?: return
        val currentHasFlag =
            item.mediaMetadata.extras?.getBoolean(PlayerConnection.EXTRA_VIDEO_MODE, false) == true
        if (videoRequested && currentHasFlag) {
            // The current item already carries the merged audio+video source (its video
            // track was only switched off when the user chose audio). Turn the video track
            // back on in place: no lookup, no queue rebuild, no re-buffer, audio keeps going.
            videoEnabledSongId = songId
            VideoModeState.setActive(songId)
            videoApplyJob?.cancel()
            videoApplyJob = videoScope.launch {
                VideoModeState.awaitSurface(SURFACE_WAIT_MS)
                if (!videoRequested) return@launch
                val live = player ?: return@launch
                val nowItem = live.currentMediaItem ?: return@launch
                val nowId = nowItem.mediaId.takeIf { it.isNotBlank() }
                    ?: nowItem.localConfiguration?.uri?.toString()
                if (nowId != songId) return@launch
                setVideoTrackEnabled(live, true)
            }
            return
        }
        val metadata = item.mediaMetadata
        val title = metadata.title?.toString().orEmpty()
        val artist = metadata.artist?.toString().orEmpty()
        val videoType = metadata.extras?.getString(PlayerConnection.EXTRA_VIDEO_TYPE)
        videoApplyJob?.cancel()
        VideoModeState.setPending(songId)
        videoApplyJob = videoScope.launch {
            val resolution = withContext(Dispatchers.IO) {
                runCatching { resolver.resolveMusicVideo(songId, title, artist, videoType) }
            }
            if (!videoRequested) return@launch
            val live = player ?: return@launch
            val current = live.currentMediaItem ?: return@launch
            val liveId = current.mediaId.takeIf { it.isNotBlank() }
                ?: current.localConfiguration?.uri?.toString()
            if (liveId != songId) {
                // The track changed while the video was being resolved: try the new one.
                applyVideoToCurrent()
                return@launch
            }
            if (resolution.isFailure) {
                videoRequested = false
                videoEnabledSongId = null
                rebuildQueueWithoutVideo()
                val reason = resolution.exceptionOrNull()?.message
                    ?.takeIf { it.isNotBlank() }
                    ?: "Couldn't load the music video. Check your connection and try again."
                VideoModeState.setOff(reason)
                return@launch
            }
            // An art track (still cover) is replaced by the song's official music video when
            // one is found; the song's own id stays on the queue item.
            val sourceId = resolution.getOrNull()?.sourceId?.takeIf { it.isNotBlank() } ?: songId
            // Show the video panel first and suspend until its Surface is ready: Media3 starts
            // the video decoder only when a valid output surface already exists before the
            // merged item is prepared.
            VideoModeState.setActive(songId)
            if (!VideoModeState.awaitSurface(SURFACE_WAIT_MS)) {
                Log.w(TAG, "Video surface not ready after ${SURFACE_WAIT_MS}ms; preparing video anyway")
            }
            if (!videoRequested) return@launch
            val nowItem = live.currentMediaItem ?: return@launch
            val nowId = nowItem.mediaId.takeIf { it.isNotBlank() }
                ?: nowItem.localConfiguration?.uri?.toString()
            if (nowId != songId) {
                applyVideoToCurrent()
                return@launch
            }
            // A previous switch to audio may have left the player's video track disabled.
            setVideoTrackEnabled(live, true)
            val index = live.currentMediaItemIndex
            val position = live.currentPosition
            val wasPlaying = live.playWhenReady || live.isPlaying
            val items = (0 until live.mediaItemCount).map { i ->
                val original = live.getMediaItemAt(i)
                val originalExtras = original.mediaMetadata.extras
                val hadFlag =
                    originalExtras?.getBoolean(PlayerConnection.EXTRA_VIDEO_MODE, false) == true
                val hadSource = originalExtras?.getString(PlayerConnection.EXTRA_VIDEO_SOURCE_ID)
                val enable = i == index
                val wantedSource = if (enable) sourceId else null
                if (hadFlag == enable && hadSource == wantedSource && original.usesOwnSongUri()) {
                    original
                } else {
                    original.withVideoExtras(enable, wantedSource)
                }
            }
            // Set before setMediaItems: the playlist-changed transition then sees the flag
            // and does not schedule a second video apply.
            videoEnabledSongId = songId
            live.setMediaItems(items, index, position)
            live.prepare()
            if (wasPlaying) live.play()
            VideoModeState.setActive(songId)
        }
    }

    /**
     * Clear the video flag and video source id from every queue item and keep the current
     * position and play state.
     */
    private fun rebuildQueueWithoutVideo() {
        val p = player ?: return
        if (p.mediaItemCount == 0) return
        val index = p.currentMediaItemIndex
        val position = p.currentPosition
        val wasPlaying = p.playWhenReady || p.isPlaying
        var changed = false
        val items = (0 until p.mediaItemCount).map { i ->
            val original = p.getMediaItemAt(i)
            val extras = original.mediaMetadata.extras
            val hadFlag = extras?.getBoolean(PlayerConnection.EXTRA_VIDEO_MODE, false) == true
            val hadSource = extras?.getString(PlayerConnection.EXTRA_VIDEO_SOURCE_ID) != null
            val mergedItem = original.localConfiguration?.customCacheKey
                ?.startsWith(PlayerConnection.EXTRA_VIDEO_MODE) == true
            if (hadFlag || hadSource || mergedItem || !original.usesOwnSongUri()) {
                changed = true
                original.withVideoExtras(enable = false, sourceId = null)
            } else {
                original
            }
        }
        if (!changed) return
        p.setMediaItems(items, index, position)
        p.prepare()
        if (wasPlaying) p.play()
    }

    /**
     * True when the queue item still points at the song itself (media id as URI and cache
     * key). A video-mode item reports the merged source's audio half, whose URI and cache key
     * point at the official music video's streams instead; rebuilds must reset that.
     */
    private fun MediaItem.usesOwnSongUri(): Boolean {
        val songId = mediaId.takeIf { it.isNotBlank() } ?: return true
        return localConfiguration?.uri?.toString() == songId &&
            localConfiguration?.customCacheKey == songId
    }

    /**
     * Copy of this queue item with the video flag (and optional video source id) set, and
     * its URI and cache key always back on the song's own id. The source factory reads the
     * extras to decide which streams play; the queue itself always names the song.
     */
    private fun MediaItem.withVideoExtras(enable: Boolean, sourceId: String?): MediaItem {
        val extras = Bundle(mediaMetadata.extras ?: Bundle())
        extras.putBoolean(PlayerConnection.EXTRA_VIDEO_MODE, enable)
        if (enable && sourceId != null) {
            extras.putString(PlayerConnection.EXTRA_VIDEO_SOURCE_ID, sourceId)
        } else {
            extras.remove(PlayerConnection.EXTRA_VIDEO_SOURCE_ID)
        }
        var builder = buildUpon()
            .setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build())
        val songId = mediaId.takeIf { it.isNotBlank() }
        if (songId != null && !usesOwnSongUri()) {
            builder = builder.setUri(songId).setCustomCacheKey(songId)
        }
        return builder.build()
    }

    /**
     * Source factory for the queue: plain audio items play as before; an item flagged with
     * [PlayerConnection.EXTRA_VIDEO_MODE] becomes a MergingMediaSource of its audio-only
     * source and a video-only source (fake velvetvideo:// URI, separate cache key).
     * The audio source comes first so the merged item keeps the song's own MediaItem (id,
     * metadata) for the queue, likes and radio. When the item carries
     * [PlayerConnection.EXTRA_VIDEO_SOURCE_ID] (the song's official music video), both halves
     * use that video's streams and the song's own id stays the item's media id.
     */
    private class VideoMediaSourceFactory(
        private val audio: MediaSource.Factory,
        private val video: MediaSource.Factory,
    ) : MediaSource.Factory {
        override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider): MediaSource.Factory {
            audio.setDrmSessionManagerProvider(provider)
            video.setDrmSessionManagerProvider(provider)
            return this
        }

        override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy): MediaSource.Factory {
            audio.setLoadErrorHandlingPolicy(policy)
            video.setLoadErrorHandlingPolicy(policy)
            return this
        }

        override fun getSupportedTypes(): IntArray = audio.supportedTypes

        override fun createMediaSource(mediaItem: MediaItem): MediaSource {
            val extras = mediaItem.mediaMetadata.extras
            val wantsVideo =
                extras?.getBoolean(PlayerConnection.EXTRA_VIDEO_MODE, false) == true
            if (!wantsVideo) return audio.createMediaSource(mediaItem)
            val songId = mediaItem.mediaId.takeIf { it.isNotBlank() }
                ?: mediaItem.localConfiguration?.uri?.toString()?.takeIf { it.isNotBlank() }
                ?: return audio.createMediaSource(mediaItem)
            val sourceId = extras?.getString(PlayerConnection.EXTRA_VIDEO_SOURCE_ID)
                ?.takeIf { it.isNotBlank() } ?: songId
            val audioSource = if (sourceId == songId) {
                audio.createMediaSource(mediaItem)
            } else {
                // Official music video: its own audio plays with its video. Stats still count
                // for the song through requestMetadata.mediaUri; the media id is unchanged.
                audio.createMediaSource(
                    mediaItem.buildUpon()
                        .setUri(sourceId)
                        .setCustomCacheKey("${PlayerConnection.EXTRA_VIDEO_MODE}_audio:$sourceId")
                        .setRequestMetadata(
                            MediaItem.RequestMetadata.Builder()
                                .setMediaUri(Uri.parse(songId))
                                .build()
                        )
                        .build()
                )
            }
            val videoItem = mediaItem.buildUpon()
                .setUri("${ResolvingDataSource.VIDEO_SCHEME}://$sourceId")
                .setCustomCacheKey("${PlayerConnection.EXTRA_VIDEO_MODE}:$sourceId")
                .build()
            val videoSource = video.createMediaSource(videoItem)
            return MergingMediaSource(audioSource, videoSource)
        }
    }

    override fun onDestroy() {
        destroying = true
        videoRequested = false
        videoApplyJob?.cancel()
        videoScope.cancel()
        VideoModeState.setOff()
        // Close any in-flight listening session before the stats scope is cancelled.
        finishCurrentSong(null)
        statsScope.cancel()
        session?.run { release() }
        player?.release()
        PlayerCacheHolder.release()
        session = null
        player = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "MusicService"

        /** Action of the custom session command used by the notification heart button. */
        const val ACTION_LIKE = "com.velvet.app.action.LIKE"

        /** Custom session command for the Now Playing Audio/Video toggle. */
        const val ACTION_SET_VIDEO = "com.velvet.app.action.SET_VIDEO"

        /** Boolean argument of [ACTION_SET_VIDEO]: true = video mode, false = audio mode. */
        const val EXTRA_VIDEO_ENABLED = "velvet_video_enabled"

        /** Longest wait for the video panel's Surface before the merged item is prepared. */
        private const val SURFACE_WAIT_MS = 2_000L

        /** Package name Media3 reports for legacy platform media controllers. */
        private const val LEGACY_MEDIA_CONTROLLER = "android.media.session.MediaController"
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    }
}
