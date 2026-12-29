package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.R
import com.example.ui.util.AppUpdateAndRoleHelper
import com.example.ui.util.FeedAndSocialHelpers
import com.example.ui.util.MediaPickerHelper
import com.example.ui.util.VideoCompressor
import com.example.ui.util.VideoEngagementSnapshot
import com.example.ui.util.VideoFingerprint
import com.example.ui.util.VideoFingerprintHelper
import com.example.ui.util.VideoThumbnailHelper
import com.example.ui.util.VideoTooBigException
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

class IndiaTikTokRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val MAX_SONG_TITLE_LENGTH = 120
        const val MAX_SINGER_NAME_LENGTH = 100
        const val MAX_MUSIC_DURATION_SEC = 600L // 10 minutes max (matches firestore.rules)

        fun sanitizeVideoSongTitle(raw: String): String? =
            raw.trim().take(MAX_SONG_TITLE_LENGTH).ifBlank { null }

        fun sanitizeVideoSingerName(raw: String): String? =
            raw.trim().take(MAX_SINGER_NAME_LENGTH).ifBlank { null }

        fun validateMusicTrackMetadata(
            title: String,
            singer: String,
            durationSec: Long,
        ): Result<Triple<String, String, Long>> {
            val cleanTitle = title.trim()
            val cleanSinger = singer.trim()
            if (cleanTitle.isEmpty()) {
                return Result.failure(IllegalArgumentException("Song title is required."))
            }
            if (cleanTitle.length > MAX_SONG_TITLE_LENGTH) {
                return Result.failure(
                    IllegalArgumentException("Song title must be $MAX_SONG_TITLE_LENGTH characters or fewer.")
                )
            }
            if (cleanSinger.isEmpty()) {
                return Result.failure(IllegalArgumentException("Singer / artist name is required."))
            }
            if (cleanSinger.length > MAX_SINGER_NAME_LENGTH) {
                return Result.failure(
                    IllegalArgumentException("Singer / artist name must be $MAX_SINGER_NAME_LENGTH characters or fewer.")
                )
            }
            if (durationSec < 0L || durationSec > MAX_MUSIC_DURATION_SEC) {
                return Result.failure(
                    IllegalArgumentException("Duration must be between 0 and $MAX_MUSIC_DURATION_SEC seconds (max 10 minutes).")
                )
            }
            return Result.success(Triple(cleanTitle, cleanSinger, durationSec))
        }

        fun safeDecrementedCount(currentCount: Long): Long? =
            if (currentCount > 0L) currentCount - 1L else null
    }

    private fun requireUid(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun isCurrentUserOwner(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email.equals(SeedCatalog.OWNER_EMAIL, ignoreCase = true) && user.isEmailVerified
    }

    private fun safeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "item" }

    private inline fun <reified T> QuerySnapshot.toObjectsSafe(): List<T> =
        documents.mapNotNull { doc ->
            runCatching {
                doc.toObject(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.onFailure { err ->
                Log.w("FirestoreSafe", "Skipped malformed ${T::class.java.simpleName} doc ${doc.id}: ${err.message}")
            }.getOrNull()
        }

    // --- Real-Time Observed Streams ---

    fun observeCurrentUser(uid: String): Flow<UserRecord?> =
        db.collection("Users").document(uid).snapshots()
            .map { snap ->
                runCatching {
                    snap.toObject(UserRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.getOrNull()
            }

    private fun readLongField(doc: DocumentSnapshot, key: String): Long = when (val v = doc.get(key)) {
        is Number -> v.toLong().coerceAtLeast(0L)
        is String -> v.trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        else -> 0L
    }

    private fun normalizeVideoCounts(video: VideoRecord, doc: DocumentSnapshot): VideoRecord = video.copy(
        id = if (video.id.isBlank()) doc.id else video.id,
        viewsCount = maxOf(video.viewsCount.coerceAtLeast(0L), readLongField(doc, "viewsCount")),
        likesCount = maxOf(video.likesCount.coerceAtLeast(0L), readLongField(doc, "likesCount")),
        commentsCount = maxOf(video.commentsCount.coerceAtLeast(0L), readLongField(doc, "commentsCount")),
        savesCount = maxOf(video.savesCount.coerceAtLeast(0L), readLongField(doc, "savesCount")),
        sharesCount = maxOf(video.sharesCount.coerceAtLeast(0L), readLongField(doc, "sharesCount")),
    )

    private fun parseVideoFallback(doc: DocumentSnapshot, allowNonApproved: Boolean = false): VideoRecord? = runCatching {
        val status = doc.getString("status")?.trim().orEmpty()
        if (!allowNonApproved && !status.equals("approved", ignoreCase = true)) return@runCatching null
        fun readLong(key: String): Long = readLongField(doc, key)
        val hashtags = (doc.get("hashtags") as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }.orEmpty()
        VideoRecord(
            id = doc.id,
            userId = doc.getString("userId").orEmpty(),
            creatorUsername = doc.getString("creatorUsername").orEmpty(),
            creatorDisplayName = doc.getString("creatorDisplayName").orEmpty(),
            caption = doc.getString("caption").orEmpty(),
            videoUrl = doc.getString("videoUrl").orEmpty(),
            secure_url = doc.getString("secure_url").orEmpty(),
            public_id = doc.getString("public_id").orEmpty(),
            thumbnailUrl = doc.getString("thumbnailUrl").orEmpty(),
            storagePath = doc.getString("storagePath").orEmpty(),
            storageSynced = doc.getBoolean("storageSynced") ?: false,
            mediaType = doc.getString("mediaType").orEmpty().ifBlank { "video" },
            musicId = doc.getString("musicId").orEmpty(),
            songTitle = doc.getString("songTitle").orEmpty(),
            singerName = doc.getString("singerName").orEmpty(),
            musicPreviewUrl = doc.getString("musicPreviewUrl").orEmpty(),
            musicClipStartSec = readLong("musicClipStartSec").coerceIn(0L, 600L),
            musicClipDurationSec = readLong("musicClipDurationSec").coerceIn(0L, 600L),
            musicVolumePct = if (doc.contains("musicVolumePct")) readLong("musicVolumePct").toInt().coerceIn(0, 100) else 100,
            originalAudioVolumePct = if (doc.contains("originalAudioVolumePct")) readLong("originalAudioVolumePct").toInt().coerceIn(0, 100) else 100,
            posterKey = doc.getString("posterKey").orEmpty(),
            languageCode = doc.getString("languageCode").orEmpty().ifBlank { "en-IN" },
            category = doc.getString("category").orEmpty().ifBlank { "Entertainment" },
            hashtags = hashtags,
            status = status.lowercase(),
            downloadAllowed = doc.getBoolean("downloadAllowed") ?: true,
            durationSec = readLong("durationSec").coerceAtLeast(0L),
            viewsCount = readLong("viewsCount").coerceAtLeast(0L),
            likesCount = readLong("likesCount").coerceAtLeast(0L),
            commentsCount = readLong("commentsCount").coerceAtLeast(0L),
            savesCount = readLong("savesCount").coerceAtLeast(0L),
            sharesCount = readLong("sharesCount").coerceAtLeast(0L),
            rejectionReason = doc.getString("rejectionReason").orEmpty(),
            copyrightStatus = doc.getString("copyrightStatus").orEmpty().ifBlank { "clear" },
            createdAt = runCatching { doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }.getOrNull(),
            updatedAt = runCatching { doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }.getOrNull(),
        )
    }.onFailure { err ->
        Log.w("KabrazoFeed", "Fallback VideoRecord parse failed for ${doc.id}: ${err.message}")
    }.getOrNull()

    private fun parseFeedSnapshot(snap: QuerySnapshot, queryLabel: String): List<VideoRecord> {
        val parsed = ArrayList<VideoRecord>(snap.documents.size)
        var fallbackCount = 0
        var skippedCount = 0
        snap.documents.forEach { doc ->
            val primary = runCatching {
                doc.toObject(VideoRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.onFailure { err ->
                Log.w("KabrazoFeed", "Primary parse failed for ${doc.id}: ${err.message}")
            }.getOrNull()
            if (primary != null) {
                parsed.add(normalizeVideoCounts(primary, doc))
            } else {
                val fallback = parseVideoFallback(doc, allowNonApproved = true)
                if (fallback != null) {
                    fallbackCount++
                    parsed.add(fallback)
                } else {
                    skippedCount++
                    Log.w("KabrazoFeed", "Skipped $queryLabel Video doc ${doc.id} (status=${doc.get("status")})")
                }
            }
        }
        Log.d(
            "KabrazoFeed",
            "Firestore $queryLabel query: raw=${snap.documents.size}, parsed=${parsed.size}, fallback=$fallbackCount, skipped=$skippedCount",
        )
        return parsed
    }

    fun observeApprovedVideos(): Flow<List<VideoRecord>> = callbackFlow {
        var fallbackReg: ListenerRegistration? = null
        val primaryReg = db.collection("Videos")
            .whereIn("status", listOf("approved", "pending"))
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    if (isPermissionDeniedError(err) && fallbackReg == null) {
                        Log.w(
                            "KabrazoFeed",
                            "Home query (approved+pending) denied by deployed rules; falling back to approved-only until rules are published.",
                        )
                        fallbackReg = db.collection("Videos")
                            .whereEqualTo("status", "approved")
                            .addSnapshotListener { fbSnap, fbErr ->
                                if (fbErr != null) {
                                    close(fbErr)
                                } else if (fbSnap != null) {
                                    trySend(parseFeedSnapshot(fbSnap, "approved_fallback"))
                                }
                            }
                    } else {
                        close(err)
                    }
                    return@addSnapshotListener
                }
                if (snap != null) {
                    trySend(parseFeedSnapshot(snap, "home_live"))
                }
            }
        awaitClose {
            primaryReg.remove()
            fallbackReg?.remove()
        }
    }

    fun observeMyVideos(uid: String): Flow<List<VideoRecord>> =
        db.collection("Videos")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                val parsed = ArrayList<VideoRecord>(snap.documents.size)
                snap.documents.forEach { doc ->
                    val primary = runCatching {
                        doc.toObject(VideoRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.getOrNull()
                    if (primary != null) {
                        parsed.add(normalizeVideoCounts(primary, doc))
                    } else {
                        parseVideoFallback(doc, allowNonApproved = true)?.let(parsed::add)
                    }
                }
                parsed
            }

    fun observeAllVideosForModeration(): Flow<List<VideoRecord>> =
        db.collection("Videos")
            .whereIn("status", listOf("pending", "approved", "rejected", "removed", "hidden", "draft"))
            .snapshots()
            .map { snap ->
                val parsed = ArrayList<VideoRecord>(snap.documents.size)
                snap.documents.forEach { doc ->
                    val primary = runCatching {
                        doc.toObject(VideoRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.getOrNull()
                    if (primary != null) {
                        parsed.add(normalizeVideoCounts(primary, doc))
                    } else {
                        parseVideoFallback(doc, allowNonApproved = true)?.let(parsed::add)
                    }
                }
                FeedAndSocialHelpers.sortModerationVideosPendingFirst(parsed)
            }

    suspend fun fetchVideoById(videoId: String): Result<VideoRecord?> {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return Result.success(null)
        return runCatching {
            val snap = db.collection("Videos").document(cleanId).get(Source.SERVER).await()
            if (!snap.exists()) null
            else {
                val primary = snap.toObject(VideoRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (primary != null) normalizeVideoCounts(primary, snap)
                else parseVideoFallback(snap, allowNonApproved = true)
            }
        }
    }

    suspend fun fetchMyLikesFromServer(uid: String): Result<Set<String>> {
        val cleanUid = uid.trim()
        if (cleanUid.isEmpty()) return Result.success(emptySet())
        return runCatching {
            val snap = try {
                db.collection("Likes").whereEqualTo("userId", cleanUid).get(Source.SERVER).await()
            } catch (_: Throwable) {
                db.collection("Likes").whereEqualTo("userId", cleanUid).get().await()
            }
            snap.documents.mapNotNull { it.getString("videoId")?.trim()?.takeIf(String::isNotEmpty) }.toSet()
        }
    }

    suspend fun fetchVideoEngagementFromServer(videoIds: List<String>): Result<Map<String, VideoEngagementSnapshot>> =
        withContext(Dispatchers.IO) {
            val ids = videoIds.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("preview_") }.distinct()
            if (ids.isEmpty()) return@withContext Result.success(emptyMap())
            runCatching {
                val results = LinkedHashMap<String, VideoEngagementSnapshot>(ids.size)
                ids.forEach { videoId ->
                    val videoDoc = runCatching {
                        try {
                            db.collection("Videos").document(videoId).get(Source.SERVER).await()
                        } catch (_: Throwable) {
                            db.collection("Videos").document(videoId).get().await()
                        }
                    }.getOrNull()
                    val actualCommentCount = runCatching {
                        try {
                            db.collection("Comments")
                                .whereEqualTo("videoId", videoId)
                                .count()
                                .get(AggregateSource.SERVER)
                                .await()
                                .count
                        } catch (_: Throwable) {
                            db.collection("Comments")
                                .whereEqualTo("videoId", videoId)
                                .get()
                                .await()
                                .size()
                                .toLong()
                        }
                    }.getOrNull()
                    if (videoDoc != null && videoDoc.exists()) {
                        results[videoId] = VideoEngagementSnapshot(
                            likesCount = readLongField(videoDoc, "likesCount"),
                            commentsCount = readLongField(videoDoc, "commentsCount"),
                            savesCount = readLongField(videoDoc, "savesCount"),
                            sharesCount = readLongField(videoDoc, "sharesCount"),
                            viewsCount = readLongField(videoDoc, "viewsCount"),
                            actualCommentsCount = actualCommentCount,
                        )
                    } else if (actualCommentCount != null) {
                        results[videoId] = VideoEngagementSnapshot(actualCommentsCount = actualCommentCount)
                    }
                }
                results.toMap()
            }
        }

    fun observeProfiles(): Flow<List<ProfileRecord>> =
        db.collection("Profiles").snapshots()
            .map { snap -> snap.toObjectsSafe<ProfileRecord>() }

    suspend fun fetchProfiles(): Result<List<ProfileRecord>> = runCatching {
        val snap = db.collection("Profiles").get().await()
        snap.toObjectsSafe<ProfileRecord>()
    }

    fun observeHashtags(): Flow<List<HashtagRecord>> =
        db.collection("Hashtags").snapshots()
            .map { snap -> snap.toObjectsSafe<HashtagRecord>() }

    fun observeMyLikes(uid: String): Flow<Set<String>> =
        db.collection("Likes").whereEqualTo("userId", uid).snapshots()
            .map { snap -> snap.documents.mapNotNull { it.getString("videoId") }.toSet() }

    fun observeMySaves(uid: String): Flow<Set<String>> =
        db.collection("Saves").whereEqualTo("userId", uid).snapshots()
            .map { snap -> snap.documents.mapNotNull { it.getString("videoId") }.toSet() }

    fun observeMyFollows(uid: String): Flow<Set<String>> =
        db.collection("Follows").whereEqualTo("followerId", uid).snapshots()
            .map { snap -> snap.documents.mapNotNull { it.getString("followingId") }.toSet() }

    fun observeFollowersOf(targetUserId: String): Flow<List<FollowRecord>> =
        db.collection("Follows").whereEqualTo("followingId", targetUserId).snapshots()
            .map { snap -> snap.toObjectsSafe<FollowRecord>() }

    fun observeFollowingOf(userId: String): Flow<List<FollowRecord>> =
        db.collection("Follows").whereEqualTo("followerId", userId).snapshots()
            .map { snap -> snap.toObjectsSafe<FollowRecord>() }

    fun observeMyCommentLikes(uid: String): Flow<Set<String>> =
        db.collection("CommentLikes").whereEqualTo("userId", uid).snapshots()
            .map { snap -> snap.documents.mapNotNull { it.getString("commentId") }.toSet() }

    fun observeMyBlocks(uid: String): Flow<Set<String>> =
        db.collection("Blocks").whereEqualTo("userId", uid).snapshots()
            .map { snap -> snap.documents.mapNotNull { it.getString("blockedUserId") }.toSet() }

    fun observeComments(videoId: String): Flow<List<CommentRecord>> =
        db.collection("Comments").whereEqualTo("videoId", videoId).snapshots()
            .map { snap -> snap.toObjectsSafe<CommentRecord>() }

    fun observeMyNotifications(uid: String): Flow<List<NotificationRecord>> =
        db.collection("Notifications").whereEqualTo("userId", uid).snapshots()
            .map { snap -> snap.toObjectsSafe<NotificationRecord>() }

    fun observeMySearchHistory(uid: String): Flow<List<SearchHistoryRecord>> =
        db.collection("SearchHistory").whereEqualTo("userId", uid).snapshots()
            .map { snap -> snap.toObjectsSafe<SearchHistoryRecord>() }

    fun observeFeatureFlags(): Flow<List<FeatureFlagRecord>> =
        db.collection("FeatureFlags").snapshots()
            .map { snap -> snap.toObjectsSafe<FeatureFlagRecord>() }

    fun observeLanguages(): Flow<List<LanguageRecord>> =
        db.collection("Languages").snapshots()
            .map { snap -> snap.toObjects(LanguageRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeApprovedAds(): Flow<List<AdRecord>> =
        db.collection("Ads").whereEqualTo("status", "approved").snapshots()
            .map { snap -> snap.toObjects(AdRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeMyAds(uid: String): Flow<List<AdRecord>> =
        db.collection("Ads").whereEqualTo("advertiserId", uid).snapshots()
            .map { snap -> snap.toObjects(AdRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeAllAdsForOwner(): Flow<List<AdRecord>> =
        db.collection("Ads").whereIn("status", listOf("pending", "approved", "rejected")).snapshots()
            .map { snap -> snap.toObjects(AdRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeAuditLogs(): Flow<List<ControlAuditLogRecord>> =
        db.collection("ControlAuditLog").snapshots()
            .map { snap -> snap.toObjects(ControlAuditLogRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeReleases(): Flow<List<AppReleaseRecord>> =
        db.collection("AppReleases").snapshots()
            .map { snap -> snap.toObjects(AppReleaseRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeMyMonetizationApps(uid: String, isOwner: Boolean): Flow<List<MonetizationApplicationRecord>> {
        val query = if (isOwner) db.collection("MonetizationApplications")
        else db.collection("MonetizationApplications").whereEqualTo("userId", uid)
        return query.snapshots().map {
            it.toObjects(MonetizationApplicationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
    }

    fun observeMyWithdrawals(uid: String, isOwner: Boolean): Flow<List<WithdrawalRecord>> {
        val query = if (isOwner) db.collection("Withdrawals")
        else db.collection("Withdrawals").whereEqualTo("userId", uid)
        return query.snapshots().map {
            it.toObjects(WithdrawalRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
    }

    fun observeFraudFlags(): Flow<List<FraudFlagRecord>> =
        db.collection("FraudFlags").snapshots()
            .map { it.toObjects(FraudFlagRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeProblemReports(uid: String, isOwner: Boolean): Flow<List<ProblemReportRecord>> {
        val query = if (isOwner) db.collection("ProblemReports")
        else db.collection("ProblemReports").whereEqualTo("userId", uid)
        return query.snapshots().map {
            it.toObjects(ProblemReportRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
    }

    fun observeMilestones(): Flow<List<MonetizationMilestoneRecord>> =
        db.collection("MonetizationMilestones").snapshots()
            .map { it.toObjects(MonetizationMilestoneRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeMusicTracks(activeOnly: Boolean): Flow<List<MusicTrackRecord>> {
        val query = if (activeOnly) {
            db.collection("MusicTracks").whereEqualTo("active", true)
        } else {
            db.collection("MusicTracks")
        }
        return query.snapshots().map { snap ->
            snap.toObjects(MusicTrackRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { !activeOnly || it.active }
                .sortedWith(compareByDescending<MusicTrackRecord> { it.createdAt?.seconds ?: 0L }.thenBy { it.title.lowercase() })
        }
    }

    // --- Bootstrapping User & Profile ---

    suspend fun ensureUserAndProfile(
        email: String,
        displayName: String,
        preferredUsername: String? = null,
    ): Result<Unit> = runSafe(OperationType.WRITE, "Users") {
        val uid = requireUid()
        val userRef = db.collection("Users").document(uid)
        val userSnap = userRef.get().await()
        val ownerMatch = isCurrentUserOwner()
        val resolvedUsername = (preferredUsername ?: if (ownerMatch) SeedCatalog.OWNER_USERNAME else email.substringBefore("@"))
            .lowercase()
            .replace(Regex("[^a-z0-9_]"), "_")
            .take(32)
            .let { if (it.length < 3) "${it}_user" else it }
        val resolvedDisplay = if (ownerMatch) SeedCatalog.OWNER_DISPLAY_NAME
        else displayName.ifBlank { resolvedUsername }.take(60)

        if (!userSnap.exists()) {
            val userPayload = mapOf(
                "userId" to uid,
                "email" to email.ifBlank { "user@indiatiktok.local" }.take(160),
                "username" to resolvedUsername,
                "displayName" to resolvedDisplay,
                "role" to if (ownerMatch) "owner" else "user",
                "accountStatus" to "active",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            userRef.set(userPayload).await()
        }

        val profileRef = db.collection("Profiles").document(uid)
        if (!profileRef.get().await().exists()) {
            val profilePayload = mapOf(
                "userId" to uid,
                "username" to resolvedUsername,
                "displayName" to resolvedDisplay,
                "bio" to if (ownerMatch) "Founder & Owner of KABRAZO" else "Creating short videos on KABRAZO",
                "languageCode" to SeedCatalog.DEFAULT_LOCALE,
                "verified" to ownerMatch,
                "followersCount" to 0L,
                "followingCount" to 0L,
                "likesCount" to 0L,
                "videosCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            profileRef.set(profilePayload).await()
        }
    }

    suspend fun updateProfileSetup(
        username: String,
        displayName: String,
        bio: String,
        languageCode: String,
    ): Result<Unit> = runSafe(OperationType.UPDATE, "Profiles") {
        val uid = requireUid()
        val cleanUser = username.trim().lowercase().replace(Regex("[^a-z0-9_]"), "_").take(40)
        require(cleanUser.length >= 3) { "Username must be at least 3 characters." }
        val cleanDisplay = displayName.trim().take(60)
        require(cleanDisplay.isNotEmpty()) { "Display name is required." }

        db.collection("Users").document(uid).update(
            mapOf(
                "username" to cleanUser,
                "displayName" to cleanDisplay,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()

        db.collection("Profiles").document(uid).update(
            mapOf(
                "username" to cleanUser,
                "displayName" to cleanDisplay,
                "bio" to bio.trim().take(300),
                "languageCode" to languageCode.take(16),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    // --- Video Upload (ALWAYS pending) & Moderation ---

    suspend fun submitPendingVideo(
        creatorUsername: String,
        creatorDisplayName: String,
        caption: String,
        languageCode: String,
        category: String,
        hashtagsInput: String,
        posterKey: String,
        downloadAllowed: Boolean,
        videoUriHint: String,
        mediaType: String = "video",
        mimeType: String = "",
        sizeBytes: Long = 0L,
        durationSec: Long = 0L,
        musicId: String = "",
        songTitle: String = "",
        singerName: String = "",
        musicPreviewUrl: String = "",
        musicClipStartSec: Long = 0L,
        musicClipDurationSec: Long = 0L,
        musicVolumePct: Int = 100,
        originalAudioVolumePct: Int = 100,
        onProgress: (Float?, String) -> Unit = { _, _ -> },
        fileName: String = "",
        appContext: Context? = null,
        copyrightCheckEnabled: Boolean = true,
        onTransferProgress: ((Float?, String, Long, Long) -> Unit)? = null,
        onStepLogUpdate: ((stepNumber: Int, status: UploadStepStatus, detail: String, errorCode: String, errorMessage: String) -> Unit)? = null,
    ): Result<VideoUploadOutcome> {
        fun emitStep(
            step: Int,
            status: UploadStepStatus,
            detail: String,
            errorCode: String = "",
            errorMessage: String = "",
        ) {
            runCatching { onStepLogUpdate?.invoke(step, status, detail, errorCode, errorMessage) }
        }
        var currentStepNumber = 1
        var currentStage = "Step 1 (Authentication)"
        val uid = try {
            auth.currentUser?.uid?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("NOT LOGGED IN — Login first")
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            val code = extractUploadErrorCode(e)
            val msg = "Login first"
            emitStep(1, UploadStepStatus.FAIL, "NOT LOGGED IN", code, msg)
            return Result.failure(IllegalStateException("Step 1 [$code]: $msg", e))
        }
        emitStep(1, UploadStepStatus.PASS, "UID: $uid", "", "")

        var docIdForError = ""
        return try {
            currentStepNumber = 2
            currentStage = "Step 2 (Video file read)"
            emitStep(2, UploadStepStatus.RUNNING, "Checking selected file…", "", "")
            val docRef = db.collection("Videos").document()
            docIdForError = docRef.id
            val isPhotoRequest = mediaType.equals("photo", ignoreCase = true) ||
                MediaPickerHelper.isSupportedPhoto(mimeType, fileName)
            if (isPhotoRequest) {
                val msg = FirebaseStorageHelper.VIDEO_ONLY_MESSAGE
                emitStep(2, UploadStepStatus.FAIL, msg, "VIDEO_ONLY", msg)
                return Result.failure(IllegalArgumentException(msg))
            }
            val cleanMediaType = "video"
            val fallbackMime = "video/mp4"
            val resolvedMime = MediaPickerHelper.resolveEffectiveMime(mimeType, fileName, fallbackMime)
                .ifBlank { fallbackMime }
            if (resolvedMime.lowercase().startsWith("image/")) {
                val msg = FirebaseStorageHelper.VIDEO_ONLY_MESSAGE
                emitStep(2, UploadStepStatus.FAIL, msg, "VIDEO_ONLY", msg)
                return Result.failure(IllegalArgumentException(msg))
            }
            val isPhoto = false
            val reportProgress: (Float?, String, Long, Long) -> Unit = { pct, stage, sent, total ->
                if (onTransferProgress != null) {
                    onTransferProgress(pct, stage, sent, total)
                } else {
                    onProgress(pct, stage)
                }
            }
            val cleanCaption = caption.trim().take(500)
            require(cleanCaption.isNotEmpty()) { "Caption is required." }
            // v17 bare-minimum upload: do NOT read or validate native video duration/metadata.
            val tags = hashtagsInput.split(Regex("[\\s,#]+"))
                .map { it.trim().lowercase().take(32) }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(10)

            val trimmedUriHint = videoUriHint.trim()
            var finalVideoUrl = trimmedUriHint
            var finalSecureUrl = if (FirebaseStorageHelper.isRemoteHttpsUrl(trimmedUriHint)) trimmedUriHint else ""
            var finalPublicId = ""
            var finalThumbnailUrl = ""
            var storagePath = ""
            var storageSynced = FirebaseStorageHelper.isRemoteHttpsUrl(trimmedUriHint)
            var storageNote = when {
                storageSynced -> "Remote HTTPS video URL linked."
                trimmedUriHint.isBlank() -> "No file selected; saved metadata only (NOT uploaded to cloud)."
                else -> "Local file NOT synced to cloud yet."
            }

            var tempCompressedFile: File? = null
            if (FirebaseStorageHelper.isLocalUploadableUri(trimmedUriHint)) {
                try {
                    // Pre-check size & MIME locally before sending bytes
                    val parsedSourceUri = Uri.parse(trimmedUriHint)
                    val resolvedSourceBytes = CloudinaryVideoUploader.resolveUriSizeBytes(
                        context = appContext,
                        uri = parsedSourceUri,
                        sizeHint = sizeBytes,
                    )
                    FirebaseStorageHelper.validateUploadSizeAndMime(
                        mimeType = resolvedMime,
                        sizeBytes = resolvedSourceBytes,
                        isAvatar = false,
                        fileName = fileName,
                    ).getOrThrow()

                    val label = "video"
                    var uploadUriString = trimmedUriHint
                    var uploadMimeType = resolvedMime
                    var uploadFileName = fileName
                    var effectiveSizeBytes = resolvedSourceBytes.coerceAtLeast(0L)

                    if (VideoCompressor.needsCompression(effectiveSizeBytes)) {
                        val origLabel = MediaPickerHelper.formatFileSizeLabel(effectiveSizeBytes)
                        if (appContext == null) {
                            val msg = VideoCompressor.VIDEO_TOO_BIG_MESSAGE
                            emitStep(2, UploadStepStatus.FAIL, msg, VideoCompressor.VIDEO_TOO_BIG_ERROR_CODE, msg)
                            return Result.failure(VideoTooBigException(msg))
                        }
                        emitStep(2, UploadStepStatus.RUNNING, "Compressing video… 0% ($origLabel → 720p H.264)", "", "")
                        reportProgress(0f, "Compressing video… 0%", 0L, effectiveSizeBytes)
                        val compressRes = VideoCompressor.compressTo720pH264(
                            context = appContext,
                            inputUri = parsedSourceUri,
                            originalSizeBytes = effectiveSizeBytes,
                            onProgress = { fraction, pct ->
                                val stageText = "Compressing video… $pct%"
                                emitStep(2, UploadStepStatus.RUNNING, "$stageText ($origLabel → 720p H.264)", "", "")
                                reportProgress(fraction, stageText, 0L, effectiveSizeBytes)
                            },
                        )
                        val compressed = compressRes.getOrElse {
                            val msg = VideoCompressor.VIDEO_TOO_BIG_MESSAGE
                            emitStep(2, UploadStepStatus.FAIL, msg, VideoCompressor.VIDEO_TOO_BIG_ERROR_CODE, msg)
                            return Result.failure(VideoTooBigException(msg, it))
                        }
                        if (VideoCompressor.exceedsCloudinaryLimit(compressed.compressedBytes)) {
                            runCatching { compressed.outputFile.delete() }
                            val msg = VideoCompressor.VIDEO_TOO_BIG_MESSAGE
                            emitStep(2, UploadStepStatus.FAIL, msg, VideoCompressor.VIDEO_TOO_BIG_ERROR_CODE, msg)
                            return Result.failure(VideoTooBigException(msg))
                        }
                        tempCompressedFile = compressed.outputFile
                        uploadUriString = Uri.fromFile(compressed.outputFile).toString()
                        uploadMimeType = "video/mp4"
                        uploadFileName = VideoCompressor.buildCompressedFileName(fileName)
                        effectiveSizeBytes = compressed.compressedBytes
                        emitStep(
                            2,
                            UploadStepStatus.PASS,
                            "$origLabel → ${MediaPickerHelper.formatFileSizeLabel(effectiveSizeBytes)} (720p H.264)",
                            "",
                            "",
                        )
                    } else if (VideoCompressor.exceedsCloudinaryLimit(effectiveSizeBytes)) {
                        val msg = VideoCompressor.VIDEO_TOO_BIG_MESSAGE
                        emitStep(2, UploadStepStatus.FAIL, msg, VideoCompressor.VIDEO_TOO_BIG_ERROR_CODE, msg)
                        return Result.failure(VideoTooBigException(msg))
                    } else {
                        emitStep(
                            2,
                            UploadStepStatus.PASS,
                            "${MediaPickerHelper.formatFileSizeLabel(effectiveSizeBytes)} · $resolvedMime (direct URI)",
                            "",
                            "",
                        )
                    }

                    // Step 3: Cloudinary unsigned chunked multipart upload — NO API secret in app.
                    currentStepNumber = 3
                    currentStage = "Step 3 (Cloudinary upload start)"
                    val cloudinaryDesc = "POST ${CloudinaryVideoUploader.UPLOAD_ENDPOINT} (preset: ${CloudinaryVideoUploader.UPLOAD_PRESET})"
                    emitStep(3, UploadStepStatus.RUNNING, cloudinaryDesc, "", "")
                    emitStep(4, UploadStepStatus.RUNNING, "0%", "", "")
                    reportProgress(0f, "Step 3: Starting Cloudinary video upload…", 0L, effectiveSizeBytes)
                    var receivedTransferBytes = false
                    val uploadRes = CloudinaryVideoUploader.uploadVideoUri(
                        context = appContext,
                        localUriString = uploadUriString,
                        mimeType = uploadMimeType,
                        fileName = uploadFileName,
                        sizeBytes = effectiveSizeBytes,
                        onBeforeCall = { detail ->
                            emitStep(3, UploadStepStatus.RUNNING, detail, "", "")
                        },
                        onProgress = { fraction, sent, total ->
                            if (sent > 0L) {
                                if (!receivedTransferBytes) {
                                    receivedTransferBytes = true
                                    emitStep(3, UploadStepStatus.PASS, "Cloudinary: ${CloudinaryVideoUploader.CLOUD_NAME} (${CloudinaryVideoUploader.UPLOAD_PRESET})", "", "")
                                }
                                currentStepNumber = 4
                                currentStage = "Step 4 (Upload progress)"
                            }
                            val realFraction = fraction.coerceIn(0f, 1f)
                            val realPct = if (total > 0L) {
                                ((sent.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
                            } else {
                                (realFraction * 100f).toInt().coerceIn(0, 100)
                            }
                            val bytesLabel = MediaPickerHelper.formatBytesProgress(sent, total)
                            val step4Text = if (total > 0L) "$realPct% ($bytesLabel)" else "$realPct%"
                            emitStep(4, UploadStepStatus.RUNNING, step4Text, "", "")
                            val stage = if (total > 0L) {
                                "Step 4: Uploading $label to Cloudinary… $realPct% ($bytesLabel)"
                            } else {
                                "Step 4: Uploading $label to Cloudinary… $realPct%"
                            }
                            reportProgress(realFraction, stage, sent, total)
                        },
                    )
                    if (uploadRes.isSuccess) {
                        val uploaded = uploadRes.getOrThrow()
                        if (uploaded.secureUrl.isBlank() || uploaded.publicId.isBlank()) {
                            val msg = "Cloudinary returned an empty secure_url or public_id."
                            emitStep(4, UploadStepStatus.FAIL, msg, "EMPTY_CLOUDINARY_URL", msg)
                            return Result.failure(IllegalStateException("Step 4 [EMPTY_CLOUDINARY_URL]: $msg"))
                        }
                        finalVideoUrl = uploaded.secureUrl
                        finalSecureUrl = uploaded.secureUrl
                        finalPublicId = uploaded.publicId
                        storagePath = uploaded.publicId
                        storageSynced = true
                        storageNote = "Uploaded to Cloudinary (public_id: ${uploaded.publicId})."
                        emitStep(3, UploadStepStatus.PASS, "Cloudinary public_id: ${uploaded.publicId}", "", "")
                        emitStep(
                            4,
                            UploadStepStatus.PASS,
                            "100% (${MediaPickerHelper.formatFileSizeLabel(uploaded.bytes)})",
                            "",
                            "",
                        )
                    } else {
                        val uploadErr = uploadRes.exceptionOrNull()
                            ?: IllegalStateException("Cloudinary video upload failed. Tap Retry to try again.")
                        if (VideoCompressor.isCloudinarySizeLimitError(uploadErr)) {
                            val msg = VideoCompressor.VIDEO_TOO_BIG_MESSAGE
                            emitStep(2, UploadStepStatus.FAIL, msg, VideoCompressor.VIDEO_TOO_BIG_ERROR_CODE, msg)
                            return Result.failure(VideoTooBigException(msg, uploadErr))
                        }
                        val code = extractUploadErrorCode(uploadErr)
                        val uploadDetail = MediaPickerHelper.formatUploadThrowable(uploadErr, "Cloudinary video upload failed.")
                        val failStep = if (receivedTransferBytes) 4 else 3
                        emitStep(failStep, UploadStepStatus.FAIL, uploadDetail, code, uploadDetail)
                        return Result.failure(IllegalStateException("Step $failStep [$code]: $uploadDetail", uploadErr))
                    }
                } finally {
                    runCatching { tempCompressedFile?.delete() }
                }
            } else if (trimmedUriHint.isBlank()) {
                val msg = "No video file selected. Choose a video from Gallery, Files, or Camera before submitting."
                emitStep(2, UploadStepStatus.FAIL, "No file selected", "NO_FILE_SELECTED", msg)
                return Result.failure(IllegalStateException("Step 2 [NO_FILE_SELECTED]: $msg"))
            } else {
                // Remote HTTPS link provided directly
                emitStep(2, UploadStepStatus.PASS, "Remote URL · $resolvedMime", "", "")
                emitStep(3, UploadStepStatus.PASS, "Remote HTTPS URL linked", "", "")
                emitStep(4, UploadStepStatus.PASS, "100% (remote)", "", "")
            }

            // Save a real frame thumbnail for uploaded videos via Cloudinary's instant frame URL
            // (so_0/...jpg). Non-Cloudinary videos fall back to on-demand MediaMetadataRetriever extraction.
            val copyrightClaimId = ""
            val copyrightStatus = "clear"
            val copyrightOriginalVideoId = ""
            val copyrightOriginalUserId = ""
            val copyrightMessage = ""
            if (!isPhoto && finalThumbnailUrl.isBlank()) {
                finalThumbnailUrl = VideoThumbnailHelper.deriveCloudinaryThumbnailUrl(
                    finalSecureUrl.ifBlank { finalVideoUrl }
                )
            }

            currentStepNumber = 5
            currentStage = "Step 5 (Firestore document save)"
            emitStep(5, UploadStepStatus.RUNNING, "Creating Videos/${docRef.id}…", "", "")
            reportProgress(1f, "Step 5: Saving video details to Cloud Firestore…", 0L, 0L)
            val effectiveDuration = durationSec.coerceIn(0L, FirebaseStorageHelper.MAX_VIDEO_DURATION_SEC)
            val cleanPreviewUrl = musicPreviewUrl.trim().take(1000)
            val initialStatus = if (copyrightStatus != "under_review") "approved" else "pending"
            val basePayload = mapOf(
                "userId" to uid,
                "creatorUsername" to creatorUsername.ifBlank { "creator" }.take(40),
                "creatorDisplayName" to creatorDisplayName.ifBlank { creatorUsername }.take(60),
                "caption" to cleanCaption,
                "videoUrl" to finalVideoUrl.take(1000).ifBlank { null },
                "secure_url" to finalSecureUrl.take(1000).ifBlank { null },
                "public_id" to finalPublicId.take(500).ifBlank { null },
                "thumbnailUrl" to finalThumbnailUrl.take(1000).ifBlank { null },
                "storagePath" to storagePath.take(500),
                "storageSynced" to storageSynced,
                "mediaType" to cleanMediaType,
                "musicId" to musicId.trim().take(128).ifBlank { null },
                "songTitle" to sanitizeVideoSongTitle(songTitle),
                "singerName" to sanitizeVideoSingerName(singerName),
                "musicPreviewUrl" to cleanPreviewUrl.ifBlank { null },
                "posterKey" to posterKey.take(64),
                "languageCode" to languageCode.take(16),
                "category" to category.take(40),
                "hashtags" to tags,
                "status" to initialStatus, // All creator and Owner uploads are auto-approved immediately
                "downloadAllowed" to downloadAllowed,
                "durationSec" to effectiveDuration,
                "viewsCount" to 0L,
                "likesCount" to 0L,
                "commentsCount" to 0L,
                "savesCount" to 0L,
                "sharesCount" to 0L,
                "licenseVerified" to true,
                "frameHashes" to emptyList<String>(),
                "audioHash" to "",
                "copyrightStatus" to copyrightStatus,
                "copyrightClaimId" to copyrightClaimId.take(128),
                "copyrightOriginalVideoId" to copyrightOriginalVideoId.take(128),
                "copyrightOriginalUserId" to copyrightOriginalUserId.take(128),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null } as Map<String, Any>

            val fullPayload = basePayload + mapOf(
                "musicClipStartSec" to musicClipStartSec.coerceIn(0L, 600L),
                "musicClipDurationSec" to musicClipDurationSec.coerceIn(0L, 600L),
                "musicVolumePct" to musicVolumePct.coerceIn(0, 100),
                "originalAudioVolumePct" to originalAudioVolumePct.coerceIn(0, 100),
            )

            var savedStatus = initialStatus
            val savedWithClipFields = try {
                writeVideoWithClipFallback(
                    fullPayload = fullPayload,
                    basePayload = basePayload,
                    writePayload = { data -> docRef.set(data).await() },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                // Backward compatibility: if older deployed firestore.rules still require status == 'pending'
                // on create for non-owners, save as pending so the upload is never lost.
                if (initialStatus == "approved" && !isCurrentUserOwner() && isPermissionDeniedError(t)) {
                    savedStatus = "pending"
                    writeVideoWithClipFallback(
                        fullPayload = fullPayload + ("status" to "pending"),
                        basePayload = basePayload + ("status" to "pending"),
                        writePayload = { data -> docRef.set(data).await() },
                    )
                } else {
                    throw t
                }
            }
            val statusLabel = if (savedStatus == "approved") "AUTO-APPROVED (LIVE)" else "pending"
            val stepDetail = if (savedWithClipFields) {
                "Document ID: ${docRef.id} · $statusLabel"
            } else {
                "Document ID: ${docRef.id} · $statusLabel (saved without clip fields — update firestore.rules to store clip timing)"
            }
            emitStep(5, UploadStepStatus.PASS, stepDetail, "", "")
            reportProgress(1f, "Upload complete · Document ID: ${docRef.id}", 0L, 0L)

            // Secondary hashtag index writes are fail-open so a tag hiccup never masks a created pending video.
            tags.forEach { tag ->
                try {
                    val tagId = safeId(tag)
                    val linkId = safeId("${docRef.id}_$tagId")
                    db.collection("VideoHashtags").document(linkId).set(
                        mapOf(
                            "videoId" to docRef.id,
                            "tag" to tag,
                            "userId" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                    val tagRef = db.collection("Hashtags").document(tagId)
                    if (!tagRef.get().await().exists()) {
                        tagRef.set(
                            mapOf(
                                "tag" to tag,
                                "videosCount" to 1L,
                                "viewsCount" to 0L,
                                "createdAt" to FieldValue.serverTimestamp(),
                            )
                        ).await()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (tagErr: Throwable) {
                    android.util.Log.w("VideoUpload", "Secondary hashtag write skipped for #$tag: ${tagErr.message}")
                }
            }
            val nowTs = Timestamp.now()
            val createdVideo = VideoRecord(
                id = docRef.id,
                userId = uid,
                creatorUsername = creatorUsername.ifBlank { "creator" }.take(40),
                creatorDisplayName = creatorDisplayName.ifBlank { creatorUsername }.take(60),
                caption = cleanCaption,
                videoUrl = finalVideoUrl.take(1000),
                secure_url = finalSecureUrl.take(1000),
                public_id = finalPublicId.take(500),
                thumbnailUrl = finalThumbnailUrl.take(1000),
                storagePath = storagePath.take(500),
                storageSynced = storageSynced,
                mediaType = cleanMediaType,
                musicId = musicId.trim().take(128),
                songTitle = sanitizeVideoSongTitle(songTitle).orEmpty(),
                singerName = sanitizeVideoSingerName(singerName).orEmpty(),
                musicPreviewUrl = cleanPreviewUrl,
                musicClipStartSec = if (savedWithClipFields) musicClipStartSec.coerceIn(0L, 600L) else 0L,
                musicClipDurationSec = if (savedWithClipFields) musicClipDurationSec.coerceIn(0L, 600L) else 0L,
                musicVolumePct = if (savedWithClipFields) musicVolumePct.coerceIn(0, 100) else 100,
                originalAudioVolumePct = if (savedWithClipFields) originalAudioVolumePct.coerceIn(0, 100) else 100,
                posterKey = posterKey.take(64),
                languageCode = languageCode.take(16),
                category = category.take(40),
                hashtags = tags,
                status = savedStatus,
                downloadAllowed = downloadAllowed,
                durationSec = effectiveDuration,
                copyrightStatus = copyrightStatus,
                createdAt = nowTs,
                updatedAt = nowTs,
            )
            Result.success(
                VideoUploadOutcome(
                    videoId = docRef.id,
                    storageSynced = storageSynced,
                    storageNote = storageNote,
                    copyrightFlagged = copyrightStatus == "under_review",
                    copyrightMessage = copyrightMessage,
                    copyrightClaimId = copyrightClaimId,
                    status = savedStatus,
                    createdVideo = createdVideo,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            runCatching { handleFirestoreError(t, OperationType.CREATE, "Videos/${docIdForError.ifBlank { "new" }}") }
            val code = extractUploadErrorCode(t)
            val errDetail = MediaPickerHelper.formatUploadThrowable(t, "Upload failed.")
            emitStep(currentStepNumber, UploadStepStatus.FAIL, errDetail, code, errDetail)
            val taggedMsg = if (errDetail.startsWith("Step ")) errDetail else "Step $currentStepNumber [$code]: $errDetail"
            Result.failure(IllegalStateException(taggedMsg, t))
        }
    }

    suspend fun deleteMyUploadedMedia(video: VideoRecord): Result<Unit> =
        runSafe(OperationType.DELETE, "Videos/${video.id}") {
            val uid = requireUid()
            val canDelete = video.userId == uid || isCurrentUserOwner()
            check(canDelete) { "Permission denied: you can only delete your own uploaded files." }
            val isCloudinaryAsset = video.public_id.isNotBlank() ||
                video.secure_url.contains("res.cloudinary.com", ignoreCase = true) ||
                video.videoUrl.contains("res.cloudinary.com", ignoreCase = true)
            if (video.storagePath.isNotBlank() && !isCloudinaryAsset) {
                FirebaseStorageHelper.deleteObject(video.storagePath)
            }
            db.collection("Videos").document(video.id).delete().await()
        }

    // --- Owner-Managed Music Library (Authorized & Licensed Tracks Only) ---

    suspend fun addMusicTrack(
        title: String,
        singer: String,
        languageCode: String,
        languageName: String,
        category: String,
        durationSec: Long,
        audioUriOrUrl: String,
        audioMimeType: String,
        audioSizeBytes: Long,
        coverUriOrUrl: String,
        coverMimeType: String,
        coverSizeBytes: Long,
        licenseNote: String,
        copyrightConfirmed: Boolean,
        active: Boolean = true,
        onProgress: (Float?, String) -> Unit = { _, _ -> },
        appContext: Context? = null,
    ): Result<Pair<String, Boolean>> {
        val uid = try { requireUid() } catch (e: Throwable) {
            if (e is CancellationException) throw e
            return Result.failure(e)
        }
        val email = auth.currentUser?.email.orEmpty()
        if (!isCurrentUserOwner()) return Result.failure(SecurityException("Only the authorized Owner can add music tracks."))
        val (cleanTitle, cleanSinger, validDurationSec) = validateMusicTrackMetadata(
            title = title,
            singer = singer,
            durationSec = durationSec,
        ).getOrElse { return Result.failure(it) }
        if (!copyrightConfirmed) return Result.failure(IllegalArgumentException("Please confirm you own or have permission/license to use this song."))

        val docRef = db.collection("MusicTracks").document()
        return try {
            var finalAudioUrl = audioUriOrUrl.trim()
            var audioStoragePath = ""
            var storageSynced = FirebaseStorageHelper.isRemoteHttpsUrl(finalAudioUrl)

            if (FirebaseStorageHelper.isLocalUploadableUri(finalAudioUrl)) {
                val resolvedAudioMime = audioMimeType.ifBlank { "audio/mpeg" }
                FirebaseStorageHelper.validateMusicAudio(resolvedAudioMime, audioSizeBytes).getOrThrow()
                val ext = FirebaseStorageHelper.inferAudioExtension(resolvedAudioMime)
                val targetPath = FirebaseStorageHelper.buildMusicAudioPath(docRef.id, ext)
                onProgress(0.08f, "Uploading audio preview to Firebase Storage…")
                val uploadRes = FirebaseStorageHelper.uploadLocalUri(
                    localUriString = finalAudioUrl,
                    storagePath = targetPath,
                    contentType = resolvedAudioMime,
                    onProgress = { pct -> onProgress(pct * 0.75f, "Uploading audio… ${(pct * 100).toInt()}%") },
                    context = appContext,
                    sizeBytes = audioSizeBytes,
                )
                if (uploadRes.isSuccess) {
                    val uploaded = uploadRes.getOrThrow()
                    finalAudioUrl = uploaded.downloadUrl
                    audioStoragePath = uploaded.storagePath
                    storageSynced = true
                } else {
                    storageSynced = false
                    val errText = uploadRes.exceptionOrNull()?.message ?: "Firebase Storage bucket not enabled."
                    return Result.failure(IllegalStateException("Audio NOT uploaded to cloud: $errText"))
                }
            }

            var finalCoverUrl = coverUriOrUrl.trim()
            var coverStoragePath = ""
            if (FirebaseStorageHelper.isLocalUploadableUri(finalCoverUrl)) {
                val resolvedCoverMime = coverMimeType.ifBlank { "image/jpeg" }
                FirebaseStorageHelper.validateUploadSizeAndMime(resolvedCoverMime, coverSizeBytes).getOrThrow()
                val ext = FirebaseStorageHelper.inferExtensionFromMime(resolvedCoverMime, isVideo = false)
                val coverPath = FirebaseStorageHelper.buildMusicCoverPath(docRef.id, ext)
                onProgress(0.8f, "Uploading cover artwork…")
                val coverRes = FirebaseStorageHelper.uploadLocalUri(
                    localUriString = finalCoverUrl,
                    storagePath = coverPath,
                    contentType = resolvedCoverMime,
                    onProgress = { pct -> onProgress(0.8f + (pct * 0.15f), "Uploading cover… ${(pct * 100).toInt()}%") },
                    context = appContext,
                    sizeBytes = coverSizeBytes,
                )
                if (coverRes.isSuccess) {
                    val uploadedCover = coverRes.getOrThrow()
                    finalCoverUrl = uploadedCover.downloadUrl
                    coverStoragePath = uploadedCover.storagePath
                } else {
                    finalCoverUrl = ""
                }
            }

            onProgress(null, "Saving track to Cloud Firestore…")
            val payload = mapOf(
                "title" to cleanTitle,
                "singer" to cleanSinger,
                "languageCode" to languageCode.trim().ifBlank { "en-IN" }.take(16),
                "languageName" to languageName.trim().ifBlank { "English" }.take(40),
                "category" to category.trim().ifBlank { "General" }.take(40),
                "durationSec" to validDurationSec,
                "audioUrl" to finalAudioUrl.take(1000),
                "audioStoragePath" to audioStoragePath.take(500),
                "coverUrl" to finalCoverUrl.take(1000),
                "coverStoragePath" to coverStoragePath.take(500),
                "licenseNote" to licenseNote.trim().take(300),
                "copyrightConfirmed" to true,
                "storageSynced" to storageSynced,
                "active" to active,
                "usageCount" to 0L,
                "addedByUid" to uid,
                "addedByEmail" to email.ifBlank { SeedCatalog.OWNER_EMAIL }.take(160),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            writeAuditLog(uid, email, "add_music_track", docRef.id, "-", "$cleanTitle — $cleanSinger (${languageCode.take(8)})")
            onProgress(1f, "Done")
            Result.success(docRef.id to storageSynced)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            handleFirestoreError(t, OperationType.CREATE, docRef.path)
            Result.failure(
                IllegalStateException(
                    com.example.ui.util.MediaPickerHelper.formatUploadThrowable(t, "Failed to add song."),
                    t,
                )
            )
        }
    }

    suspend fun updateMusicTrack(
        track: MusicTrackRecord,
        title: String,
        singer: String,
        languageCode: String,
        languageName: String,
        category: String,
        durationSec: Long,
        audioUriOrUrl: String,
        audioMimeType: String,
        audioSizeBytes: Long,
        coverUriOrUrl: String,
        coverMimeType: String,
        coverSizeBytes: Long,
        licenseNote: String,
        copyrightConfirmed: Boolean,
        active: Boolean,
        onProgress: (Float?, String) -> Unit = { _, _ -> },
        appContext: Context? = null,
    ): Result<Unit> = runSafe(OperationType.UPDATE, "MusicTracks/${track.id}") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Only the authorized Owner can edit music tracks." }
        val (cleanTitle, cleanSinger, validDurationSec) = validateMusicTrackMetadata(
            title = title,
            singer = singer,
            durationSec = durationSec,
        ).getOrThrow()
        require(copyrightConfirmed) { "Copyright / license confirmation is required." }

        var finalAudioUrl = audioUriOrUrl.trim().ifBlank { track.audioUrl }
        var audioStoragePath = track.audioStoragePath
        var storageSynced = track.storageSynced || FirebaseStorageHelper.isRemoteHttpsUrl(finalAudioUrl)

        if (FirebaseStorageHelper.isLocalUploadableUri(audioUriOrUrl.trim())) {
            val resolvedAudioMime = audioMimeType.ifBlank { "audio/mpeg" }
            FirebaseStorageHelper.validateMusicAudio(resolvedAudioMime, audioSizeBytes).getOrThrow()
            val ext = FirebaseStorageHelper.inferAudioExtension(resolvedAudioMime)
            val targetPath = FirebaseStorageHelper.buildMusicAudioPath(track.id, ext)
            onProgress(0.1f, "Uploading updated audio…")
            val uploaded = FirebaseStorageHelper.uploadLocalUri(
                localUriString = audioUriOrUrl.trim(),
                storagePath = targetPath,
                contentType = resolvedAudioMime,
                onProgress = { pct -> onProgress(pct * 0.75f, "Uploading audio… ${(pct * 100).toInt()}%") },
                context = appContext,
                sizeBytes = audioSizeBytes,
            ).getOrThrow()
            finalAudioUrl = uploaded.downloadUrl
            audioStoragePath = uploaded.storagePath
            storageSynced = true
        }

        var finalCoverUrl = coverUriOrUrl.trim().ifBlank { track.coverUrl }
        var coverStoragePath = track.coverStoragePath
        if (FirebaseStorageHelper.isLocalUploadableUri(coverUriOrUrl.trim())) {
            val resolvedCoverMime = coverMimeType.ifBlank { "image/jpeg" }
            FirebaseStorageHelper.validateUploadSizeAndMime(resolvedCoverMime, coverSizeBytes).getOrThrow()
            val ext = FirebaseStorageHelper.inferExtensionFromMime(resolvedCoverMime, isVideo = false)
            val coverPath = FirebaseStorageHelper.buildMusicCoverPath(track.id, ext)
            onProgress(0.8f, "Uploading updated cover…")
            val coverRes = FirebaseStorageHelper.uploadLocalUri(
                localUriString = coverUriOrUrl.trim(),
                storagePath = coverPath,
                contentType = resolvedCoverMime,
                context = appContext,
                sizeBytes = coverSizeBytes,
            )
            if (coverRes.isSuccess) {
                val uploadedCover = coverRes.getOrThrow()
                finalCoverUrl = uploadedCover.downloadUrl
                coverStoragePath = uploadedCover.storagePath
            } else {
                finalCoverUrl = track.coverUrl
            }
        }

        onProgress(null, "Saving updates…")
        db.collection("MusicTracks").document(track.id).update(
            mapOf(
                "title" to cleanTitle,
                "singer" to cleanSinger,
                "languageCode" to languageCode.trim().ifBlank { "en-IN" }.take(16),
                "languageName" to languageName.trim().ifBlank { "English" }.take(40),
                "category" to category.trim().ifBlank { "General" }.take(40),
                "durationSec" to validDurationSec,
                "audioUrl" to finalAudioUrl.take(1000),
                "audioStoragePath" to audioStoragePath.take(500),
                "coverUrl" to finalCoverUrl.take(1000),
                "coverStoragePath" to coverStoragePath.take(500),
                "licenseNote" to licenseNote.trim().take(300),
                "copyrightConfirmed" to true,
                "storageSynced" to storageSynced,
                "active" to active,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        writeAuditLog(uid, email, "update_music_track", track.id, "${track.title} (active=${track.active})", "$cleanTitle (active=$active)")
        onProgress(1f, "Updated")
    }

    suspend fun deleteMusicTrack(track: MusicTrackRecord): Result<Unit> =
        runSafe(OperationType.DELETE, "MusicTracks/${track.id}") {
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            check(isCurrentUserOwner()) { "Only the authorized Owner can remove music tracks." }
            if (track.audioStoragePath.isNotBlank()) {
                FirebaseStorageHelper.deleteObject(track.audioStoragePath)
            }
            if (track.coverStoragePath.isNotBlank()) {
                FirebaseStorageHelper.deleteObject(track.coverStoragePath)
            }
            db.collection("MusicTracks").document(track.id).delete().await()
            writeAuditLog(uid, email, "delete_music_track", track.id, "${track.title} — ${track.singer}", "deleted")
        }

    suspend fun uploadMyAvatar(
        localUriString: String,
        mimeType: String,
        sizeBytes: Long,
        onProgress: (Float) -> Unit = {},
        fileName: String = "",
        appContext: Context? = null,
    ): Result<AvatarUploadOutcome> {
        return try {
            val uid = requireUid()
            val resolvedMime = mimeType.ifBlank { "image/jpeg" }
            FirebaseStorageHelper.validateUploadSizeAndMime(
                mimeType = resolvedMime,
                sizeBytes = sizeBytes,
                isAvatar = true,
                fileName = fileName,
            ).onFailure { return Result.failure(it) }
            val ext = FirebaseStorageHelper.inferExtensionFromMime(
                mimeType = resolvedMime,
                isVideo = false,
                fileName = fileName,
            )
            val path = FirebaseStorageHelper.buildAvatarPath(uid, ext)
            val uploadRes = FirebaseStorageHelper.uploadLocalUri(
                localUriString = localUriString.trim(),
                storagePath = path,
                contentType = resolvedMime,
                onProgress = onProgress,
                context = appContext,
                sizeBytes = sizeBytes,
            )
            val uploaded = uploadRes.getOrElse { return Result.failure(it) }
            db.collection("Profiles").document(uid).update(
                mapOf(
                    "avatarUrl" to uploaded.downloadUrl.take(500),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(AvatarUploadOutcome(avatarUrl = uploaded.downloadUrl, storagePath = uploaded.storagePath))
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            handleFirestoreError(t, OperationType.UPDATE, "Profiles")
            Result.failure(
                IllegalStateException(
                    com.example.ui.util.MediaPickerHelper.formatUploadThrowable(t, "Profile photo upload failed."),
                    t,
                )
            )
        }
    }

    suspend fun moderateVideo(
        videoId: String,
        previousStatus: String,
        newStatus: String,
        rejectionReason: String = "",
        creatorUserId: String = "",
    ): Result<Unit> = runSafe(OperationType.UPDATE, "Videos/$videoId") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        val updates = mutableMapOf<String, Any>(
            "status" to newStatus,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (rejectionReason.isNotBlank()) updates["rejectionReason"] = rejectionReason.trim().take(300)
        db.collection("Videos").document(videoId).update(updates).await()
        if (isCurrentUserOwner()) {
            writeAuditLog(uid, email, "moderate_video", videoId, previousStatus, "$newStatus ${rejectionReason.take(80)}".trim())
            if (creatorUserId.isNotBlank()) {
                val title = when (newStatus) {
                    "approved" -> "Video Live on Home"
                    "rejected" -> "Video Rejected"
                    "hidden" -> "Video Hidden"
                    "removed" -> "Video Removed"
                    else -> "Video Status Updated"
                }
                val msg = buildString {
                    append("Your video ($videoId) was marked ${newStatus.uppercase()}.")
                    if (rejectionReason.isNotBlank()) append(" Reason: ${rejectionReason.trim().take(200)}")
                }
                runCatching {
                    db.collection("Notifications").document().set(
                        mapOf(
                            "userId" to creatorUserId.take(128),
                            "title" to title.take(100),
                            "message" to msg.take(400),
                            "category" to "moderation",
                            "read" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> =
        runSafe(OperationType.UPDATE, "Notifications/$notificationId") {
            requireUid()
            db.collection("Notifications").document(notificationId).update("read", true).await()
        }

    suspend fun deleteNotification(notificationId: String): Result<Unit> =
        runSafe(OperationType.DELETE, "Notifications/$notificationId") {
            requireUid()
            db.collection("Notifications").document(notificationId).delete().await()
        }

    // --- Social Interactions ---

    suspend fun toggleLike(videoId: String, currentlyLiked: Boolean, updateCounter: Boolean = true): Result<Long?> {
        val uid = try { requireUid() } catch (e: Exception) { return Result.failure(e) }
        val likeId = safeId("${videoId}_$uid")
        val ref = db.collection("Likes").document(likeId)
        val ownerNow = isCurrentUserOwner()
        return try {
            if (currentlyLiked) {
                ref.delete().await()
            } else {
                ref.set(
                    mapOf(
                        "videoId" to videoId,
                        "userId" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            var confirmedCount: Long? = null
            if (updateCounter && !videoId.startsWith("preview_")) {
                val videoRef = db.collection("Videos").document(videoId)
                try {
                    confirmedCount = db.runTransaction { txn ->
                        val snap = txn.get(videoRef)
                        if (!snap.exists()) return@runTransaction null
                        val status = snap.getString("status").orEmpty()
                        val videoOwnerId = snap.getString("userId").orEmpty()
                        val currentCount = readLongField(snap, "likesCount")
                        val canUpdate = status in FeedAndSocialHelpers.LIVE_FEED_STATUSES || ownerNow || videoOwnerId == uid
                        if (!canUpdate) return@runTransaction currentCount
                        val delta = if (currentlyLiked) -1L else 1L
                        val nextCount = (currentCount + delta).coerceAtLeast(0L)
                        if (nextCount != currentCount) {
                            txn.update(
                                videoRef,
                                mapOf(
                                    "likesCount" to nextCount,
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                )
                            )
                        }
                        nextCount
                    }.await()
                } catch (counterErr: Throwable) {
                    // Roll back Likes doc on approved-video counter failure so heart & count never drift out of sync
                    if (!isPermissionDeniedError(counterErr) || ownerNow) {
                        runCatching {
                            if (currentlyLiked) {
                                ref.set(
                                    mapOf(
                                        "videoId" to videoId,
                                        "userId" to uid,
                                        "createdAt" to FieldValue.serverTimestamp(),
                                    )
                                ).await()
                            } else {
                                ref.delete().await()
                            }
                        }
                        throw counterErr
                    }
                    Log.w("KabrazoFeed", "Like counter update skipped due to permissions for $videoId: ${counterErr.message}")
                }
            }
            Result.success(confirmedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "Likes/$likeId")
            Result.failure(e)
        }
    }

    suspend fun toggleSave(videoId: String, currentlySaved: Boolean, updateCounter: Boolean = true): Result<Unit> =
        runSafe(OperationType.WRITE, "Saves") {
            val uid = requireUid()
            val saveId = safeId("${videoId}_$uid")
            val ref = db.collection("Saves").document(saveId)
            if (currentlySaved) {
                ref.delete().await()
            } else {
                ref.set(
                    mapOf(
                        "videoId" to videoId,
                        "userId" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            if (updateCounter && !videoId.startsWith("preview_")) {
                db.collection("Videos").document(videoId).update(
                    mapOf(
                        "savesCount" to FieldValue.increment(if (currentlySaved) -1L else 1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
        }

    suspend fun incrementShareCount(videoId: String): Result<Unit> =
        runSafe(OperationType.UPDATE, "Videos/$videoId") {
            requireUid()
            if (!videoId.startsWith("preview_")) {
                db.collection("Videos").document(videoId).update(
                    mapOf(
                        "sharesCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
        }

    suspend fun incrementViewCount(videoId: String): Result<Unit> =
        runSafe(OperationType.UPDATE, "Videos/$videoId") {
            requireUid()
            if (!videoId.startsWith("preview_")) {
                db.collection("Videos").document(videoId).update(
                    mapOf(
                        "viewsCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
        }

    suspend fun toggleFollow(targetUserId: String, targetUsername: String, currentlyFollowing: Boolean): Result<Unit> =
        runSafe(OperationType.WRITE, "Follows") {
            val uid = requireUid()
            require(uid != targetUserId) { "You cannot follow yourself." }
            val followId = safeId("${uid}_$targetUserId")
            val ref = db.collection("Follows").document(followId)
            if (currentlyFollowing) {
                ref.delete().await()
            } else {
                ref.set(
                    mapOf(
                        "followerId" to uid,
                        "followingId" to targetUserId,
                        "followingUsername" to targetUsername.take(40),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
        }

    suspend fun toggleBlock(targetUserId: String, currentlyBlocked: Boolean): Result<Unit> =
        runSafe(OperationType.WRITE, "Blocks") {
            val uid = requireUid()
            require(uid != targetUserId) { "You cannot block yourself." }
            val blockId = safeId("${uid}_$targetUserId")
            val ref = db.collection("Blocks").document(blockId)
            if (currentlyBlocked) {
                ref.delete().await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "blockedUserId" to targetUserId,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
        }

    suspend fun addComment(
        videoId: String,
        username: String,
        displayName: String,
        body: String,
        parentCommentId: String = "",
        updateCounter: Boolean = true,
    ): Result<String> {
        val uid = try { requireUid() } catch (e: Exception) { return Result.failure(e) }
        val ref = db.collection("Comments").document()
        return try {
            val clean = body.trim().take(500)
            require(clean.isNotEmpty()) { "Comment cannot be empty." }
            val payload = mapOf(
                "videoId" to videoId,
                "userId" to uid,
                "username" to username.ifBlank { "creator" }.take(40),
                "displayName" to displayName.ifBlank { username }.take(60),
                "parentCommentId" to parentCommentId.ifBlank { null },
                "body" to clean,
                "likesCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null } as Map<String, Any>
            ref.set(payload).await()
            if (updateCounter && !videoId.startsWith("preview_")) {
                val videoRef = db.collection("Videos").document(videoId)
                val ownerNow = isCurrentUserOwner()
                runCatching {
                    db.runTransaction { txn ->
                        val snap = txn.get(videoRef)
                        if (!snap.exists()) return@runTransaction
                        val status = snap.getString("status").orEmpty()
                        val videoOwnerId = snap.getString("userId").orEmpty()
                        if (status !in FeedAndSocialHelpers.LIVE_FEED_STATUSES && !ownerNow && videoOwnerId != uid) return@runTransaction
                        val currentCount = readLongField(snap, "commentsCount")
                        txn.update(
                            videoRef,
                            mapOf(
                                "commentsCount" to (currentCount + 1L),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }.await()
                }.onFailure { err ->
                    Log.w("KabrazoFeed", "Comment counter increment failed for $videoId: ${err.message}")
                }
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun toggleCommentLike(commentId: String, currentlyLiked: Boolean): Result<Unit> =
        runSafe(OperationType.WRITE, "CommentLikes") {
            val uid = requireUid()
            val likeId = safeId("${commentId}_$uid")
            val ref = db.collection("CommentLikes").document(likeId)
            if (currentlyLiked) {
                ref.delete().await()
            } else {
                ref.set(
                    mapOf(
                        "commentId" to commentId.take(128),
                        "userId" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            if (!commentId.startsWith("temp_")) {
                db.collection("Comments").document(commentId).update(
                    mapOf(
                        "likesCount" to FieldValue.increment(if (currentlyLiked) -1L else 1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
        }

    suspend fun deleteComment(commentId: String, videoId: String, updateCounter: Boolean = true): Result<Unit> =
        runSafe(OperationType.DELETE, "Comments/$commentId") {
            requireUid()
            db.collection("Comments").document(commentId).delete().await()
            if (updateCounter && !videoId.startsWith("preview_")) {
                val videoRef = db.collection("Videos").document(videoId)
                val uid = auth.currentUser?.uid.orEmpty()
                val ownerNow = isCurrentUserOwner()
                runCatching {
                    db.runTransaction { txn ->
                        val snap = txn.get(videoRef)
                        if (!snap.exists()) return@runTransaction
                        val status = snap.getString("status").orEmpty()
                        val videoOwnerId = snap.getString("userId").orEmpty()
                        if (status !in FeedAndSocialHelpers.LIVE_FEED_STATUSES && !ownerNow && videoOwnerId != uid) return@runTransaction
                        val currentCount = readLongField(snap, "commentsCount")
                        val nextCount = safeDecrementedCount(currentCount) ?: return@runTransaction
                        txn.update(
                            videoRef,
                            mapOf(
                                "commentsCount" to nextCount,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }.await()
                }.onFailure { err ->
                    Log.w("KabrazoFeed", "Comment counter decrement failed for $videoId: ${err.message}")
                }
            }
        }

    suspend fun submitReport(targetType: String, targetId: String, reason: String): Result<Unit> =
        runSafe(OperationType.CREATE, "Reports") {
            val uid = requireUid()
            val clean = reason.trim().take(400)
            require(clean.length >= 3) { "Please provide a brief reason." }
            db.collection("Reports").document().set(
                mapOf(
                    "userId" to uid,
                    "targetType" to targetType,
                    "targetId" to targetId.take(128),
                    "reason" to clean,
                    "status" to "open",
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }

    suspend fun recordSearch(query: String): Result<Unit> =
        runSafe(OperationType.CREATE, "SearchHistory") {
            val uid = requireUid()
            val clean = query.trim().take(120)
            if (clean.isEmpty()) return@runSafe
            db.collection("SearchHistory").document().set(
                mapOf(
                    "userId" to uid,
                    "query" to clean,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }

    suspend fun submitProblemReport(subject: String, description: String): Result<Unit> =
        runSafe(OperationType.CREATE, "ProblemReports") {
            val uid = requireUid()
            require(subject.trim().length >= 3) { "Subject must be at least 3 characters." }
            require(description.trim().length >= 5) { "Description must be at least 5 characters." }
            db.collection("ProblemReports").document().set(
                mapOf(
                    "userId" to uid,
                    "subject" to subject.trim().take(120),
                    "description" to description.trim().take(1000),
                    "status" to "open",
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }

    // --- Owner Controls (Requires Verified Owner Account + Audit Log) ---

    suspend fun toggleFeatureFlag(flag: FeatureFlagRecord, newValue: Boolean): Result<Unit> =
        runSafe(OperationType.UPDATE, "FeatureFlags/${flag.key}") {
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            check(isCurrentUserOwner()) { "Owner authorization required to change feature flags." }
            val flagId = safeId(flag.key)
            db.collection("FeatureFlags").document(flagId).set(
                mapOf(
                    "key" to flag.key,
                    "label" to flag.label,
                    "description" to flag.description,
                    "enabled" to newValue,
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            writeAuditLog(uid, email, "toggle_feature_flag", flag.key, flag.enabled.toString(), newValue.toString())
        }

    suspend fun updateLanguage(language: LanguageRecord, enabled: Boolean, scheduled: Boolean): Result<Unit> =
        runSafe(OperationType.UPDATE, "Languages/${language.code}") {
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            check(isCurrentUserOwner()) { "Owner authorization required to update languages." }
            val id = safeId(language.code)
            db.collection("Languages").document(id).set(
                mapOf(
                    "code" to language.code,
                    "name" to language.name,
                    "nativeName" to language.nativeName,
                    "enabled" to enabled,
                    "scheduled" to scheduled,
                    "spellCheckAvailable" to language.spellCheckAvailable,
                    "sortOrder" to language.sortOrder,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            writeAuditLog(uid, email, "update_language", language.code, "enabled=${language.enabled}", "enabled=$enabled,scheduled=$scheduled")
        }

    suspend fun createAdCampaign(title: String, headline: String, targetUrl: String, budgetInr: Double): Result<Unit> =
        runSafe(OperationType.CREATE, "Ads") {
            val uid = requireUid()
            require(title.trim().length >= 2) { "Campaign title is required." }
            require(budgetInr >= 0) { "Budget must be non-negative." }
            db.collection("Ads").document().set(
                mapOf(
                    "advertiserId" to uid,
                    "title" to title.trim().take(100),
                    "headline" to headline.trim().take(200),
                    "targetUrl" to targetUrl.trim().take(500),
                    "budgetInr" to budgetInr,
                    "status" to "pending",
                    "impressions" to 0L,
                    "clicks" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }

    suspend fun reviewAdCampaign(adId: String, previousStatus: String, newStatus: String, reason: String = ""): Result<Unit> =
        runSafe(OperationType.UPDATE, "Ads/$adId") {
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            check(isCurrentUserOwner()) { "Owner authorization required to approve ads." }
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (reason.isNotBlank()) updates["rejectionReason"] = reason.trim().take(300)
            db.collection("Ads").document(adId).update(updates).await()
            writeAuditLog(uid, email, "review_ad", adId, previousStatus, newStatus)
        }

    suspend fun submitMonetizationApplication(username: String, reason: String): Result<Unit> =
        runSafe(OperationType.CREATE, "MonetizationApplications") {
            val uid = requireUid()
            require(reason.trim().length >= 5) { "Please describe your channel briefly." }
            db.collection("MonetizationApplications").document().set(
                mapOf(
                    "userId" to uid,
                    "username" to username.ifBlank { "creator" }.take(40),
                    "reason" to reason.trim().take(400),
                    "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }

    suspend fun saveMaskedPayoutDetails(holderName: String, method: String, maskedReference: String): Result<Unit> =
        runSafe(OperationType.WRITE, "CreatorPayoutDetails") {
            val uid = requireUid()
            db.collection("CreatorPayoutDetails").document(uid).set(
                mapOf(
                    "userId" to uid,
                    "accountHolderName" to holderName.trim().take(80),
                    "payoutMethod" to method.trim().take(40),
                    "maskedReference" to maskedReference.trim().take(60),
                    "verified" to false,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }

    suspend fun recordRelease(versionName: String, channel: String, notes: String): Result<Unit> =
        runSafe(OperationType.CREATE, "AppReleases") {
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            check(isCurrentUserOwner()) { "Owner authorization required." }
            db.collection("AppReleases").document().set(
                mapOf(
                    "versionName" to versionName.trim().take(32),
                    "channel" to channel.trim().take(32),
                    "notes" to notes.trim().take(1000),
                    "status" to "published",
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            writeAuditLog(uid, email, "publish_release", versionName, "-", channel)
        }

    suspend fun recordAppDownload(platform: String): Result<Unit> =
        runSafe(OperationType.CREATE, "AppDownloads") {
            val uid = requireUid()
            db.collection("AppDownloads").document().set(
                mapOf(
                    "userId" to uid,
                    "platform" to platform.take(32),
                    "versionName" to "1.0.0",
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }

    // --- Phase 1 Owner-Only System Observers & Mutations ---

    fun observeAllUsers(): Flow<List<UserRecord>> =
        db.collection("Users").snapshots()
            .map { it.toObjects(UserRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeAllDownloads(): Flow<List<AppDownloadRecord>> =
        db.collection("AppDownloads").snapshots()
            .map { it.toObjects(AppDownloadRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeAllReports(): Flow<List<ReportRecord>> =
        db.collection("Reports").snapshots()
            .map { it.toObjects(ReportRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeAdmins(): Flow<List<AdminEntryRecord>> =
        db.collection("admins").snapshots()
            .map { it.toObjects(AdminEntryRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeOwnerLicense(): Flow<OwnerLicenseRecord?> =
        db.collection("OwnerLicenses").document("owner_primary").snapshots()
            .map { it.toObject(OwnerLicenseRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeOwnerControlConfig(): Flow<OwnerControlConfigRecord?> =
        db.collection("OwnerSettings").document("master").snapshots()
            .map { it.toObject(OwnerControlConfigRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeOwnerPayments(): Flow<List<OwnerPaymentRecord>> =
        db.collection("OwnerPayments").snapshots()
            .map { it.toObjects(OwnerPaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    suspend fun saveOwnerLicenseMetadata(
        licenseRefInput: String,
        status: String,
        note: String,
    ): Result<Unit> = runSafe(OperationType.WRITE, "OwnerLicenses/owner_primary") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Owner authorization required to manage Owner license." }
        val cleanStatus = if (status == "locked") "locked" else "active"
        val masked = OwnerSystemPolicies.maskLicenseRef(licenseRefInput)
        db.collection("OwnerLicenses").document("owner_primary").set(
            mapOf(
                "ownerUid" to uid,
                "ownerEmail" to email.ifBlank { SeedCatalog.OWNER_EMAIL }.take(160),
                "ownerUsername" to SeedCatalog.OWNER_USERNAME,
                "licenseRefMasked" to masked,
                "status" to cleanStatus,
                "note" to note.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        writeAuditLog(uid, email, "update_owner_license", "owner_primary", masked, cleanStatus)
    }

    suspend fun saveOwnerControlConfig(
        config: OwnerControlConfigRecord,
        auditAction: String,
        previousSummary: String,
        newSummary: String,
    ): Result<Unit> = runSafe(OperationType.WRITE, "OwnerSettings/master") {
        val uid = requireUid()
        val user = auth.currentUser
        val email = user?.email.orEmpty()
        val verified = user?.isEmailVerified == true
        check(isCurrentUserOwner()) {
            "Owner authorization required (signed in as '$email', verified=$verified; expected '${SeedCatalog.OWNER_EMAIL}' with verified email)."
        }
        val duration = config.adDurationSec.toInt()
        require(OwnerSystemPolicies.isValidAdDuration(duration)) { "Invalid ad duration: ${duration}s." }
        val skipSec = config.adSkipAfterSec.toInt()
        require(OwnerSystemPolicies.isValidAdSkipAfter(skipSec)) { "Skip delay must be 1, 2, or 3 seconds." }
        val targetAmt = OwnerSystemPolicies.validatePaymentAmount(config.monetizationTargetAmountInr).getOrThrow()
        val viewsTarget = OwnerSystemPolicies.validateViewsTarget(config.monetizationViewsTarget).getOrThrow()
        val monStatus = config.monetizationStatus.takeIf { it in OwnerSystemPolicies.ALLOWED_MONETIZATION_STATUSES }
            ?: if (config.monetizationEnabled) "on" else "off"
        val schedStatus = config.adScheduleStatus.takeIf { it in OwnerSystemPolicies.ALLOWED_SCHEDULE_STATUSES } ?: "stopped"

        db.collection("OwnerSettings").document("master").set(
            mapOf(
                "monetizationEnabled" to config.monetizationEnabled,
                "monetizationStatus" to monStatus,
                "automaticMonetizationEnabled" to config.automaticMonetizationEnabled,
                "automaticCampaignActivationEnabled" to config.automaticCampaignActivationEnabled,
                "monetizationTargetAmountInr" to targetAmt,
                "monetizationViewsTarget" to viewsTarget,
                "monetizationAutoRuleEnabled" to config.monetizationAutoRuleEnabled,
                "monetizationStartDate" to config.monetizationStartDate.trim().take(32),
                "monetizationStartTime" to config.monetizationStartTime.trim().take(16),
                "monetizationStopDate" to config.monetizationStopDate.trim().take(32),
                "monetizationStopTime" to config.monetizationStopTime.trim().take(16),
                "advertisementsEnabled" to config.advertisementsEnabled,
                "creatorPaymentsEnabled" to config.creatorPaymentsEnabled,
                "automaticPaymentsEnabled" to config.automaticPaymentsEnabled,
                "adSchedulingEnabled" to config.adSchedulingEnabled,
                "adPlaybackEnabled" to config.adPlaybackEnabled,
                "adDurationSec" to config.adDurationSec,
                "adSkipEnabled" to config.adSkipEnabled,
                "adSkipAfterSec" to config.adSkipAfterSec,
                "adScheduleStatus" to schedStatus,
                "adScheduleDays" to config.adScheduleDays.coerceAtLeast(0L),
                "adScheduleMonths" to config.adScheduleMonths.coerceAtLeast(0L),
                "adScheduleYears" to config.adScheduleYears.coerceAtLeast(0L),
                "adStartDate" to config.adStartDate.trim().take(32),
                "adEndDate" to config.adEndDate.trim().take(32),
                "adStartTime" to config.adStartTime.trim().take(16),
                "adEndTime" to config.adEndTime.trim().take(16),
                "adDailyCampaignLimit" to config.adDailyCampaignLimit.coerceAtLeast(0L),
                "adTotalCampaignLimit" to config.adTotalCampaignLimit.coerceAtLeast(0L),
                "musicLibraryEnabled" to config.musicLibraryEnabled,
                "videoUploadsEnabled" to config.videoUploadsEnabled,
                "commentsEnabled" to config.commentsEnabled,
                "likesEnabled" to config.likesEnabled,
                "sharingEnabled" to config.sharingEnabled,
                "notificationsEnabled" to config.notificationsEnabled,
                "appUpdatesEnabled" to config.appUpdatesEnabled,
                "downloadsEnabled" to config.downloadsEnabled,
                "spellCheckEnabled" to config.spellCheckEnabled,
                "creatorCenterEnabled" to config.creatorCenterEnabled,
                "copyrightCheckEnabled" to config.copyrightCheckEnabled,
                "safeSearchEnabled" to config.safeSearchEnabled,
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        writeAuditLog(uid, email, auditAction, "OwnerSettings/master", previousSummary, newSummary)
    }

    suspend fun createOwnerPaymentRecord(
        creatorUid: String,
        creatorUsername: String,
        stage: String,
        amountInr: Double,
        scheduledFor: String,
        note: String,
    ): Result<Unit> = runSafe(OperationType.CREATE, "OwnerPayments") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Owner authorization required to manage payments." }
        val validated = OwnerSystemPolicies.validatePaymentAmount(amountInr).getOrThrow()
        val cleanStage = stage.lowercase().takeIf { it in OwnerSystemPolicies.ALLOWED_PAYMENT_STAGES } ?: "custom"
        val cleanUid = creatorUid.trim().take(128)
        require(cleanUid.isNotEmpty()) { "Creator UID is required." }
        val initialStatus = if (scheduledFor.isNotBlank()) "scheduled" else "pending"
        val docRef = db.collection("OwnerPayments").document()
        docRef.set(
            mapOf(
                "creatorUid" to cleanUid,
                "creatorUsername" to creatorUsername.trim().ifBlank { "creator" }.take(40),
                "stage" to cleanStage,
                "amountInr" to validated,
                "status" to initialStatus,
                "scheduledFor" to scheduledFor.trim().take(64),
                "note" to note.trim().take(300),
                "approvedByUid" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        writeAuditLog(uid, email, "create_owner_payment", docRef.id, "-", "$cleanStage ₹${validated.toInt()} ($initialStatus)")
    }

    suspend fun updateOwnerPaymentStatus(
        payment: OwnerPaymentRecord,
        newStatus: String,
        note: String = "",
    ): Result<Unit> = runSafe(OperationType.UPDATE, "OwnerPayments/${payment.id}") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Owner authorization required to approve or reject payments." }
        require(newStatus in OwnerSystemPolicies.ALLOWED_PAYMENT_STATUSES) { "Invalid payment status." }
        OwnerSystemPolicies.validatePaymentAmount(payment.amountInr).getOrThrow()
        val updates = mutableMapOf<String, Any>(
            "status" to newStatus,
            "approvedByUid" to if (newStatus == "approved") uid else payment.approvedByUid,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (note.isNotBlank()) updates["note"] = note.trim().take(300)
        db.collection("OwnerPayments").document(payment.id).update(updates).await()
        writeAuditLog(uid, email, "update_owner_payment", payment.id, payment.status, "$newStatus ₹${payment.amountInr.toInt()}")
    }

    suspend fun updateUserAccountStatus(
        targetUid: String,
        previousStatus: String,
        newStatus: String,
    ): Result<Unit> = runSafe(OperationType.UPDATE, "Users/$targetUid") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Owner authorization required to manage users." }
        require(newStatus in setOf("active", "suspended")) { "Invalid status." }
        require(targetUid != uid) { "Owner cannot suspend the active Owner account." }
        db.collection("Users").document(targetUid).update(
            mapOf(
                "accountStatus" to newStatus,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        writeAuditLog(uid, email, "update_user_status", targetUid, previousStatus, newStatus)
    }

    suspend fun updateReportStatus(
        collectionName: String,
        reportId: String,
        previousStatus: String,
        newStatus: String,
    ): Result<Unit> = runSafe(OperationType.UPDATE, "$collectionName/$reportId") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Owner authorization required to resolve reports." }
        require(collectionName in setOf("Reports", "ProblemReports")) { "Unsupported report collection." }
        db.collection(collectionName).document(reportId).update("status", newStatus).await()
        writeAuditLog(uid, email, "update_report_status", "$collectionName/$reportId", previousStatus, newStatus)
    }

    suspend fun autoApprovePendingVideos(): Result<Int> = try {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Only the authorized Owner can migrate pending videos." }
        val snap = db.collection("Videos").whereEqualTo("status", "pending").get().await()
        if (snap.isEmpty) {
            Result.success(0)
        } else {
            val docs = snap.documents
            var updated = 0
            docs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf(
                            "status" to "approved",
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
                batch.commit().await()
                updated += chunk.size
            }
            if (updated > 0) {
                writeAuditLog(uid, email, "auto_approve_pending_videos", "Videos", "pending:$updated", "approved:$updated")
            }
            Result.success(updated)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "Videos")
        Result.failure(e)
    }

    suspend fun deleteVideoAsOwner(videoId: String, captionPreview: String): Result<Unit> =
        runSafe(OperationType.DELETE, "Videos/$videoId") {
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            check(isCurrentUserOwner()) { "Only the authorized Owner can permanently delete a video." }
            db.collection("Videos").document(videoId).delete().await()
            writeAuditLog(uid, email, "delete_video_permanent", videoId, captionPreview.take(80), "deleted")
        }

    suspend fun addAdminEntry(adminUid: String, emailAddr: String, label: String): Result<Unit> =
        runSafe(OperationType.CREATE, "admins/$adminUid") {
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            check(isCurrentUserOwner()) { "Only the Owner can grant admin access." }
            val cleanUid = safeId(adminUid.trim())
            require(cleanUid.isNotEmpty() && cleanUid != "item") { "Valid Admin UID is required." }
            db.collection("admins").document(cleanUid).set(
                mapOf(
                    "adminUid" to cleanUid,
                    "email" to emailAddr.trim().take(160),
                    "label" to label.trim().ifBlank { "Admin" }.take(60),
                    "grantedBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            writeAuditLog(uid, email, "grant_admin", cleanUid, "none", emailAddr.trim().take(80))
        }

    suspend fun removeAdminEntry(adminUid: String): Result<Unit> =
        runSafe(OperationType.DELETE, "admins/$adminUid") {
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            check(isCurrentUserOwner()) { "Only the Owner can revoke admin access." }
            db.collection("admins").document(adminUid).delete().await()
            writeAuditLog(uid, email, "revoke_admin", adminUid, "admin", "revoked")
        }

    suspend fun reviewMonetizationApp(appId: String, previousStatus: String, newStatus: String): Result<Unit> =
        runSafe(OperationType.UPDATE, "MonetizationApplications/$appId") {
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            check(isCurrentUserOwner()) { "Owner authorization required." }
            require(newStatus in setOf("pending", "approved", "rejected")) { "Invalid status." }
            db.collection("MonetizationApplications").document(appId).update(
                mapOf("status" to newStatus, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            writeAuditLog(uid, email, "review_monetization_app", appId, previousStatus, newStatus)
        }

    suspend fun reviewWithdrawal(withdrawal: WithdrawalRecord, newStatus: String, note: String = ""): Result<Unit> =
        runSafe(OperationType.UPDATE, "Withdrawals/${withdrawal.id}") {
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            check(isCurrentUserOwner()) { "Owner authorization required." }
            OwnerSystemPolicies.validatePaymentAmount(withdrawal.amountInr).getOrThrow()
            require(newStatus in setOf("pending", "approved", "rejected", "on_hold")) { "Invalid status." }
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (note.isNotBlank()) updates["note"] = note.trim().take(300)
            db.collection("Withdrawals").document(withdrawal.id).update(updates).await()
            writeAuditLog(uid, email, "review_withdrawal", withdrawal.id, withdrawal.status, "$newStatus ₹${withdrawal.amountInr.toInt()}")
        }

    suspend fun resolveFraudFlag(flagId: String, resolved: Boolean): Result<Unit> =
        runSafe(OperationType.UPDATE, "FraudFlags/$flagId") {
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            check(isCurrentUserOwner()) { "Owner authorization required." }
            db.collection("FraudFlags").document(flagId).update("resolved", resolved).await()
            writeAuditLog(uid, email, "resolve_fraud_flag", flagId, (!resolved).toString(), resolved.toString())
        }

    // --- Owner Master System: Media Upload, Delete Logs, Ad Events & Campaign Controls ---

    fun observeOwnerMedia(): Flow<List<OwnerMediaRecord>> =
        db.collection("OwnerMedia").snapshots()
            .map { it.toObjects(OwnerMediaRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeOwnerDeleteLogs(): Flow<List<OwnerDeleteLogRecord>> =
        db.collection("OwnerDeleteLogs").snapshots()
            .map { it.toObjects(OwnerDeleteLogRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeAdEvents(): Flow<List<AdEventRecord>> =
        db.collection("AdEvents").snapshots()
            .map { it.toObjects(AdEventRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    suspend fun uploadOwnerMediaRecord(
        fileName: String,
        mediaType: String,
        mimeType: String,
        sizeBytes: Long,
        localUriHint: String,
        title: String,
        description: String,
        active: Boolean = false,
        onProgress: (Float) -> Unit = {},
        appContext: Context? = null,
    ): Result<OwnerMediaUploadOutcome> {
        val uid = try { requireUid() } catch (e: Throwable) {
            if (e is CancellationException) throw e
            return Result.failure(e)
        }
        val email = auth.currentUser?.email.orEmpty()
        if (!isCurrentUserOwner()) return Result.failure(SecurityException("Owner authorization required."))
        OwnerSystemPolicies.validateOwnerMediaFile(fileName, mimeType, sizeBytes).onFailure {
            return Result.failure(it)
        }
        val cleanType = mediaType.takeIf { it in OwnerSystemPolicies.ALLOWED_MEDIA_TYPES } ?: "other"
        val docRef = db.collection("OwnerMedia").document()
        return try {
            var remoteUrl = ""
            var storagePath = ""
            var storageSynced = false
            var storageNote = "Metadata & local URI saved only."

            if (FirebaseStorageHelper.isLocalUploadableUri(localUriHint)) {
                val isVideoUpload = cleanType == "ad_video" ||
                    cleanType == "promo_video" ||
                    mimeType.trim().lowercase().startsWith("video/")
                if (isVideoUpload) {
                    var tempCompressed: File? = null
                    try {
                        val parsedUri = Uri.parse(localUriHint)
                        val resolvedBytes = CloudinaryVideoUploader.resolveUriSizeBytes(appContext, parsedUri, sizeBytes)
                        var targetUri = localUriHint
                        var targetMime = mimeType.ifBlank { "video/mp4" }
                        var targetName = fileName
                        var targetBytes = resolvedBytes
                        if (VideoCompressor.needsCompression(targetBytes)) {
                            val ctx = appContext ?: return Result.failure(VideoTooBigException())
                            val compressed = VideoCompressor.compressTo720pH264(
                                context = ctx,
                                inputUri = parsedUri,
                                originalSizeBytes = targetBytes,
                                onProgress = { fraction, _ -> onProgress(fraction * 0.5f) },
                            ).getOrElse {
                                return Result.failure(VideoTooBigException(cause = it))
                            }
                            if (VideoCompressor.exceedsCloudinaryLimit(compressed.compressedBytes)) {
                                runCatching { compressed.outputFile.delete() }
                                return Result.failure(VideoTooBigException())
                            }
                            tempCompressed = compressed.outputFile
                            targetUri = Uri.fromFile(compressed.outputFile).toString()
                            targetMime = "video/mp4"
                            targetName = VideoCompressor.buildCompressedFileName(fileName)
                            targetBytes = compressed.compressedBytes
                        } else if (VideoCompressor.exceedsCloudinaryLimit(targetBytes)) {
                            return Result.failure(VideoTooBigException())
                        }
                        val uploadRes = CloudinaryVideoUploader.uploadVideoUri(
                            context = appContext,
                            localUriString = targetUri,
                            mimeType = targetMime,
                            fileName = targetName,
                            sizeBytes = targetBytes,
                            onProgress = { fraction, _, _ ->
                                onProgress(if (tempCompressed != null) 0.5f + fraction * 0.5f else fraction)
                            },
                        )
                        val uploaded = uploadRes.getOrElse { err ->
                            if (VideoCompressor.isCloudinarySizeLimitError(err)) {
                                return Result.failure(VideoTooBigException(cause = err))
                            }
                            return Result.failure(
                                IllegalStateException(
                                    com.example.ui.util.MediaPickerHelper.formatUploadThrowable(
                                        err,
                                        "Cloudinary video upload failed.",
                                    ),
                                    err,
                                )
                            )
                        }
                        remoteUrl = uploaded.secureUrl
                        storagePath = uploaded.publicId
                        storageSynced = true
                        storageNote = "Uploaded to Cloudinary (public_id: ${uploaded.publicId})."
                    } finally {
                        runCatching { tempCompressed?.delete() }
                    }
                } else {
                    val targetPath = FirebaseStorageHelper.buildOwnerMediaPath(docRef.id, fileName)
                    val uploadRes = FirebaseStorageHelper.uploadLocalUri(
                        localUriString = localUriHint,
                        storagePath = targetPath,
                        contentType = mimeType,
                        onProgress = onProgress,
                        context = appContext,
                        sizeBytes = sizeBytes,
                    )
                    if (uploadRes.isSuccess) {
                        val uploaded = uploadRes.getOrThrow()
                        remoteUrl = uploaded.downloadUrl
                        storagePath = uploaded.storagePath
                        storageSynced = true
                        storageNote = "Synced to Firebase Storage (/owner_media)."
                    } else {
                        storageNote = uploadRes.exceptionOrNull()?.message
                            ?: "Enable Firebase Storage bucket + storage.rules for cross-device hosting."
                    }
                }
            }

            docRef.set(
                mapOf(
                    "fileName" to fileName.trim().take(200),
                    "mediaType" to cleanType,
                    "mimeType" to mimeType.trim().take(80),
                    "sizeBytes" to sizeBytes.coerceAtLeast(0L),
                    "localUriHint" to localUriHint.trim().take(1000),
                    "remoteUrl" to remoteUrl.take(1000),
                    "storagePath" to storagePath.take(500),
                    "storageSynced" to storageSynced,
                    "title" to title.trim().ifBlank { fileName.trim() }.take(120),
                    "description" to description.trim().take(500),
                    "active" to active,
                    "deleted" to false,
                    "deletedAt" to "",
                    "uploadedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            onProgress(1f)
            writeAuditLog(uid, email, "upload_owner_media", docRef.id, cleanType, "${fileName.trim().take(60)} (cloud=$storageSynced)")
            Result.success(
                OwnerMediaUploadOutcome(
                    mediaId = docRef.id,
                    storageSynced = storageSynced,
                    storageNote = storageNote,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            handleFirestoreError(t, OperationType.CREATE, docRef.path)
            Result.failure(
                IllegalStateException(
                    com.example.ui.util.MediaPickerHelper.formatUploadThrowable(t, "Owner media upload failed."),
                    t,
                )
            )
        }
    }

    suspend fun updateOwnerMediaDetails(
        media: OwnerMediaRecord,
        title: String,
        description: String,
        active: Boolean,
    ): Result<Unit> = runSafe(OperationType.UPDATE, "OwnerMedia/${media.id}") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Owner authorization required." }
        db.collection("OwnerMedia").document(media.id).update(
            mapOf(
                "title" to title.trim().take(120),
                "description" to description.trim().take(500),
                "active" to active,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        writeAuditLog(uid, email, "update_owner_media", media.id, "active=${media.active}", "active=$active ${title.take(60)}")
    }

    suspend fun softDeleteOwnerMedia(
        media: OwnerMediaRecord,
        dateLabel: String,
    ): Result<Unit> = runSafe(OperationType.UPDATE, "OwnerMedia/${media.id}") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Owner authorization required." }
        db.collection("OwnerMedia").document(media.id).update(
            mapOf(
                "deleted" to true,
                "active" to false,
                "deletedAt" to dateLabel.take(64),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        writeOwnerDeleteLog(media.mediaType, media.id, media.fileName, uid, email, "soft_deleted", dateLabel)
        writeAuditLog(uid, email, "soft_delete_owner_media", media.id, media.fileName.take(80), "soft_deleted")
    }

    suspend fun restoreOwnerMedia(
        media: OwnerMediaRecord,
        dateLabel: String,
    ): Result<Unit> = runSafe(OperationType.UPDATE, "OwnerMedia/${media.id}") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Owner authorization required." }
        db.collection("OwnerMedia").document(media.id).update(
            mapOf(
                "deleted" to false,
                "deletedAt" to "",
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        writeOwnerDeleteLog(media.mediaType, media.id, media.fileName, uid, email, "restored", dateLabel)
        writeAuditLog(uid, email, "restore_owner_media", media.id, "soft_deleted", "restored")
    }

    suspend fun permanentlyDeleteOwnerMedia(
        media: OwnerMediaRecord,
        dateLabel: String,
    ): Result<Unit> = runSafe(OperationType.DELETE, "OwnerMedia/${media.id}") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Owner authorization required." }
        db.collection("OwnerMedia").document(media.id).delete().await()
        writeOwnerDeleteLog(media.mediaType, media.id, media.fileName, uid, email, "permanently_deleted", dateLabel)
        writeAuditLog(uid, email, "permanent_delete_owner_media", media.id, media.fileName.take(80), "permanently_deleted")
    }

    suspend fun updateAdCampaignControl(
        ad: AdRecord,
        campaignStatus: String,
        startDate: String = ad.startDate,
        endDate: String = ad.endDate,
        dailyLimit: Long = ad.dailyLimit,
        totalLimit: Long = ad.totalLimit,
    ): Result<Unit> = runSafe(OperationType.UPDATE, "Ads/${ad.id}") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Owner authorization required." }
        db.collection("Ads").document(ad.id).update(
            mapOf(
                "campaignStatus" to campaignStatus,
                "startDate" to startDate.trim().take(32),
                "endDate" to endDate.trim().take(32),
                "dailyLimit" to dailyLimit.coerceAtLeast(0L),
                "totalLimit" to totalLimit.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        writeAuditLog(uid, email, "update_ad_campaign", ad.id, ad.campaignStatus, "$campaignStatus end=$endDate")
    }

    suspend fun bulkPauseAds(ads: List<AdRecord>): Result<Unit> = runSafe(OperationType.UPDATE, "Ads/bulk_pause") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Owner authorization required." }
        ads.forEach { ad ->
            db.collection("Ads").document(ad.id).update(
                mapOf("campaignStatus" to "paused", "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }
        writeAuditLog(uid, email, "bulk_pause_ads", "${ads.size} campaigns", "mixed", "paused")
    }

    suspend fun bulkDeleteAds(ads: List<AdRecord>, dateLabel: String): Result<Unit> = runSafe(OperationType.UPDATE, "Ads/bulk_delete") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Owner authorization required." }
        ads.forEach { ad ->
            db.collection("Ads").document(ad.id).update(
                mapOf(
                    "deleted" to true,
                    "campaignStatus" to "stopped",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            writeOwnerDeleteLog("ad_campaign", ad.id, ad.title, uid, email, "soft_deleted", dateLabel)
        }
        writeAuditLog(uid, email, "bulk_delete_ads", "${ads.size} campaigns", "active", "soft_deleted")
    }

    suspend fun restoreAdCampaign(ad: AdRecord, dateLabel: String): Result<Unit> = runSafe(OperationType.UPDATE, "Ads/${ad.id}") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Owner authorization required." }
        db.collection("Ads").document(ad.id).update(
            mapOf("deleted" to false, "campaignStatus" to "paused", "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        writeOwnerDeleteLog("ad_campaign", ad.id, ad.title, uid, email, "restored", dateLabel)
        writeAuditLog(uid, email, "restore_ad_campaign", ad.id, "soft_deleted", "restored_paused")
    }

    suspend fun createOwnerAd(
        title: String,
        targetUrl: String,
        startDate: String,
        endDate: String,
        localUriString: String,
        mimeType: String,
        fileName: String,
        sizeBytes: Long,
        appContext: Context?,
        onProgress: (Float?, String) -> Unit = { _, _ -> },
    ): Result<Pair<AdRecord, OwnerMediaRecord>> {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        if (!isCurrentUserOwner()) {
            return Result.failure(SecurityException("Owner authorization required."))
        }
        val cleanTitle = title.trim()
        if (cleanTitle.length !in 2..100) {
            return Result.failure(IllegalArgumentException("Ad title must be between 2 and 100 characters."))
        }
        val cleanUri = localUriString.trim()
        if (cleanUri.isBlank()) {
            return Result.failure(IllegalArgumentException("Please choose a video or image from your phone."))
        }
        val rawUrl = targetUrl.trim()
        if (rawUrl.isNotBlank() && !com.example.ui.util.OwnerAdPlaybackHelper.isSafeClickUrl(rawUrl)) {
            return Result.failure(IllegalArgumentException("Link must start with https:// or http:// (or leave it blank)."))
        }
        val cleanStart = startDate.trim().ifBlank { com.example.ui.util.OwnerAdPlaybackHelper.todayIsoDate() }.take(32)
        val cleanEnd = endDate.trim().take(32)
        val isoRegex = Regex("""^\d{4}-\d{2}-\d{2}$""")
        if (!isoRegex.matches(cleanStart)) {
            return Result.failure(IllegalArgumentException("Start date must be YYYY-MM-DD."))
        }
        if (cleanEnd.isNotBlank() && !isoRegex.matches(cleanEnd)) {
            return Result.failure(IllegalArgumentException("End date must be YYYY-MM-DD or left blank."))
        }
        if (cleanEnd.isNotBlank() && cleanEnd < cleanStart) {
            return Result.failure(IllegalArgumentException("End date cannot be before start date."))
        }

        val isImage = mimeType.trim().lowercase().startsWith("image/") ||
            MediaPickerHelper.isSupportedPhoto(mimeType, fileName)
        val mediaTypeLabel = if (isImage) "image" else "video"
        val ownerMediaType = if (isImage) "image" else "ad_video"

        val mediaRef = db.collection("OwnerMedia").document()
        val adRef = db.collection("Ads").document()
        var tempCompressed: File? = null

        return try {
            val uploadedResult: CloudinaryUploadResult
            var uploadedBytes = sizeBytes.coerceAtLeast(0L)
            val parsedUri = Uri.parse(cleanUri)

            if (isImage) {
                onProgress(0.05f, "Uploading ad image… 5%")
                val imgRes = CloudinaryVideoUploader.uploadImageUri(
                    context = appContext,
                    localUriString = cleanUri,
                    mimeType = mimeType.ifBlank { "image/jpeg" },
                    fileName = fileName.ifBlank { "kabrazo_ad.jpg" },
                    sizeBytes = sizeBytes,
                    onProgress = { fraction, _, total ->
                        if (total > 0L) uploadedBytes = total
                        val pct = (fraction * 90f).toInt().coerceIn(0, 90)
                        onProgress(fraction * 0.9f, "Uploading ad image… $pct%")
                    },
                )
                uploadedResult = imgRes.getOrElse { err ->
                    return Result.failure(
                        IllegalStateException(
                            MediaPickerHelper.formatUploadThrowable(err, "Ad image upload failed."),
                            err,
                        )
                    )
                }
            } else {
                val resolvedBytes = CloudinaryVideoUploader.resolveUriSizeBytes(appContext, parsedUri, sizeBytes)
                var targetUri = cleanUri
                var targetMime = mimeType.ifBlank { "video/mp4" }
                var targetName = fileName.ifBlank { "kabrazo_ad.mp4" }
                var targetBytes = resolvedBytes
                if (VideoCompressor.needsCompression(targetBytes)) {
                    val ctx = appContext ?: return Result.failure(VideoTooBigException())
                    onProgress(0f, "Compressing video… 0%")
                    val compressed = VideoCompressor.compressTo720pH264(
                        context = ctx,
                        inputUri = parsedUri,
                        originalSizeBytes = targetBytes,
                        onProgress = { fraction, _ ->
                            val pct = (fraction * 100f).toInt().coerceIn(0, 100)
                            onProgress(fraction * 0.45f, "Compressing video… $pct%")
                        },
                    ).getOrElse { err ->
                        return Result.failure(VideoTooBigException(cause = err))
                    }
                    if (VideoCompressor.exceedsCloudinaryLimit(compressed.compressedBytes)) {
                        runCatching { compressed.outputFile.delete() }
                        return Result.failure(VideoTooBigException())
                    }
                    tempCompressed = compressed.outputFile
                    targetUri = Uri.fromFile(compressed.outputFile).toString()
                    targetMime = "video/mp4"
                    targetName = VideoCompressor.buildCompressedFileName(targetName)
                    targetBytes = compressed.compressedBytes
                } else if (VideoCompressor.exceedsCloudinaryLimit(targetBytes)) {
                    return Result.failure(VideoTooBigException())
                }
                uploadedBytes = targetBytes
                onProgress(if (tempCompressed != null) 0.45f else 0.05f, "Uploading ad video… 0%")
                val vidRes = CloudinaryVideoUploader.uploadVideoUri(
                    context = appContext,
                    localUriString = targetUri,
                    mimeType = targetMime,
                    fileName = targetName,
                    sizeBytes = targetBytes,
                    onProgress = { fraction, _, total ->
                        if (total > 0L) uploadedBytes = total
                        val base = if (tempCompressed != null) 0.45f else 0f
                        val span = if (tempCompressed != null) 0.45f else 0.9f
                        val pct = (fraction * 100f).toInt().coerceIn(0, 100)
                        onProgress(base + fraction * span, "Uploading ad video… $pct%")
                    },
                )
                uploadedResult = vidRes.getOrElse { err ->
                    if (VideoCompressor.isCloudinarySizeLimitError(err)) {
                        return Result.failure(VideoTooBigException(cause = err))
                    }
                    return Result.failure(
                        IllegalStateException(
                            MediaPickerHelper.formatUploadThrowable(err, "Ad video upload failed."),
                            err,
                        )
                    )
                }
            }

            onProgress(0.92f, "Saving ad campaign…")
            val secureUrl = uploadedResult.secureUrl.trim()
            val publicId = uploadedResult.publicId.trim()
            val thumbnailUrl = if (isImage) secureUrl else VideoThumbnailHelper.deriveCloudinaryThumbnailUrl(secureUrl)
            val safeSize = uploadedBytes.coerceIn(0L, 524_288_000L)
            val safeFileName = fileName.trim().ifBlank { if (isImage) "ad_image.jpg" else "ad_video.mp4" }.take(200)
            val safeMime = mimeType.trim().ifBlank { if (isImage) "image/jpeg" else "video/mp4" }.take(80)

            // Save matching OwnerMedia doc so Uploaded Owner Media count increases immediately
            mediaRef.set(
                mapOf(
                    "fileName" to safeFileName,
                    "mediaType" to ownerMediaType,
                    "mimeType" to safeMime,
                    "sizeBytes" to safeSize,
                    "localUriHint" to cleanUri.take(1000),
                    "remoteUrl" to secureUrl.take(1000),
                    "storagePath" to publicId.take(500),
                    "storageSynced" to true,
                    "title" to cleanTitle.take(120),
                    "description" to rawUrl.take(500),
                    "active" to true,
                    "deleted" to false,
                    "deletedAt" to "",
                    "uploadedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val baseAdPayload = hashMapOf<String, Any>(
                "advertiserId" to uid,
                "title" to cleanTitle,
                "headline" to "",
                "targetUrl" to rawUrl.take(500),
                "budgetInr" to 0.0,
                "status" to "approved",
                "rejectionReason" to "",
                "impressions" to 0L,
                "clicks" to 0L,
                "skipCount" to 0L,
                "campaignStatus" to "active",
                "startDate" to cleanStart,
                "endDate" to cleanEnd,
                "dailyLimit" to 0L,
                "totalLimit" to 0L,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val fullAdPayload = HashMap(baseAdPayload).apply {
                put("mediaUrl", secureUrl.take(1000))
                put("mediaType", mediaTypeLabel)
                put("thumbnailUrl", thumbnailUrl.take(1000))
                put("publicId", publicId.take(500))
                put("ownerMediaId", mediaRef.id)
            }

            try {
                adRef.set(fullAdPayload).await()
            } catch (err: Throwable) {
                if (!isPermissionDeniedError(err)) throw err
                // Fallback for older deployed firestore.rules that require pending on create & omit extra media fields
                val legacyCreatePayload = HashMap(baseAdPayload).apply {
                    put("status", "pending")
                    put("campaignStatus", "pending")
                }
                adRef.set(legacyCreatePayload).await()
                adRef.update(
                    mapOf(
                        "status" to "approved",
                        "campaignStatus" to "active",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            onProgress(1f, "Ad uploaded and active!")
            runCatching {
                writeAuditLog(uid, email, "create_owner_ad", adRef.id, "none", "active media=${mediaRef.id} ${cleanTitle.take(60)}")
            }

            val createdAd = AdRecord(
                id = adRef.id,
                advertiserId = uid,
                title = cleanTitle,
                targetUrl = rawUrl,
                budgetInr = 0.0,
                status = "approved",
                campaignStatus = "active",
                startDate = cleanStart,
                endDate = cleanEnd,
                mediaUrl = secureUrl,
                mediaType = mediaTypeLabel,
                thumbnailUrl = thumbnailUrl,
                publicId = publicId,
                ownerMediaId = mediaRef.id,
                deleted = false,
            )
            val createdMedia = OwnerMediaRecord(
                id = mediaRef.id,
                fileName = safeFileName,
                mediaType = ownerMediaType,
                mimeType = safeMime,
                sizeBytes = safeSize,
                localUriHint = cleanUri,
                remoteUrl = secureUrl,
                storagePath = publicId,
                storageSynced = true,
                title = cleanTitle,
                description = rawUrl,
                active = true,
                deleted = false,
                uploadedByUid = uid,
            )
            Result.success(createdAd to createdMedia)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            handleFirestoreError(t, OperationType.CREATE, adRef.path)
            if (VideoCompressor.isCloudinarySizeLimitError(t)) {
                Result.failure(VideoTooBigException(cause = t))
            } else {
                Result.failure(
                    IllegalStateException(
                        MediaPickerHelper.formatUploadThrowable(t, "Ad upload failed."),
                        t,
                    )
                )
            }
        } finally {
            runCatching { tempCompressed?.delete() }
        }
    }

    suspend fun toggleOwnerAdActive(ad: AdRecord, active: Boolean): Result<Unit> =
        runSafe(OperationType.UPDATE, "Ads/${ad.id}") {
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            check(isCurrentUserOwner()) { "Owner authorization required." }
            val nextStatus = if (active) "active" else "paused"
            val updates = mutableMapOf<String, Any>(
                "campaignStatus" to nextStatus,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (active && ad.status != "approved") {
                updates["status"] = "approved"
            }
            db.collection("Ads").document(ad.id).update(updates).await()
            if (ad.ownerMediaId.isNotBlank()) {
                runCatching {
                    db.collection("OwnerMedia").document(ad.ownerMediaId).update(
                        mapOf("active" to active, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }
            }
            writeAuditLog(uid, email, "toggle_owner_ad", ad.id, ad.campaignStatus, nextStatus)
        }

    suspend fun deleteOwnerAd(ad: AdRecord, dateLabel: String): Result<Unit> =
        runSafe(OperationType.UPDATE, "Ads/${ad.id}") {
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            check(isCurrentUserOwner()) { "Owner authorization required." }
            db.collection("Ads").document(ad.id).update(
                mapOf(
                    "deleted" to true,
                    "campaignStatus" to "stopped",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            if (ad.ownerMediaId.isNotBlank()) {
                runCatching {
                    db.collection("OwnerMedia").document(ad.ownerMediaId).update(
                        mapOf(
                            "deleted" to true,
                            "active" to false,
                            "deletedAt" to dateLabel.take(64),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }
            writeOwnerDeleteLog("ad_campaign", ad.id, ad.title, uid, email, "soft_deleted", dateLabel)
            writeAuditLog(uid, email, "delete_owner_ad", ad.id, ad.campaignStatus, "soft_deleted")
        }

    suspend fun recordAdEvent(adId: String, eventType: String, currentCount: Long) {
        if (adId.isBlank()) return
        val uid = auth.currentUser?.uid ?: return
        runCatching {
            val fieldName = when (eventType) {
                "impression" -> "impressions"
                "click" -> "clicks"
                "skip" -> "skipCount"
                else -> return
            }
            if (eventType == "impression" || eventType == "click") {
                db.collection("AdEvents").document().set(
                    mapOf(
                        "adId" to adId.take(128),
                        "userId" to uid,
                        "eventType" to eventType,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            db.collection("Ads").document(adId).update(
                mapOf(
                    fieldName to (currentCount.coerceAtLeast(0L) + 1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }
    }

    private suspend fun writeOwnerDeleteLog(
        targetType: String,
        targetId: String,
        fileName: String,
        actorUid: String,
        actorEmail: String,
        actionLabel: String,
        dateLabel: String,
    ) {
        val cleanType = targetType.takeIf { it in setOf("media", "ad_campaign", "promo_video", "image", "banner", "other") } ?: "media"
        db.collection("OwnerDeleteLogs").document().set(
            mapOf(
                "targetType" to cleanType,
                "targetId" to targetId.take(128),
                "fileName" to fileName.trim().take(200),
                "actorUid" to actorUid.take(128),
                "actorEmail" to actorEmail.ifBlank { SeedCatalog.OWNER_EMAIL }.take(160),
                "actionLabel" to actionLabel,
                "dateLabel" to dateLabel.take(64),
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }


    private suspend fun writeAuditLog(
        actorUid: String,
        actorEmail: String,
        action: String,
        target: String,
        previousValue: String,
        newValue: String,
    ) {
        db.collection("ControlAuditLog").document().set(
            mapOf(
                "actorUid" to actorUid.take(128),
                "actorEmail" to actorEmail.ifBlank { SeedCatalog.OWNER_EMAIL }.take(160),
                "action" to action.take(100),
                "target" to target.take(128),
                "previousValue" to previousValue.take(300),
                "newValue" to newValue.take(300),
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    // --- Internal Stolen-Video Copyright Claims ---

    fun observeMyCopyrightClaimsAsOriginal(uid: String): Flow<List<CopyrightClaimRecord>> =
        db.collection("CopyrightClaims")
            .whereEqualTo("originalUserId", uid)
            .snapshots()
            .map { it.toObjects(CopyrightClaimRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeMyCopyrightClaimsAsDuplicate(uid: String): Flow<List<CopyrightClaimRecord>> =
        db.collection("CopyrightClaims")
            .whereEqualTo("duplicateUserId", uid)
            .snapshots()
            .map { it.toObjects(CopyrightClaimRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeAllCopyrightClaims(): Flow<List<CopyrightClaimRecord>> =
        db.collection("CopyrightClaims")
            .snapshots()
            .map { snap ->
                snap.toObjects(CopyrightClaimRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    suspend fun submitCopyrightAppeal(claimId: String, appealMessage: String): Result<Unit> =
        runSafe(OperationType.UPDATE, "CopyrightClaims/$claimId") {
            requireUid()
            val cleanMsg = appealMessage.trim().take(600)
            require(cleanMsg.length >= 5) { "Please enter at least 5 characters explaining your appeal." }
            db.collection("CopyrightClaims").document(claimId).update(
                mapOf(
                    "appealMessage" to cleanMsg,
                    "appealSubmittedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }

    suspend fun resolveCopyrightClaim(
        claim: CopyrightClaimRecord,
        approveClaim: Boolean,
        ownerNote: String,
    ): Result<Unit> = runSafe(OperationType.UPDATE, "CopyrightClaims/${claim.id}") {
        val uid = requireUid()
        val email = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Only the verified Owner can resolve copyright claims." }
        val newClaimStatus = if (approveClaim) "approved" else "rejected"
        val cleanNote = ownerNote.trim().take(400)
        db.collection("CopyrightClaims").document(claim.id).update(
            mapOf(
                "status" to newClaimStatus,
                "ownerDecisionNote" to cleanNote,
                "reviewedByUid" to uid,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()

        // Approve claim -> duplicate stays blocked/removed; Reject claim -> duplicate becomes public (approved)
        if (claim.duplicateVideoId.isNotBlank()) {
            db.collection("Videos").document(claim.duplicateVideoId).update(
                mapOf(
                    "status" to if (approveClaim) "removed" else "approved",
                    "copyrightStatus" to if (approveClaim) "blocked" else "cleared",
                    "rejectionReason" to if (approveClaim) {
                        cleanNote.ifBlank { "Removed due to approved internal copyright claim." }
                    } else "",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }

        // Notify both creators
        val dupMsg = if (approveClaim) {
            "Copyright claim approved: your re-uploaded video was removed.${if (cleanNote.isNotBlank()) " Note: $cleanNote" else ""}"
        } else {
            "Copyright claim rejected: your video has been approved and is now public."
        }
        val origMsg = if (approveClaim) {
            "Your copyright claim against @${claim.duplicateCreatorUsername} was approved. The duplicate video remains blocked."
        } else {
            "Your copyright claim against @${claim.duplicateCreatorUsername} was rejected after Owner review."
        }
        runCatching {
            db.collection("Notifications").document().set(
                mapOf(
                    "userId" to claim.duplicateUserId.take(128),
                    "title" to if (approveClaim) "Copyright Claim Approved" else "Copyright Claim Rejected",
                    "message" to dupMsg.take(400),
                    "category" to "copyright_claim",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            db.collection("Notifications").document().set(
                mapOf(
                    "userId" to claim.originalUserId.take(128),
                    "title" to if (approveClaim) "Claim Approved — Duplicate Blocked" else "Claim Rejected After Review",
                    "message" to origMsg.take(400),
                    "category" to "copyright_claim",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }
        writeAuditLog(
            uid,
            email,
            if (approveClaim) "approve_copyright_claim" else "reject_copyright_claim",
            "CopyrightClaims/${claim.id}",
            claim.status,
            newClaimStatus,
        )
    }

    // --- App Update Notification System (Owner-controlled, readable by all signed-in users) ---

    fun observeAppUpdateConfig(): Flow<AppUpdateConfigRecord?> =
        db.collection("AppUpdateConfig").document("latest").snapshots()
            .map { it.toObject(AppUpdateConfigRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    suspend fun publishAppUpdate(
        versionCode: Long,
        versionName: String,
        updateMessage: String,
        downloadUrl: String,
        mandatory: Boolean,
        notifyAllUsers: Boolean,
        enabled: Boolean = true,
    ): Result<Int> {
        val uid = try { requireUid() } catch (e: Throwable) {
            if (e is CancellationException) throw e
            return Result.failure(e)
        }
        val email = auth.currentUser?.email.orEmpty()
        if (!isCurrentUserOwner()) {
            return Result.failure(SecurityException("Only the verified Owner can publish app updates."))
        }
        val cleanName = versionName.trim().take(40)
        val cleanMsg = updateMessage.trim().take(1000)
        val cleanUrl = downloadUrl.trim().take(600).ifEmpty { AppUpdateAndRoleHelper.DEFAULT_APK_DOWNLOAD_URL }
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Version name is required (for example 1.2.0)."))
        }
        if (versionCode < 0L) {
            return Result.failure(IllegalArgumentException("Version code must be 0 or greater."))
        }
        if (!AppUpdateAndRoleHelper.isValidDownloadUrl(cleanUrl)) {
            return Result.failure(IllegalArgumentException("Download URL must start with https:// or http://"))
        }
        return try {
            db.collection("AppUpdateConfig").document("latest").set(
                mapOf(
                    "latestVersionCode" to versionCode,
                    "latestVersionName" to cleanName,
                    "updateMessage" to cleanMsg,
                    "downloadUrl" to cleanUrl,
                    "mandatory" to mandatory,
                    "enabled" to enabled,
                    "updatedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            var notifiedCount = 0
            if (notifyAllUsers) {
                val usersSnap = db.collection("Users").get().await()
                val title = if (mandatory) "Required Update v$cleanName" else "New Update Available: v$cleanName"
                val body = cleanMsg.ifBlank {
                    if (mandatory) "Please update KABRAZO to v$cleanName to continue using the app."
                    else "A new version of KABRAZO (v$cleanName) is ready to install."
                }.take(400)
                val targetUids = usersSnap.documents.map { it.id }.filter { it.isNotBlank() }
                for (chunk in targetUids.chunked(200)) {
                    val batch = db.batch()
                    chunk.forEach { targetUid ->
                        val notifRef = db.collection("Notifications").document()
                        batch.set(
                            notifRef,
                            mapOf(
                                "userId" to targetUid.take(128),
                                "title" to title.take(120),
                                "message" to body,
                                "category" to "app_update",
                                "read" to false,
                                "createdAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    }
                    batch.commit().await()
                    notifiedCount += chunk.size
                }
            }

            writeAuditLog(
                uid,
                email,
                "publish_app_update",
                "AppUpdateConfig/latest",
                if (mandatory) "mandatory" else "optional",
                "v$cleanName ($versionCode) notified=$notifiedCount",
            )
            Result.success(notifiedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            handleFirestoreError(t, OperationType.WRITE, "AppUpdateConfig/latest")
            Result.failure(
                IllegalStateException(
                    com.example.ui.util.MediaPickerHelper.formatUploadThrowable(t, "Failed to publish app update."),
                    t,
                )
            )
        }
    }

    // --- Developer Permission System (Owner manages Developers by email or username) ---

    fun observeDevelopers(): Flow<List<DeveloperEntryRecord>> =
        db.collection("Developers").snapshots()
            .map { snap ->
                snap.toObjects(DeveloperEntryRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.email.ifBlank { it.username }.lowercase() }
            }

    fun observeMyDeveloperAccess(uid: String, email: String): Flow<DeveloperEntryRecord?> {
        val byUid = if (uid.isNotBlank()) {
            db.collection("Developers").whereEqualTo("userId", uid).snapshots()
                .map { snap ->
                    snap.toObjects(DeveloperEntryRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull { it.active }
                }
                .catch { emit(null) }
        } else flowOf(null)

        val cleanEmail = email.trim().lowercase()
        val byEmail = if (cleanEmail.isNotBlank()) {
            db.collection("Developers").whereEqualTo("email", cleanEmail).snapshots()
                .map { snap ->
                    snap.toObjects(DeveloperEntryRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull { it.active }
                }
                .catch { emit(null) }
        } else flowOf(null)

        return combine(byUid, byEmail) { u, e -> u ?: e }
    }

    suspend fun addDeveloperByEmailOrUsername(
        rawInput: String,
        label: String,
        allowMonetizationControl: Boolean,
        allowFeatureControls: Boolean = false,
    ): Result<DeveloperEntryRecord> {
        val ownerUid = try { requireUid() } catch (e: Throwable) {
            if (e is CancellationException) throw e
            return Result.failure(e)
        }
        val ownerEmail = auth.currentUser?.email.orEmpty()
        if (!isCurrentUserOwner()) {
            return Result.failure(SecurityException("Only the verified Owner can add Developers."))
        }
        val cleanInput = AppUpdateAndRoleHelper.normalizeDeveloperInput(rawInput)
        if (cleanInput.length < 3) {
            return Result.failure(IllegalArgumentException("Enter a valid email address or username."))
        }
        if (AppUpdateAndRoleHelper.isOwnerIdentifier(cleanInput)) {
            return Result.failure(IllegalArgumentException("Owner already has full control and cannot be added or downgraded as a Developer."))
        }
        return try {
            val looksLikeEmail = cleanInput.contains("@")
            val usersSnap = db.collection("Users").get().await()
            val matchedUser = usersSnap.documents.firstOrNull { doc ->
                val e = doc.getString("email").orEmpty().trim().lowercase()
                val u = doc.getString("username").orEmpty().trim().removePrefix("@").lowercase()
                if (looksLikeEmail) e == cleanInput else u == cleanInput
            }
            val foundUid = matchedUser?.id.orEmpty()
            val foundEmail = matchedUser?.getString("email").orEmpty().trim().lowercase()
                .ifBlank { if (looksLikeEmail) cleanInput else "" }
            val foundUsername = matchedUser?.getString("username").orEmpty().trim()
                .ifBlank { if (!looksLikeEmail) cleanInput else "" }

            if (AppUpdateAndRoleHelper.isOwnerIdentifier(foundEmail) || AppUpdateAndRoleHelper.isOwnerIdentifier(foundUsername)) {
                return Result.failure(IllegalArgumentException("Owner account cannot be changed to a Developer."))
            }

            val docId = if (foundUid.isNotBlank()) safeId(foundUid)
            else AppUpdateAndRoleHelper.sanitizeDocId(foundEmail.ifBlank { foundUsername })
            val cleanLabel = label.trim().ifBlank { "Developer" }.take(60)

            val payload = mapOf(
                "email" to foundEmail.take(160),
                "username" to foundUsername.take(60),
                "userId" to foundUid.take(128),
                "label" to cleanLabel,
                "allowMonetizationControl" to allowMonetizationControl,
                "allowFeatureControls" to allowFeatureControls,
                "active" to true,
                "grantedByUid" to ownerUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("Developers").document(docId).set(payload).await()

            // Mirror into admins/{uid} when UID is known so server-side rules grant Developer read access to reports/claims
            if (foundUid.isNotBlank()) {
                runCatching {
                    db.collection("admins").document(foundUid).set(
                        mapOf(
                            "adminUid" to foundUid,
                            "email" to foundEmail.take(160),
                            "label" to cleanLabel,
                            "grantedBy" to ownerUid,
                            "createdAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }

            writeAuditLog(
                ownerUid,
                ownerEmail,
                "grant_developer",
                "Developers/$docId",
                "none",
                "$foundEmail/$foundUsername monetization=$allowMonetizationControl",
            )
            Result.success(
                DeveloperEntryRecord(
                    id = docId,
                    email = foundEmail,
                    username = foundUsername,
                    userId = foundUid,
                    label = cleanLabel,
                    allowMonetizationControl = allowMonetizationControl,
                    allowFeatureControls = allowFeatureControls,
                    active = true,
                    grantedByUid = ownerUid,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            handleFirestoreError(t, OperationType.CREATE, "Developers")
            Result.failure(
                IllegalStateException(
                    com.example.ui.util.MediaPickerHelper.formatUploadThrowable(t, "Failed to add Developer."),
                    t,
                )
            )
        }
    }

    suspend fun updateDeveloperMonetizationPermission(
        dev: DeveloperEntryRecord,
        allowMonetizationControl: Boolean,
    ): Result<Unit> = runSafe(OperationType.UPDATE, "Developers/${dev.id}") {
        val ownerUid = requireUid()
        val ownerEmail = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Only the verified Owner can change Developer permissions." }
        require(!AppUpdateAndRoleHelper.isProtectedOwnerEntry(dev)) { "Owner permissions cannot be modified." }
        db.collection("Developers").document(dev.id).update(
            mapOf(
                "allowMonetizationControl" to allowMonetizationControl,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        writeAuditLog(
            ownerUid,
            ownerEmail,
            "developer_monetization_perm",
            "Developers/${dev.id}",
            dev.allowMonetizationControl.toString(),
            allowMonetizationControl.toString(),
        )
    }

    suspend fun removeDeveloper(dev: DeveloperEntryRecord): Result<Unit> =
        runSafe(OperationType.DELETE, "Developers/${dev.id}") {
            val ownerUid = requireUid()
            val ownerEmail = auth.currentUser?.email.orEmpty()
            check(isCurrentUserOwner()) { "Only the verified Owner can remove Developers." }
            require(!AppUpdateAndRoleHelper.isProtectedOwnerEntry(dev)) { "Owner cannot be removed." }
            db.collection("Developers").document(dev.id).delete().await()
            if (dev.userId.isNotBlank()) {
                runCatching {
                    db.collection("admins").document(dev.userId).delete().await()
                }
            }
            writeAuditLog(
                ownerUid,
                ownerEmail,
                "revoke_developer",
                "Developers/${dev.id}",
                dev.email.ifBlank { dev.username },
                "removed",
            )
        }

    suspend fun updateDeveloperFeaturePermission(
        dev: DeveloperEntryRecord,
        allowFeatureControls: Boolean,
    ): Result<Unit> = runSafe(OperationType.UPDATE, "Developers/${dev.id}") {
        val ownerUid = requireUid()
        val ownerEmail = auth.currentUser?.email.orEmpty()
        check(isCurrentUserOwner()) { "Only the verified Owner can change Developer permissions." }
        require(!AppUpdateAndRoleHelper.isProtectedOwnerEntry(dev)) { "Owner permissions cannot be modified." }
        db.collection("Developers").document(dev.id).update(
            mapOf(
                "allowFeatureControls" to allowFeatureControls,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        writeAuditLog(
            ownerUid,
            ownerEmail,
            "developer_feature_perm",
            "Developers/${dev.id}",
            dev.allowFeatureControls.toString(),
            allowFeatureControls.toString(),
        )
    }

    suspend fun saveMonetizationSwitchAsDeveloper(enabled: Boolean): Result<Unit> =
        runSafe(OperationType.UPDATE, "OwnerSettings/master") {
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            db.collection("OwnerSettings").document("master").update(
                mapOf(
                    "monetizationEnabled" to enabled,
                    "monetizationStatus" to if (enabled) "on" else "off",
                    "updatedBy" to email.ifBlank { uid }.take(80),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }

    suspend fun saveMonetizationFieldAsDeveloper(fieldKey: String, enabled: Boolean): Result<Unit> =
        runSafe(OperationType.UPDATE, "OwnerSettings/master") {
            val allowed = setOf("monetizationEnabled", "advertisementsEnabled", "creatorPaymentsEnabled")
            require(fieldKey in allowed) { "Unsupported monetization control key: $fieldKey" }
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            val updates = mutableMapOf<String, Any>(
                fieldKey to enabled,
                "updatedBy" to email.ifBlank { uid }.take(80),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (fieldKey == "monetizationEnabled") {
                updates["monetizationStatus"] = if (enabled) "on" else "off"
            }
            db.collection("OwnerSettings").document("master").update(updates).await()
        }

    suspend fun saveFeatureToggleAsDeveloper(fieldKey: String, enabled: Boolean): Result<Unit> =
        runSafe(OperationType.UPDATE, "OwnerSettings/master") {
            val allowed = setOf(
                "musicLibraryEnabled",
                "videoUploadsEnabled",
                "commentsEnabled",
                "likesEnabled",
                "sharingEnabled",
                "notificationsEnabled",
                "appUpdatesEnabled",
                "downloadsEnabled",
                "spellCheckEnabled",
                "creatorCenterEnabled",
                "copyrightCheckEnabled",
                "safeSearchEnabled",
            )
            require(fieldKey in allowed) { "Unsupported feature control key: $fieldKey" }
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            db.collection("OwnerSettings").document("master").update(
                mapOf(
                    fieldKey to enabled,
                    "updatedBy" to email.ifBlank { uid }.take(80),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }

    private suspend inline fun runSafe(
        op: OperationType,
        path: String,
        block: () -> Unit,
    ): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        handleFirestoreError(t, op, path)
        Result.failure(
            IllegalStateException(
                com.example.ui.util.MediaPickerHelper.formatUploadThrowable(t, "Operation failed."),
                t,
            )
        )
    }
}

fun <T> Flow<T>.unwrapFirestoreUiState(fallbackMessage: String): Flow<UiState<T>> =
    map<T, UiState<T>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(UiState.Error(friendlyErrorMessage(firestoreError ?: error, fallbackMessage)))
        }

internal fun isPermissionDeniedError(t: Throwable?): Boolean {
    var cur: Throwable? = t
    while (cur != null) {
        if (cur is FirebaseFirestoreException &&
            cur.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        ) {
            return true
        }
        val msg = cur.message.orEmpty()
        if (msg.contains("PERMISSION_DENIED", ignoreCase = true) ||
            msg.contains("Missing or insufficient permissions", ignoreCase = true)
        ) {
            return true
        }
        cur = cur.cause
    }
    return false
}

/**
 * Attempts to write a video document with optional audio clip fields.
 * If the deployed Firestore rules reject the document with PERMISSION_DENIED,
 * automatically retries once with [basePayload] (without clip fields) so upload never fails because of them.
 * Returns true if saved with clip fields, false if saved via fallback without clip fields.
 */
internal suspend fun writeVideoWithClipFallback(
    fullPayload: Map<String, Any>,
    basePayload: Map<String, Any>,
    writePayload: suspend (Map<String, Any>) -> Unit,
): Boolean {
    return try {
        writePayload(fullPayload)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        if (!isPermissionDeniedError(t)) throw t
        runCatching {
            Log.w(
                "VideoUpload",
                "Step 5 PERMISSION_DENIED with clip fields; retrying without musicClipStartSec/musicClipDurationSec",
            )
        }
        writePayload(basePayload)
        false
    }
}
