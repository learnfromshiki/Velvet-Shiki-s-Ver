package com.velvet.app.data

import com.velvet.core.ItemKind
import com.velvet.core.SongItem
import com.velvet.core.Surface
import com.velvet.core.classifiedKind
import com.velvet.core.isRecommendableOn
import com.velvet.core.recommendableOn
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

/** One generated "For you" batch with provenance for explanations. */
data class ForYouResult(
    val items: List<SongItem> = emptyList(),
    val reasons: Map<String, String> = emptyMap(),
    val sources: Map<String, CandidateSource> = emptyMap(),
)

/**
 * Local taste-based recommender (v2).
 *
 * Candidate generation stays cheap and network-light: liked/most-played songs are the
 * familiar pool, YouTube automix around the strongest seeds supplies related tracks, and a
 * long-tail seed's automix (restricted to unknown artists) plus the home feed supplies
 * experiments. [RecommendationRanker] decides the final order - automix never does.
 */
class RecommendationEngine(private val container: AppContainer) {

    private val tasteProfile by lazy { UserTasteProfile(container) }

    suspend fun forYou(limit: Int = 20): List<SongItem> = forYouResult(limit).items

    suspend fun forYouResult(
        limit: Int = 20,
        explore: List<SongItem> = emptyList(),
    ): ForYouResult {
        val profile = tasteProfile.compute()
        val seeds = seedSongs(profile, SEED_COUNT)
        val candidates = LinkedHashMap<String, RecommendationCandidate>()

        // Familiar: already-liked and most-played songs, shown directly.
        familiarSongs(profile).take(FAMILIAR_DIRECT).forEach { song ->
            candidates.putIfAbsent(
                song.id,
                RecommendationCandidate(
                    song = song,
                    source = CandidateSource.FAMILIAR,
                    seedArtist = song.artist.ifBlank { null },
                ),
            )
        }

        // Related: automix around the strongest seeds.
        for (seed in seeds.take(2)) {
            radio(seed.id).forEach { item ->
                if (item.id != seed.id) {
                    candidates.putIfAbsent(
                        item.id,
                        RecommendationCandidate(
                            song = item,
                            source = CandidateSource.RELATED,
                            seedSongId = seed.id,
                            seedArtist = seed.artist.ifBlank { null },
                        ),
                    )
                }
            }
        }

        // Experimental: long-tail seed radio limited to unknown artists, plus explore
        // rows (home feed) from artists the profile has never seen.
        val experimentalSeed = longTailSeed(profile)
        if (experimentalSeed != null) {
            radio(experimentalSeed.id)
                .filter { normalizeArtistKey(it.artist) !in profile.artistScores }
                .take(EXPERIMENTAL_POOL)
                .forEach { item ->
                    candidates.putIfAbsent(
                        item.id,
                        RecommendationCandidate(
                            song = item,
                            source = CandidateSource.EXPERIMENTAL,
                            seedSongId = experimentalSeed.id,
                            seedArtist = experimentalSeed.artist.ifBlank { null },
                        ),
                    )
                }
        }
        explore
            .filter { normalizeArtistKey(it.artist) !in profile.artistScores }
            .take(EXPERIMENTAL_POOL)
            .forEach { item ->
                candidates.putIfAbsent(
                    item.id,
                    RecommendationCandidate(item, CandidateSource.EXPERIMENTAL),
                )
            }

        val pool = gate(candidates.values.toList(), limit)
        val ranked = RecommendationRanker(profile).rank(pool, limit)
        logImpressions(ranked)
        return ForYouResult(
            items = ranked.map { it.song },
            reasons = ranked.mapNotNull { r -> r.reason?.let { r.song.id to it } }.toMap(),
            sources = ranked.associate { it.song.id to it.source },
        )
    }

    /**
     * Stated-taste feed: songs for the genres and artists the user picked at onboarding
     * (or in Profile > Edit picks). Each pick is one seed; artist seeds open the artist's
     * page (top songs), genre seeds open the matching YouTube Music genre page or fall
     * back to a genre search. Seeds run in parallel and are interleaved round-robin so
     * one seed cannot take over the list. Returns an empty list until picks exist.
     */
    suspend fun preferenceFeed(preferences: MusicPreferences, limit: Int = 40): List<SongItem> {
        if (preferences.isEmpty) return emptyList()
        return coroutineScope {
            // Categories are only needed for genre seeds; artist-only picks skip that call.
            val categories = if (preferences.genres.isEmpty()) {
                emptyList()
            } else {
                try {
                    container.youTube.categories().flatMap { it.items }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    emptyList()
                }
            }
            val seedJobs = mutableListOf<kotlinx.coroutines.Deferred<List<SongItem>>>()
            preferences.artists.take(MAX_ARTIST_SEEDS).forEach { artist ->
                seedJobs += async { artistSeedSongs(artist) }
            }
            preferences.genres.take(MAX_GENRE_SEEDS).forEach { genre ->
                seedJobs += async { genreSeedSongs(genre, categories) }
            }
            val seedLists: List<List<SongItem>> = seedJobs.map { job ->
                try {
                    job.await()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    emptyList()
                }
            }
            interleaveSeeds(seedLists, limit)
        }
    }

