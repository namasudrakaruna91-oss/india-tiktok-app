package com.example.ui.util

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

data class MusicPlaybackState(
    val activeTrackId: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null,
)

fun formatDurationSeconds(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val mins = safe / 60L
    val secs = safe % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}

fun formatDurationMs(millis: Long): String = formatDurationSeconds(millis / 1000L)

/**
 * Lifecycle-safe streaming/local audio preview player backed by Android [MediaPlayer].
 * Always call [release] inside a Compose DisposableEffect when the screen leaves composition.
 */
class MusicPreviewPlayer(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private var currentUrl: String = ""

    private val _state = MutableStateFlow(MusicPlaybackState())
    val state: StateFlow<MusicPlaybackState> = _state.asStateFlow()

    fun togglePlayPause(trackId: String, audioUrl: String, fallbackDurationSec: Long = 0L) {
        val current = _state.value
        val trimmedUrl = audioUrl.trim()
        if (trimmedUrl.isEmpty()) {
            _state.value = MusicPlaybackState(
                activeTrackId = trackId,
                error = "No audio preview file is attached to this song yet.",
            )
            return
        }

        if (current.activeTrackId == trackId && currentUrl == trimmedUrl && mediaPlayer != null) {
            if (current.isBuffering) return
            if (current.isPlaying) {
                pause()
            } else {
                resume()
            }
            return
        }

        play(trackId, trimmedUrl, fallbackDurationSec)
    }

    fun play(trackId: String, audioUrl: String, fallbackDurationSec: Long = 0L) {
        stopInternal()
        currentUrl = audioUrl.trim()
        if (currentUrl.isEmpty()) {
            _state.value = MusicPlaybackState(
                activeTrackId = trackId,
                error = "No audio preview URL available.",
            )
            return
        }

        val initialDurationMs = (fallbackDurationSec.coerceAtLeast(0L)) * 1000L
        _state.value = MusicPlaybackState(
            activeTrackId = trackId,
            isPlaying = false,
            isBuffering = true,
            positionMs = 0L,
            durationMs = initialDurationMs,
            error = null,
        )

        runCatching {
            val mp = MediaPlayer()
            mediaPlayer = mp
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            val uri = Uri.parse(currentUrl)
            val scheme = uri.scheme?.lowercase().orEmpty()
            if (scheme == "content" || scheme == "file") {
                mp.setDataSource(context.applicationContext, uri)
            } else {
                mp.setDataSource(currentUrl)
            }
            mp.setOnPreparedListener { player ->
                if (mediaPlayer !== player) return@setOnPreparedListener
                val resolvedDuration = player.duration.toLong().takeIf { it > 0L } ?: initialDurationMs
                player.start()
                _state.value = _state.value.copy(
                    isPlaying = true,
                    isBuffering = false,
                    durationMs = resolvedDuration,
                    error = null,
                )
                startProgressLoop()
            }
            mp.setOnCompletionListener { player ->
                if (mediaPlayer !== player) return@setOnCompletionListener
                stopProgressLoop()
                _state.value = _state.value.copy(
                    isPlaying = false,
                    isBuffering = false,
                    positionMs = 0L,
                )
                runCatching { player.seekTo(0) }
            }
            mp.setOnErrorListener { player, what, extra ->
                if (mediaPlayer !== player) return@setOnErrorListener true
                stopProgressLoop()
                _state.value = _state.value.copy(
                    isPlaying = false,
                    isBuffering = false,
                    error = "Unable to play preview (code $what/$extra). Check audio link or connection.",
                )
                true
            }
            mp.prepareAsync()
        }.onFailure { err ->
            stopInternal()
            _state.value = MusicPlaybackState(
                activeTrackId = trackId,
                error = err.localizedMessage ?: "Audio preview could not be started.",
            )
        }
    }

    fun pause() {
        stopProgressLoop()
        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.pause()
            }
        }
        _state.value = _state.value.copy(isPlaying = false, isBuffering = false)
    }

    private fun resume() {
        mediaPlayer?.let { mp ->
            runCatching {
                mp.start()
                _state.value = _state.value.copy(isPlaying = true, error = null)
                startProgressLoop()
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    isPlaying = false,
                    error = err.localizedMessage ?: "Could not resume audio preview.",
                )
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val player = mediaPlayer ?: return
        val max = _state.value.durationMs.coerceAtLeast(0L)
        val target = positionMs.coerceIn(0L, if (max > 0L) max else positionMs.coerceAtLeast(0L))
        runCatching {
            player.seekTo(target.toInt())
            _state.value = _state.value.copy(positionMs = target)
        }
    }

    fun stop() {
        stopInternal()
        _state.value = MusicPlaybackState()
    }

    fun release() {
        stopInternal()
        _state.value = MusicPlaybackState()
    }

    private fun stopInternal() {
        stopProgressLoop()
        currentUrl = ""
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching {
                if (mp.isPlaying) mp.stop()
            }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
    }

    private fun startProgressLoop() {
        stopProgressLoop()
        progressJob = scope.launch {
            while (isActive) {
                val mp = mediaPlayer ?: break
                val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L)
                val dur = runCatching { mp.duration.toLong() }.getOrDefault(_state.value.durationMs)
                _state.value = _state.value.copy(
                    positionMs = pos.coerceAtLeast(0L),
                    durationMs = dur.takeIf { it > 0L } ?: _state.value.durationMs,
                )
                delay(250L)
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }
}
