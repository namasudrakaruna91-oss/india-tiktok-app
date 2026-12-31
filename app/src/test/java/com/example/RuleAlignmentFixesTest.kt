package com.example

import com.example.data.IndiaTikTokRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleAlignmentFixesTest {

    @Test
    fun `video songTitle and singerName respect firestore rule max lengths`() {
        val longTitle = "A".repeat(160)
        val longSinger = "B".repeat(120)
        assertEquals(120, IndiaTikTokRepository.sanitizeVideoSongTitle(longTitle)?.length)
        assertEquals(100, IndiaTikTokRepository.sanitizeVideoSingerName(longSinger)?.length)
        assertNull(IndiaTikTokRepository.sanitizeVideoSongTitle("   "))
        assertNull(IndiaTikTokRepository.sanitizeVideoSingerName(""))
        assertEquals("Bihu Beat", IndiaTikTokRepository.sanitizeVideoSongTitle("  Bihu Beat  "))
        assertEquals("Assam Folk", IndiaTikTokRepository.sanitizeVideoSingerName("  Assam Folk  "))
    }

    @Test
    fun `music track metadata enforces 120 title 100 singer and 600s max duration`() {
        val okExact = IndiaTikTokRepository.validateMusicTrackMetadata(
            title = "T".repeat(120),
            singer = "S".repeat(100),
            durationSec = 600L,
        )
        assertTrue(okExact.isSuccess)
        assertEquals(600L, okExact.getOrThrow().third)

        val okZero = IndiaTikTokRepository.validateMusicTrackMetadata(
            title = "Valid",
            singer = "Artist",
            durationSec = 0L,
        )
        assertTrue(okZero.isSuccess)

        val badTitle = IndiaTikTokRepository.validateMusicTrackMetadata(
            title = "T".repeat(121),
            singer = "Artist",
            durationSec = 180L,
        )
        assertTrue(badTitle.isFailure)

        val badSinger = IndiaTikTokRepository.validateMusicTrackMetadata(
            title = "Valid",
            singer = "S".repeat(101),
            durationSec = 180L,
        )
        assertTrue(badSinger.isFailure)

        val overTenMin = IndiaTikTokRepository.validateMusicTrackMetadata(
            title = "Valid",
            singer = "Artist",
            durationSec = 601L,
        )
        assertTrue(overTenMin.isFailure)

        val sixtyMin = IndiaTikTokRepository.validateMusicTrackMetadata(
            title = "Valid",
            singer = "Artist",
            durationSec = 3600L,
        )
        assertTrue(sixtyMin.isFailure)

        val negativeDur = IndiaTikTokRepository.validateMusicTrackMetadata(
            title = "Valid",
            singer = "Artist",
            durationSec = -1L,
        )
        assertTrue(negativeDur.isFailure)
    }

    @Test
    fun `safeDecrementedCount never drops commentsCount below zero`() {
        assertEquals(4L, IndiaTikTokRepository.safeDecrementedCount(5L))
        assertEquals(0L, IndiaTikTokRepository.safeDecrementedCount(1L))
        assertNull(IndiaTikTokRepository.safeDecrementedCount(0L))
        assertNull(IndiaTikTokRepository.safeDecrementedCount(-2L))
    }

    @Test
    fun `video upload duration limit enforces max 180 seconds (3 minutes)`() {
        assertEquals(180L, com.example.data.FirebaseStorageHelper.MAX_VIDEO_DURATION_SEC)
        assertTrue(com.example.data.FirebaseStorageHelper.validateVideoDuration(0L).isSuccess)
        assertTrue(com.example.data.FirebaseStorageHelper.validateVideoDuration(59L).isSuccess)
        assertTrue(com.example.data.FirebaseStorageHelper.validateVideoDuration(120L).isSuccess)
        assertTrue(com.example.data.FirebaseStorageHelper.validateVideoDuration(180L).isSuccess)

        val oneEightyOne = com.example.data.FirebaseStorageHelper.validateVideoDuration(181L)
        assertTrue(oneEightyOne.isFailure)
        assertTrue(oneEightyOne.exceptionOrNull()?.message.orEmpty().contains("180"))
        assertTrue(oneEightyOne.exceptionOrNull()?.message.orEmpty().contains("trim", ignoreCase = true))

        val oldSixHundred = com.example.data.FirebaseStorageHelper.validateVideoDuration(600L)
        assertTrue(oldSixHundred.isFailure)

        val negative = com.example.data.FirebaseStorageHelper.validateVideoDuration(-5L)
        assertTrue(negative.isFailure)
    }
}
