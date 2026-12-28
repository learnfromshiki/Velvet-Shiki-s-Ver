package com.velvet.core

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import com.velvet.core.lyrics.LyricLine
import com.velvet.core.lyrics.fetchYouTubeMusicLyrics

/**
 * Facade used by the app: search, suggestions, next, player (+ visitorData).
 * All network methods are suspend; parsers are pure (unit-tested against fixtures in M1).
 */
class YouTube(private val innerTube: InnerTube = InnerTube()) {

    @Volatile private var cachedVisitorData: String? = null

    /** Fresh visitorData (fetched once, then cached for the session; forceRefresh to refetch). */
    suspend fun visitorData(forceRefresh: Boolean = false): String? {
        if (!forceRefresh && cachedVisitorData != null) return cachedVisitorData
        cachedVisitorData = innerTube.fetchVisitorData()
        return cachedVisitorData
    }

    /** Search catalogue (WEB_REMIX). Query only in M1; filter chips arrive with the search UI (M3). */
    suspend fun search(query: String): List<SongItem> {
        val client = YouTubeClient.WEB_REMIX
        val body = buildJsonObject {
            put("context", innerTube.context(client, visitorData()))
            put("query", JsonPrimitive(query))
        }
        return parseSearch(innerTube.post(client, "search", body))
    }

    /**
     * Main YouTube video search (WEB guest, www.youtube.com). Returns video rows only; Video
     * mode uses it to find the official music video of a song that only has an art track.
     */
    suspend fun videoSearch(query: String): List<VideoCandidate> {
        val client = YouTubeClient.WEB
        val body = buildJsonObject {
            put("context", innerTube.context(client, null))
            put("query", JsonPrimitive(query))
        }
        return parseVideoSearch(
            innerTube.post(
                client = client,
                endpoint = "search",
                body = body,
                apiBase = InnerTube.WEB_API_URL,
                origin = InnerTube.WEB_ORIGIN,
            )
        )
    }

    /** Live search suggestions (WEB_REMIX). */
    suspend fun searchSuggestions(input: String): List<String> {
        val client = YouTubeClient.WEB_REMIX
        val body = buildJsonObject {
            put("context", innerTube.context(client, visitorData()))
            put("input", JsonPrimitive(input))
        }
        return parseSuggestions(innerTube.post(client, "music/get_search_suggestions", body))
    }

    /**
     * Home browse feed (WEB_REMIX, no browseId = home). When the home feed has no playable
     * song rows (guest feeds now carry playlist cards only), fill it from the songs of the
     * first playlist cards so Home still shows songs.
     */
    suspend fun browse(browseId: String? = null): List<SongItem> {
        val direct = browseSections(browseId).flatMap { it.items }
        if (browseId != null) return direct
        val songs = direct.filter { it.isRecommendableOn(Surface.HOME) && it.isPlayable }
        if (songs.isNotEmpty()) return direct
        val playlistIds = direct
            .mapNotNull { it.browseId }
            .filter { it.startsWith("VL") }
            .distinct()
            .take(HOME_PLAYLIST_FALLBACKS)
        if (playlistIds.isEmpty()) return direct
        val fromPlaylists = coroutineScope {
            playlistIds.map { id ->
                async {
                    runCatching {
                        browseSections(id).flatMap { it.items }
                            .filter { it.isRecommendableOn(Surface.HOME) && it.isPlayable }
                    }.getOrDefault(emptyList())
                }
            }.awaitAll()
        }.flatten().distinctBy { it.id }.take(HOME_FALLBACK_SONGS)
        return fromPlaylists.ifEmpty { direct }
    }

    private companion object {
        /** Playlist cards opened when the home feed has no song rows. */
        const val HOME_PLAYLIST_FALLBACKS = 2

        /** Song cap for the fallback Home feed. */
        const val HOME_FALLBACK_SONGS = 80
    }

    /**
     * Browse a destination (home when [browseId] is null, else an artist/album/playlist page)
     * keeping shelf sections/titles. A1.1 generalized from home-only for artist pages;
     * verified live against an artist UC id (Top songs/Albums/Singles/Related shelves).
     */
    suspend fun browseSections(browseId: String? = null): List<ItemSection> =
        browsePage(browseId).sections

