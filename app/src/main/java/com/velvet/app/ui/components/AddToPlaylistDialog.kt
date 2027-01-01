package com.velvet.app.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.velvet.app.data.AppContainer
import com.velvet.app.data.PlaylistWithCount
import com.velvet.app.data.existingLocalImage
import com.velvet.app.ui.library.CollageCell
import com.velvet.core.SongItem
import kotlinx.coroutines.launch

/**
 * "Saved in" picker: bottom sheet with Liked Songs and all local playlists, each with
 * its picture (custom cover or song collage), a search field and a new-playlist row.
 * Tap a row to add/remove the song; tap a playlist picture to change it. Reports via
 * [onAdded] for the floater.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistDialog(
    container: AppContainer,
    song: SongItem,
    onDismiss: () -> Unit,
    onAdded: (String) -> Unit,
) {
    val repo = container.libraryRepository
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val allPlaylists by repo.playlists.collectAsState(initial = emptyList())
    val previewThumbs by repo.playlistPreviews.collectAsState(initial = emptyList())
    val likedIds by repo.likedIds.collectAsState(initial = emptyList())
    val isLiked = song.id in likedIds
    var contained by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var query by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    // Which playlist the phone's photo picker is choosing a picture for.
    var coverTargetId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(song.id) {
        contained = repo.playlistsContaining(song)
    }

    val coverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = coverTargetId
        coverTargetId = null
        if (uri != null && target != null) {
            scope.launch {
                val saved = runCatching { container.localImages.savePlaylistCover(target, uri) }
                    .getOrDefault(false)
                var ok = false
                if (saved) {
                    val path = container.localImages.playlistCoverFile(target).absolutePath
                    ok = runCatching { repo.setPlaylistCover(target, path) }.isSuccess
                }
                if (!ok) runCatching { container.localImages.deletePlaylistCover(target) }
                onAdded(
                    if (ok) "Playlist picture updated"
                    else "Couldn't use that picture. Try another one."
                )
            }
        }
    }
    val pickCover: (Long) -> Unit = { id ->
        coverTargetId = id
        coverPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    if (creating) {
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text("New playlist") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        val name = newName.trim()
                        scope.launch {
                            val id = runCatching { repo.createPlaylist(name) }.getOrNull()
                            if (id != null) {
                                repo.addToPlaylist(id, song)
                                contained = contained + (id to song.id)
                                onAdded("Added to $name")
                            }
                            newName = ""
                            creating = false
                        }
                    },
                ) { Text("Create and add") }
            },
            dismissButton = {
                TextButton(onClick = { creating = false }) { Text("Cancel") }
            },
        )
        return
    }

    val filtered = allPlaylists.filter {
        query.isBlank() || it.name.contains(query.trim(), ignoreCase = true)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Saved in",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { newName = ""; creating = true }) {
                    Text("New playlist")
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Find playlist") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {}),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                item(key = "liked") {
                    SavedInRow(
                        title = "Liked Songs",
                        subtitle = "Default",
                        checked = isLiked,
                        onClick = {
                            scope.launch {
                                val nowLiked = runCatching { repo.toggleLike(song) }
                                    .getOrDefault(!isLiked)
                                onAdded(
                                    if (nowLiked) "Liked ${song.title}"
                                    else "Removed ${song.title} from Liked"
                                )
                            }
                        },
                        cover = {
                            Box(
                                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF7C4DFF), Color(0xFFB39DDB))
                                        )
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.Favorite,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        },
                    )
                }
                items(filtered, key = { it.id }) { playlist ->
                    val has = playlist.id in contained
                    SavedInRow(
                        title = playlist.name,
                        subtitle = if (playlist.songCount == 1) "1 song" else "${playlist.songCount} songs",
                        checked = has,
                        onClick = {
                            scope.launch {
                                if (has) {
                                    repo.removeFromPlaylist(playlist.id, contained[playlist.id] ?: song.id)
                                    contained = contained - playlist.id
                                    onAdded("Removed from ${playlist.name}")
                                } else {
                                    repo.addToPlaylist(playlist.id, song)
                                    contained = contained + (playlist.id to song.id)
                                    onAdded("Added to ${playlist.name}")
                                }
                            }
                        },
                        cover = {
                            PlaylistCoverThumb(
                                playlist = playlist,
                                thumbs = previewThumbs
                                    .filter { it.playlistId == playlist.id }
                                    .take(4).map { it.thumbnailUrl },
                                onEditPicture = { pickCover(playlist.id) },
                            )
                        },
                    )
                }
                item(key = "new") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                            .clickable { newName = ""; creating = true }
                            .padding(vertical = 8.dp),
                    ) {
                        Box(
                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = "New playlist",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text("Done")
            }
        }
    }
}

/** One "Saved in" row: picture, name, song count, and checked/plus marker. */
@Composable
private fun SavedInRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onClick: () -> Unit,
    cover: @Composable () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
        modifier = Modifier.fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        cover()
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (checked) {
            Box(
                modifier = Modifier.size(28.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = "Saved",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            Box(
                modifier = Modifier.size(28.dp).clip(CircleShape)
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

/** 56dp playlist picture: custom cover or 2x2 song collage, with a small photo badge to change it. */
@Composable
private fun PlaylistCoverThumb(
    playlist: PlaylistWithCount,
    thumbs: List<String?>,
    onEditPicture: () -> Unit,
) {
    val coverPath = playlist.coverPath.existingLocalImage()
    Box(
        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onEditPicture),
    ) {
        when {
            coverPath != null -> LocalImage(path = coverPath, modifier = Modifier.fillMaxSize())
            thumbs.isEmpty() -> Icon(
                MusicNoteIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center).size(26.dp),
            )
            thumbs.size == 1 -> CollageCell(thumbs[0], Modifier.fillMaxSize())
            else -> Column(modifier = Modifier.fillMaxSize()) {
                thumbs.chunked(2).take(2).forEach { rowThumbs ->
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        rowThumbs.forEach { url -> CollageCell(url, Modifier.weight(1f).fillMaxSize()) }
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
        // Small badge that says "you can change this picture".
        Box(
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(4.dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = PhotoIcon,
                contentDescription = "Change playlist picture",
                tint = Color.White,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}
