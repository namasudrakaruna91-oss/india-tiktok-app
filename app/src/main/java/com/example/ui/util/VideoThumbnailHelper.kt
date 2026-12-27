package com.example.ui.util

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import com.example.data.VideoRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Resolves real video frame thumbnails for both newly uploaded videos and older videos:
 * 1. Explicit HTTPS / local thumbnailUrl when present.
 * 2. Cloudinary automatic frame extraction URL (`so_0/<public_id>.jpg`) derived from videoUrl/secure_url.
 * 3. Async in-memory cached MediaMetadataRetriever frame extraction for non-Cloudinary video URLs.
 */
object VideoThumbnailHelper {

    private val videoExtensionRegex = Regex("""\.(mp4|mov|webm|mkv|m4v|3gp|avi)(\?.*)?$""", RegexOption.IGNORE_CASE)
    private val cloudinaryTransformRegex = Regex("""/video/upload/(?:so_\d+|[^/]+,[^/]+)/""")

    private val frameCache: LruCache<String, Bitmap> by lazy {
        object : LruCache<String, Bitmap>(24 * 1024) { // 24 MB soft cap (in KB)
            override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    /**
     * Converts a Cloudinary video URL into a real JPEG frame URL served by Cloudinary at 0s:
     * e.g. https://res.cloudinary.com/<cloud>/video/upload/v123/abc.mp4
     *   -> https://res.cloudinary.com/<cloud>/video/upload/so_0/v123/abc.jpg
     * Returns empty string for non-Cloudinary URLs.
     */
    fun deriveCloudinaryThumbnailUrl(rawVideoUrl: String): String {
        val clean = rawVideoUrl.trim()
        if (clean.isEmpty()) return ""
        if (!clean.contains("res.cloudinary.com", ignoreCase = true)) return ""
        val marker = "/video/upload/"
        val markerIdx = clean.indexOf(marker, ignoreCase = true)
        if (markerIdx < 0) return ""
        val prefix = clean.substring(0, markerIdx + marker.length)
        val afterMarker = clean.substring(markerIdx + marker.length)
        val baseWithoutQuery = afterMarker.substringBefore('?').substringBefore('#')
        if (baseWithoutQuery.isBlank()) return ""
        val jpgPath = if (videoExtensionRegex.containsMatchIn(baseWithoutQuery)) {
            baseWithoutQuery.replace(videoExtensionRegex, ".jpg")
        } else if (!baseWithoutQuery.endsWith(".jpg", ignoreCase = true)) {
            "$baseWithoutQuery.jpg"
        } else {
            baseWithoutQuery
        }
        val transformed = if (cloudinaryTransformRegex.containsMatchIn(clean) ||
            baseWithoutQuery.startsWith("so_", ignoreCase = true)
        ) {
            jpgPath
        } else {
            "so_0/$jpgPath"
        }
        return "$prefix$transformed"
    }

    fun resolveBestThumbnailUrl(video: VideoRecord): String {
        val explicit = video.thumbnailUrl.trim()
        if (explicit.isNotEmpty() && MediaDownloader.isPlayableUri(explicit)) {
            return explicit
        }
        val videoSource = video.videoUrl.ifBlank { video.secure_url }.trim()
        val cloudinaryFrame = deriveCloudinaryThumbnailUrl(videoSource)
        if (cloudinaryFrame.isNotEmpty()) return cloudinaryFrame
        return ""
    }

    fun getCachedFrame(videoUrl: String): Bitmap? {
        val key = videoUrl.trim()
        if (key.isEmpty()) return null
        return runCatching { frameCache.get(key) }.getOrNull()
    }

    suspend fun extractAndCacheFrame(context: Context, videoUrl: String): Bitmap? {
        val key = videoUrl.trim()
        if (key.isEmpty()) return null
        getCachedFrame(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            var retriever: MediaMetadataRetriever? = null
            try {
                retriever = MediaMetadataRetriever()
                val parsed = runCatching { Uri.parse(key) }.getOrNull()
                val scheme = parsed?.scheme?.lowercase().orEmpty()
                if (scheme == "content" || scheme == "file" || scheme == "android.resource") {
                    retriever.setDataSource(context.applicationContext, parsed)
                } else if (scheme == "http" || scheme == "https") {
                    retriever.setDataSource(key, HashMap())
                } else {
                    return@withContext null
                }
                val raw = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: return@withContext null
                val scaled = scaleBitmapDown(raw, maxSidePx = 480)
                if (scaled !== raw) {
                    runCatching { raw.recycle() }
                }
                runCatching { frameCache.put(key, scaled) }
                scaled
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever?.release() }
            }
        }
    }

    suspend fun captureCompressedJpegFrame(context: Context, uriString: String): ByteArray? {
        val bmp = extractAndCacheFrame(context, uriString) ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                ByteArrayOutputStream().use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 78, out)
                    out.toByteArray()
                }
            }.getOrNull()
        }
    }

    private fun scaleBitmapDown(src: Bitmap, maxSidePx: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return src
        val longest = maxOf(w, h)
        if (longest <= maxSidePx) return src
        val ratio = maxSidePx.toFloat() / longest.toFloat()
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return runCatching { Bitmap.createScaledBitmap(src, targetW, targetH, true) }.getOrDefault(src)
    }
}

/**
 * Displays a real thumbnail frame for a video card:
 * 1. Explicit thumbnailUrl or derived Cloudinary `so_0` frame `.jpg` via Coil AsyncImage.
 * 2. Real frame extracted from videoUrl via MediaMetadataRetriever on Dispatchers.IO.
 * 3. Plain black background while loading or if no frame exists (never stock/demo photos).
 */
@Composable
fun VideoThumbnailImage(
    video: VideoRecord,
    contentDescription: String,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") fallbackDrawableRes: Int? = null,
) {
    val context = LocalContext.current
    val resolvedRemoteThumb = remember(video.id, video.thumbnailUrl, video.videoUrl, video.secure_url) {
        VideoThumbnailHelper.resolveBestThumbnailUrl(video)
    }
    val videoSource = remember(video.id, video.videoUrl, video.secure_url) {
        video.videoUrl.ifBlank { video.secure_url }.trim()
    }
    var extractedBitmap by remember(videoSource, resolvedRemoteThumb) {
        mutableStateOf(
            if (resolvedRemoteThumb.isEmpty() && videoSource.isNotEmpty()) {
                VideoThumbnailHelper.getCachedFrame(videoSource)
            } else {
                null
            }
        )
    }
    var remoteLoadFailed by remember(resolvedRemoteThumb) { mutableStateOf(false) }

    LaunchedEffect(resolvedRemoteThumb, remoteLoadFailed, videoSource) {
        if ((resolvedRemoteThumb.isEmpty() || remoteLoadFailed) &&
            videoSource.isNotEmpty() &&
            MediaDownloader.isPlayableUri(videoSource) &&
            !video.mediaType.equals("photo", ignoreCase = true)
        ) {
            if (extractedBitmap == null) {
                extractedBitmap = VideoThumbnailHelper.extractAndCacheFrame(context, videoSource)
            }
        }
    }

    val bitmap = extractedBitmap
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        when {
            resolvedRemoteThumb.isNotEmpty() && !remoteLoadFailed -> {
                AsyncImage(
                    model = resolvedRemoteThumb,
                    contentDescription = contentDescription,
                    onError = { remoteLoadFailed = true },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            bitmap != null && !bitmap.isRecycled -> {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> {
                // Plain black background when no real video frame is available yet.
            }
        }
    }
}
