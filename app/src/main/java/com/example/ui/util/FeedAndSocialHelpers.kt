package com.example.ui.util

import com.example.data.CommentRecord
import com.example.data.FollowRecord
import com.example.data.ProfileRecord
import com.example.data.VideoRecord

data class CreatorStats(
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val videosCount: Long = 0L,
    val totalLikes: Long = 0L,
    val totalViews: Long = 0L,
)

data class VideoEngagementSnapshot(
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val savesCount: Long = 0L,
    val sharesCount: Long = 0L,
    val viewsCount: Long = 0L,
    val actualCommentsCount: Long? = null,
)

data class ThreadedComment(
    val comment: CommentRecord,
    val replies: List<CommentRecord> = emptyList(),
)

data class PaginatedFeedSlice(
    val items: List<VideoRecord>,
    val hasMore: Boolean,
    val totalUnique: Int,
)

data class VideoScaleResult(
    val scaleX: Float,
    val scaleY: Float,
    val useCenterCrop: Boolean,
)

data class ShareTarget(
    val id: String,
    val label: String,
    val packageName: String,
    val isHighlighted: Boolean = false,
)

data class ConnectionItem(
    val userId: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String,
    val verified: Boolean,
)

object FeedAndSocialHelpers {
    const val DEFAULT_FEED_PAGE_SIZE = 10

    val shareTargets: List<ShareTarget> = listOf(
        ShareTarget(id = "whatsapp", label = "WhatsApp", packageName = "com.whatsapp", isHighlighted = true),
        ShareTarget(id = "facebook", label = "Facebook", packageName = "com.facebook.katana"),
        ShareTarget(id = "instagram", label = "Instagram", packageName = "com.instagram.android"),
        ShareTarget(id = "telegram", label = "Telegram", packageName = "org.telegram.messenger"),
    )

    fun buildShareMessage(creatorUsername: String, videoId: String): String {
        val shareUrl = MediaDownloader.buildShareUrl(videoId)
        val cleanHandle = creatorUsername.trim().ifBlank { "creator" }
        return "Watch @$cleanHandle on KABRAZO: $shareUrl"
    }

    /**
     * Computes real creator statistics strictly from existing database records.
     * Never invents fake counts.
     */
    fun computeCreatorStats(
        videos: List<VideoRecord>,
        creatorUid: String,
        creatorUsername: String,
        followersCount: Long,
        followingCount: Long,
    ): CreatorStats {
        val matchingVideos = videos
            .filter { video ->
                val matchesUid = creatorUid.isNotBlank() && video.userId == creatorUid
                val matchesHandle = creatorUsername.isNotBlank() && video.creatorUsername.equals(creatorUsername, ignoreCase = true)
                matchesUid || matchesHandle
            }
            .distinctBy { it.id }

        return CreatorStats(
            followersCount = followersCount.coerceAtLeast(0L),
            followingCount = followingCount.coerceAtLeast(0L),
            videosCount = matchingVideos.size.toLong(),
            totalLikes = matchingVideos.sumOf { it.likesCount.coerceAtLeast(0L) },
            totalViews = matchingVideos.sumOf { it.viewsCount.coerceAtLeast(0L) },
        )
    }

    /**
     * Resolves connection entries (followers or following) from real /Follows records joined
     * against known /Profiles records without fabricating users.
     */
    fun resolveConnections(
        follows: List<FollowRecord>,
        profiles: List<ProfileRecord>,
        isFollowersList: Boolean,
    ): List<ConnectionItem> {
        val profileByUid = profiles.associateBy { it.userId }
        val seenIds = mutableSetOf<String>()
        return follows.mapNotNull { record ->
            val targetUid = if (isFollowersList) record.followerId else record.followingId
            if (targetUid.isBlank() || !seenIds.add(targetUid)) return@mapNotNull null
            val profile = profileByUid[targetUid]
            val fallbackHandle = if (!isFollowersList && record.followingUsername.isNotBlank()) {
                record.followingUsername
            } else {
                targetUid.take(12)
            }
            val handle = profile?.username?.takeIf { it.isNotBlank() } ?: fallbackHandle
            ConnectionItem(
                userId = targetUid,
                username = handle,
                displayName = profile?.displayName?.takeIf { it.isNotBlank() } ?: handle,
                avatarUrl = profile?.avatarUrl.orEmpty(),
                verified = profile?.verified == true,
            )
        }
    }

