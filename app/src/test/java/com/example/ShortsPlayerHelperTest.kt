package com.example

import com.example.data.MusicTrackRecord
import com.example.data.VideoRecord
import com.example.ui.util.ShortsPlayerHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortsPlayerHelperTest {

    @Test
    fun formatSpeedLabel_formatsStandardAndEdgeValues() {
        assertEquals("0.5x", ShortsPlayerHelper.formatSpeedLabel(0.5f))
        assertEquals("1x", ShortsPlayerHelper.formatSpeedLabel(1.0f))
        assertEquals("1.25x", ShortsPlayerHelper.formatSpeedLabel(1.25f))
        assertEquals("1.5x", ShortsPlayerHelper.formatSpeedLabel(1.5f))
        assertEquals("2x", ShortsPlayerHelper.formatSpeedLabel(2.0f))
        assertEquals("0.5x", ShortsPlayerHelper.formatSpeedLabel(0.1f))
        assertEquals("2x", ShortsPlayerHelper.formatSpeedLabel(5.0f))
        assertEquals("1x", ShortsPlayerHelper.formatSpeedLabel(Float.NaN))
    }

    @Test
    fun nextPlaybackSpeed_cyclesAllSpeedsAndWrapsAround() {
        assertEquals(1.0f, ShortsPlayerHelper.nextPlaybackSpeed(0.5f), 0.001f)
        assertEquals(1.25f, ShortsPlayerHelper.nextPlaybackSpeed(1.0f), 0.001f)
        assertEquals(1.5f, ShortsPlayerHelper.nextPlaybackSpeed(1.25f), 0.001f)
        assertEquals(2.0f, ShortsPlayerHelper.nextPlaybackSpeed(1.5f), 0.001f)
        assertEquals(0.5f, ShortsPlayerHelper.nextPlaybackSpeed(2.0f), 0.001f)
        assertEquals(0.5f, ShortsPlayerHelper.nextPlaybackSpeed(0.99f), 0.001f)
    }

    @Test
    fun resolveEffectiveSpeed_prefersHoldFastForwardOverSelectedSpeed() {
        assertEquals(2.0f, ShortsPlayerHelper.resolveEffectiveSpeed(0.5f, isHoldFastForward = true), 0.001f)
        assertEquals(2.0f, ShortsPlayerHelper.resolveEffectiveSpeed(1.0f, isHoldFastForward = true), 0.001f)
        assertEquals(1.25f, ShortsPlayerHelper.resolveEffectiveSpeed(1.25f, isHoldFastForward = false), 0.001f)
    }

    @Test
    fun shouldLikeOnDoubleTap_likesOnlyWhenNotAlreadyLiked() {
        assertTrue(ShortsPlayerHelper.shouldLikeOnDoubleTap(alreadyLiked = false))
        assertFalse(ShortsPlayerHelper.shouldLikeOnDoubleTap(alreadyLiked = true))
    }

    @Test
    fun computeSeekTargetMs_clampsBoundsAndHandlesInvalidDuration() {
        assertEquals(0L, ShortsPlayerHelper.computeSeekTargetMs(0.5f, 0L))
        assertEquals(0L, ShortsPlayerHelper.computeSeekTargetMs(-0.25f, 120_000L))
        assertEquals(0L, ShortsPlayerHelper.computeSeekTargetMs(Float.NaN, 120_000L))
        assertEquals(30_000L, ShortsPlayerHelper.computeSeekTargetMs(0.25f, 120_000L))
        assertEquals(120_000L, ShortsPlayerHelper.computeSeekTargetMs(1.0f, 120_000L))
        assertEquals(120_000L, ShortsPlayerHelper.computeSeekTargetMs(1.4f, 120_000L))
    }

    @Test
    fun formatSeekTimestamp_formatsMmSsCorrectly() {
        assertEquals("00:00 / 00:00", ShortsPlayerHelper.formatSeekTimestamp(0L, 0L))
        assertEquals("00:42 / 02:00", ShortsPlayerHelper.formatSeekTimestamp(42_000L, 120_000L))
        assertEquals("02:00 / 02:00", ShortsPlayerHelper.formatSeekTimestamp(180_000L, 120_000L))
        assertEquals("00:00 / 01:05", ShortsPlayerHelper.formatSeekTimestamp(-5_000L, 65_000L))
    }

    @Test
    fun resolveMaxCaptionLines_expandsAndRespectsCompactHeight() {
        assertEquals(Int.MAX_VALUE, ShortsPlayerHelper.resolveMaxCaptionLines(isExpanded = true, isCompactHeight = true))
        assertEquals(Int.MAX_VALUE, ShortsPlayerHelper.resolveMaxCaptionLines(isExpanded = true, isCompactHeight = false))
        assertEquals(2, ShortsPlayerHelper.resolveMaxCaptionLines(isExpanded = false, isCompactHeight = true))
        assertEquals(3, ShortsPlayerHelper.resolveMaxCaptionLines(isExpanded = false, isCompactHeight = false))
    }

    @Test
    fun canReuseVideoSound_andBuildReusableTrack_handlesLibraryAndDirectUrls() {
        val silentVideo = VideoRecord(id = "v_silent")
        assertFalse(ShortsPlayerHelper.canReuseVideoSound(silentVideo))
        assertNull(ShortsPlayerHelper.buildReusableMusicTrack(silentVideo, emptyList()))

        val libraryTrack = MusicTrackRecord(
            id = "m_1",
            title = "Bihu Beats",
            singer = "Assam Crew",
            durationSec = 120L,
            audioUrl = "https://cdn.example.com/bihu.mp3",
        )
        val matchedVideo = VideoRecord(
            id = "v_lib",
            musicId = "m_1",
            songTitle = "Bihu Beats",
            musicClipStartSec = 15L,
            musicClipDurationSec = 45L,
        )
        assertTrue(ShortsPlayerHelper.canReuseVideoSound(matchedVideo))
        val resolvedFromLib = ShortsPlayerHelper.buildReusableMusicTrack(matchedVideo, listOf(libraryTrack))
        assertNotNull(resolvedFromLib)
        assertEquals("m_1", resolvedFromLib?.id)
        assertEquals("https://cdn.example.com/bihu.mp3", resolvedFromLib?.audioUrl)
        assertEquals(15L, resolvedFromLib?.clipStartSec)
        assertEquals(45L, resolvedFromLib?.clipDurationSec)

        val directUrlVideo = VideoRecord(
            id = "v_direct",
            creatorUsername = "kabrazo_creator",
            songTitle = "Brahmaputra Dusk",
            singerName = "Indie Artist",
            musicPreviewUrl = "https://stream.example.com/track.mp3",
            musicClipStartSec = 10L,
            musicClipDurationSec = 90L,
            musicVolumePct = 80,
            originalAudioVolumePct = 40,
        )
        val resolvedDirect = ShortsPlayerHelper.buildReusableMusicTrack(directUrlVideo, emptyList())
        assertNotNull(resolvedDirect)
        assertEquals("sound_v_direct", resolvedDirect?.id)
        assertEquals("Brahmaputra Dusk", resolvedDirect?.title)
        assertEquals("Indie Artist", resolvedDirect?.singer)
        assertEquals("https://stream.example.com/track.mp3", resolvedDirect?.audioUrl)
        assertEquals(10L, resolvedDirect?.clipStartSec)
        assertEquals(90L, resolvedDirect?.clipDurationSec)
        assertEquals(80, resolvedDirect?.musicVolumePct)
        assertEquals(40, resolvedDirect?.originalAudioVolumePct)
    }
}
