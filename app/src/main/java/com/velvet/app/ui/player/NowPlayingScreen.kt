package com.velvet.app.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import android.view.TextureView
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.session.MediaController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.velvet.app.playback.PlayerConnection
import com.velvet.app.playback.VideoModeState
import com.velvet.app.ui.components.ArtworkImage
import com.velvet.app.ui.components.ConfirmDialog
import com.velvet.app.ui.components.DownloadIcon
import com.velvet.app.ui.components.DragHandleIcon
import com.velvet.app.ui.components.EmptyState
import com.velvet.app.ui.components.HeadphonesIcon
import com.velvet.app.ui.components.LikeButton
import com.velvet.app.ui.components.LyricsIcon
import com.velvet.app.ui.components.MusicNoteIcon
import com.velvet.app.ui.components.PauseIcon
import com.velvet.app.ui.components.PressableIconButton
import com.velvet.app.ui.components.QueueIcon
import com.velvet.app.ui.components.RepeatIcon
import com.velvet.app.ui.components.ShuffleIcon
import com.velvet.app.ui.components.SkipNextIcon
import com.velvet.app.ui.components.SkipPreviousIcon
import com.velvet.app.ui.components.VideoIcon
import com.velvet.app.ui.components.blockTouchesBehind
import com.velvet.app.ui.components.rememberDominantColor
import com.velvet.app.ui.components.screenInsets
import com.velvet.core.ItemKind
import com.velvet.core.SongItem
import com.velvet.core.YouTube
import com.velvet.core.highResArtworkUrl
import com.velvet.core.lyrics.LyricsRepository
import com.velvet.core.withoutOtherArtistCopiesOf
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Immersive now-playing screen, Deezer-shaped: artwork-seeded gradient
 * background, a large rounded artwork card, secondary actions, seek bar,
 * centred title/artist and the transport row.
 *
 * The Lyrics pill under the transport flips the artwork area into the lyric
 * panel (see [LyricsPanel]): synced lines scroll themselves, the sung line
 * lights up - word by word where the provider timed words - and tapping a
 * line seeks.
 */
