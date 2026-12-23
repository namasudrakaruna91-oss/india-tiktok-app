package com.example.ui.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.result.contract.ActivityResultContracts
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
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    fun queryResolvedMediaMeta(
        context: Context,
        uri: Uri,
        fallbackMime: String = "",
        sourceLabel: String = "",
        readDuration: Boolean = false,
    ): ResolvedMediaMeta {
        tryTakePersistableReadPermission(context, uri)
        val resolver = context.contentResolver
        var rawName = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
        var size = -1L

        runCatching {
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
        }

        // Fallback byte-length query when DocumentsUI / Downloads omits OpenableColumns.SIZE
        if (size <= 0L) {
            runCatching {
                resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0L) size = afd.length
                }
            }
        }

        val safeName = rawName.ifBlank {
            when {
                fallbackMime.startsWith("audio/") -> "audio_${System.currentTimeMillis()}.mp3"
                fallbackMime.startsWith("image/") -> "photo_${System.currentTimeMillis()}.jpg"
                else -> "video_${System.currentTimeMillis()}.mp4"
            }
        }

        val rawMime = runCatching { resolver.getType(uri) }.getOrNull()
        val effectiveMime = resolveEffectiveMime(rawMime, safeName, fallbackMime)

        var durationSec = 0L
        if (readDuration || effectiveMime.startsWith("audio/") || effectiveMime.startsWith("video/")) {
            var mmr: MediaMetadataRetriever? = null
            runCatching {
                mmr = MediaMetadataRetriever()
                mmr?.setDataSource(context, uri)
                val ms = mmr?.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                durationSec = if (effectiveMime.startsWith("video/") && ms > 0L) {
                    (ms + 999L) / 1000L
                } else {
                    (ms / 1000L).coerceAtLeast(0L)
                }
            }
            runCatching { mmr?.release() }
        }

        return ResolvedMediaMeta(
            uri = uri,
            fileName = safeName,
            mimeType = effectiveMime,
            sizeBytes = size.coerceAtLeast(0L),
            durationSec = durationSec,
            sourceLabel = sourceLabel,
        )
    }

    fun formatFileSizeLabel(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) String.format(Locale.US, "%.2f MB", mb)
        else String.format(Locale.US, "%.0f KB", kb)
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
                } catch (fallbackErr: Exception) {
                    onError(mapPickerError(fallbackErr))
                }
            } else {
                onError(mapPickerError(e))
            }
        } catch (e: SecurityException) {
            onError(mapPickerError(e))
        } catch (e: Exception) {
            onError(mapPickerError(e))
        }
    }

    fun mapPickerError(error: Throwable): String = when (error) {
        is ActivityNotFoundException ->
            "No Gallery or Files app answered this picker request. Try the Files or All Files button, or install a file manager."
        is SecurityException ->
            "Permission denied reading this file from storage. Pick the file again using the Files button to grant temporary read access."
        else ->
            error.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Unable to open the device media picker. Please try the Files option."
    }

    const val PICKER_HELP_HINT: String =
        "If Gallery shows \"No photos or videos\", tap Files to browse DCIM, Pictures, Downloads, or SD card folders. Local file selection works offline and never requires Firebase Storage billing."

    const val AUDIO_PICKER_HINT: String =
        "Supports MP3, M4A, AAC, WAV, OGG, OPUS, and FLAC. If a phone file manager hides MP3s under Audio, tap All Files."
}
