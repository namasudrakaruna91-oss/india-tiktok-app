package com.example.ui.util

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import com.example.R
import com.example.data.MusicTrackRecord
import com.example.data.SeedCatalog
import kotlinx.coroutines.CancellationException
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
 * Lifecycle-safe streaming/local/bundled audio preview player backed by Android [MediaPlayer].
 * Always call [release] inside a Compose DisposableEffect when the screen leaves composition.
 */
class MusicPreviewPlayer(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    companion object {
        const val RAW_SCHEME_PREFIX = "raw://"

        fun resolveRawResId(audioUrl: String): Int? {
            val trimmed = audioUrl.trim()
            if (!trimmed.startsWith(RAW_SCHEME_PREFIX, ignoreCase = true)) return null
            val key = trimmed.substringAfter(RAW_SCHEME_PREFIX).trim().lowercase(Locale.US)
            return when (key) {
                "sample_bihu_breeze" -> R.raw.sample_bihu_breeze
                "sample_monsoon_nights" -> R.raw.sample_monsoon_nights
                "sample_mumbai_noir" -> R.raw.sample_mumbai_noir
                "sample_raga_dawn" -> R.raw.sample_raga_dawn
                "sample_punjab_pulse" -> R.raw.sample_punjab_pulse
                "sample_coastal_acoustic" -> R.raw.sample_coastal_acoustic
                else -> null
            }
        }

        fun resolveAudioUrl(
            musicId: String,
            tracks: List<MusicTrackRecord>,
            directPreviewUrl: String = "",
        ): String {
            val direct = directPreviewUrl.trim()
            if (direct.isNotEmpty()) return direct
            val cleanId = musicId.trim()
            if (cleanId.isEmpty()) return ""
            return tracks.firstOrNull { it.id == cleanId }?.audioUrl?.trim().orEmpty()
        }
    }

    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private var currentUrl: String = ""
    private var shouldLoop: Boolean = false

    private val _state = MutableStateFlow(MusicPlaybackState())
    val state: StateFlow<MusicPlaybackState> = _state.asStateFlow()

    fun togglePlayPause(trackId: String, audioUrl: String, fallbackDurationSec: Long = 0L) {
        try {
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
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            stopInternal()
            _state.value = MusicPlaybackState(
                activeTrackId = trackId,
                error = MediaPickerHelper.formatUploadThrowable(t, "Audio preview failed."),
            )
        }
    }

    fun play(
        trackId: String,
        audioUrl: String,
        fallbackDurationSec: Long = 0L,
        loop: Boolean = false,
    ) {
        stopInternal()
        currentUrl = audioUrl.trim()
        shouldLoop = loop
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

        try {
            val mp = MediaPlayer()
            mediaPlayer = mp
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            val appCtx = context.applicationContext
            val rawResId = resolveRawResId(currentUrl)
            if (rawResId != null) {
                val afd = appCtx.resources.openRawResourceFd(rawResId)
                    ?: error("Bundled audio resource could not be opened.")
                afd.use { descriptor ->
                    mp.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
                }
            } else if (currentUrl.startsWith(RAW_SCHEME_PREFIX, ignoreCase = true)) {
                error("Unknown bundled audio preview: $currentUrl")
            } else {
                val uri = Uri.parse(currentUrl)
                val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
                if (scheme == "content" || scheme == "file" || scheme == "android.resource") {
                    mp.setDataSource(appCtx, uri)
                } else {
                    mp.setDataSource(currentUrl)
                }
            }
            mp.setOnPreparedListener { player ->
                try {
                    if (mediaPlayer !== player) return@setOnPreparedListener
                    val resolvedDuration = player.duration.toLong().takeIf { it > 0L } ?: initialDurationMs
                    player.isLooping = shouldLoop
                    player.start()
                    _state.value = _state.value.copy(
                        isPlaying = true,
                        isBuffering = false,
                        durationMs = resolvedDuration,
                        error = null,
                    )
                    startProgressLoop()
                } catch (t: Throwable) {
                    stopInternal()
                    _state.value = MusicPlaybackState(
                        activeTrackId = trackId,
                        error = MediaPickerHelper.formatUploadThrowable(t, "Could not start audio preview."),
                    )
                }
            }
            mp.setOnCompletionListener { player ->
                try {
                    if (mediaPlayer !== player) return@setOnCompletionListener
                    if (shouldLoop) {
                        runCatching {
                            player.isLooping = true
                            player.seekTo(0)
                            player.start()
                        }
                        _state.value = _state.value.copy(
                            isPlaying = true,
                            isBuffering = false,
                            positionMs = 0L,
                            error = null,
                        )
                        startProgressLoop()
                        return@setOnCompletionListener
                    }
                    stopProgressLoop()
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        isBuffering = false,
                        positionMs = 0L,
                    )
                    try { player.seekTo(0) } catch (_: Throwable) {}
                } catch (_: Throwable) {
                }
            }
            mp.setOnErrorListener { player, what, extra ->
                try {
                    if (mediaPlayer !== player) return@setOnErrorListener true
                    stopProgressLoop()
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        isBuffering = false,
                        error = "Unable to play preview (code $what/$extra). Check audio link or connection.",
                    )
                } catch (_: Throwable) {
                }
                true
            }
            mp.prepareAsync()
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            stopInternal()
            _state.value = MusicPlaybackState(
                activeTrackId = trackId,
                error = MediaPickerHelper.formatUploadThrowable(t, "Audio preview could not be started."),
            )
        }
    }

    fun pause() {
        stopProgressLoop()
        mediaPlayer?.let { mp ->
            try {
                if (mp.isPlaying) mp.pause()
            } catch (_: Throwable) {
            }
        }
        _state.value = _state.value.copy(isPlaying = false, isBuffering = false)
    }

    fun resume() {
        mediaPlayer?.let { mp ->
            try {
                mp.isLooping = shouldLoop
                mp.start()
                _state.value = _state.value.copy(isPlaying = true, isBuffering = false, error = null)
                startProgressLoop()
            } catch (t: Throwable) {
                _state.value = _state.value.copy(
                    isPlaying = false,
                    error = MediaPickerHelper.formatUploadThrowable(t, "Could not resume audio preview."),
                )
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val player = mediaPlayer ?: return
        val max = _state.value.durationMs.coerceAtLeast(0L)
        val target = positionMs.coerceIn(0L, if (max > 0L) max else positionMs.coerceAtLeast(0L))
        try {
            player.seekTo(target.toInt())
            _state.value = _state.value.copy(positionMs = target)
        } catch (_: Throwable) {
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
        shouldLoop = false
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            try {
                if (mp.isPlaying) mp.stop()
            } catch (_: Throwable) {
            }
            try { mp.reset() } catch (_: Throwable) {}
            try { mp.release() } catch (_: Throwable) {}
        }
    }

    private fun startProgressLoop() {
        stopProgressLoop()
        progressJob = scope.launch {
            try {
                while (isActive) {
                    val mp = mediaPlayer ?: break
                    val pos = try { mp.currentPosition.toLong() } catch (_: Throwable) { 0L }
                    val dur = try { mp.duration.toLong() } catch (_: Throwable) { _state.value.durationMs }
                    _state.value = _state.value.copy(
                        positionMs = pos.coerceAtLeast(0L),
                        durationMs = dur.takeIf { it > 0L } ?: _state.value.durationMs,
                    )
                    delay(250L)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Stop polling quietly if player state invalidated.
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }
}