@Composable
fun NowPlayingScreen(
    connection: PlayerConnection,
    lyricsRepository: LyricsRepository? = null,
    youTube: YouTube? = null,
    onClose: () -> Unit,
    isLiked: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onOpenArtist: ((SongItem) -> Unit)? = null,
    isDownloaded: Boolean = false,
    isDownloading: Boolean = false,
    onToggleDownload: (() -> Unit)? = null,
) {
    val artworkUrl = connection.currentArtworkUrl
    val dominant = rememberDominantColor(artworkUrl)
    val targetBackground = dominant ?: MaterialTheme.colorScheme.surface
    val animatedBackground by animateColorAsState(
        targetValue = targetBackground,
        animationSpec = tween(durationMillis = 800),
        label = "playerBackground",
    )

    // Duration only: the seek bar drives position at frame rate itself. Assigning an
    // unchanged value to state does not recompose, so this costs one binder read per second.
    var durationMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(connection.controller, connection.currentIndex) {
        while (true) {
            durationMs = connection.durationMs()
            delay(1000)
        }
    }

    var showQueue by remember { mutableStateOf(false) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var lyricsRetry by remember { mutableIntStateOf(0) }

    val currentSong = connection.queueItems.getOrNull(connection.currentIndex)
    val lyricsState = rememberLyricsState(
        repository = lyricsRepository,
        song = currentSong,
        durationMs = durationMs,
        retryKey = lyricsRetry,
        enabled = showLyrics,
    )
    val lyricsPosition = rememberSmoothPosition(connection, active = showLyrics)
    val artistRef = remember(connection.queueItems, connection.currentIndex) {
        connection.queueItems.getOrNull(connection.currentIndex)?.artistRefs
            ?.firstOrNull { !it.browseId.isNullOrBlank() }
            ?: connection.queueItems.getOrNull(connection.currentIndex)?.artistRefs?.firstOrNull()
    }

    // Songs in the same genre as the current track, shown when scrolling down.
    val suggestions = rememberSongSuggestions(
        youTube = youTube,
        seed = currentSong,
        exclude = connection.queueItems,
    )
    val playSuggestion: (List<SongItem>, Int) -> Unit = { items, index ->
        val tapped = items.getOrNull(index)
        if (tapped?.isPlayable == true) {
            // The chosen suggestion leads a fresh queue of its same-genre picks.
            val queue = items.withoutOtherArtistCopiesOf(tapped)
            val start = queue.indexOfFirst { it.id == tapped.id }.coerceAtLeast(0)
            connection.playItems(queue, start, label = "More like ${connection.currentTitle}")
        }
    }

    // Video mode: the service plays the music video of the current song (merged with its
    // audio); the current queue item carries the video track only after it is live.
    val currentSongId = currentSong?.id?.takeIf { it.isNotBlank() }
    val videoActive = currentSongId != null && connection.videoActiveSongId == currentSongId
    val videoChecking = currentSongId != null && connection.videoPendingSongId == currentSongId
    val onSelectVideo: () -> Unit = { connection.setVideoMode(true) }
    val onSelectAudio: () -> Unit = { connection.setVideoMode(false) }

    // Gradient from the artwork's dominant colour, washed toward Velvet purple:
    // dominant -> purple-tinted mid -> deep purple-black.
    val gradientMid = lerp(animatedBackground, Color(0xFF28132F), 0.55f)
    val gradientDeep = Color(0xFF13091A)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .blockTouchesBehind()
            .background(
                Brush.verticalGradient(
                    listOf(animatedBackground, gradientMid, gradientDeep)
                )
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
                .screenInsets()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            PlayerTopBar(
                // Context first (album/playlist/mix this queue came from). The song
                // title already sits under the artwork, so never repeat it here.
                title = connection.queueLabel ?: connection.currentArtist,
                onClose = onClose,
                onOpenQueue = { showQueue = true },
                videoActive = videoActive,
                videoChecking = videoChecking,
                onSelectAudio = onSelectAudio,
                onSelectVideo = onSelectVideo,
            )

            Spacer(Modifier.height(12.dp))

            // QA-02: landscape keeps the panel and controls side by side so every
            // transport control stays visible without scrolling. Portrait scrolls:
            // artwork/lyrics first, then the controls, then the artist card.
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val landscape = maxWidth > maxHeight
                val boxMaxWidth = maxWidth
                val boxMaxHeight = maxHeight
                val onToggleLyrics: () -> Unit = { showLyrics = !showLyrics }
                if (landscape) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.weight(1.1f).fillMaxHeight(),
                            contentAlignment = Alignment.Center,
                        ) {
                            PlayerPanel(
                                artworkUrl = artworkUrl,
                                showLyrics = showLyrics,
                                videoActive = videoActive,
                                controller = connection.controller,
                                lyricsState = lyricsState,
                                lyricsPosition = lyricsPosition,
                                onSwipeDown = onClose,
                                onSeek = { connection.seekTo(it) },
                                onRetryLyrics = { lyricsRetry++ },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            PlayerControlsColumn(
                                connection = connection,
                                isLiked = isLiked,
                                onToggleLike = onToggleLike,
                                onAddToPlaylist = onAddToPlaylist,
                                onOpenArtist = onOpenArtist,
                                isDownloaded = isDownloaded,
                                isDownloading = isDownloading,
                                onToggleDownload = onToggleDownload,
                                showLyrics = showLyrics,
                                onToggleLyrics = onToggleLyrics,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            ArtistInfoSection(
                                youTube = youTube,
                                artistName = artistRef?.name?.takeIf { it.isNotBlank() } ?: connection.currentArtist,
                                artistBrowseId = artistRef?.browseId,
                                fallbackImageUrl = connection.currentArtworkUrl,
                                onOpenArtist = onOpenArtist,
                            )
                            SongSuggestionsSection(
                                ui = suggestions,
                                seed = currentSong,
                                onPlay = playSuggestion,
                                modifier = Modifier.padding(bottom = 24.dp),
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    ) {
                        val side = minOf(boxMaxWidth, boxMaxHeight * 0.62f)
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            val videoPanelModifier = if (videoActive && !showLyrics) {
                                // Music video: wide rounded player area instead of the square art.
                                Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                            } else {
                                Modifier.size(side)
                            }
                            PlayerPanel(
                                artworkUrl = artworkUrl,
                                showLyrics = showLyrics,
                                videoActive = videoActive,
                                controller = connection.controller,
                                lyricsState = lyricsState,
                                lyricsPosition = lyricsPosition,
                                onSwipeDown = onClose,
                                onSeek = { connection.seekTo(it) },
                                onRetryLyrics = { lyricsRetry++ },
                                modifier = videoPanelModifier,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        PlayerControlsColumn(
                            connection = connection,
                            isLiked = isLiked,
                            onToggleLike = onToggleLike,
                            onAddToPlaylist = onAddToPlaylist,
                            onOpenArtist = onOpenArtist,
                            isDownloaded = isDownloaded,
                            isDownloading = isDownloading,
                            onToggleDownload = onToggleDownload,
                            showLyrics = showLyrics,
                            onToggleLyrics = onToggleLyrics,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        ArtistInfoSection(
                            youTube = youTube,
                            artistName = artistRef?.name?.takeIf { it.isNotBlank() } ?: connection.currentArtist,
                            artistBrowseId = artistRef?.browseId,
                            fallbackImageUrl = connection.currentArtworkUrl,
                            onOpenArtist = onOpenArtist,
                        )
                        SongSuggestionsSection(
                            ui = suggestions,
                            seed = currentSong,
                            onPlay = playSuggestion,
                            modifier = Modifier.padding(bottom = 28.dp),
                        )
                    }
                }
            }
        }
    }

    if (showQueue) {
        QueueSheet(connection = connection, onDismiss = { showQueue = false })
    }
}

/**
 * Top bar of the Deezer player: collapse (down), what is playing, and the
 * queue. The title block is centred like Deezer's "MIX INSPIRED BY" caption,
 * with the track name where the mix name sits.
 */
@Composable
private fun PlayerTopBar(
    title: String,
    onClose: () -> Unit,
    onOpenQueue: () -> Unit,
    videoActive: Boolean,
    videoChecking: Boolean,
    onSelectAudio: () -> Unit,
    onSelectVideo: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        PressableIconButton(
            icon = Icons.Filled.KeyboardArrowDown,
            contentDescription = "Close player",
            tint = Color.White,
            backgroundColor = Color.White.copy(alpha = 0.12f),
            iconSize = 26.dp,
            buttonSize = 40.dp,
            onClick = onClose,
        )
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "NOW PLAYING",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
            Text(
                text = title.ifBlank { "Nothing playing" },
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        PressableIconButton(
            icon = QueueIcon,
            contentDescription = "Queue",
            tint = Color.White,
            backgroundColor = Color.White.copy(alpha = 0.12f),
            iconSize = 22.dp,
            buttonSize = 40.dp,
            onClick = onOpenQueue,
        )
    }
        Spacer(Modifier.height(10.dp))
        AudioVideoToggle(
            videoActive = videoActive,
            checking = videoChecking,
            onSelectAudio = onSelectAudio,
            onSelectVideo = onSelectVideo,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

/**
 * Audio / Video switch under the top bar, like the reference player: headphones for the
 * song (artwork) and a video icon for its music video. The active side is highlighted.
 */
@Composable
private fun AudioVideoToggle(
    videoActive: Boolean,
    checking: Boolean,
    onSelectAudio: () -> Unit,
    onSelectVideo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.10f))
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModeSegment(
            icon = HeadphonesIcon,
            label = "Audio",
            selected = !videoActive,
            checking = false,
            contentDescription = "Play audio only",
            onClick = onSelectAudio,
        )
        ModeSegment(
            icon = VideoIcon,
            label = "Video",
            selected = videoActive,
            checking = checking,
            contentDescription = "Play music video",
            onClick = onSelectVideo,
        )
    }
}

@Composable
private fun ModeSegment(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    checking: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val background by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.24f) else Color.Transparent,
        animationSpec = tween(durationMillis = 200),
        label = "modeSegmentBackground",
    )
    val tint by animateColorAsState(
        targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
        animationSpec = tween(durationMillis = 200),
        label = "modeSegmentTint",
    )
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .clickable(onClick = onClick)
            .semantics {
                this.contentDescription = contentDescription
                stateDescription = if (selected) "Selected" else "Not selected"
            }
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (checking) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                color = Color.White,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
        )
    }
}

