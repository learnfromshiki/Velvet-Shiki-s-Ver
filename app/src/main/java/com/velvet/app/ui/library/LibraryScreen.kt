package com.velvet.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.velvet.app.data.LikedAlbumEntity
import com.velvet.app.data.existingLocalImage
import com.velvet.app.ui.components.ArtworkImage
import com.velvet.app.ui.components.DownloadIcon
import com.velvet.app.ui.components.FilterPill
import com.velvet.app.ui.components.LoadingState
import com.velvet.app.ui.components.LocalImage
import com.velvet.app.ui.components.MusicNoteIcon
import com.velvet.app.ui.theme.VelvetBrand
import com.velvet.core.ItemKind
import com.velvet.core.SongItem
import com.velvet.core.highResArtworkUrl

/** Filters at the top of Your Library; each one narrows the page to one kind of item. */
private enum class LibraryFilter(val label: String) {
    ALL("All"),
    PLAYLISTS("Playlists"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
}

/**
 * Library, Spotify-style: a "Your Library" header with a quick create button, filter
 * pills, two quick-access cards (Liked Songs + Downloads), playlists, saved albums,
 * followed artists and a tidy "More" card (import + history).
 * The cards/rows open their own pages ([LibraryPage]); this screen keeps the overview.
 */
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onPlayItems: (List<SongItem>, Int) -> Unit,
    onGoSearch: () -> Unit,
    onOpenPage: (LibraryPage) -> Unit = {},
    onOpenPlaylist: (Long) -> Unit = {},
    onOpenAlbum: (SongItem) -> Unit = {},
    onOpenArtist: (SongItem) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
) {
    val state = viewModel.state
    var showCreate by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val summaryParts = buildList {
        if (state.likedItems.isNotEmpty()) {
            add(if (state.likedItems.size == 1) "1 liked song" else "${state.likedItems.size} liked songs")
        }
        if (state.playlists.isNotEmpty()) {
            add(if (state.playlists.size == 1) "1 playlist" else "${state.playlists.size} playlists")
        }
        if (state.downloads.isNotEmpty()) {
            add(if (state.downloads.size == 1) "1 download" else "${state.downloads.size} downloads")
        }
    }
    val summary = if (summaryParts.isEmpty()) {
        "Your liked songs, playlists and downloads live here"
    } else {
        summaryParts.joinToString(" · ")
    }

    // A finished import closes the dialog and opens the new playlist - that IS the
    // confirmation - plus a short floater with the match count.
    LaunchedEffect(viewModel.importPhase) {
        val done = viewModel.importPhase as? ImportPhase.Done ?: return@LaunchedEffect
        showImport = false
        focusManager.clearFocus()
        keyboardController?.hide()
        onOpenPlaylist(done.playlistId)
        onShowMessage(
            buildString {
                append("Imported \"${done.playlistName}\" - ")
                append("${done.matched} of ${done.total} tracks")
                if (done.truncated) append(" (first 100)")
            }
        )
        viewModel.dismissImport()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        // Bottom room for the floating mini-player above the nav.
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp),
    ) {
        item {
            LibraryHeader(summary = summary, onCreate = { showCreate = true })
        }
        item {
            LibraryFilterRow(selected = filter, onSelect = { filter = it })
        }

        if (!state.loaded) {
            item { LoadingState("Loading library...") }
        }

        if (filter == LibraryFilter.ALL) {
            item {
                QuickAccessGrid(
                    likedCount = state.likedItems.size,
                    downloadCount = state.downloads.size,
                    downloadBytes = state.downloads.sumOf { it.bytes },
                    onOpenLiked = { onOpenPage(LibraryPage.FAVORITES) },
                    onPlayLiked = { if (state.likedItems.isNotEmpty()) onPlayItems(state.likedItems, 0) },
                    onOpenDownloads = { onOpenPage(LibraryPage.DOWNLOADS) },
                )
            }
        }

        // Playlists: collage cards, the + tile creates one, chevron opens the full grid.
        if (filter == LibraryFilter.ALL || filter == LibraryFilter.PLAYLISTS) {
            item {
                LibrarySectionHeader(
                    title = "Playlists",
                    count = state.playlists.size,
                    onOpen = { onOpenPage(LibraryPage.PLAYLISTS) },
                )
            }
            item {
                PlaylistsRow(
                    playlists = state.playlists,
                    previewThumbs = state.previewThumbs,
                    onCreate = { showCreate = true },
                    onOpenPlaylist = onOpenPlaylist,
                )
            }
            if (state.playlists.isEmpty()) {
                item {
                    Text(
                        text = "No playlists yet. Tap + to make your first one.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, start = 2.dp),
                    )
                }
            }
        }

        // Saved albums: hearted from the artist/album pages, kept locally.
        if (filter == LibraryFilter.ALL || filter == LibraryFilter.ALBUMS) {
            if (state.likedAlbums.isNotEmpty()) {
                item {
                    LibrarySectionHeader(title = "Saved albums", count = state.likedAlbums.size)
                }
                item {
                    SavedAlbumsRow(albums = state.likedAlbums, onOpenAlbum = onOpenAlbum)
                }
            } else if (filter == LibraryFilter.ALBUMS) {
                item {
                    LibraryEmptyCard(
                        icon = Icons.Filled.Favorite,
                        title = "No saved albums yet",
                        subtitle = "Tap the heart on an album or single to keep it here.",
                    )
                }
            }
        }

        // Followed artists: circular avatars with the Velvet ring, tap opens the artist page.
        if (filter == LibraryFilter.ALL || filter == LibraryFilter.ARTISTS) {
            if (state.followedArtists.isNotEmpty()) {
                item {
                    LibrarySectionHeader(title = "Artists you follow", count = state.followedArtists.size)
                }
                item {
                    FollowedArtistsRow(artists = state.followedArtists, onOpenArtist = onOpenArtist)
                }
            } else if (filter == LibraryFilter.ARTISTS) {
                item {
                    LibraryEmptyCard(
                        icon = MusicNoteIcon,
                        title = "No artists yet",
                        subtitle = "Follow an artist from their page and they show up here.",
                    )
                }
            }
        }

        // Import from another service + listening history, in one tidy card.
        if (filter == LibraryFilter.ALL) {
            item {
                MoreSection(
                    historySubtitle = if (state.historyItems.isEmpty()) "Nothing played yet" else {
                        val count = state.historyItems.size
                        if (count == 1) "1 song" else "$count songs"
                    },
                    onImport = { showImport = true },
                    onHistory = { onOpenPage(LibraryPage.HISTORY) },
                )
            }
        }
    }

    if (showCreate) {
        CreatePlaylistDialog(
            onDismiss = { showCreate = false },
            onCreate = viewModel::createPlaylist,
        )
    }

    if (showImport) {
        ImportDialog(
            viewModel = viewModel,
            onDismiss = {
                showImport = false
                viewModel.dismissImport()
            },
        )
    }
}

