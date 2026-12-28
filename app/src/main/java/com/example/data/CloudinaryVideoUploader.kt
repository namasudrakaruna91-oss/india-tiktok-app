package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.ui.util.VideoCompressor
import com.example.ui.util.VideoTooBigException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

data class CloudinaryUploadResult(
    val secureUrl: String,
    val publicId: String,
    val bytes: Long,
    val durationSec: Double = 0.0,
)

class CloudinaryUploadHttpException(
    val httpCode: Int,
    val serverMessage: String,
) : IOException("Cloudinary HTTP $httpCode: $serverMessage")

data class CloudinaryChunkRequest(
    val endpointUrl: String,
    val uploadPreset: String,
    val uniqueUploadId: String,
    val fileName: String,
    val contentType: String,
    val chunkBuffer: ByteArray,
    val chunkStart: Int,
    val chunkLength: Int,
    val rangeStart: Long,
    val rangeEndInclusive: Long,
    val totalBytes: Long,
    val isChunked: Boolean,
)

data class CloudinaryChunkResponse(
    val statusCode: Int,
    val body: String,
)

interface CloudinaryUploadTransport {
    fun uploadChunk(
        request: CloudinaryChunkRequest,
        onBytesWritten: (Int) -> Unit,
    ): CloudinaryChunkResponse
}

/**
 * Unsigned, chunked multipart uploader for Cloudinary video uploads.
 *
 * Streams directly from an [InputStream] using a single reused buffer and
 * `HttpURLConnection.setFixedLengthStreamingMode` so large videos (100 MB - 500 MB)
 * never load entirely into memory and never contain any API secret.
 */
object CloudinaryVideoUploader {
    const val CLOUD_NAME = "qjgj6a3a"
    const val UPLOAD_PRESET = "india_tiktok_upload"
    const val UPLOAD_ENDPOINT = "https://api.cloudinary.com/v1_1/$CLOUD_NAME/video/upload"
    const val IMAGE_UPLOAD_ENDPOINT = "https://api.cloudinary.com/v1_1/$CLOUD_NAME/image/upload"

    /**
     * Cloudinary requires every non-final chunk in a chunked upload to be >= 5 MB.
     * 6 MB stays safely above the minimum while keeping peak heap allocation low.
     */
    const val MIN_CLOUDINARY_CHUNK_BYTES = 5 * 1024 * 1024
    const val DEFAULT_CHUNK_SIZE_BYTES = 6 * 1024 * 1024
    const val DEFAULT_MAX_RETRIES_PER_CHUNK = 3
    private const val STREAM_SLICE_BYTES = 64 * 1024
    private const val MAX_RESPONSE_BODY_BYTES = 64 * 1024
    private const val CONNECT_TIMEOUT_MS = 30_000
    private const val READ_TIMEOUT_MS = 120_000

    private val defaultTransport: CloudinaryUploadTransport = HttpUrlConnectionCloudinaryTransport()