/** What the big panel above the controls shows right now. */
private enum class PlayerPanelMode { ARTWORK, VIDEO, LYRICS }

/** The big area above the controls: artwork card, music video, or the lyrics panel. */
@Composable
private fun PlayerPanel(
    artworkUrl: String?,
    showLyrics: Boolean,
    videoActive: Boolean,
    controller: MediaController?,
    lyricsState: LyricsUiState,
    lyricsPosition: Long,
    onSwipeDown: (() -> Unit)?,
    onSeek: (Long) -> Unit,
    onRetryLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mode = when {
        showLyrics -> PlayerPanelMode.LYRICS
        videoActive -> PlayerPanelMode.VIDEO
        else -> PlayerPanelMode.ARTWORK
    }
    AnimatedContent(
        targetState = mode,
        modifier = modifier,
        transitionSpec = {
            (fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.97f))
                .togetherWith(fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 1.02f))
        },
        label = "playerPanel",
    ) { panelMode ->
        when (panelMode) {
            PlayerPanelMode.LYRICS -> LyricsPanel(
                state = lyricsState,
                positionMs = lyricsPosition,
                onSeek = onSeek,
                onRetry = onRetryLyrics,
                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
            )
            PlayerPanelMode.VIDEO -> VideoPanel(
                controller = controller,
                modifier = Modifier.fillMaxSize(),
            )
            PlayerPanelMode.ARTWORK -> ArtworkCard(
                artworkUrl = artworkUrl,
                onSwipeDown = onSwipeDown,
            )
        }
    }
}

