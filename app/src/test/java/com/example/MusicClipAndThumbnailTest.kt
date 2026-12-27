package com.example

import com.example.data.MusicTrackRecord
import com.example.data.VideoRecord
import com.example.ui.util.MusicClipHelper
import com.example.ui.util.VideoThumbnailHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicClipAndThumbnailTest {

    @Test
    fun clipWindowSupports15s30s60sAndClampsStartSec() {
        // 240s song, 15s clip starting at 45s
        val w15 = MusicClipHelper.computeClipWindow(
            trackDurationMs = 240_000L,
            requestedStartSec = 45L,
            requestedDurationSec = 15L,
        )
        assertEquals(45_000L, w15.startMs)
        assertEquals(15_000L, w15.durationMs)
        assertEquals(60_000L, w15.endMs)
        assertEquals(225L, w15.maxStartSec)
        assertTrue(w15.isTrimmed)

        // 240s song, 60s clip requesting start past maxStartSec (200s > 180s)
        val w60Clamped = MusicClipHelper.computeClipWindow(
            trackDurationMs = 240_000L,
            requestedStartSec = 200L,
            requestedDurationSec = 60L,
        )
        assertEquals(180_000L, w60Clamped.startMs)
        assertEquals(60_000L, w60Clamped.durationMs)
        assertEquals(240_000L, w60Clamped.endMs)
        assertEquals(180L, w60Clamped.maxStartSec)
        assertTrue(w60Clamped.isTrimmed)

        // 30s iTunes preview stream requesting 60s clip clamps cleanly to 30s starting at 0
        val wPreview = MusicClipHelper.computeClipWindow(
            trackDurationMs = 30_000L,
            requestedStartSec = 12L,
            requestedDurationSec = 60L,
        )
        assertEquals(0L, wPreview.startMs)
        assertEquals(30_000L, wPreview.durationMs)
        assertEquals(30_000L, wPreview.endMs)
        assertEquals(0L, wPreview.maxStartSec)
        assertFalse(wPreview.isTrimmed)
    }

    @Test
    fun clipWindowAndLabelsShowClipDurationNotFullSongLength() {
        val fullTrack = MusicTrackRecord(
            id = "itunes_123",
            title = "Kesariya",
            singer = "Arijit Singh",
            durationSec = 268L, // 4:28 full song length
            audioUrl = "https://audio-ssl.itunes.apple.com/preview.m4a",
        )
        assertEquals(30L, MusicClipHelper.effectiveClipDurationSec(fullTrack))
        assertEquals("30s clip", MusicClipHelper.formatSongRowClipLabel(fullTrack))
        assertFalse(MusicClipHelper.formatSongRowClipLabel(fullTrack).contains("4:28"))

        val selected15 = fullTrack.copy(clipStartSec = 10L, clipDurationSec = 15L)
        assertEquals(15L, MusicClipHelper.effectiveClipDurationSec(selected15))
        assertEquals("15s clip", MusicClipHelper.formatSongRowClipLabel(selected15))
        assertEquals("0:10–0:25 (15s)", MusicClipHelper.formatClipBadge(10L, 15L))
        assertEquals("30s clip", MusicClipHelper.formatClipBadge(0L, 30L))
    }

    @Test
    fun videoThumbnailResolverReturnsRealFrameOrEmptyNeverStockFallback() {
        val explicit = VideoRecord(
            id = "v1",
            thumbnailUrl = "https://res.cloudinary.com/demo/image/upload/v1/frame.jpg",
            videoUrl = "https://res.cloudinary.com/demo/video/upload/v1/clip.mp4",
            posterKey = "poster_mumbai",
        )
        assertEquals(
            "https://res.cloudinary.com/demo/image/upload/v1/frame.jpg",
            VideoThumbnailHelper.resolveBestThumbnailUrl(explicit),
        )

        val cloudinaryDerived = VideoRecord(
            id = "v2",
            thumbnailUrl = "",
            videoUrl = "https://res.cloudinary.com/demo/video/upload/v123/my_video.mp4",
            posterKey = "poster_assam",
        )
        assertEquals(
            "https://res.cloudinary.com/demo/video/upload/so_0/v123/my_video.jpg",
            VideoThumbnailHelper.resolveBestThumbnailUrl(cloudinaryDerived),
        )

        val nonCloudinaryNoThumb = VideoRecord(
            id = "v3",
            thumbnailUrl = "",
            videoUrl = "https://firebasestorage.googleapis.com/v0/b/demo/o/clip.mp4",
            posterKey = "poster_delhi",
        )
        assertEquals("", VideoThumbnailHelper.resolveBestThumbnailUrl(nonCloudinaryNoThumb))
    }
}
