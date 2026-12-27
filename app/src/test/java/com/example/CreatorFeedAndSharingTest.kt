package com.example

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.CommentRecord
import com.example.data.FollowRecord
import com.example.data.PreferencesManager
import com.example.data.ProfileRecord
import com.example.data.SeedCatalog
import com.example.data.VideoRecord
import com.example.ui.navigation.AppRoute
import com.example.ui.util.FeedAndSocialHelpers
import com.example.ui.util.MediaDownloader
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CreatorFeedAndSharingTest {

    @Test
    fun `creator stats compute strictly from real video and follow counts without duplicates`() {
        val videos = listOf(
            VideoRecord(id = "v1", userId = "u_creator", creatorUsername = "maya", likesCount = 120L, viewsCount = 1500L),
            VideoRecord(id = "v1", userId = "u_creator", creatorUsername = "maya", likesCount = 120L, viewsCount = 1500L),
            VideoRecord(id = "v2", userId = "u_creator", creatorUsername = "maya", likesCount = 80L, viewsCount = 900L),
            VideoRecord(id = "v3", userId = "u_other", creatorUsername = "rohan", likesCount = 999L, viewsCount = 9999L),
        )
        val stats = FeedAndSocialHelpers.computeCreatorStats(
            videos = videos,
            creatorUid = "u_creator",
            creatorUsername = "maya",
            followersCount = 14L,
            followingCount = 6L,
        )
        assertEquals(14L, stats.followersCount)
        assertEquals(6L, stats.followingCount)
        assertEquals(2L, stats.videosCount)
        assertEquals(200L, stats.totalLikes)
        assertEquals(2400L, stats.totalViews)

        val emptyStats = FeedAndSocialHelpers.computeCreatorStats(
            videos = videos,
            creatorUid = "u_nobody",
            creatorUsername = "nobody",
            followersCount = -3L,
            followingCount = 0L,
        )
        assertEquals(0L, emptyStats.followersCount)
        assertEquals(0L, emptyStats.videosCount)
        assertEquals(0L, emptyStats.totalLikes)
        assertEquals(0L, emptyStats.totalViews)
    }

    @Test
    fun `resolveConnections maps real followers and following without duplicates`() {
        val follows = listOf(
            FollowRecord(id = "f1_t1", followerId = "u_a", followingId = "u_target", followingUsername = "target"),
            FollowRecord(id = "f1_dup", followerId = "u_a", followingId = "u_target", followingUsername = "target"),
            FollowRecord(id = "f2_t1", followerId = "u_b", followingId = "u_target", followingUsername = "target"),
        )
        val profiles = listOf(
            ProfileRecord(userId = "u_a", username = "ananya", displayName = "Ananya Roy", verified = true),
            ProfileRecord(userId = "u_target", username = "target", displayName = "Target Creator"),
        )
        val followers = FeedAndSocialHelpers.resolveConnections(follows, profiles, isFollowersList = true)
        assertEquals(2, followers.size)
        assertEquals("ananya", followers[0].username)
        assertTrue(followers[0].verified)
        assertEquals("u_b", followers[1].userId)

        val following = FeedAndSocialHelpers.resolveConnections(
            follows = listOf(FollowRecord(followerId = "u_me", followingId = "u_a", followingUsername = "ananya")),
            profiles = profiles,
            isFollowersList = false,
        )
        assertEquals(1, following.size)
        assertEquals("Ananya Roy", following[0].displayName)
    }

    @Test
    fun `groupThreadedComments nests replies under parent chronologically and preserves orphans`() {
        val comments = listOf(
            CommentRecord(id = "r2", userId = "u3", username = "c", parentCommentId = "p1", body = "Second reply", createdAt = Timestamp(200L, 0)),
            CommentRecord(id = "p1", userId = "u1", username = "a", parentCommentId = "", body = "Parent", createdAt = Timestamp(100L, 0)),
            CommentRecord(id = "r1", userId = "u2", username = "b", parentCommentId = "p1", body = "First reply", createdAt = Timestamp(150L, 0)),
            CommentRecord(id = "r1", userId = "u2", username = "b", parentCommentId = "p1", body = "Duplicate reply", createdAt = Timestamp(150L, 0)),
            CommentRecord(id = "orphan", userId = "u4", username = "d", parentCommentId = "deleted_parent", body = "Orphan kept", createdAt = Timestamp(250L, 0)),
        )
        val threads = FeedAndSocialHelpers.groupThreadedComments(comments)
        assertEquals(2, threads.size)
        assertEquals("p1", threads[0].comment.id)
        assertEquals(listOf("r1", "r2"), threads[0].replies.map { it.id })
        assertEquals("orphan", threads[1].comment.id)
        assertTrue(threads[1].replies.isEmpty())
    }

    @Test
    fun `feed deduplication and pagination slices cleanly without repeating videos`() {
        val raw = (1..12).map { VideoRecord(id = "vid_$it", status = "approved") } +
            listOf(VideoRecord(id = "vid_3", status = "approved"), VideoRecord(id = "", status = "approved"))

        val page1 = FeedAndSocialHelpers.deduplicateAndPaginateVideos(raw, pageSize = 5, pageCount = 1)
        assertEquals(5, page1.items.size)
        assertEquals(12, page1.totalUnique)
        assertTrue(page1.hasMore)
        assertEquals(listOf("vid_1", "vid_2", "vid_3", "vid_4", "vid_5"), page1.items.map { it.id })

        val page3 = FeedAndSocialHelpers.deduplicateAndPaginateVideos(raw, pageSize = 5, pageCount = 3)
        assertEquals(12, page3.items.size)
        assertFalse(page3.hasMore)
        assertEquals(12, page3.items.map { it.id }.toSet().size)
    }

    @Test
    fun `auto scroll next index respects enabled flag and end of feed`() {
        assertEquals(1, FeedAndSocialHelpers.nextAutoScrollIndex(autoScrollEnabled = true, currentIndex = 0, totalCount = 5))
        assertEquals(4, FeedAndSocialHelpers.nextAutoScrollIndex(autoScrollEnabled = true, currentIndex = 3, totalCount = 5))
        assertNull(FeedAndSocialHelpers.nextAutoScrollIndex(autoScrollEnabled = true, currentIndex = 4, totalCount = 5))
        assertNull(FeedAndSocialHelpers.nextAutoScrollIndex(autoScrollEnabled = false, currentIndex = 0, totalCount = 5))
        assertNull(FeedAndSocialHelpers.nextAutoScrollIndex(autoScrollEnabled = true, currentIndex = 0, totalCount = 1))
    }

    @Test
    fun `playback progress helper clamps safely`() {
        assertEquals(0f, FeedAndSocialHelpers.computePlaybackProgress(500L, 0L), 0.001f)
        assertEquals(0f, FeedAndSocialHelpers.computePlaybackProgress(-100L, 1000L), 0.001f)
        assertEquals(0.5f, FeedAndSocialHelpers.computePlaybackProgress(500L, 1000L), 0.001f)
        assertEquals(1f, FeedAndSocialHelpers.computePlaybackProgress(1500L, 1000L), 0.001f)
    }

    @Test
    fun `share targets include WhatsApp Facebook Instagram and Telegram with valid URL`() {
        val packages = FeedAndSocialHelpers.shareTargets.map { it.packageName }
        assertTrue("com.whatsapp" in packages)
        assertTrue("com.facebook.katana" in packages)
        assertTrue("com.instagram.android" in packages)
        assertTrue("org.telegram.messenger" in packages)

        val msg = FeedAndSocialHelpers.buildShareMessage("karuna_777", "abc_123")
        assertTrue(msg.contains("@karuna_777"))
        assertTrue(msg.contains("https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch.html?v=abc_123"))
    }

    @Test
    fun `deep link extraction handles HTTPS custom scheme and rejects invalid URLs`() {
        assertEquals("vid_42", MediaDownloader.extractSharedVideoId(Uri.parse("https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch.html?v=vid_42")))
        assertEquals("vid_42", MediaDownloader.extractSharedVideoId(Uri.parse("https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch.html?id=vid_42")))
        assertEquals("vid_42", MediaDownloader.extractSharedVideoId(Uri.parse("indiatiktok://watch?id=vid_42")))
        assertEquals("vid_42", MediaDownloader.extractSharedVideoId(Uri.parse("https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch/vid_42")))
        assertNull(MediaDownloader.extractSharedVideoId(Uri.parse("https://indiatiktok.app/watch?id=vid_42")))
        assertNull(MediaDownloader.extractSharedVideoId(Uri.parse("https://gen-lang-client-0412344879.web.app/watch.html?id=vid_42")))
        assertNull(MediaDownloader.extractSharedVideoId(Uri.parse("https://evil.example.com/watch?id=vid_42")))
        assertNull(MediaDownloader.extractSharedVideoId(Uri.parse("https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch.html?v=bad<script>")))
        assertNull(MediaDownloader.extractSharedVideoId(null))
        assertEquals("indiatiktok://watch?id=vid_42", MediaDownloader.buildAppDeepLink("vid_42"))
        assertEquals("https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch.html?v=vid_42", MediaDownloader.buildShareUrl("vid_42"))
    }

    @Test
    fun `preferences persist sound and auto scroll settings`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferencesManager(context)
        assertFalse(prefs.soundEnabled.first())
        assertTrue(prefs.autoScrollEnabled.first())

        prefs.setSoundEnabled(true)
        prefs.setAutoScrollEnabled(false)
        assertTrue(prefs.soundEnabled.first())
        assertFalse(prefs.autoScrollEnabled.first())
    }

    @Test
    fun `existing owner config routes and zero broad storage permissions are preserved`() {
        assertEquals("karuna_777", SeedCatalog.OWNER_USERNAME)
        assertEquals("Karuna.777", SeedCatalog.OWNER_DISPLAY_NAME)
        assertEquals("namasudrakaruna2@gmail.com", SeedCatalog.OWNER_EMAIL)
        assertEquals(40, AppRoute.totalRouteCount)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertFalse("android.permission.READ_MEDIA_IMAGES" in perms)
        assertFalse("android.permission.READ_MEDIA_VIDEO" in perms)
        assertFalse("android.permission.READ_MEDIA_AUDIO" in perms)
        assertFalse("android.permission.READ_EXTERNAL_STORAGE" in perms)
        assertNotNull(MediaDownloader.buildShareUrl("check_1"))
    }

    @Test
    fun `formatRelativeTime renders clean upload age without 0s fallback`() {
        val now = 1_760_000_000_000L
        assertEquals("", FeedAndSocialHelpers.formatRelativeTime(null, now))
        assertEquals("", FeedAndSocialHelpers.formatRelativeTime(0L, now))
        assertEquals("Just now", FeedAndSocialHelpers.formatRelativeTime(now - 20_000L, now))
        assertEquals("5m ago", FeedAndSocialHelpers.formatRelativeTime(now - 5 * 60_000L, now))
        assertEquals("2h ago", FeedAndSocialHelpers.formatRelativeTime(now - 2 * 3_600_000L, now))
        assertEquals("3d ago", FeedAndSocialHelpers.formatRelativeTime(now - 3 * 86_400_000L, now))
        assertEquals("2w ago", FeedAndSocialHelpers.formatRelativeTime(now - 14 * 86_400_000L, now))
        assertEquals("2mo ago", FeedAndSocialHelpers.formatRelativeTime(now - 60L * 86_400_000L, now))
        assertEquals("1y ago", FeedAndSocialHelpers.formatRelativeTime(now - 400L * 86_400_000L, now))
    }

    @Test
    fun `parseConnectionParam honors followers and following tabs`() {
        assertEquals("karuna_777" to "Followers", FeedAndSocialHelpers.parseConnectionParam("karuna_777"))
        assertEquals("karuna_777" to "Followers", FeedAndSocialHelpers.parseConnectionParam("karuna_777|followers"))
        assertEquals("karuna_777" to "Following", FeedAndSocialHelpers.parseConnectionParam("karuna_777|following"))
        assertEquals("user_1" to "Following", FeedAndSocialHelpers.parseConnectionParam(" user_1 | FOLLOWING "))
    }

    @Test
    fun `applySessionViewBoost increments once without double counting after Firestore sync`() {
        val beforeSync = listOf(VideoRecord(id = "v1", viewsCount = 0L), VideoRecord(id = "v2", viewsCount = 5L))
        val boostedBefore = FeedAndSocialHelpers.applySessionViewBoost(beforeSync, mapOf("v1" to 0L))
        assertEquals(1L, boostedBefore.first { it.id == "v1" }.viewsCount)
        assertEquals(5L, boostedBefore.first { it.id == "v2" }.viewsCount)

        val afterSync = listOf(VideoRecord(id = "v1", viewsCount = 1L), VideoRecord(id = "v2", viewsCount = 5L))
        val boostedAfter = FeedAndSocialHelpers.applySessionViewBoost(afterSync, mapOf("v1" to 0L))
        assertEquals(1L, boostedAfter.first { it.id == "v1" }.viewsCount)
    }

    @Test
    fun `transparent header, 2s atomic view increment, and profile grid playback are wired`() {
        val root = File(System.getProperty("user.dir") ?: ".").let { cwd ->
            if (File(cwd, "src/main").exists()) cwd.parentFile ?: cwd else cwd
        }
        val chrome = File(root, "app/src/main/java/com/example/ui/components/ChromeComponents.kt").readText()
        assertTrue(chrome.contains("if (transparentOverlay) Color.Transparent else NoirBackground"))
        assertTrue(chrome.contains("shadow = textShadow"))

        val videoComp = File(root, "app/src/main/java/com/example/ui/components/VideoComponents.kt").readText()
        assertTrue(videoComp.contains("0.0f to Color.Transparent"))
        assertTrue(videoComp.contains("playedMsForView > 2000L"))
        assertTrue(videoComp.contains("FeedAndSocialHelpers.formatRelativeTime"))
        assertFalse(videoComp.contains("\${video.languageCode} · \${video.durationSec}s"))

        val repo = File(root, "app/src/main/java/com/example/data/IndiaTikTokRepository.kt").readText()
        assertTrue(repo.contains("suspend fun incrementViewCount("))
        assertTrue(repo.contains("\"viewsCount\" to FieldValue.increment(1L)"))

        val vmKt = File(root, "app/src/main/java/com/example/ui/viewmodel/AppViewModel.kt").readText()
        assertTrue(vmKt.contains("viewedVideoIdsThisSession"))
        assertTrue(vmKt.contains("fun recordView(video: VideoRecord)"))

        val social = File(root, "app/src/main/java/com/example/ui/screens/SocialScreens.kt").readText()
        assertTrue(social.contains("profile_stat_videos"))
        assertTrue(social.contains("profile_stat_followers"))
        assertTrue(social.contains("profile_stat_following"))
        assertTrue(social.contains("profile_stat_saved"))
        assertTrue(social.contains("\$myHandle|followers"))
        assertTrue(social.contains("\$myHandle|following"))
        assertTrue(social.contains("items(myVideos.chunked(2)"))

        val appKt = File(root, "app/src/main/java/com/example/ui/IndiaTikTokApp.kt").readText()
        assertTrue(appKt.contains("current.route == AppRoute.HOME || current.route == AppRoute.WATCH"))
        assertTrue(appKt.contains("showBack = current.route == AppRoute.WATCH"))
    }
}