/**
 * Music video surface: a rounded TextureView that receives the service player's video
 * (via the MediaController surface command) and keeps the video's real aspect ratio.
 * The surface is attached only while this panel is shown and released on dispose, so the
 * audio keeps playing in the background when the player is closed or lyrics are shown.
 */
@Composable
private fun VideoPanel(
    controller: MediaController?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val textureView = remember { TextureView(context) }
    var aspect by remember { mutableFloatStateOf(16f / 9f) }

    DisposableEffect(controller) {
        fun applySize(size: VideoSize?) {
            if (size == null) return
            val rawWidth = size.width * size.pixelWidthHeightRatio
            val rawHeight = size.height.toFloat()
            if (rawWidth <= 0f || rawHeight <= 0f) return
            val rotated = size.unappliedRotationDegrees == 90 || size.unappliedRotationDegrees == 270
            aspect = ((if (rotated) rawHeight / rawWidth else rawWidth / rawHeight)).coerceIn(0.4f, 2.6f)
        }
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) = applySize(videoSize)
        }
        controller?.addListener(listener)
        applySize(controller?.videoSize)
        val surfaceRef = arrayOfNulls<android.view.Surface>(1)
        fun attachSurface(texture: android.graphics.SurfaceTexture) {
            if (surfaceRef[0] != null) return
            val surface = android.view.Surface(texture)
            surfaceRef[0] = surface
            controller?.setVideoSurface(surface)
            VideoModeState.setSurfaceAttached(true)
        }
        fun detachSurface() {
            if (surfaceRef[0] == null) return
            controller?.clearVideoSurface()
            surfaceRef[0]?.release()
            surfaceRef[0] = null
            VideoModeState.setSurfaceAttached(false)
        }
        val surfaceListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                attachSurface(st)
            }
            override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, w: Int, h: Int) = Unit
            override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean {
                detachSurface()
                return true
            }
            override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) = Unit
        }
        textureView.surfaceTextureListener = surfaceListener
        textureView.surfaceTexture?.let { attachSurface(it) }
        onDispose {
            textureView.surfaceTextureListener = null
            controller?.removeListener(listener)
            detachSurface()
        }
    }

    // Every music video keeps the same box size and its own aspect ratio, scaled to fit
    // (letterboxed, never cropped), so the whole frame of the video is always visible.
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val boxAspect = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else 16f / 9f
        var textureSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
        LaunchedEffect(aspect, boxAspect, textureSize) {
            val w = textureSize.width
            val h = textureSize.height
            if (w <= 0 || h <= 0 || aspect <= 0f || boxAspect <= 0f) return@LaunchedEffect
            // A TextureView stretches the video to its bounds; scale one axis back down so
            // the video fits inside the box without cropping any part of it.
            val scaleX = if (aspect > boxAspect) 1f else aspect / boxAspect
            val scaleY = if (aspect > boxAspect) boxAspect / aspect else 1f
            val matrix = android.graphics.Matrix()
            matrix.setScale(scaleX, scaleY, w / 2f, h / 2f)
            textureView.setTransform(matrix)
        }
        Box(
            modifier = Modifier.fillMaxSize()
                .shadow(24.dp, RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
                .background(Color.Black),
        ) {
            AndroidView(
                factory = { textureView },
                modifier = Modifier.fillMaxSize()
                    .onSizeChanged { textureSize = it },
            )
        }
    }
}

