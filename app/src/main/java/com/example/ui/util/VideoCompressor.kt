package com.example.ui.util

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

/**
 * Thrown when a video exceeds Cloudinary's 100 MB limit and cannot be compressed under it.
 */
class VideoTooBigException(
    message: String = VideoCompressor.VIDEO_TOO_BIG_MESSAGE,
    cause: Throwable? = null,
) : IllegalArgumentException(message, cause)

data class VideoCompressionResult(
    val outputFile: File,
    val originalBytes: Long,
    val compressedBytes: Long,
)

enum class UploadSizePlan {
    DIRECT_UPLOAD,
    COMPRESS_FIRST,
    REJECT_TOO_BIG,
}

/**
 * On-device H.264 / AAC 720p video compressor backed by AndroidX Media3 Transformer.
 *
 * Keeps audio intact, targets <= 85 MB output so compressed videos fit safely under
 * Cloudinary's 100 MB (104,857,600 byte) limit, and reports live progress percentage.
 */
object VideoCompressor {
    const val CLOUDINARY_MAX_VIDEO_BYTES: Long = 100L * 1024L * 1024L // 104,857,600 bytes
    const val COMPRESSION_TRIGGER_BYTES: Long = 90L * 1024L * 1024L  // Auto-compress > 90 MB
    const val TARGET_COMPRESSED_MAX_BYTES: Long = 85L * 1024L * 1024L // Safety margin < 100 MB
    const val TARGET_SHORT_SIDE_PX: Int = 720
    const val AUDIO_BITRATE_BPS: Int = 128_000
    const val MIN_VIDEO_BITRATE_BPS: Int = 800_000
    const val MAX_VIDEO_BITRATE_BPS: Int = 3_500_000
    const val VIDEO_TOO_BIG_MESSAGE: String = "Video too big, please choose a video under 100 MB"
    const val VIDEO_TOO_BIG_ERROR_CODE: String = "VIDEO_TOO_BIG"

    private const val PROGRESS_POLL_INTERVAL_MS = 250L
    private const val DISK_SAFETY_BUFFER_BYTES = 20L * 1024L * 1024L

    fun needsCompression(sizeBytes: Long): Boolean =
        sizeBytes > COMPRESSION_TRIGGER_BYTES

    fun exceedsCloudinaryLimit(sizeBytes: Long): Boolean =
        sizeBytes > CLOUDINARY_MAX_VIDEO_BYTES

    fun shouldDownscaleTo720p(width: Int, height: Int): Boolean =
        width > 0 && height > 0 && minOf(width, height) > TARGET_SHORT_SIDE_PX

    fun planUploadSize(sizeBytes: Long): UploadSizePlan = when {
        sizeBytes > COMPRESSION_TRIGGER_BYTES -> UploadSizePlan.COMPRESS_FIRST
        else -> UploadSizePlan.DIRECT_UPLOAD
    }

    fun planPostCompressionSize(compressedBytes: Long): UploadSizePlan = when {
        compressedBytes <= 0L || compressedBytes > CLOUDINARY_MAX_VIDEO_BYTES -> UploadSizePlan.REJECT_TOO_BIG
        else -> UploadSizePlan.DIRECT_UPLOAD
    }

    /**
     * Computes a reasonable 720p H.264 target video bitrate so video + AAC audio fits within
     * [targetMaxBytes] while staying clamped to watchable quality bounds.
     */
    fun calculateTargetVideoBitrate(
        durationSec: Long,
        targetMaxBytes: Long = TARGET_COMPRESSED_MAX_BYTES,
        originalSizeBytes: Long = 0L,
    ): Int {
        if (durationSec <= 0L) {
            // When metadata duration is unavailable on a very large video (>100 MB), use a
            // conservative 1.8 Mbps target instead of 3.5 Mbps so output fits safely under 100 MB.
            return if (originalSizeBytes > CLOUDINARY_MAX_VIDEO_BYTES) 1_800_000 else MAX_VIDEO_BITRATE_BPS
        }
        val totalBudgetBitsPerSec = (targetMaxBytes * 8L) / durationSec
        val videoBudget = (totalBudgetBitsPerSec - AUDIO_BITRATE_BPS.toLong()).toInt()
        return videoBudget.coerceIn(MIN_VIDEO_BITRATE_BPS, MAX_VIDEO_BITRATE_BPS)
    }

    fun buildCompressedFileName(originalName: String): String {
        val base = originalName.trim()
            .substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
            .take(60)
            .ifBlank { "kabrazo_video" }
        return "${base}_720p.mp4"
    }

    fun isCloudinarySizeLimitError(error: Throwable?): Boolean {
        if (error == null) return false
        val chain = generateSequence(error) { it.cause }.toList()
        return chain.any { ex ->
            ex is VideoTooBigException || run {
                val msg = ex.message.orEmpty().lowercase(Locale.US)
                msg.contains("file size too large") ||
                    msg.contains("104857600") ||
                    msg.contains("video too big") ||
                    msg.contains("under 100 mb")
            }
        }
    }

    fun isVideoTooBigErrorCodeOrMessage(errorCode: String, message: String): Boolean {
        if (errorCode.equals(VIDEO_TOO_BIG_ERROR_CODE, ignoreCase = true)) return true
        val lower = message.lowercase(Locale.US)
        return lower.contains("file size too large") ||
            lower.contains("104857600") ||
            lower.contains("video too big") ||
            lower.contains("under 100 mb")
    }

    private data class VideoProbe(
        val width: Int,
        val height: Int,
        val durationSec: Long,
    )

