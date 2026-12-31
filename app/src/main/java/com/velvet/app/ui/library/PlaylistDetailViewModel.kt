package com.velvet.app.ui.library

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.velvet.app.data.AppContainer
import com.velvet.app.ui.CloseableViewModel
import com.velvet.app.data.PlaylistEntity
import com.velvet.app.data.SongEntity
import com.velvet.app.data.toSongItem
import com.velvet.core.SongItem
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

data class PlaylistDetailUiState(
    val playlist: PlaylistEntity? = null,
    val songs: List<SongEntity> = emptyList(),
    val loaded: Boolean = false,
) {
    /** Playable rows in playlist order. */
    val items: List<SongItem> get() = songs.map { it.toSongItem() }
}

/** Local playlist detail state. entity + ordered songs from Room flows, edits via repository. */
class PlaylistDetailViewModel(
    private val container: AppContainer,
    private val playlistId: Long,
) : CloseableViewModel() {
    var state by mutableStateOf(PlaylistDetailUiState())
        private set

    init {
        scope.launch {
            container.libraryRepository.playlist(playlistId)
                .catch { state = state.copy(loaded = true) }
                .collect { state = state.copy(playlist = it, loaded = true) }
        }
        scope.launch {
            container.libraryRepository.playlistSongs(playlistId)
                .catch { state = state.copy(loaded = true) }
                .collect { state = state.copy(songs = it, loaded = true) }
        }
    }

    fun rename(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        scope.launch { runCatching { container.libraryRepository.renamePlaylist(playlistId, trimmed) } }
    }

    fun delete() {
        scope.launch {
            runCatching { container.libraryRepository.deletePlaylist(playlistId) }
            container.localImages.deletePlaylistCover(playlistId)
        }
    }

    /** Copy the picked image into private storage and use it as this playlist's cover. */
    fun setCover(uri: Uri, onResult: (Boolean) -> Unit = {}) {
        scope.launch {
            val saved = runCatching { container.localImages.savePlaylistCover(playlistId, uri) }
                .getOrDefault(false)
            var ok = false
            if (saved) {
                val path = container.localImages.playlistCoverFile(playlistId).absolutePath
                ok = runCatching { container.libraryRepository.setPlaylistCover(playlistId, path) }
                    .isSuccess
            }
            if (!ok) runCatching { container.localImages.deletePlaylistCover(playlistId) }
            onResult(ok)
        }
    }

    /** Drop the custom cover and go back to the song collage. */
    fun removeCover(onResult: (Boolean) -> Unit = {}) {
        scope.launch {
            val ok = runCatching { container.libraryRepository.setPlaylistCover(playlistId, null) }
                .isSuccess
            container.localImages.deletePlaylistCover(playlistId)
            onResult(ok)
        }
    }

    fun move(fromPosition: Int, toPosition: Int) {
        scope.launch {
            runCatching {
                container.libraryRepository.moveInPlaylist(
                    playlistId,
                    fromPosition,
                    toPosition
                )
            }
        }
    }

    fun add(song: SongItem) {
        scope.launch { runCatching { container.libraryRepository.addToPlaylist(playlistId, song) } }
    }

    fun remove(songId: String) {
        scope.launch { runCatching { container.libraryRepository.removeFromPlaylist(playlistId, songId) } }
    }

    /** Queue every song in the playlist for offline download (progress floaters come from the downloader). */
    fun downloadAll() {
        state.items.forEach { container.downloader.download(it) }
    }
}
