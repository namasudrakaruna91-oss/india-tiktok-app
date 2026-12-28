package com.example

import com.example.data.MusicTrackRecord
import com.example.data.VideoRecord
import com.example.data.isPermissionDeniedError
import com.example.data.writeVideoWithClipFallback
import com.example.ui.util.FeedAndSocialHelpers
import com.example.ui.util.MusicClipHelper
import com.example.ui.util.VideoThumbnailHelper
import com.google.firebase.Timestamp
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class MusicClipAndThumbnailTest {

    @Test
    fun clipWindowSupports15s30s60s120sAndPreservesStartOnShortPreview() {
        assertEquals(listOf(15L, 30L, 60L, 120L), MusicClipHelper.CLIP_DURATION_OPTIONS_SEC)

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

        // 240s song, 120s clip requesting start past maxStartSec (150s > 120s)
        val w120Clamped = MusicClipHelper.computeClipWindow(
            trackDurationMs = 240_000L,
            requestedStartSec = 150L,
            requestedDurationSec = 120L,
        )
        assertEquals(120_000L, w120Clamped.startMs)
        assertEquals(120_000L, w120Clamped.durationMs)
        assertEquals(240_000L, w120Clamped.endMs)
        assertEquals(120L, w120Clamped.maxStartSec)
        assertTrue(w120Clamped.isTrimmed)

        // ~29s iTunes preview stream requesting 60s video clip starting at 5s:
        // keeps start at 5s and plays through 29s so looping fills the full 60s video.
        val wShortPreview = MusicClipHelper.computeClipWindow(
            trackDurationMs = 29_000L,
            requestedStartSec = 5L,
            requestedDurationSec = 60L,
        )
        assertEquals(5_000L, wShortPreview.startMs)
        assertEquals(24_000L, wShortPreview.durationMs)
        assertEquals(29_000L, wShortPreview.endMs)
        assertEquals(26L, wShortPreview.maxStartSec)
        assertTrue(wShortPreview.isTrimmed)

        // ~29s preview with requested start beyond preview length (e.g. 90s) wraps cleanly to 0s
        val wBeyondPreview = MusicClipHelper.computeClipWindow(
            trackDurationMs = 29_000L,
            requestedStartSec = 90L,
            requestedDurationSec = 120L,
        )
        assertEquals(0L, wBeyondPreview.startMs)
        assertEquals(29_000L, wBeyondPreview.durationMs)
        assertEquals(29_000L, wBeyondPreview.endMs)
    }

    @Test
    fun clipWindowAndLabelsShowClipTimingAndClipDurationNotFullSongLength() {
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

        assertEquals("Clip: 0:05 to 0:35", MusicClipHelper.formatClipTiming(5L, 30L))
        assertEquals("Clip: 0:10 to 2:10", MusicClipHelper.formatClipTiming(10L, 120L))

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

    @Test
    fun uploadRetriesWithoutClipFieldsOnPermissionDenied() = runTest {
        val basePayload = mapOf<String, Any>("userId" to "u1", "caption" to "Hello")
        val fullPayload = basePayload + mapOf(
            "musicClipStartSec" to 5L,
            "musicClipDurationSec" to 30L,
        )

        assertTrue(isPermissionDeniedError(RuntimeException("PERMISSION_DENIED: Missing or insufficient permissions.")))
        assertFalse(isPermissionDeniedError(IOException("network down")))

        val attempts = mutableListOf<Map<String, Any>>()
        val savedWithClip = writeVideoWithClipFallback(
            fullPayload = fullPayload,
            basePayload = basePayload,
            writePayload = { data ->
                attempts.add(data)
                if (data.containsKey("musicClipStartSec")) {
                    throw RuntimeException("PERMISSION_DENIED: Missing or insufficient permissions.")
                }
            },
        )
        assertFalse(savedWithClip)
        assertEquals(2, attempts.size)
        assertTrue(attempts[0].containsKey("musicClipStartSec"))
        assertFalse(attempts[1].containsKey("musicClipStartSec"))
        assertFalse(attempts[1].containsKey("musicClipDurationSec"))

        // Non-permission errors must NOT retry silently
        var ioFailed = false
        try {
            writeVideoWithClipFallback(
                fullPayload = fullPayload,
                basePayload = basePayload,
                writePayload = { throw IOException("timeout") },
            )
        } catch (_: IOException) {
            ioFailed = true
        }
        assertTrue(ioFailed)
    }

    @Test
    fun mergeForYouFeedShowsOwnPendingUploadImmediatelyAndExcludesRemoved() {
        val approvedOther = VideoRecord(
            id = "v_other_approved",
            userId = "u2",
            status = "approved",
            caption = "Other approved",
            createdAt = Timestamp(100L, 0),
        )
        val ownPendingNew = VideoRecord(
            id = "v_my_pending",
            userId = "u1",
            status = "pending",
            caption = "My fresh upload",
            createdAt = Timestamp(200L, 0),
        )
        val ownRemoved = VideoRecord(
            id = "v_my_removed",
            userId = "u1",
            status = "removed",
            caption = "Deleted video",
            createdAt = Timestamp(300L, 0),
        )
        val ownDuplicateInBothApproved = VideoRecord(
            id = "v_both",
            userId = "u1",
            status = "approved",
            caption = "Approved copy",
            createdAt = Timestamp(150L, 0),
        )
        val ownDuplicateInBothPending = ownDuplicateInBothApproved.copy(status = "pending", caption = "Pending copy")

        val merged = FeedAndSocialHelpers.mergeForYouFeed(
            approvedVideos = listOf(approvedOther, ownDuplicateInBothApproved),
            myVideos = listOf(ownPendingNew, ownRemoved, ownDuplicateInBothPending),
            currentUserId = "u1",
        )
        assertEquals(listOf("v_my_pending", "v_both", "v_other_approved"), merged.map { it.id })
        assertEquals("approved", merged.first { it.id == "v_both" }.status)
    }

    @Test
    fun mergeWithRecentUploadsShowsNewUploadImmediatelyAndPrefersRemoteDoc() {
        val remoteOld = VideoRecord(
            id = "v_old",
            userId = "u1",
            status = "approved",
            createdAt = Timestamp(100L, 0),
        )
        val remoteUpdated = VideoRecord(
            id = "v_new",
            userId = "u1",
            status = "approved",
            caption = "Confirmed by Firestore",
            createdAt = Timestamp(200L, 0),
        )
        val localPending = remoteUpdated.copy(status = "pending", caption = "Optimistic local copy")
        val localNotYetSynced = VideoRecord(
            id = "v_fresh",
            userId = "u1",
            status = "pending",
            caption = "Just uploaded",
            createdAt = Timestamp(300L, 0),
        )

        val merged = FeedAndSocialHelpers.mergeWithRecentUploads(
            remoteVideos = listOf(remoteOld, remoteUpdated),
            recentUploads = listOf(localPending, localNotYetSynced),
        )
        assertEquals(listOf("v_fresh", "v_new", "v_old"), merged.map { it.id })
        assertEquals("approved", merged.first { it.id == "v_new" }.status)
        assertEquals("Confirmed by Firestore", merged.first { it.id == "v_new" }.caption)

        // Feed also shows v_fresh immediately with zero demo videos
        val feed = FeedAndSocialHelpers.mergeForYouFeed(
            approvedVideos = listOf(remoteOld, remoteUpdated),
            myVideos = merged,
            currentUserId = "u1",
        )
        assertEquals(listOf("v_fresh", "v_new", "v_old"), feed.map { it.id })
    }

    @Test
    fun moderationQueueSortsPendingVideosFirstNewestFirst() {
        val approved = VideoRecord(id = "a1", status = "approved", createdAt = Timestamp(500L, 0))
        val pendingOlder = VideoRecord(id = "p1", status = "pending", createdAt = Timestamp(100L, 0))
        val pendingNewer = VideoRecord(id = "p2", status = "pending", createdAt = Timestamp(300L, 0))
        val rejected = VideoRecord(id = "r1", status = "rejected", createdAt = Timestamp(400L, 0))
        val removed = VideoRecord(id = "x1", status = "removed", createdAt = Timestamp(600L, 0))

        val sorted = FeedAndSocialHelpers.sortModerationVideosPendingFirst(
            listOf(approved, removed, pendingOlder, rejected, pendingNewer)
        )
        assertEquals(listOf("p2", "p1", "a1", "r1", "x1"), sorted.map { it.id })
    }
}
