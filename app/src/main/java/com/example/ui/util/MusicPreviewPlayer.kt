package com.example.ui.util

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import com.example.R
import com.example.data.MusicTrackRecord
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

data class MusicClipWindow(
    val startMs: Long,
    val durationMs: Long,
    val endMs: Long,
    val maxStartSec: Long,
    val isTrimmed: Boolean,
)

/**
 * Pure helper for short trending song clip windows (15s, 30s, 60s) used across Pick Music
 * preview, in-app camera recording, upload persistence, and feed playback.
 */
object MusicClipHelper {
    val CLIP_DURATION_OPTIONS_SEC: List<Long> = listOf(15L, 30L, 60L, 120L)
    const val DEFAULT_CLIP_DURATION_SEC: Long = 30L

    fun computeClipWindow(
        trackDurationMs: Long,
        requestedStartSec: Long,
        requestedDurationSec: Long,
    ): MusicClipWindow {
        val safeRequestedDurSec = requestedDurationSec.takeIf { it > 0L } ?: DEFAULT_CLIP_DURATION_SEC
        val requestedDurMs = safeRequestedDurSec * 1000L
        val safeRequestedStartMs = (requestedStartSec.coerceAtLeast(0L)) * 1000L

        if (trackDurationMs <= 0L) {
            return MusicClipWindow(
                startMs = safeRequestedStartMs,
                durationMs = requestedDurMs,
                endMs = safeRequestedStartMs + requestedDurMs,
                maxStartSec = 0L,
                isTrimmed = true,
            )
        }

        // If the chosen clip duration is longer than the preview stream (e.g. 60s or 120s video
        // using a ~23–30s iTunes preview), honor the requested start offset inside the preview
        // (leaving at least 3s playable) and play through the end so looping fills the full video.
        if (requestedDurMs >= trackDurationMs) {
            val minPlayableMs = minOf(3_000L, trackDurationMs)
            val maxStartMs = (trackDurationMs - minPlayableMs).coerceAtLeast(0L)
            val effectiveStartMs = if (safeRequestedStartMs <= maxStartMs) {
                safeRequestedStartMs
            } else {
                0L
            }
            val effectiveEndMs = trackDurationMs
            val isTrimmed = effectiveStartMs > 0L
            return MusicClipWindow(
                startMs = effectiveStartMs,
                durationMs = (effectiveEndMs - effectiveStartMs).coerceAtLeast(0L),
                endMs = effectiveEndMs,
                maxStartSec = (maxStartMs / 1000L).coerceAtLeast(0L),
                isTrimmed = isTrimmed,
            )
        }

        val effectiveDurMs = requestedDurMs.coerceAtMost(trackDurationMs).coerceAtLeast(1_000L.coerceAtMost(trackDurationMs))
        val maxStartMs = (trackDurationMs - effectiveDurMs).coerceAtLeast(0L)
        val effectiveStartMs = safeRequestedStartMs.coerceIn(0L, maxStartMs)
        val effectiveEndMs = (effectiveStartMs + effectiveDurMs).coerceAtMost(trackDurationMs)
        val isTrimmed = effectiveStartMs > 0L || effectiveEndMs < trackDurationMs - 200L
        return MusicClipWindow(
            startMs = effectiveStartMs,
            durationMs = (effectiveEndMs - effectiveStartMs).coerceAtLeast(0L),
            endMs = effectiveEndMs,
            maxStartSec = (maxStartMs / 1000L).coerceAtLeast(0L),
            isTrimmed = isTrimmed,
        )
    }

    fun effectiveClipDurationSec(track: MusicTrackRecord): Long {
        if (track.clipDurationSec > 0L) return track.clipDurationSec
        return DEFAULT_CLIP_DURATION_SEC
    }

    /** Formats clip timing as "Clip: 0:05 to 0:35". */
    fun formatClipTiming(startSec: Long, durationSec: Long): String {
        val safeDur = if (durationSec > 0L) durationSec else DEFAULT_CLIP_DURATION_SEC
        val safeStart = startSec.coerceAtLeast(0L)
        return "Clip: ${formatDurationSeconds(safeStart)} to ${formatDurationSeconds(safeStart + safeDur)}"
    }

    fun formatClipBadge(startSec: Long, durationSec: Long): String {
        val safeDur = if (durationSec > 0L) durationSec else DEFAULT_CLIP_DURATION_SEC
        val safeStart = startSec.coerceAtLeast(0L)
        return if (safeStart > 0L) {
            "${formatDurationSeconds(safeStart)}–${formatDurationSeconds(safeStart + safeDur)} (${safeDur}s)"
        } else {
            "${safeDur}s clip"
        }
    }

    fun formatSongRowClipLabel(track: MusicTrackRecord): String {
        val clipSec = effectiveClipDurationSec(track)
        return "${clipSec}s clip"
    }
}

data class MusicTrimRange(
    val startSec: Long,
    val endSec: Long,
    val durationSec: Long,
    val maxDurationSec: Long,
)

/**
 * Pure helper for exact START/END dual-handle music trimming on the full track timeline.
 * Supports arbitrary segments from 1 second up to the track duration (or 180s max video length).
 */