/**
 * Deezer-style artwork card: one large rounded square with the sharp artwork.
 * Swipe down closes the player (the mini-player stays).
 */
@Composable
private fun ArtworkCard(
    artworkUrl: String?,
    onSwipeDown: (() -> Unit)?,
) {
    val sharpUrl = remember(artworkUrl) { highResArtworkUrl(artworkUrl) }
    var displayUrl by remember(artworkUrl) { mutableStateOf(sharpUrl) }

    var swipeTotal by remember { mutableFloatStateOf(0f) }
    val swipeThresholdPx = with(LocalDensity.current) { 120.dp.toPx() }
    val swipeModifier = if (onSwipeDown != null) {
        Modifier.pointerInput(onSwipeDown) {
            detectVerticalDragGestures(
                onDragStart = { swipeTotal = 0f },
                onDragEnd = {
                    if (swipeTotal > swipeThresholdPx) onSwipeDown()
                    swipeTotal = 0f
                },
                onDragCancel = { swipeTotal = 0f },
            ) { change, dragAmount ->
                if (dragAmount > 0f) {
                    change.consume()
                    swipeTotal += dragAmount
                }
            }
        }
    } else {
        Modifier
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().then(swipeModifier),
        contentAlignment = Alignment.Center,
    ) {
        val side = minOf(maxWidth, maxHeight)
        Box(
            modifier = Modifier
                .size(side)
                .shadow(24.dp, RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF1C0D25)),
        ) {
            if (!artworkUrl.isNullOrBlank()) {
                // Crossfade when the track (and so the artwork) changes.
                Crossfade(
                    targetState = displayUrl,
                    animationSpec = tween(350),
                    label = "artworkSwitch",
                ) { url ->
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(url).crossfade(true).build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onError = { if (url != artworkUrl) displayUrl = artworkUrl },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = MusicNoteIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(56.dp),
                    )
                }
            }
        }
    }
}

