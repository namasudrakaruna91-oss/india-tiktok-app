package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.ui.util.MediaPickerHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

data class StorageUploadResult(
    val storagePath: String,
    val downloadUrl: String,
)

data class VideoUploadOutcome(
    val videoId: String,
    val storageSynced: Boolean,
    val storageNote: String,
    val copyrightFlagged: Boolean = false,
    val copyrightMessage: String = "",
    val copyrightClaimId: String = "",
    val status: String = "pending",
    val createdVideo: VideoRecord? = null,
)

data class OwnerMediaUploadOutcome(
    val mediaId: String,
    val storageSynced: Boolean,
    val storageNote: String,
)

data class AvatarUploadOutcome(
    val avatarUrl: String,
    val storagePath: String,
)

/**
 * Firebase Storage path builder, validator, and upload helper for free-to-use cross-device
 * video, photo, and avatar sync. Fails cleanly with honest diagnostics when the bucket is
 * inactive or free-tier usage limits are reached — never fakes SYNCED/UPLOADED and never
 * enables paid billing or charges users.
 */
object FirebaseStorageHelper {
    private const val TAG = "IndiaTikTokStorage"
    const val MAX_VIDEO_BYTES: Long = 500L * 1024L * 1024L // 500 MB
    const val MAX_VIDEO_DURATION_SEC: Long = 120L          // 2 minutes (120 seconds) max per video upload
    const val MAX_AUDIO_BYTES: Long = 20L * 1024L * 1024L  // 20 MB
    const val MAX_IMAGE_BYTES: Long = 10L * 1024L * 1024L  // 10 MB
    const val MAX_AVATAR_BYTES: Long = 5L * 1024L * 1024L  // 5 MB
    const val VIDEO_ONLY_MESSAGE: String = "Sirf video upload hoga"
    const val FREE_TIER_NOTICE: String =
        "100% free to upload — no fees, subscriptions, or paid plans. " +
            "Firebase Storage has real usage & bandwidth limits (not unlimited); no automatic charges occur."

    fun sanitizeSegment(raw: String, fallback: String = "media"): String =
        raw.trim()
            .replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
            .replace(Regex("\\.{2,}"), "_")
            .take(120)
            .ifBlank { fallback }

    fun buildUserVideoPath(uid: String, fileId: String, extension: String = "mp4"): String {
        val safeUid = sanitizeSegment(uid, "unknown")
        val safeFile = sanitizeSegment(fileId, "video")
        val safeExt = sanitizeSegment(extension.lowercase().trimStart('.'), "mp4").take(10)
        return "videos/$safeUid/${safeFile}.$safeExt"
    }

    fun buildUserImagePath(uid: String, fileId: String, extension: String = "jpg"): String {
        val safeUid = sanitizeSegment(uid, "unknown")
        val safeFile = sanitizeSegment(fileId, "image")
        val safeExt = sanitizeSegment(extension.lowercase().trimStart('.'), "jpg").take(10)
        return "images/$safeUid/${safeFile}.$safeExt"
    }

    fun buildAvatarPath(uid: String, extension: String = "jpg"): String {
        val safeUid = sanitizeSegment(uid, "unknown")
        val safeExt = sanitizeSegment(extension.lowercase().trimStart('.'), "jpg").take(10)
        return "avatars/$safeUid/avatar.$safeExt"
    }

    fun buildOwnerMediaPath(mediaId: String, fileName: String): String {
        val safeId = sanitizeSegment(mediaId, "media")
        val safeName = sanitizeSegment(fileName, "asset.bin")
        return "owner_media/${safeId}_$safeName"
    }

    fun buildMusicAudioPath(trackId: String, extension: String = "mp3"): String {
        val safeId = sanitizeSegment(trackId, "track")
        val safeExt = sanitizeSegment(extension.lowercase().trimStart('.'), "mp3").take(10)
        return "music_audio/${safeId}.$safeExt"
    }

    fun buildMusicCoverPath(trackId: String, extension: String = "jpg"): String {
        val safeId = sanitizeSegment(trackId, "track")
        val safeExt = sanitizeSegment(extension.lowercase().trimStart('.'), "jpg").take(10)
        return "music_covers/${safeId}.$safeExt"
    }

