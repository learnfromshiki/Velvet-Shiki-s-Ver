package com.velvet.app.playback

import com.velvet.core.AudioFormat
import com.velvet.core.AudioQuality
import com.velvet.core.PlayerResult
import com.velvet.core.VideoFormat
import com.velvet.core.YouTube
import com.velvet.core.YouTubeClient
import com.velvet.core.isOfficialVideoTitle
import com.velvet.core.pickAudioFormat
import com.velvet.core.pickOfficialMusicVideo
import com.velvet.core.pickVideoFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** A resolved, playable audio stream for a songId (+ the persona that served it, for diagnostics). */
data class ResolvedStream(val format: AudioFormat, val clientName: String? = null)

/**
 * A resolved, playable video-only track for a songId (+ the persona that served it).
 * [sourceId] is the video whose streams play: [songId] itself, or the id of the song's
 * official music video when the song's own video is only a still cover (art track).
 */
data class ResolvedVideo(
    val format: VideoFormat,
    val clientName: String? = null,
    val sourceId: String = "",
    /** The video's own YouTube title, used to tell an official video from a lyric/fan upload. */
    val title: String? = null,
)

/**
 * Just-in-time stream resolving (M2/M5):
 * shared in-memory URL cache (absolute expiry) -> [YouTube.player] cascade -> [pickAudioFormat]
 * using the saved audio-quality preference -> stream check -> cache.
 * The caches live in the companion object so Settings "Clear cache" can evict them
 * from the UI process side (same process as the service in v1).
 * Thread-safe enough for ExoPlayer's single loader thread + occasional reuse.
 *
 * Every fresh resolve checks that the chosen stream URL really serves bytes before the
 * player gets it (one small ranged GET with the same User-Agent playback uses). YouTube
 * can answer a persona with playability OK and still reject that URL for the caller's
 * network; without the check the player received the dead URL, retried, resolved the same
 * dead URL again and skipped to the next song. Now a rejected URL falls through to the
 * next persona, and then to the other formats of every persona that answered, until a
 * working stream is found.
 */