    suspend fun uploadVideoUri(
        context: Context?,
        localUriString: String,
        mimeType: String,
        fileName: String = "",
        sizeBytes: Long = 0L,
        onBeforeCall: (String) -> Unit = {},
        onProgress: (fraction: Float, bytesTransferred: Long, totalBytes: Long) -> Unit = { _, _, _ -> },
    ): Result<CloudinaryUploadResult> = withContext(Dispatchers.IO) {
        val cleanUri = localUriString.trim()
        if (cleanUri.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("No video URI selected."))
        }
        val uri = try {
            Uri.parse(cleanUri)
        } catch (t: Throwable) {
            return@withContext Result.failure(IllegalArgumentException("Invalid video URI: ${t.message}", t))
        }
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme == "content" && context == null) {
            return@withContext Result.failure(IllegalStateException("Application context is required to read video URI."))
        }
        val resolvedMime = mimeType.trim().ifBlank { "video/mp4" }
        if (resolvedMime.lowercase().startsWith("image/")) {
            return@withContext Result.failure(IllegalArgumentException(FirebaseStorageHelper.VIDEO_ONLY_MESSAGE))
        }
        val resolvedTotalBytes = resolveUriSizeBytes(context, uri, sizeBytes)
        if (resolvedTotalBytes <= 0L) {
            return@withContext Result.failure(
                IllegalStateException("Unable to determine video file size. Please re-select the video from Gallery or Files.")
            )
        }
        if (VideoCompressor.exceedsCloudinaryLimit(resolvedTotalBytes)) {
            return@withContext Result.failure(VideoTooBigException())
        }
        val resolvedName = sanitizeFileName(
            fileName.ifBlank { uri.lastPathSegment?.substringAfterLast('/').orEmpty() }
                .ifBlank { "kabrazo_video.mp4" }
        )

        val openStream: () -> InputStream = {
            if (scheme == "file" || scheme.isBlank()) {
                val path = uri.path ?: cleanUri
                val file = File(path)
                if (!file.exists() || !file.canRead()) {
                    throw IOException("Selected video file cannot be read.")
                }
                FileInputStream(file)
            } else {
                val resolver = context!!.contentResolver
                resolver.openInputStream(uri)
                    ?: throw IOException("ContentResolver could not open video URI.")
            }
        }

        val modeLabel = if (resolvedTotalBytes > DEFAULT_CHUNK_SIZE_BYTES) {
            "chunked (${DEFAULT_CHUNK_SIZE_BYTES / (1024 * 1024)} MB chunks)"
        } else {
            "single multipart POST"
        }
        onBeforeCall("POST $UPLOAD_ENDPOINT · preset=$UPLOAD_PRESET · $modeLabel")

        uploadStream(
            openStream = openStream,
            totalBytes = resolvedTotalBytes,
            fileName = resolvedName,
            contentType = resolvedMime,
            endpointUrl = UPLOAD_ENDPOINT,
            uploadPreset = UPLOAD_PRESET,
            chunkSizeBytes = DEFAULT_CHUNK_SIZE_BYTES,
            maxRetriesPerChunk = DEFAULT_MAX_RETRIES_PER_CHUNK,
            retryBackoffMs = 750L,
            transport = defaultTransport,
            onProgress = onProgress,
        )
    }

    suspend fun uploadImageUri(
        context: Context?,
        localUriString: String,
        mimeType: String,
        fileName: String = "",
        sizeBytes: Long = 0L,
        onProgress: (fraction: Float, bytesTransferred: Long, totalBytes: Long) -> Unit = { _, _, _ -> },
    ): Result<CloudinaryUploadResult> = withContext(Dispatchers.IO) {
        val cleanUri = localUriString.trim()
        if (cleanUri.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("No image URI selected."))
        }
        val uri = try {
            Uri.parse(cleanUri)
        } catch (t: Throwable) {
            return@withContext Result.failure(IllegalArgumentException("Invalid image URI: ${t.message}", t))
        }
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme == "content" && context == null) {
            return@withContext Result.failure(IllegalStateException("Application context is required to read image URI."))
        }
        val resolvedTotalBytes = resolveUriSizeBytes(context, uri, sizeBytes)
        if (resolvedTotalBytes <= 0L) {
            return@withContext Result.failure(
                IllegalStateException("Unable to determine image file size. Please re-select the image.")
            )
        }
        if (resolvedTotalBytes > FirebaseStorageHelper.MAX_IMAGE_BYTES) {
            return@withContext Result.failure(
                IllegalArgumentException("Image is too large (max 10 MB).")
            )
        }
        val resolvedMime = mimeType.trim().ifBlank { "image/jpeg" }
        val resolvedName = sanitizeFileName(
            fileName.ifBlank { uri.lastPathSegment?.substringAfterLast('/').orEmpty() }
                .ifBlank { "kabrazo_ad.jpg" }
        )
        val openStream: () -> InputStream = {
            if (scheme == "file" || scheme.isBlank()) {
                val file = File(uri.path ?: cleanUri)
                if (!file.exists() || !file.canRead()) {
                    throw IOException("Selected image file cannot be read.")
                }
                FileInputStream(file)
            } else {
                context!!.contentResolver.openInputStream(uri)
                    ?: throw IOException("ContentResolver could not open image URI.")
            }
        }
        uploadStream(
            openStream = openStream,
            totalBytes = resolvedTotalBytes,
            fileName = resolvedName,
            contentType = resolvedMime,
            endpointUrl = IMAGE_UPLOAD_ENDPOINT,
            uploadPreset = UPLOAD_PRESET,
            chunkSizeBytes = DEFAULT_CHUNK_SIZE_BYTES,
            maxRetriesPerChunk = DEFAULT_MAX_RETRIES_PER_CHUNK,
            retryBackoffMs = 750L,
            transport = defaultTransport,
            onProgress = onProgress,
        )
    }

    suspend fun uploadStream(
        openStream: () -> InputStream,
        totalBytes: Long,
        fileName: String,
        contentType: String,
        endpointUrl: String = UPLOAD_ENDPOINT,
        uploadPreset: String = UPLOAD_PRESET,
        chunkSizeBytes: Int = DEFAULT_CHUNK_SIZE_BYTES,
        maxRetriesPerChunk: Int = DEFAULT_MAX_RETRIES_PER_CHUNK,
        retryBackoffMs: Long = 750L,
        transport: CloudinaryUploadTransport = defaultTransport,
        uniqueUploadId: String = "kabrazo_${UUID.randomUUID().toString().replace("-", "")}",
        onProgress: (fraction: Float, bytesTransferred: Long, totalBytes: Long) -> Unit = { _, _, _ -> },
    ): Result<CloudinaryUploadResult> {
        if (totalBytes <= 0L) {
            return Result.failure(IllegalArgumentException("Video file size must be greater than 0 bytes."))
        }
        val effectiveChunkSize = chunkSizeBytes.coerceAtLeast(1024)
        val safeName = sanitizeFileName(fileName)
        val safeMime = contentType.trim().ifBlank { "video/mp4" }
        val isChunked = totalBytes > effectiveChunkSize
        val buffer = ByteArray(minOf(effectiveChunkSize.toLong(), totalBytes).toInt())

        return try {
            onProgress(0f, 0L, totalBytes)
            BufferedInputStream(openStream(), STREAM_SLICE_BYTES).use { stream ->
                var offset = 0L
                var finalBody = ""
                var lastReportedPct = -1

                fun report(sent: Long) {
                    val clampedSent = sent.coerceIn(0L, totalBytes)
                    val fraction = (clampedSent.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
                    val pct = (fraction * 100f).toInt()
                    if (pct != lastReportedPct || clampedSent == totalBytes) {
                        lastReportedPct = pct
                        onProgress(fraction, clampedSent, totalBytes)
                    }
                }

                while (offset < totalBytes) {
                    val remaining = totalBytes - offset
                    val targetLen = minOf(buffer.size.toLong(), remaining).toInt()
                    var filled = 0
                    while (filled < targetLen) {
                        val read = stream.read(buffer, filled, targetLen - filled)
                        if (read < 0) break
                        filled += read
                    }
                    if (filled <= 0) {
                        throw IOException("Unexpected end of video stream at byte $offset of $totalBytes.")
                    }

                    val rangeEndInclusive = offset + filled - 1L
                    val isLastChunk = (offset + filled) >= totalBytes
                    val chunkReq = CloudinaryChunkRequest(
                        endpointUrl = endpointUrl,
                        uploadPreset = uploadPreset,
                        uniqueUploadId = uniqueUploadId,
                        fileName = safeName,
                        contentType = safeMime,
                        chunkBuffer = buffer,
                        chunkStart = 0,
                        chunkLength = filled,
                        rangeStart = offset,
                        rangeEndInclusive = rangeEndInclusive,
                        totalBytes = totalBytes,
                        isChunked = isChunked,
                    )

                    val response = sendChunkWithRetry(
                        request = chunkReq,
                        transport = transport,
                        maxRetries = maxRetriesPerChunk,
                        retryBackoffMs = retryBackoffMs,
                        onBytesWrittenInAttempt = { sentInAttempt ->
                            report(offset + sentInAttempt)
                        },
                    )

                    offset += filled
                    report(offset)
                    if (isLastChunk) {
                        finalBody = response.body
                    }
                }

                val parsed = parseUploadResponse(finalBody, totalBytes)
                onProgress(1f, totalBytes, totalBytes)
                Result.success(parsed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private suspend fun sendChunkWithRetry(
        request: CloudinaryChunkRequest,
        transport: CloudinaryUploadTransport,
        maxRetries: Int,
        retryBackoffMs: Long,
        onBytesWrittenInAttempt: (Long) -> Unit,
    ): CloudinaryChunkResponse {
        var lastError: Throwable? = null
        val totalAttempts = maxRetries.coerceAtLeast(0) + 1
        for (attempt in 0 until totalAttempts) {
            if (attempt > 0 && retryBackoffMs > 0L) {
                delay(retryBackoffMs * attempt)
            }
            var bytesInAttempt = 0L
            onBytesWrittenInAttempt(0L)
            try {
                val resp = transport.uploadChunk(request) { delta ->
                    bytesInAttempt += delta
                    onBytesWrittenInAttempt(bytesInAttempt)
                }
                if (resp.statusCode in 200..299) {
                    return resp
                }
                val serverMessage = extractCloudinaryErrorMessage(resp.body, "HTTP ${resp.statusCode}")
                val httpEx = CloudinaryUploadHttpException(resp.statusCode, serverMessage)
                if (isRetryableHttpStatus(resp.statusCode) && attempt < totalAttempts - 1) {
                    lastError = httpEx
                    continue
                }
                throw httpEx
            } catch (e: CancellationException) {
                throw e
            } catch (e: CloudinaryUploadHttpException) {
                throw e
            } catch (io: IOException) {
                lastError = io
                if (attempt >= totalAttempts - 1) throw io
            }
        }
        throw lastError ?: IOException("Cloudinary chunk upload failed after $totalAttempts attempts.")
    }

    internal fun isRetryableHttpStatus(statusCode: Int): Boolean =
        statusCode == 429 || statusCode in 500..599

    internal fun parseUploadResponse(body: String, fallbackBytes: Long): CloudinaryUploadResult {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) {
            throw IOException("Cloudinary returned an empty response body.")
        }
        val json = try {
            JSONObject(trimmed)
        } catch (t: Throwable) {
            throw IOException("Cloudinary returned invalid JSON: ${trimmed.take(200)}", t)
        }
        if (json.has("error")) {
            val msg = extractCloudinaryErrorMessage(trimmed, "Upload rejected by Cloudinary.")
            throw IOException(msg)
        }
        val secureUrl = json.optString("secure_url", "").trim()
        val publicId = json.optString("public_id", "").trim()
        if (secureUrl.isBlank()) {
            throw IOException("Cloudinary response is missing secure_url.")
        }
        if (publicId.isBlank()) {
            throw IOException("Cloudinary response is missing public_id.")
        }
        val bytes = json.optLong("bytes", fallbackBytes).takeIf { it > 0L } ?: fallbackBytes
        val duration = json.optDouble("duration", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
        return CloudinaryUploadResult(
            secureUrl = secureUrl,
            publicId = publicId,
            bytes = bytes,
            durationSec = duration,
        )
    }

    internal fun extractCloudinaryErrorMessage(body: String, fallback: String): String {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return fallback
        return try {
            val json = JSONObject(trimmed)
            val errObj = json.optJSONObject("error")
            val msg = errObj?.optString("message", "").orEmpty().trim()
            if (msg.isNotEmpty()) msg else trimmed.take(240)
        } catch (_: Throwable) {
            trimmed.take(240)
        }
    }

    internal fun resolveUriSizeBytes(context: Context?, uri: Uri, sizeHint: Long): Long {
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme == "file" || scheme.isBlank()) {
            val path = uri.path ?: uri.toString()
            val len = runCatching { File(path).length() }.getOrDefault(0L)
            if (len > 0L) return len
        }
        if (context != null && scheme == "content") {
            val afdLen = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            }.getOrDefault(-1L)
            if (afdLen > 0L) return afdLen
            val pfdLen = runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
            }.getOrDefault(-1L)
            if (pfdLen > 0L) return pfdLen
            val queriedLen = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !c.isNull(idx)) c.getLong(idx) else -1L
                    } else {
                        -1L
                    }
                } ?: -1L
            }.getOrDefault(-1L)
            if (queriedLen > 0L) return queriedLen
        }
        return sizeHint.coerceAtLeast(0L)
    }

    internal fun sanitizeFileName(raw: String): String {
        val cleaned = raw.trim()
            .replace("\r", "")
            .replace("\n", "")
            .replace("\"", "_")
            .replace("\\", "_")
            .replace("/", "_")
        return cleaned.ifBlank { "kabrazo_video.mp4" }.take(120)
    }

    internal class HttpUrlConnectionCloudinaryTransport : CloudinaryUploadTransport {
        override fun uploadChunk(
            request: CloudinaryChunkRequest,
            onBytesWritten: (Int) -> Unit,
        ): CloudinaryChunkResponse {
            val boundary = "----KabrazoBoundary${UUID.randomUUID().toString().replace("-", "")}"
            val prefixStr = buildString {
                append("--").append(boundary).append("\r\n")
                append("Content-Disposition: form-data; name=\"upload_preset\"\r\n\r\n")
                append(request.uploadPreset).append("\r\n")
                append("--").append(boundary).append("\r\n")
                append("Content-Disposition: form-data; name=\"file\"; filename=\"").append(request.fileName).append("\"\r\n")
                append("Content-Type: ").append(request.contentType).append("\r\n\r\n")
            }
            val suffixStr = "\r\n--$boundary--\r\n"
            val prefixBytes = prefixStr.toByteArray(Charsets.UTF_8)
            val suffixBytes = suffixStr.toByteArray(Charsets.UTF_8)
            val totalRequestLength = prefixBytes.size.toLong() + request.chunkLength.toLong() + suffixBytes.size.toLong()

            val conn = (URL(request.endpointUrl).openConnection() as HttpURLConnection)
            return try {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.doInput = true
                conn.useCaches = false
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS
                conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                if (request.isChunked) {
                    conn.setRequestProperty("X-Unique-Upload-Id", request.uniqueUploadId)
                    conn.setRequestProperty(
                        "Content-Range",
                        "bytes ${request.rangeStart}-${request.rangeEndInclusive}/${request.totalBytes}",
                    )
                }
                conn.setFixedLengthStreamingMode(totalRequestLength)

                conn.outputStream.use { out ->
                    out.write(prefixBytes)
                    var pos = 0
                    while (pos < request.chunkLength) {
                        val slice = minOf(STREAM_SLICE_BYTES, request.chunkLength - pos)
                        out.write(request.chunkBuffer, request.chunkStart + pos, slice)
                        pos += slice
                        onBytesWritten(slice)
                    }
                    out.write(suffixBytes)
                    out.flush()
                }

                val code = conn.responseCode
                val bodyStream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = bodyStream?.use { readBoundedUtf8(it) }.orEmpty()
                CloudinaryChunkResponse(statusCode = code, body = body)
            } finally {
                conn.disconnect()
            }
        }

        private fun readBoundedUtf8(input: InputStream): String {
            val out = java.io.ByteArrayOutputStream()
            val tmp = ByteArray(4096)
            while (out.size() < MAX_RESPONSE_BODY_BYTES) {
                val allowed = minOf(tmp.size, MAX_RESPONSE_BODY_BYTES - out.size())
                val read = input.read(tmp, 0, allowed)
                if (read <= 0) break
                out.write(tmp, 0, read)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }
}
