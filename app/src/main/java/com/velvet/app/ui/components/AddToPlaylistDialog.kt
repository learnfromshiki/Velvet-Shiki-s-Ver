package com.velvet.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.velvet.app.data.AppContainer
import com.velvet.app.data.PlaylistWithCount
import com.velvet.core.SongItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * "Add to playlist" picker (A2): lists local playlists with a check mark on the
 * ones that already hold the song (tap toggles add/remove), or creates a new
 * playlist and adds the song to it. Reports via [onAdded] for the floater.
 */
@Composable
fun AddToPlaylistDialog(
    container: AppContainer,
    song: SongItem,
    onDismiss: () -> Unit,
    onAdded: (String) -> Unit,
) {
    val repo = container.libraryRepository
    val scope = rememberCoroutineScope()
    var playlists by remember { mutableStateOf<List<PlaylistWithCount>>(emptyList()) }
    var contained by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        playlists = runCatching { repo.playlists.first() }.getOrDefault(emptyList())
        contained = repo.playlistsContaining(song.id)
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
                                onAdded("Added to $name")
                            }
                            onDismiss()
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to playlist") },
        text = {
            Column {
                if (playlists.isEmpty()) {
                    Text(
                        text = "No playlists yet.",
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                playlists.forEach { playlist ->
                    val has = playlist.id in contained
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                            .clickable {
                                scope.launch {
                                    if (has) {
                                        repo.removeFromPlaylist(playlist.id, song.id)
                                        contained = contained - playlist.id
                                        onAdded("Removed from ${playlist.name}")
                                    } else {
                                        repo.addToPlaylist(playlist.id, song)
                                        contained = contained + playlist.id
                                        onAdded("Added to ${playlist.name}")
                                    }
                                }
                            }
                            .padding(vertical = 12.dp),
                    ) {
                        Text(
                            text = playlist.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (has) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (has) {
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = "In this playlist",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                TextButton(onClick = { creating = true }) { Text("New playlist") }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}
