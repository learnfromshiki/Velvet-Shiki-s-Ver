package com.velvet.app.data

/** One artist the user picked during onboarding or in Profile > Edit picks. */
data class ArtistPick(
    val name: String,
    val browseId: String? = null,
    val thumbnailUrl: String? = null,
)

/** The user's stated music taste (genres + artists), saved locally in DataStore. */
data class MusicPreferences(
    val genres: List<String> = emptyList(),
    val artists: List<ArtistPick> = emptyList(),
) {
    val isEmpty: Boolean get() = genres.isEmpty() && artists.isEmpty()

    /** Short human summary for section subtitles, e.g. "Pop, R&B and The Weeknd". */
    fun summary(maxItems: Int = 3): String =
        (genres + artists.map { it.name }).take(maxItems).joinToString(" · ")
}

/** Curated genre choices for onboarding and Profile > Edit picks. */
object GenreCatalog {
    val ALL: List<String> = listOf(
        "Pop", "Hip-Hop", "R&B", "Rock", "Indie", "Electronic",
        "Dance", "Latin", "K-Pop", "Afrobeats", "Country", "Jazz",
        "Classical", "Metal", "Alternative", "Soul", "Funk", "Reggae",
        "Lo-fi", "House", "Techno", "Anime", "Gospel", "Blues",
    )
}