object MusicTrimHelper {
    const val MIN_TRIM_DURATION_SEC: Long = 1L
    const val MAX_TRIM_DURATION_SEC: Long = 180L

    fun clampTrimRange(
        trackDurationSec: Long,
        requestedStartSec: Long,
        requestedEndSec: Long,
    ): MusicTrimRange {
        val safeTrackMax = trackDurationSec.coerceAtLeast(MIN_TRIM_DURATION_SEC)
        val rawStart = requestedStartSec.coerceIn(0L, (safeTrackMax - MIN_TRIM_DURATION_SEC).coerceAtLeast(0L))
        val minEnd = (rawStart + MIN_TRIM_DURATION_SEC).coerceAtMost(safeTrackMax)
        val maxEnd = minOf(safeTrackMax, rawStart + MAX_TRIM_DURATION_SEC)
        val safeEnd = requestedEndSec.coerceIn(minEnd, maxEnd.coerceAtLeast(minEnd))
        val finalStart = if (safeEnd - rawStart > MAX_TRIM_DURATION_SEC) {
            (safeEnd - MAX_TRIM_DURATION_SEC).coerceAtLeast(0L)
        } else {
            rawStart
        }
        val duration = (safeEnd - finalStart).coerceAtLeast(MIN_TRIM_DURATION_SEC)
        return MusicTrimRange(
            startSec = finalStart,
            endSec = safeEnd,
            durationSec = duration,
            maxDurationSec = safeTrackMax,
        )
    }

    fun formatTrimRangeLabel(startSec: Long, endSec: Long): String {
        val safeStart = startSec.coerceAtLeast(0L)
        val safeEnd = endSec.coerceAtLeast(safeStart)
        val dur = (safeEnd - safeStart).coerceAtLeast(0L)
        return "${CameraRecordingHelper.formatMmSs(safeStart)} – ${CameraRecordingHelper.formatMmSs(safeEnd)} (${CameraRecordingHelper.formatMmSs(dur)})"
    }

    fun computeTrimWindowMs(
        trackDurationMs: Long,
        startSec: Long,
        endSec: Long,
    ): MusicClipWindow {
        val safeStartSec = startSec.coerceAtLeast(0L)
        val safeDurSec = (endSec - safeStartSec).coerceAtLeast(MIN_TRIM_DURATION_SEC)
        return MusicClipHelper.computeClipWindow(
            trackDurationMs = trackDurationMs,
            requestedStartSec = safeStartSec,
            requestedDurationSec = safeDurSec,
        )
    }
}

