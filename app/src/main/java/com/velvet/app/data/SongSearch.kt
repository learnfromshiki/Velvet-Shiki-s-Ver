package com.velvet.app.data

import com.velvet.core.ItemKind
import com.velvet.core.SongItem
import com.velvet.core.YouTube
import com.velvet.core.classifiedKind
import com.velvet.core.isPlayableSong
import kotlinx.coroutines.CancellationException

/**
 * Song search that does not stop at the artist card.
 *
 * YouTube Music often answers a song title typed without spaces (for example
 * "naparabang") with the artist card and other tracks, while the real song
 * ("Na Para Bang") sits on the artist's page. This search asks YouTube as usual
 * first. When no playable row has the exact title, it:
 *  1. asks YouTube's own suggestions for the spaced spelling ("na para bang")
 *     and searches that, and
 *  2. opens the top artist card from the results and pulls the exact song from
 *     the artist's top songs (then an "<artist> <query>" search as a last
 *     resort), placing the song first in the results.
 * Exact-title results are ranked by views/plays, and an official music video (OMV) with
 * views is shown as a playable song, so the trending track of a title comes first.
 * Pure matching helpers are unit-tested.
 */
class SongSearch(private val youTube: YouTube) {

    suspend fun search(query: String): List<SongItem> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        val compact = compactQuery(trimmed)
        if (compact.isEmpty()) return youTube.search(trimmed)

        val first = youTube.search(trimmed)
        if (hasTitleMatch(first, compact)) return rankTitleResults(first, compact)

        var base = first

        // 1) Spacing correction from YouTube's own suggestions ("naparabang" -> "na para bang").
        val suggestions = safeCall { youTube.searchSuggestions(trimmed) }.orEmpty()
        val correction = pickSpacingCorrection(trimmed, suggestions)
        if (correction != null) {
            val corrected = safeCall { youTube.search(correction) }.orEmpty()
            if (corrected.isNotEmpty()) {
                base = corrected
                if (hasTitleMatch(base, compact)) return rankTitleResults(base, compact)
            }
        }

        // 2) Top artist card -> the artist's songs with the matching title.
        val artist = base.firstOrNull { it.isArtistCard }
            ?: first.firstOrNull { it.isArtistCard }
            ?: return rankTitleResults(base, compact)
        val artistCompact = compactQuery(artist.title)
        // Searching for the artist themselves: the artist card is the right answer.
        if (artistCompact.isNotEmpty() &&
            (compact == artistCompact || compact.startsWith(artistCompact))
        ) {
            return rankTitleResults(base, compact)
        }

        val browseId = artist.browseId ?: return rankTitleResults(base, compact)
        val artistSongs = safeCall { youTube.browsePage(browseId) }
            ?.sections.orEmpty().flatMap { it.items }
        var matches = pickTitleMatches(artistSongs, compact, base)
        if (matches.isEmpty()) {
            // Last resort: ask with the artist name next to the title.
            val extra = safeCall { youTube.search("${artist.title} $trimmed") }.orEmpty()
            matches = pickTitleMatches(extra, compact, base)
        }
        return rankTitleResults(if (matches.isEmpty()) base else matches + base, compact)
    }

    private val SongItem.isArtistCard: Boolean
        get() = classifiedKind == ItemKind.ARTIST && !browseId.isNullOrBlank()

    private suspend fun <T> safeCall(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    companion object {
        private val POPULARITY = Regex("""([0-9][0-9.,]*)\s*([KMB])?\s*(views|plays)\b""", RegexOption.IGNORE_CASE)

        /** Views/plays count in a subtitle ("Video \u2022 SHEAN \u2022 18M views" -> 18_000_000), 0 when none. */
        fun popularity(item: SongItem): Long {
            val match = POPULARITY.find(item.subtitle) ?: return 0
            val number = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: return 0
            val unit = when (match.groupValues[2].uppercase()) {
                "K" -> 1_000.0
                "M" -> 1_000_000.0
                "B" -> 1_000_000_000.0
                else -> 1.0
            }
            return (number * unit).toLong()
        }

        /**
         * Put the rows whose title is exactly [compact] first, most watched/played first.
         * An official music video (OMV) with a view count is the real song too: mark it as a
         * Song so the trending track shows in search and can play. Other rows keep their order.
         */
        fun rankTitleResults(items: List<SongItem>, compact: String): List<SongItem> {
            if (compact.length < 3) return items
            val exact = items.filter { it.isPlayable && compactQuery(it.title) == compact }
            if (exact.isEmpty()) return items
            val rankedExact = exact
                .sortedByDescending { popularity(it) }
                .map { item ->
                    if (item.classifiedKind == ItemKind.MUSIC_VIDEO && popularity(item) > 0) {
                        item.copy(kind = ItemKind.SONG)
                    } else item
                }
            val exactIds = exact.mapTo(mutableSetOf()) { it.id }
            val rest = items.filter { !(it.isPlayable && it.id in exactIds) }
            return rankedExact + rest
        }

        /** Lowercase letters and digits only: "Na Para Bang" and "naparabang" compare equal. */
        fun compactQuery(text: String): String =
            text.lowercase().filter { it.isLetterOrDigit() }

        /**
         * True when a playable row has the exact title the user typed (ignoring spaces,
         * punctuation and case). A longer song that merely starts with the words
         * ("Na Para Bang Teka Lang" for "naparabang") does NOT count.
         */
        fun hasTitleMatch(items: List<SongItem>, compact: String): Boolean =
            compact.isNotBlank() &&
                items.any { it.isPlayableSong && compactQuery(it.title) == compact }

        /**
         * A YouTube suggestion that is the same letters as [query] with different spacing or
         * case ("naparabang" -> "na para bang"). Suggestions that add words are ignored.
         */
        fun pickSpacingCorrection(query: String, suggestions: List<String>): String? {
            val compact = compactQuery(query)
            if (compact.length < 3) return null
            return suggestions
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.equals(query.trim(), ignoreCase = true) }
                .firstOrNull { compactQuery(it) == compact }
        }

        /**
         * Playable songs from [candidates] whose title matches [compact] and that are not
         * already in [base]. Exact title matches win; when there are none, titles that start
         * with the typed words (or whose words start the query) are used. Capped at [limit].
         */
        fun pickTitleMatches(
            candidates: List<SongItem>,
            compact: String,
            base: List<SongItem>,
            limit: Int = 5,
        ): List<SongItem> {
            if (compact.length < 3) return emptyList()
            val seenIds = base.mapTo(mutableSetOf()) { it.id }
            val exact = mutableListOf<SongItem>()
            val partial = mutableListOf<SongItem>()
            for (song in candidates) {
                if (!song.isPlayableSong || song.id in seenIds) continue
                val title = compactQuery(song.title)
                if (title.isBlank()) continue
                when {
                    title == compact -> exact += song
                    title.startsWith(compact) || compact.startsWith(title) -> partial += song
                }
            }
            val picks = if (exact.isNotEmpty()) exact else partial
            return picks.distinctBy { it.id }.take(limit)
        }
    }
}