/** "Your Library" title, a short summary line and the round create-playlist button. */
@Composable
private fun LibraryHeader(summary: String, onCreate: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Your Library", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(2.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClick = onCreate),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Add,
                contentDescription = "Create playlist",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/** Filter pills under the header; scrolls sideways on narrow screens. */
@Composable
private fun LibraryFilterRow(
    selected: LibraryFilter,
    onSelect: (LibraryFilter) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LibraryFilter.entries.forEach { option ->
            FilterPill(
                text = option.label,
                selected = selected == option,
                onClick = { onSelect(option) },
            )
        }
    }
}

/** Two quick-access cards: Liked Songs (brand gradient) and Downloads. */
@Composable
private fun QuickAccessGrid(
    likedCount: Int,
    downloadCount: Int,
    downloadBytes: Long,
    onOpenLiked: () -> Unit,
    onPlayLiked: () -> Unit,
    onOpenDownloads: () -> Unit,
) {
    val downloadSubtitle = when (downloadCount) {
        0 -> "No downloads yet"
        1 -> "1 song · ${formatBytes(downloadBytes)}"
        else -> "$downloadCount songs · ${formatBytes(downloadBytes)}"
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Liked Songs: the brand pink-to-purple gradient.
        Box(
            modifier = Modifier.weight(1f).aspectRatio(1.2f)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.linearGradient(
                        listOf(VelvetBrand.NeonPink, VelvetBrand.Magenta, VelvetBrand.Purple)
                    )
                )
                .clickable(onClick = onOpenLiked)
                .padding(14.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(36.dp).clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier.size(34.dp).clip(CircleShape)
                            .background(Color.White.copy(alpha = if (likedCount > 0) 0.24f else 0.10f))
                            .clickable(enabled = likedCount > 0, onClick = onPlayLiked),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Play liked songs",
                            tint = Color.White.copy(alpha = if (likedCount > 0) 1f else 0.5f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column {
                    Text(
                        text = "Liked Songs",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (likedCount == 1) "1 song" else "$likedCount songs",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                    )
                }
            }
        }
        // Downloads: deep violet card with the download glyph.
        Box(
            modifier = Modifier.weight(1f).aspectRatio(1.2f)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceContainerHighest,
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    )
                )
                .clickable(onClick = onOpenDownloads)
                .padding(14.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        DownloadIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column {
                    Text(
                        text = "Downloads",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = downloadSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Section heading with an optional count and a round chevron into its page. */
@Composable
private fun LibrarySectionHeader(
    title: String,
    count: Int? = null,
    onOpen: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (count != null) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = if (onOpen != null) 8.dp else 0.dp),
            )
        }
        if (onOpen != null) {
            Box(
                modifier = Modifier.size(32.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClick = onOpen),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open $title",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** Playlist cards: the create tile first, then one collage card per local playlist. */
@Composable
private fun PlaylistsRow(
    playlists: List<com.velvet.app.data.PlaylistWithCount>,
    previewThumbs: List<com.velvet.app.data.PlaylistPreviewThumb>,
    onCreate: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(end = 8.dp),
    ) {
        item {
            CreatePlaylistTile(onClick = onCreate)
        }
        items(playlists, key = { it.id }) { playlist ->
            PlaylistCard(
                name = playlist.name,
                songCount = playlist.songCount,
                thumbs = previewThumbs
                    .filter { it.playlistId == playlist.id }
                    .take(4).map { it.thumbnailUrl },
                coverPath = playlist.coverPath.existingLocalImage(),
                modifier = Modifier.width(136.dp),
                onClick = { onOpenPlaylist(playlist.id) },
            )
        }
    }
}

/** Saved albums row: square artwork cards with title and artist. */
@Composable
private fun SavedAlbumsRow(
    albums: List<LikedAlbumEntity>,
    onOpenAlbum: (SongItem) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(end = 8.dp),
    ) {
        items(albums, key = { it.browseId }) { album ->
            Column(
                modifier = Modifier.width(136.dp).clip(RoundedCornerShape(18.dp))
                    .clickable {
                        onOpenAlbum(
                            SongItem(
                                id = "",
                                title = album.title,
                                subtitle = album.artistName.orEmpty(),
                                thumbnailUrl = album.thumbnailUrl,
                                browseId = album.browseId,
                                kind = ItemKind.ALBUM,
                            )
                        )
                    },
            ) {
                ArtworkImage(album.thumbnailUrl, 136.dp)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = album.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
                if (!album.artistName.isNullOrBlank()) {
                    Text(
                        text = album.artistName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                }
            }
        }
    }
}

/** Followed artists row: round avatars inside a thin pink-to-purple ring. */
@Composable
private fun FollowedArtistsRow(
    artists: List<SongItem>,
    onOpenArtist: (SongItem) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(end = 8.dp),
    ) {
        items(artists, key = { it.browseId ?: it.title }) { artist ->
            Column(
                modifier = Modifier.width(98.dp).clip(RoundedCornerShape(16.dp))
                    .clickable { onOpenArtist(artist) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier.size(88.dp).clip(CircleShape)
                        .background(Brush.linearGradient(VelvetBrand.AccentGradient))
                        .padding(2.5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        val url = artist.thumbnailUrl
                        if (!url.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(highResArtworkUrl(url) ?: url).crossfade(true).build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                MusicNoteIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = artist.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** One grouped card for Import playlist and Listening history. */
@Composable
private fun MoreSection(
    historySubtitle: String,
    onImport: () -> Unit,
    onHistory: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 22.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        LibraryActionRow(
            icon = Icons.Filled.Add,
            title = "Import playlist",
            subtitle = "From Spotify, Deezer, YouTube Music or Velvet",
            onClick = onImport,
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        )
        LibraryActionRow(
            icon = Icons.Filled.DateRange,
            title = "Listening history",
            subtitle = historySubtitle,
            chevron = true,
            onClick = onHistory,
        )
    }
}

/** One rounded utility row inside the More card with an icon tile. */
@Composable
private fun LibraryActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    chevron: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (chevron) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Friendly empty card for a filter that has nothing to show yet. */
@Composable
private fun LibraryEmptyCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(52.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** First tile of the playlists row: a "+" tile. */
@Composable
private fun CreatePlaylistTile(onClick: () -> Unit) {
    // No clip on the whole column: clipping the rounded card also cut the first letter of
    // the caption lines below it.
    Column(
        modifier = Modifier.width(136.dp).clickable { onClick() },
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceContainerHighest,
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.size(52.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = "Create playlist",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Create playlist",
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Text(
            text = "Start a new mix",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

/** Local playlist card with a 2x2 artwork collage, name and track count. */
@Composable
internal fun PlaylistCard(
    name: String,
    songCount: Int,
    thumbs: List<String?>,
    coverPath: String? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    // Clip only the artwork box: clipping the whole column cut the first letter/digit of
    // the playlist caption lines under it.
    Column(modifier = modifier.clickable { onClick() }) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (coverPath != null) {
                LocalImage(path = coverPath, modifier = Modifier.fillMaxSize())
            } else if (thumbs.isEmpty()) {
                Icon(
                    MusicNoteIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(44.dp),
                )
            } else if (thumbs.size == 1) {
                CollageCell(thumbs[0], Modifier.fillMaxSize())
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    thumbs.chunked(2).take(2).forEach { rowThumbs ->
                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            rowThumbs.forEach { url ->
                                CollageCell(url, Modifier.weight(1f).fillMaxSize())
                            }
                            if (rowThumbs.size == 1) {
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxSize()
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Text(
            text = if (songCount == 1) "1 track · By you" else "$songCount tracks · By you",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

/** One collage cell: cropped artwork with a sharp-variant attempt and plain fallback. */
@Composable
internal fun CollageCell(url: String?, modifier: Modifier = Modifier) {
    if (url.isNullOrBlank()) {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
        return
    }
    var displayUrl by remember(url) { mutableStateOf(highResArtworkUrl(url)) }
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current).data(displayUrl).crossfade(true).build(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onError = { if (displayUrl != url) displayUrl = url },
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
    )
}

/** Import-from-link dialog: link field, live progress and the result summary. */
@Composable
private fun ImportDialog(viewModel: LibraryViewModel, onDismiss: () -> Unit) {
    var link by remember { mutableStateOf("") }
    val phase = viewModel.importPhase
    val running = phase is ImportPhase.Reading || phase is ImportPhase.Matching

    AlertDialog(
        onDismissRequest = { if (!running) onDismiss() },
        title = { Text("Import playlist") },
        text = {
            Column {
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    label = { Text("Playlist link") },
                    placeholder = { Text("https://open.spotify.com/playlist/...") },
                    singleLine = true,
                    enabled = !running,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Paste a public playlist link from Spotify, Deezer or YouTube Music, or a Velvet playlist link from another phone. Other links are matched on YouTube Music; Velvet links keep every song and artist exactly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                when (phase) {
                    ImportPhase.Reading -> {
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Reading playlist...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    is ImportPhase.Matching -> {
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { phase.done.toFloat() / phase.total.coerceAtLeast(1) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Matching ${phase.done} of ${phase.total} tracks on YouTube Music...",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    is ImportPhase.Done -> {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = buildString {
                                append("Imported \"${phase.playlistName}\" - ")
                                append("${phase.matched} of ${phase.total} tracks matched.")
                                if (phase.truncated) append(" Large playlists are capped at the first 100 tracks.")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    is ImportPhase.Failed -> {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = phase.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    ImportPhase.Idle -> Unit
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { viewModel.importPlaylist(link) },
                enabled = link.isNotBlank() && !running && phase !is ImportPhase.Done,
            ) { Text("Import") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (running) "Cancel" else "Close") }
        },
    )
}

/** Human-readable byte size for the downloads card ("18 MB"). */
internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.0f MB".format(bytes / (1L shl 20).toDouble())
    else -> "${bytes / 1024} KB"
}
