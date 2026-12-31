package com.velvet.core

/**
 * One row from YouTube's main video search. YouTube Music keeps a song's audio recording
 * (the "art track", whose own video stream is only the still cover) and its official music
 * video as two separate videos. Video mode uses these rows to find the official video of a
 * song that only has an art track.
 */
data class VideoCandidate(
    val id: String,
    val title: String,
    val channel: String,
    val durationMs: Long? = null,
)

/** Words in a song title that name a different version of a recording, not the original. */
private val VARIANT_WORDS = listOf(
    "remix", "slowed", "sped up", "reverb", "nightcore", "cover", "8d", "bass boosted",
    "mashup", "instrumental", "karaoke",
)

/** Words in a candidate video title that rule it out as the official music video. */
private val REJECT_WORDS = VARIANT_WORDS + listOf(
    "unofficial", "tutorial", "reaction", "parody", "acapella", "a cappella",
)

private val BRACKETS = Regex("""[\(\[\{（【].*?[\)\]\}）】]""")
private val NON_WORD = Regex("""[^a-z0-9]+""")

/** Minimum score a candidate needs to be accepted as the song's official music video. */
private const val MIN_SCORE = 10

/**
 * True when [title] names a remix, cover, slowed or similar version. Such a song must keep
 * its own video: swapping to the original's official video would play the wrong recording.
 */
fun isVariantTitle(title: String): Boolean {
    val lower = title.lowercase()
    return VARIANT_WORDS.any { lower.contains(it) }
}

/** Lowercase, bracket-free, punctuation-free text for title and artist comparisons. */
fun normalizeVideoText(text: String): String =
    text.lowercase().replace(BRACKETS, " ").replace(NON_WORD, " ").trim()

/**
 * Pick the official music video for a song from main YouTube search rows.
 *
 * A row is accepted only when its title names the song, it is not an unofficial upload or a
 * remix/cover/karaoke-style version, and either its channel is the song's artist or the row
 * is marked official.
 * Rows are scored: channel match, "Official Music Video"/"Official Video" wording, and a
 * clean title (artist name removed) that equals the song title win. Live takes and lyric
 * videos lose points, so they win only when no official music video is found.
 * Returns null when no row is good enough, so the caller keeps the song's own video.
 *
 * When [requireOfficialWording] is true, a row counts only if its title says "Official
 * Video" or "Official Music Video". Video mode uses that to swap a real (fan) upload for
 * the artist's official video without ever downgrading it to a lyric or live video.
 */
fun pickOfficialMusicVideo(
    songTitle: String,
    songArtist: String,
    candidates: List<VideoCandidate>,
    excludeId: String = "",
    requireOfficialWording: Boolean = false,
): VideoCandidate? {
    if (isVariantTitle(songTitle)) return null
    val wantTitle = normalizeVideoText(songTitle)
    val wantArtist = normalizeVideoText(songArtist)
    if (wantTitle.isBlank() || wantArtist.isBlank()) return null
    val artistTokens = wantArtist.split(' ').filter { it.isNotEmpty() }.toSet()
    return candidates.asSequence()
        .filter { it.id.isNotBlank() && it.id != excludeId }
        .filter { !requireOfficialWording || hasOfficialVideoWording(it.title.lowercase()) }
        .mapNotNull { candidate -> scoreCandidate(candidate, wantTitle, wantArtist, artistTokens)?.let { candidate to it } }
        .filter { it.second >= MIN_SCORE }
        .maxByOrNull { it.second }
        ?.first
}

/** True when a lowercase title says "Official Video" or "Official Music Video". */
private fun hasOfficialVideoWording(lowerTitle: String): Boolean =
    lowerTitle.containsPhrase("official music video") || lowerTitle.containsPhrase("official video")

/**
 * True when a video's own title names it as the artist's official music video, for example
 * "Artist - Song (Official Music Video)". Lyric, live, visualiser and unofficial uploads
 * return false, so video mode can look for the real official video instead.
 */
fun isOfficialVideoTitle(title: String): Boolean {
    val lower = title.lowercase()
    if (lower.isBlank()) return false
    if (VARIANT_WORDS.any { lower.contains(it) }) return false
    if (REJECT_WORDS.any { lower.contains(it) }) return false
    return hasOfficialVideoWording(lower)
}

private fun scoreCandidate(
    candidate: VideoCandidate,
    wantTitle: String,
    wantArtist: String,
    artistTokens: Set<String>,
): Int? {
    val fullTitle = candidate.title.lowercase()
    val normTitle = normalizeVideoText(candidate.title)
    val normChannel = normalizeVideoText(candidate.channel)
    if (normTitle.isBlank()) return null
    // Remixes, covers, karaoke versions and unofficial uploads never count.
    if (REJECT_WORDS.any { fullTitle.contains(it) }) return null
    // The title must name the song (as a whole phrase, not a single shared word).
    if (!normTitle.containsPhrase(wantTitle)) return null
    val channelMatches = normChannel.isNotBlank() &&
        (normChannel == wantArtist || normChannel.containsPhrase(wantArtist) || wantArtist.containsPhrase(normChannel))
    val officialWording = fullTitle.containsPhrase("official")
    // A row from some other channel counts only when its title says official.
    if (!channelMatches && !officialWording) return null

    var score = if (channelMatches) 6 else 0
    score += when {
        fullTitle.containsPhrase("official music video") -> 10
        fullTitle.containsPhrase("official video") -> 8
        fullTitle.containsPhrase("music video") -> 4
        officialWording -> 4
        else -> 0
    }
    // Title without the artist name: equals the song title for the clean "Artist - Song" form.
    val cleaned = normTitle.split(' ').filter { it.isNotEmpty() && it !in artistTokens }.joinToString(" ")
    score += when {
        cleaned == wantTitle -> 4
        cleaned.containsPhrase(wantTitle) -> 1
        else -> 0
    }
    // A live performance or lyric video is a real video, but the official studio music video
    // is better when it exists; these win only when nothing better is found.
    if (fullTitle.containsPhrase("live")) score -= 6
    if (fullTitle.containsPhrase("lyric")) score -= 4
    return score
}

/** True when [phrase] appears in this (lowercase) text as whole words, brackets included. */
private fun String.containsPhrase(phrase: String): Boolean =
    phrase.isNotBlank() && Regex("(^|[^a-z0-9])" + Regex.escape(phrase) + "($|[^a-z0-9])").containsMatchIn(this)
