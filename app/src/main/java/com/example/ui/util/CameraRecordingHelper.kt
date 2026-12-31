package com.example.ui.util

import java.util.Locale

enum class CameraRecordingPhase {
    IDLE,
    RECORDING,
    PAUSED,
    PREVIEW,
}

/**
 * Pure helper for 3-minute (180s) in-app camera recording, MM:SS timer formatting,
 * pause/resume elapsed duration math, auto-stop enforcement, and audio mix volumes.
 */
object CameraRecordingHelper {
    const val MAX_RECORDING_DURATION_SEC: Long = 180L
    const val MAX_RECORDING_DURATION_MS: Long = MAX_RECORDING_DURATION_SEC * 1000L
    const val MIN_VALID_RECORDING_BYTES: Long = 1L
    const val DEFAULT_VOLUME_PCT: Int = 100

    /** Formats seconds in strict MM:SS format (e.g. 0 -> "00:00", 65 -> "01:05", 180 -> "03:00"). */
    fun formatMmSs(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val mins = safe / 60L
        val secs = safe % 60L
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    /** Formats milliseconds in strict MM:SS format. */
    fun formatMmSsMs(millis: Long): String = formatMmSs(millis.coerceAtLeast(0L) / 1000L)

    /**
     * Computes active recording elapsed milliseconds, excluding paused intervals.
     * When [isPaused] is true, returns [accumulatedMs] without advancing.
     */
    fun computeElapsedMs(
        accumulatedMs: Long,
        segmentStartedAtMs: Long,
        nowMs: Long,
        isPaused: Boolean,
    ): Long {
        val base = accumulatedMs.coerceAtLeast(0L)
        if (isPaused || segmentStartedAtMs <= 0L) return base
        val delta = (nowMs - segmentStartedAtMs).coerceAtLeast(0L)
        return (base + delta).coerceAtMost(MAX_RECORDING_DURATION_MS)
    }

    /** Computes whole elapsed seconds capped at [maxSec]. */
    fun computeElapsedSec(
        accumulatedMs: Long,
        segmentStartedAtMs: Long,
        nowMs: Long,
        isPaused: Boolean,
        maxSec: Long = MAX_RECORDING_DURATION_SEC,
    ): Long {
        val ms = computeElapsedMs(accumulatedMs, segmentStartedAtMs, nowMs, isPaused)
        return (ms / 1000L).coerceIn(0L, maxSec.coerceAtLeast(1L))
    }

    /** Returns true when recording must automatically stop at the 180-second (3-minute) cap. */
    fun shouldAutoStop(
        elapsedSec: Long,
        maxSec: Long = MAX_RECORDING_DURATION_SEC,
    ): Boolean = elapsedSec >= maxSec.coerceAtLeast(1L)

    /** Normalized 0f..1f progress bar fraction for the recording timeline. */
    fun computeRecordingProgress(
        elapsedSec: Long,
        maxSec: Long = MAX_RECORDING_DURATION_SEC,
    ): Float {
        val safeMax = maxSec.coerceAtLeast(1L)
        return (elapsedSec.coerceAtLeast(0L).toFloat() / safeMax.toFloat()).coerceIn(0f, 1f)
    }

    fun clampVolumePct(volumePct: Int): Int = volumePct.coerceIn(0, 100)

    fun volumePctToFloat(volumePct: Int): Float = clampVolumePct(volumePct) / 100f

    fun isDurationAllowed(durationSec: Long): Boolean =
        durationSec in 0L..MAX_RECORDING_DURATION_SEC

    /**
     * Enables Android's Acoustic Echo Cancellation (AEC) audio path only when recording
     * with selected music over the device loudspeaker. With headphones/Bluetooth headsets
     * or when no music is selected, standard MIC + USAGE_MEDIA keeps full audio quality.
     */
    fun shouldUseEchoCancellation(
        hasSelectedMusic: Boolean,
        hasHeadsetConnected: Boolean,
    ): Boolean = hasSelectedMusic && !hasHeadsetConnected
}
