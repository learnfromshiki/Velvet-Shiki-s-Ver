package com.velvet.app.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

/**
 * In-process bridge between the MusicService video mode and the UI (the service and the
 * activity share one process). The service owns the real state; PlayerConnection mirrors
 * it into Compose state and the Now Playing screen draws the audio/video toggle from it.
 */
object VideoModeState {

    data class State(
        /** The user asked for the music video (audio is replaced by the merged video source). */
        val enabled: Boolean = false,
        /** Song whose current queue item carries the video track (null while in audio mode). */
        val activeSongId: String? = null,
        /** Song whose video track is being resolved right now. */
        val pendingSongId: String? = null,
        /** One-shot plain-English message for the UI (for example: no music video). */
        val message: String? = null,
    ) {
        /** True while the current song's video is being checked/resolved. */
        val checking: Boolean get() = pendingSongId != null
    }

    /** True while the Now Playing video panel has a live Surface for the player. */
    private val surfaceAttached = MutableStateFlow(false)

    /** The video panel reports that its Surface is ready (true) or gone (false). */
    fun setSurfaceAttached(attached: Boolean) {
        surfaceAttached.value = attached
    }

    /**
     * Suspend until the video panel reports a live Surface, or [timeoutMs] passes (true when
     * the Surface is ready). The service calls this before it prepares the merged video item:
     * Media3 only starts the video decoder when a valid output surface already exists.
     */
    suspend fun awaitSurface(timeoutMs: Long): Boolean =
        withTimeoutOrNull(timeoutMs) { surfaceAttached.first { it } } != null

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Video mode requested: start checking the current song. */
    fun setPending(songId: String) {
        _state.update { it.copy(enabled = true, pendingSongId = songId) }
    }

    /** Video track is live for [songId]. */
    fun setActive(songId: String) {
        _state.update {
            it.copy(enabled = true, activeSongId = songId, pendingSongId = null)
        }
    }

    /** Back to audio mode (user chose audio, player closed, or video was unavailable). */
    fun setOff(message: String? = null) {
        _state.value = State(message = message)
    }

    /** Consume the one-shot message. */
    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }
}