    /**
     * Groups replies cleanly beneath their parent comment ID, keeping chronological order
     * and preserving orphaned replies safely so no comment is ever hidden.
     */
    fun groupThreadedComments(comments: List<CommentRecord>): List<ThreadedComment> {
        if (comments.isEmpty()) return emptyList()
        val sortKey: (CommentRecord) -> Pair<Long, String> = { c ->
            (c.createdAt?.seconds ?: Long.MAX_VALUE) to c.id
        }
        val unique = comments.distinctBy { it.id.ifBlank { "${it.userId}_${it.body}_${it.createdAt?.seconds}" } }
        val topLevelIds = unique.filter { it.parentCommentId.isBlank() && it.id.isNotBlank() }.map { it.id }.toSet()

        val roots = unique
            .filter { it.parentCommentId.isBlank() || it.parentCommentId !in topLevelIds }
            .sortedWith(compareBy({ sortKey(it).first }, { sortKey(it).second }))

        val repliesByParent = unique
            .filter { it.parentCommentId.isNotBlank() && it.parentCommentId in topLevelIds }
            .groupBy { it.parentCommentId }
            .mapValues { (_, list) -> list.sortedWith(compareBy({ sortKey(it).first }, { sortKey(it).second })) }

        return roots.map { root ->
            ThreadedComment(
                comment = root,
                replies = repliesByParent[root.id].orEmpty(),
            )
        }
    }

    fun deduplicateVideos(videos: List<VideoRecord>): List<VideoRecord> {
        val seen = mutableSetOf<String>()
        return videos.filter { video ->
            video.id.isNotBlank() && seen.add(video.id)
        }
    }

    val LIVE_FEED_STATUSES: Set<String> = setOf("approved", "pending")
    val HIDDEN_FEED_STATUSES: Set<String> = setOf("removed", "rejected", "hidden")

    fun isVideoVisibleOnHomeFeed(
        video: VideoRecord,
        flaggedAdultIds: Set<String> = emptySet(),
    ): Boolean {
        val status = video.status.trim().lowercase()
        if (status !in LIVE_FEED_STATUSES) return false
        return AppSafetyAndLanguageHelper.isVideoSafeForDiscovery(video, flaggedAdultIds)
    }

    /**
     * Merges public uploaded videos (auto-approved and legacy pending items awaiting migration)
     * with the current user's own uploaded videos, strictly excluding removed/rejected/hidden/draft
     * items and keeping the newest videos first without duplicates.
     */
    fun mergeForYouFeed(
        approvedVideos: List<VideoRecord>,
        myVideos: List<VideoRecord>,
        currentUserId: String,
        flaggedAdultIds: Set<String> = emptySet(),
    ): List<VideoRecord> {
        val publicVisible = approvedVideos.filter { video ->
            isVideoVisibleOnHomeFeed(video, flaggedAdultIds)
        }
        val cleanUid = currentUserId.trim()
        val ownVisible = if (cleanUid.isEmpty()) {
            emptyList()
        } else {
            myVideos.filter { video ->
                val isOwn = video.userId.trim() == cleanUid || video.userId.isBlank()
                val status = video.status.trim().lowercase()
                val notHidden = status !in HIDDEN_FEED_STATUSES
                isOwn && notHidden && video.copyrightStatus != "blocked"
            }
        }
        // Prefer approved records whenever both lists contain the same ID; keep all unique IDs.
        val byId = LinkedHashMap<String, VideoRecord>()
        publicVisible.forEach { v ->
            if (v.id.isNotBlank()) {
                val existing = byId[v.id]
                val incomingApproved = v.status.trim().equals("approved", ignoreCase = true)
                if (existing == null || incomingApproved) {
                    byId[v.id] = v
                }
            }
        }
        ownVisible.forEach { v ->
            if (v.id.isNotBlank() && !byId.containsKey(v.id)) {
                byId[v.id] = v
            }
        }
        return byId.values.sortedWith(
            compareByDescending<VideoRecord> { it.createdAt?.toDate()?.time ?: 0L }
                .thenByDescending { it.id },
        )
    }

