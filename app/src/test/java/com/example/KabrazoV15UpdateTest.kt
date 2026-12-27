package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.ChunkedResumableUploader
import com.example.data.ChunkedUploadHttpException
import com.example.data.ChunkedUploadRequest
import com.example.data.ChunkedUploadResponse
import com.example.data.CloudinaryChunkRequest
import com.example.data.CloudinaryChunkResponse
import com.example.data.CloudinaryUploadHttpException
import com.example.data.CloudinaryUploadTransport
import com.example.data.CloudinaryVideoUploader
import com.example.data.FirebaseStorageHelper
import com.example.data.ItunesHttpResponse
import com.example.data.ItunesMusicSearchService
import com.example.data.MusicSearchUiState
import com.example.data.ResumableUploadTransport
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
    fun `project source files satisfy KABRAZO branding, SEO, Profile v18, and button placement`() {
        val root = File(System.getProperty("user.dir") ?: ".").let { cwd ->
            if (File(cwd, "src/main").exists()) cwd.parentFile ?: cwd else cwd
        }

        // 1. strings.xml app_name is KABRAZO
        val stringsXml = File(root, "app/src/main/res/values/strings.xml").readText()
        assertTrue(stringsXml.contains("<string name=\"app_name\">KABRAZO</string>"))
        assertFalse(stringsXml.contains("India TikTok", ignoreCase = true))

        // 2. SEO files exist and reference KABRAZO + hosted watch page (fake indiatiktok.app removed)
        val watchHtml = File(root, "docs/watch_fallback.html").readText()
        assertTrue(watchHtml.contains("<title>KABRAZO — Short Video Platform</title>"))
        assertTrue(watchHtml.contains("rel=\"canonical\" href=\"https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch.html\""))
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
        assertEquals("https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch.html?v=vid1", MediaDownloader.buildShareUrl("vid1"))

        // 4. ProfileScreen displays visible v18 badge & persisted crash log card; UploadVideoScreen disables native duration read
        val socialKt = File(root, "app/src/main/java/com/example/ui/screens/SocialScreens.kt").readText()
        assertTrue(socialKt.contains("profile_version_badge"))
        assertTrue(socialKt.contains("text = \"v18\""))
        assertTrue(socialKt.contains("Max size: 500 MB"))
        assertTrue(socialKt.contains("3 minutes"))
        assertTrue(socialKt.contains("profile_last_upload_log_card"))
        assertTrue(socialKt.contains("clear_last_upload_log_button"))
        assertFalse(socialKt.contains("readDuration = !currentPhotoMode"))
        assertTrue(socialKt.contains("readDuration = false"))
        // Video-only upload screen checks (profile avatar picker remains separate)
        val uploadSection = socialKt.substringAfter("fun UploadVideoScreen(").substringBefore("@Composable\nprivate fun LastUploadCrashLogCard(")
        assertFalse(uploadSection.contains("upload_mode_photo"))
        assertFalse(uploadSection.contains("ImageOnly"))
        assertFalse(uploadSection.contains("PHOTO_MIME_TYPES"))
        assertFalse(uploadSection.contains("allFilesPicker.launch(\"*/*\")"))
        assertTrue(uploadSection.contains("allFilesPicker.launch(\"video/*\")"))
        assertTrue(uploadSection.contains("VIDEO_ONLY_MESSAGE"))
        val profileAvatarSection = socialKt.substringAfter("avatarPicker.launch(")
        assertTrue(profileAvatarSection.contains("ImageOnly"))
        val ownerMediaKt = File(root, "app/src/main/java/com/example/ui/screens/owner/OwnerMediaUploadDeleteTab.kt").readText()
        assertFalse(ownerMediaKt.contains("owner_pick_image_button"))
        assertFalse(ownerMediaKt.contains("ImageOnly"))
        assertFalse(ownerMediaKt.contains("PHOTO_MIME_TYPES"))
        assertFalse(ownerMediaKt.contains("allFilesLauncher.launch(\"*/*\")"))
        assertTrue(ownerMediaKt.contains("VIDEO_ONLY_MESSAGE"))
        assertTrue(socialKt.contains("#kabrazo #mumbai"))
        assertFalse(socialKt.contains("#indiatiktok #mumbai"))
        assertTrue(socialKt.contains("upload_step_log_card"))
        assertTrue(socialKt.contains("upload_login_first_banner"))
        assertTrue(socialKt.contains("Stayed on Upload Screen"))
        assertTrue(socialKt.contains("canNavigateHomeAfterUpload"))

        // 4b. Repository submitPendingVideo uses CloudinaryVideoUploader and saves secure_url + public_id with NO native fingerprinting
        val repoKt = File(root, "app/src/main/java/com/example/data/IndiaTikTokRepository.kt").readText()
        val submitBlock = repoKt.substringAfter("suspend fun submitPendingVideo(")
            .substringBefore("suspend fun deleteMyUploadedMedia(")
        assertTrue(submitBlock.contains("CloudinaryVideoUploader.uploadVideoUri"))
        assertTrue(submitBlock.contains("\"secure_url\" to"))
        assertTrue(submitBlock.contains("\"public_id\" to"))
        assertTrue(submitBlock.contains("onBeforeCall"))
        assertFalse(submitBlock.contains("extractFingerprintSafely"))
        assertFalse(submitBlock.contains("copyUriToTempFile"))
        assertFalse(submitBlock.contains("validateVideoDuration"))
        // Owner video uploads also route to Cloudinary while profile avatar stays on Firebase Storage
        val ownerUploadBlock = repoKt.substringAfter("suspend fun uploadOwnerMediaRecord(")
            .substringBefore("suspend fun deleteOwnerMediaRecord(")
        assertTrue(ownerUploadBlock.contains("CloudinaryVideoUploader.uploadVideoUri"))
        val avatarBlock = repoKt.substringAfter("suspend fun uploadMyAvatar(")
            .substringBefore("suspend fun moderateVideo(")
        assertTrue(avatarBlock.contains("FirebaseStorageHelper.uploadLocalUri"))
        assertFalse(avatarBlock.contains("CloudinaryVideoUploader"))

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

        // 8. Firestore rules allow musicPreviewUrl, secure_url, public_id, and 180s duration; Storage rules allow 500 MB (524288000 bytes)
        val rules = File(root, "firestore.rules").readText()
        assertTrue(rules.contains("'musicPreviewUrl'"))
        assertTrue(rules.contains("'secure_url'"))
        assertTrue(rules.contains("'public_id'"))
        assertTrue(rules.contains("incoming().durationSec <= 180"))
        assertTrue(rules.contains("data.sizeBytes <= 524288000"))
        val storageRules = File(root, "storage.rules").readText()
        assertTrue(storageRules.contains("request.resource.size <= 524288000"))

        // 9. No full-file Base64, readBytes, or API secrets in executable code of upload helpers
        fun stripCommentLines(src: String): String =
            src.lineSequence()
                .map { it.trimStart() }
                .filterNot { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") }
                .joinToString("\n")
        val helperCode = stripCommentLines(File(root, "app/src/main/java/com/example/data/FirebaseStorageHelper.kt").readText())
        val uploaderCode = stripCommentLines(File(root, "app/src/main/java/com/example/data/ChunkedResumableUploader.kt").readText())
        val cloudinaryCode = stripCommentLines(File(root, "app/src/main/java/com/example/data/CloudinaryVideoUploader.kt").readText())
        assertFalse(helperCode.contains("Base64"))
        assertFalse(helperCode.contains("readBytes("))
        assertFalse(uploaderCode.contains("Base64"))
        assertFalse(uploaderCode.contains("readBytes("))
        assertTrue(uploaderCode.contains("setFixedLengthStreamingMode"))
        assertFalse(cloudinaryCode.contains("Base64"))
        assertFalse(cloudinaryCode.contains("readBytes("))
        assertFalse(cloudinaryCode.contains("api_secret", ignoreCase = true))
        assertFalse(cloudinaryCode.contains("api_key", ignoreCase = true))
        assertTrue(cloudinaryCode.contains("setFixedLengthStreamingMode"))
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

    // --- v18: 500 MB / 3 min limits & real >100 MB (105 MB) chunked resumable upload test ---

    @Test
    fun `v18 accepts 101 MB and 59s videos up to 500 MB and 180 seconds`() {
        val oneHundredOneMb = 101L * 1024L * 1024L
        val fiveHundredMb = 500L * 1024L * 1024L
        assertEquals(fiveHundredMb, FirebaseStorageHelper.MAX_VIDEO_BYTES)
        assertEquals(180L, FirebaseStorageHelper.MAX_VIDEO_DURATION_SEC)

        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("video/mp4", oneHundredOneMb, fileName = "phone_59s.mp4").isSuccess)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("video/mp4", fiveHundredMb, fileName = "max_500mb.mp4").isSuccess)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("video/mp4", fiveHundredMb + 1L, fileName = "over_500mb.mp4").isFailure)

        assertTrue(FirebaseStorageHelper.validateVideoDuration(59L).isSuccess)
        assertTrue(FirebaseStorageHelper.validateVideoDuration(180L).isSuccess)
        assertTrue(FirebaseStorageHelper.validateVideoDuration(181L).isFailure)

        val http403 = ChunkedUploadHttpException(403, "Permission denied")
        assertEquals("STORAGE_HTTP_403", extractUploadErrorCode(http403))
    }

    @Test
    fun `photo upload is rejected with Sirf video upload hoga while profile avatar stays allowed`() {
        val jpgReject = FirebaseStorageHelper.validateUploadSizeAndMime("image/jpeg", 500_000L, isAvatar = false, fileName = "pic.jpg")
        assertTrue(jpgReject.isFailure)
        assertEquals("Sirf video upload hoga", jpgReject.exceptionOrNull()?.message)

        val pngReject = FirebaseStorageHelper.validateUploadSizeAndMime("image/png", 500_000L, isAvatar = false, fileName = "pic.png")
        assertTrue(pngReject.isFailure)
        assertEquals("Sirf video upload hoga", pngReject.exceptionOrNull()?.message)

        val heicByExtReject = FirebaseStorageHelper.validateUploadSizeAndMime("application/octet-stream", 500_000L, isAvatar = false, fileName = "cam.heic")
        assertTrue(heicByExtReject.isFailure)
        assertEquals("Sirf video upload hoga", heicByExtReject.exceptionOrNull()?.message)

        // Profile photo (avatar) change must remain allowed
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("image/jpeg", 500_000L, isAvatar = true, fileName = "avatar.jpg").isSuccess)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("image/png", 500_000L, isAvatar = true, fileName = "avatar.png").isSuccess)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("video/mp4", 500_000L, isAvatar = true, fileName = "clip.mp4").isFailure)
    }

    @Test
    fun `ChunkedResumableUploader streams real 105 MB file in 512 KB chunks with progress and resume`() = runTest {
        val totalBytes = 105L * 1024L * 1024L + 12345L // > 100 MB non-aligned size
        val tmpFile = File.createTempFile("kabrazo_test_105mb_", ".mp4")
        try {
            // Write a real 105+ MB file to disk using a 1 MB buffer
            val pattern = ByteArray(1024 * 1024) { idx -> (idx * 31 % 251).toByte() }
            tmpFile.outputStream().use { out ->
                var written = 0L
                while (written < totalBytes) {
                    val toWrite = minOf(pattern.size.toLong(), totalBytes - written).toInt()
                    out.write(pattern, 0, toWrite)
                    written += toWrite
                }
            }
            assertEquals(totalBytes, tmpFile.length())

            var serverOffset = 0L
            var chunkCalls = 0
            var injectedFailure = false
            var queryCalls = 0
            var maxSingleChunkLen = 0
            var finalized = false
            val progressSnapshots = mutableListOf<Int>()

            val transport = object : ResumableUploadTransport {
                override fun startSession(
                    endpointUrl: String,
                    idToken: String,
                    storagePath: String,
                    contentType: String,
                    totalBytes: Long,
                ): ChunkedUploadResponse {
                    assertTrue(endpointUrl.contains("uploadType=resumable"))
                    assertEquals("Bearer".let { "fake_token" }, idToken)
                    return ChunkedUploadResponse(
                        statusCode = 200,
                        uploadUrl = "https://firebasestorage.googleapis.com/session/test105mb",
                    )
                }

                override fun uploadChunk(
                    sessionUrl: String,
                    idToken: String,
                    offset: Long,
                    chunkBuffer: ByteArray,
                    chunkStart: Int,
                    chunkLength: Int,
                    finalize: Boolean,
                ): ChunkedUploadResponse {
                    chunkCalls++
                    if (chunkLength > maxSingleChunkLen) maxSingleChunkLen = chunkLength
                    assertTrue("Chunk exceeds 512 KB!", chunkLength <= ChunkedResumableUploader.DEFAULT_CHUNK_SIZE_BYTES)
                    assertEquals("Offset mismatch at chunk $chunkCalls", serverOffset, offset)

                    // Simulate one transient network failure around chunk #50 (~25 MB) to verify resume
                    if (chunkCalls == 50 && !injectedFailure) {
                        injectedFailure = true
                        throw java.io.IOException("Simulated transient 4G drop")
                    }

                    serverOffset += chunkLength
                    return if (finalize) {
                        finalized = true
                        ChunkedUploadResponse(
                            statusCode = 200,
                            body = """{"name":"videos/uid1/vid105.mp4","downloadTokens":"tok_abc_123"}""",
                            uploadStatus = "final",
                            sizeReceived = serverOffset,
                        )
                    } else {
                        assertEquals("Non-final chunk must be multiple of 256 KiB", 0, chunkLength % ChunkedResumableUploader.GCS_MIN_CHUNK_MULTIPLE)
                        ChunkedUploadResponse(
                            statusCode = 308,
                            uploadStatus = "active",
                            sizeReceived = serverOffset,
                        )
                    }
                }

                override fun queryOffset(sessionUrl: String, idToken: String): ChunkedUploadResponse {
                    queryCalls++
                    return ChunkedUploadResponse(
                        statusCode = 308,
                        uploadStatus = "active",
                        sizeReceived = serverOffset,
                    )
                }
            }

            val req = ChunkedUploadRequest(
                bucket = "gen-lang-client-0412344879.firebasestorage.app",
                storagePath = "videos/uid1/vid105.mp4",
                contentType = "video/mp4",
                idToken = "fake_token",
                totalBytes = totalBytes,
            )

            val runtime = Runtime.getRuntime()
            runtime.gc()
            val heapBefore = runtime.totalMemory() - runtime.freeMemory()
            var peakHeap = heapBefore

            val res = ChunkedResumableUploader.uploadStream(
                request = req,
                openStream = { tmpFile.inputStream() },
                transport = transport,
                onProgress = { fraction, sent, total ->
                    val used = runtime.totalMemory() - runtime.freeMemory()
                    if (used > peakHeap) peakHeap = used
                    val pct = (fraction * 100f).toInt()
                    if (progressSnapshots.isEmpty() || progressSnapshots.last() != pct) {
                        progressSnapshots.add(pct)
                    }
                    assertTrue(sent <= total)
                },
            )

            assertTrue("Upload failed: ${res.exceptionOrNull()?.message}", res.isSuccess)
            val outcome = res.getOrThrow()
            assertEquals("videos/uid1/vid105.mp4", outcome.storagePath)
            assertTrue(outcome.downloadUrl.contains("token=tok_abc_123"))
            assertEquals(totalBytes, serverOffset)
            assertTrue(finalized)
            assertTrue("Expected retry query after simulated drop", queryCalls == 1)
            assertTrue("Expected > 200 chunks for 105 MB at 512 KB, got $chunkCalls", chunkCalls >= 211)
            assertEquals(ChunkedResumableUploader.DEFAULT_CHUNK_SIZE_BYTES, maxSingleChunkLen)
            assertEquals(0, progressSnapshots.first())
            assertEquals(100, progressSnapshots.last())
            val heapGrowthMb = (peakHeap - heapBefore) / (1024L * 1024L)
            assertTrue("Heap grew too much (${heapGrowthMb} MB) for constant-chunk upload!", heapGrowthMb < 64L)
            println("TEST_105MB_RESULT: totalBytes=$totalBytes, chunks=$chunkCalls, maxChunkBytes=$maxSingleChunkLen, retriesQueried=$queryCalls, heapGrowthMb=$heapGrowthMb, progressSteps=${progressSnapshots.size}")
        } finally {
            tmpFile.delete()
        }
    }

    // --- Cloudinary Unsigned Chunked Video Upload Tests ---

    @Test
    fun `CloudinaryVideoUploader uses exact unsigned endpoint, cloud name, preset, and no API secret`() {
        assertEquals("qjgj6a3a", CloudinaryVideoUploader.CLOUD_NAME)
        assertEquals("india_tiktok_upload", CloudinaryVideoUploader.UPLOAD_PRESET)
        assertEquals(
            "https://api.cloudinary.com/v1_1/qjgj6a3a/video/upload",
            CloudinaryVideoUploader.UPLOAD_ENDPOINT,
        )
        assertTrue(
            "Chunk size must be >= Cloudinary 5 MB minimum",
            CloudinaryVideoUploader.DEFAULT_CHUNK_SIZE_BYTES >= CloudinaryVideoUploader.MIN_CLOUDINARY_CHUNK_BYTES,
        )
        val record = VideoRecord(
            id = "vid_cloud_1",
            userId = "uid_1",
            videoUrl = "https://res.cloudinary.com/qjgj6a3a/video/upload/v1/sample.mp4",
            secure_url = "https://res.cloudinary.com/qjgj6a3a/video/upload/v1/sample.mp4",
            public_id = "kabrazo/sample_id",
        )
        assertEquals("https://res.cloudinary.com/qjgj6a3a/video/upload/v1/sample.mp4", record.secure_url)
        assertEquals("kabrazo/sample_id", record.public_id)
    }

    @Test
    fun `CloudinaryVideoUploader chunks large video with Content-Range, retries transient errors, reports progress, and parses result`() = runTest {
        val chunkSize = 6 * 1024 * 1024 // 6 MB
        val totalBytes = 14L * 1024L * 1024L + 777L // 3 chunks: 6 MB, 6 MB, ~2 MB
        val tmpFile = File.createTempFile("kabrazo_cloud_14mb_", ".mp4")
        try {
            val pattern = ByteArray(1024 * 1024) { idx -> ((idx * 17) % 251).toByte() }
            tmpFile.outputStream().use { out ->
                var written = 0L
                while (written < totalBytes) {
                    val toWrite = minOf(pattern.size.toLong(), totalBytes - written).toInt()
                    out.write(pattern, 0, toWrite)
                    written += toWrite
                }
            }

            val observedRanges = mutableListOf<String>()
            val observedUploadIds = mutableSetOf<String>()
            var attemptCount = 0
            var injectedIoError = false
            var injected503Error = false
            val progressSnapshots = mutableListOf<Int>()

            val transport = object : CloudinaryUploadTransport {
                override fun uploadChunk(
                    request: CloudinaryChunkRequest,
                    onBytesWritten: (Int) -> Unit,
                ): CloudinaryChunkResponse {
                    attemptCount++
                    assertEquals("https://api.cloudinary.com/v1_1/qjgj6a3a/video/upload", request.endpointUrl)
                    assertEquals("india_tiktok_upload", request.uploadPreset)
                    assertTrue("Files > 6 MB must use chunked upload", request.isChunked)
                    observedUploadIds.add(request.uniqueUploadId)

                    // Simulate transient network drop on chunk 1
                    if (request.rangeStart == 0L && !injectedIoError) {
                        injectedIoError = true
                        onBytesWritten(request.chunkLength / 4)
                        throw java.io.IOException("Simulated transient 4G disconnect")
                    }
                    // Simulate transient HTTP 503 on chunk 2
                    if (request.rangeStart == chunkSize.toLong() && !injected503Error) {
                        injected503Error = true
                        return CloudinaryChunkResponse(503, """{"error":{"message":"Temporary service unavailable"}}""")
                    }

                    // Stream byte-level progress
                    onBytesWritten(request.chunkLength / 2)
                    onBytesWritten(request.chunkLength - request.chunkLength / 2)

                    observedRanges.add("${request.rangeStart}-${request.rangeEndInclusive}/${request.totalBytes}")
                    val isFinal = request.rangeEndInclusive == totalBytes - 1L
                    return if (isFinal) {
                        CloudinaryChunkResponse(
                            statusCode = 200,
                            body = """{"secure_url":"https://res.cloudinary.com/qjgj6a3a/video/upload/v1700/kabrazo_test.mp4","public_id":"kabrazo_test","bytes":$totalBytes,"duration":42.5}""",
                        )
                    } else {
                        CloudinaryChunkResponse(statusCode = 200, body = """{"done":false}""")
                    }
                }
            }

            val res = CloudinaryVideoUploader.uploadStream(
                openStream = { tmpFile.inputStream() },
                totalBytes = totalBytes,
                fileName = "phone_clip.mp4",
                contentType = "video/mp4",
                chunkSizeBytes = chunkSize,
                maxRetriesPerChunk = 3,
                retryBackoffMs = 0L,
                transport = transport,
                onProgress = { fraction, sent, total ->
                    assertTrue(sent <= total)
                    val pct = (fraction * 100f).toInt()
                    if (progressSnapshots.isEmpty() || progressSnapshots.last() != pct) {
                        progressSnapshots.add(pct)
                    }
                },
            )

            assertTrue("Expected success, got ${res.exceptionOrNull()?.message}", res.isSuccess)
            val result = res.getOrThrow()
            assertEquals("https://res.cloudinary.com/qjgj6a3a/video/upload/v1700/kabrazo_test.mp4", result.secureUrl)
            assertEquals("kabrazo_test", result.publicId)
            assertEquals(totalBytes, result.bytes)
            assertEquals(1, observedUploadIds.size)
            assertEquals(3, observedRanges.size)
            assertEquals("0-${chunkSize - 1}/$totalBytes", observedRanges[0])
            assertEquals("$chunkSize-${chunkSize * 2 - 1}/$totalBytes", observedRanges[1])
            assertEquals("${chunkSize * 2}-${totalBytes - 1}/$totalBytes", observedRanges[2])
            assertEquals(5, attemptCount) // 3 chunks + 1 IO retry + 1 HTTP 503 retry
            assertEquals(0, progressSnapshots.first())
            assertEquals(100, progressSnapshots.last())
        } finally {
            tmpFile.delete()
        }
    }

    @Test
    fun `CloudinaryVideoUploader uploads small video as single POST and fails immediately on HTTP 400 or missing fields`() = runTest {
        val smallBytes = ByteArray(1024) { 7 }
        var smallCallCount = 0
        val smallOk = CloudinaryVideoUploader.uploadStream(
            openStream = { smallBytes.inputStream() },
            totalBytes = smallBytes.size.toLong(),
            fileName = "short.mp4",
            contentType = "video/mp4",
            retryBackoffMs = 0L,
            transport = object : CloudinaryUploadTransport {
                override fun uploadChunk(
                    request: CloudinaryChunkRequest,
                    onBytesWritten: (Int) -> Unit,
                ): CloudinaryChunkResponse {
                    smallCallCount++
                    assertFalse("Small file <= 6 MB should upload in a single multipart POST", request.isChunked)
                    onBytesWritten(request.chunkLength)
                    return CloudinaryChunkResponse(
                        200,
                        """{"secure_url":"https://res.cloudinary.com/qjgj6a3a/video/upload/v1/short.mp4","public_id":"short_1","bytes":1024}""",
                    )
                }
            },
        )
        assertTrue(smallOk.isSuccess)
        assertEquals(1, smallCallCount)

        // HTTP 400 must NOT retry and must expose exact Cloudinary error code + message
        var err400Calls = 0
        val err400 = CloudinaryVideoUploader.uploadStream(
            openStream = { smallBytes.inputStream() },
            totalBytes = smallBytes.size.toLong(),
            fileName = "short.mp4",
            contentType = "video/mp4",
            maxRetriesPerChunk = 3,
            retryBackoffMs = 0L,
            transport = object : CloudinaryUploadTransport {
                override fun uploadChunk(
                    request: CloudinaryChunkRequest,
                    onBytesWritten: (Int) -> Unit,
                ): CloudinaryChunkResponse {
                    err400Calls++
                    return CloudinaryChunkResponse(
                        400,
                        """{"error":{"message":"Upload preset not found"}}""",
                    )
                }
            },
        )
        assertTrue(err400.isFailure)
        assertEquals(1, err400Calls)
        val cause = err400.exceptionOrNull()
        assertTrue(cause is CloudinaryUploadHttpException)
        assertEquals("CLOUDINARY_HTTP_400", extractUploadErrorCode(cause))
        assertTrue(cause?.message.orEmpty().contains("Upload preset not found"))

        // Missing secure_url/public_id must fail cleanly
        val missingFields = CloudinaryVideoUploader.uploadStream(
            openStream = { smallBytes.inputStream() },
            totalBytes = smallBytes.size.toLong(),
            fileName = "short.mp4",
            contentType = "video/mp4",
            retryBackoffMs = 0L,
            transport = object : CloudinaryUploadTransport {
                override fun uploadChunk(
                    request: CloudinaryChunkRequest,
                    onBytesWritten: (Int) -> Unit,
                ): CloudinaryChunkResponse = CloudinaryChunkResponse(200, """{"bytes":1024}""")
            },
        )
        assertTrue(missingFields.isFailure)
        assertTrue(missingFields.exceptionOrNull()?.message.orEmpty().contains("secure_url"))
    }

    @Test
    fun `no unsafe UploadState casts exist in main source and upload success clears pending state and refreshes profile videos`() {
        val root = File(System.getProperty("user.dir") ?: ".").let { cwd ->
            if (File(cwd, "src/main").exists()) cwd.parentFile ?: cwd else cwd
        }
        val mainDir = File(root, "app/src/main")
        val unsafeCastRegex = Regex("""\bas\s+UploadState\.""")
        val offending = mutableListOf<String>()
        mainDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText()
                if (unsafeCastRegex.containsMatchIn(text)) {
                    offending.add(file.relativeTo(root).path)
                }
            }
        assertTrue("Unsafe 'as UploadState.' cast found in: $offending", offending.isEmpty())

        val socialKt = File(root, "app/src/main/java/com/example/ui/screens/SocialScreens.kt").readText()
        assertTrue(socialKt.contains("val currentUploadState = uploadState"))
        assertTrue(socialKt.contains("when (val st = currentUploadState)"))
        assertTrue(socialKt.contains("(currentUploadState as? UploadState.Uploading)"))
        assertTrue(socialKt.contains("fun clearPendingUpload()"))
        assertTrue(socialKt.contains("vm.refreshProfileVideos()"))

        val vmKt = File(root, "app/src/main/java/com/example/ui/viewmodel/AppViewModel.kt").readText()
        assertTrue(vmKt.contains("fun refreshProfileVideos()"))
        assertTrue(vmKt.contains("_profileVideosRefreshTrigger"))
        assertTrue(vmKt.contains(".flatMapLatest { repository.observeMyVideos(currentUserId) }"))
        // Ensure refreshProfileVideos() is invoked inside uploadVideo success branch before UploadState.Success
        val successIdx = vmKt.indexOf("_uploadState.value = UploadState.Success(")
        assertTrue(successIdx > 0)
        val precedingWindow = vmKt.substring((successIdx - 200).coerceAtLeast(0), successIdx)
        assertTrue(precedingWindow.contains("refreshProfileVideos()"))
    }

    @Test
    fun `video scaling preserves aspect ratio without stretching, autoplay and autoscroll use live state, and fake domain is removed`() {
        // Portrait 9:16 video on 1080x2400 portrait phone -> fills full screen (center-crop) with exact 9:16 aspect
        val portraitOnPhone = com.example.ui.util.FeedAndSocialHelpers.computeVideoScale(1080f, 2400f, 1080f, 1920f)
        assertTrue(portraitOnPhone.useCenterCrop)
        assertEquals(9f / 16f, (1080f * portraitOnPhone.scaleX) / (2400f * portraitOnPhone.scaleY), 0.005f)
        assertTrue(1080f * portraitOnPhone.scaleX >= 1079f && 2400f * portraitOnPhone.scaleY >= 2399f)

        // Tall 9:21 portrait video on 1080x2400 phone -> fills full screen with exact 9:21 aspect
        val tallOnPhone = com.example.ui.util.FeedAndSocialHelpers.computeVideoScale(1080f, 2400f, 900f, 2100f)
        assertTrue(tallOnPhone.useCenterCrop)
        assertEquals(9f / 21f, (1080f * tallOnPhone.scaleX) / (2400f * tallOnPhone.scaleY), 0.005f)

        // Landscape 16:9 video on 1080x2400 portrait phone -> center-fit (no extreme zoom, no stretching)
        val landscapeOnPhone = com.example.ui.util.FeedAndSocialHelpers.computeVideoScale(1080f, 2400f, 1920f, 1080f)
        assertFalse(landscapeOnPhone.useCenterCrop)
        assertEquals(16f / 9f, (1080f * landscapeOnPhone.scaleX) / (2400f * landscapeOnPhone.scaleY), 0.005f)
        assertTrue(1080f * landscapeOnPhone.scaleX <= 1081f && 2400f * landscapeOnPhone.scaleY <= 2401f)

        // Landscape 16:9 video on 1920x1200 tablet -> fills full screen (center-crop) with exact 16:9 aspect
        val landscapeOnTablet = com.example.ui.util.FeedAndSocialHelpers.computeVideoScale(1920f, 1200f, 1920f, 1080f)
        assertTrue(landscapeOnTablet.useCenterCrop)
        assertEquals(16f / 9f, (1920f * landscapeOnTablet.scaleX) / (1200f * landscapeOnTablet.scaleY), 0.005f)

        // Square 1:1 video on 1080x2400 phone -> center-fit with exact 1:1 aspect
        val squareOnPhone = com.example.ui.util.FeedAndSocialHelpers.computeVideoScale(1080f, 2400f, 1080f, 1080f)
        assertFalse(squareOnPhone.useCenterCrop)
        assertEquals(1f, (1080f * squareOnPhone.scaleX) / (2400f * squareOnPhone.scaleY), 0.005f)

        // Verify source files for all 3 fixes
        val root = File(System.getProperty("user.dir") ?: ".").let { cwd ->
            if (File(cwd, "src/main").exists()) cwd.parentFile ?: cwd else cwd
        }
        val videoComp = File(root, "app/src/main/java/com/example/ui/components/VideoComponents.kt").readText()
        assertTrue(videoComp.contains("TextureView(ctx)"))
        assertFalse(videoComp.contains("VideoView(ctx)"))
        assertTrue(videoComp.contains("computeVideoScale("))
        assertTrue(videoComp.contains("rememberUpdatedState(autoScrollEnabled)"))
        assertTrue(videoComp.contains("rememberUpdatedState(onVideoCompleted)"))
        assertTrue(videoComp.contains("video.videoUrl.ifBlank { video.secure_url }"))

        val feedScreens = File(root, "app/src/main/java/com/example/ui/screens/FeedScreens.kt").readText()
        assertTrue(feedScreens.contains("rememberUpdatedState(autoScrollEnabled)"))
        assertTrue(feedScreens.contains("pagerState.animateScrollToPage(nextPage)"))

        // Verify fake indiatiktok.app domain is gone from app/src/main, docs, and web
        val checkDirs = listOf(File(root, "app/src/main"), File(root, "docs"), File(root, "web"))
        val fakeDomainHits = mutableListOf<String>()
        checkDirs.forEach { dir ->
            dir.walkTopDown()
                .filter { it.isFile && it.extension in setOf("kt", "xml", "html", "js", "txt", "json") }
                .forEach { f ->
                    val content = f.readText()
                    if (content.contains("indiatiktok.app") || content.contains("gen-lang-client-0412344879.web.app")) {
                        fakeDomainHits.add(f.relativeTo(root).path)
                    }
                }
        }
        assertTrue("Old share domain still present in: $fakeDomainHits", fakeDomainHits.isEmpty())

        // Verify web/watch.html exists with video player + Download KABRAZO APK button and SW precache
        val watchPage = File(root, "web/watch.html").readText()
        assertTrue(watchPage.contains("<video id=\"shared-video\""))
        assertTrue(watchPage.contains("Download KABRAZO APK"))
        assertTrue(watchPage.contains("https://github.com/namasudrakaruna91-oss/india-tiktok-app/releases/latest/download/KABRAZO.apk"))
        assertFalse(watchPage.contains("./downloads/kabrazo.apk"))
        assertFalse(watchPage.contains("APK download link has not been set yet"))
        assertTrue(File(root, "web/sw.js").readText().contains("\"./watch.html\""))
        val rules = File(root, "firestore.rules").readText()
        assertTrue(rules.contains("allow get: if isValidId(videoId) && (existing().status == 'approved'"))
    }
}
