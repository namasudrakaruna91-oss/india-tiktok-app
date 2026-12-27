package com.example

import com.example.data.AudiusMusicSearchService
import com.example.data.ProfileRecord
import com.example.data.VideoRecord
import com.example.ui.util.FeedAndSocialHelpers
import com.example.ui.util.SearchEngine
import com.example.ui.util.VideoThumbnailHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KabrazoBugFixBatchTest {

    @Test
    fun audiusParserHandlesNullFieldsAndDeduplicatesTrackIds() {
        val json = """
            {
              "data": [
                {
                  "id": "t1",
                  "title": "Bihu Beat",
                  "duration": null,
                  "genre": null,
                  "is_streamable": true,
                  "user": { "name": null, "handle": "zubeen_fan" },
                  "artwork": { "480x480": null, "150x150": "https://cdn.audius.co/art.jpg" }
                },
                {
                  "id": "t1",
                  "title": "Duplicate Beat",
                  "duration": 180,
                  "is_streamable": true,
                  "user": { "name": "Dup" }
                },
                {
                  "id": null,
                  "title": "Missing Id"
                }
              ]
            }
        """.trimIndent()
        val parsed = AudiusMusicSearchService.parseResultsJson(json, languageCode = "as", languageName = "Assamese")
        assertEquals(1, parsed.size)
        val track = parsed.first()
        assertEquals("audius_t1", track.id)
        assertEquals("Bihu Beat", track.title)
        assertEquals("zubeen_fan", track.singer)
        assertEquals("https://cdn.audius.co/art.jpg", track.coverUrl)
        assertEquals(0L, track.durationSec)
        assertEquals("Music", track.category)
    }

    @Test
    fun searchEngineHandlesDuplicateProfilesWithoutCrashing() {
        val profiles = listOf(
            ProfileRecord(id = "p1", userId = "u1", username = "karuna", displayName = "Karuna"),
            ProfileRecord(id = "p2", userId = "u1", username = "KARUNA", displayName = "Karuna Official"),
        )
        val results = SearchEngine.search(rawQuery = "karuna", videos = emptyList(), profiles = profiles)
        assertEquals(1, results.creators.size)
        assertEquals("Karuna Official", results.creators.first().displayName)
    }

    @Test
    fun optimisticLikeCountsUpdateImmediately() {
        val videos = listOf(VideoRecord(id = "v1", status = "approved", likesCount = 4L))
        val liked = FeedAndSocialHelpers.applySessionLikeCounts(videos, mapOf("v1" to (true to 5L)))
        assertEquals(5L, liked.first().likesCount)
        val unliked = FeedAndSocialHelpers.applySessionLikeCounts(liked, mapOf("v1" to (false to 4L)))
        assertEquals(4L, unliked.first().likesCount)
    }

    @Test
    fun optimisticCommentDeltasPreventDoubleCounting() {
        val before = listOf(VideoRecord(id = "v1", status = "approved", commentsCount = 2L))
        val deltas = mapOf("v1" to (2L to 1L))
        assertEquals(3L, FeedAndSocialHelpers.applySessionCommentDeltas(before, deltas).first().commentsCount)

        val afterFirestoreSync = listOf(VideoRecord(id = "v1", status = "approved", commentsCount = 3L))
        assertEquals(3L, FeedAndSocialHelpers.applySessionCommentDeltas(afterFirestoreSync, deltas).first().commentsCount)
    }

    @Test
    fun isOwnVideoMatchesUidAndLegacyUsernameFallback() {
        val mineByUid = VideoRecord(id = "v1", userId = "uid_me", creatorUsername = "someone")
        val mineLegacy = VideoRecord(id = "v2", userId = "", creatorUsername = "Karuna")
        val other = VideoRecord(id = "v3", userId = "uid_other", creatorUsername = "karuna")

        assertTrue(FeedAndSocialHelpers.isOwnVideo(mineByUid, "uid_me", "karuna"))
        assertTrue(FeedAndSocialHelpers.isOwnVideo(mineLegacy, "uid_me", "karuna"))
        assertFalse(FeedAndSocialHelpers.isOwnVideo(other, "uid_me", "karuna"))
    }

    @Test
    fun cloudinaryThumbnailDerivationCoversNewAndLegacyUrls() {
        val mp4Url = "https://res.cloudinary.com/qjgj6a3a/video/upload/v1700000000/kabrazo/clip.mp4"
        assertEquals(
            "https://res.cloudinary.com/qjgj6a3a/video/upload/so_0/v1700000000/kabrazo/clip.jpg",
            VideoThumbnailHelper.deriveCloudinaryThumbnailUrl(mp4Url),
        )
        val movWithQuery = "https://res.cloudinary.com/qjgj6a3a/video/upload/v123/test.mov?foo=bar"
        assertEquals(
            "https://res.cloudinary.com/qjgj6a3a/video/upload/so_0/v123/test.jpg",
            VideoThumbnailHelper.deriveCloudinaryThumbnailUrl(movWithQuery),
        )
        assertEquals("", VideoThumbnailHelper.deriveCloudinaryThumbnailUrl("https://example.com/video.mp4"))

        val video = VideoRecord(id = "v1", videoUrl = mp4Url, thumbnailUrl = "")
        assertEquals(
            "https://res.cloudinary.com/qjgj6a3a/video/upload/so_0/v1700000000/kabrazo/clip.jpg",
            VideoThumbnailHelper.resolveBestThumbnailUrl(video),
        )
    }

    @Test
    fun autoAdvancePositionFallbackRespectsGuards() {
        assertTrue(
            FeedAndSocialHelpers.shouldAutoAdvanceAtPosition(
                autoScrollEnabled = true,
                canAutoAdvance = true,
                isActive = true,
                isPrepared = true,
                positionMs = 9800L,
                durationMs = 10000L,
                alreadyFired = false,
            )
        )
        assertFalse(
            FeedAndSocialHelpers.shouldAutoAdvanceAtPosition(
                autoScrollEnabled = true,
                canAutoAdvance = true,
                isActive = true,
                isPrepared = true,
                positionMs = 9800L,
                durationMs = 10000L,
                alreadyFired = true,
            )
        )
        assertFalse(
            FeedAndSocialHelpers.shouldAutoAdvanceAtPosition(
                autoScrollEnabled = false,
                canAutoAdvance = true,
                isActive = true,
                isPrepared = true,
                positionMs = 9800L,
                durationMs = 10000L,
                alreadyFired = false,
            )
        )
        assertFalse(
            FeedAndSocialHelpers.shouldAutoAdvanceAtPosition(
                autoScrollEnabled = true,
                canAutoAdvance = true,
                isActive = false,
                isPrepared = true,
                positionMs = 9800L,
                durationMs = 10000L,
                alreadyFired = false,
            )
        )
        assertFalse(
            FeedAndSocialHelpers.shouldAutoAdvanceAtPosition(
                autoScrollEnabled = true,
                canAutoAdvance = true,
                isActive = true,
                isPrepared = true,
                positionMs = 300L,
                durationMs = 400L,
                alreadyFired = false,
            )
        )
    }
}
