package com.example

import com.example.data.FirebaseStorageHelper
import com.example.data.OwnerSystemPolicies
import com.example.data.SeedCatalog
import com.example.data.VideoRecord
import com.example.ui.util.MediaDownloader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StorageAndAppLinksAuditTest {

    @Test
    fun storagePathBuildersSanitizeTraversalAndSpecialChars() {
        val videoPath = FirebaseStorageHelper.buildUserVideoPath("../uid:1", "vid/2..mp4", "MP4")
        assertTrue(videoPath.startsWith("videos/"))
        assertFalse(videoPath.contains(".."))
        assertTrue(videoPath.endsWith(".mp4"))

        val imagePath = FirebaseStorageHelper.buildUserImagePath("user_42", "cover 1", "jpg")
        assertEquals("images/user_42/cover_1.jpg", imagePath)

        val ownerPath = FirebaseStorageHelper.buildOwnerMediaPath("med_1", "../../promo ad.mp4")
        assertTrue(ownerPath.startsWith("owner_media/med_1_"))
        assertFalse(ownerPath.contains(".."))
    }

    @Test
    fun storageValidationEnforcesMimeAndSizeCaps() {
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("video/mp4", 50L * 1024L * 1024L).isSuccess)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("video/mp4", 101L * 1024L * 1024L).isFailure)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("image/jpeg", 9L * 1024L * 1024L).isSuccess)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("image/png", 11L * 1024L * 1024L).isFailure)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("image/webp", 4L * 1024L * 1024L, isAvatar = true).isSuccess)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("image/webp", 6L * 1024L * 1024L, isAvatar = true).isFailure)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("application/pdf", 1024L).isFailure)

        assertEquals("music_audio/trk_1.mp3", FirebaseStorageHelper.buildMusicAudioPath("trk/1", "MP3"))
        assertEquals("music_covers/trk_1.jpg", FirebaseStorageHelper.buildMusicCoverPath("trk/1", "JPG"))
        assertEquals("m4a", FirebaseStorageHelper.inferAudioExtension("audio/mp4"))
        assertEquals("wav", FirebaseStorageHelper.inferAudioExtension("audio/wav"))
        assertTrue(FirebaseStorageHelper.validateMusicAudio("audio/mpeg", 5L * 1024L * 1024L).isSuccess)
        assertTrue(FirebaseStorageHelper.validateMusicAudio("audio/mpeg", 21L * 1024L * 1024L).isFailure)
        assertTrue(FirebaseStorageHelper.validateMusicAudio("video/mp4", 1024L).isFailure)
    }

    @Test
    fun storageUriDetectorsDistinguishLocalFromRemoteHttps() {
        assertTrue(FirebaseStorageHelper.isLocalUploadableUri("content://media/external/video/media/12"))
        assertTrue(FirebaseStorageHelper.isLocalUploadableUri("file:///data/user/0/cache/a.mp4"))
        assertFalse(FirebaseStorageHelper.isLocalUploadableUri("https://firebasestorage.googleapis.com/v0/b/x"))
        assertTrue(FirebaseStorageHelper.isRemoteHttpsUrl("https://firebasestorage.googleapis.com/v0/b/x"))
        assertFalse(FirebaseStorageHelper.isRemoteHttpsUrl("http://insecure.example/a.mp4"))
    }

    @Test
    fun localStorageRulesAndAssetLinksTemplateExistAndStayZeroTrust() {
        val rootDir = File(System.getProperty("user.dir") ?: ".").let {
            if (File(it, "storage.rules").exists()) it else it.parentFile ?: it
        }
        val storageRules = File(rootDir, "storage.rules").readText()
        assertTrue(storageRules.contains("allow read, write: if false;"))
        assertTrue(storageRules.contains(SeedCatalog.OWNER_EMAIL))
        assertTrue(storageRules.contains("email_verified == true"))
        assertTrue(storageRules.contains("isValidId(userId)"))
        assertTrue(storageRules.contains("isSafeFileName(fileName)"))
        assertTrue(storageRules.contains("allow get:"))
        assertTrue(storageRules.contains("allow list:"))
        assertTrue(storageRules.contains("match /videos/{userId}/{fileName}"))
        assertTrue(storageRules.contains("match /images/{userId}/{fileName}"))
        assertTrue(storageRules.contains("match /avatars/{userId}/{fileName}"))
        assertTrue(storageRules.contains("match /owner_media/{fileName}"))
        assertTrue(storageRules.contains("match /music_audio/{fileName}"))
        assertTrue(storageRules.contains("match /music_covers/{fileName}"))
        assertTrue(storageRules.contains("isValidAudioUpload"))

        val firestoreRules = File(rootDir, "firestore.rules").readText()
        assertTrue(firestoreRules.contains("'storagePath'"))
        assertTrue(firestoreRules.contains("'storageSynced'"))
        assertTrue(firestoreRules.contains("'remoteUrl'"))
        assertTrue(firestoreRules.contains("'mediaType'"))
        assertTrue(firestoreRules.contains("'musicId'"))
        assertTrue(firestoreRules.contains("'songTitle'"))
        assertTrue(firestoreRules.contains("'singerName'"))
        assertTrue(firestoreRules.contains("match /MusicTracks/{trackId}"))
        assertTrue(firestoreRules.contains("isValidMusicTrack"))
        assertTrue(firestoreRules.contains("copyrightConfirmed"))
        assertTrue(firestoreRules.contains("existing().userId == request.auth.uid || isOwnerAccount()"))

        val assetLinks = File(rootDir, "docs/assetlinks.json.template").readText()
        assertTrue(assetLinks.contains("com.aistudio.indiatiktok.krntvx"))
        assertTrue(assetLinks.contains("AB:63:82:A5:79:85:C8:B7:60:38:7A:F8:46:95:2E:CB:96:27:1E:D6:33:D7:E1:6A:DC:C7:66:B0:FC:92:00:82"))
    }

    @Test
    fun freeTierNoticeIsHonestAndQuotaErrorsNeverImplyBilling() {
        val notice = FirebaseStorageHelper.FREE_TIER_NOTICE.lowercase()
        assertTrue(notice.contains("free"))
        assertTrue(notice.contains("not unlimited"))
        assertTrue(notice.contains("no automatic charges"))

        assertTrue(FirebaseStorageHelper.isQuotaOrBandwidthError("Storage quota exceeded"))
        assertTrue(FirebaseStorageHelper.isQuotaOrBandwidthError("Bandwidth limit exceeded"))
        assertTrue(FirebaseStorageHelper.isQuotaOrBandwidthError("HTTP 429 Too Many Requests"))
        assertFalse(FirebaseStorageHelper.isQuotaOrBandwidthError("File not found"))

        val mapped = FirebaseStorageHelper.mapStorageError(RuntimeException("Free bandwidth limit exceeded"))
        assertTrue(mapped.lowercase().contains("no charges"))
        assertTrue(mapped.lowercase().contains("off"))
    }

    @Test
    fun photoPostsSupportDownloadValidationViaThumbnailUrl() {
        val photo = VideoRecord(
            id = "photo_1",
            userId = "u1",
            mediaType = "photo",
            videoUrl = "",
            thumbnailUrl = "https://firebasestorage.googleapis.com/v0/b/demo/o/photo.jpg",
            downloadAllowed = true,
        )
        val ok = MediaDownloader.validateDownloadUrl(photo)
        assertTrue(ok.isSuccess)
        assertEquals(photo.thumbnailUrl, ok.getOrNull())

        val blocked = photo.copy(downloadAllowed = false)
        assertTrue(MediaDownloader.validateDownloadUrl(blocked).isFailure)

        val localOnly = photo.copy(thumbnailUrl = "content://media/external/images/12")
        assertTrue(MediaDownloader.validateDownloadUrl(localOnly).isFailure)
    }

    @Test
    fun adsPaymentsAndMonetizationRemainStrictlyOffByDefault() {
        val cfg = OwnerSystemPolicies.defaultConfig()
        assertFalse(cfg.monetizationEnabled)
        assertFalse(cfg.automaticMonetizationEnabled)
        assertFalse(cfg.advertisementsEnabled)
        assertFalse(cfg.automaticCampaignActivationEnabled)
        assertFalse(cfg.creatorPaymentsEnabled)
        assertFalse(cfg.automaticPaymentsEnabled)
        assertFalse(cfg.adSchedulingEnabled)
        assertFalse(cfg.adPlaybackEnabled)
    }
}
