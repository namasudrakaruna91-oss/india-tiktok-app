package com.example.ui.util

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Lightweight, permission-free interaction sound effects manager.
 * Respects both the in-app Sound toggle and the device ringer mode,
 * and safely no-ops on environments without audio hardware (e.g., JVM tests).
 */
class SoundEffectsManager(context: Context) {
    private val audioManager: AudioManager? =
        runCatching { context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }.getOrNull()

    private var toneGenerator: ToneGenerator? = null

    @Volatile
    private var soundEnabled: Boolean = false

    fun setSoundEnabled(enabled: Boolean) {
        soundEnabled = enabled
    }

    fun isSoundEnabled(): Boolean = soundEnabled

    private fun canPlay(): Boolean {
        if (!soundEnabled) return false
        val am = audioManager ?: return false
        return runCatching { am.ringerMode == AudioManager.RINGER_MODE_NORMAL }.getOrDefault(false)
    }

    private fun ensureGenerator(): ToneGenerator? {
        if (toneGenerator == null) {
            toneGenerator = runCatching {
                ToneGenerator(AudioManager.STREAM_MUSIC, 35)
            }.getOrNull()
        }
        return toneGenerator
    }

    private fun playTone(tone: Int, durationMs: Int): Boolean {
        if (!canPlay()) return false
        return runCatching {
            ensureGenerator()?.startTone(tone, durationMs) ?: false
        }.getOrDefault(false)
    }

    fun playLike(): Boolean = playTone(ToneGenerator.TONE_PROP_BEEP, 55)

    fun playComment(): Boolean = playTone(ToneGenerator.TONE_PROP_ACK, 85)

    fun playSave(): Boolean = playTone(ToneGenerator.TONE_PROP_BEEP2, 65)

    fun playShare(): Boolean = playTone(ToneGenerator.TONE_SUP_PIP, 55)

    fun playTap(): Boolean = playTone(ToneGenerator.TONE_DTMF_0, 35)

    fun release() {
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }
}
