package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.FirebaseStorageHelper
import com.example.ui.util.MediaPickerHelper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.FileNotFoundException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UploadCrashSafetyTest {

    @Test
    fun `mapStorageError surfaces OutOfMemoryError SecurityException FileNotFoundException and real type name`() {
        val oom = FirebaseStorageHelper.mapStorageError(OutOfMemoryError("Java heap space"))
        assertTrue(oom.contains("Out of memory", ignoreCase = true))

        val sec = FirebaseStorageHelper.mapStorageError(SecurityException("Permission denial"))
        assertTrue(sec.contains("Permission denied", ignoreCase = true))

        val fnf = FirebaseStorageHelper.mapStorageError(FileNotFoundException("missing file"))
        assertTrue(fnf.contains("could not be opened", ignoreCase = true))

        val unexpected = FirebaseStorageHelper.mapStorageError(IllegalArgumentException("bad bucket"))
        assertTrue(unexpected.contains("IllegalArgumentException"))
        assertTrue(unexpected.contains("bad bucket"))
    }

    @Test
    fun `formatUploadThrowable preserves exception class and message safely`() {
        val msg = MediaPickerHelper.formatUploadThrowable(RuntimeException("codec exploded"))
        assertEquals("RuntimeException: codec exploded", msg)

        val blank = MediaPickerHelper.formatUploadThrowable(IllegalStateException(""), fallback = "fallback msg")
        assertEquals("IllegalStateException: fallback msg", blank)

        val oom = MediaPickerHelper.formatUploadThrowable(OutOfMemoryError("heap limit"))
        assertTrue(oom.contains("OutOfMemoryError"))
    }

    @Test
    fun `queryResolvedMediaMeta handles unreadable content URI without crashing`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val badUri = Uri.parse("content://com.example.nonexistent/media/99999")

        val meta = MediaPickerHelper.queryResolvedMediaMetaAsync(
            context = context,
            uri = badUri,
            fallbackMime = "video/mp4",
            sourceLabel = "Gallery",
            readDuration = true,
        )

        assertEquals(badUri, meta.uri)
        assertTrue(meta.fileName.isNotBlank())
        assertEquals("video/mp4", meta.mimeType)
        assertEquals(0L, meta.durationSec)
    }

    @Test
    fun `isUriReadable returns failure cleanly on unreadable content URI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val badUri = Uri.parse("content://com.example.nonexistent/media/missing.jpg")

        val result = MediaPickerHelper.isUriReadable(context, badUri)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().isNotBlank())
    }

    @Test
    fun `compressImageToTempFile returns null safely for GIF or unreadable file URI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val gifUri = Uri.parse("content://com.example.nonexistent/photo/anim.gif")
        val missingFileUri = Uri.fromFile(java.io.File(context.cacheDir, "definitely_missing_${System.nanoTime()}.jpg"))

        assertNull(MediaPickerHelper.compressImageToTempFile(context, gifUri, "image/gif", sizeBytes = 5_000_000L))
        assertNull(MediaPickerHelper.compressImageToTempFile(context, missingFileUri, "image/jpeg", sizeBytes = 5_000_000L))
    }

    @Test
    fun `uploadLocalUri fails gracefully on blank or unreadable URI instead of crashing`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val blankRes = FirebaseStorageHelper.uploadLocalUri(
            localUriString = "   ",
            storagePath = "videos/u1/v1.mp4",
            contentType = "video/mp4",
            context = context,
        )
        assertTrue(blankRes.isFailure)
        assertTrue(blankRes.exceptionOrNull()?.message.orEmpty().isNotBlank())

        val unreadableRes = FirebaseStorageHelper.uploadLocalUri(
            localUriString = "content://com.example.nonexistent/videos/missing.mp4",
            storagePath = "videos/u1/v2.mp4",
            contentType = "video/mp4",
            context = context,
        )
        assertTrue(unreadableRes.isFailure)
        assertTrue(unreadableRes.exceptionOrNull()?.message.orEmpty().isNotBlank())
    }

    @Test
    fun `safeLaunchPicker catches Error Throwables and reports clear message`() {
        var reported: String? = null
        MediaPickerHelper.safeLaunchPicker(
            action = { throw OutOfMemoryError("picker OOM") },
            onError = { reported = it },
        )
        assertTrue(reported.orEmpty().contains("Out of memory", ignoreCase = true))
    }
}