    fun inferAudioExtension(mimeType: String, fileName: String = ""): String {
        val resolved = com.example.ui.util.MediaPickerHelper.resolveEffectiveMime(mimeType, fileName)
        return when (resolved) {
            "audio/mpeg", "audio/mp3", "audio/x-mpeg", "audio/mpeg3" -> "mp3"
            "audio/mp4", "audio/m4a", "audio/x-m4a" -> "m4a"
            "audio/aac", "audio/aacp" -> "aac"
            "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
            "audio/ogg", "audio/opus" -> "ogg"
            "audio/flac", "audio/x-flac" -> "flac"
            else -> com.example.ui.util.MediaPickerHelper.extractExtension(fileName)
                .takeIf { it in com.example.ui.util.MediaPickerHelper.AUDIO_EXTENSIONS }
                ?: "mp3"
        }
    }

    fun validateMusicAudio(
        mimeType: String,
        sizeBytes: Long,
        fileName: String = "",
    ): Result<Unit> {
        val effective = com.example.ui.util.MediaPickerHelper.resolveEffectiveMime(mimeType, fileName)
        val ext = com.example.ui.util.MediaPickerHelper.extractExtension(fileName)
        val isSupported = effective.startsWith("audio/") || ext in com.example.ui.util.MediaPickerHelper.AUDIO_EXTENSIONS
        if (!isSupported) {
            return Result.failure(
                IllegalArgumentException(
                    "Unsupported audio format: ${mimeType.ifBlank { fileName.ifBlank { "unknown" } }}. Pick an MP3, M4A, AAC, WAV, OGG, OPUS, or FLAC file."
                )
            )
        }
        if (sizeBytes < 0L) {
            return Result.failure(IllegalArgumentException("Invalid audio file size."))
        }
        if (sizeBytes > MAX_AUDIO_BYTES) {
            val mb = MAX_AUDIO_BYTES / (1024L * 1024L)
            return Result.failure(IllegalArgumentException("Audio file exceeds ${mb} MB limit."))
        }
        return Result.success(Unit)
    }

    fun isLocalUploadableUri(uriString: String): Boolean {
        val lower = uriString.trim().lowercase()
        return lower.startsWith("content://") || lower.startsWith("file://")
    }

    fun isRemoteHttpsUrl(uriString: String): Boolean {
        val lower = uriString.trim().lowercase()
        return lower.startsWith("https://")
    }

    fun inferExtensionFromMime(mimeType: String, isVideo: Boolean, fileName: String = ""): String {
        val effective = com.example.ui.util.MediaPickerHelper.resolveEffectiveMime(mimeType, fileName)
        return when (effective) {
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            "video/quicktime", "video/mov" -> "mov"
            "video/3gpp" -> "3gp"
            "video/x-matroska" -> "mkv"
            "image/jpeg", "image/jpg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/heic" -> "heic"
            "image/heif" -> "heif"
            else -> com.example.ui.util.MediaPickerHelper.extractExtension(fileName)
                .takeIf {
                    if (isVideo) it in com.example.ui.util.MediaPickerHelper.VIDEO_EXTENSIONS
                    else it in com.example.ui.util.MediaPickerHelper.PHOTO_EXTENSIONS
                } ?: if (isVideo) "mp4" else "jpg"
        }
    }