    private fun probeVideo(context: Context, uri: Uri): VideoProbe {
        var retriever: MediaMetadataRetriever? = null
        return try {
            val mmr = MediaMetadataRetriever()
            retriever = mmr
            val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
            if (scheme == "file" || scheme.isBlank()) {
                val path = uri.path ?: uri.toString()
                mmr.setDataSource(path)
            } else {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    mmr.setDataSource(pfd.fileDescriptor)
                } ?: return VideoProbe(0, 0, 0L)
            }
            val rawW = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val durationSec = if (durationMs > 0L) (durationMs + 999L) / 1000L else 0L
            VideoProbe(rawW, rawH, durationSec)
        } catch (_: Throwable) {
            VideoProbe(0, 0, 0L)
        } finally {
            runCatching { retriever?.release() }
        }
    }

    /**
     * Compresses [inputUri] on-device to 720p H.264 MP4 keeping audio.
     * Caller owns deleting [VideoCompressionResult.outputFile] after upload finishes.
     */
    @OptIn(UnstableApi::class)
    suspend fun compressTo720pH264(
        context: Context,
        inputUri: Uri,
        originalSizeBytes: Long,
        onProgress: (fraction: Float, percent: Int) -> Unit = { _, _ -> },
    ): Result<VideoCompressionResult> {
        val tmpDir = File(context.cacheDir, "upload_tmp").apply { mkdirs() }
        val usableSpace = runCatching { tmpDir.usableSpace }.getOrDefault(0L)
        if (usableSpace in 1L until (TARGET_COMPRESSED_MAX_BYTES + DISK_SAFETY_BUFFER_BYTES)) {
            return Result.failure(VideoTooBigException(VIDEO_TOO_BIG_MESSAGE))
        }

        val probe = withContext(Dispatchers.IO) { probeVideo(context, inputUri) }
        val targetBitrate = calculateTargetVideoBitrate(
            durationSec = probe.durationSec,
            originalSizeBytes = originalSizeBytes,
        )
        val downscale = shouldDownscaleTo720p(probe.width, probe.height)
        val outputFile = File(tmpDir, "compressed_${UUID.randomUUID().toString().replace("-", "")}.mp4")

        return try {
            onProgress(0f, 0)
            val result = withContext(Dispatchers.Main) {
                coroutineScope {
                    val videoEncoderSettings = VideoEncoderSettings.Builder()
                        .setBitrate(targetBitrate)
                        .build()
                    val encoderFactory = DefaultEncoderFactory.Builder(context.applicationContext)
                        .setRequestedVideoEncoderSettings(videoEncoderSettings)
                        .setEnableFallback(true)
                        .build()

                    val videoEffects = if (downscale) {
                        listOf(Presentation.createForShortSide(TARGET_SHORT_SIDE_PX))
                    } else {
                        emptyList()
                    }
                    val editedMediaItem = EditedMediaItem.Builder(MediaItem.fromUri(inputUri))
                        .setEffects(Effects(emptyList(), videoEffects))
                        .build()

                    val progressHolder = ProgressHolder()
                    val transformer = Transformer.Builder(context.applicationContext)
                        .setEncoderFactory(encoderFactory)
                        .setVideoMimeType(MimeTypes.VIDEO_H264)
                        .setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .build()

                    val poller = launch {
                        var lastPct = -1
                        while (isActive) {
                            when (transformer.getProgress(progressHolder)) {
                                Transformer.PROGRESS_STATE_AVAILABLE -> {
                                    val pct = progressHolder.progress.coerceIn(0, 99)
                                    if (pct != lastPct) {
                                        lastPct = pct
                                        onProgress(pct / 100f, pct)
                                    }
                                }
                                else -> Unit
                            }
                            delay(PROGRESS_POLL_INTERVAL_MS)
                        }
                    }

                    try {
                        suspendCancellableCoroutine<Result<Unit>> { cont ->
                            val listener = object : Transformer.Listener {
                                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                    if (cont.isActive) cont.resume(Result.success(Unit))
                                }

                                override fun onError(
                                    composition: Composition,
                                    exportResult: ExportResult,
                                    exportException: ExportException,
                                ) {
                                    if (cont.isActive) cont.resume(Result.failure(exportException))
                                }
                            }
                            transformer.addListener(listener)
                            cont.invokeOnCancellation {
                                runCatching { transformer.cancel() }
                            }
                            try {
                                transformer.start(editedMediaItem, outputFile.absolutePath)
                            } catch (t: Throwable) {
                                if (cont.isActive) cont.resume(Result.failure(t))
                            }
                        }
                    } finally {
                        poller.cancel()
                    }
                }
            }

            if (result.isFailure) {
                runCatching { outputFile.delete() }
                return Result.failure(VideoTooBigException(VIDEO_TOO_BIG_MESSAGE, result.exceptionOrNull()))
            }

            val compressedLen = runCatching { outputFile.length() }.getOrDefault(0L)
            if (!outputFile.exists() || compressedLen <= 0L || compressedLen > CLOUDINARY_MAX_VIDEO_BYTES) {
                runCatching { outputFile.delete() }
                return Result.failure(VideoTooBigException(VIDEO_TOO_BIG_MESSAGE))
            }

            onProgress(1f, 100)
            Result.success(
                VideoCompressionResult(
                    outputFile = outputFile,
                    originalBytes = originalSizeBytes.coerceAtLeast(0L),
                    compressedBytes = compressedLen,
                )
            )
        } catch (e: CancellationException) {
            runCatching { outputFile.delete() }
            throw e
        } catch (t: Throwable) {
            runCatching { outputFile.delete() }
            Result.failure(VideoTooBigException(VIDEO_TOO_BIG_MESSAGE, t))
        }
    }
}