    private suspend fun artistSeedSongs(artist: ArtistPick): List<SongItem> {
        val browseId = artist.browseId
        if (!browseId.isNullOrBlank()) {
            val direct: List<SongItem> = try {
                container.youTube.browsePage(browseId).sections
                    .flatMap { it.items }
                    .recommendableOn(Surface.HOME)
                    .filter { it.isPlayable }
                    .take(SEED_TRACKS)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            if (direct.isNotEmpty()) return direct
        }
        // No browseId (or the page was empty): search the artist and use the hits.
        return try {
            container.youTube.search(artist.name)
                .recommendableOn(Surface.HOME)
                .filter { it.isPlayable }
                .take(SEED_TRACKS)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    private suspend fun genreSeedSongs(
        genre: String,
        categories: List<com.velvet.core.CategoryItem>,
    ): List<SongItem> {
        val wanted = genre.lowercase()
        val category = categories.firstOrNull { it.title.equals(genre, ignoreCase = true) }
            ?: categories.firstOrNull {
                val title = it.title.lowercase()
                title.contains(wanted) || wanted.contains(title)
            }
        if (category != null) {
            val fromPage: List<SongItem> = try {
                container.youTube.browsePage(category.browseId, category.params).sections
                    .flatMap { it.items }
                    .recommendableOn(Surface.HOME)
                    .filter { it.isPlayable }
                    .take(SEED_TRACKS)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            if (fromPage.isNotEmpty()) return fromPage
        }
        return try {
            container.youTube.search("$genre songs")
                .recommendableOn(Surface.HOME)
                .filter { it.isPlayable }
                .take(SEED_TRACKS)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Round-robin merge of seed lists, de-duplicated by song id, capped at [limit]. */
    private fun interleaveSeeds(lists: List<List<SongItem>>, limit: Int): List<SongItem> {
        val merged = LinkedHashMap<String, SongItem>()
        var index = 0
        while (merged.size < limit && lists.any { index < it.size }) {
            for (list in lists) {
                val item = list.getOrNull(index) ?: continue
                if (item.isPlayable) merged.putIfAbsent(item.id, item)
                if (merged.size >= limit) break
            }
            index++
        }
        return merged.values.toList()
    }

    /** "Discover" shelf: explore rows whose artists the profile has never seen. */
    suspend fun discover(explore: List<SongItem>, limit: Int = 8): List<SongItem> {
        if (explore.isEmpty()) return emptyList()
        val profile = tasteProfile.compute()
        return explore
            .filter { it.isPlayable }
            .filter { normalizeArtistKey(it.artist) !in profile.artistScores }
            .distinctBy { normalizeArtistKey(it.artist).ifBlank { it.id } }
            .take(limit)
    }

    /** Taste-ordered radio additions for the playback queue (no quotas, artist cap kept). */
    suspend fun rankRadio(items: List<SongItem>, limit: Int = 25): List<SongItem> {
        if (items.isEmpty()) return items
        val profile = tasteProfile.compute()
        val ranked = RecommendationRanker(profile).rankRadio(items, limit)
        return ranked.ifEmpty { items }
    }

    suspend fun artistAffinity(): Map<String, Double> = tasteProfile.compute().artistScores

    suspend fun seedSongIds(limit: Int = 2): List<String> =
        seedSongs(tasteProfile.compute(), limit).map { it.id }

    private suspend fun familiarSongs(profile: TasteProfile): List<SongItem> =
        seedSongs(profile, Int.MAX_VALUE)

    private suspend fun seedSongs(profile: TasteProfile, limit: Int): List<SongItem> {
        val liked = runCatching { container.likeDao.observeLikedSongs().first() }
            .getOrDefault(emptyList())
            .map { it.toSongItem() }
        val played = profile.songScores.entries
            .sortedByDescending { it.value }
            .mapNotNull { (songId, _) -> profile.songItems[songId] }
        return (liked + played).distinctBy { it.id }.take(limit)
    }

    /** Least-loved song that still has a real listen: a different corner of the taste. */
    private fun longTailSeed(profile: TasteProfile): SongItem? =
        profile.songScores.entries
            .filter { it.value > 0.0 }
            .sortedBy { it.value }
            .mapNotNull { profile.songItems[it.key] }
            .firstOrNull { it.isPlayable && it.artist.isNotBlank() }

    private suspend fun radio(seedSongId: String): List<SongItem> =
        runCatching { container.youTube.next(seedSongId).items }.getOrDefault(emptyList())

    /** Prefer classified Songs; relax to anything non-podcast if the strict pool is too thin. */
    private fun gate(
        candidates: List<RecommendationCandidate>,
        limit: Int,
    ): List<RecommendationCandidate> {
        val strict = candidates.filter {
            it.song.isPlayable && it.song.isRecommendableOn(Surface.RADIO)
        }
        if (strict.size >= limit) return strict
        return candidates.filter {
            it.song.isPlayable && it.song.classifiedKind !in setOf(
                ItemKind.PODCAST, ItemKind.EPISODE, ItemKind.VIDEO, ItemKind.LIVE
            )
        }
    }

    private suspend fun logImpressions(items: List<RankedRecommendation>) {
        if (items.isEmpty()) return
        val now = System.currentTimeMillis()
        runCatching {
            container.recommendationImpressionDao.insertAll(
                items.mapIndexed { index, item ->
                    RecommendationImpressionEntity(
                        shelf = "FOR_YOU",
                        songId = item.song.id,
                        rank = index,
                        source = item.source.name,
                        algorithmVersion = ALGORITHM_VERSION,
                        shownAtMs = now,
                    )
                }
            )
        }
    }

    companion object {
        const val ALGORITHM_VERSION = 2
        private const val SEED_COUNT = 3
        private const val MAX_ARTIST_SEEDS = 6
        private const val MAX_GENRE_SEEDS = 4
        private const val SEED_TRACKS = 10
        private const val FAMILIAR_DIRECT = 8
        private const val EXPERIMENTAL_POOL = 12
    }
}
