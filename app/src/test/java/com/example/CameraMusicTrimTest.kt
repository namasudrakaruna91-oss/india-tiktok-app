package com.example

import com.example.data.AudiusMusicSearchService
import com.example.data.FirebaseStorageHelper
import com.example.data.ItunesMusicSearchService
import com.example.data.MusicTrackRecord
import com.example.data.OnlineMusicSearchCoordinator
import com.example.ui.screens.filterMusicTracks
import com.example.ui.util.CameraRecordingHelper
import com.example.ui.util.MusicTrimHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CameraMusicTrimTest {

    @Test
    fun `camera recording allows up to 180s and auto stops at 180s`() {
        assertEquals(180L, CameraRecordingHelper.MAX_RECORDING_DURATION_SEC)
        assertEquals(180_000L, CameraRecordingHelper.MAX_RECORDING_DURATION_MS)
        listOf(30L, 60L, 120L, 180L).forEach { sec ->
            assertTrue("Expected $sec s to be allowed", CameraRecordingHelper.isDurationAllowed(sec))
            assertTrue("Expected upload validation to accept $sec s", FirebaseStorageHelper.validateVideoDuration(sec).isSuccess)
        }
        assertFalse(CameraRecordingHelper.isDurationAllowed(181L))
        val overThreeMin = FirebaseStorageHelper.validateVideoDuration(181L)
        assertTrue(overThreeMin.isFailure)
        assertTrue(overThreeMin.exceptionOrNull()?.message.orEmpty().contains("180"))
        assertTrue(overThreeMin.exceptionOrNull()?.message.orEmpty().contains("trim", ignoreCase = true))

        assertFalse(CameraRecordingHelper.shouldAutoStop(30L))
        assertFalse(CameraRecordingHelper.shouldAutoStop(60L))
        assertFalse(CameraRecordingHelper.shouldAutoStop(120L))
        assertFalse(CameraRecordingHelper.shouldAutoStop(179L))
        assertTrue(CameraRecordingHelper.shouldAutoStop(180L))
        assertTrue(CameraRecordingHelper.shouldAutoStop(200L))
    }

    @Test
    fun `camera timer formats in strict MM SS up to 03 00 and excludes paused duration`() {
        assertEquals("00:00", CameraRecordingHelper.formatMmSs(0L))
        assertEquals("00:30", CameraRecordingHelper.formatMmSs(30L))
        assertEquals("01:00", CameraRecordingHelper.formatMmSs(60L))
        assertEquals("02:00", CameraRecordingHelper.formatMmSs(120L))
        assertEquals("03:00", CameraRecordingHelper.formatMmSs(180L))

        // Record 90s, pause for 45s, resume for 90s => total active is 180s (03:00)
        val afterFirst = CameraRecordingHelper.computeElapsedMs(0L, 1_000L, 91_000L, isPaused = false)
        assertEquals(90_000L, afterFirst)
        val whilePaused = CameraRecordingHelper.computeElapsedMs(afterFirst, 0L, 136_000L, isPaused = true)
        assertEquals(90_000L, whilePaused)
        val afterResume = CameraRecordingHelper.computeElapsedSec(whilePaused, 136_000L, 226_000L, isPaused = false)
        assertEquals(180L, afterResume)
        assertEquals(0.5f, CameraRecordingHelper.computeRecordingProgress(90L), 0.001f)
        assertEquals(1.0f, CameraRecordingHelper.computeRecordingProgress(180L), 0.001f)
    }

    @Test
    fun `assamese and hindi music search includes owner library songs and album matches`() {
        val ownerTracks = listOf(
            MusicTrackRecord(
                id = "owner_as_1",
                title = "Bihu Dhol Beats",
                singer = "Zubeen Garg",
                album = "Rongali Hits",
                languageCode = "as",
                languageName = "Assamese",
                category = "Folk",
                durationSec = 185L,
                audioUrl = "https://example.com/bihu.mp3",
                active = true,
            ),
            MusicTrackRecord(
                id = "owner_hi_1",
                title = "Monsoon Melody",
                singer = "Arijit Singh",
                album = "Mumbai Nights OST",
                languageCode = "hi",
                languageName = "Hindi",
                category = "Romantic",
                durationSec = 210L,
                audioUrl = "https://example.com/monsoon.mp3",
                active = true,
            ),
            MusicTrackRecord(
                id = "owner_inactive",
                title = "Hidden Track",
                singer = "Unknown",
                languageCode = "hi",
                languageName = "Hindi",
                active = false,
            ),
        )
        val onlineTracks = listOf(
            MusicTrackRecord(
                id = "itunes_999",
                title = "Assamese Bihu Song",
                singer = "Papon",
                album = "East Sounds",
                languageCode = "as",
                languageName = "Assamese · iTunes",
                durationSec = 30L,
                audioUrl = "https://audio-ssl.itunes.apple.com/preview.m4a",
                active = true,
            ),
        )

        // Assamese search merges matching Owner track ahead of online results & skips inactive/non-matching Owner tracks
        val asResults = OnlineMusicSearchCoordinator.mergeOwnerAndOnlineTracks(
            ownerTracks = ownerTracks,
            onlineTracks = onlineTracks,
            query = "Zubeen",
            languageCode = "as",
        )
        assertEquals(listOf("owner_as_1", "itunes_999"), asResults.map { it.id })

        val asOwnerOnly = OnlineMusicSearchCoordinator.mergeOwnerAndOnlineTracks(
            ownerTracks = ownerTracks,
            onlineTracks = emptyList(),
            query = "Zubeen",
            languageCode = "as",
        )
        assertEquals(listOf("owner_as_1"), asOwnerOnly.map { it.id })

        // Hindi search by album name matches Owner song
        val hiAlbumResults = OnlineMusicSearchCoordinator.mergeOwnerAndOnlineTracks(
            ownerTracks = ownerTracks,
            onlineTracks = emptyList(),
            query = "Mumbai Nights",
            languageCode = "hi",
        )
        assertEquals(listOf("owner_hi_1"), hiAlbumResults.map { it.id })

        // All Languages chip exists and returns all active songs when query empty
        assertTrue(OnlineMusicSearchCoordinator.languageChips.any { it.code == "All" && it.label == "All Languages" })
        val allMerged = OnlineMusicSearchCoordinator.mergeOwnerAndOnlineTracks(
            ownerTracks = ownerTracks,
            onlineTracks = onlineTracks,
            query = "",
            languageCode = "All",
        )
        assertEquals(3, allMerged.size)

        // filterMusicTracks handles album search and empty results cleanly
        assertEquals(1, filterMusicTracks(ownerTracks, "Rongali", "All", "All").size)
        assertTrue(filterMusicTracks(ownerTracks, "NonExistentSongXYZ", "All", "All").isEmpty())
    }

    @Test
    fun `itunes and audius parsers populate album metadata`() {
        val itunesJson = """
            {"resultCount":1,"results":[{"trackId":12345,"trackName":"Mayabini","artistName":"Zubeen Garg","collectionName":"Daag","primaryGenreName":"Assamese","trackTimeMillis":245000,"artworkUrl100":"https://is1-ssl.mzstatic.com/image/thumb/100x100bb.jpg","previewUrl":"https://audio-ssl.mzstatic.com/test.m4a"}]}
        """.trimIndent()
        val parsedItunes = ItunesMusicSearchService.parseResultsJson(itunesJson, "as", "Assamese")
        assertEquals(1, parsedItunes.size)
        assertEquals("Daag", parsedItunes[0].album)
        assertEquals(245L, parsedItunes[0].durationSec)

        val audiusJson = """
            {"data":[{"id":"aud1","title":"Kesariya Remix","album":"Brahmastra Sessions","duration":192,"genre":"Bollywood","is_streamable":true,"user":{"name":"DJ India"}}]}
        """.trimIndent()
        val parsedAudius = AudiusMusicSearchService.parseResultsJson(audiusJson, "hi", "Hindi")
        assertEquals(1, parsedAudius.size)
        assertEquals("Brahmastra Sessions", parsedAudius[0].album)
        assertEquals(192L, parsedAudius[0].durationSec)
    }

    @Test
    fun `start and end music trimming clamps bounds and computes exact playback window`() {
        val range = MusicTrimHelper.clampTrimRange(
            trackDurationSec = 240L,
            requestedStartSec = 20L,
            requestedEndSec = 75L,
        )
        assertEquals(20L, range.startSec)
        assertEquals(75L, range.endSec)
        assertEquals(55L, range.durationSec)
        assertEquals("00:20 – 01:15 (00:55)", MusicTrimHelper.formatTrimRangeLabel(range.startSec, range.endSec))

        val window = MusicTrimHelper.computeTrimWindowMs(
            trackDurationMs = 240_000L,
            startSec = 20L,
            endSec = 75L,
        )
        assertEquals(20_000L, window.startMs)
        assertEquals(75_000L, window.endMs)
        assertEquals(55_000L, window.durationMs)
        assertTrue(window.isTrimmed)

        // End cannot exceed 120s segment length or track duration
        val overMax = MusicTrimHelper.clampTrimRange(
            trackDurationSec = 300L,
            requestedStartSec = 10L,
            requestedEndSec = 260L,
        )
        assertEquals(120L, overMax.durationSec)
        assertEquals(130L, overMax.endSec)
    }

    @Test
    fun `independent music and original audio volumes clamp cleanly`() {
        assertEquals(0, CameraRecordingHelper.clampVolumePct(-20))
        assertEquals(65, CameraRecordingHelper.clampVolumePct(65))
        assertEquals(100, CameraRecordingHelper.clampVolumePct(150))
        assertEquals(0f, CameraRecordingHelper.volumePctToFloat(-10), 0.001f)
        assertEquals(0.4f, CameraRecordingHelper.volumePctToFloat(40), 0.001f)
        assertEquals(1f, CameraRecordingHelper.volumePctToFloat(120), 0.001f)
    }

    @Test
    fun `echo cancellation activates only when recording with selected music on loudspeaker`() {
        assertTrue(
            CameraRecordingHelper.shouldUseEchoCancellation(
                hasSelectedMusic = true,
                hasHeadsetConnected = false,
            )
        )
        assertFalse(
            CameraRecordingHelper.shouldUseEchoCancellation(
                hasSelectedMusic = true,
                hasHeadsetConnected = true,
            )
        )
        assertFalse(
            CameraRecordingHelper.shouldUseEchoCancellation(
                hasSelectedMusic = false,
                hasHeadsetConnected = false,
            )
        )
        assertFalse(
            CameraRecordingHelper.shouldUseEchoCancellation(
                hasSelectedMusic = false,
                hasHeadsetConnected = true,
            )
        )
    }

    @Test
    fun `online music merge prioritizes full-length Audius songs over short iTunes previews`() {
        val itunesShort = listOf(
            MusicTrackRecord(
                id = "itunes_1",
                title = "Mayabini",
                singer = "Zubeen Garg",
                durationSec = 30L,
                audioUrl = "https://audio-ssl.itunes.apple.com/1.m4a",
            ),
            MusicTrackRecord(
                id = "itunes_2",
                title = "Only Preview",
                singer = "Artist B",
                durationSec = 30L,
                audioUrl = "https://audio-ssl.itunes.apple.com/2.m4a",
            ),
        )
        val audiusFull = listOf(
            MusicTrackRecord(
                id = "audius_1",
                title = "mayabini",
                singer = "zubeen garg",
                durationSec = 240L,
                audioUrl = "https://api.audius.co/v1/tracks/1/stream?app_name=KABRAZO",
            ),
        )
        val merged = OnlineMusicSearchCoordinator.mergeOnlineTracks(itunesShort, audiusFull)
        assertEquals(listOf("audius_1", "itunes_2"), merged.map { it.id })
    }
}
