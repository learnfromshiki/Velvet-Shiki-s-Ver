package com.velvet.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.velvet.app.data.AppContainer
import com.velvet.app.data.persistence.RestoreOutcome
import com.velvet.app.data.persistence.backupFolderPickerUri
import com.velvet.app.BuildConfig
import com.velvet.app.updater.ReleaseNote
import com.velvet.app.updater.ReleaseNotes
import com.velvet.app.playback.PlayerConnection
import com.velvet.app.ui.album.AlbumScreen
import com.velvet.app.ui.artist.ArtistScreen
import com.velvet.app.ui.category.CategoryScreen
import com.velvet.app.ui.components.AddToPlaylistDialog
import com.velvet.app.ui.components.LocalImage
import com.velvet.app.ui.components.SPLASH_MS
import com.velvet.app.ui.components.VelvetSplash
import com.velvet.app.ui.components.LibraryIcon
import com.velvet.app.ui.components.blockTouchesBehind
import com.velvet.app.ui.components.screenInsets
import com.velvet.app.ui.onboarding.OnboardingScreen
import com.velvet.app.ui.onboarding.PreferencePickerScreen
import com.velvet.app.ui.profile.ProfileScreen
import com.velvet.app.ui.search.ListeningOverlay
import com.velvet.app.ui.components.MicIcon
import com.velvet.app.ui.home.HomeScreen
import com.velvet.app.ui.home.HomeViewModel
import com.velvet.app.ui.home.MixCollection
import com.velvet.app.ui.home.MixDetailScreen
import com.velvet.app.ui.library.LibraryDetailPage
import com.velvet.app.ui.library.LibraryPage
import com.velvet.app.ui.library.LibraryScreen
import com.velvet.app.ui.library.PlaylistDetailScreen
import com.velvet.app.ui.library.LibraryViewModel
import com.velvet.app.ui.player.NowPlayingScreen
import com.velvet.app.ui.player.PlayerBar
import com.velvet.app.ui.search.SearchOverlay
import com.velvet.app.ui.search.SearchViewModel
import com.velvet.app.ui.settings.SettingsScreen
import com.velvet.app.ui.updater.UpdateDialog
import com.velvet.app.ui.updater.WhatsNewDialog
import com.velvet.app.data.existingLocalImage
import com.velvet.app.updater.UpdateChecker
import com.velvet.app.updater.UpdateInfo
import com.velvet.app.updater.UpdateManager
import com.velvet.core.CategoryItem
import com.velvet.core.ItemKind
import com.velvet.core.SongItem
import com.velvet.core.classifiedKind
import com.velvet.core.withoutOtherArtistCopiesOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Tab { HOME, LIBRARY }

/** Compact search panel metrics: must match CompactSongRow/ArtistPinRow (44dp art + 8dp padding each side). */
private val SearchPanelRowHeight = 60.dp

/** "Recently played" header + Clear action row in the compact search panel. */
private val SearchRecentHeaderHeight = 52.dp

// QA-06: saveable savers so navigation state survives rotation/process death.
// SongItem/CategoryItem are plain innertube models (not Parcelable), so they
// are encoded as string lists (browseId, title, thumbnail, subtitle, params, kind).
private fun encodeSongItem(item: SongItem): List<String> = listOf(
    item.browseId.orEmpty(),
    item.title,
    item.thumbnailUrl.orEmpty(),
    item.subtitle,
    item.browseParams.orEmpty(),
    item.kind.name,
)

private fun decodeSongItem(parts: List<String>): SongItem = SongItem(
    id = "",
    title = parts.getOrElse(1) { "" },
    subtitle = parts.getOrElse(3) { "" },
    thumbnailUrl = parts.getOrElse(2) { "" }.ifBlank { null },
    browseId = parts.getOrElse(0) { "" }.ifBlank { null },
    kind = runCatching { ItemKind.valueOf(parts.getOrElse(5) { "" }) }
        .getOrDefault(ItemKind.UNKNOWN),
    browseParams = parts.getOrElse(4) { "" }.ifBlank { null },
)

private val ArtistStackSaver = listSaver<List<SongItem>, List<String>>(
    save = { stack -> stack.map { encodeSongItem(it) } },
    restore = { saved -> saved.map { decodeSongItem(it) } },
)

private val SongItemSaver = listSaver<SongItem?, List<String>>(
    save = { item -> item?.let { listOf(encodeSongItem(it)) } ?: emptyList() },
    restore = { saved -> saved.firstOrNull()?.let { decodeSongItem(it) } },
)

private val CategoryItemSaver = listSaver<CategoryItem?, List<String>>(
    save = { item ->
        item?.let {
            listOf(
                listOf(it.title, it.browseId, it.params.orEmpty(), it.colorArgb?.toString().orEmpty())
            )
        } ?: emptyList()
    },
    restore = { saved ->
        saved.firstOrNull()?.let { parts ->
            CategoryItem(
                title = parts.getOrElse(0) { "" },
                browseId = parts.getOrElse(1) { "" },
                params = parts.getOrElse(2) { "" }.ifBlank { null },
                colorArgb = parts.getOrElse(3) { "" }.toLongOrNull(),
            )
        }
    },
)

private val PlaylistIdSaver = listSaver<Long?, String>(
    save = { value -> if (value == null) emptyList() else listOf(value.toString()) },
    restore = { saved -> saved.firstOrNull()?.toLongOrNull() },
)

/**
 * App scaffold with layered, animated transitions (M4 polish):
 * - Persistent header: tab title ("Velvet"/"Library") left, Settings and Search right;
 *   tapping Search expands it in place.
 * - Tabs crossfade/slide. Settings slides in from the right. Search panel expands from the header.
 * - The full player is an overlay ABOVE the scaffold that slides up when the mini-player is tapped
 *   and slides back down on Back/close, revealing the exact tab/scroll position underneath.
 * - The mini-player animates in when a queue appears.
 */
