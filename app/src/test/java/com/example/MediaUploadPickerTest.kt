package com.example

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.data.FirebaseStorageHelper
import com.example.data.OwnerSystemPolicies
import com.example.data.SeedCatalog
import com.example.ui.navigation.AppRoute
import com.example.ui.util.MediaPickerHelper
import com.google.firebase.storage.StorageException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaUploadPickerTest {

    @Test
    fun `photo picker MIME array covers standard Android gallery and camera formats`() {
        val mimes = MediaPickerHelper.PHOTO_MIME_TYPES.toSet()
        assertTrue(mimes.contains("image/*"))
        assertTrue(mimes.contains("image/jpeg"))
        assertTrue(mimes.contains("image/png"))
        assertTrue(mimes.contains("image/webp"))
        assertTrue(mimes.contains("image/gif"))
        assertTrue(mimes.contains("image/heic"))
        assertTrue(mimes.contains("image/heif"))
    }

    @Test
    fun `video picker MIME array covers standard Android video formats`() {
        val mimes = MediaPickerHelper.VIDEO_MIME_TYPES.toSet()
        assertTrue(mimes.contains("video/*"))
        assertTrue(mimes.contains("video/mp4"))
        assertTrue(mimes.contains("video/webm"))
        assertTrue(mimes.contains("video/quicktime"))
        assertTrue(mimes.contains("video/3gpp"))
        assertTrue(mimes.contains("video/x-matroska"))
    }

    @Test
    fun `audio picker MIME array includes explicit MP3 and Android audio aliases`() {
        val mimes = MediaPickerHelper.AUDIO_MIME_TYPES.toSet()
        assertTrue(mimes.contains("audio/*"))
        assertTrue(mimes.contains("audio/mpeg"))
        assertTrue(mimes.contains("audio/mp3"))
        assertTrue(mimes.contains("audio/x-mpeg"))
        assertTrue(mimes.contains("audio/mp4"))
        assertTrue(mimes.contains("audio/m4a"))
        assertTrue(mimes.contains("audio/x-m4a"))
        assertTrue(mimes.contains("audio/aac"))
        assertTrue(mimes.contains("audio/wav"))
        assertTrue(mimes.contains("audio/x-wav"))
        assertTrue(mimes.contains("audio/ogg"))
        assertTrue(mimes.contains("audio/opus"))
        assertTrue(mimes.contains("audio/flac"))
    }

    @Test
    fun `generic octet-stream and blank MIMEs resolve accurately from photo video and audio extensions`() {
        assertEquals("image/jpeg", MediaPickerHelper.resolveEffectiveMime("application/octet-stream", "IMG_001.jpg"))
        assertEquals("image/heic", MediaPickerHelper.resolveEffectiveMime("", "DCIM_2026.HEIC"))
        assertEquals("video/mp4", MediaPickerHelper.resolveEffectiveMime("application/octet-stream", "VID_053.mp4"))
        assertEquals("video/x-matroska", MediaPickerHelper.resolveEffectiveMime(null, "clip.mkv"))
        assertEquals("audio/mpeg", MediaPickerHelper.resolveEffectiveMime("application/octet-stream", "bihu_song.mp3"))
        assertEquals("audio/mpeg", MediaPickerHelper.resolveEffectiveMime("audio/x-mpeg", "track.mp3"))
        assertEquals("audio/mp4", MediaPickerHelper.resolveEffectiveMime("", "voice_note.m4a"))
        assertEquals("audio/wav", MediaPickerHelper.resolveEffectiveMime("audio/x-wav", "beat.wav"))
        assertEquals("audio/flac", MediaPickerHelper.resolveEffectiveMime("binary/octet-stream", "master.flac"))
    }

    @Test
    fun `validation accepts mislabeled valid media and rejects unsupported document types`() {
        // Valid mislabeled media passes
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("application/octet-stream", 2_000_000L, fileName = "photo.jpg").isSuccess)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("", 1_500_000L, fileName = "camera.heic").isSuccess)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("application/octet-stream", 15_000_000L, fileName = "reel.mp4").isSuccess)
        assertTrue(FirebaseStorageHelper.validateMusicAudio("application/octet-stream", 3_500_000L, fileName = "assamese.mp3").isSuccess)
        assertTrue(FirebaseStorageHelper.validateMusicAudio("", 4_000_000L, fileName = "hindi.m4a").isSuccess)

        // Unsupported documents strictly rejected
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("application/pdf", 1024L, fileName = "doc.pdf").isFailure)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("application/octet-stream", 1024L, fileName = "malware.apk").isFailure)
        assertTrue(FirebaseStorageHelper.validateMusicAudio("application/pdf", 1024L, fileName = "notes.pdf").isFailure)
        assertTrue(FirebaseStorageHelper.validateMusicAudio("text/plain", 512L, fileName = "lyrics.txt").isFailure)
        assertTrue(FirebaseStorageHelper.validateMusicAudio("video/mp4", 2048L, fileName = "clip.mp4").isFailure)

        // Avatar rejects non-images
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("video/mp4", 100_000L, isAvatar = true, fileName = "clip.mp4").isFailure)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("image/png", 100_000L, isAvatar = true, fileName = "avatar.png").isSuccess)
    }

    @Test
    fun `file size limits are enforced honestly for photo avatar and audio while videos have no fixed MB limit`() {
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("image/jpeg", FirebaseStorageHelper.MAX_IMAGE_BYTES + 1L, fileName = "big.jpg").isFailure)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("image/jpeg", FirebaseStorageHelper.MAX_AVATAR_BYTES + 1L, isAvatar = true, fileName = "big_avatar.jpg").isFailure)
        assertTrue(FirebaseStorageHelper.validateUploadSizeAndMime("video/mp4", 2L * 1024L * 1024L * 1024L, fileName = "big.mp4").isSuccess)
        assertTrue(FirebaseStorageHelper.validateMusicAudio("audio/mpeg", FirebaseStorageHelper.MAX_AUDIO_BYTES + 1L, fileName = "big.mp3").isFailure)
    }

    @Test
    fun `extension inference covers HEIC 3GP MKV MP3 M4A WAV OGG and FLAC`() {
        assertEquals("heic", FirebaseStorageHelper.inferExtensionFromMime("image/heic", isVideo = false, fileName = "a.heic"))
        assertEquals("3gp", FirebaseStorageHelper.inferExtensionFromMime("video/3gpp", isVideo = true, fileName = "a.3gp"))
        assertEquals("mkv", FirebaseStorageHelper.inferExtensionFromMime("application/octet-stream", isVideo = true, fileName = "movie.mkv"))
        assertEquals("mp3", FirebaseStorageHelper.inferAudioExtension("application/octet-stream", fileName = "song.mp3"))
        assertEquals("m4a", FirebaseStorageHelper.inferAudioExtension("audio/x-m4a", fileName = "song.m4a"))
        assertEquals("flac", FirebaseStorageHelper.inferAudioExtension("audio/x-flac", fileName = "song.flac"))
    }

    @Test
    fun `owner media validation accepts HEIC and M4V while blocking PDF`() {
        assertTrue(OwnerSystemPolicies.validateOwnerMediaFile("banner.heic", "image/heic", 500_000L).isSuccess)
        assertTrue(OwnerSystemPolicies.validateOwnerMediaFile("promo.m4v", "application/octet-stream", 2_000_000L).isSuccess)
        assertTrue(OwnerSystemPolicies.validateOwnerMediaFile("contract.pdf", "application/pdf", 10_000L).isFailure)
    }

    @Test
    fun `safeLaunchPicker falls back on ActivityNotFoundException and reports SecurityException`() {
        var fallbackInvoked = false
        var errorReported: String? = null

        MediaPickerHelper.safeLaunchPicker(
            action = { throw ActivityNotFoundException("No Photo Picker") },
            fallbackAction = { fallbackInvoked = true },
            onError = { errorReported = it },
        )
        assertTrue(fallbackInvoked)
        assertEquals(null, errorReported)

        MediaPickerHelper.safeLaunchPicker(
            action = { throw SecurityException("Permission denied") },
            onError = { errorReported = it },
        )
        assertTrue(errorReported.orEmpty().contains("Permission denied", ignoreCase = true))
    }

    @Test
    fun `cloud storage error mapper never fakes success or billing`() {
        val quotaMsg = FirebaseStorageHelper.mapStorageError(IllegalStateException("quota exceeded 429"))
        assertTrue(quotaMsg.contains("limit reached", ignoreCase = true))
        assertTrue(quotaMsg.contains("billing is OFF", ignoreCase = true))

        val unauthMsg = FirebaseStorageHelper.mapStorageError(
            StorageException.fromExceptionAndHttpCode(IllegalStateException("unauthenticated"), 401)
                ?: IllegalStateException("unauthenticated")
        )
        assertTrue(unauthMsg.contains("Sign in", ignoreCase = true))

        val deniedMsg = FirebaseStorageHelper.mapStorageError(
            StorageException.fromExceptionAndHttpCode(IllegalStateException("forbidden"), 403)
                ?: IllegalStateException("forbidden")
        )
        assertTrue(deniedMsg.contains("Permission denied", ignoreCase = true))

        val genericMsg = FirebaseStorageHelper.mapStorageError(IllegalStateException(""))
        assertTrue(genericMsg.contains("unavailable", ignoreCase = true))
    }

    @Test
    fun `manifest avoids broad storage permissions and preserves routes and owner identity`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pkgInfo = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        val requested = pkgInfo.requestedPermissions.orEmpty().toSet()

        assertFalse("Must not request READ_MEDIA_IMAGES", requested.contains("android.permission.READ_MEDIA_IMAGES"))
        assertFalse("Must not request READ_MEDIA_VIDEO", requested.contains("android.permission.READ_MEDIA_VIDEO"))
        assertFalse("Must not request READ_MEDIA_AUDIO", requested.contains("android.permission.READ_MEDIA_AUDIO"))
        assertFalse("Must not request READ_EXTERNAL_STORAGE", requested.contains("android.permission.READ_EXTERNAL_STORAGE"))

        assertEquals(40, AppRoute.totalRouteCount)
        assertEquals("karuna_777", SeedCatalog.OWNER_USERNAME)
        assertEquals("Karuna.777", SeedCatalog.OWNER_DISPLAY_NAME)
        assertEquals("namasudrakaruna2@gmail.com", SeedCatalog.OWNER_EMAIL)
    }
}
