package com.example

import com.example.data.VideoRecord
import com.example.ui.util.FeedAndSocialHelpers
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoApproveFeedTest {

    @Test
    fun normalUserUploadIsVisibleToAnotherUserWithoutOwnerApproval() {
        val aliceVideo = VideoRecord(
            id = "vid_alice_new",
            userId = "alice_uid",
            creatorUsername = "alice",
            caption = "Fresh dance reel by normal user",
            status = "approved",
            createdAt = Timestamp(200L, 0),
        )
        val olderVideo = VideoRecord(
            id = "vid_charlie_old",
            userId = "charlie_uid",
            creatorUsername = "charlie",
            caption = "Older reel",
            status = "approved",
            createdAt = Timestamp(100L, 0),
        )

        // Bob (another normal user, NOT owner, zero videos of his own) opens Home
        val bobsFeed = FeedAndSocialHelpers.mergeForYouFeed(
            approvedVideos = listOf(olderVideo, aliceVideo),
            myVideos = emptyList(),
            currentUserId = "bob_uid",
        )

        assertEquals(listOf("vid_alice_new", "vid_charlie_old"), bobsFeed.map { it.id })
        assertTrue(FeedAndSocialHelpers.isVideoVisibleOnHomeFeed(aliceVideo))
    }

    @Test
    fun oldPendingVideosShowOnHomeForAllUsersAndPreferApprovedOnDuplicate() {
        val oldPendingByAlice = VideoRecord(
            id = "vid_old_pending",
            userId = "alice_uid",
            creatorUsername = "alice",
            caption = "Old stuck pending upload",
            status = "pending",
            createdAt = Timestamp(300L, 0),
        )
        val dupPending = VideoRecord(
            id = "vid_dup",
            userId = "alice_uid",
            status = "pending",
            caption = "Old pending state",
            createdAt = Timestamp(250L, 0),
        )
        val dupApproved = dupPending.copy(status = "approved", caption = "Migrated approved state")

        // Bob sees Alice's old stuck pending video on Home without any Owner action
        val bobsFeed = FeedAndSocialHelpers.mergeForYouFeed(
            approvedVideos = listOf(dupPending, oldPendingByAlice, dupApproved),
            myVideos = emptyList(),
            currentUserId = "bob_uid",
        )

        assertEquals(listOf("vid_old_pending", "vid_dup"), bobsFeed.map { it.id })
        assertEquals("approved", bobsFeed.first { it.id == "vid_dup" }.status)
        assertEquals("Migrated approved state", bobsFeed.first { it.id == "vid_dup" }.caption)
    }

    @Test
    fun hiddenRemovedAndRejectedVideosAreExcludedFromEveryonesHome() {
        val liveVideo = VideoRecord(id = "v_live", userId = "alice_uid", status = "approved", createdAt = Timestamp(100L, 0))
        val pendingVideo = VideoRecord(id = "v_pending", userId = "alice_uid", status = "pending", createdAt = Timestamp(150L, 0))
        val hiddenVideo = VideoRecord(id = "v_hidden", userId = "alice_uid", status = "hidden", createdAt = Timestamp(200L, 0))
        val removedVideo = VideoRecord(id = "v_removed", userId = "alice_uid", status = "removed", createdAt = Timestamp(250L, 0))
        val rejectedVideo = VideoRecord(id = "v_rejected", userId = "alice_uid", status = "rejected", createdAt = Timestamp(300L, 0))
        val draftVideo = VideoRecord(id = "v_draft", userId = "alice_uid", status = "draft", createdAt = Timestamp(350L, 0))

        // Another user (Bob) sees only live + legacy pending, newest first
        val bobsFeed = FeedAndSocialHelpers.mergeForYouFeed(
            approvedVideos = listOf(liveVideo, pendingVideo, hiddenVideo, removedVideo, rejectedVideo, draftVideo),
            myVideos = emptyList(),
            currentUserId = "bob_uid",
        )
        assertEquals(listOf("v_pending", "v_live"), bobsFeed.map { it.id })

        // Uploader (Alice) also does not see Owner-hidden/removed/rejected videos on Home
        val alicesFeed = FeedAndSocialHelpers.mergeForYouFeed(
            approvedVideos = listOf(liveVideo, pendingVideo),
            myVideos = listOf(liveVideo, pendingVideo, hiddenVideo, removedVideo, rejectedVideo),
            currentUserId = "alice_uid",
        )
        assertEquals(listOf("v_pending", "v_live"), alicesFeed.map { it.id })

        assertFalse(FeedAndSocialHelpers.isVideoVisibleOnHomeFeed(hiddenVideo))
        assertFalse(FeedAndSocialHelpers.isVideoVisibleOnHomeFeed(removedVideo))
        assertFalse(FeedAndSocialHelpers.isVideoVisibleOnHomeFeed(rejectedVideo))
        assertFalse(FeedAndSocialHelpers.isVideoVisibleOnHomeFeed(draftVideo))
    }

    @Test
    fun moderationSortIncludesHiddenAndKeepsPendingFirst() {
        val approved = VideoRecord(id = "a1", status = "approved", createdAt = Timestamp(500L, 0))
        val pending = VideoRecord(id = "p1", status = "pending", createdAt = Timestamp(100L, 0))
        val hidden = VideoRecord(id = "h1", status = "hidden", createdAt = Timestamp(400L, 0))
        val removed = VideoRecord(id = "x1", status = "removed", createdAt = Timestamp(600L, 0))
        val rejected = VideoRecord(id = "r1", status = "rejected", createdAt = Timestamp(300L, 0))

        val sorted = FeedAndSocialHelpers.sortModerationVideosPendingFirst(
            listOf(approved, removed, pending, hidden, rejected)
        )
        assertEquals(listOf("p1", "a1", "r1", "h1", "x1"), sorted.map { it.id })
    }
}