    fun validateUploadSizeAndMime(
        mimeType: String,
        sizeBytes: Long,
        isAvatar: Boolean = false,
        fileName: String = "",
    ): Result<Unit> {
        val effective = com.example.ui.util.MediaPickerHelper.resolveEffectiveMime(mimeType, fileName)
        val ext = com.example.ui.util.MediaPickerHelper.extractExtension(fileName)
        val isVideo = effective.startsWith("video/") || ext in com.example.ui.util.MediaPickerHelper.VIDEO_EXTENSIONS
        val isImage = effective.startsWith("image/") || ext in com.example.ui.util.MediaPickerHelper.PHOTO_EXTENSIONS
        if (!isAvatar && isImage) {
            return Result.failure(IllegalArgumentException(VIDEO_ONLY_MESSAGE))
        }
        if (!isVideo && !isImage) {
            return Result.failure(
                IllegalArgumentException(
                    if (isAvatar) {
                        "Profile photo must be an image (JPG, PNG, WEBP, or HEIC)."
                    } else {
                        "$VIDEO_ONLY_MESSAGE (unsupported format: ${mimeType.ifBlank { fileName.ifBlank { "unknown" } }})"
                    }
                )
            )
        }
        if (isAvatar && !isImage) {
            return Result.failure(IllegalArgumentException("Profile photo must be an image (JPG, PNG, WEBP, or HEIC)."))
        }
        if (sizeBytes < 0L) {
            return Result.failure(IllegalArgumentException("Invalid file size."))
        }
        val max = when {
            isAvatar -> MAX_AVATAR_BYTES
            isImage -> MAX_IMAGE_BYTES
            else -> 0L // No fixed MB limit for video uploads
        }
        if (max > 0L && sizeBytes > max) {
            val mb = max / (1024L * 1024L)
            return Result.failure(IllegalArgumentException("File exceeds ${mb} MB limit."))
        }
        return Result.success(Unit)
    }

    fun validateVideoDuration(durationSec: Long): Result<Unit> {
        if (durationSec < 0L) {
            return Result.failure(IllegalArgumentException("Invalid video duration."))
        }
        if (durationSec > MAX_VIDEO_DURATION_SEC) {
            return Result.failure(
                IllegalArgumentException(
                    "Video is too long (${durationSec}s). Maximum allowed length is 2 minutes ($MAX_VIDEO_DURATION_SEC seconds). Please trim or cut your video to 2 minutes or shorter before uploading."
                )
            )
        }
        return Result.success(Unit)
    }

    fun isQuotaOrBandwidthError(message: String): Boolean {
        val lower = message.lowercase()
        return lower.contains("quota") ||
            lower.contains("bandwidth") ||
            lower.contains("limit exceeded") ||
            lower.contains("resource exhausted") ||
            lower.contains("429") ||
            lower.contains("402")
    }

    fun mapStorageError(error: Throwable): String {
        val storageEx = error as? StorageException
        val rawMsg = (error.localizedMessage ?: error.message ?: error.cause?.localizedMessage ?: error.cause?.message).orEmpty().trim()
        val typeName = error::class.java.simpleName.ifBlank { "Error" }
        val httpCode = storageEx?.httpResultCode?.takeIf { it > 0 }?.let { " HTTP $it" }.orEmpty()
        return when {
            storageEx?.errorCode == StorageException.ERROR_BUCKET_NOT_FOUND ||
                storageEx?.errorCode == StorageException.ERROR_PROJECT_NOT_FOUND ->
                "Firebase Storage bucket is not enabled yet in Firebase Console (Storage error ${storageEx.errorCode}$httpCode). Enable Storage in Firebase Console to upload videos. No charges were incurred."
            storageEx?.errorCode == StorageException.ERROR_NOT_AUTHORIZED ->
                "Permission denied by Firebase Storage rules (code ${storageEx.errorCode}$httpCode). Check that storage.rules allows /videos/{userId}/{fileName} writes."
            storageEx?.errorCode == StorageException.ERROR_NOT_AUTHENTICATED ->
                "Sign in with Google before uploading media to Firebase Storage (code ${storageEx.errorCode}$httpCode)."
            storageEx?.errorCode == StorageException.ERROR_QUOTA_EXCEEDED ->
                "Free storage or bandwidth limit reached. No charges were made and paid billing is OFF. Try a smaller file or wait for the quota to reset."
            storageEx?.errorCode == StorageException.ERROR_RETRY_LIMIT_EXCEEDED ->
                "Network timeout uploading to Firebase Storage (code ${storageEx.errorCode}$httpCode). Please check your connection and retry."
            storageEx?.errorCode == StorageException.ERROR_OBJECT_NOT_FOUND ->
                "Media file could not be found in Firebase Storage (code ${storageEx.errorCode}$httpCode). Verify Storage bucket is enabled in Firebase Console."
            storageEx?.errorCode == StorageException.ERROR_CANCELED ->
                "Upload was cancelled before finishing."
            error is OutOfMemoryError ->
                "Out of memory while preparing this file. Close other apps or select a smaller photo/video."
            error is SecurityException ->
                "Permission denied reading the selected file from device storage. Pick it again using Gallery or Files."
            error is FileNotFoundException ->
                "Selected file could not be opened or was moved/deleted. Pick the file again."
            isQuotaOrBandwidthError(rawMsg) ->
                "Free storage or bandwidth limit reached. No charges were made and paid billing is OFF. Try a smaller file or wait for the quota to reset."
            error is ChunkedUploadHttpException && error.httpCode == 403 ->
                "Permission denied by Firebase Storage rules (HTTP 403: ${error.serverMessage}). Check that storage.rules allows up to 500 MB (524288000 bytes) under /videos/{userId}/{fileName}."
            error is ChunkedUploadHttpException && error.httpCode == 401 ->
                "Sign in with Google before uploading media to Firebase Storage (HTTP 401: ${error.serverMessage})."
            error is ChunkedUploadHttpException && error.httpCode == 404 ->
                "Firebase Storage bucket not found (HTTP 404: ${error.serverMessage}). Verify Storage is enabled in Firebase Console."
            error is ChunkedUploadHttpException ->
                "Firebase Storage (HTTP ${error.httpCode}): ${error.serverMessage}"
            storageEx != null -> {
                val detail = rawMsg.ifBlank { "Storage error code ${storageEx.errorCode}" }
                "Firebase Storage (${storageEx.errorCode}$httpCode): $detail"
            }
            rawMsg.isNotBlank() -> "$typeName: $rawMsg"
            else -> "Firebase Storage upload unavailable ($typeName — verify bucket & storage.rules in Console)."
        }
    }

