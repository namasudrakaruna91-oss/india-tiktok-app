package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.coroutineContext

data class ChunkedUploadRequest(
    val bucket: String,
    val storagePath: String,
    val contentType: String,
    val idToken: String,
    val totalBytes: Long,
    val chunkSizeBytes: Int = ChunkedResumableUploader.DEFAULT_CHUNK_SIZE_BYTES,
    val maxRetriesPerChunk: Int = ChunkedResumableUploader.DEFAULT_MAX_RETRIES_PER_CHUNK,
)

data class ChunkedUploadResponse(
    val statusCode: Int,
    val body: String = "",
    val uploadUrl: String? = null,
    val uploadStatus: String? = null,
    val sizeReceived: Long? = null,
)

interface ResumableUploadTransport {
    fun startSession(
        endpointUrl: String,
        idToken: String,
        storagePath: String,
        contentType: String,
        totalBytes: Long,
    ): ChunkedUploadResponse

    fun uploadChunk(
        sessionUrl: String,
        idToken: String,
        offset: Long,
        chunkBuffer: ByteArray,
        chunkStart: Int,
        chunkLength: Int,
        finalize: Boolean,
    ): ChunkedUploadResponse

    fun queryOffset(
        sessionUrl: String,
        idToken: String,
    ): ChunkedUploadResponse
}

class ChunkedUploadHttpException(
    val httpCode: Int,
    val serverMessage: String,
    cause: Throwable? = null,
) : IOException("Firebase Storage HTTP $httpCode: $serverMessage", cause)

/**
 * Constant-memory resumable chunked uploader for Firebase Storage (v0 REST resumable protocol).
 *
 * - Allocates a single fixed buffer of [DEFAULT_CHUNK_SIZE_BYTES] (512 KiB, a multiple of GCS's
 *   256 KiB chunk requirement). Peak memory for a 101 MB or 500 MB video stays <= ~512 KiB.
 * - Never calls readBytes(), never converts video to Base64/data URL, never buffers whole file.
 * - Reports real byte-level progress after every uploaded chunk.
 * - Resumes from server-confirmed byte offset on transient network/5xx errors.
 */
object ChunkedResumableUploader {
    const val GCS_MIN_CHUNK_MULTIPLE = 256 * 1024 // 256 KiB (required by Firebase/GCS resumable API)
    const val DEFAULT_CHUNK_SIZE_BYTES = 512 * 1024 // 512 KiB constant buffer (2 * 256 KiB)
    const val DEFAULT_MAX_RETRIES_PER_CHUNK = 3
    private const val CONNECT_TIMEOUT_MS = 30_000
    private const val READ_TIMEOUT_MS = 60_000

    fun encodeStorageObjectName(storagePath: String): String =
        URLEncoder.encode(storagePath.trimStart('/'), "UTF-8")

    fun buildStartEndpointUrl(bucket: String, storagePath: String): String =
        "https://firebasestorage.googleapis.com/v0/b/$bucket/o?uploadType=resumable&name=${encodeStorageObjectName(storagePath)}"

    fun buildDownloadUrl(bucket: String, storagePath: String, downloadToken: String): String =
        "https://firebasestorage.googleapis.com/v0/b/$bucket/o/${encodeStorageObjectName(storagePath)}?alt=media&token=${URLEncoder.encode(downloadToken, "UTF-8")}"

