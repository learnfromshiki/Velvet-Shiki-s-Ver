package com.velvet.app.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.velvet.app.BuildConfig
import com.velvet.app.data.AppContainer
import com.velvet.app.data.existingLocalImage
import com.velvet.app.ui.components.ArtworkImage
import com.velvet.app.ui.components.BackButton
import com.velvet.app.ui.components.DownloadIcon
import com.velvet.app.ui.components.FilterPill
import com.velvet.app.ui.components.LibraryIcon
import com.velvet.app.ui.components.LocalImage
import com.velvet.app.ui.components.MusicNoteIcon
import com.velvet.app.ui.components.PhotoIcon
import com.velvet.app.ui.library.LibraryPage
import com.velvet.app.ui.library.LibraryViewModel
import com.velvet.core.SongItem

/**
 * Spotify-style local profile: avatar, editable name, listening stats, your music picks
 * (genres and artists with Edit picks), top artists, and one-tap shortcuts to Liked Songs,
 * playlists, downloads, history and Settings. Reached from the avatar on the top bar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    container: AppContainer,
    libraryViewModel: LibraryViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPage: (LibraryPage) -> Unit,
    onEditPicks: () -> Unit,
    onPlayLiked: () -> Unit,
    onOpenArtist: (SongItem) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onShowMessage: (String) -> Unit = {},
    refreshKey: Int = 0,
) {
    val viewModel = remember(refreshKey) { ProfileViewModel(container) }
    DisposableEffect(viewModel) { onDispose { viewModel.close() } }
    val state = viewModel.state
    val library = libraryViewModel.state
    var showRename by remember { mutableStateOf(false) }
    // System photo picker: no storage permission needed, the picture is copied right away.
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.setPhoto(uri) { ok ->
                onShowMessage(
                    if (ok) "Profile photo updated"
                    else "Couldn't use that picture. Try another one."
                )
            }
        }
    }
    val pickProfilePhoto: () -> Unit = {
        photoPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.background,
                        ),
                        endY = 760f,
                    )
                )
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            // Fixed-style top row: back to where the user came from.
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(start = 12.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackButton(onClick = onBack)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Profile",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings")
                }
            }

            // ---- Hero: avatar, name, edit name.
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Tappable avatar with a round + badge: opens the phone's photo picker.
                Box(contentAlignment = Alignment.BottomEnd) {
                    ProfileAvatar(
                        name = state.name,
                        photoPath = state.photoPath,
                        size = 104.dp,
                        modifier = Modifier.clip(CircleShape)
                            .clickable { pickProfilePhoto() }
                            .semantics { contentDescription = "Change profile photo" },
                    )
                    Box(
                        modifier = Modifier.offset(x = (-2).dp, y = (-2).dp)
                            .size(32.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.background)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.secondary,
                                        MaterialTheme.colorScheme.tertiary,
                                    )
                                )
                            )
                            .clickable { pickProfilePhoto() }
                            .semantics { contentDescription = "Change profile photo" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            PhotoIcon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = state.name.ifBlank { "Velvet listener" },
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Local profile · No account needed",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { showRename = true },
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Edit name", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = pickProfilePhoto,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            PhotoIcon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (state.photoPath == null) "Upload photo" else "Change photo",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                if (state.photoPath != null) {
                    TextButton(
                        onClick = {
                            viewModel.removePhoto { onShowMessage("Profile photo removed") }
                        },
                    ) {
                        Text(
                            text = "Remove photo",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // ---- Stats: played, minutes, liked, playlists.
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatTile(
                    value = state.stats.songsPlayed.toString(),
                    label = "Songs played",
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    value = formatMinutes(state.stats.minutesListened),
                    label = "Minutes",
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    value = library.likedItems.size.toString(),
                    label = "Liked",
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    value = library.playlists.size.toString(),
                    label = "Playlists",
                    modifier = Modifier.weight(1f),
                )
            }

            // ---- Your music picks: genres and artists chosen at onboarding.
            SectionHeaderRow(
                title = "Your music picks",
                actionLabel = if (state.preferences.isEmpty) "Choose" else "Edit",
                onAction = onEditPicks,
            )
            if (state.preferences.isEmpty) {
                Text(
                    text = "Pick genres and artists you love. Velvet uses them to fill Home with music made for you.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onEditPicks,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.padding(horizontal = 20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text("Choose your music")
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.preferences.genres.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.preferences.genres.take(6).forEach { genre ->
                                FilterPill(text = genre, selected = true, onClick = onEditPicks)
                            }
                        }
                    }
                    if (state.preferences.artists.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.preferences.artists.take(6).forEach { pick ->
                                FilterPill(text = pick.name, selected = false, onClick = onEditPicks)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            // ---- Top artists from the local taste profile.
            SectionHeaderRow(title = "Top artists")
            if (state.loading) {
                Text(
                    text = "Reading your listening...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            } else if (state.topArtists.isEmpty()) {
                Text(
                    text = "Play a few songs and the artists you listen to most show up here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    items(state.topArtists, key = { it.browseId ?: it.title }) { artist ->
                        Column(
                            modifier = Modifier.width(88.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenArtist(artist) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier.size(80.dp).clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!artist.thumbnailUrl.isNullOrBlank()) {
                                    ArtworkImage(artist.thumbnailUrl, 80.dp)
                                } else {
                                    Icon(
                                        MusicNoteIcon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(32.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = artist.title,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            // ---- Library shortcuts (same destinations as the Library tab pages).
            SectionHeaderRow(title = "Your library")
            ProfileRow(
                icon = Icons.Filled.Favorite,
                title = "Liked Songs",
                subtitle = if (library.likedItems.size == 1) "1 song" else "${library.likedItems.size} songs",
                onClick = { onOpenPage(LibraryPage.FAVORITES) },
                trailing = {
                    IconButton(
                        onClick = onPlayLiked,
                        enabled = library.likedItems.isNotEmpty(),
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Play liked songs",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
            )
            ProfileRow(
                icon = MusicNoteIcon,
                title = "Playlists",
                subtitle = if (library.playlists.size == 1) "1 playlist" else "${library.playlists.size} playlists",
                onClick = { onOpenPage(LibraryPage.PLAYLISTS) },
            )
            ProfileRow(
                icon = DownloadIcon,
                title = "Downloads",
                subtitle = if (library.downloads.isEmpty()) "Nothing downloaded yet"
                else if (library.downloads.size == 1) "1 song" else "${library.downloads.size} songs",
                onClick = { onOpenPage(LibraryPage.DOWNLOADS) },
            )
            ProfileRow(
                icon = Icons.Filled.DateRange,
                title = "Listening history",
                subtitle = if (library.historyItems.isEmpty()) "Nothing played yet"
                else if (library.historyItems.size == 1) "1 song" else "${library.historyItems.size} songs",
                onClick = { onOpenPage(LibraryPage.HISTORY) },
            )

            // ---- App shortcuts.
            SectionHeaderRow(title = "Velvet")
            ProfileRow(
                icon = Icons.Filled.Settings,
                title = "Settings",
                subtitle = "Playback, storage, backup, theme and updates",
                onClick = onOpenSettings,
            )
            ProfileRow(
                icon = LibraryIcon,
                title = "About Velvet",
                subtitle = "Version ${BuildConfig.VERSION_NAME}",
                showChevron = false,
                onClick = {},
            )

            Spacer(Modifier.height(96.dp))
        }
    }

    if (showRename) {
        var name by remember(state.name) { mutableStateOf(state.name) }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Your name") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 40) name = it },
                    label = { Text("Display name") },
                    placeholder = { Text("How should Velvet greet you?") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.rename(name)
                        showRename = false
                    },
                    enabled = name.isNotBlank(),
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text("Cancel") }
            },
        )
    }
}

/** Avatar: the uploaded photo when set, else the brand gradient with the name's initial. */
@Composable
private fun ProfileAvatar(
    name: String,
    photoPath: String?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "V"
    val photo = photoPath.existingLocalImage()
    Box(
        modifier = modifier.size(size).clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.secondary,
                        MaterialTheme.colorScheme.tertiary,
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) {
            LocalImage(
                path = photo,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
        } else {
            Text(
                text = initial,
                style = MaterialTheme.typography.headlineMedium,
                color = Color(0xFF1F0710),
            )
        }
    }
}

/** One rounded stat tile (value on top, label underneath). */
@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/** Section title with an optional trailing text action (e.g. "Edit picks"). */
@Composable
private fun SectionHeaderRow(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/** One profile shortcut row with an icon tile, title and subtitle. */
@Composable
private fun ProfileRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    showChevron: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            trailing()
        } else if (showChevron) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "45" minutes under an hour, "1.2K" after 1000 minutes. */
private fun formatMinutes(minutes: Long): String = when {
    minutes < 1000 -> minutes.toString()
    else -> String.format(java.util.Locale.US, "%.1fK", minutes / 1000.0)
}