    /**
     * Merges Firestore-delivered videos with locally confirmed recent uploads so newly created
     * videos appear instantly in Profile and Home even before the snapshot listener reconnects.
     * Remote documents take precedence whenever the same ID exists in both lists.
     */
    fun mergeWithRecentUploads(
        remoteVideos: List<VideoRecord>,
        recentUploads: List<VideoRecord>,
    ): List<VideoRecord> {
        if (recentUploads.isEmpty()) return remoteVideos
        val byId = LinkedHashMap<String, VideoRecord>()
        remoteVideos.forEach { v -> if (v.id.isNotBlank()) byId[v.id] = v }
        recentUploads.forEach { v ->
            if (v.id.isNotBlank() && !byId.containsKey(v.id)) {
                byId[v.id] = v
            }
        }
        return byId.values.sortedWith(
            compareByDescending<VideoRecord> { it.createdAt?.toDate()?.time ?: 0L }
                .thenByDescending { it.id },
        )
    }

    /**
     * Sorts moderation queue items with pending uploads first, followed by approved, draft,
     * rejected, hidden, and removed items (newest first within each group).
     */
    fun sortModerationVideosPendingFirst(videos: List<VideoRecord>): List<VideoRecord> {
        fun priority(status: String): Int = when (status.trim().lowercase()) {
            "pending" -> 0
            "approved" -> 1
            "draft" -> 2
            "rejected" -> 3
            "hidden" -> 4
            "removed" -> 5
            else -> 6
        }
        return videos.sortedWith(
            compareBy<VideoRecord> { priority(it.status) }
                .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
                .thenByDescending { it.id },
        )
    }

    fun deduplicateAndPaginateVideos(
        videos: List<VideoRecord>,
        pageSize: Int = DEFAULT_FEED_PAGE_SIZE,
        pageCount: Int = 1,
    ): PaginatedFeedSlice {
        val safePageSize = pageSize.coerceAtLeast(1)
        val safePageCount = pageCount.coerceAtLeast(1)
        val unique = deduplicateVideos(videos)
        val limit = (safePageSize * safePageCount).coerceAtMost(unique.size)
        return PaginatedFeedSlice(
            items = unique.subList(0, limit),
            hasMore = limit < unique.size,
            totalUnique = unique.size,
        )
    }

    fun nextAutoScrollIndex(
        autoScrollEnabled: Boolean,
        currentIndex: Int,
        totalCount: Int,
    ): Int? {
        if (!autoScrollEnabled || totalCount <= 1) return null
        val next = currentIndex + 1
        return if (next in 0 until totalCount) next else null
    }

    /**
     * Builds the vertical pager playlist for WatchVideoScreen so opening a video from Profile,
     * Explore, Search, or a share link still lets the user swipe up/down and auto-scroll through
     * the rest of the feed. Prepends [selectedVideo] if it is not already in [feedVideos].
     */
    fun buildWatchFeed(
        selectedVideo: VideoRecord,
        feedVideos: List<VideoRecord>,
    ): List<VideoRecord> {
        val uniqueFeed = deduplicateVideos(feedVideos)
        if (selectedVideo.id.isBlank()) return uniqueFeed
        return if (uniqueFeed.any { it.id == selectedVideo.id }) {
            uniqueFeed
        } else {
            listOf(selectedVideo) + uniqueFeed
        }
    }