data class MusicPlaybackState(
    val activeTrackId: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val clipStartMs: Long = 0L,
    val clipEndMs: Long = 0L,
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
 * Supports playing and looping only a selected clip segment ([clipStartMs], [clipDurationMs]).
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
    private var activeClipStartMs: Long = 0L
    private var activeClipEndMs: Long = 0L
    private var activeClipRequestedDurationMs: Long = 0L
    private var currentVolume: Float = 1f
    private var useVoiceCommunicationUsage: Boolean = false

    private val _state = MutableStateFlow(MusicPlaybackState())
    val state: StateFlow<MusicPlaybackState> = _state.asStateFlow()

    /**
     * Switches playback between USAGE_VOICE_COMMUNICATION (for hardware AEC reference
     * subtraction while recording on loudspeaker) and USAGE_MEDIA (normal music playback).
     */
    fun setEchoCancellationMode(enabled: Boolean) {
        useVoiceCommunicationUsage = enabled
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        currentVolume = clamped
        mediaPlayer?.let { mp ->
            runCatching { mp.setVolume(clamped, clamped) }
        }
    }

    fun togglePlayPause(
        trackId: String,
        audioUrl: String,
        fallbackDurationSec: Long = 0L,
        clipStartMs: Long = 0L,
        clipDurationMs: Long = 0L,
        loop: Boolean = false,
    ) {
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

            val sameClip = activeClipStartMs == clipStartMs.coerceAtLeast(0L) &&
                activeClipRequestedDurationMs == clipDurationMs.coerceAtLeast(0L)
            if (current.activeTrackId == trackId && currentUrl == trimmedUrl && sameClip && mediaPlayer != null) {
                if (current.isBuffering) return
                if (current.isPlaying) {
                    pause()
                } else {
                    resume()
                }
                return
            }

            play(
                trackId = trackId,
                audioUrl = trimmedUrl,
                fallbackDurationSec = fallbackDurationSec,
                loop = loop,
                clipStartMs = clipStartMs,
                clipDurationMs = clipDurationMs,
            )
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
        clipStartMs: Long = 0L,
        clipDurationMs: Long = 0L,
    ) {
        stopInternal()
        currentUrl = audioUrl.trim()
        shouldLoop = loop
        val safeReqStartMs = clipStartMs.coerceAtLeast(0L)
        val safeReqDurMs = clipDurationMs.coerceAtLeast(0L)
        activeClipStartMs = safeReqStartMs
        activeClipRequestedDurationMs = safeReqDurMs
        activeClipEndMs = if (safeReqDurMs > 0L) safeReqStartMs + safeReqDurMs else 0L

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
            positionMs = safeReqStartMs,
            durationMs = initialDurationMs,
            clipStartMs = safeReqStartMs,
            clipEndMs = activeClipEndMs,
            error = null,
        )

        try {
            val mp = MediaPlayer()
            mediaPlayer = mp
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(
                        if (useVoiceCommunicationUsage) {
                            AudioAttributes.USAGE_VOICE_COMMUNICATION
                        } else {
                            AudioAttributes.USAGE_MEDIA
                        }
                    )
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
                    if (safeReqDurMs > 0L || safeReqStartMs > 0L) {
                        val window = MusicClipHelper.computeClipWindow(
                            trackDurationMs = resolvedDuration,
                            requestedStartSec = safeReqStartMs / 1000L,
                            requestedDurationSec = if (safeReqDurMs > 0L) safeReqDurMs / 1000L else MusicClipHelper.DEFAULT_CLIP_DURATION_SEC,
                        )
                        activeClipStartMs = window.startMs
                        activeClipEndMs = window.endMs
                    } else {
                        activeClipStartMs = 0L
                        activeClipEndMs = resolvedDuration
                    }
                    val hasCustomClip = activeClipStartMs > 0L || (activeClipEndMs in 1L until (resolvedDuration - 200L))
                    player.isLooping = shouldLoop && !hasCustomClip
                    runCatching { player.setVolume(currentVolume, currentVolume) }
                    if (activeClipStartMs > 0L) {
                        runCatching { player.seekTo(activeClipStartMs.toInt()) }
                    }
                    player.start()
                    _state.value = _state.value.copy(
                        isPlaying = true,
                        isBuffering = false,
                        positionMs = activeClipStartMs,
                        durationMs = resolvedDuration,
                        clipStartMs = activeClipStartMs,
                        clipEndMs = activeClipEndMs,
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
                    val restartPos = activeClipStartMs.coerceAtLeast(0L)
                    if (shouldLoop) {
                        runCatching {
                            player.seekTo(restartPos.toInt())
                            player.start()
                        }
                        _state.value = _state.value.copy(
                            isPlaying = true,
                            isBuffering = false,
                            positionMs = restartPos,
                            error = null,
                        )
                        startProgressLoop()
                        return@setOnCompletionListener
                    }
                    stopProgressLoop()
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        isBuffering = false,
                        positionMs = restartPos,
                    )
                    runCatching { player.seekTo(restartPos.toInt()) }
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
                val resolvedDuration = runCatching { mp.duration.toLong() }.getOrDefault(0L)
                val hasCustomClip = activeClipStartMs > 0L || (activeClipEndMs in 1L until (resolvedDuration - 200L))
                mp.isLooping = shouldLoop && !hasCustomClip
                runCatching { mp.setVolume(currentVolume, currentVolume) }
                val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L)
                if (activeClipEndMs > activeClipStartMs && (pos < activeClipStartMs || pos >= activeClipEndMs - 150L)) {
                    runCatching { mp.seekTo(activeClipStartMs.toInt()) }
                }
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
        val minBound = activeClipStartMs.coerceAtLeast(0L)
        val maxBound = if (activeClipEndMs > minBound) activeClipEndMs else if (max > 0L) max else positionMs.coerceAtLeast(0L)
        val target = positionMs.coerceIn(minBound, maxBound.coerceAtLeast(minBound))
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
        activeClipStartMs = 0L
        activeClipEndMs = 0L
        activeClipRequestedDurationMs = 0L
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching { mp.setOnPreparedListener(null) }
            runCatching { mp.setOnCompletionListener(null) }
            runCatching { mp.setOnErrorListener(null) }
            Thread {
                runCatching {
                    if (mp.isPlaying) mp.stop()
                }
                runCatching { mp.reset() }
                runCatching { mp.release() }
            }.apply {
                isDaemon = true
                name = "kabrazo-audio-release"
            }.start()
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
                    val clipStart = activeClipStartMs.coerceAtLeast(0L)
                    val clipEnd = activeClipEndMs
                    if (clipEnd > clipStart && pos >= clipEnd - 120L) {
                        if (shouldLoop) {
                            runCatching {
                                mp.seekTo(clipStart.toInt())
                                if (!mp.isPlaying) mp.start()
                            }
                            _state.value = _state.value.copy(
                                positionMs = clipStart,
                                durationMs = dur.takeIf { it > 0L } ?: _state.value.durationMs,
                            )
                        } else {
                            runCatching {
                                if (mp.isPlaying) mp.pause()
                                mp.seekTo(clipStart.toInt())
                            }
                            _state.value = _state.value.copy(
                                isPlaying = false,
                                isBuffering = false,
                                positionMs = clipStart,
                                durationMs = dur.takeIf { it > 0L } ?: _state.value.durationMs,
                            )
                            break
                        }
                    } else {
                        _state.value = _state.value.copy(
                            positionMs = pos.coerceAtLeast(0L),
                            durationMs = dur.takeIf { it > 0L } ?: _state.value.durationMs,
                        )
                    }
                    delay(if (clipEnd > clipStart) 150L else 250L)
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
