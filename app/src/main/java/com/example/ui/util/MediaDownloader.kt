package com.example.ui.util

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import com.example.data.VideoRecord

/**
 * Helper for validating video URLs, generating share links, and performing real
 * Android DownloadManager downloads to the device Downloads directory.
 */
object MediaDownloader {
    const val SHARE_HOST = "namasudrakaruna91-oss.github.io"
    const val APP_SCHEME = "indiatiktok"
    const val SHARE_PATH = "/india-tiktok-app/watch.html"
    const val SHARE_BASE_URL = "https://$SHARE_HOST$SHARE_PATH?v="

    fun buildShareUrl(videoId: String): String = "$SHARE_BASE_URL${Uri.encode(videoId.trim())}"

    fun buildAppDeepLink(videoId: String): String = "$APP_SCHEME://watch?id=${Uri.encode(videoId.trim())}"

    /**
     * Parses a shared KABRAZO video URI and returns the exact sanitized video ID,
     * rejecting unrelated hosts, schemes, or invalid characters.
     */
    fun extractSharedVideoId(uri: Uri?): String? {
        if (uri == null) return null
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.path.orEmpty()
        val isOfficialHttps = scheme == "https" &&
            (host == SHARE_HOST || host == "www.$SHARE_HOST") &&
            (path == SHARE_PATH ||
                path == "/india-tiktok-app/watch" ||
                path.startsWith("/india-tiktok-app/watch/") ||
                path == "/watch" ||
                path.startsWith("/watch/"))
        val isCustomScheme = scheme == APP_SCHEME && host == "watch"
        if (!isOfficialHttps && !isCustomScheme) return null

        val queryId = uri.getQueryParameter("v")?.trim()?.takeIf { it.isNotEmpty() }
            ?: uri.getQueryParameter("id")?.trim()?.takeIf { it.isNotEmpty() }
        val pathSegmentId = uri.pathSegments.let { segments ->
            when {
                isOfficialHttps && segments.size >= 3 && segments[0] == "india-tiktok-app" && segments[1] == "watch" -> segments[2].trim()
                isOfficialHttps && segments.size >= 2 && segments[0] == "watch" -> segments[1].trim()
                isCustomScheme && segments.size >= 1 -> segments[0].trim()
                else -> null
            }
        }
        val raw = queryId ?: pathSegmentId?.takeIf { it.isNotEmpty() } ?: return null
        if (raw.length > 128) return null
        return raw.takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-\\s]+$")) }?.trim()
    }

    fun isPlayableUri(uri: String): Boolean {
        val clean = uri.trim().lowercase()
        return clean.startsWith("https://") ||
            clean.startsWith("http://") ||
            clean.startsWith("content://") ||
            clean.startsWith("file://")
    }

    fun isDownloadableRemoteUrl(url: String): Boolean {
        val clean = url.trim().lowercase()
        return clean.startsWith("https://") || clean.startsWith("http://")
    }

    fun validateDownloadUrl(video: VideoRecord): Result<String> {
        if (!video.downloadAllowed) {
            return Result.failure(IllegalStateException("Creator has disabled downloads for this item."))
        }
        val isPhoto = video.mediaType.equals("photo", ignoreCase = true)
        val url = (if (isPhoto && video.videoUrl.isBlank()) video.thumbnailUrl else video.videoUrl).trim()
        if (url.isEmpty()) {
            val label = if (isPhoto) "photo" else "video"
            return Result.failure(
                IllegalStateException("No downloadable $label file URL attached yet. Upload a synced $label (requires Firebase Storage).")
            )
        }
        if (url.startsWith("content://") || url.startsWith("file://")) {
            return Result.failure(
                IllegalStateException("This file is already stored locally on your device.")
            )
        }
        if (!isDownloadableRemoteUrl(url)) {
            return Result.failure(
                IllegalStateException("Unsupported URL. Only http/https media files can be downloaded.")
            )
        }
        return Result.success(url)
    }

    fun enqueueDownload(context: Context, video: VideoRecord): Result<Long> {
        val validUrl = validateDownloadUrl(video).getOrElse { return Result.failure(it) }
        val isPhoto = video.mediaType.equals("photo", ignoreCase = true)
        val ext = if (isPhoto) "jpg" else "mp4"
        return runCatching {
            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                ?: throw IllegalStateException("Android DownloadManager is unavailable on this device.")
            val safeName = video.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { if (isPhoto) "photo" else "video" }
            val request = DownloadManager.Request(Uri.parse(validUrl))
                .setTitle("KABRAZO · @${video.creatorUsername}")
                .setDescription(video.caption.take(80))
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    "kabrazo_${safeName}.$ext",
                )
            manager.enqueue(request)
        }
    }
}