    fun computePlaybackProgress(positionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        return (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Computes TextureView center-anchored scale factors preserving the source video's exact
     * aspect ratio without stretching:
     * - Matching/close orientation (cropFactor <= maxCropFactor) uses center-crop to fill 100%.
     * - Mismatched extreme orientation (e.g. 16:9 landscape on a tall portrait phone) uses
     *   center-fit so the full frame is centered without cutting off most of the picture.
     */
    fun computeVideoScale(
        viewWidth: Float,
        viewHeight: Float,
        videoWidth: Float,
        videoHeight: Float,
        maxCropFactor: Float = 1.85f,
    ): VideoScaleResult {
        if (viewWidth <= 0f || viewHeight <= 0f || videoWidth <= 0f || videoHeight <= 0f) {
            return VideoScaleResult(1f, 1f, useCenterCrop = false)
        }
        val videoAspect = videoWidth / videoHeight
        val viewAspect = viewWidth / viewHeight
        val cropFactor = maxOf(videoAspect / viewAspect, viewAspect / videoAspect)
        val useCenterCrop = cropFactor <= maxCropFactor
        return if (useCenterCrop) {
            if (videoAspect > viewAspect) {
                VideoScaleResult(scaleX = videoAspect / viewAspect, scaleY = 1f, useCenterCrop = true)
            } else {
                VideoScaleResult(scaleX = 1f, scaleY = viewAspect / videoAspect, useCenterCrop = true)
            }
        } else {
            if (videoAspect > viewAspect) {
                VideoScaleResult(scaleX = 1f, scaleY = viewAspect / videoAspect, useCenterCrop = false)
            } else {
                VideoScaleResult(scaleX = videoAspect / viewAspect, scaleY = 1f, useCenterCrop = false)
            }
        }
    }

    /**
     * Formats time elapsed since upload (e.g., "Just now", "5m ago", "2h ago", "3d ago").
     * Returns an empty string when no upload timestamp is available so UI never shows "0s".
     */
    fun formatRelativeTime(createdAtMillis: Long?, nowMillis: Long = System.currentTimeMillis()): String {
        if (createdAtMillis == null || createdAtMillis <= 0L) return ""
        val diffSec = ((nowMillis - createdAtMillis) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60L -> "Just now"
            diffSec < 3_600L -> "${diffSec / 60L}m ago"
            diffSec < 86_400L -> "${diffSec / 3_600L}h ago"
            diffSec < 604_800L -> "${diffSec / 86_400L}d ago"
            diffSec < 2_592_000L -> "${diffSec / 604_800L}w ago"
            diffSec < 31_536_000L -> "${diffSec / 2_592_000L}mo ago"
            else -> "${diffSec / 31_536_000L}y ago"
        }
    }

    /**
     * Parses a CREATOR_CONNECTIONS route param like "karuna_777|following" into
     * (username, initialTab). Defaults initialTab to "Followers".
     */
    fun parseConnectionParam(param: String): Pair<String, String> {
        val raw = param.trim()
        val sep = raw.indexOf('|')
        if (sep < 0) return raw to "Followers"
        val username = raw.substring(0, sep).trim()
        val tabRaw = raw.substring(sep + 1).trim().lowercase()
        val tab = if (tabRaw == "following") "Following" else "Followers"
        return username to tab
    }

    /**
     * Applies optimistic session view increments without double-counting once Firestore's
     * real-time snapshot delivers a value greater than the recorded baseline.
     */
    fun applySessionViewBoost(
        videos: List<VideoRecord>,
        baselines: Map<String, Long>,
    ): List<VideoRecord> {
        if (baselines.isEmpty()) return videos
        return videos.map { video ->
            val baseline = baselines[video.id]
            if (baseline != null && video.viewsCount <= baseline) {
                video.copy(viewsCount = baseline + 1L)
            } else {
                video
            }
        }
    }

    /**
     * Returns true when [video] belongs to the signed-in user (by userId, or by username fallback
     * when userId is absent on legacy documents).
     */
    fun isOwnVideo(
        video: VideoRecord,
        currentUserId: String,
        currentUsername: String = "",
    ): Boolean {
        val uid = currentUserId.trim()
        if (uid.isNotEmpty() && video.userId.trim() == uid) return true
        val handle = currentUsername.trim()
        if (video.userId.isBlank() && handle.isNotEmpty() &&
            video.creatorUsername.trim().equals(handle, ignoreCase = true)
        ) {
            return true
        }
        return false
    }

    /**
     * Applies optimistic session like-count updates immediately until Firestore confirms the
     * target count, preventing double-counting or stale 0 counts.
     */
    fun applySessionLikeCounts(
        videos: List<VideoRecord>,
        pendingCounts: Map<String, Pair<Boolean, Long>>,
    ): List<VideoRecord> {
        if (pendingCounts.isEmpty()) return videos
        return videos.map { video ->
            val target = pendingCounts[video.id] ?: return@map video
            val (_, expectedCount) = target
            video.copy(likesCount = expectedCount.coerceAtLeast(0L))
        }
    }

    /**
     * Applies optimistic comment count deltas immediately until Firestore's snapshot reflects
     * the updated count, preventing double-counting.
     * Each entry maps videoId -> (baselineFirestoreCount to signedDelta).
     */
    fun applySessionCommentDeltas(
        videos: List<VideoRecord>,
        commentBaselines: Map<String, Pair<Long, Long>>,
    ): List<VideoRecord> {
        if (commentBaselines.isEmpty()) return videos
        return videos.map { video ->
            val (baseline, delta) = commentBaselines[video.id] ?: return@map video
            if (delta == 0L) return@map video
            val alreadySynced = (delta > 0L && video.commentsCount >= baseline + delta) ||
                (delta < 0L && video.commentsCount <= (baseline + delta).coerceAtLeast(0L))
            if (alreadySynced) video
            else video.copy(commentsCount = (baseline + delta).coerceAtLeast(0L))
        }
    }

    /**
     * Guarantees the displayed like count is always >= 0, and at least 1 when this signed-in
     * user's Likes/{videoId}_{uid} record genuinely exists in Firestore (red heart pressed).
     */
    fun resolveDisplayLikesCount(videoLikesCount: Long, isLikedByMe: Boolean): Long {
        val base = videoLikesCount.coerceAtLeast(0L)
        return if (isLikedByMe) maxOf(base, 1L) else base
    }

    /**
     * Guarantees the displayed comment count is always >= 0 and never lower than the real
     * count fetched from the Comments collection.
     */
    fun resolveDisplayCommentsCount(videoCommentsCount: Long, actualCommentsCount: Long?): Long {
        val base = videoCommentsCount.coerceAtLeast(0L)
        val actual = (actualCommentsCount ?: 0L).coerceAtLeast(0L)
        return maxOf(base, actual)
    }

    /**
     * Applies freshly fetched server engagement counts (Videos doc + Comments collection count)
     * and the user's persisted liked state so reopening the app always displays accurate numbers.
     */
    fun applyServerEngagementCounts(
        videos: List<VideoRecord>,
        likedVideoIds: Set<String>,
        serverCounts: Map<String, VideoEngagementSnapshot>,
    ): List<VideoRecord> {
        if (videos.isEmpty()) return videos
        return videos.map { video ->
            val snap = serverCounts[video.id]
            val rawLikes = (snap?.likesCount ?: video.likesCount).coerceAtLeast(0L)
            val rawComments = (snap?.commentsCount ?: video.commentsCount).coerceAtLeast(0L)
            val rawSaves = (snap?.savesCount ?: video.savesCount).coerceAtLeast(0L)
            val rawShares = (snap?.sharesCount ?: video.sharesCount).coerceAtLeast(0L)
            val rawViews = maxOf(video.viewsCount.coerceAtLeast(0L), (snap?.viewsCount ?: 0L).coerceAtLeast(0L))
            val nextLikes = resolveDisplayLikesCount(rawLikes, video.id in likedVideoIds)
            val nextComments = resolveDisplayCommentsCount(rawComments, snap?.actualCommentsCount)
            if (nextLikes == video.likesCount &&
                nextComments == video.commentsCount &&
                rawSaves == video.savesCount &&
                rawShares == video.sharesCount &&
                rawViews == video.viewsCount
            ) {
                video
            } else {
                video.copy(
                    likesCount = nextLikes,
                    commentsCount = nextComments,
                    savesCount = rawSaves,
                    sharesCount = rawShares,
                    viewsCount = rawViews,
                )
            }
        }
    }

    /**
     * Pure fallback check used alongside MediaPlayer.OnCompletionListener so auto-scroll advances
     * reliably even on devices where MediaPlayer suppresses onCompletion.
     */
    fun shouldAutoAdvanceAtPosition(
        autoScrollEnabled: Boolean,
        canAutoAdvance: Boolean,
        isActive: Boolean,
        isPrepared: Boolean,
        positionMs: Long,
        durationMs: Long,
        alreadyFired: Boolean,
    ): Boolean {
        if (!autoScrollEnabled || !canAutoAdvance || !isActive || !isPrepared || alreadyFired) return false
        if (durationMs < 500L) return false
        return positionMs >= (durationMs - 350L)
    }
}
