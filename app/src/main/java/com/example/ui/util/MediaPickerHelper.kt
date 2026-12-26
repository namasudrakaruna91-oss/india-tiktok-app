package com.example.ui.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale

data class ResolvedMediaMeta(
    val uri: Uri,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationSec: Long = 0L,
    val sourceLabel: String = "",
)

/**
 * Shared, zero-permission Android media selection helper (Google Play Policy compliant).
 *
 * Avoids broad storage permissions (READ_MEDIA_IMAGES / READ_MEDIA_VIDEO / READ_MEDIA_AUDIO /
 * READ_EXTERNAL_STORAGE) by pairing Android Photo Picker with Storage Access Framework
 * (`OpenDocument` with explicit MIME arrays) and `GetContent` fallbacks.
 */
object MediaPickerHelper {

    val PHOTO_MIME_TYPES: Array<String> = arrayOf(
        "image/*",
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp",
        "image/gif",
        "image/heic",
        "image/heif",
    )

    val VIDEO_MIME_TYPES: Array<String> = arrayOf(
        "video/*",
        "video/mp4",
        "video/webm",
        "video/quicktime",
        "video/3gpp",
        "video/x-matroska",
        "video/mov",
    )

    val AUDIO_MIME_TYPES: Array<String> = arrayOf(
        "audio/*",
        "audio/mpeg",
        "audio/mp3",
        "audio/x-mpeg",
        "audio/mpeg3",
        "audio/x-mpeg-3",
        "audio/mp4",
        "audio/m4a",
        "audio/x-m4a",
        "audio/aac",
        "audio/aacp",
        "audio/wav",
        "audio/x-wav",
        "audio/wave",
        "audio/ogg",
        "audio/opus",
        "audio/flac",
        "audio/x-flac",
    )

    val PHOTO_EXTENSIONS: Set<String> = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif")
    val VIDEO_EXTENSIONS: Set<String> = setOf("mp4", "webm", "mov", "3gp", "3gpp", "mkv", "m4v")
    val AUDIO_EXTENSIONS: Set<String> = setOf("mp3", "m4a", "aac", "wav", "ogg", "opus", "flac")

    private val EXTENSION_TO_MIME: Map<String, String> = mapOf(
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "webp" to "image/webp",
        "gif" to "image/gif",
        "heic" to "image/heic",
        "heif" to "image/heif",
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "webm" to "video/webm",
        "mov" to "video/quicktime",
        "3gp" to "video/3gpp",
        "3gpp" to "video/3gpp",
        "mkv" to "video/x-matroska",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "aac" to "audio/aac",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "opus" to "audio/opus",
        "flac" to "audio/flac",
    )

    fun extractExtension(fileName: String): String {
        val clean = fileName.substringBefore('?').substringBefore('#').trim()
        val lastDot = clean.lastIndexOf('.')
        if (lastDot < 0 || lastDot == clean.lastIndex) return ""
        return clean.substring(lastDot + 1).lowercase(Locale.US)
    }

