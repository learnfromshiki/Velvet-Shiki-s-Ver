package com.velvet.app.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.velvet.app.data.AppContainer
import com.velvet.app.data.ArtistPick
import com.velvet.app.data.GenreCatalog
import com.velvet.app.data.MusicPreferences
import com.velvet.app.ui.components.ArtworkImage
import com.velvet.app.ui.components.BackButton
import com.velvet.app.ui.components.FilterPill
import com.velvet.app.ui.components.screenInsets
import com.velvet.core.ItemKind
import com.velvet.core.SongItem
import com.velvet.core.classifiedKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Two-step music preference picker, reused by onboarding and Profile > Edit picks.
 * Step 1: favorite genres. Step 2: favorite artists (live search, multi-select).
 * Existing picks are preloaded, so editing never starts from scratch. [onSaved] receives
 * the picks; the caller persists them (the picker itself never writes storage).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreferencePickerScreen(
    container: AppContainer,
    onCancel: (() -> Unit)?,
    onSaved: (MusicPreferences) -> Unit,
    onSkip: (() -> Unit)? = null,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var selectedGenres by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedArtists by remember { mutableStateOf<List<ArtistPick>>(emptyList()) }

    LaunchedEffect(Unit) {
        val saved = try {
            container.musicPreferences()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (saved != null) {
            selectedGenres = saved.genres.toSet()
            selectedArtists = saved.artists
        }
    }

    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchFailed by remember { mutableStateOf(false) }
    var searchedQuery by remember { mutableStateOf("") }
    var retryTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(query, retryTick) {
        val q = query.trim()
        searchFailed = false
        if (q.isBlank()) {
            results = emptyList()
            searching = false
            searchedQuery = ""
            return@LaunchedEffect
        }
        searching = true
        delay(300)
        val items = try {
            container.youTube.search(q)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            searching = false
            searchedQuery = q
            results = emptyList()
            searchFailed = true
            return@LaunchedEffect
        }
        searching = false
        searchedQuery = q
        results = items
            .filter { it.classifiedKind == ItemKind.ARTIST && !it.browseId.isNullOrBlank() }
            .distinctBy { it.browseId }
            .take(15)
    }

    Box(
        modifier = Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(
                    MaterialTheme.colorScheme.surfaceContainerLow,
                    MaterialTheme.colorScheme.background,
                )
            )
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize().screenInsets()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onCancel != null) {
                    BackButton(onClick = onCancel)
                } else {
                    Spacer(Modifier.width(44.dp))
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "PERSONALIZE",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = if (step == 0) "Your music taste" else "Your artists",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                Text(
                    text = "${step + 1}/2",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(2) { index ->
                    Box(
                        modifier = Modifier.weight(1f).height(3.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (index <= step) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                }
            }
            Spacer(Modifier.height(20.dp))

            Column(
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                if (step == 0) {
                    Text(
                        text = "What do you love to listen to?",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Pick a few genres. Velvet builds your home, Your mix and For you from them.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(20.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GenreCatalog.ALL.forEach { genre ->
                            FilterPill(
                                text = genre,
                                selected = genre in selectedGenres,
                            ) {
                                selectedGenres = if (genre in selectedGenres) {
                                    selectedGenres - genre
                                } else {
                                    selectedGenres + genre
                                }
                            }
                        }
                    }
                    if (selectedGenres.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = if (selectedGenres.size == 1) "1 genre selected" else "${selectedGenres.size} genres selected",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else {
                    Text(
                        text = "Which artists do you love?",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Search and tap the singers you listen to. You can change this any time in Profile.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search artists") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (selectedArtists.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Selected (${selectedArtists.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            selectedArtists.forEach { pick ->
                                FilterPill(text = pick.name, selected = true) {
                                    selectedArtists = selectedArtists.filterNot {
                                        it.name.equals(pick.name, ignoreCase = true)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    when {
                        query.isBlank() -> {
                            Text(
                                text = "Suggestions",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ARTIST_SUGGESTIONS.forEach { name ->
                                    FilterPill(text = name, selected = false) { query = name }
                                }
                            }
                        }
                        searching -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Searching artists...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        searchFailed -> {
                            Text(
                                text = "Could not search artists. Check your connection and try again.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            TextButton(onClick = { retryTick++ }) { Text("Try again") }
                        }
                        results.isEmpty() && searchedQuery.isNotBlank() -> {
                            Text(
                                text = "No artists found for \"$searchedQuery\".",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        else -> {
                            results.forEach { artist ->
                                val browseId = artist.browseId.orEmpty()
                                val selected = selectedArtists.any { it.browseId == browseId }
                                ArtistResultRow(
                                    artist = artist,
                                    selected = selected,
                                    onToggle = {
                                        selectedArtists = if (selected) {
                                            selectedArtists.filterNot { it.browseId == browseId }
                                        } else {
                                            selectedArtists + ArtistPick(
                                                name = artist.title,
                                                browseId = browseId,
                                                thumbnailUrl = artist.thumbnailUrl,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            Spacer(Modifier.height(8.dp))
            if (step == 0) {
                Button(
                    onClick = { step = 1 },
                    enabled = selectedGenres.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text("Continue", style = MaterialTheme.typography.labelLarge)
                }
            } else {
                Button(
                    onClick = {
                        onSaved(
                            MusicPreferences(
                                genres = selectedGenres.toList(),
                                artists = selectedArtists,
                            )
                        )
                    },
                    enabled = selectedGenres.isNotEmpty() || selectedArtists.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text("Save my picks", style = MaterialTheme.typography.labelLarge)
                }
            }
            if (onSkip != null) {
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Skip for now", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

/** One search result in the artist step: artwork, name and a select/add badge. */
@Composable
private fun ArtistResultRow(
    artist: SongItem,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "${artist.title}, artist"
                stateDescription = if (selected) "Selected" else "Not selected"
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable { onToggle() }
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkImage(artist.thumbnailUrl, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = artist.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Artist",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            modifier = Modifier.size(32.dp).clip(CircleShape)
                .then(
                    if (selected) {
                        Modifier.background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.secondary,
                                    MaterialTheme.colorScheme.tertiary,
                                )
                            )
                        )
                    } else {
                        Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (selected) Icons.Filled.Check else Icons.Filled.Add,
                contentDescription = null,
                tint = if (selected) Color(0xFF1F0710) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private val ARTIST_SUGGESTIONS = listOf(
    "The Weeknd", "SZA", "Taylor Swift", "Bad Bunny",
    "Billie Eilish", "Drake", "Ariana Grande", "Kendrick Lamar",
)