    fun extractFirstDownloadToken(jsonBody: String): String {
        if (jsonBody.isBlank()) return ""
        return runCatching {
            val obj = JSONObject(jsonBody)
            obj.optString("downloadTokens", "")
                .split(",")
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() }
                .orEmpty()
        }.getOrDefault("")
    }

    fun extractServerErrorMessage(jsonBody: String, fallback: String): String {
        if (jsonBody.isBlank()) return fallback
        return runCatching {
            val err = JSONObject(jsonBody).optJSONObject("error")
            err?.optString("message")?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: jsonBody.take(300).ifBlank { fallback }
    }

    suspend fun uploadStream(
        request: ChunkedUploadRequest,
        openStream: () -> InputStream,
        transport: ResumableUploadTransport = HttpUrlConnectionResumableTransport(),
        onBeforeCall: ((String) -> Unit)? = null,
        onProgress: (fraction: Float, bytesTransferred: Long, totalBytes: Long) -> Unit = { _, _, _ -> },
    ): Result<StorageUploadResult> = withContext(Dispatchers.IO) {
        val chunkSize = request.chunkSizeBytes
        if (chunkSize <= 0 || chunkSize % GCS_MIN_CHUNK_MULTIPLE != 0) {
            return@withContext Result.failure(
                IllegalArgumentException("Chunk size must be a positive multiple of 256 KiB ($GCS_MIN_CHUNK_MULTIPLE bytes).")
            )
        }
        if (request.bucket.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Firebase Storage bucket name is missing."))
        }
        if (request.idToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("NOT LOGGED IN — Login first"))
        }

        val startUrl = buildStartEndpointUrl(request.bucket, request.storagePath)
        runCatching {
            onBeforeCall?.invoke("Starting resumable session (${chunkSize / 1024} KB chunks): ${request.storagePath}")
        }

        val startResp = try {
            transport.startSession(
                endpointUrl = startUrl,
                idToken = request.idToken,
                storagePath = request.storagePath,
                contentType = request.contentType,
                totalBytes = request.totalBytes,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            return@withContext Result.failure(t)
        }

        if (startResp.statusCode !in 200..299 || startResp.uploadUrl.isNullOrBlank()) {
            val detail = extractServerErrorMessage(
                startResp.body,
                "Failed to start resumable upload session (HTTP ${startResp.statusCode}).",
            )
            return@withContext Result.failure(ChunkedUploadHttpException(startResp.statusCode, detail))
        }

        val sessionUrl = startResp.uploadUrl
        val buffer = ByteArray(chunkSize) // Single fixed-size buffer reused across ALL chunks
        var input: InputStream? = null
        var carryByte: Int = -2 // -2 = none, -1 = EOF seen, 0..255 = peeked byte for next chunk
        var offset = 0L
        var finalizeBody = ""
        val reportedTotal = request.totalBytes.coerceAtLeast(0L)
        var chunkIndex = 0

        try {
            input = BufferedInputStream(openStream(), 64 * 1024)
            runCatching { onProgress(0f, 0L, reportedTotal) }

            while (true) {
                if (coroutineContext[kotlinx.coroutines.Job]?.isActive == false) {
                    throw CancellationException("Upload cancelled")
                }

                // Fill single fixed buffer up to chunkSize bytes
                var filled = 0
                if (carryByte >= 0) {
                    buffer[0] = carryByte.toByte()
                    filled = 1
                    carryByte = -2
                }
                if (carryByte != -1) {
                    while (filled < chunkSize) {
                        val read = input.read(buffer, filled, chunkSize - filled)
                        if (read == -1) {
                            carryByte = -1
                            break
                        }
                        if (read == 0) continue
                        filled += read
                    }
                }

                // Determine if EOF follows this chunk using 1-byte peek (handles unknown/inaccurate size)
                val isFinalChunk = if (carryByte == -1) {
                    true
                } else {
                    val peek = input.read()
                    if (peek == -1) {
                        carryByte = -1
                        true
                    } else {
                        carryByte = peek
                        false
                    }
                }

                if (filled == 0 && offset == 0L) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Selected file is empty (0 bytes).")
                    )
                }

                if (filled == 0 && isFinalChunk) {
                    // Nothing left to send; already finalized on previous chunk
                    break
                }

                chunkIndex++
                if (chunkIndex == 1) {
                    runCatching {
                        onBeforeCall?.invoke("Uploading chunk #1 (${filled / 1024} KB of ${if (reportedTotal > 0) "${reportedTotal / (1024 * 1024)} MB" else "stream"})")
                    }
                }

                var chunkStartInBuffer = 0
                var attempt = 0
                var chunkDone = false

                while (!chunkDone) {
                    val currentOffset = offset + chunkStartInBuffer
                    val remaining = filled - chunkStartInBuffer
                    val resp = try {
                        transport.uploadChunk(
                            sessionUrl = sessionUrl,
                            idToken = request.idToken,
                            offset = currentOffset,
                            chunkBuffer = buffer,
                            chunkStart = chunkStartInBuffer,
                            chunkLength = remaining,
                            finalize = isFinalChunk,
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (ioErr: IOException) {
                        attempt++
                        if (attempt > request.maxRetriesPerChunk) {
                            return@withContext Result.failure(
                                IOException("Chunk #$chunkIndex failed after $attempt retries at byte $currentOffset: ${ioErr.message}", ioErr)
                            )
                        }
                        delay(500L * attempt)
                        // Query server-confirmed byte offset before retrying chunk
                        val query = runCatching { transport.queryOffset(sessionUrl, request.idToken) }.getOrNull()
                        val confirmed = query?.sizeReceived
                        if (confirmed != null && confirmed in offset..(offset + filled)) {
                            val advance = (confirmed - offset).toInt()
                            chunkStartInBuffer = advance
                            if (advance == filled) {
                                finalizeBody = query.body
                                chunkDone = true
                            }
                        }
                        continue
                    }

                    when {
                        resp.statusCode == 308 || (resp.statusCode in 200..299 && !isFinalChunk) -> {
                            val received = resp.sizeReceived
                            if (received != null && received in offset until (offset + filled)) {
                                chunkStartInBuffer = (received - offset).toInt()
                                attempt++
                                if (attempt > request.maxRetriesPerChunk) {
                                    return@withContext Result.failure(
                                        IOException("Upload stalled at byte $received while sending chunk #$chunkIndex.")
                                    )
                                }
                            } else {
                                chunkDone = true
                            }
                        }
                        resp.statusCode in 200..299 && isFinalChunk -> {
                            finalizeBody = resp.body
                            chunkDone = true
                        }
                        resp.statusCode == 429 || resp.statusCode in 500..599 -> {
                            attempt++
                            if (attempt > request.maxRetriesPerChunk) {
                                val detail = extractServerErrorMessage(resp.body, "Server error HTTP ${resp.statusCode}")
                                return@withContext Result.failure(ChunkedUploadHttpException(resp.statusCode, detail))
                            }
                            delay(500L * attempt)
                            val query = runCatching { transport.queryOffset(sessionUrl, request.idToken) }.getOrNull()
                            val confirmed = query?.sizeReceived
                            if (confirmed != null && confirmed in offset..(offset + filled)) {
                                val advance = (confirmed - offset).toInt()
                                chunkStartInBuffer = advance
                                if (advance == filled && query.uploadStatus.equals("final", ignoreCase = true)) {
                                    finalizeBody = query.body
                                    chunkDone = true
                                }
                            }
                        }
                        else -> {
                            val detail = extractServerErrorMessage(
                                resp.body,
                                "Upload rejected with HTTP ${resp.statusCode}.",
                            )
                            return@withContext Result.failure(ChunkedUploadHttpException(resp.statusCode, detail))
                        }
                    }
                }

                offset += filled
                val effectiveTotal = if (reportedTotal > offset) reportedTotal else offset
                val fraction = if (effectiveTotal > 0L) {
                    (offset.toDouble() / effectiveTotal.toDouble()).toFloat().coerceIn(0f, 1f)
                } else {
                    0f
                }
                runCatching { onProgress(fraction, offset, effectiveTotal) }

                if (isFinalChunk) break
            }

            val token = extractFirstDownloadToken(finalizeBody)
            val downloadUrl = if (token.isNotBlank()) {
                buildDownloadUrl(request.bucket, request.storagePath, token)
            } else {
                ""
            }
            Result.success(StorageUploadResult(storagePath = request.storagePath, downloadUrl = downloadUrl))
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            try {
                input?.close()
            } catch (_: Throwable) {
            }
        }
    }

    private class HttpUrlConnectionResumableTransport : ResumableUploadTransport {
        override fun startSession(
            endpointUrl: String,
            idToken: String,
            storagePath: String,
            contentType: String,
            totalBytes: Long,
        ): ChunkedUploadResponse {
            val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Authorization", "Firebase $idToken")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("X-Goog-Upload-Protocol", "resumable")
                setRequestProperty("X-Goog-Upload-Command", "start")
                setRequestProperty("X-Goog-Upload-Header-Content-Type", contentType)
                if (totalBytes > 0L) {
                    setRequestProperty("X-Goog-Upload-Header-Content-Length", totalBytes.toString())
                }
            }
            return try {
                val payload = JSONObject()
                    .put("name", storagePath.trimStart('/'))
                    .put("contentType", contentType)
                    .toString()
                    .toByteArray(Charsets.UTF_8)
                conn.setFixedLengthStreamingMode(payload.size)
                conn.outputStream.use { it.write(payload) }
                val code = conn.responseCode
                val body = readBody(conn, code)
                val uploadUrl = conn.getHeaderField("X-Goog-Upload-URL")
                    ?: conn.getHeaderField("x-goog-upload-url")
                ChunkedUploadResponse(statusCode = code, body = body, uploadUrl = uploadUrl)
            } finally {
                conn.disconnect()
            }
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
            val command = if (finalize) "upload, finalize" else "upload"
            val conn = (URL(sessionUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Authorization", "Firebase $idToken")
                setRequestProperty("X-Goog-Upload-Offset", offset.toString())
                setRequestProperty("X-Goog-Upload-Command", command)
                setRequestProperty("Content-Length", chunkLength.toString())
                // Crucial: prevents HttpURLConnection from buffering the request body in RAM
                setFixedLengthStreamingMode(chunkLength)
            }
            return try {
                conn.outputStream.use { out ->
                    out.write(chunkBuffer, chunkStart, chunkLength)
                    out.flush()
                }
                val code = conn.responseCode
                val body = readBody(conn, code)
                val status = conn.getHeaderField("X-Goog-Upload-Status")
                    ?: conn.getHeaderField("x-goog-upload-status")
                val sizeReceived = (conn.getHeaderField("X-Goog-Upload-Size-Received")
                    ?: conn.getHeaderField("x-goog-upload-size-received"))
                    ?.toLongOrNull()
                ChunkedUploadResponse(
                    statusCode = code,
                    body = body,
                    uploadStatus = status,
                    sizeReceived = sizeReceived,
                )
            } finally {
                conn.disconnect()
            }
        }

        override fun queryOffset(sessionUrl: String, idToken: String): ChunkedUploadResponse {
            val conn = (URL(sessionUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Authorization", "Firebase $idToken")
                setRequestProperty("X-Goog-Upload-Command", "query")
                setFixedLengthStreamingMode(0)
            }
            return try {
                val code = conn.responseCode
                val body = readBody(conn, code)
                val status = conn.getHeaderField("X-Goog-Upload-Status")
                    ?: conn.getHeaderField("x-goog-upload-status")
                val sizeReceived = (conn.getHeaderField("X-Goog-Upload-Size-Received")
                    ?: conn.getHeaderField("x-goog-upload-size-received"))
                    ?.toLongOrNull()
                ChunkedUploadResponse(
                    statusCode = code,
                    body = body,
                    uploadStatus = status,
                    sizeReceived = sizeReceived,
                )
            } finally {
                conn.disconnect()
            }
        }

        private fun readBody(conn: HttpURLConnection, code: Int): String = runCatching {
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        }.getOrDefault("")
    }
}