    fun inferMimeFromExtension(fileName: String): String? {
        val ext = extractExtension(fileName)
        if (ext.isBlank()) return null
        EXTENSION_TO_MIME[ext]?.let { return it }
        return runCatching { MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) }.getOrNull()
            ?.lowercase(Locale.US)
            ?.takeIf { it.isNotBlank() }
    }

    /**
     * Resolves an effective MIME type when Android file managers/SAF providers return null,
     * blank, or generic `application/octet-stream` for real .jpg / .mp4 / .mp3 files.
     */
    fun resolveEffectiveMime(
        rawMime: String?,
        fileName: String,
        fallbackMime: String = "",
    ): String {
        val cleaned = rawMime?.lowercase(Locale.US)?.substringBefore(';')?.trim().orEmpty()
        val isGeneric = cleaned.isBlank() ||
            cleaned == "application/octet-stream" ||
            cleaned == "*/*" ||
            cleaned == "binary/octet-stream"
        if (!isGeneric) {
            return normalizeMimeAlias(cleaned)
        }
        inferMimeFromExtension(fileName)?.let { return normalizeMimeAlias(it) }
        return normalizeMimeAlias(fallbackMime.lowercase(Locale.US).trim())
    }

    fun normalizeMimeAlias(mime: String): String = when (mime) {
        "image/jpg" -> "image/jpeg"
        "video/mov" -> "video/quicktime"
        "audio/mp3", "audio/x-mpeg", "audio/mpeg3", "audio/x-mpeg-3" -> "audio/mpeg"
        "audio/x-m4a", "audio/m4a" -> "audio/mp4"
        "audio/x-wav", "audio/wave" -> "audio/wav"
        "audio/x-flac" -> "audio/flac"
        else -> mime
    }

    fun isSupportedPhoto(mimeType: String, fileName: String): Boolean {
        val effective = resolveEffectiveMime(mimeType, fileName)
        return effective.startsWith("image/") || extractExtension(fileName) in PHOTO_EXTENSIONS
    }

    fun isSupportedVideo(mimeType: String, fileName: String): Boolean {
        val effective = resolveEffectiveMime(mimeType, fileName)
        return effective.startsWith("video/") || extractExtension(fileName) in VIDEO_EXTENSIONS
    }

    fun isSupportedAudio(mimeType: String, fileName: String): Boolean {
        val effective = resolveEffectiveMime(mimeType, fileName)
        return effective.startsWith("audio/") || extractExtension(fileName) in AUDIO_EXTENSIONS
    }

    fun isSystemPhotoPickerAvailable(context: Context): Boolean =
        runCatching { ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context) }
            .getOrDefault(false)

    fun tryTakePersistableReadPermission(context: Context, uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: Throwable) {
            // Photo Picker / Camera / GetContent URIs are often non-persistable; ignore safely.
        }
    }

    /**
     * Quick check that the content:// or file:// URI can actually be opened for reading
     * before starting a Firebase Storage upload.
     */
    fun isUriReadable(context: Context, uri: Uri): Result<Unit> = try {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path.orEmpty()
            val file = if (path.isNotBlank()) File(path) else null
            if (file == null || !file.exists() || !file.canRead()) {
                return Result.failure(
                    IllegalStateException("Selected temporary file could not be read from app cache. Pick the file again.")
                )
            }
            if (file.length() <= 0L) {
                return Result.failure(
                    IllegalStateException("Selected file is empty (0 bytes). Pick a valid video or photo.")
                )
            }
            return Result.success(Unit)
        }
        val stream = context.contentResolver.openInputStream(uri)
        if (stream == null) {
            Result.failure(
                IllegalStateException("Unable to open the selected file stream. Please pick the file again from Gallery or Files.")
            )
        } else {
            stream.use { it.read() }
            Result.success(Unit)
        }
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        Result.failure(IllegalStateException(mapPickerError(t), t))
    }

    /**
     * Runs [queryResolvedMediaMeta] off the main thread so large videos or cloud-backed
     * Photo Picker URIs never freeze (ANR) or crash the UI thread.
     */
    suspend fun queryResolvedMediaMetaAsync(
        context: Context,
        uri: Uri,
        fallbackMime: String = "",
        sourceLabel: String = "",
        readDuration: Boolean = false,
    ): ResolvedMediaMeta = withContext(Dispatchers.IO) {
        queryResolvedMediaMeta(
            context = context.applicationContext,
            uri = uri,
            fallbackMime = fallbackMime,
            sourceLabel = sourceLabel,
            readDuration = readDuration,
        )
    }

    fun queryResolvedMediaMeta(
        context: Context,
        uri: Uri,
        fallbackMime: String = "",
        sourceLabel: String = "",
        readDuration: Boolean = false,
    ): ResolvedMediaMeta {
        // Persistable permission only applies to SAF OpenDocument ("Files").
        if (sourceLabel.equals("Files", ignoreCase = true)) {
            tryTakePersistableReadPermission(context, uri)
        }

        val fallbackName = when {
            fallbackMime.startsWith("audio/") -> "audio_${System.currentTimeMillis()}.mp3"
            fallbackMime.startsWith("image/") -> "photo_${System.currentTimeMillis()}.jpg"
            else -> "video_${System.currentTimeMillis()}.mp4"
        }

        return try {
            val resolver = context.contentResolver
            var rawName = try {
                uri.lastPathSegment?.substringAfterLast('/').orEmpty()
            } catch (_: Throwable) {
                ""
            }
            var size = -1L

            try {
                resolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            rawName = cursor.getString(nameIdx).orEmpty()
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            size = cursor.getLong(sizeIdx)
                        }
                    }
                }
            } catch (_: Throwable) {
                // Some providers reject projections; fall back to AFD / URI segment.
            }

            // Fallback byte-length query when DocumentsUI / Downloads omits OpenableColumns.SIZE
            if (size <= 0L) {
                try {
                    resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        if (afd.length > 0L) size = afd.length
                    }
                } catch (_: Throwable) {
                    // Non-seekable/cloud stream length may be unknown; keep 0L.
                }
            }

            val safeName = rawName.ifBlank { fallbackName }
            val rawMime = try {
                resolver.getType(uri)
            } catch (_: Throwable) {
                null
            }
            val effectiveMime = resolveEffectiveMime(rawMime, safeName, fallbackMime)

            var durationSec = 0L
            if (readDuration && (effectiveMime.startsWith("audio/") || effectiveMime.startsWith("video/"))) {
                durationSec = readMediaDurationSecSafely(context, uri, effectiveMime)
            }

            ResolvedMediaMeta(
                uri = uri,
                fileName = safeName,
                mimeType = effectiveMime,
                sizeBytes = size.coerceAtLeast(0L),
                durationSec = durationSec,
                sourceLabel = sourceLabel,
            )
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            ResolvedMediaMeta(
                uri = uri,
                fileName = fallbackName,
                mimeType = resolveEffectiveMime(null, fallbackName, fallbackMime),
                sizeBytes = 0L,
                durationSec = 0L,
                sourceLabel = sourceLabel,
            )
        }
    }

    private fun readMediaDurationSecSafely(
        context: Context,
        uri: Uri,
        effectiveMime: String,
    ): Long {
        var mmr: MediaMetadataRetriever? = null
        return try {
            val retriever = MediaMetadataRetriever()
            mmr = retriever
            try {
                retriever.setDataSource(context, uri)
            } catch (_: Throwable) {
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: return 0L
                pfd.use { descriptor ->
                    retriever.setDataSource(descriptor.fileDescriptor)
                }
            }
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (effectiveMime.startsWith("video/") && ms > 0L) {
                (ms + 999L) / 1000L
            } else {
                (ms / 1000L).coerceAtLeast(0L)
            }
        } catch (_: Throwable) {
            0L
        } finally {
            try {
                mmr?.release()
            } catch (_: Throwable) {
                // Ignore native release failure.
            }
        }
    }

    /**
     * Memory-safe image downscaler/compressor writing directly to a temporary JPEG file in
     * `cacheDir/upload_tmp`. Never loads the full uncompressed bitmap or full file byte array
     * into RAM. Returns `null` when compression is unnecessary (e.g. GIF or already small) or
     * when the codec cannot decode the format (e.g. HEIC on older Android), so callers can
     * safely stream the original URI instead.
     */
    fun compressImageToTempFile(
        context: Context,
        uri: Uri,
        mimeType: String,
        sizeBytes: Long = 0L,
        maxEdgePx: Int = 1920,
        jpegQuality: Int = 82,
        minCompressBytes: Long = 1024L * 1024L,
    ): File? {
        val lowerMime = mimeType.lowercase(Locale.US)
        if (!lowerMime.startsWith("image/") || lowerMime == "image/gif") return null

        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            } ?: return null
        } catch (_: Throwable) {
            return null
        }

        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        val longest = maxOf(srcW, srcH)
        if (longest <= maxEdgePx && sizeBytes in 1L..minCompressBytes) {
            return null
        }

        val rotationDegrees = readExifRotationDegrees(context, uri)
        var sampleSize = calculateInSampleSize(srcW, srcH, maxEdgePx)
        var decoded: Bitmap? = null
        var transformed: Bitmap? = null
        var tempFile: File? = null

        return try {
            for (attempt in 0..1) {
                try {
                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = if (attempt == 0) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
                    }
                    decoded = resolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, decodeOpts)
                    }
                    if (decoded != null) break
                } catch (_: OutOfMemoryError) {
                    decoded?.recycle()
                    decoded = null
                    sampleSize *= 2
                }
            }
            val current = decoded ?: return null
            var working = current

            val curLongest = maxOf(working.width, working.height)
            if (curLongest > maxEdgePx) {
                val scale = maxEdgePx.toFloat() / curLongest.toFloat()
                val targetW = (working.width * scale).toInt().coerceAtLeast(1)
                val targetH = (working.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(working, targetW, targetH, true)
                if (scaled !== working) {
                    working.recycle()
                    decoded = null
                    transformed = scaled
                    working = scaled
                }
            }

            if (rotationDegrees != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                val rotated = Bitmap.createBitmap(working, 0, 0, working.width, working.height, matrix, true)
                if (rotated !== working) {
                    working.recycle()
                    if (working === decoded) decoded = null
                    transformed = rotated
                    working = rotated
                }
            }

            val tmpDir = File(context.cacheDir, "upload_tmp").apply { mkdirs() }
            val outFile = File.createTempFile("upload_img_", ".jpg", tmpDir)
            tempFile = outFile
            FileOutputStream(outFile).buffered().use { out ->
                val ok = working.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(50, 95), out)
                if (!ok) {
                    outFile.delete()
                    return null
                }
                out.flush()
            }
            // Only keep the compressed file if it is valid and non-empty
            if (!outFile.exists() || outFile.length() <= 0L) {
                outFile.delete()
                null
            } else {
                tempFile = null // Caller now owns cleanup in finally
                outFile
            }
        } catch (_: Throwable) {
            try {
                tempFile?.delete()
            } catch (_: Throwable) {
            }
            null
        } finally {
            try {
                transformed?.recycle()
            } catch (_: Throwable) {
            }
            try {
                decoded?.recycle()
            } catch (_: Throwable) {
            }
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxEdgePx: Int): Int {
        var inSampleSize = 1
        var longest = maxOf(width, height)
        while (longest / inSampleSize > maxEdgePx * 2) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Float = try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
    } catch (_: Throwable) {
        0f
    }

    /**
     * Safely copies a content:// or file:// URI into a temporary file under `cacheDir/upload_tmp`
     * using a constant 64 KB buffered stream so large videos (e.g., 25 MB - 500 MB) never load into
     * RAM and never fail mid-upload from expiring Android 13-15 Photo Picker URI grants.
     */
    fun copyUriToTempFile(
        context: Context,
        uri: Uri,
        extension: String = "mp4",
        maxBytes: Long = 500L * 1024L * 1024L,
        onBytesCopied: (Long) -> Unit = {},
    ): Result<File> {
        val safeExt = extension.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]"), "")
            .take(10)
            .ifBlank { "bin" }
        var outFile: File? = null
        return try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return Result.failure(
                    IOException("Unable to open selected file stream from Gallery/Files. Pick the file again.")
                )
            val tmpDir = File(context.cacheDir, "upload_tmp").apply { mkdirs() }
            val target = File.createTempFile("upload_media_", ".$safeExt", tmpDir)
            outFile = target
            var totalCopied = 0L
            var lastReported = 0L
            val buffer = ByteArray(64 * 1024)
            stream.use { input ->
                FileOutputStream(target).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        totalCopied += read
                        if (maxBytes > 0L && totalCopied > maxBytes) {
                            val mb = maxBytes / (1024L * 1024L)
                            throw IllegalArgumentException("File exceeds ${mb} MB limit.")
                        }
                        output.write(buffer, 0, read)
                        if (totalCopied - lastReported >= 512L * 1024L) {
                            lastReported = totalCopied
                            runCatching { onBytesCopied(totalCopied) }
                        }
                    }
                    output.flush()
                }
            }
            if (totalCopied <= 0L || !target.exists() || target.length() <= 0L) {
                target.delete()
                Result.failure(
                    IOException("Selected file is empty (0 bytes) or could not be copied from device storage.")
                )
            } else {
                runCatching { onBytesCopied(totalCopied) }
                outFile = null // Caller owns cleanup in finally
                Result.success(target)
            }
        } catch (e: CancellationException) {
            try { outFile?.delete() } catch (_: Throwable) {}
            throw e
        } catch (t: Throwable) {
            try { outFile?.delete() } catch (_: Throwable) {}
            Result.failure(IllegalStateException(mapPickerError(t), t))
        }
    }

    fun formatFileSizeLabel(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) String.format(Locale.US, "%.2f MB", mb)
        else String.format(Locale.US, "%.0f KB", kb)
    }

    fun formatBytesProgress(transferred: Long, total: Long): String {
        if (total <= 0L) return formatFileSizeLabel(transferred)
        return "${formatFileSizeLabel(transferred)} / ${formatFileSizeLabel(total)}"
    }

    fun formatUploadThrowable(error: Throwable, fallback: String = "Unexpected upload error."): String {
        val typeName = error::class.java.simpleName.ifBlank { "Error" }
        val msg = (error.localizedMessage ?: error.message ?: error.cause?.localizedMessage ?: error.cause?.message)
            ?.trim()
            ?.take(260)
            .orEmpty()
        return when {
            msg.isBlank() -> "$typeName: $fallback"
            msg.startsWith(typeName) -> msg
            else -> "$typeName: $msg"
        }
    }

    /**
     * Safely launches an ActivityResult picker without crashing when an emulator, custom ROM,
     * or restricted browser preview lacks a matching Gallery/Files handler.
     */
    fun safeLaunchPicker(
        action: () -> Unit,
        onError: (String) -> Unit,
        fallbackAction: (() -> Unit)? = null,
    ) {
        try {
            action()
        } catch (e: ActivityNotFoundException) {
            if (fallbackAction != null) {
                try {
                    fallbackAction()
                } catch (fallbackErr: Throwable) {
                    onError(mapPickerError(fallbackErr))
                }
            } else {
                onError(mapPickerError(e))
            }
        } catch (t: Throwable) {
            onError(mapPickerError(t))
        }
    }

    fun mapPickerError(error: Throwable): String = when (error) {
        is ActivityNotFoundException ->
            "No Gallery or Files app answered this picker request. Try the Files or All Files button, or install a file manager."
        is SecurityException ->
            "Permission denied reading this file from storage. Pick the file again using the Files button to grant temporary read access."
        is OutOfMemoryError ->
            "Out of memory while reading this file. Close other apps or choose a smaller photo/video."
        else ->
            error.localizedMessage?.takeIf { it.isNotBlank() }
                ?.let { "${error::class.java.simpleName}: $it" }
                ?: "Unable to open or read the selected media (${error::class.java.simpleName}). Please try the Files option."
    }

    const val PICKER_HELP_HINT: String =
        "If Gallery shows \"No photos or videos\", tap Files to browse DCIM, Pictures, Downloads, or SD card folders. Local file selection works offline and never requires Firebase Storage billing."

    const val AUDIO_PICKER_HINT: String =
        "Supports MP3, M4A, AAC, WAV, OGG, OPUS, and FLAC. If a phone file manager hides MP3s under Audio, tap All Files."
}
