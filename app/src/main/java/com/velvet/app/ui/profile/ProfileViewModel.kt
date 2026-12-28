package com.velvet.app.ui.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.velvet.app.data.AppContainer
import com.velvet.app.data.MusicPreferences
import com.velvet.app.data.UserTasteProfile
import com.velvet.app.data.normalizeArtistKey
import com.velvet.app.ui.CloseableViewModel
import com.velvet.core.ItemKind
import com.velvet.core.SongItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Numbers shown in the profile stat tiles. */
data class ProfileStats(
    val songsPlayed: Int = 0,
    val minutesListened: Long = 0,
    val likedCount: Int = 0,
    val topArtist: String? = null,
)

data class ProfileUiState(
    val name: String = "",
    /** Local file path of the uploaded profile photo, or null for the initial avatar. */
    val photoPath: String? = null,
    val preferences: MusicPreferences = MusicPreferences(),
    val stats: ProfileStats = ProfileStats(),
    /** Most-loved artists from the local taste profile, with the data to open their page. */
    val topArtists: List<SongItem> = emptyList(),
    val loading: Boolean = true,
)

/**
 * Local profile: display name, stated picks, and listening stats computed from the
 * on-device library and taste profile. No account, nothing leaves the phone.
 */
class ProfileViewModel(private val container: AppContainer) : CloseableViewModel() {
    var state by mutableStateOf(ProfileUiState())
        private set

    init {
        scope.launch {
            val name = try {
                container.profileName()
            } catch (e: Exception) {
                ""
            }
            val prefs = try {
                container.musicPreferences()
            } catch (e: Exception) {
                MusicPreferences()
            }
            val photo = try {
                container.profilePhotoPath()
            } catch (e: Exception) {
                null
            }
            state = state.copy(name = name, photoPath = photo, preferences = prefs)
        }
        loadStats()
    }

    private fun loadStats() {
        scope.launch {
            val sessions = runCatching { container.listeningSessionDao.recent(2000) }
                .getOrDefault(emptyList())
            val liked = runCatching { container.likeDao.observeLikedSongs().first() }
                .getOrDefault(emptyList())
            val catalog = runCatching { container.artistDao.all() }.getOrDefault(emptyList())
            val profile = runCatching { UserTasteProfile(container).compute() }.getOrNull()
            val catalogByName = catalog.associateBy { normalizeArtistKey(it.name) }
            val topArtists = profile?.artistScores.orEmpty().entries
                .filter { it.value > 0.0 }
                .sortedByDescending { it.value }
                .take(8)
                .mapNotNull { (key, _) ->
                    val entity = catalogByName[key] ?: return@mapNotNull null
                    SongItem(
                        id = "",
                        title = entity.name,
                        subtitle = "Artist",
                        thumbnailUrl = entity.thumbnailUrl,
                        browseId = entity.browseId,
                        kind = ItemKind.ARTIST,
                    )
                }
            val totalListened = sessions.sumOf { it.listenedMs }
            val songsPlayed = sessions.filter { it.listenedMs >= 30_000L }
                .distinctBy { it.songId }
                .size
            state = state.copy(
                stats = ProfileStats(
                    songsPlayed = songsPlayed,
                    minutesListened = totalListened / 60_000L,
                    likedCount = liked.size,
                    topArtist = topArtists.firstOrNull()?.title,
                ),
                topArtists = topArtists,
                loading = false,
            )
        }
    }

    /** Save a new display name (1..40 characters). Blank names are ignored. */
    fun rename(name: String) {
        val trimmed = name.trim().take(40)
        if (trimmed.isBlank()) return
        state = state.copy(name = trimmed)
        scope.launch { runCatching { container.setProfileName(trimmed) } }
    }

    /** Copy the picked image into private storage and show it as the profile photo. */
    fun setPhoto(uri: android.net.Uri, onResult: (Boolean) -> Unit = {}) {
        scope.launch {
            val saved = runCatching { container.setProfilePhoto(uri) }.getOrDefault(false)
            if (saved) {
                state = state.copy(photoPath = runCatching { container.profilePhotoPath() }.getOrNull())
            }
            onResult(saved)
        }
    }

    /** Remove the profile photo and return to the gradient initial avatar. */
    fun removePhoto(onDone: () -> Unit = {}) {
        scope.launch {
            runCatching { container.clearProfilePhoto() }
            state = state.copy(photoPath = null)
            onDone()
        }
    }

    /** Re-read saved picks (after Profile > Edit picks saved new ones). */
    fun reloadPreferences() {
        scope.launch {
            val prefs = runCatching { container.musicPreferences() }
                .getOrDefault(MusicPreferences())
            state = state.copy(preferences = prefs)
        }
    }
}
