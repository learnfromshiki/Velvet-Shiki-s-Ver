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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.velvet.app.data.AppContainer
import com.velvet.app.data.toSongItem
import com.velvet.app.ui.components.ArtworkImage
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
 */
@Composable
fun AddSongsToPlaylistDialog(
    container: AppContainer,
    existingIds: Set<String>,
    onAdd: (SongItem) -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var source by remember { mutableStateOf(AddSongsSource.SONGS) }
    var results by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchFailed by remember { mutableStateOf(false) }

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
                if (source == AddSongsSource.SONGS && query.isBlank()) {
                    AddSongsHint("Search a song above to add it to this playlist.")
                } else if (searching) {
                    AddSongsHint("Searching...")
                } else if (searchFailed) {
                    AddSongsHint("Search failed. Check your connection and try again.")
                } else if (songs.isEmpty()) {
                    AddSongsHint(
                        when (source) {
                            AddSongsSource.SONGS -> "No songs found."
                            AddSongsSource.LIKED -> "No liked songs yet."
                            AddSongsSource.RECENT -> "No recently played songs yet."
                            AddSongsSource.DOWNLOADS -> "No downloaded songs yet."
                        }
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        items(songs, key = { it.id }) { song ->
                            val added = song.id in existingIds
                            AddSongRow(
                                song = song,
                                added = added,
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

/** One song row: artwork, title, artist, plus (not added) or clear (added) button. */
@Composable
private fun AddSongRow(
    song: SongItem,
    added: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        ArtworkImage(song.thumbnailUrl, 52.dp)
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
