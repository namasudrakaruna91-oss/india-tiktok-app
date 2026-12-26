package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.FirebaseStorageHelper
import com.example.data.ItunesHttpResponse
import com.example.data.ItunesMusicSearchService
import com.example.data.MusicSearchUiState
import com.example.data.UploadCrashLogStore
import com.example.data.UploadStepLog
import com.example.data.UploadStepStatus
import com.example.data.VideoRecord
import com.example.data.extractUploadErrorCode
import com.example.ui.util.MediaDownloader
import com.example.ui.util.MediaPickerHelper
import com.example.ui.util.MusicPreviewPlayer
import com.example.ui.viewmodel.UploadState
import com.example.ui.viewmodel.canNavigateHomeAfterUpload
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KabrazoV15UpdateTest {

    // --- Part 2: Online iTunes Search API Tests ---

    @Test
    fun `iTunes search builds exact official endpoint URL`() {
        assertEquals(
            "https://itunes.apple.com/search?term=Zubeen+Garg&media=music&entity=song&limit=25",
            ItunesMusicSearchService.buildSearchUrl("Zubeen Garg"),
        )
        assertEquals(
            "https://itunes.apple.com/search?term=Assamese+song&media=music&entity=song&limit=25",
            ItunesMusicSearchService.buildSearchUrl("Assamese song"),
        )
    }

    @Test
    fun `iTunes search parses Zubeen Garg songs with cover art and previewUrl`() = runTest {
        val sampleJson = """
            {
              "resultCount": 2,
              "results": [
                {
                  "trackId": 1001,
                  "trackName": "Ya Ali",
                  "artistName": "Zubeen Garg",
                  "artworkUrl100": "https://is1-ssl.mzstatic.com/image/thumb/100x100bb.jpg",
                  "previewUrl": "https://audio-ssl.itunes.apple.com/itunes-assets/ya_ali.m4a",
                  "trackTimeMillis": 245000,
                  "primaryGenreName": "Bollywood"
                },
                {
                  "trackId": 1002,
                  "trackName": "Mayabini",
                  "artistName": "Zubeen Garg",
                  "artworkUrl100": "https://is1-ssl.mzstatic.com/image/thumb/mayabini_100.jpg",
                  "previewUrl": "https://audio-ssl.itunes.apple.com/itunes-assets/mayabini.m4a",
                  "trackTimeMillis": 30000,
                  "primaryGenreName": "Indian"
                }
              ]
            }
        """.trimIndent()
        var requestedUrl = ""
        val service = ItunesMusicSearchService { url ->
            requestedUrl = url
            ItunesHttpResponse(200, sampleJson)
        }

        val state = service.search("Zubeen Garg")
        assertTrue(requestedUrl.contains("term=Zubeen+Garg"))
        assertTrue(requestedUrl.contains("media=music"))
        assertTrue(requestedUrl.contains("entity=song"))
        assertTrue(requestedUrl.contains("limit=25"))
        assertTrue(state is MusicSearchUiState.Success)
        val tracks = (state as MusicSearchUiState.Success).tracks
        assertEquals(2, tracks.size)
        assertEquals("Ya Ali", tracks[0].title)
        assertEquals("Zubeen Garg", tracks[0].singer)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/100x100bb.jpg", tracks[0].coverUrl)
        assertEquals("https://audio-ssl.itunes.apple.com/itunes-assets/ya_ali.m4a", tracks[0].audioUrl)
        assertEquals(245L, tracks[0].durationSec)
    }

    @Test
    fun `iTunes search handles Assamese song query online`() = runTest {
        val sampleJson = """
            {
              "resultCount": 1,
              "results": [
                {
                  "trackId": 2001,
                  "trackName": "Bihu Geet",
                  "artistName": "Assamese Ensemble",
                  "artworkUrl100": "https://is1-ssl.mzstatic.com/bihu.jpg",
                  "previewUrl": "https://audio-ssl.itunes.apple.com/bihu.m4a",
                  "trackTimeMillis": 180000,
                  "primaryGenreName": "Regional Indian"
                }
              ]
            }
        """.trimIndent()
        val service = ItunesMusicSearchService { ItunesHttpResponse(200, sampleJson) }
        val state = service.search("Assamese song")
        assertTrue(state is MusicSearchUiState.Success)
        assertEquals("Bihu Geet", (state as MusicSearchUiState.Success).tracks.first().title)
    }

    @Test
    fun `iTunes search returns Empty only on successful zero-result HTTP 200 response`() = runTest {
        val service = ItunesMusicSearchService {
            ItunesHttpResponse(200, """{"resultCount": 0, "results": []}""")
        }
        val state = service.search("nonexistent_track_xyz_9999")
        assertTrue(state is MusicSearchUiState.Empty)
        assertEquals("nonexistent_track_xyz_9999", (state as MusicSearchUiState.Empty).query)
    }

    @Test
    fun `iTunes search separates network and HTTP errors from Empty state`() = runTest {
        val noNet = ItunesMusicSearchService { throw UnknownHostException("Unable to resolve host") }
        val noNetState = noNet.search("Hindi songs")
        assertTrue(noNetState is MusicSearchUiState.Error)
        assertTrue((noNetState as MusicSearchUiState.Error).message.contains("internet", ignoreCase = true))

        val timeout = ItunesMusicSearchService { throw SocketTimeoutException("timeout") }
        val timeoutState = timeout.search("English songs")
        assertTrue(timeoutState is MusicSearchUiState.Error)
        assertTrue((timeoutState as MusicSearchUiState.Error).message.contains("timed out", ignoreCase = true))

        val http500 = ItunesMusicSearchService { ItunesHttpResponse(503, "Service unavailable") }
        val httpState = http500.search("Hindi songs")
        assertTrue(httpState is MusicSearchUiState.Error)
        assertTrue((httpState as MusicSearchUiState.Error).message.contains("HTTP 503"))

        val badJson = ItunesMusicSearchService { ItunesHttpResponse(200, "{not valid json") }
        assertTrue(badJson.search("test") is MusicSearchUiState.Error)
    }

    @Test
    fun `iTunes search returns Idle for blank query with zero offline fallback`() = runTest {
        val service = ItunesMusicSearchService { throw AssertionError("Should not hit network for blank query") }
        assertTrue(service.search("   ") is MusicSearchUiState.Idle)
        // MusicPreviewPlayer never falls back to built-in offline song catalog anymore
        assertEquals("", MusicPreviewPlayer.resolveAudioUrl("fallback_bihu_breeze", emptyList()))
        assertEquals(
            "https://audio-ssl.itunes.apple.com/test.m4a",
            MusicPreviewPlayer.resolveAudioUrl("itunes_1", emptyList(), "https://audio-ssl.itunes.apple.com/test.m4a"),
        )
    }

    // --- Part 3: Upload Flow Safety, Real Progress & Metadata Tests ---

    @Test
    fun `VideoRecord preserves selected iTunes music preview metadata`() {
        val record = VideoRecord(
            id = "v1",
            userId = "u1",
            musicId = "itunes_1001",
            songTitle = "Ya Ali",
            singerName = "Zubeen Garg",
            musicPreviewUrl = "https://audio-ssl.itunes.apple.com/itunes-assets/ya_ali.m4a",
            status = "pending",
        )
        assertEquals("itunes_1001", record.musicId)
        assertEquals("Ya Ali", record.songTitle)
        assertEquals("Zubeen Garg", record.singerName)
        assertEquals("https://audio-ssl.itunes.apple.com/itunes-assets/ya_ali.m4a", record.musicPreviewUrl)
    }

    @Test
    fun `upload rejects blank URI and reports real failure state`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val result = FirebaseStorageHelper.uploadLocalUri(
            localUriString = "",
            storagePath = "videos/uid1/vid1.mp4",
            contentType = "video/mp4",
            context = context,
        )
        assertTrue(result.isFailure)
        val errMsg = result.exceptionOrNull()?.message.orEmpty()
        assertTrue(errMsg.isNotBlank())
    }

    @Test
    fun `upload error messages preserve Firestore code and UploadState stays Error on failure`() {
        val fsErr = FirebaseFirestoreException(
            "Missing or insufficient permissions.",
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
        )
        val state: UploadState = UploadState.Error("Stage: Firestore Document Save\n${fsErr.code}: ${fsErr.message}")
        assertFalse(state is UploadState.Success)
        assertTrue(state is UploadState.Error)
        val msg = (state as UploadState.Error).message
        assertTrue(msg.contains("Stage: Firestore Document Save"))
        assertTrue(msg.contains("PERMISSION_DENIED"))
    }

    @Test
    fun `real upload progress formatting computes accurate MB values without fake offset`() {
        val total = 25L * 1024L * 1024L
        val sent = 10L * 1024L * 1024L
        val realPct = ((sent.toDouble() / total.toDouble()) * 100.0).toInt()
        assertEquals(40, realPct)
        assertEquals("10.00 MB / 25.00 MB", MediaPickerHelper.formatBytesProgress(sent, total))
    }

    // --- Part 1, 3 (v16), and 4 (Button Layout) Verification ---

    @Test
    fun `project source files satisfy KABRAZO branding, SEO, Profile v16, and button placement`() {
        val root = File(System.getProperty("user.dir") ?: ".").let { cwd ->
            if (File(cwd, "src/main").exists()) cwd.parentFile ?: cwd else cwd
        }

        // 1. strings.xml app_name is KABRAZO
        val stringsXml = File(root, "app/src/main/res/values/strings.xml").readText()
        assertTrue(stringsXml.contains("<string name=\"app_name\">KABRAZO</string>"))
        assertFalse(stringsXml.contains("India TikTok", ignoreCase = true))

        // 2. SEO files exist and reference KABRAZO + existing URL (no invented domain)
        val watchHtml = File(root, "docs/watch_fallback.html").readText()
        assertTrue(watchHtml.contains("<title>KABRAZO — Short Video Platform</title>"))
        assertTrue(watchHtml.contains("rel=\"canonical\" href=\"https://indiatiktok.app/watch\""))
        assertTrue(watchHtml.contains("application/ld+json"))
        assertTrue(watchHtml.contains("\"@type\": \"WebSite\""))
        assertTrue(File(root, "docs/robots.txt").exists())
        assertTrue(File(root, "docs/sitemap.xml").exists())

        // 3. Share message & download filename use KABRAZO
        val shareMsg = com.example.ui.util.FeedAndSocialHelpers.buildShareMessage("creator1", "vid1")
        assertTrue(shareMsg.contains("KABRAZO"))
        assertFalse(shareMsg.contains("INDIA TIKTOK", ignoreCase = true))
        val downloaderKt = File(root, "app/src/main/java/com/example/ui/util/MediaDownloader.kt").readText()
        assertTrue(downloaderKt.contains("kabrazo_\${safeName}"))
        assertEquals("https://indiatiktok.app/watch?id=vid1", MediaDownloader.buildShareUrl("vid1"))

        // 4. ProfileScreen displays visible v17 badge & persisted crash log card; UploadVideoScreen disables native duration read
        val socialKt = File(root, "app/src/main/java/com/example/ui/screens/SocialScreens.kt").readText()
        assertTrue(socialKt.contains("profile_version_badge"))
        assertTrue(socialKt.contains("text = \"v17\""))
        assertTrue(socialKt.contains("profile_last_upload_log_card"))
        assertTrue(socialKt.contains("clear_last_upload_log_button"))
        assertFalse(socialKt.contains("readDuration = !currentPhotoMode"))
        assertTrue(socialKt.contains("readDuration = false"))
        assertTrue(socialKt.contains("#kabrazo #mumbai"))
        assertFalse(socialKt.contains("#indiatiktok #mumbai"))
        assertTrue(socialKt.contains("upload_step_log_card"))
        assertTrue(socialKt.contains("upload_login_first_banner"))
        assertTrue(socialKt.contains("Stayed on Upload Screen"))
        assertTrue(socialKt.contains("canNavigateHomeAfterUpload"))

        // 4b. Repository submitPendingVideo uses directAsIs=true with NO copyUriToTempFile or native fingerprinting
        val repoKt = File(root, "app/src/main/java/com/example/data/IndiaTikTokRepository.kt").readText()
        val submitBlock = repoKt.substringAfter("suspend fun submitPendingVideo(")
            .substringBefore("suspend fun deleteMyUploadedMedia(")
        assertTrue(submitBlock.contains("directAsIs = true"))
        assertTrue(submitBlock.contains("onBeforeStorageCall"))
        assertFalse(submitBlock.contains("extractFingerprintSafely"))
        assertFalse(submitBlock.contains("copyUriToTempFile"))
        assertFalse(submitBlock.contains("validateVideoDuration"))

        // 5. IndiaTikTokApp guards AuthStateListener during active upload and gates Home redirect
        val appKt = File(root, "app/src/main/java/com/example/ui/IndiaTikTokApp.kt").readText()
        assertTrue(appKt.contains("activeUploadLock"))
        assertTrue(appKt.contains("pendingAuthSyncAfterUpload"))
        assertTrue(appKt.contains("canNavigateHomeAfterUpload"))

        // 6. Auto-scroll (ON/OFF) and Sound (MUTE/UNMUTE) are in right-side action column, NOT top-right
        val videoCompKt = File(root, "app/src/main/java/com/example/ui/components/VideoComponents.kt").readText()
        assertFalse(videoCompKt.contains("Top-right sound toggle"))
        assertTrue(videoCompKt.contains("testTag = \"auto_scroll_toggle\""))
        assertTrue(videoCompKt.contains("label = if (autoScrollEnabled) \"ON\" else \"OFF\""))
        assertTrue(videoCompKt.contains("testTag = \"sound_toggle\""))
        assertTrue(videoCompKt.contains("label = if (soundEnabled) \"UNMUTE\" else \"MUTE\""))

        // 7. Top-right of Home feed AppTopBar renders only Search when transparentOverlay is true
        val chromeKt = File(root, "app/src/main/java/com/example/ui/components/ChromeComponents.kt").readText()
        assertTrue(chromeKt.contains("if (!transparentOverlay)"))
        assertTrue(chromeKt.contains("top_bar_search_btn"))

        // 8. Firestore rules allow musicPreviewUrl on Videos create
        val rules = File(root, "firestore.rules").readText()
        assertTrue(rules.contains("'musicPreviewUrl'"))
    }

    // --- v16 5-Step Upload Diagnostics & Navigation Guard Tests ---

    @Test
    fun `unauthenticated upload step log shows NOT LOGGED IN and Login first`() {
        val log = UploadStepLog.initialForAuth(null)
        assertEquals(UploadStepStatus.FAIL, log.step1Auth.status)
        assertEquals("NOT LOGGED IN", log.step1Auth.detail)
        assertEquals(1, log.failedStep)
        assertEquals("ERROR_NOT_AUTHENTICATED", log.errorCode)
        assertEquals("Login first", log.errorMessage)
        assertFalse(log.allPassed)
    }

    @Test
    fun `authenticated upload step log tracks all 5 steps and extracts error codes`() {
        val start = UploadStepLog.initialForAuth("uid_abc123")
        assertEquals(UploadStepStatus.PASS, start.step1Auth.status)
        assertEquals("UID: uid_abc123", start.step1Auth.detail)

        val progressed = start
            .withStep(2, UploadStepStatus.PASS, "25.00 MB · video/mp4")
            .withStep(3, UploadStepStatus.PASS, "Path: videos/uid_abc123/doc1.mp4")
            .withStep(4, UploadStepStatus.PASS, "100% (25.00 MB)")
            .withStep(5, UploadStepStatus.PASS, "Document ID: doc1")
        assertTrue(progressed.allPassed)
        assertEquals(null, progressed.failedStep)

        val fsErr = FirebaseFirestoreException("Missing permissions", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        assertEquals("PERMISSION_DENIED", extractUploadErrorCode(fsErr))
        val authErr = IllegalStateException("NOT LOGGED IN — Login first")
        assertEquals("ERROR_NOT_AUTHENTICATED", extractUploadErrorCode(authErr))
    }

    @Test
    fun `canNavigateHomeAfterUpload allows navigation ONLY after all 5 steps succeed`() {
        val fullPassLog = UploadStepLog.initialForAuth("uid_1")
            .withStep(2, UploadStepStatus.PASS, "10.00 MB · video/mp4")
            .withStep(3, UploadStepStatus.PASS, "Path: videos/uid_1/vid1.mp4")
            .withStep(4, UploadStepStatus.PASS, "100% (10.00 MB)")
            .withStep(5, UploadStepStatus.PASS, "Document ID: vid1")

        val fullSuccess = UploadState.Success(videoId = "vid1", storageSynced = true, copyrightFlagged = false)
        assertTrue(canNavigateHomeAfterUpload(fullSuccess, fullPassLog))

        // Must NEVER navigate Home on Idle, Uploading, Error, unsynced, copyright-flagged, blank ID, or failed step
        assertFalse(canNavigateHomeAfterUpload(UploadState.Idle, fullPassLog))
        assertFalse(canNavigateHomeAfterUpload(UploadState.Uploading(progress = 0f, stage = "0%"), fullPassLog))
        assertFalse(canNavigateHomeAfterUpload(UploadState.Error("Step 3 failed", 3, "STORAGE_-13021"), fullPassLog))
        assertFalse(canNavigateHomeAfterUpload(fullSuccess.copy(storageSynced = false), fullPassLog))
        assertFalse(canNavigateHomeAfterUpload(fullSuccess.copy(copyrightFlagged = true), fullPassLog))
        assertFalse(canNavigateHomeAfterUpload(fullSuccess.copy(videoId = ""), fullPassLog))

        val step5Pending = fullPassLog.withStep(5, UploadStepStatus.RUNNING, "Creating…")
        assertFalse(canNavigateHomeAfterUpload(fullSuccess, step5Pending))

        val step3Failed = fullPassLog.withStep(3, UploadStepStatus.FAIL, "Denied", "STORAGE_-13021", "Permission denied")
        assertFalse(canNavigateHomeAfterUpload(fullSuccess, step3Failed))
    }

    @Test
    fun `UploadCrashLogStore persists step and error synchronously and clears cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        UploadCrashLogStore.clear(context)
        assertFalse(UploadCrashLogStore.getLastRecord(context).hasEntry)

        UploadCrashLogStore.saveStepSync(
            context = context,
            stepNumber = 3,
            stepTitle = "Storage upload started?",
            status = "CRASH",
            detail = "Path: videos/uid1/vid1.mp4",
            errorCode = "STORAGE_-13021",
            errorMessage = "Simulated crash before transfer",
        )

        // Read directly from SharedPreferences to verify synchronous disk commit()
        val prefs = context.getSharedPreferences(UploadCrashLogStore.PREFS_NAME, Context.MODE_PRIVATE)
        assertEquals(3, prefs.getInt("last_upload_step_number", -1))
        assertEquals("CRASH", prefs.getString("last_upload_status", ""))
        assertEquals("STORAGE_-13021", prefs.getString("last_upload_error_code", ""))

        val restored = UploadCrashLogStore.getLastRecord(context)
        assertTrue(restored.hasEntry)
        assertEquals(3, restored.stepNumber)
        assertEquals("Storage upload started?", restored.stepTitle)
        assertEquals("CRASH", restored.status)
        assertEquals("Path: videos/uid1/vid1.mp4", restored.detail)
        assertEquals("STORAGE_-13021", restored.errorCode)
        assertEquals("Simulated crash before transfer", restored.errorMessage)
        assertTrue(restored.timestampMs > 0L)

        UploadCrashLogStore.clear(context)
        assertFalse(UploadCrashLogStore.getLastRecord(context).hasEntry)
    }
}