class StreamResolver(
    private val youTube: YouTube = YouTube(),
    private val qualityProvider: suspend () -> AudioQuality = { AudioQuality.AUTO },
    /** Checks that [format]'s url serves bytes (overridable in tests). */
    private val probe: suspend (AudioFormat) -> Boolean = ::probeStreamUrl,
    /** Checks that a video-only format's url serves bytes (overridable in tests). */
    private val probeVideo: suspend (VideoFormat) -> Boolean = ::probeVideoStreamUrl,
) {
    private data class CachedUrl(
        val url: String,
        val expiresAtMs: Long,
        val itag: Int,
        val mimeType: String,
        val contentLength: Long?,
        val clientName: String?,
    )

    private data class CachedVideo(
        val format: VideoFormat,
        val expiresAtMs: Long,
        val clientName: String?,
        val title: String? = null,
    )

    private data class CachedOfficialVideo(val videoId: String, val checkedAtMs: Long)

    /** Resolve [songId] to a playable format or throw [IOException] with a plain-English reason. */
    suspend fun resolve(songId: String): ResolvedStream {
        val now = System.currentTimeMillis()
        urlCache[songId]?.let { cached ->
            if (now < cached.expiresAtMs) {
                return ResolvedStream(
                    AudioFormat(cached.itag, cached.mimeType, 0, cached.url, contentLength = cached.contentLength),
                    cached.clientName,
                )
            }
            urlCache.remove(songId) // expired - refetch (absolute-expiry check, per spec)
        }
        val quality = qualityProvider()
        // Personas that answered playable, with their formats already ordered (best first).
        val answered = mutableListOf<Pair<PlayerResult, List<AudioFormat>>>()
        var lastReason: String? = null
        // Pass 1: each persona in turn, trying only its preferred format.
        for (client in GUEST_CASCADE) {
            val result = youTube.player(songId, onlyClient = client)
            if (!result.isPlayable) {
                lastReason = result.reason ?: result.status
                continue
            }
            val ordered = orderedFormats(result.audioFormats, quality)
            answered += result to ordered
            val format = ordered.firstOrNull() ?: continue
            if (probe(format)) return cacheAndReturn(songId, result, format, now)
            lastReason = "stream rejected"
            android.util.Log.w(
                TAG,
                "Stream rejected: song=$songId itag=${format.itag} persona=${result.clientName}",
            )
        }
        // Pass 2: the remaining formats of every persona that answered (a rejected
        // preferred stream, for example the top opus bitrate, falls back to the next one).
        for ((player, ordered) in answered) {
            for (format in ordered.drop(1)) {
                if (probe(format)) return cacheAndReturn(songId, player, format, now)
                lastReason = "stream rejected"
                android.util.Log.w(
                    TAG,
                    "Stream rejected: song=$songId itag=${format.itag} persona=${player.clientName}",
                )
            }
        }
        if (lastReason == "stream rejected") {
            throw IOException("Couldn't load this song. Check your connection and try again.")
        }
        val why = lastReason ?: "unknown error"
        throw IOException("This song isn't available right now ($why). Try again or pick another song.")
    }

    private fun cacheAndReturn(
        songId: String,
        player: PlayerResult,
        format: AudioFormat,
        now: Long,
    ): ResolvedStream {
        val expiresAt = player.absoluteExpiryMs(now) ?: (now + 5 * 60 * 1000L)
        urlCache[songId] = CachedUrl(format.url!!, expiresAt, format.itag, format.mimeType, format.contentLength, player.clientName)
        return ResolvedStream(format, player.clientName)
    }

    /** Blocking bridge for ExoPlayer's loader thread (DataSource.open is synchronous). */
    fun resolveStreamBlocking(songId: String): ResolvedStream = try {
        runBlocking { resolve(songId) }
    } catch (e: IOException) {
        if (isNetworkError(e)) {
            throw IOException(
                plainMessage(e, "Couldn't load this song. Check your connection and try again.", OFFLINE_SONG),
                e,
            )
        }
        throw e
    } catch (e: Exception) {
        throw IOException(
            plainMessage(e, "Couldn't load this song. Check your connection and try again.", OFFLINE_SONG),
            e,
        )
    }

    /**
     * Resolve the music-video track for [songId]: cache -> persona cascade -> [pickVideoFormat]
     * -> stream probe. Throws [IOException] with a plain-English reason when the song has no
     * video track or no video url works. The audio half of the merged video source is still
     * resolved by [resolve] through the normal audio path.
     */
    suspend fun resolveVideo(songId: String): ResolvedVideo {
        val now = System.currentTimeMillis()
        videoCache[songId]?.let { cached ->
            if (now < cached.expiresAtMs) return ResolvedVideo(cached.format, cached.clientName, title = cached.title)
            videoCache.remove(songId)
        }
        var sawVideo = false
        var rejected = false
        for (client in GUEST_CASCADE) {
            val result = youTube.player(songId, onlyClient = client)
            if (!result.isPlayable) continue
            val ordered = orderedVideoFormats(result.videoFormats)
            if (ordered.isEmpty()) continue
            sawVideo = true
            for (format in ordered) {
                if (probeVideo(format)) {
                    val expiresAt = result.absoluteExpiryMs(now) ?: (now + 5 * 60 * 1000L)
                    videoCache[songId] = CachedVideo(format, expiresAt, result.clientName, result.title)
                    return ResolvedVideo(format, result.clientName, title = result.title)
                }
                rejected = true
                android.util.Log.w(
                    TAG,
                    "Video stream rejected: song=$songId itag=${format.itag} persona=${result.clientName}",
                )
            }
        }
        throw IOException(
            when {
                !sawVideo -> "This song has no music video."
                rejected -> "Couldn't load the music video. Check your connection and try again."
                else -> "This song isn't available right now. Try again or pick another song."
            }
        )
    }

    /** Blocking bridge for the video source (DataSource.open is synchronous). */
    fun resolveVideoBlocking(songId: String): ResolvedVideo = try {
        runBlocking { resolveVideo(songId) }
    } catch (e: IOException) {
        if (isNetworkError(e)) {
            throw IOException(
                plainMessage(e, "Couldn't load the music video. Check your connection and try again.", OFFLINE_VIDEO),
                e,
            )
        }
        throw e
    } catch (e: Exception) {
        throw IOException(
            plainMessage(e, "Couldn't load the music video. Check your connection and try again.", OFFLINE_VIDEO),
            e,
        )
    }

    /**
     * Pick the video to play in Video mode for a song, always the artist's own video.
     *
     * - A song whose own video title already says "Official Video" or "Official Music
     *   Video" plays as is.
     * - Any other own video (art track still cover, lyric video, visualiser, fan upload) is
     *   replaced by the artist's official video when one is found. An art track may swap to
     *   the artist's official video of any kind; a real upload swaps only to a title that
     *   says "Official Video" or "Official Music Video".
     * - Falls back to the song's own video when no official video is found, so nothing that
     *   played before breaks.
     * The official-video choice is cached for a day, so a music video posted later is picked
     * up without an app update.
     */
    suspend fun resolveMusicVideo(
        songId: String,
        title: String,
        artist: String,
        musicVideoType: String?,
    ): ResolvedVideo {
        val own = resolveVideo(songId)
        // YouTube Music marks lyric videos and "unofficial video" uploads as OMV too, so the
        // own video's real title decides: only an "Official Video" stays as it is.
        val alreadyOfficial = isOfficialVideoTitle(own.title.orEmpty())
        if (alreadyOfficial || title.isBlank() || artist.isBlank()) {
            return own.copy(sourceId = songId)
        }
        val artTrack = isArtTrack(musicVideoType, own.format)
        val officialId = cachedOfficialVideo(songId) ?: runCatching {
            pickOfficialMusicVideo(
                songTitle = title,
                songArtist = artist,
                candidates = youTube.videoSearch("$title $artist"),
                excludeId = songId,
                requireOfficialWording = !artTrack,
            )?.id
        }.getOrNull()?.also {
            officialVideoCache[songId] = CachedOfficialVideo(it, System.currentTimeMillis())
        }
        if (officialId == null) return own.copy(sourceId = songId)
        val official = runCatching { resolveVideo(officialId) }.getOrNull()
            ?: return own.copy(sourceId = songId)
        return official.copy(sourceId = officialId)
    }

    /** The official video found for [songId] within the last day, else null (search again). */
    private fun cachedOfficialVideo(songId: String): String? {
        val cached = officialVideoCache[songId] ?: return null
        if (System.currentTimeMillis() - cached.checkedAtMs < OFFICIAL_VIDEO_TTL_MS) return cached.videoId
        officialVideoCache.remove(songId)
        return null
    }

    /** True when a song's own video is a still cover image (art track), not a real music video. */
    private fun isArtTrack(musicVideoType: String?, format: VideoFormat): Boolean {
        if (musicVideoType?.contains("ATV", ignoreCase = true) == true) return true
        val width = format.width ?: return false
        val height = format.height ?: return false
        return width > 0 && width == height
    }

    companion object {
        private const val TAG = "StreamResolver"

        private const val OFFLINE_SONG = "Can't play this song without internet. Connect and try again."
        private const val OFFLINE_VIDEO = "Can't play the video without internet. Connect and try again."

        /** True when the error chain is a network failure (no internet, host not found, timeout). */
        fun isNetworkError(e: Throwable): Boolean = generateSequence(e) { it.cause }.any {
            it is java.net.UnknownHostException ||
                it is java.net.ConnectException ||
                it is java.net.NoRouteToHostException ||
                it is java.net.SocketTimeoutException
        }

        /**
         * Plain-English text for an error. Network failures get [offline]; our own plain
         * messages pass through; raw Java error text never reaches the screen.
         */
        fun plainMessage(
            e: Throwable,
            fallback: String,
            offline: String = "No internet connection. Check your internet and try again.",
        ): String {
            if (isNetworkError(e)) return offline
            val msg = generateSequence(e) { it.cause }
                .mapNotNull { it.message }
                .firstOrNull {
                    it.contains("available") ||
                        it.contains("playable") ||
                        it.contains("Couldn't load") ||
                        it.contains("no music video")
                }
            return msg ?: fallback
        }

        /** Guest personas in the order they are asked; the first working stream wins. */
        private val GUEST_CASCADE = listOf(
            YouTubeClient.VISIONOS_0_1,
            YouTubeClient.VISIONOS,
            YouTubeClient.ANDROID,
            YouTubeClient.ANDROID_VR,
        )

        /** Same User-Agent the playback data source sends, so the check matches real playback. */
        private const val PLAYBACK_USER_AGENT = "Velvet/0.3.0 (Android; Media3)"
        private const val PROBE_BYTES = 64 * 1024
        private const val PROBE_TIMEOUT_MS = 5_000

        // Touched from the UI thread (evict/clear), ExoPlayer's loader thread (blocking resolve)
        // and the downloader's IO thread: must be thread-safe.
        private val urlCache = java.util.concurrent.ConcurrentHashMap<String, CachedUrl>()

        /** Resolved video-only tracks, keyed by songId (kept apart from the audio cache). */
        private val videoCache = java.util.concurrent.ConcurrentHashMap<String, CachedVideo>()

        /** Song id -> official music video found for it (art track or fan upload songs). */
        private val officialVideoCache = java.util.concurrent.ConcurrentHashMap<String, CachedOfficialVideo>()

        /** How long a found official video is trusted before the search runs again (1 day). */
        private const val OFFICIAL_VIDEO_TTL_MS = 24 * 60 * 60 * 1000L

        /**
         * The picked video track first (see [pickVideoFormat]), then the remaining playable
         * tracks: MP4 before webm, highest bitrate first.
         */
        fun orderedVideoFormats(formats: List<VideoFormat>): List<VideoFormat> {
            val best = pickVideoFormat(formats) ?: return emptyList()
            val rest = formats
                .filter { it.url != null && it !== best }
                .sortedWith(
                    compareByDescending<VideoFormat> { it.mimeType.startsWith("video/mp4") }
                        .thenByDescending { it.bitrate }
                )
            return listOf(best) + rest
        }

        /**
         * The chosen format first (see [pickAudioFormat]), then every other playable
         * format: opus by bitrate (highest first), then the remaining codecs by bitrate.
         */
        fun orderedFormats(formats: List<AudioFormat>, quality: AudioQuality): List<AudioFormat> {
            val best = pickAudioFormat(formats, quality) ?: return emptyList()
            val rest = formats
                .filter { it.url != null && it !== best }
                .sortedWith(
                    compareByDescending<AudioFormat> { it.mimeType.startsWith("audio/webm") && it.codecs == "opus" }
                        .thenByDescending { it.bitrate }
                )
            return listOf(best) + rest
        }

        /** One small ranged GET: true when the host answers 200/206 and returns data. */
        private suspend fun probeStreamUrl(format: AudioFormat): Boolean = probeUrl(format.url)

        /** Same probe for a video-only adaptive track. */
        private suspend fun probeVideoStreamUrl(format: VideoFormat): Boolean = probeUrl(format.url)

        private suspend fun probeUrl(formatUrl: String?): Boolean = withContext(Dispatchers.IO) {
            val url = formatUrl ?: return@withContext false
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = PROBE_TIMEOUT_MS
                    readTimeout = PROBE_TIMEOUT_MS
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", PLAYBACK_USER_AGENT)
                    setRequestProperty("Range", "bytes=0-${PROBE_BYTES - 1}")
                }
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                    return@withContext false
                }
                val read = conn.inputStream.use { it.read(ByteArray(1024)) }
                read > 0
            } catch (e: Exception) {
                false
            } finally {
                runCatching { conn?.disconnect() }
            }
        }

        /** Drop one song's cached audio and video URLs (used by the 403 retry path). */
        fun evict(songId: String) {
            urlCache.remove(songId)
            videoCache.remove(songId)
        }

        /** Clear all cached stream URLs (Settings: Clear cache). */
        fun clearCaches() {
            urlCache.clear()
            videoCache.clear()
            officialVideoCache.clear()
        }
    }
}
