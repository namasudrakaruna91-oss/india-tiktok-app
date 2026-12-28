package com.example

import com.example.data.VideoRecord
import com.example.ui.components.formatCount
import com.example.ui.util.FeedAndSocialHelpers
import com.example.ui.util.VideoEngagementSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class EngagementCountSyncTest {

    @Test
    fun resolveDisplayLikesCount_neverHidesAndHealsStaleZeroWhenLiked() {
        assertEquals(0L, FeedAndSocialHelpers.resolveDisplayLikesCount(0L, isLikedByMe = false))
        assertEquals(1L, FeedAndSocialHelpers.resolveDisplayLikesCount(0L, isLikedByMe = true))
        assertEquals(1L, FeedAndSocialHelpers.resolveDisplayLikesCount(-3L, isLikedByMe = true))
        assertEquals(0L, FeedAndSocialHelpers.resolveDisplayLikesCount(-3L, isLikedByMe = false))
        assertEquals(12L, FeedAndSocialHelpers.resolveDisplayLikesCount(12L, isLikedByMe = true))
        assertEquals(12L, FeedAndSocialHelpers.resolveDisplayLikesCount(12L, isLikedByMe = false))
    }

    @Test
    fun resolveDisplayCommentsCount_neverLowerThanRealCollectionCount() {
        assertEquals(0L, FeedAndSocialHelpers.resolveDisplayCommentsCount(0L, null))
        assertEquals(0L, FeedAndSocialHelpers.resolveDisplayCommentsCount(-2L, null))
        assertEquals(3L, FeedAndSocialHelpers.resolveDisplayCommentsCount(0L, 3L))
        assertEquals(5L, FeedAndSocialHelpers.resolveDisplayCommentsCount(5L, 2L))
    }

    @Test
    fun applyServerEngagementCounts_reopenHealsLikedAndCommentCountsAndRespectsUnlike() {
        val vLikedStaleZero = VideoRecord(id = "v1", likesCount = 0L, commentsCount = 0L, status = "approved")
        val vUnlikedNow = VideoRecord(id = "v2", likesCount = 1L, commentsCount = 2L, status = "approved")
        val vFreshZero = VideoRecord(id = "v3", likesCount = 0L, commentsCount = 0L, status = "approved")

        val result = FeedAndSocialHelpers.applyServerEngagementCounts(
            videos = listOf(vLikedStaleZero, vUnlikedNow, vFreshZero),
            likedVideoIds = setOf("v1"),
            serverCounts = mapOf(
                // Simulate DB where Likes doc exists & Comments has 4 docs, but Videos counters lagged at 0
                "v1" to VideoEngagementSnapshot(likesCount = 0L, commentsCount = 0L, actualCommentsCount = 4L),
                // Simulate user unliking v2 so server now reports likesCount = 0
                "v2" to VideoEngagementSnapshot(likesCount = 0L, commentsCount = 2L, actualCommentsCount = 2L),
            ),
        )

        // v1: red heart pressed -> likesCount healed to 1; commentsCount healed to 4
        assertEquals(1L, result[0].likesCount)
        assertEquals(4L, result[0].commentsCount)
        // v2: unliked -> likesCount drops cleanly to 0, commentsCount stays 2
        assertEquals(0L, result[1].likesCount)
        assertEquals(2L, result[1].commentsCount)
        // v3: untouched 0/0
        assertEquals(0L, result[2].likesCount)
        assertEquals(0L, result[2].commentsCount)
    }

    @Test
    fun formatCount_alwaysShowsNumericStringIncludingZero() {
        assertEquals("0", formatCount(0L))
        assertEquals("0", formatCount(-5L))
        assertEquals("1", formatCount(1L))
        assertEquals("999", formatCount(999L))
        assertEquals("1.2K", formatCount(1_200L))
        assertEquals("2.5M", formatCount(2_500_000L))
    }
}
