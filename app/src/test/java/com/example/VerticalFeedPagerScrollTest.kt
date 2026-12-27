package com.example

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import com.example.data.VideoRecord
import com.example.ui.util.FeedAndSocialHelpers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VerticalFeedPagerScrollTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleRealVideos() = listOf(
        VideoRecord(
            id = "vid_1",
            userId = "u1",
            creatorUsername = "creator_one",
            caption = "First real video",
            videoUrl = "https://cdn.example.com/v1.mp4",
            status = "approved",
        ),
        VideoRecord(
            id = "vid_2",
            userId = "u2",
            creatorUsername = "creator_two",
            caption = "Second real video",
            videoUrl = "https://cdn.example.com/v2.mp4",
            status = "approved",
        ),
        VideoRecord(
            id = "vid_3",
            userId = "u3",
            creatorUsername = "creator_three",
            caption = "Third real video",
            videoUrl = "https://cdn.example.com/v3.mp4",
            status = "approved",
        ),
    )

    @Test
    fun swipeUpTwiceAndSwipeDownMovesBetweenThreeVideosWithTapOverlay() {
        val videos = sampleRealVideos()
        var currentPageSeen = -1
        var tapCount = 0

        composeRule.setContent {
            val currentVideos by rememberUpdatedState(videos)
            val pagerState = rememberPagerState(initialPage = 0, pageCount = { currentVideos.size })
            currentPageSeen = pagerState.currentPage

            VerticalPager(
                state = pagerState,
                userScrollEnabled = true,
                key = { idx -> currentVideos.getOrNull(idx)?.id?.takeIf { it.isNotBlank() } ?: "page_$idx" },
                modifier = Modifier.fillMaxSize().testTag("vertical_feed_pager"),
            ) { page ->
                val video = videos.getOrNull(page) ?: return@VerticalPager
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("video_page_${video.id}")
                        .pointerInput(video.id) {
                            detectTapGestures(onTap = { tapCount += 1 })
                        },
                ) {
                    Text(video.caption)
                }
            }
        }

        composeRule.onNodeWithText("First real video").assertIsDisplayed()
        assertEquals(0, currentPageSeen)

        // First swipe up -> second video
        composeRule.onNodeWithTag("vertical_feed_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Second real video").assertIsDisplayed()
        assertEquals(1, currentPageSeen)

        // Second swipe up -> third video
        composeRule.onNodeWithTag("vertical_feed_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Third real video").assertIsDisplayed()
        assertEquals(2, currentPageSeen)

        // Swipe down -> back to second video
        composeRule.onNodeWithTag("vertical_feed_pager").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Second real video").assertIsDisplayed()
        assertEquals(1, currentPageSeen)
        assertEquals(0, tapCount)
    }

    @Test
    fun pagerUpdatesWhenFeedGrowsFromOneToThreeVideosAndDoesNotSnapBack() {
        val allVideos = sampleRealVideos()
        var displayedList by mutableStateOf(listOf(allVideos[0]))
        var currentPageSeen = -1

        composeRule.setContent {
            val currentVideos by rememberUpdatedState(displayedList)
            val pagerState = rememberPagerState(initialPage = 0, pageCount = { currentVideos.size })
            var hasScrolledToInitial by remember("vid_1") { mutableStateOf(false) }

            LaunchedEffect("vid_1", displayedList.size) {
                if (!hasScrolledToInitial) {
                    val idx = displayedList.indexOfFirst { it.id == "vid_1" }
                    if (idx >= 0) {
                        hasScrolledToInitial = true
                        if (idx != pagerState.currentPage) pagerState.scrollToPage(idx)
                    }
                }
            }

            currentPageSeen = pagerState.currentPage

            VerticalPager(
                state = pagerState,
                userScrollEnabled = true,
                key = { idx -> currentVideos.getOrNull(idx)?.id?.takeIf { it.isNotBlank() } ?: "page_$idx" },
                modifier = Modifier.fillMaxSize().testTag("vertical_feed_pager"),
            ) { page ->
                val video = displayedList.getOrNull(page) ?: return@VerticalPager
                Box(modifier = Modifier.fillMaxSize().testTag("video_page_${video.id}")) {
                    Text("${video.caption} (${video.likesCount})")
                }
            }
        }

        // Initially 1 video, then Firestore loads all 3 videos
        composeRule.runOnIdle { displayedList = allVideos }
        composeRule.waitForIdle()

        // Swipe up twice -> vid_2 -> vid_3
        composeRule.onNodeWithTag("vertical_feed_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        assertEquals(1, currentPageSeen)

        composeRule.onNodeWithTag("vertical_feed_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        assertEquals(2, currentPageSeen)

        // Simulate like/view update emitting a new list reference -> MUST NOT snap back to vid_1
        composeRule.runOnIdle {
            displayedList = allVideos.map {
                if (it.id == "vid_3") it.copy(likesCount = it.likesCount + 1L) else it
            }
        }
        composeRule.waitForIdle()
        assertEquals(2, currentPageSeen)
        composeRule.onNodeWithText("Third real video (1)").assertIsDisplayed()
    }

    @Test
    fun autoScrollOnAdvancesAndOffLoopsCurrentVideo() {
        val videos = sampleRealVideos()
        var autoScrollOn by mutableStateOf(true)
        var triggerCompletion: (() -> Unit)? = null
        var currentPageSeen = -1

        composeRule.setContent {
            val currentVideos by rememberUpdatedState(videos)
            val currentAutoScroll by rememberUpdatedState(autoScrollOn)
            val scope = rememberCoroutineScope()
            val pagerState = rememberPagerState(initialPage = 0, pageCount = { currentVideos.size })
            currentPageSeen = pagerState.currentPage

            triggerCompletion = {
                val page = pagerState.currentPage
                val nextPage = FeedAndSocialHelpers.nextAutoScrollIndex(
                    autoScrollEnabled = currentAutoScroll,
                    currentIndex = page,
                    totalCount = currentVideos.size,
                )
                if (nextPage != null && nextPage < pagerState.pageCount) {
                    scope.launch {
                        runCatching { pagerState.animateScrollToPage(nextPage) }
                            .onFailure { runCatching { pagerState.scrollToPage(nextPage) } }
                    }
                }
            }

            VerticalPager(
                state = pagerState,
                userScrollEnabled = true,
                key = { idx -> currentVideos.getOrNull(idx)?.id?.takeIf { it.isNotBlank() } ?: "page_$idx" },
                modifier = Modifier.fillMaxSize().testTag("vertical_feed_pager"),
            ) { page ->
                val video = videos.getOrNull(page) ?: return@VerticalPager
                Box(modifier = Modifier.fillMaxSize()) {
                    Text(video.caption)
                }
            }
        }

        // Auto-scroll ON: video 0 finishes -> advances to video 1
        composeRule.runOnIdle { triggerCompletion?.invoke() }
        composeRule.waitUntil(timeoutMillis = 5_000L) { currentPageSeen == 1 }
        composeRule.onNodeWithText("Second real video").assertIsDisplayed()

        // Auto-scroll OFF: video 1 finishes -> stays on video 1 (loops)
        composeRule.runOnIdle { autoScrollOn = false }
        composeRule.waitForIdle()
        composeRule.runOnIdle { triggerCompletion?.invoke() }
        composeRule.waitForIdle()
        assertEquals(1, currentPageSeen)
        composeRule.onNodeWithText("Second real video").assertIsDisplayed()
    }

    @Test
    fun watchFeedIncludesSelectedVideoAndRemainingFeedForSwiping() {
        val feed = sampleRealVideos()
        // Selected video already in feed -> keep full ordered feed so user can swipe both up and down
        assertEquals(
            listOf("vid_1", "vid_2", "vid_3"),
            FeedAndSocialHelpers.buildWatchFeed(feed[1], feed).map { it.id },
        )

        // Selected video not in feed (e.g. own unapproved video / deep link) -> prepend it ahead of feed
        val extra = VideoRecord(id = "vid_extra", caption = "Own clip", status = "pending")
        assertEquals(
            listOf("vid_extra", "vid_1", "vid_2", "vid_3"),
            FeedAndSocialHelpers.buildWatchFeed(extra, feed).map { it.id },
        )
    }

    @Test
    fun autoAdvanceHelpersMatchOnOffAnd350msEndWindow() {
        assertEquals(1, FeedAndSocialHelpers.nextAutoScrollIndex(true, 0, 3))
        assertEquals(2, FeedAndSocialHelpers.nextAutoScrollIndex(true, 1, 3))
        assertNull(FeedAndSocialHelpers.nextAutoScrollIndex(true, 2, 3))
        assertNull(FeedAndSocialHelpers.nextAutoScrollIndex(false, 0, 3))

        assertTrue(
            FeedAndSocialHelpers.shouldAutoAdvanceAtPosition(
                autoScrollEnabled = true,
                canAutoAdvance = true,
                isActive = true,
                isPrepared = true,
                positionMs = 9_650L,
                durationMs = 10_000L,
                alreadyFired = false,
            ),
        )
        assertFalse(
            FeedAndSocialHelpers.shouldAutoAdvanceAtPosition(
                autoScrollEnabled = false,
                canAutoAdvance = true,
                isActive = true,
                isPrepared = true,
                positionMs = 10_000L,
                durationMs = 10_000L,
                alreadyFired = false,
            ),
        )
    }
}
