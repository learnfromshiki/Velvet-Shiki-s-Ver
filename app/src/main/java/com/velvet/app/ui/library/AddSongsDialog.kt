package com.velvet.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.velvet.app.data.AppContainer
import com.velvet.app.data.playlistIdentity
import com.velvet.app.data.toSongItem
import com.velvet.app.playback.PreviewPlayer
import com.velvet.app.ui.components.ArtworkImage
import com.velvet.app.ui.components.PauseIcon
import com.velvet.app.ui.components.screenInsets
import com.velvet.app.ui.home.toSongItem
import com.velvet.core.SongItem
import com.velvet.core.isPlayableSong
import kotlinx.coroutines.delay

/** Sources shown as pills in the Add to this playlist screen. */
private enum class AddSongsSource(val label: String) {
    SONGS("Songs"),
    LIKED("From your Liked Songs"),
    RECENT("Recently played"),
    DOWNLOADS("Downloads"),
}

/**
 * Full-screen "Add to this playlist" picker: search box on top, source pills, and
 * song rows with a plus (add) or clear (remove) button. Taps edit the playlist at once.
 * The Songs tab opens with suggestions built from the playlist's own songs (same genre and
 * artists) instead of an empty screen.
 */
@Composable
fun AddSongsToPlaylistDialog(
    container: AppContainer,
    existingIds: Set<String>,
    playlistSongs: List<SongItem> = emptyList(),
    onAdd: (SongItem) -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var source by remember { mutableStateOf(AddSongsSource.SONGS) }
    var results by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchFailed by remember { mutableStateOf(false) }
    // Suggestions for the Songs tab while the search box is empty.
    val seeds = remember { playlistSongs.filter { it.isPlayableSong }.distinctBy { it.id } }
    // Songs already in the playlist by title and artist (same song under another id counts too).
    val existingKeys = remember(existingIds, playlistSongs) {
        playlistSongs.mapNotNull { song ->
            playlistIdentity(song.title, song.artist).takeIf { it.isNotEmpty() }
        }.toSet()
    }
    var suggestions by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var loadingSuggestions by remember { mutableStateOf(true) }
    // Short in-place song preview (artwork play button): plays a few seconds, then stops.
    val context = LocalContext.current
    val preview = remember { PreviewPlayer(context) }
    DisposableEffect(Unit) {
        onDispose { preview.release() }
    }

    LaunchedEffect(Unit) {
        loadingSuggestions = true
        suggestions = suggestForPlaylist(container, seeds)
        loadingSuggestions = false
    }

    val liked by remember { container.libraryRepository.likedSongs }
        .collectAsState(initial = emptyList())
    val events by remember { container.playEventDao.recentEvents(200) }
        .collectAsState(initial = emptyList())
    val downloads by remember { container.database.downloadDao().observeAll() }
        .collectAsState(initial = emptyList())

    // Typing searches YouTube Music for songs (short delay so every letter is not a call).
    LaunchedEffect(query) {
        val q = query.trim()
        searchFailed = false
        if (q.isBlank()) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(350)
        val found = runCatching { container.songSearch.search(q) }
        if (found.isFailure) {
            results = emptyList()
            searching = false
            searchFailed = true
            return@LaunchedEffect
        }
        results = found.getOrDefault(emptyList())
            .filter { it.isPlayableSong }
            .distinctBy { it.id }
            .take(25)
        searching = false
    }

    val songs: List<SongItem> = when (source) {
        AddSongsSource.SONGS -> results
        AddSongsSource.LIKED -> liked.map { it.toSongItem() }
        AddSongsSource.RECENT -> events.map { it.toSongItem() }.distinctBy { it.id }
        AddSongsSource.DOWNLOADS -> downloads.map { row ->
            SongItem(
                id = row.songId,
                title = row.title,
                subtitle = row.artistName,
                thumbnailUrl = row.thumbnailUrl,
                durationMs = row.durationMs,
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(modifier = Modifier.fillMaxSize().screenInsets()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp),
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Add to this playlist",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                    )
                }
                // Search box on top, above the source pills and the song list.
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("What would you like to add?") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    items(AddSongsSource.entries) { entry ->
                        SourcePill(
                            label = entry.label,
                            selected = entry == source,
                            onClick = { source = entry },
                        )
                    }
                }
                val showingSuggestions = source == AddSongsSource.SONGS && query.isBlank()
                if (showingSuggestions && loadingSuggestions) {
                    AddSongsHint("Finding songs for this playlist...")
                } else if (!showingSuggestions && searching) {
                    AddSongsHint("Searching...")
                } else if (!showingSuggestions && searchFailed) {
                    AddSongsHint("Search failed. Check your connection and try again.")
                } else {
                    val list = if (showingSuggestions) suggestions else songs
                    if (list.isEmpty()) {
                        AddSongsHint(
                            when (source) {
                                AddSongsSource.SONGS -> if (showingSuggestions) {
                                    "Search a song above to add it to this playlist."
                                } else {
                                    "No songs found."
                                }
                                AddSongsSource.LIKED -> "No liked songs yet."
                                AddSongsSource.RECENT -> "No recently played songs yet."
                                AddSongsSource.DOWNLOADS -> "No downloaded songs yet."
                            }
                        )
                    } else {
                        if (showingSuggestions) {
                            Text(
                                text = if (seeds.isEmpty()) "Suggested songs" else "Suggested for this playlist",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 4.dp),
                            )
                        }
                        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                            items(list, key = { it.id }) { song ->
                                val added = song.id in existingIds ||
                                    playlistIdentity(song.title, song.artist)
                                        .let { it.isNotEmpty() && it in existingKeys }
                                AddSongRow(
                                    song = song,
                                    added = added,
                                    previewing = preview.previewingId == song.id,
                                    previewPlaying = preview.previewingId == song.id && preview.isPlaying,
                                    onPreview = { preview.toggle(song) },
                                    onClick = {
                                        if (added) onRemove(song.id) else onAdd(song)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Songs to suggest for a playlist, based on what the playlist already holds.
 *
 * YouTube Music's radio ("next") around a playlist song returns tracks of the same genre
 * and style, so the first songs of the playlist seed it. Then come more songs from the
 * artist that appears most in the playlist. An empty playlist falls back to the Home feed.
 * Songs already in the playlist are kept out of the suggestions.
 */
private suspend fun suggestForPlaylist(
    container: AppContainer,
    seeds: List<SongItem>,
    limit: Int = 25,
): List<SongItem> {
    val out = LinkedHashMap<String, SongItem>()
    if (seeds.isEmpty()) {
        runCatching { container.youTube.browse() }
            .getOrDefault(emptyList())
            .filter { it.isPlayable }
            .forEach { out.putIfAbsent(it.id, it) }
        return out.values.take(limit)
    }
    for (seed in seeds.take(2)) {
        runCatching { container.youTube.next(seed.id).items }
            .getOrDefault(emptyList())
            .filter { it.isPlayable }
            .forEach { out.putIfAbsent(it.id, it) }
        if (out.size >= limit) break
    }
    if (out.size < limit) {
        val topArtist = seeds
            .map { it.artist.trim() }
            .filter { it.isNotEmpty() }
            .groupingBy { it.lowercase() }
            .eachCount()
            .entries
            .maxByOrNull { it.value }
            ?.key
        if (topArtist != null) {
            runCatching { container.songSearch.search(topArtist) }
                .getOrDefault(emptyList())
                .filter { it.isPlayableSong }
                .forEach { out.putIfAbsent(it.id, it) }
        }
    }
    val existing = seeds.map { it.id }.toSet()
    val existingKeys = seeds.mapNotNull { song ->
        playlistIdentity(song.title, song.artist).takeIf { it.isNotEmpty() }
    }.toSet()
    return out.values.filter { candidate ->
        candidate.id !in existing &&
            playlistIdentity(candidate.title, candidate.artist)
                .let { it.isEmpty() || it !in existingKeys }
    }.take(limit)
}

/** One source pill (Songs, Liked Songs, ...). */
@Composable
private fun SourcePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val background = if (selected) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.surfaceVariant
    val content = if (selected) MaterialTheme.colorScheme.onPrimary
    else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = content,
            maxLines = 1,
        )
    }
}

/** One song row: artwork (tap to preview), title, artist, plus (not added) or clear (added) button. */
@Composable
private fun AddSongRow(
    song: SongItem,
    added: Boolean,
    previewing: Boolean,
    previewPlaying: Boolean,
    onPreview: () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onPreview),
            contentAlignment = Alignment.Center,
        ) {
            ArtworkImage(song.thumbnailUrl, 52.dp)
            // White play triangle over the artwork; pause icon while this preview plays.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (previewing) 0.45f else 0.25f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (previewPlaying) PauseIcon else Icons.Filled.PlayArrow,
                    contentDescription = if (previewing) "Stop preview" else "Play a short preview",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (song.subtitle.isNotBlank()) {
                Text(
                    text = song.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (added) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = "In this playlist, tap to remove",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = "Add to this playlist",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** Centered hint text for empty or loading lists. */
@Composable
private fun AddSongsHint(text: String) {
    Box(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