/** White pill Deezer puts on the artwork corner: "Lyrics" / back to "Song". */
@Composable
private fun LyricsPill(
    showingLyrics: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .semantics {
                contentDescription = if (showingLyrics) "Show artwork" else "Show lyrics"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = LyricsIcon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = if (showingLyrics) "Song" else "Lyrics",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

/**
 * Everything under the artwork panel: secondary actions, seek, title/artist,
 * transport and the lyrics toggle.
 */
@Composable
private fun PlayerControlsColumn(
    connection: PlayerConnection,
    isLiked: Boolean,
    onToggleLike: (() -> Unit)?,
    onAddToPlaylist: (() -> Unit)?,
    onOpenArtist: ((SongItem) -> Unit)?,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    onToggleDownload: (() -> Unit)?,
    showLyrics: Boolean,
    onToggleLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val artistItem = remember(connection.queueItems, connection.currentIndex) {
        val ref = connection.queueItems.getOrNull(connection.currentIndex)
            ?.artistRefs?.firstOrNull()
        if (ref != null && !ref.browseId.isNullOrBlank()) {
            SongItem(
                id = "",
                title = ref.name,
                thumbnailUrl = connection.currentArtworkUrl,
                browseId = ref.browseId,
                kind = ItemKind.ARTIST,
            )
        } else {
            null
        }
    }
    val artistClickable = artistItem != null && onOpenArtist != null

    Column(modifier = modifier) {
        // Left-aligned title + artist, with the secondary actions inline on the right.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = connection.currentTitle.ifBlank { "Nothing playing" },
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (connection.currentArtist.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = connection.currentArtist,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (artistClickable) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            Color.White.copy(alpha = 0.7f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.then(
                            if (artistClickable) {
                                Modifier.clickable { onOpenArtist(artistItem) }
                                    .semantics { contentDescription = "${connection.currentArtist}, artist page" }
                            } else {
                                Modifier
                            }
                        ),
                    )
                }
            }
            if (onToggleLike != null || onAddToPlaylist != null || onToggleDownload != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onToggleLike != null) {
                        LikeButton(
                            isLiked = isLiked,
                            onToggleLike = onToggleLike,
                            iconSize = 24.dp,
                            buttonSize = 42.dp,
                            modifier = Modifier.semantics {
                                stateDescription = if (isLiked) "Liked" else "Not liked"
                            },
                        )
                    }
                    if (onAddToPlaylist != null) {
                        PressableIconButton(
                            icon = Icons.Filled.Add,
                            contentDescription = "Add to playlist",
                            tint = Color.White,
                            onClick = onAddToPlaylist,
                            iconSize = 24.dp,
                            buttonSize = 42.dp,
                        )
                    }
                    if (onToggleDownload != null) {
                        DownloadActionButton(
                            isDownloaded = isDownloaded,
                            isDownloading = isDownloading,
                            onClick = onToggleDownload,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        VelvetSeekBar(
            connection = connection,
        )
        Spacer(Modifier.height(14.dp))
        ControlsRow(
            connection = connection,
        )
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LyricsPill(showingLyrics = showLyrics, onClick = onToggleLyrics)
        }

        val errorText = connection.playbackError
        if (errorText != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                maxLines = 2,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * The download action with its own three states: idle (download arrow),
 * downloading (the arrow under a progress ring) and downloaded (a check).
 * It squashes while pressed and pops when the download lands, so the press is
 * never silent - this replaces the old "Downloading X..." / "Removed X"
 * floater messages.
 */
@Composable
private fun DownloadActionButton(
    isDownloaded: Boolean,
    isDownloading: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "downloadPress",
    )
    // Pop when the download completes: the check lands with a small bounce.
    val pop = remember { Animatable(1f) }
    var wasDownloaded by remember { mutableStateOf(isDownloaded) }
    LaunchedEffect(isDownloaded) {
        if (isDownloaded && !wasDownloaded) {
            pop.animateTo(1.3f, tween(durationMillis = 130))
            pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 420f))
        }
        wasDownloaded = isDownloaded
    }
    val scale = pressScale * pop.value

    Box(
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = !isDownloading,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        when {
            isDownloading -> {
                Icon(
                    imageVector = DownloadIcon,
                    contentDescription = "Downloading",
                    tint = Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.size(22.dp),
                )
                CircularProgressIndicator(
                    modifier = Modifier.size(34.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            isDownloaded -> Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = DownloadIcon,
                    contentDescription = "Downloaded",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            else -> Icon(
                imageVector = DownloadIcon,
                contentDescription = "Download",
                tint = Color.White,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/**
 * Transport row: shuffle, previous, the pink-to-purple play/pause disc, next and
 * repeat. Shuffle and repeat light up in the accent colour with a small dot when
 * active; repeat-one adds a "1" badge. The play/pause icon crossfades on change.
 */
@Composable
private fun ControlsRow(
    connection: PlayerConnection,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "playPress",
    )
    val playing = connection.isPlaying
    val shuffleOn = connection.shuffleEnabled
    val repeatMode = connection.repeatMode

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TransportModeButton(
            icon = ShuffleIcon,
            contentDescription = "Shuffle",
            active = shuffleOn,
            onClick = { connection.toggleShuffle() },
        )
        PressableIconButton(
            icon = SkipPreviousIcon,
            contentDescription = "Previous",
            tint = Color.White,
            onClick = { connection.previous() },
            iconSize = 30.dp,
            buttonSize = 48.dp,
        )
        Box(
            modifier = Modifier
                .size(68.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)
                    )
                )
                .clickable(interactionSource = interaction, indication = LocalIndication.current) {
                    connection.togglePlay()
                },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = playing,
                transitionSpec = {
                    (fadeIn(tween(160)) + scaleIn(tween(180), initialScale = 0.55f))
                        .togetherWith(fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.55f))
                },
                label = "playPauseIcon",
            ) { isPlaying ->
                Icon(
                    imageVector = if (isPlaying) PauseIcon else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(42.dp),
                )
            }
        }
        PressableIconButton(
            icon = SkipNextIcon,
            contentDescription = "Next",
            tint = Color.White,
            onClick = { connection.next() },
            iconSize = 30.dp,
            buttonSize = 48.dp,
        )
        TransportModeButton(
            icon = RepeatIcon,
            contentDescription = "Repeat",
            active = repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF,
            onClick = { connection.cycleRepeat() },
            badge = if (repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) "1" else null,
        )
    }
}

/** Shuffle / repeat toggle: animated tint, spring scale, active dot and optional badge. */
@Composable
private fun TransportModeButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    badge: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "modePress",
    )
    val activeScale by animateFloatAsState(
        targetValue = if (active) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 380f),
        label = "modeActiveScale",
    )
    val tint by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.68f),
        animationSpec = tween(durationMillis = 220),
        label = "modeTint",
    )
    val dotAlpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "modeDot",
    )
    Box(
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer { scaleX = pressScale * activeScale; scaleY = pressScale * activeScale }
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .semantics { stateDescription = if (active) "On" else "Off" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        if (badge != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-7).dp, y = 7.dp)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badge,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 2.dp)
                .size(4.dp)
                .graphicsLayer { alpha = dotAlpha }
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        )
    }
}

