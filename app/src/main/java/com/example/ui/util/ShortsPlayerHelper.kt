package com.example.ui.util

import android.media.MediaPlayer
import android.os.Build
import com.example.data.MusicTrackRecord
import com.example.data.VideoRecord
import java.util.Locale
import kotlin.math.abs

/**
 * Pure, unit-testable helpers for YouTube Shorts-style player interactions in KABRAZO:
 * double-tap like, press-and-hold 2x fast-forward, playback speed cycling, interactive
 * timeline scrubbing, expandable captions, and "Use this sound" track resolution.
 */
object ShortsPlayerHelper {

    val PLAYBACK_SPEEDS: List<Float> = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)
    const val DEFAULT_SPEED: Float = 1.0f
    const val HOLD_FAST_FORWARD_SPEED: Float = 2.0f

    fun normalizeSpeed(speed: Float): Float {
        if (speed.isNaN() || speed.isInfinite()) return DEFAULT_SPEED
        return speed.coerceIn(PLAYBACK_SPEEDS.first(), PLAYBACK_SPEEDS.last())
    }

    fun formatSpeedLabel(speed: Float): String {
        val safe = normalizeSpeed(speed)
        return if (abs(safe - safe.toInt()) < 0.01f) {
            "${safe.toInt()}x"
        } else {
            val formatted = String.format(Locale.US, "%.2f", safe).trimEnd('0').trimEnd('.')
            "${formatted}x"
        }
    }

    fun nextPlaybackSpeed(current: Float): Float {
        val idx = PLAYBACK_SPEEDS.indexOfFirst { abs(it - current) < 0.001f }
        return if (idx < 0 || idx == PLAYBACK_SPEEDS.lastIndex) {
            PLAYBACK_SPEEDS.first()
        } else {
            PLAYBACK_SPEEDS[idx + 1]
        }
    }

    fun resolveEffectiveSpeed(selectedSpeed: Float, isHoldFastForward: Boolean): Float {
        return if (isHoldFastForward) {
            HOLD_FAST_FORWARD_SPEED
        } else {
            normalizeSpeed(selectedSpeed)
        }
    }

    /**
     * Like YouTube Shorts, double-tapping a video likes it if it isn't liked yet,
     * and never accidentally unlikes an already-liked video.
     */
    fun shouldLikeOnDoubleTap(alreadyLiked: Boolean): Boolean = !alreadyLiked

    fun computeSeekTargetMs(fraction: Float, durationMs: Long): Long {
        if (durationMs <= 0L || fraction.isNaN() || fraction.isInfinite()) return 0L
        return (durationMs * fraction.coerceIn(0f, 1f)).toLong().coerceIn(0L, durationMs)
    }

    fun formatDurationMmSs(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }

    fun formatSeekTimestamp(positionMs: Long, durationMs: Long): String {
        val safeDur = durationMs.coerceAtLeast(0L)
        val safePos = positionMs.coerceIn(0L, if (safeDur > 0L) safeDur else positionMs.coerceAtLeast(0L))
        return "${formatDurationMmSs(safePos)} / ${formatDurationMmSs(safeDur)}"
    }

    fun resolveMaxCaptionLines(isExpanded: Boolean, isCompactHeight: Boolean): Int {
        return when {
            isExpanded -> Int.MAX_VALUE
            isCompactHeight -> 2
            else -> 3
        }
    }

    fun canReuseVideoSound(video: VideoRecord): Boolean {
        return video.musicId.isNotBlank() ||
            video.musicPreviewUrl.isNotBlank() ||
            video.songTitle.isNotBlank()
    }

    fun buildReusableMusicTrack(
        video: VideoRecord,
        libraryTracks: List<MusicTrackRecord>,
    ): MusicTrackRecord? {
        if (!canReuseVideoSound(video)) return null
        val matched = if (video.musicId.isNotBlank()) {
            libraryTracks.firstOrNull { it.id == video.musicId }
        } else {
            null
        }
        if (matched != null) {
            return matched.copy(
                clipStartSec = if (video.musicClipStartSec > 0L) video.musicClipStartSec else matched.clipStartSec,
                clipDurationSec = if (video.musicClipDurationSec > 0L) video.musicClipDurationSec else matched.clipDurationSec,
                audioUrl = matched.audioUrl.ifBlank { video.musicPreviewUrl },
            )
        }
        val audioUrl = video.musicPreviewUrl.trim()
        val title = video.songTitle.trim().ifBlank { "Original sound" }
        val singer = video.singerName.trim().ifBlank { "@${video.creatorUsername}" }
        val clipDur = video.musicClipDurationSec.coerceAtLeast(0L)
        val fallbackDur = when {
            clipDur > 0L -> clipDur
            video.durationSec > 0L -> video.durationSec
            else -> 0L
        }
        return MusicTrackRecord(
            id = video.musicId.ifBlank { "sound_${video.id}" },
            title = title,
            singer = singer,
            durationSec = fallbackDur,
            clipStartSec = video.musicClipStartSec.coerceAtLeast(0L),
            clipDurationSec = clipDur,
            musicVolumePct = video.musicVolumePct.coerceIn(0, 100),
            originalAudioVolumePct = video.originalAudioVolumePct.coerceIn(0, 100),
            audioUrl = audioUrl,
            active = true,
        )
    }

    /**
     * Safely applies playback speed to an Android [MediaPlayer] on API 23+.
     * Note: calling [MediaPlayer.setPlaybackParams] on a paused player can implicitly resume it
     * on some Android builds, so we restore the paused state immediately when [shouldPlay] is false.
     */
    fun applyMediaPlayerSpeed(mp: MediaPlayer, speed: Float, shouldPlay: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val safeSpeed = normalizeSpeed(speed)
        runCatching {
            val currentParams = mp.playbackParams
            val updated = currentParams.setSpeed(safeSpeed)
            if (shouldPlay || mp.isPlaying) {
                mp.playbackParams = updated
                if (!shouldPlay && mp.isPlaying) {
                    mp.pause()
                }
            }
        }
    }
}