@Composable
fun VelvetApp(container: AppContainer, connection: PlayerConnection, connectivity: ConnectivityMonitor) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // First-launch boundary.
    var onboarded by remember { mutableStateOf<Boolean?>(null) }
    var showIdentify by remember { mutableStateOf(false) }
    // A5: songs whose download is running, so the player can show a spinner
    // on the download action instead of announcing it in a floater.
    val downloadingIds by container.downloader.inFlight.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    // Identify music needs the mic: ask at the tap, then open the listening overlay.
    val micPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) showIdentify = true }
    fun startIdentify() {
        if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            showIdentify = true
        } else {
            micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
        }
    }
    LaunchedEffect(Unit) {
        // Preferences staged by a backup restore must land before the first-launch boundary.
        container.applyPendingRestorePreferences()
        onboarded = container.onboarded()
    }
    var restoreMessage by remember { mutableStateOf<String?>(null) }
    var restoreInProgress by remember { mutableStateOf(false) }
    val restoreFolderLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            restoreInProgress = true
            restoreMessage = null
            if (!container.setBackupFolder(uri)) {
                restoreMessage = "Couldn't access that folder."
                restoreInProgress = false
                return@launch
            }
            when (container.stageRestoreFromBackupFolder()) {
                RestoreOutcome.Restored -> {
                    // The database is staged for the next process start, because
                    // Room may already be open in this one - so the process must
                    // actually die, not just the activity.
                    restoreMessage = "Backup found. Closing Velvet - reopen it to finish restoring."
                    delay(1800)
                    (context as? android.app.Activity)?.finishAffinity()
                    android.os.Process.killProcess(android.os.Process.myPid())
                }
                RestoreOutcome.RefusedNewerSchema ->
                    restoreMessage = "That backup is from a newer Velvet version. Update the app first."
                RestoreOutcome.Unavailable ->
                    restoreMessage = "That folder isn't accessible right now."
                RestoreOutcome.NothingToRestore -> {
                    // First run: the folder is now the mirror target - start using it.
                    container.setOnboarded()
                    onboarded = true
                }
            }
            restoreInProgress = false
        }
    }
    if (onboarded != true) {
        if (onboarded == false) {
            OnboardingScreen(
                container = container,
                onChooseBackupFolder = { restoreFolderLauncher.launch(backupFolderPickerUri()) },
                onSkipBackup = {
                    scope.launch {
                        container.setOnboarded()
                        onboarded = true
                    }
                },
                backupInProgress = restoreInProgress,
                backupMessage = restoreMessage,
            )
        }
        return
    }

    // "What's new" once per version: silent on a fresh install, shown after an update.
    var whatsNew by remember { mutableStateOf<ReleaseNote?>(null) }
    LaunchedEffect(Unit) {
        val lastSeen = container.lastSeenVersion()
        if (lastSeen == null) {
            // No marker yet: a fresh install stays silent, but an existing user
            // upgrading from a build before this feature gets the notes.
            if (container.onboarded()) {
                whatsNew = ReleaseNotes.forVersion(BuildConfig.VERSION_NAME)
            }
            container.setLastSeenVersion(BuildConfig.VERSION_NAME)
        } else if (lastSeen != BuildConfig.VERSION_NAME) {
            whatsNew = ReleaseNotes.forVersion(BuildConfig.VERSION_NAME)
        }
    }

    val homeViewModel = remember { HomeViewModel(container) }
    val searchViewModel = remember { SearchViewModel(container) }
    val libraryViewModel = remember { LibraryViewModel(container) }

    // QA-06: shell navigation state is saveable — rotation and process death
    // restore the same tab/overlay/stack (playback itself persists in the service).
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    /** Artist page navigation stack (tapped ARTIST rows); last = visible page, empty = closed. */
    var artistStack by rememberSaveable(stateSaver = ArtistStackSaver) {
        mutableStateOf<List<SongItem>>(emptyList())
    }
    val artistSeed = artistStack.lastOrNull()
    /** Album/remote-playlist collection overlay seed (A2); null when closed. */
    var collectionSeed by rememberSaveable(stateSaver = SongItemSaver) {
        mutableStateOf<SongItem?>(null)
    }
    /** Category overlay seed (A2 Moods & genres); null when closed. */
    var categorySeed by rememberSaveable(stateSaver = CategoryItemSaver) {
        mutableStateOf<CategoryItem?>(null)
    }
    /** Local playlist detail overlay id (A2); null when closed. */
    var playlistId by rememberSaveable(stateSaver = PlaylistIdSaver) {
        mutableStateOf<Long?>(null)
    }
    /** Locally assembled mix opened as a page (Your mix / Discover); null when closed. */
    var mixCollection by remember { mutableStateOf<MixCollection?>(null) }
    /** Library sub-page (favorites/downloads/history/playlists); MAIN = the overview. */
    var libraryPage by rememberSaveable { mutableStateOf(LibraryPage.MAIN) }
    /** Song pending in the Add-to-playlist dialog (A2); null when closed. */
    var pendingAddSong by remember { mutableStateOf<SongItem?>(null) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    /** Profile page overlay (opened from the avatar on the top bar). */
    var showProfile by rememberSaveable { mutableStateOf(false) }
    /** Genre/artist picker overlay (Profile > Edit picks); full screen above the player. */
    var showPreferenceEditor by rememberSaveable { mutableStateOf(false) }
    /** Bumped after picks are saved so the profile reloads its "Your music picks" block. */
    var profileRefreshKey by remember { mutableIntStateOf(0) }
    val profileName by container.profileNameFlow.collectAsState(initial = "")
    val profilePhoto by container.profilePhotoFlow.collectAsState(initial = null)
    var floaterMessage by remember { mutableStateOf<String?>(null) }
    var floaterIsError by remember { mutableStateOf(false) }

    // In-app updater: the newest release (if any) waiting in the modal.
    val updateManager = remember { UpdateManager(context) }
    var availableUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }

    fun showFloater(message: String, isError: Boolean = false) {
        floaterIsError = isError
        floaterMessage = message
    }

    /**
     * Ask GitHub for the latest release. Automatic checks are throttled and
     * respect "Not now" for a version; a manual check from Settings always runs
     * and says so when there is nothing newer.
     */
    fun checkForUpdates(manual: Boolean) {
        if (manual && checkingUpdate) return
        scope.launch {
            if (!manual && !container.checkUpdatesAtLaunch()) return@launch
            if (!manual && !container.shouldCheckForUpdates()) return@launch
            if (manual) checkingUpdate = true
            val result = try {
                withContext(Dispatchers.IO) {
                    runCatching { UpdateChecker.check() }
                }
            } finally {
                if (manual) checkingUpdate = false
            }
            // Only "no newer release" means up to date. A failed check (offline,
            // GitHub rate limit) must say so instead of claiming the app is current.
            if (result.isFailure) {
                if (manual) showFloater("Could not check for updates. Check your internet and try again.", isError = true)
                return@launch
            }
            container.markUpdateChecked()
            val info = result.getOrNull()
            val dismissed = container.dismissedUpdateVersion()
            when {
                info == null -> if (manual) showFloater("You're on the latest version")
                manual || info.versionName != dismissed -> availableUpdate = info
            }
        }
    }
    LaunchedEffect(Unit) { checkForUpdates(manual = false) }

    // The queue's radio additions are ranked by local taste (automix only supplies candidates).
    LaunchedEffect(Unit) {
        connection.radioRanker = { items -> container.recommendations.rankRadio(items) }
    }

    // Connectivity recovery and playback errors surface as a bottom floater.
    // Going offline relies on the persistent offline bar under the header only
    // (QA-10: no duplicate offline floater covering the mini-player).
    var previousOnline by remember { mutableStateOf(connectivity.isOnline) }
    LaunchedEffect(connectivity.isOnline) {
        val now = connectivity.isOnline
        if (now != previousOnline) {
            previousOnline = now
            if (now) showFloater("You're back online")
        }
    }
    LaunchedEffect(connection.playbackError) {
        val error = connection.playbackError
        if (error != null) showFloater(error, isError = true)
    }
    // Video mode messages (for example: this song has no music video).
    LaunchedEffect(connection.videoMessage) {
        val message = connection.videoMessage
        if (message != null) {
            showFloater(message, isError = true)
            connection.clearVideoMessage()
        }
    }
    // Leaving Now Playing returns to audio only: the video surface is gone, so stop
    // decoding video and keep the song playing in the background like a music app.
    LaunchedEffect(showPlayer) {
        if (!showPlayer) connection.setVideoMode(false)
    }
    // Coming back online retries failed Home browse + submitted search loads (QA-31).
    LaunchedEffect(connectivity.isOnline) {
        if (connectivity.isOnline && homeViewModel.state.browseError != null) {
            homeViewModel.load()
        }
        if (connectivity.isOnline) {
            searchViewModel.retrySubmittedIfError()
        }
    }
    LaunchedEffect(floaterMessage) {
        if (floaterMessage != null) {
            delay(1500)
            floaterMessage = null
        }
    }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    fun closeSearch() {
        searchViewModel.clearQuery()
        searchOpen = false
        searchExpanded = false
        keyboardController?.hide()
        focusManager.clearFocus()
    }

    // Expanded results mean the user is done typing: drop the IME so the bottom
    // nav and Back are usable again (hide() inside the IME action is unreliable).
    LaunchedEffect(searchExpanded) {
        if (searchExpanded) {
            focusManager.clearFocus(force = true)
            delay(120)
            keyboardController?.hide()
        }
    }

    /** Pop one artist page: related-artist → previous artist; top artist → back to search/tab. */
    fun closeArtist() {
        focusManager.clearFocus()
        keyboardController?.hide()
        artistStack = artistStack.dropLast(1)
    }

    LaunchedEffect(connection.hasQueue) {
        if (!connection.hasQueue) showPlayer = false
    }

    // A3 queue persistence: if the service starts empty (process died), restore the last
    // queue paused at its saved position; while a queue exists, keep a snapshot on disk.
    LaunchedEffect(connection.controller) {
        val c = connection.controller ?: return@LaunchedEffect
        if (c.mediaItemCount == 0) {
            container.savedQueue()?.let { connection.restoreQueue(it) }
        }
        var hadQueue = connection.hasQueue
        while (true) {
            delay(10_000)
            if (connection.hasQueue) {
                hadQueue = true
                container.saveQueue(connection.queueItems, connection.currentIndex, connection.positionMs(), connection.queueLabel)
            } else if (hadQueue) {
                hadQueue = false
                container.clearSavedQueue()
            }
        }
    }
    BackHandler(
        enabled = showPreferenceEditor || showProfile || showSettings || showPlayer ||
            playlistId != null || mixCollection != null ||
            collectionSeed != null ||
            categorySeed != null || artistStack.isNotEmpty() || searchOpen ||
            libraryPage != LibraryPage.MAIN
    ) {
        when {
            showPreferenceEditor -> showPreferenceEditor = false
            showProfile -> showProfile = false
            showSettings -> showSettings = false
            showPlayer -> showPlayer = false
            playlistId != null -> playlistId = null
            mixCollection != null -> mixCollection = null
            collectionSeed != null -> collectionSeed = null
            categorySeed != null -> categorySeed = null
            libraryPage != LibraryPage.MAIN -> libraryPage = LibraryPage.MAIN
            artistStack.isNotEmpty() -> closeArtist()
            else -> closeSearch()
        }
    }

    fun showMessage(message: String) {
        showFloater(message)
    }

    // A5: only failed downloads surface as a floater now - success is shown
    // by the player's own check mark, so it stays quiet.
    LaunchedEffect(Unit) {
        container.downloader.events.collect { message ->
            if (message.startsWith("Download failed")) showFloater(message, isError = true)
        }
    }

    fun playItems(items: List<SongItem>, index: Int, label: String? = null) {
        val tapped = items.getOrNull(index)
        if (tapped?.isPlayable == true) {
            // The song the user chose is never followed by another singer's version of it
            // (search rows and home mixes sometimes list a cover right after the original).
            val queue = items.withoutOtherArtistCopiesOf(tapped)
            val start = queue.indexOfFirst { it.id == tapped.id }.coerceAtLeast(0)
            connection.playItems(queue, start, label = label)
        } else {
            showMessage("Album and playlist pages are coming in the next phase.")
        }
    }

    /** Open the artist page for a tapped ARTIST row (search tabs / related artists), pushing onto the back stack. */
    fun openArtist(item: SongItem) {
        if (item.classifiedKind == ItemKind.ARTIST && !item.browseId.isNullOrBlank()) {
            keyboardController?.hide()
            if (artistStack.lastOrNull()?.browseId != item.browseId) {
                artistStack = artistStack + item
            }
        } else {
            showMessage("Album and playlist pages are coming in the next phase.")
        }
    }

    /** Route a tapped catalogue row: artist → artist page; album/playlist → collection page. */
    fun handleCatalogueTap(item: SongItem) {
        when (item.classifiedKind) {
            ItemKind.ARTIST -> openArtist(item)
            ItemKind.ALBUM, ItemKind.SINGLE, ItemKind.EP, ItemKind.PLAYLIST -> {
                if (!item.browseId.isNullOrBlank()) collectionSeed = item
                else showMessage("Album and playlist pages are coming in the next phase.")
            }
            else -> showMessage("Album and playlist pages are coming in the next phase.")
        }
    }

    /**
     * Play from a detail page (artist/album/category/playlist) and open the full player over it.
     * [station] (genre/mood pages) keeps autoplay inside that station when the list ends.
     */
    fun playAndOpen(
        items: List<SongItem>,
        index: Int,
        label: String? = null,
        station: (suspend () -> List<SongItem>)? = null,
    ) {
        val tapped = items.getOrNull(index)
        if (tapped?.isPlayable == true) {
            connection.playItems(items, index, label = label, station = station)
            showPlayer = true
        }
    }

    val nonPlayableMessage = "Album and playlist pages are coming in the next phase."

    /**
     * Plays a song tapped in search: remembers it, closes (and clears) search and opens the
     * full player. Picking music is a navigation step - the stale search shouldn't sit in the
     * back stack (artist taps keep it, since you may want to keep browsing after going back).
     */
    fun playFromSearch(items: List<SongItem>, index: Int) {
        val tapped = items.getOrNull(index)
        if (tapped?.isPlayable != true) {
            showMessage(nonPlayableMessage)
            return
        }
        playItems(items, index, "Search results")
        searchViewModel.recordPlayed(tapped)
        keyboardController?.hide()
        focusManager.clearFocus()
        closeSearch()
        showPlayer = true
    }

    /** Switch tab and dismiss every detail overlay stacked above it. */
    fun selectTab(target: Tab) {
        tab = target
        showSettings = false
        showProfile = false
        searchOpen = false
        searchExpanded = false
        artistStack = emptyList()
        categorySeed = null
        collectionSeed = null
        playlistId = null
        mixCollection = null
        libraryPage = LibraryPage.MAIN
    }


    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                // Detail pages (artist, album, category, playlist) and Settings bring
                // their own top bars; the app header only shows on the tabs.
                if (!showSettings && !showProfile && artistSeed == null && collectionSeed == null &&
                    categorySeed == null && playlistId == null && mixCollection == null &&
                    libraryPage == LibraryPage.MAIN
                ) {
                    Column {
                        AppHeader(
                            profileName = profileName,
                            profilePhotoPath = profilePhoto,
                            viewModel = searchViewModel,
                            searchOpen = searchOpen,
                            onOpenProfile = { showProfile = true; showSettings = false },
                            onOpenSearch = { searchOpen = true },
                            onOpenSettings = { showSettings = true; showProfile = false },
                            onStartIdentify = { startIdentify() },
                            onCloseSearch = { closeSearch() },
                            onSubmitExpand = { searchExpanded = true },
                        )
                        // Slim offline bar directly under the header (animated in/out).
                        AnimatedVisibility(
                            visible = !connectivity.isOnline,
                            enter = fadeIn(tween(200)) + expandVertically(tween(250), expandFrom = Alignment.Top),
                            exit = fadeOut(tween(180)) + shrinkVertically(tween(220), shrinkTowards = Alignment.Top),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(22.dp)
                                    .background(MaterialTheme.colorScheme.errorContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "You're offline",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }
            },
            bottomBar = {
                Column {
                    // QA-08: the mini-player is hoisted to the root Box (below)
                    // so it stays visible on detail overlays too; the tab bar
                    // remains here so Scaffold padding stays correct on tabs.
                    // Always visible (even with expanded search): tapping a tab
                    // exits search via selectTab.
                    NavigationBar {
                        NavigationBarItem(
                            selected = tab == Tab.HOME && !showSettings,
                            onClick = { selectTab(Tab.HOME) },
                            icon = { Icon(Icons.Rounded.Home, contentDescription = "Velvet") },
                            label = { Text("Velvet") },
                        )
                        NavigationBarItem(
                            selected = tab == Tab.LIBRARY && !showSettings,
                            onClick = { selectTab(Tab.LIBRARY) },
                            icon = { Icon(imageVector = LibraryIcon, contentDescription = "Library") },
                            label = { Text("Library") },
                        )
                    }
                }
            },
        ) { padding ->
            // consumeWindowInsets: the Scaffold padding already accounts for the
            // system bars, so a detail overlay's own screenInsets() adds nothing
            // here instead of doubling the status-bar gap. Screens shown outside
            // the Scaffold (player, sheets) still get their insets normally.
            Box(
                modifier = Modifier
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .fillMaxSize()
            ) {
                // Base layer: tabs (always composed underneath overlays, preserving scroll/state).
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        (fadeIn(tween(250)) + slideInHorizontally(tween(250)) { it / 12 })
                            .togetherWith(fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { -it / 12 })
                    },
                    label = "tabTransition",
                ) { selectedTab ->
                    when (selectedTab) {
                        Tab.HOME -> HomeScreen(
                            viewModel = homeViewModel,
                            onPlayItems = { items, index, label -> playItems(items, index, label) },
                            onNonPlayable = { showMessage(nonPlayableMessage) },
                            onPlayAndOpen = { items, index, label -> playAndOpen(items, index, label) },
                            onOpenMix = { mixCollection = it },
                            onOpenCategory = { categorySeed = it },
                            onOpenArtist = { openArtist(it) },
                            onOpenPlaylist = { playlistId = it },
                            onOpenLibrary = {
                                tab = Tab.LIBRARY; showSettings = false
                                searchOpen = false; searchExpanded = false
                            },
                        )
                        Tab.LIBRARY -> LibraryScreen(
                            viewModel = libraryViewModel,
                            onPlayItems = { items, index -> playItems(items, index, "Library") },
                            onGoSearch = { searchOpen = true; searchExpanded = false },
                            onOpenPage = { libraryPage = it },
                            onOpenPlaylist = { playlistId = it },
                            onOpenAlbum = { collectionSeed = it },
                            onOpenArtist = { openArtist(it) },
                            onShowMessage = { showMessage(it) },
                        )
                    }
                }

                // Profile overlay: local profile, listening stats, picks and library shortcuts.
                AnimatedVisibility(
                    visible = showProfile && !showSettings,
                    modifier = Modifier.blockTouchesBehind(),
                    enter = fadeIn(tween(220)) + slideInHorizontally(tween(300)) { it / 3 },
                    exit = fadeOut(tween(180)) + slideOutHorizontally(tween(260)) { it / 3 },
                ) {
                    ProfileScreen(
                        container = container,
                        libraryViewModel = libraryViewModel,
                        onBack = { showProfile = false },
                        onOpenSettings = { showProfile = false; showSettings = true },
                        onOpenPage = { page -> showProfile = false; libraryPage = page },
                        onEditPicks = { showPreferenceEditor = true },
                        onPlayLiked = {
                            val liked = libraryViewModel.state.likedItems
                            if (liked.isNotEmpty()) {
                                playItems(liked, 0, "Liked Songs")
                                showProfile = false
                            }
                        },
                        onOpenArtist = { artist -> showProfile = false; openArtist(artist) },
                        onOpenPlaylist = { id -> showProfile = false; playlistId = id },
                        onShowMessage = { showMessage(it) },
                        refreshKey = profileRefreshKey,
                    )
                }

                // Settings overlay: slides in from the right over the tabs.
                AnimatedVisibility(
                    visible = showSettings,
                    enter = fadeIn(tween(220)) + slideInHorizontally(tween(300)) { it / 3 },
                    exit = fadeOut(tween(180)) + slideOutHorizontally(tween(260)) { it / 3 },
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize()
                            .blockTouchesBehind()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        SettingsScreen(
                            container = container,
                            onBack = { showSettings = false },
                            onCheckForUpdates = { checkForUpdates(manual = true) },
                            checkingUpdate = checkingUpdate,
                        )
                    }
                }

                // Inline search overlay: current tab stays underneath; panel drops from the header.
                // Compact height wraps the content; expanded fills the content area.
                AnimatedVisibility(
                    visible = searchOpen && !showSettings,
                    enter = fadeIn(tween(200)) + expandVertically(tween(300), expandFrom = Alignment.Top),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(250), shrinkTowards = Alignment.Top),
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        if (!searchExpanded) {
                            Box(
                                modifier = Modifier.fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.35f))
                                    .clickable { closeSearch() }
                            )
                        }
                        val searchState = searchViewModel.state
                        val compactRows = when {
                            searchState.query.isNotBlank() -> searchState.liveResults.size.coerceAtMost(6).coerceAtLeast(1)
                            searchState.previousSongs.isNotEmpty() -> searchState.previousSongs.size.coerceAtMost(5)
                            else -> 1
                        }
                        // Extra height only when the "Show more" button is actually
                        // rendered (live results, non-blank query) - otherwise the
                        // panel kept a 48dp empty coloured strip at the bottom.
                        val showMoreVisible = searchState.query.isNotBlank() &&
                            searchState.liveResults.isNotEmpty()
                        val recentHeaderVisible = searchState.query.isBlank() &&
                            searchState.previousSongs.isNotEmpty()
                        val compactHeight = (
                            16.dp +
                                SearchPanelRowHeight * compactRows +
                                (if (recentHeaderVisible) SearchRecentHeaderHeight else 0.dp) +
                                (if (showMoreVisible) 48.dp else 0.dp)
                            ).coerceAtMost(maxHeight * 0.8f)
                        val animatedHeight by animateDpAsState(
                            targetValue = if (searchExpanded) maxHeight else compactHeight,
                            animationSpec = tween(durationMillis = 300),
                            label = "searchPanelSize",
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(animatedHeight)
                                .blockTouchesBehind()
                                .background(
                                    MaterialTheme.colorScheme.surfaceContainerHigh,
                                    RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
                                )
                        ) {
                            SearchOverlay(
                                viewModel = searchViewModel,
                                expanded = searchExpanded,
                                onPlayItems = ::playFromSearch,
                                onPlayNext = { song ->
                                    connection.playNext(song)
                                    showMessage("Will play next: ${song.title}")
                                },
                                onAddToQueue = { song ->
                                    connection.addToQueue(song)
                                    showMessage("Added to queue: ${song.title}")
                                },
                                onNonPlayable = { item -> handleCatalogueTap(item) },
                                onAddToPlaylist = { pendingAddSong = it },
                                onShowMore = { searchExpanded = true },
                                onCloseSearch = { closeSearch() },
                                onCollapse = { searchExpanded = false },
                            )
                        }
                    }
                }
                // Artist page: rendered INSIDE the Scaffold content so the bottom nav
                // (Home · Library) stays visible and tappable, like Deezer.
                // The app header is hidden while it is open (see topBar).
                AnimatedVisibility(
                    visible = artistSeed != null,
                    enter = fadeIn(tween(220)) + slideInHorizontally(tween(300)) { it / 3 },
                    exit = fadeOut(tween(180)) + slideOutHorizontally(tween(260)) { it / 3 },
                ) {
                    artistSeed?.let { seed ->
                        ArtistScreen(
                            container = container,
                            seed = seed,
                            onBack = { closeArtist() },
                            onPlayItems = { items, index ->
                                val tapped = items.getOrNull(index)
                                if (tapped?.isPlayable == true) {
                                    playAndOpen(items, index, seed.title)
                                } else {
                                    showFloater("This song can't be played.", isError = true)
                                }
                            },
                            onPlayNext = { song ->
                                connection.playNext(song)
                                showMessage("Will play next: ${song.title}")
                            },
                            onAddToQueue = { song ->
                                connection.addToQueue(song)
                                showMessage("Added to queue: ${song.title}")
                            },
                            onOpenArtist = { openArtist(it) },
                            onOpenAlbum = { collectionSeed = it },
                            onOpenPlaylist = { collectionSeed = it },
                            onAddToPlaylist = { pendingAddSong = it },
                            onShowMessage = { showMessage(it) },
                        )
                    }
                }

                // Library sub-pages (favorites, downloads, history, playlists): their
                // own page with a back arrow, bottom nav still visible.
                AnimatedVisibility(
                    visible = libraryPage != LibraryPage.MAIN,
                    enter = fadeIn(tween(220)) + slideInHorizontally(tween(300)) { it / 3 },
                    exit = fadeOut(tween(180)) + slideOutHorizontally(tween(260)) { it / 3 },
                ) {
                    LibraryDetailPage(
                        page = libraryPage,
                        viewModel = libraryViewModel,
                        onBack = { libraryPage = LibraryPage.MAIN },
                        onGoSearch = { searchOpen = true; searchExpanded = false },
                        onPlayItems = { items, index -> playItems(items, index, "Library") },
                        onPlayAndOpen = { items, index -> playAndOpen(items, index, "Downloaded music") },
                        onPlayNext = { song ->
                            connection.playNext(song)
                            showMessage("Will play next: ${song.title}")
                        },
                        onAddToQueue = { song ->
                            connection.addToQueue(song)
                            showMessage("Added to queue: ${song.title}")
                        },
                        onOpenPlaylist = { playlistId = it },
                        onAddToPlaylist = { pendingAddSong = it },
                        onShowMessage = { showMessage(it) },
                    )
                }

                // Every detail page lives inside the Scaffold content so the bottom
                // nav stays visible (like the artist page); only the full player
                // replaces it. Z-order here: artist < category < album < playlist.

                // Category overlay (A2): above artist, below album. Artist taps close it first
                // (artist page sits underneath in z-order), collection taps open the album above.
                AnimatedVisibility(
                    visible = categorySeed != null,
                    modifier = Modifier.blockTouchesBehind(),
                    enter = fadeIn(tween(220)) + slideInHorizontally(tween(300)) { it / 3 },
                    exit = fadeOut(tween(180)) + slideOutHorizontally(tween(260)) { it / 3 },
                ) {
                    categorySeed?.let { seed ->
                        CategoryScreen(
                            container = container,
                            seed = seed,
                            onBack = { categorySeed = null },
                            onPlayItems = { items, index ->
                                val category = seed
                                playAndOpen(items, index, seed.title, station = {
                                    // Keep autoplay inside this genre/mood: more of its songs.
                                    container.youTube
                                        .browsePage(category.browseId, category.params)
                                        .sections
                                        .flatMap { it.items }
                                        .filter { it.classifiedKind == ItemKind.SONG && it.isPlayable }
                                })
                            },
                            onPlayNext = { song ->
                                connection.playNext(song)
                                showMessage("Will play next: ${song.title}")
                            },
                            onAddToQueue = { song ->
                                connection.addToQueue(song)
                                showMessage("Added to queue: ${song.title}")
                            },
                            onOpenCollection = { collectionSeed = it },
                            onOpenArtist = { categorySeed = null; openArtist(it) },
                        )
                    }
                }

                // Album/remote-playlist collection overlay (A2): above category/artist.
                AnimatedVisibility(
                    visible = collectionSeed != null,
                    modifier = Modifier.blockTouchesBehind(),
                    enter = fadeIn(tween(220)) + slideInHorizontally(tween(300)) { it / 3 },
                    exit = fadeOut(tween(180)) + slideOutHorizontally(tween(260)) { it / 3 },
                ) {
                    collectionSeed?.let { seed ->
                        AlbumScreen(
                            container = container,
                            seed = seed,
                            onBack = { collectionSeed = null },
                            onPlayItems = { items, index -> playAndOpen(items, index, seed.title) },
                            onPlayShuffled = { items ->
                                connection.playItems(items, 0, startShuffled = true, label = seed.title)
                                showPlayer = true
                            },
                            onPlayNext = { song ->
                                connection.playNext(song)
                                showMessage("Will play next: ${song.title}")
                            },
                            onAddToQueue = { song ->
                                connection.addToQueue(song)
                                showMessage("Added to queue: ${song.title}")
                            },
                            onAddToPlaylist = { pendingAddSong = it },
                            onOpenArtist = { collectionSeed = null; openArtist(it) },
                            onOpenAlbum = { collectionSeed = it },
                            onShowMessage = { showMessage(it) },
                        )
                    }
                }

                // Local playlist detail overlay (A2): above album/category, below player.
                AnimatedVisibility(
                    visible = playlistId != null,
                    modifier = Modifier.blockTouchesBehind(),
                    enter = fadeIn(tween(220)) + slideInHorizontally(tween(300)) { it / 3 },
                    exit = fadeOut(tween(180)) + slideOutHorizontally(tween(260)) { it / 3 },
                ) {
                    playlistId?.let { id ->
                        PlaylistDetailScreen(
                            container = container,
                            playlistId = id,
                            onBack = { playlistId = null },
                            onPlayItems = { items, index ->
                                playAndOpen(
                                    items,
                                    index,
                                    libraryViewModel.state.playlists.firstOrNull { it.id == id }?.name,
                                )
                            },
                            onPlayShuffled = { items ->
                                connection.playItems(
                                    items,
                                    0,
                                    startShuffled = true,
                                    label = libraryViewModel.state.playlists.firstOrNull { it.id == id }?.name,
                                )
                                showPlayer = true
                            },
                            onDeleted = { playlistId = null },
                            onFindSongs = {
                                playlistId = null
                                searchOpen = true
                                searchExpanded = false
                            },
                            onShowMessage = { showMessage(it) },
                        )
                    }
                }

                // Locally assembled mix page (Your mix / Discover): above playlists, below the player.
                AnimatedVisibility(
                    visible = mixCollection != null,
                    modifier = Modifier.blockTouchesBehind(),
                    enter = fadeIn(tween(220)) + slideInHorizontally(tween(300)) { it / 3 },
                    exit = fadeOut(tween(180)) + slideOutHorizontally(tween(260)) { it / 3 },
                ) {
                    mixCollection?.let { mix ->
                        MixDetailScreen(
                            collection = mix,
                            onBack = { mixCollection = null },
                            onPlayItems = { items, index -> playAndOpen(items, index, mix.title) },
                            onPlayShuffled = { items ->
                                connection.playItems(items, 0, startShuffled = true, label = mix.title)
                                showPlayer = true
                            },
                            onPlayNext = { song ->
                                connection.playNext(song)
                                showMessage("Will play next: ${song.title}")
                            },
                            onAddToQueue = { song ->
                                connection.addToQueue(song)
                                showMessage("Added to queue: ${song.title}")
                            },
                            onAddToPlaylist = { pendingAddSong = it },
                            likedIds = libraryViewModel.state.likedIds,
                            onToggleLike = { song ->
                                val wasLiked = song.id in libraryViewModel.state.likedIds
                                libraryViewModel.toggleLike(song)
                                showMessage(
                                    if (wasLiked) "Removed ${song.title} from Liked"
                                    else "Liked ${song.title}"
                                )
                            },
                        )
                    }
                }
            }
        }

        // Add-to-playlist dialog (A2): over every overlay, under the floater.
        pendingAddSong?.let { song ->
            AddToPlaylistDialog(
                container = container,
                song = song,
                onDismiss = { pendingAddSong = null },
                onAdded = { showMessage(it) },
            )
        }

        // In-app update prompt (GitHub Releases). "Not now" remembers the version
        // so the same release does not nag on every launch.
        availableUpdate?.let { info ->
            UpdateDialog(
                info = info,
                updateManager = updateManager,
                onDismiss = {
                    availableUpdate = null
                    scope.launch { container.setDismissedUpdateVersion(info.versionName) }
                },
            )
        }

        // Once per version, after the update actually landed.
        whatsNew?.let { note ->
            WhatsNewDialog(
                note = note,
                onDismiss = {
                    whatsNew = null
                    scope.launch { container.setLastSeenVersion(BuildConfig.VERSION_NAME) }
                },
            )
        }

        // QA-08: persistent mini-player hoisted above the Scaffold so playback
        // control never disappears while browsing. The bottom nav is visible on
        // every page (only the full player replaces it), so the mini-player
        // always sits right above it (80dp). Hidden under the full player and
        // expanded search (which hides the nav).
        AnimatedVisibility(
            visible = connection.hasQueue && !showPlayer && !searchExpanded,
            modifier = Modifier.align(Alignment.BottomCenter)
                .padding(bottom = 80.dp)
                .navigationBarsPadding(),
            enter = fadeIn(tween(250)) + slideInVertically(tween(300)) { it },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(250)) { it },
        ) {
            PlayerBar(
                connection = connection,
                onBarClick = { showPlayer = true },
                isLiked = connection.currentSongId
                    ?.let { it in libraryViewModel.state.likedIds } ?: false,
                onToggleLike = {
                    val item = connection.queueItems.getOrNull(connection.currentIndex)
                    if (item != null) {
                        libraryViewModel.toggleLike(item) { nowLiked ->
                            showMessage(
                                if (nowLiked) "Liked ${item.title}"
                                else "Removed ${item.title} from Liked"
                            )
                        }
                    }
                },
            )
        }

        // Full player overlay: slides up over everything (including the artist page), slides
        // back down on close/back to whatever was underneath.
        AnimatedVisibility(
            visible = showPlayer && connection.hasQueue,
            enter = fadeIn(tween(260)) + slideInVertically(tween(360)) { it / 2 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(300)) { it / 2 },
        ) {
            NowPlayingScreen(
                connection = connection,
                lyricsRepository = container.lyrics,
                youTube = container.youTube,
                onClose = { showPlayer = false },
                isLiked = connection.currentSongId?.let { it in libraryViewModel.state.likedIds } ?: false,
                onToggleLike = {
                    val item = connection.queueItems.getOrNull(connection.currentIndex)
                    if (item != null) {
                        libraryViewModel.toggleLike(item) { nowLiked ->
                            showMessage(
                                if (nowLiked) "Liked ${item.title}"
                                else "Removed ${item.title} from Liked"
                            )
                        }
                    }
                },
                onAddToPlaylist = {
                    connection.queueItems.getOrNull(connection.currentIndex)
                        ?.let { pendingAddSong = it }
                },
                isDownloaded = connection.currentSongId
                    ?.let { it in libraryViewModel.state.downloadedIds } ?: false,
                isDownloading = connection.currentSongId
                    ?.let { it in downloadingIds } ?: false,
                onToggleDownload = {
                    val item = connection.queueItems.getOrNull(connection.currentIndex)
                    if (item != null) {
                        if (item.id in libraryViewModel.state.downloadedIds) {
                            container.downloader.remove(item.id)
                        } else {
                            container.downloader.download(item)
                        }
                    }
                },
                onOpenArtist = {
                    showPlayer = false
                    openArtist(it)
                },
            )
        }

        // Music picks editor (Profile > Edit picks): full screen over every overlay,
        // including the player and the tab bar, so the flow matches onboarding.
        AnimatedVisibility(
            visible = showPreferenceEditor,
            enter = fadeIn(tween(200)) + slideInVertically(tween(320)) { it / 4 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(260)) { it / 4 },
        ) {
            Surface(
                modifier = Modifier.fillMaxSize().blockTouchesBehind(),
                color = MaterialTheme.colorScheme.background,
            ) {
                PreferencePickerScreen(
                    container = container,
                    onCancel = { showPreferenceEditor = false },
                    onSaved = { prefs ->
                        scope.launch {
                            runCatching { container.setMusicPreferences(prefs) }
                            showPreferenceEditor = false
                            profileRefreshKey++
                            homeViewModel.refreshPreferences()
                            showMessage("Your picks are saved")
                        }
                    },
                )
            }
        }

        // Top floater: transient messages (connectivity changes, playback errors,
        // confirmations) slide in from the top, over the header - and over the
        // Now Playing screen when it is open (user request 2026-12-17).
        AnimatedVisibility(
            visible = floaterMessage != null,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding(),
            enter = fadeIn(tween(220)) + slideInVertically(tween(300)) { -it },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(250)) { -it },
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = if (floaterIsError) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.primaryContainer,
                contentColor = if (floaterIsError) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onPrimaryContainer,
                shadowElevation = 6.dp,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
            ) {
                Text(
                    text = floaterMessage.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                )
            }
        }

        // Identify music (Shazam-style): mic in the search field, results become the query.
        if (showIdentify) {
            ListeningOverlay(
                onClose = { showIdentify = false },
                onIdentified = { query ->
                    showIdentify = false
                    searchOpen = true
                    searchExpanded = true
                    searchViewModel.onQueryChange(query)
                    searchViewModel.submit(query)
                },
            )
        }

        // Brand loading screen (VelvetSplash, a copy of velvet-splash-simple.html):
        // it runs for its full 3 seconds (SPLASH_MS) and also waits for the media
        // controller, then fades out (VelvetSplash owns the fade).
        // Max 6s so a broken service can't block the UI.
        var splashMinElapsed by remember { mutableStateOf(false) }
        var splashTimedOut by remember { mutableStateOf(false) }
        // Count from the first drawn frame (cold starts compose ~1s before drawing).
        LaunchedEffect(Unit) { withFrameNanos { }; delay(SPLASH_MS); splashMinElapsed = true }
        LaunchedEffect(Unit) { withFrameNanos { }; delay(6_000); splashTimedOut = true }
        val splashVisible = !splashTimedOut && (!splashMinElapsed || connection.controller == null)
        VelvetSplash(visible = splashVisible, modifier = Modifier.fillMaxSize())
    }
}