/**
 * Velvet seek bar: a clean rounded track (no thumb) with a buffered segment and
 * the played part in the accent gradient. Tap or drag anywhere to seek; the UI
 * shows the target immediately instead of waiting for the next player poll.
 */
@Composable
private fun VelvetSeekBar(
    connection: PlayerConnection,
) {
    val playback = rememberSmoothPlayback(connection)
    val durationMs = playback.durationMs
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    // Optimistic target: keeps the bar at the seek position until the player
    // reports it landed, so the bar never snaps back after a tap.
    var pendingSeekMs by remember { mutableStateOf<Long?>(null) }

    // A target that never lands (unreachable stream region) stops being shown.
    LaunchedEffect(pendingSeekMs) {
        if (pendingSeekMs != null) {
            delay(2500)
            pendingSeekMs = null
        }
    }
    // Track changes make any old target meaningless.
    LaunchedEffect(durationMs) { pendingSeekMs = null }

    val pending = pendingSeekMs?.takeIf {
        kotlin.math.abs(playback.positionMs - it) >= 1000L
    }
    val shownMs = dragFraction?.let { (it * durationMs).toLong() }
        ?: pending
        ?: playback.positionMs
    val fraction = if (durationMs > 0) {
        (shownMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val bufferedFraction = if (durationMs > 0) {
        (playback.bufferedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    // Captured outside Canvas: theme colors are composable-only reads.
    val gradientColors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
    )

    Column {
        Canvas(
            modifier = Modifier.fillMaxWidth().height(32.dp)
                // QA-32: adjustable slider semantics for TalkBack/keyboard users.
                .semantics(mergeDescendants = true) {
                    contentDescription = "Seek"
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = fraction,
                        range = 0f..1f,
                    )
                    setProgress { target ->
                        if (durationMs > 0 && target in 0f..1f) {
                            val seekMs = (target * durationMs).toLong()
                            pendingSeekMs = seekMs
                            connection.seekTo(seekMs)
                            true
                        } else {
                            false
                        }
                    }
                }
                .pointerInput(durationMs) {
                    // Single unified handler: a tap seeks on release, a scrub moves
                    // the bar and seeks once on release.
                    awaitPointerEventScope {
                        while (true) {
                            val down = awaitPointerEvent(PointerEventPass.Initial)
                                .changes.firstOrNull { it.changedToDown() } ?: continue
                            var settled = (down.position.x / size.width).coerceIn(0f, 1f)
                            dragFraction = settled
                            down.consume()
                            var released = false
                            while (!released) {
                                val change = awaitPointerEvent(PointerEventPass.Initial)
                                    .changes.firstOrNull() ?: break
                                settled = (change.position.x / size.width).coerceIn(0f, 1f)
                                if (!change.pressed) {
                                    if (change.changedToUp() && durationMs > 0) {
                                        val seekMs = (settled * durationMs).toLong()
                                        pendingSeekMs = seekMs
                                        connection.seekTo(seekMs)
                                    }
                                    dragFraction = null
                                    released = true
                                } else {
                                    dragFraction = settled
                                    change.consume()
                                }
                            }
                        }
                    }
                }
        ) {
            val y = size.height / 2f
            val startX = 6.dp.toPx()
            val endX = size.width - startX
            val x = startX + (endX - startX) * fraction
            // Slightly thicker while scrubbing: press feedback without a thumb.
            val stroke = if (dragFraction != null) 6.dp.toPx() else 4.dp.toPx()
            drawLine(
                color = Color.White.copy(alpha = 0.18f),
                start = Offset(startX, y),
                end = Offset(endX, y),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            if (bufferedFraction > 0f) {
                val bufferedX = startX + (endX - startX) * bufferedFraction
                drawLine(
                    color = Color.White.copy(alpha = 0.32f),
                    start = Offset(startX, y),
                    end = Offset(bufferedX, y),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
            if (fraction > 0f) {
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = gradientColors,
                        startX = startX,
                        endX = endX,
                    ),
                    start = Offset(startX, y),
                    end = Offset(x, y),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            // While scrubbing or waiting for a seek, show where the bar is, not the live playhead.
            Text(
                formatTime(shownMs),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.7f),
            )
            Spacer(Modifier.weight(1f))
            Text(
                formatTime(durationMs),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.7f),
            )
        }
    }
}

/** Queue sheet: now-playing highlight, long-press drag reorder, remove, clear. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueSheet(connection: PlayerConnection, onDismiss: () -> Unit) {
    var confirmClear by remember { mutableStateOf(false) }
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val itemHeightPx = with(LocalDensity.current) { 72.dp.toPx() }

    // QA-19: keep the current row fully visible when the sheet opens / changes.
    val listState = rememberLazyListState()
    LaunchedEffect(connection.currentIndex, connection.queueItems.size) {
        val current = connection.currentIndex
        if (current in connection.queueItems.indices) {
            listState.animateScrollToItem(current)
        }
    }

    fun finishDrag() {
        val from = draggingIndex ?: return
        val steps = (dragOffsetY / itemHeightPx).roundToInt()
        val target = (from + steps).coerceIn(0, (connection.queueItems.size - 1).coerceAtLeast(0))
        if (target != from) connection.moveInQueue(from, target)
        draggingIndex = null
        dragOffsetY = 0f
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Queue", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (connection.queueItems.isNotEmpty()) {
                    TextButton(onClick = { confirmClear = true }) {
                        Text("Clear")
                    }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
            Spacer(Modifier.height(8.dp))

            if (connection.queueItems.isEmpty()) {
                EmptyState("Queue is empty.")
            } else {
                Text(
                    text = "Tap a song to play · Long-press and drag to reorder",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                val items = connection.queueItems
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
                ) {
                    itemsIndexed(items, key = { index, item -> "${item.id}_$index" }) { index, item ->
                        val isCurrent = index == connection.currentIndex
                        val isDragging = draggingIndex == index
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                                .zIndex(if (isDragging) 1f else 0f)
                                .offset { IntOffset(0, if (isDragging) dragOffsetY.roundToInt() else 0) }
                                .background(
                                    color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                // QA-07: tap a row to jump to that track and play it.
                                .semantics(mergeDescendants = true) {
                                    contentDescription = buildString {
                                        append(item.title.ifBlank { "Unknown title" })
                                        if (item.subtitle.isNotBlank()) append(" by ${item.subtitle}")
                                        if (isCurrent) append(", current track")
                                    }
                                }
                                .clickable {
                                    if (!isCurrent) {
                                        connection.seekToQueueIndex(index)
                                        onDismiss()
                                    }
                                }
                                .pointerInput(items) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { draggingIndex = index; dragOffsetY = 0f },
                                        onDragEnd = { finishDrag() },
                                        onDragCancel = { draggingIndex = null; dragOffsetY = 0f },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffsetY += dragAmount.y
                                        },
                                    )
                                }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier.width(40.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    DragHandleIcon,
                                    contentDescription = "Drag to reorder",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            ArtworkImage(item.thumbnailUrl, 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title.ifBlank { "Unknown title" },
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (item.subtitle.isNotBlank()) {
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            item.durationMs?.let { duration ->
                                Text(
                                    text = formatTime(duration),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 4.dp),
                                )
                            }
                            // QA-19: label only while actually playing (highlight always shows).
                            if (isCurrent && connection.isPlaying) {
                                Text(
                                    text = "Playing",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 4.dp),
                                )
                            }
                            IconButton(onClick = { connection.removeFromQueue(index) }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Remove from queue")
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            title = "Clear the queue?",
            message = "Playback stops and every song in the queue is removed.",
            onDismiss = { confirmClear = false },
            onConfirm = {
                confirmClear = false
                connection.clearQueue()
                onDismiss()
            },
        )
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).toInt()
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