    /** Browse a destination keeping both its immersive header and shelf sections (artist/album pages). */
    suspend fun browsePage(browseId: String? = null, params: String? = null): BrowsePage {
        val client = YouTubeClient.WEB_REMIX
        val body = buildJsonObject {
            put("context", innerTube.context(client, visitorData()))
            if (browseId != null) put("browseId", JsonPrimitive(browseId))
            if (params != null) put("params", JsonPrimitive(params))
        }
        return parseBrowsePage(innerTube.post(client, "browse", body))
    }

    /** Moods & genres category groups (FEmusic_moods_and_genres; A2 Categories). */
    suspend fun categories(): List<CategoryGroup> {
        val client = YouTubeClient.WEB_REMIX
        val body = buildJsonObject {
            put("context", innerTube.context(client, visitorData()))
            put("browseId", JsonPrimitive("FEmusic_moods_and_genres"))
        }
        return parseCategories(innerTube.post(client, "browse", body))
    }

    /**
     * Radio / watch-next queue seed for [videoId] (WEB_REMIX).
     * Uses the automix playlist form (`RDAMVM<id>` + persistent panel): the plain
     * `{videoId}` body returns only the current song, the automix body returns the
     * full radio queue (50 items, current song first) with a continuation.
     */
    suspend fun next(videoId: String): NextResult {
        val client = YouTubeClient.WEB_REMIX
        val body = buildJsonObject {
            put("context", innerTube.context(client, visitorData()))
            put("videoId", JsonPrimitive(videoId))
            put("playlistId", JsonPrimitive("RDAMVM$videoId"))
            put("isAudioOnly", JsonPrimitive(true))
            put("tunerSettingValue", JsonPrimitive("AUTOMIX_SETTING_NORMAL"))
            put("enablePersistentPlaylistPanel", JsonPrimitive(true))
        }
        return parseNext(innerTube.post(client, "next", body))
    }

    /**
     * Lyrics for [videoId] from YouTube Music's own Lyrics tab: the timed
     * payload when the track has one, else the plain description shelf.
     * Null when the song has no lyrics tab or no words.
     */
    suspend fun lyrics(videoId: String): List<LyricLine>? =
        fetchYouTubeMusicLyrics(innerTube, videoId, visitorData())

    /**
     * Resolve playable audio for [videoId].
     * Cascade: guest → VISIONOS_0_1, VISIONOS, ANDROID, ANDROID_VR; authed adds ANDROID_MUSIC.
     * VISIONOS_0_1 needs a visitorData token and returns complete, seekable streams (verified
     * live 2026-12-21); the older personas are kept only as fallbacks.
     * Returns the first result that [PlayerResult.isPlayable]; otherwise the last result
     * (with its status/reason) so the UI can show a clear error. Never throws for playability.
     */
    suspend fun player(
        videoId: String,
        cookie: String? = null,
        onlyClient: YouTubeClient? = null,
    ): PlayerResult {
        val cascade = when {
            onlyClient != null -> listOf(onlyClient)
            cookie != null -> listOf(
                YouTubeClient.VISIONOS_0_1, YouTubeClient.VISIONOS, YouTubeClient.ANDROID_MUSIC,
                YouTubeClient.ANDROID, YouTubeClient.ANDROID_VR,
            )
            else -> listOf(
                YouTubeClient.VISIONOS_0_1, YouTubeClient.VISIONOS, YouTubeClient.ANDROID, YouTubeClient.ANDROID_VR,
            )
        }
        var last: PlayerResult? = null
        for (client in cascade) {
            // The visionOS profiles answer LOGIN_REQUIRED without a visitor token.
            val visitor = visitorData() ?: visitorData(forceRefresh = true)
            val body = buildJsonObject {
                put("context", innerTube.context(client, visitor))
                put("videoId", JsonPrimitive(videoId))
                put("playbackContext", buildJsonObject {
                    put("contentPlaybackContext", buildJsonObject {
                        put("vis", JsonPrimitive(0))
                        put("splay", JsonPrimitive(false))
                    })
                })
                put("racyCheckOk", JsonPrimitive(true))
                put("contentCheckOk", JsonPrimitive(true))
            }
            val result = parsePlayer(innerTube.post(client, "player", body, cookie = cookie))
                .copy(clientName = client.clientName)
            if (result.isPlayable) return result
            last = result
        }
        return last ?: PlayerResult(null, "No player persona available", videoId, null, null, null, null)
    }
}