    private fun shouldFallbackToStream(error: Throwable): Boolean {
        val cause = error.cause
        return error is FileNotFoundException ||
            error is SecurityException ||
            error is IllegalArgumentException ||
            error is UnsupportedOperationException ||
            error is IOException ||
            cause is FileNotFoundException ||
            cause is SecurityException ||
            cause is IllegalArgumentException ||
            cause is IOException ||
            (error is StorageException && (
                error.errorCode == StorageException.ERROR_OBJECT_NOT_FOUND ||
                    error.errorCode == StorageException.ERROR_UNKNOWN
                ))
    }

    suspend fun uploadLocalUri(
        localUriString: String,
        storagePath: String,
        contentType: String,
        onProgress: (Float) -> Unit = {},
        context: Context? = null,
        sizeBytes: Long = 0L,
        onTransferProgress: (fraction: Float, bytesTransferred: Long, totalBytes: Long) -> Unit = { _, _, _ -> },
        directAsIs: Boolean = false,
        onBeforeStorageCall: ((String) -> Unit)? = null,
    ): Result<StorageUploadResult> {
        var tempUploadFile: File? = null
        var activeStream: InputStream? = null
        return try {
            val trimmedUri = localUriString.trim()
            if (trimmedUri.isBlank()) {
                return Result.failure(IllegalArgumentException("No file URI was provided for upload."))
            }
            val uri = Uri.parse(trimmedUri)
            val fallbackMime = when {
                storagePath.startsWith("images/") || storagePath.startsWith("avatars/") || storagePath.startsWith("music_covers/") -> "image/jpeg"
                storagePath.startsWith("music_audio/") -> "audio/mpeg"
                else -> "video/mp4"
            }
            var effectiveContentType = MediaPickerHelper.resolveEffectiveMime(contentType, storagePath, fallbackMime)
                .ifBlank { fallbackMime }
            var uploadUri = uri
            var knownTotalBytes = sizeBytes.coerceAtLeast(0L)

            if (!directAsIs && context != null) {
                val appCtx = context.applicationContext
                withContext(Dispatchers.IO) {
                    MediaPickerHelper.isUriReadable(appCtx, uri)
                }.onFailure { err ->
                    Log.w(TAG, "URI not readable for $storagePath: ${err.message}")
                    return Result.failure(err)
                }

                if (effectiveContentType.lowercase().startsWith("image/") &&
                    effectiveContentType.lowercase() != "image/gif"
                ) {
                    val compressed = withContext(Dispatchers.IO) {
                        MediaPickerHelper.compressImageToTempFile(
                            context = appCtx,
                            uri = uri,
                            mimeType = effectiveContentType,
                            sizeBytes = knownTotalBytes,
                        )
                    }
                    if (compressed != null) {
                        tempUploadFile = compressed
                        uploadUri = Uri.fromFile(compressed)
                        effectiveContentType = "image/jpeg"
                        knownTotalBytes = compressed.length()
                    }
                }

                if (tempUploadFile == null && trimmedUri.lowercase().startsWith("content://")) {
                    val ext = storagePath.substringAfterLast('.', "mp4").take(10)
                    val maxCap = when {
                        effectiveContentType.startsWith("image/") -> MAX_IMAGE_BYTES
                        effectiveContentType.startsWith("audio/") -> MAX_AUDIO_BYTES
                        else -> 0L // No fixed MB limit for video uploads
                    }
                    val copied = withContext(Dispatchers.IO) {
                        MediaPickerHelper.copyUriToTempFile(
                            context = appCtx,
                            uri = uri,
                            extension = ext,
                            maxBytes = maxCap,
                        )
                    }
                    if (copied.isSuccess) {
                        val file = copied.getOrThrow()
                        tempUploadFile = file
                        uploadUri = Uri.fromFile(file)
                        knownTotalBytes = file.length()
                    } else {
                        return Result.failure(
                            copied.exceptionOrNull()
                                ?: IOException("Unable to copy selected file from Gallery.")
                        )
                    }
                }
            }

            if (knownTotalBytes <= 0L && uploadUri.scheme == "file") {
                val localPath = uploadUri.path
                if (!localPath.isNullOrBlank()) {
                    knownTotalBytes = File(localPath).takeIf { it.exists() }?.length() ?: 0L
                }
            }

            // v18: For direct video uploads, use constant-memory 512 KiB resumable chunked upload
            // so 100+ MB videos never load fully into RAM or convert to base64/blob.
            if (directAsIs && context != null && effectiveContentType.lowercase().startsWith("video/")) {
                val appCtx = context.applicationContext
                if (knownTotalBytes <= 0L) {
                    runCatching {
                        appCtx.contentResolver.openAssetFileDescriptor(uploadUri, "r")?.use { afd ->
                            if (afd.length > 0L) knownTotalBytes = afd.length
                        }
                    }
                }
                val idToken = try {
                    FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token.orEmpty()
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    return Result.failure(IllegalStateException("NOT LOGGED IN — Login first (${t.message})", t))
                }
                if (idToken.isBlank()) {
                    return Result.failure(IllegalStateException("NOT LOGGED IN — Login first"))
                }
                val bucket = Firebase.storage.reference.bucket
                val chunkReq = ChunkedUploadRequest(
                    bucket = bucket,
                    storagePath = storagePath,
                    contentType = effectiveContentType,
                    idToken = idToken,
                    totalBytes = knownTotalBytes,
                    chunkSizeBytes = ChunkedResumableUploader.DEFAULT_CHUNK_SIZE_BYTES,
                )
                val chunkRes = ChunkedResumableUploader.uploadStream(
                    request = chunkReq,
                    openStream = {
                        val s = if (uploadUri.scheme.equals("file", ignoreCase = true) && !uploadUri.path.isNullOrBlank()) {
                            java.io.FileInputStream(File(uploadUri.path!!))
                        } else {
                            appCtx.contentResolver.openInputStream(uploadUri)
                        }
                        s ?: throw FileNotFoundException("Unable to open selected video stream from device storage.")
                    },
                    onBeforeCall = onBeforeStorageCall,
                    onProgress = { fraction, sent, total ->
                        runCatching { onProgress(fraction) }
                        runCatching { onTransferProgress(fraction, sent, total) }
                    },
                )
                if (chunkRes.isSuccess) {
                    val res = chunkRes.getOrThrow()
                    val finalUrl = res.downloadUrl.ifBlank {
                        runCatching { onBeforeStorageCall?.invoke("Fetching downloadUrl for $storagePath") }
                        Firebase.storage.reference.child(storagePath).downloadUrl.await().toString()
                    }
                    runCatching { onProgress(1f) }
                    runCatching { onTransferProgress(1f, knownTotalBytes, knownTotalBytes) }
                    return Result.success(StorageUploadResult(storagePath = storagePath, downloadUrl = finalUrl))
                } else {
                    val err = chunkRes.exceptionOrNull() ?: IOException("Resumable chunked upload failed.")
                    return Result.failure(
                        IllegalStateException(
                            "${mapStorageError(err)} [path=$storagePath, mime=$effectiveContentType, bytes=$knownTotalBytes]",
                            err,
                        )
                    )
                }
            }

            runCatching { onBeforeStorageCall?.invoke("Calling Firebase.storage.reference.child($storagePath).putFile(...)") }
            val storageRef = Firebase.storage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder()
                .setContentType(effectiveContentType)
                .build()

            try {
                val task = storageRef.putFile(uploadUri, metadata)
                task.addOnProgressListener { snap ->
                    val total = if (snap.totalByteCount > 0L) snap.totalByteCount else knownTotalBytes
                    val sent = snap.bytesTransferred.coerceAtLeast(0L)
                    if (total > 0L) {
                        val fraction = (sent.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
                        runCatching { onProgress(fraction) }
                        runCatching { onTransferProgress(fraction, sent, total) }
                    }
                }
                task.await()
            } catch (putFileErr: Throwable) {
                if (putFileErr is CancellationException) throw putFileErr
                if (context != null && shouldFallbackToStream(putFileErr)) {
                    runCatching { onBeforeStorageCall?.invoke("putFile fallback -> putStream($storagePath)") }
                    val appCtx = context.applicationContext
                    val stream = withContext(Dispatchers.IO) {
                        if (uploadUri.scheme.equals("file", ignoreCase = true) && !uploadUri.path.isNullOrBlank()) {
                            java.io.FileInputStream(File(uploadUri.path!!))
                        } else {
                            appCtx.contentResolver.openInputStream(uploadUri)
                        }
                    } ?: throw putFileErr
                    activeStream = stream
                    val streamTask = storageRef.putStream(stream, metadata)
                    streamTask.addOnProgressListener { snap ->
                        val total = if (snap.totalByteCount > 0L) snap.totalByteCount else knownTotalBytes
                        val sent = snap.bytesTransferred.coerceAtLeast(0L)
                        if (total > 0L) {
                            val fraction = (sent.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
                            runCatching { onProgress(fraction) }
                            runCatching { onTransferProgress(fraction, sent, total) }
                        }
                    }
                    streamTask.await()
                } else {
                    throw putFileErr
                }
            }

            runCatching { onBeforeStorageCall?.invoke("Fetching downloadUrl for $storagePath") }
            val downloadUrl = storageRef.downloadUrl.await().toString()
            runCatching { onProgress(1f) }
            runCatching { onTransferProgress(1f, knownTotalBytes, knownTotalBytes) }
            Result.success(StorageUploadResult(storagePath = storagePath, downloadUrl = downloadUrl))
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "Storage upload failed for $storagePath: ${t::class.java.simpleName}: ${t.message}")
            val detail = mapStorageError(t)
            val contextNote = " [path=$storagePath, mime=${contentType.ifBlank { "unknown" }}, bytes=$sizeBytes]"
            Result.failure(IllegalStateException("$detail$contextNote", t))
        } finally {
            try {
                activeStream?.close()
            } catch (_: Throwable) {
            }
            try {
                tempUploadFile?.delete()
            } catch (_: Throwable) {
            }
        }
    }

    suspend fun deleteObject(storagePath: String): Result<Unit> {
        if (storagePath.isBlank()) return Result.success(Unit)
        return try {
            Firebase.storage.reference.child(storagePath).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "Storage delete skipped for $storagePath: ${t::class.java.simpleName}: ${t.message}")
            Result.failure(IllegalStateException(mapStorageError(t), t))
        }
    }
}
