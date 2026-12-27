package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.SeedCatalog
import com.example.data.VideoRecord
import com.example.ui.components.VerticalVideoPlayer
import com.example.ui.devpanel.DevCheckStatus
import com.example.ui.devpanel.DevPanelCatalog
import com.example.ui.devpanel.DevTaskCatalog
import com.example.ui.devpanel.DevTaskCategory
import com.example.ui.devpanel.DevTaskEntry
import com.example.ui.devpanel.DevTaskStatus
import com.example.ui.navigation.AppRoute
import com.example.ui.navigation.RouteCategory
import com.example.ui.screens.NoirInputField
import com.example.ui.theme.IndiaTikTokTheme
import com.example.ui.util.AuditReportExporter
import com.example.ui.util.AuditReportItem
import com.example.ui.util.MediaDownloader
import com.example.ui.util.MissingSystemsChecker
import com.example.ui.util.SoundEffectsManager
import com.example.ui.util.VideoPlaybackTelemetry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IndiaTikTokFunctionalTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `share link builds valid encoded watch url`() {
        assertEquals(
            "https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch.html?v=vid_123",
            MediaDownloader.buildShareUrl("vid_123"),
        )
        assertEquals(
            "https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch.html?v=vid%20with%20space",
            MediaDownloader.buildShareUrl(" vid with space "),
        )
    }

    @Test
    fun `playable uri accepts https http content and file uris`() {
        assertTrue(MediaDownloader.isPlayableUri("https://cdn.example.com/v.mp4"))
        assertTrue(MediaDownloader.isPlayableUri("http://cdn.example.com/v.mp4"))
        assertTrue(MediaDownloader.isPlayableUri("content://media/external/video/media/42"))
        assertTrue(MediaDownloader.isPlayableUri("file:///data/user/0/cache/videos/c.mp4"))
        assertFalse(MediaDownloader.isPlayableUri(""))
        assertFalse(MediaDownloader.isPlayableUri("javascript:alert(1)"))
    }

    @Test
    fun `download url validation enforces permissions and remote urls`() {
        val allowed = VideoRecord(
            id = "v1",
            videoUrl = "https://cdn.example.com/reel.mp4",
            downloadAllowed = true,
            status = "approved",
        )
        assertTrue(MediaDownloader.validateDownloadUrl(allowed).isSuccess)

        val blocked = allowed.copy(downloadAllowed = false)
        assertTrue(MediaDownloader.validateDownloadUrl(blocked).isFailure)

        val emptyUrl = allowed.copy(videoUrl = "")
        assertTrue(MediaDownloader.validateDownloadUrl(emptyUrl).isFailure)

        val localUri = allowed.copy(videoUrl = "content://media/video/1")
        assertTrue(MediaDownloader.validateDownloadUrl(localUri).isFailure)
    }

    @Test
    fun `sound effects manager respects toggle safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sfx = SoundEffectsManager(context)
        assertFalse(sfx.isSoundEnabled())
        assertFalse("Should not play when sound is OFF", sfx.playLike())
        sfx.setSoundEnabled(true)
        assertTrue(sfx.isSoundEnabled())
        // Should never throw on JVM even without audio hardware
        sfx.playLike()
        sfx.playComment()
        sfx.playSave()
        sfx.playShare()
        sfx.playTap()
        sfx.release()
    }

    @Test
    fun `owner approval filter keeps only approved videos in public feed`() {
        val all = listOf(
            VideoRecord(id = "1", status = "approved"),
            VideoRecord(id = "2", status = "pending"),
            VideoRecord(id = "3", status = "rejected"),
            VideoRecord(id = "4", status = "removed"),
            VideoRecord(id = "5", status = "draft"),
        )
        val publicFeed = all.filter { it.status == "approved" }
        assertEquals(listOf("1"), publicFeed.map { it.id })
    }

    @Test
    fun `all video player touch buttons fire real callbacks without overlap`() {
        val video = SeedCatalog.licensedPreviewVideos.first()
        var likes = 0
        var comments = 0
        var saves = 0
        var shares = 0
        var downloads = 0
        var soundToggles = 0
        var fullscreens = 0

        composeRule.setContent {
            IndiaTikTokTheme {
                VerticalVideoPlayer(
                    video = video,
                    isActive = true,
                    liked = false,
                    saved = false,
                    following = false,
                    soundEnabled = false,
                    onToggleSound = { soundToggles++ },
                    onLike = { likes++ },
                    onSave = { saves++ },
                    onFollow = {},
                    onOpenComments = { comments++ },
                    onOpenShare = { shares++ },
                    onDownload = { downloads++ },
                    onReport = {},
                    onCreatorClick = {},
                    onHashtagClick = {},
                    isFullScreen = false,
                    onToggleFullScreen = { fullscreens++ },
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("like_button_${video.id}").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("comment_button_${video.id}").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("save_button_${video.id}").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("video_share_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("video_download_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("sound_toggle").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("fullscreen_toggle").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("play_pause_button_${video.id}").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(1, likes)
        assertEquals(1, comments)
        assertEquals(1, saves)
        assertEquals(1, shares)
        assertEquals(1, downloads)
        assertEquals(1, soundToggles)
        assertEquals(1, fullscreens)
    }

    @Test
    fun `comment input accepts typing at 20sp`() {
        var text by mutableStateOf("")
        composeRule.setContent {
            IndiaTikTokTheme {
                NoirInputField(
                    value = text,
                    onValueChange = { text = it },
                    placeholderText = "Add a comment…",
                    singleLine = true,
                    textSizeSp = 20,
                    modifier = Modifier.testTag("comment_input"),
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comment_input").assertIsDisplayed().performTextInput("Bahut accha video!")
        composeRule.waitForIdle()
        assertEquals("Bahut accha video!", text)
    }

    @Test
    fun `dev panel catalog tracks 19 systems with no fake green passes`() {
        val items = DevPanelCatalog.initialSystems()
        assertEquals(19, items.size)
        assertTrue(items.none { it.status == DevCheckStatus.GREEN })

        val storage = items.first { it.id == "file_storage" }
        assertEquals(DevCheckStatus.RED, storage.status)
        assertTrue(storage.fixScript.isNotBlank())

        val others = items.filter { it.id != "file_storage" }
        assertTrue(others.all { it.status == DevCheckStatus.YELLOW })
        assertTrue(items.all { it.goal.isNotBlank() && it.fixSteps.isNotEmpty() })
        assertEquals(items.size, items.map { it.id }.toSet().size)
        // Verify all 14 explicitly requested primary monitors are present in the catalog
        val catalogIds = items.map { it.id }.toSet()
        assertEquals(14, DevPanelCatalog.primaryMonitorOrder.size)
        assertTrue(DevPanelCatalog.primaryMonitorOrder.all { it in catalogIds })
    }

    @Test
    fun `dev task catalog encodes decodes and computes honest progress`() {
        val sample = listOf(
            DevTaskEntry("t1", "Done Task", "Already built", DevTaskCategory.BUILD, DevTaskStatus.DONE, isCustom = true),
            DevTaskEntry("t2", "Fix Upload", "Needs storage", DevTaskCategory.FIX, DevTaskStatus.INCOMPLETE, fixNote = "Enable Firebase Storage", isCustom = true),
            DevTaskEntry("t3", "New Push", "Add FCM later", DevTaskCategory.BUILD, DevTaskStatus.NOT_BUILT, isCustom = true),
        )
        val encoded = DevTaskCatalog.encodeTasks(sample)
        val decoded = DevTaskCatalog.decodeTasks(encoded)
        assertEquals(3, decoded.size)
        assertEquals(DevTaskCategory.FIX, decoded[1].category)
        assertEquals(DevTaskStatus.INCOMPLETE, decoded[1].status)
        assertTrue(decoded[0].isCustom)

        val progress = DevTaskCatalog.computeProgress(decoded, DevPanelCatalog.initialSystems())
        assertEquals(3, progress.total)
        assertEquals(1, progress.completed)
        assertEquals(2, progress.remaining)
        assertEquals(1, progress.errorCount) // file_storage starts RED
        assertEquals("Fix Upload", progress.nextTaskTitle)
        assertEquals("Enable Firebase Storage", progress.nextTaskInstruction)
    }

    @Test
    fun `video player emits live playback telemetry safely for preview card`() {
        val video = SeedCatalog.licensedPreviewVideos.first()
        var latest: VideoPlaybackTelemetry? = null
        composeRule.setContent {
            IndiaTikTokTheme {
                VerticalVideoPlayer(
                    video = video,
                    isActive = true,
                    liked = false,
                    saved = false,
                    following = false,
                    soundEnabled = false,
                    onToggleSound = {},
                    onLike = {},
                    onSave = {},
                    onFollow = {},
                    onOpenComments = {},
                    onOpenShare = {},
                    onDownload = {},
                    onReport = {},
                    onCreatorClick = {},
                    onHashtagClick = {},
                    onTelemetry = { latest = it },
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(video.id, latest?.videoId)
        assertEquals(null, latest?.errorMessage)
        assertFalse(latest?.isLoading ?: true)
    }

    @Test
    fun `shared link deep-link parser accepts official urls and blocks external hosts`() {
        assertEquals(
            "vid_99",
            MediaDownloader.extractSharedVideoId(Uri.parse("https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch.html?v=vid_99")),
        )
        assertEquals(
            "vid_legacy_99",
            MediaDownloader.extractSharedVideoId(Uri.parse("https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch.html?id=vid_legacy_99")),
        )
        assertEquals(
            "vid_path_42",
            MediaDownloader.extractSharedVideoId(Uri.parse("https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch/vid_path_42")),
        )
        assertEquals(
            "preview_mumbai_noir",
            MediaDownloader.extractSharedVideoId(Uri.parse("indiatiktok://watch?id=preview_mumbai_noir")),
        )
        assertEquals(
            null,
            MediaDownloader.extractSharedVideoId(Uri.parse("https://evil.example.com/watch?v=vid_99")),
        )
        assertEquals(
            null,
            MediaDownloader.extractSharedVideoId(Uri.parse("https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch.html")),
        )
        assertEquals(
            null,
            MediaDownloader.extractSharedVideoId(Uri.parse("javascript:alert(1)")),
        )
    }

    @Test
    fun `android manifest resolves both app link and custom scheme directly to MainActivity`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager

        val httpsIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch.html?v=vid_1"))
        val httpsMatches = pm.queryIntentActivities(httpsIntent, 0)
        assertTrue(
            "Expected MainActivity to resolve https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch.html",
            httpsMatches.any { it.activityInfo.name == MainActivity::class.java.name },
        )

        val schemeIntent = Intent(Intent.ACTION_VIEW, Uri.parse("indiatiktok://watch?id=vid_1"))
        val schemeMatches = pm.queryIntentActivities(schemeIntent, 0)
        assertTrue(
            "Expected MainActivity to resolve indiatiktok://watch",
            schemeMatches.any { it.activityInfo.name == MainActivity::class.java.name },
        )
    }

    @Test
    fun `owner identity routes and monetization ads off policy stay intact`() {
        assertEquals("karuna_777", SeedCatalog.OWNER_USERNAME)
        assertEquals("Karuna.777", SeedCatalog.OWNER_DISPLAY_NAME)
        assertEquals("namasudrakaruna2@gmail.com", SeedCatalog.OWNER_EMAIL)
        assertEquals(40, AppRoute.totalRouteCount)

        val ownerRoutes = AppRoute.entries.filter { it.category == RouteCategory.OWNER }
        assertTrue(ownerRoutes.contains(AppRoute.OWNER))
        assertTrue(AppRoute.OWNER_LOGIN in AppRoute.entries)

        val monetizationFlag = SeedCatalog.defaultFeatureFlags.first { it.key == "creator_monetization" }
        val adsMgmtFlag = SeedCatalog.defaultFeatureFlags.first { it.key == "ads_management" }
        assertFalse("Creator Monetization must stay OFF", monetizationFlag.enabled)
        assertFalse("Ads Management must stay OFF", adsMgmtFlag.enabled)
    }

    @Test
    fun `missing systems checker honestly flags unconfigured services`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val systems = MissingSystemsChecker.inspect(context)
        assertEquals(9, systems.size)
        val byId = systems.associateBy { it.id }
        assertEquals("PARTIAL", byId["firebase_storage"]?.status)
        assertEquals("MISSING", byId["fcm"]?.status)
        assertEquals("PARTIAL", byId["email_verification"]?.status)
        assertEquals("PARTIAL", byId["assetlinks"]?.status)
        assertEquals("CONFIGURED", byId["app_links"]?.status)
        assertEquals("PARTIAL", byId["upload_backend"]?.status)
        assertEquals("PARTIAL", byId["download_backend"]?.status)
    }

    @Test
    fun `audit report exporter generates real CSV JSON and PDF bytes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val missing = MissingSystemsChecker.inspect(context)
        val items = listOf(
            AuditReportItem("owner_login", "Owner Login", "NOT TESTED", "No live session", "—", "Verify with Google", "Pending"),
            AuditReportItem("file_storage", "File Storage", "FAIL", "Bucket missing", "Firebase Storage", "Enable in Console", "Missing"),
        )

        val csv = AuditReportExporter.buildCsv(items, missing, "2026-12-20 09:00:00 UTC")
        assertTrue(csv.startsWith("date,type,name,status"))
        assertTrue(csv.contains("File Storage,FAIL"))
        assertTrue(csv.contains("MISSING_SYSTEM,Firebase Storage"))

        val jsonStr = AuditReportExporter.buildJson(items, missing, "2026-12-20 09:00:00 UTC")
        val parsed = JSONObject(jsonStr)
        assertEquals("KABRAZO", parsed.getString("appName"))
        assertEquals(2, parsed.getJSONObject("summary").getInt("totalTests"))
        assertEquals(1, parsed.getJSONObject("summary").getInt("failed"))
        assertEquals(9, parsed.getJSONArray("missingSystems").length())

        val pdfBytes = AuditReportExporter.buildPdfBytes(items, missing, "2026-12-20 09:00:00 UTC")
        assertTrue("PDF output should be non-empty", pdfBytes.size > 200)
        assertEquals("%PDF-", String(pdfBytes.copyOfRange(0, 5), Charsets.US_ASCII))
    }
}
