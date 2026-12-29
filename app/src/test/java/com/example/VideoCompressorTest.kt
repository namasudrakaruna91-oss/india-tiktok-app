package com.example

import com.example.data.CloudinaryUploadHttpException
import com.example.data.CloudinaryVideoUploader
import com.example.data.extractUploadErrorCode
import com.example.ui.util.VideoCompressor
import com.example.ui.util.VideoTooBigException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoCompressorTest {

    @Test
    fun compressionTriggersStrictlyAbove90MbAndCloudinaryLimitIs100Mb() {
        val ninetyMb = 90L * 1024L * 1024L
        val hundredMb = 100L * 1024L * 1024L
        val twoHundredSixMb = 206_156_851L

        assertFalse(VideoCompressor.needsCompression(ninetyMb))
        assertTrue(VideoCompressor.needsCompression(ninetyMb + 1L))
        assertTrue(VideoCompressor.needsCompression(twoHundredSixMb))

        assertFalse(VideoCompressor.exceedsCloudinaryLimit(hundredMb))
        assertTrue(VideoCompressor.exceedsCloudinaryLimit(hundredMb + 1L))
        assertTrue(VideoCompressor.exceedsCloudinaryLimit(twoHundredSixMb))
    }

    @Test
    fun downscaleCheckUsesShortSideSoPortraitAndLandscapeBothStay720p() {
        assertTrue(VideoCompressor.shouldDownscaleTo720p(1920, 1080))
        assertTrue(VideoCompressor.shouldDownscaleTo720p(1080, 1920))
        assertTrue(VideoCompressor.shouldDownscaleTo720p(2160, 3840))
        assertFalse(VideoCompressor.shouldDownscaleTo720p(1280, 720))
        assertFalse(VideoCompressor.shouldDownscaleTo720p(720, 1280))
        assertFalse(VideoCompressor.shouldDownscaleTo720p(480, 854))
    }

    @Test
    fun targetBitrateClampsAndFitsLongVideosUnderCloudinaryLimit() {
        val shortBitrate = VideoCompressor.calculateTargetVideoBitrate(durationSec = 30L)
        assertEquals(VideoCompressor.MAX_VIDEO_BITRATE_BPS, shortBitrate)

        val threeMinBitrate = VideoCompressor.calculateTargetVideoBitrate(durationSec = 180L)
        val estimatedThreeMinBytes =
            ((threeMinBitrate.toLong() + VideoCompressor.AUDIO_BITRATE_BPS.toLong()) * 180L) / 8L
        assertTrue(estimatedThreeMinBytes < VideoCompressor.CLOUDINARY_MAX_VIDEO_BYTES)

        val tenMinBitrate = VideoCompressor.calculateTargetVideoBitrate(durationSec = 600L)
        assertTrue(tenMinBitrate >= VideoCompressor.MIN_VIDEO_BITRATE_BPS)
        assertTrue(tenMinBitrate <= VideoCompressor.MAX_VIDEO_BITRATE_BPS)
    }

    @Test
    fun sizeLimitErrorsMapToFriendlyVideoTooBigMessage() {
        val rawCloudinaryError = CloudinaryUploadHttpException(
            400,
            "File size too large. Got 206156851. Maximum is 104857600.",
        )
        assertTrue(VideoCompressor.isCloudinarySizeLimitError(rawCloudinaryError))
        assertEquals("CLOUDINARY_HTTP_400", extractUploadErrorCode(rawCloudinaryError))

        val tooBig = VideoTooBigException()
        assertEquals(VideoCompressor.VIDEO_TOO_BIG_MESSAGE, tooBig.message)
        assertEquals("VIDEO_TOO_BIG", extractUploadErrorCode(tooBig))
        assertTrue(VideoCompressor.isVideoTooBigErrorCodeOrMessage("VIDEO_TOO_BIG", ""))
        assertTrue(
            VideoCompressor.isVideoTooBigErrorCodeOrMessage(
                "CLOUDINARY_HTTP_400",
                "File size too large. Got 206156851. Maximum is 104857600.",
            )
        )
        assertFalse(VideoCompressor.isVideoTooBigErrorCodeOrMessage("NETWORK_ERROR", "Timeout"))
    }

    @Test
    fun compressedFileNameEndsWith720pMp4() {
        assertEquals("my_video_720p.mp4", VideoCompressor.buildCompressedFileName("my video.mov"))
        assertEquals("kabrazo_video_720p.mp4", VideoCompressor.buildCompressedFileName(""))
    }

    @Test
    fun uploaderDoesNotBlockOver100MbWithClientSideVideoTooBigException() = runTest {
        val tmp = File.createTempFile("oversized_test_", ".mp4")
        try {
            val res = CloudinaryVideoUploader.uploadVideoUri(
                context = null,
                localUriString = "file://${tmp.absolutePath}",
                mimeType = "video/mp4",
                fileName = "big.mp4",
                sizeBytes = 206_156_851L,
            )
            assertTrue(res.isFailure)
            assertFalse(res.exceptionOrNull() is VideoTooBigException)
            assertTrue(res.exceptionOrNull()?.message?.contains("Unexpected end of video stream") == true)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun twoHundredSixMbVideoPlanCompressesFirstAndRejectsIfStillOver100Mb() {
        val exactUserVideoBytes = 206_156_851L // From CLOUDINARY_HTTP_400 error
        val compressed62Mb = 62L * 1024L * 1024L
        val stillTooBig105Mb = 105L * 1024L * 1024L
        val normal45Mb = 45L * 1024L * 1024L

        assertEquals(com.example.ui.util.UploadSizePlan.DIRECT_UPLOAD, VideoCompressor.planUploadSize(normal45Mb))
        assertEquals(com.example.ui.util.UploadSizePlan.COMPRESS_FIRST, VideoCompressor.planUploadSize(exactUserVideoBytes))

        // Post-compression validation accepts compressed 62 MB file and rejects 105 MB or 0-byte output
        assertEquals(com.example.ui.util.UploadSizePlan.DIRECT_UPLOAD, VideoCompressor.planPostCompressionSize(compressed62Mb))
        assertEquals(com.example.ui.util.UploadSizePlan.REJECT_TOO_BIG, VideoCompressor.planPostCompressionSize(stillTooBig105Mb))
        assertEquals(com.example.ui.util.UploadSizePlan.REJECT_TOO_BIG, VideoCompressor.planPostCompressionSize(0L))

        // Unknown duration on 206 MB uses conservative bitrate below MAX_VIDEO_BITRATE_BPS
        val conservative = VideoCompressor.calculateTargetVideoBitrate(
            durationSec = 0L,
            originalSizeBytes = exactUserVideoBytes,
        )
        assertTrue(conservative < VideoCompressor.MAX_VIDEO_BITRATE_BPS)
        assertTrue(conservative >= VideoCompressor.MIN_VIDEO_BITRATE_BPS)
    }

    @Test
    fun ownerAutoApprovedUploadAppearsOnHomeImmediately() {
        val created = com.example.data.VideoRecord(
            id = "owner_206mb_compressed",
            userId = "owner_uid",
            creatorUsername = "owner",
            caption = "Compressed 720p owner upload",
            status = "approved",
            storageSynced = true,
            createdAt = com.google.firebase.Timestamp(1_700_000_000L, 0),
        )
        val outcome = com.example.data.VideoUploadOutcome(
            videoId = created.id,
            storageSynced = true,
            storageNote = "Uploaded compressed 720p video.",
            status = "approved",
            createdVideo = created,
        )
        assertEquals("approved", outcome.status)
        val feed = com.example.ui.util.FeedAndSocialHelpers.mergeForYouFeed(
            approvedVideos = emptyList(),
            myVideos = listOfNotNull(outcome.createdVideo),
            currentUserId = "owner_uid",
        )
        assertEquals(listOf("owner_206mb_compressed"), feed.map { it.id })
        assertEquals("approved", feed.first().status)
    }
}
