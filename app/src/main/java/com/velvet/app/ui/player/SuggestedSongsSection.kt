package com.velvet.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.velvet.app.ui.components.ArtworkImage
import com.velvet.app.ui.components.MusicNoteIcon
import com.velvet.app.ui.components.formatDurationMs
import com.velvet.app.ui.theme.VelvetBrand
import com.velvet.core.SongItem
import com.velvet.core.YouTube
import com.velvet.core.pickRadioAdditions
import kotlinx.coroutines.CancellationException

/** UI state for the same-genre suggestions shown when scrolling down on Now Playing. */
internal data class SongSuggestionsUi(
    val loading: Boolean = true,
    val items: List<SongItem> = emptyList(),
)

private const val SUGGESTION_LIMIT = 12
private const val SUGGESTION_MIN = 4

/**
 * Loads songs that share the current song's style: YouTube Music's automix radio
 * for the seed (the same pool autoplay uses - same genre, same vibe), plus an
 * artist search when the radio comes back thin. The seed, other singers' copies of
 * the same song, reworks, and songs already in [exclude] are removed first, so
 * every row is a fresh pick. If excluding the queue leaves too few, the filter is
 * relaxed to keep the shelf useful.
 */
@Composable
internal fun rememberSongSuggestions(
    youTube: YouTube?,
    seed: SongItem?,
    exclude: List<SongItem>,
): SongSuggestionsUi {
    var ui by remember(seed?.id) {
        mutableStateOf(SongSuggestionsUi(loading = !seed?.id.isNullOrBlank()))
    }
    LaunchedEffect(youTube, seed?.id) {
        val tube = youTube
        val song = seed
        if (tube == null || song == null || song.id.isBlank()) {
            ui = SongSuggestionsUi(loading = false)
            return@LaunchedEffect
        }
        ui = SongSuggestionsUi(loading = true)
        ui = SongSuggestionsUi(
            loading = false,
            items = loadSongSuggestions(tube, song, exclude),
        )
    }
    return ui
}

private suspend fun loadSongSuggestions(
    youTube: YouTube,
    seed: SongItem,
    exclude: List<SongItem>,
): List<SongItem> {
    val radio = safeCall { youTube.next(seed.id).items }.orEmpty()
    val pool = buildList {
        addAll(radio)
        // Thin or empty automix: fall back to the artist's (or song's) search results,
        // which stay in the same genre and singer.
        if (size < SUGGESTION_MIN) {
            val query = seed.artist.takeIf { it.isNotBlank() }?.let { "$it songs" }
                ?: "${seed.title} songs"
            addAll(safeCall { youTube.search(query) }.orEmpty())
        }
    }
    if (pool.isEmpty()) return emptyList()

    // First pass: fresh songs that are not already queued.
    val strict = pickRadioAdditions(
        seed = seed,
        queued = exclude + seed,
        candidates = pool,
        limit = SUGGESTION_LIMIT,
        sameArtistFirst = 1,
        maxPerArtist = 2,
    )
    if (strict.size >= SUGGESTION_MIN) return strict

    // Relaxed pass: allow songs that are already queued, never a copy or rework.
    val relaxed = pickRadioAdditions(
        seed = seed,
        queued = listOf(seed),
        candidates = pool,
        limit = SUGGESTION_LIMIT,
        sameArtistFirst = 1,
        maxPerArtist = 2,
    )
    return if (relaxed.size > strict.size) relaxed else strict
}

private suspend fun <T> safeCall(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}

/**
 * "Suggested for you" shelf at the bottom of Now Playing: songs in the same genre
 * as [seed]. Tap a row to play it - the suggestions become the new queue around that
 * song, and the shelf reloads for it. Hidden while there is nothing to show.
 */
@Composable
internal fun SongSuggestionsSection(
    ui: SongSuggestionsUi,
    seed: SongItem?,
    onPlay: (List<SongItem>, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (seed == null || seed.id.isBlank()) return
    if (!ui.loading && ui.items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth().padding(top = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "SUGGESTED FOR YOU",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "More like ${seed.title}",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier.size(32.dp).clip(CircleShape)
                    .background(Brush.linearGradient(VelvetBrand.AccentGradient)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MusicNoteIcon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(Color.White.copy(alpha = 0.08f)),
        ) {
            if (ui.loading) {
                repeat(3) { index ->
                    SuggestionSkeletonRow()
                    if (index < 2) SuggestionDivider()
                }
            } else {
                ui.items.forEachIndexed { index, song ->
                    SuggestionRow(
                        song = song,
                        onClick = { onPlay(ui.items, index) },
                    )
                    if (index < ui.items.lastIndex) SuggestionDivider()
                }
            }
        }
    }
}

/** One suggested song: artwork, title, artist, duration and a play chip. */
@Composable
private fun SuggestionRow(
    song: SongItem,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "Play ${song.title}" +
                    if (song.artist.isNotBlank()) " by ${song.artist}" else ""
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkImage(song.thumbnailUrl, 46.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (song.artist.isNotBlank()) {
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        song.durationMs?.let { duration ->
            Text(
                text = formatDurationMs(duration),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.55f),
            )
            Spacer(Modifier.width(8.dp))
        }
        Box(
            modifier = Modifier.size(34.dp).clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Quiet placeholder row while the suggestions load. */
@Composable
private fun SuggestionSkeletonRow() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.10f)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Box(
                modifier = Modifier.fillMaxWidth(0.68f).height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.14f)),
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier.fillMaxWidth(0.42f).height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
            )
        }
    }
}

@Composable
private fun SuggestionDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 14.dp),
        color = Color.White.copy(alpha = 0.06f),
    )
}