/**
 * Persistent app header: profile avatar on the left (opens the profile), a
 * Spotify-style search bar in the middle (tap to search, mic to identify a song),
 * and Settings on the right. Opening search swaps the row for the focused input
 * with Cancel; the compact results panel drops underneath as before.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppHeader(
    profileName: String,
    profilePhotoPath: String?,
    viewModel: SearchViewModel,
    searchOpen: Boolean,
    onOpenProfile: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartIdentify: () -> Unit,
    onCloseSearch: () -> Unit,
    onSubmitExpand: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(searchOpen) {
        if (searchOpen) focusRequester.requestFocus()
    }
    AnimatedContent(
        targetState = searchOpen,
        // statusBarsPadding only: this header is at the TOP of the screen.
        modifier = Modifier.statusBarsPadding(),
        transitionSpec = {
            (fadeIn(tween(220)) + expandHorizontally(tween(320, easing = FastOutSlowInEasing)) { it })
                .togetherWith(fadeOut(tween(150)) + shrinkHorizontally(tween(250)) { it })
        },
        label = "headerSearchExpansion",
    ) { open ->
        if (!open) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Profile avatar (left, like Spotify): uploaded photo, else the brand
                // gradient with the name's initial.
                val initial = profileName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "V"
                val avatarPhoto = profilePhotoPath.existingLocalImage()
                Box(
                    modifier = Modifier.size(38.dp).clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.secondary,
                                    MaterialTheme.colorScheme.tertiary,
                                )
                            )
                        )
                        .clickable(onClick = onOpenProfile)
                        .semantics { contentDescription = "Profile" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatarPhoto != null) {
                        LocalImage(
                            path = avatarPhoto,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                    } else {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFF1F0710),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                // Centered search bar pill; the mic stays a separate tap target.
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f).height(44.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onOpenSearch)
                        .semantics { contentDescription = "Search songs, artists and albums" },
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(start = 14.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "What do you want to listen to?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onStartIdentify, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = MicIcon,
                                contentDescription = "Identify song",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(2.dp))
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                }
            }
        } else {
            Row(
                // 2dp vertical padding: the search field and the panel below it are
                // both dark grey - a bigger gap read as two separate blocks (user report).
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    value = viewModel.state.query,
                    onValueChange = viewModel::onQueryChange,
                    placeholder = { Text("Search") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (viewModel.state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.clearQuery() }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear text")
                            }
                        } else {
                            // Identify music (Shazam-style): only while the field is empty,
                            // it is replaced by the clear ✕ as soon as the user types.
                            IconButton(onClick = onStartIdentify) {
                                Icon(MicIcon, contentDescription = "Identify song")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    colors = TextFieldDefaults.colors(
                        // Same container as the search panel below (surfaceContainerHigh):
                        // the default lighter field colour read as a separate block.
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        viewModel.submit()
                        onSubmitExpand()
                        // Drop focus so the IME does not swallow the first Back press.
                        keyboardController?.hide()
                        focusManager.clearFocus(force = true)
                    }),
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                )
                TextButton(onClick = onCloseSearch) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}
