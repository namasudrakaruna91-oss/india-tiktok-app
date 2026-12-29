package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

// 1. Users
@Keep
@IgnoreExtraProperties
data class UserRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val username: String = "",
    val displayName: String = "",
    val role: String = "user",
    val accountStatus: String = "active",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// 2. Profiles
@Keep
@IgnoreExtraProperties
data class ProfileRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarUrl: String = "",
    val languageCode: String = "en-IN",
    val verified: Boolean = false,
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val likesCount: Long = 0L,
    val videosCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// 3. Videos
@Keep
@IgnoreExtraProperties
data class VideoRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val creatorUsername: String = "",
    val creatorDisplayName: String = "",
    val caption: String = "",
    val videoUrl: String = "",
    val secure_url: String = "",
    val public_id: String = "",
    val thumbnailUrl: String = "",
    val storagePath: String = "",
    val storageSynced: Boolean = false,
    val mediaType: String = "video", // video or photo
    val musicId: String = "",
    val songTitle: String = "",
    val singerName: String = "",
    val musicPreviewUrl: String = "",
    val musicClipStartSec: Long = 0L,
    val musicClipDurationSec: Long = 0L,
    val musicVolumePct: Int = 100,
    val originalAudioVolumePct: Int = 100,
    val posterKey: String = "mumbai",
    val languageCode: String = "en-IN",
    val category: String = "Entertainment",
    val hashtags: List<String> = emptyList(),
    val status: String = "pending",
    val rejectionReason: String = "",
    val downloadAllowed: Boolean = true,
    val durationSec: Long = 120L,
    val viewsCount: Long = 0L,
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val savesCount: Long = 0L,
    val sharesCount: Long = 0L,
    val licenseVerified: Boolean = false,
    val frameHashes: List<String> = emptyList(),
    val audioHash: String = "",
    val copyrightStatus: String = "clear", // clear, under_review, blocked, cleared
    val copyrightClaimId: String = "",
    val copyrightOriginalVideoId: String = "",
    val copyrightOriginalUserId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// 3a. CopyrightClaims (Internal stolen-video re-upload review only; NO song-only claims)
@Keep
@IgnoreExtraProperties
data class CopyrightClaimRecord(
    @DocumentId val id: String = "",
    val originalVideoId: String = "",
    val originalUserId: String = "",
    val originalCreatorUsername: String = "",
    val originalCaption: String = "",
    val originalDurationSec: Long = 0L,
    val duplicateVideoId: String = "",
    val duplicateUserId: String = "",
    val duplicateCreatorUsername: String = "",
    val duplicateCaption: String = "",
    val duplicateDurationSec: Long = 0L,
    val frameSimilarityPct: Long = 0L,
    val audioMatched: Boolean = false,
    val durationMatched: Boolean = false,
    val status: String = "under_review", // under_review, approved, rejected
    val appealMessage: String = "",
    @ServerTimestamp val appealSubmittedAt: Timestamp? = null,
    val ownerDecisionNote: String = "",
    val reviewedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// 3b. MusicTracks (Owner-managed authorized/licensed music library; starts empty — no fake songs)
@Keep
@IgnoreExtraProperties
data class MusicTrackRecord(
    @DocumentId val id: String = "",
    val title: String = "",
    val singer: String = "",
    val album: String = "",
    val languageCode: String = "en-IN",
    val languageName: String = "English (India)",
    val category: String = "General",
    val durationSec: Long = 0L,
    val clipStartSec: Long = 0L,
    val clipDurationSec: Long = 0L,
    val musicVolumePct: Int = 100,
    val originalAudioVolumePct: Int = 100,
    val audioUrl: String = "",
    val audioStoragePath: String = "",
    val coverUrl: String = "",
    val coverStoragePath: String = "",
    val licenseNote: String = "",
    val copyrightConfirmed: Boolean = false,
    val storageSynced: Boolean = false,
    val active: Boolean = true,
    val usageCount: Long = 0L,
    val addedByUid: String = "",
    val addedByEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// 4. Hashtags
@Keep
@IgnoreExtraProperties
data class HashtagRecord(
    @DocumentId val id: String = "",
    val tag: String = "",
    val videosCount: Long = 0L,
    val viewsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 5. VideoHashtags
@Keep
@IgnoreExtraProperties
data class VideoHashtagRecord(
    @DocumentId val id: String = "",
    val videoId: String = "",
    val tag: String = "",
    val userId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 6. Likes
@Keep
@IgnoreExtraProperties
data class LikeRecord(
    @DocumentId val id: String = "",
    val videoId: String = "",
    val userId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 7. Saves
@Keep
@IgnoreExtraProperties
data class SaveRecord(
    @DocumentId val id: String = "",
    val videoId: String = "",
    val userId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 8. Comments
@Keep
@IgnoreExtraProperties
data class CommentRecord(
    @DocumentId val id: String = "",
    val videoId: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val parentCommentId: String = "",
    val body: String = "",
    val likesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// 9. CommentLikes
@Keep
@IgnoreExtraProperties
data class CommentLikeRecord(
    @DocumentId val id: String = "",
    val commentId: String = "",
    val userId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 10. Follows
@Keep
@IgnoreExtraProperties
data class FollowRecord(
    @DocumentId val id: String = "",
    val followerId: String = "",
    val followingId: String = "",
    val followingUsername: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 11. Blocks
@Keep
@IgnoreExtraProperties
data class BlockRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val blockedUserId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 12. Reports
@Keep
@IgnoreExtraProperties
data class ReportRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val targetType: String = "video",
    val targetId: String = "",
    val reason: String = "",
    val status: String = "open",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 13. Notifications
@Keep
@IgnoreExtraProperties
data class NotificationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val message: String = "",
    val category: String = "system",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 14. Languages
@Keep
@IgnoreExtraProperties
data class LanguageRecord(
    @DocumentId val id: String = "",
    val code: String = "",
    val name: String = "",
    val nativeName: String = "",
    val enabled: Boolean = true,
    val scheduled: Boolean = false,
    val spellCheckAvailable: Boolean = true,
    val sortOrder: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// 15. SearchHistory
@Keep
@IgnoreExtraProperties
data class SearchHistoryRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val query: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 16. Ads
@Keep
@IgnoreExtraProperties
data class AdRecord(
    @DocumentId val id: String = "",
    val advertiserId: String = "",
    val title: String = "",
    val headline: String = "",
    val targetUrl: String = "",
    val budgetInr: Double = 0.0,
    val status: String = "pending",
    val rejectionReason: String = "",
    val impressions: Long = 0L,
    val clicks: Long = 0L,
    val campaignStatus: String = "pending", // pending, active, paused, completed, stopped, rejected
    val skipCount: Long = 0L,
    val startDate: String = "",
    val endDate: String = "",
    val dailyLimit: Long = 0L,
    val totalLimit: Long = 0L,
    val mediaUrl: String = "",
    val mediaType: String = "", // video or image
    val thumbnailUrl: String = "",
    val publicId: String = "",
    val ownerMediaId: String = "",
    val deleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// 17. AdEvents
@Keep
@IgnoreExtraProperties
data class AdEventRecord(
    @DocumentId val id: String = "",
    val adId: String = "",
    val userId: String = "",
    val eventType: String = "impression",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 18. FeatureFlags
@Keep
@IgnoreExtraProperties
data class FeatureFlagRecord(
    @DocumentId val id: String = "",
    val key: String = "",
    val label: String = "",
    val description: String = "",
    val enabled: Boolean = false,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// 19. PlatformSettings
@Keep
@IgnoreExtraProperties
data class PlatformSettingRecord(
    @DocumentId val id: String = "",
    val key: String = "",
    val value: String = "",
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// 20. AppReleases
@Keep
@IgnoreExtraProperties
data class AppReleaseRecord(
    @DocumentId val id: String = "",
    val versionName: String = "",
    val channel: String = "production",
    val notes: String = "",
    val status: String = "published",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 21. CreatorEarnings
@Keep
@IgnoreExtraProperties
data class CreatorEarningsRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val period: String = "",
    val amountInr: Double = 0.0,
    val source: String = "gifts",
    val status: String = "pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 22. Withdrawals
@Keep
@IgnoreExtraProperties
data class WithdrawalRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val amountInr: Double = 0.0,
    val status: String = "pending",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// 23. ControlAuditLog
@Keep
@IgnoreExtraProperties
data class ControlAuditLogRecord(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val target: String = "",
    val previousValue: String = "",
    val newValue: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 24. MonetizationApplications
@Keep
@IgnoreExtraProperties
data class MonetizationApplicationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val reason: String = "",
    val status: String = "pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// 25. CreatorGifts
@Keep
@IgnoreExtraProperties
data class CreatorGiftRecord(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val creatorId: String = "",
    val giftName: String = "",
    val valueInr: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 26. FraudFlags
@Keep
@IgnoreExtraProperties
data class FraudFlagRecord(
    @DocumentId val id: String = "",
    val targetUserId: String = "",
    val reason: String = "",
    val severity: String = "low",
    val resolved: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 27. CreatorPayoutDetails
@Keep
@IgnoreExtraProperties
data class CreatorPayoutDetailsRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accountHolderName: String = "",
    val payoutMethod: String = "UPI",
    val maskedReference: String = "",
    val verified: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// 28. MonetizationActivity
@Keep
@IgnoreExtraProperties
data class MonetizationActivityRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val summary: String = "",
    val amountInr: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 29. Advertisers
@Keep
@IgnoreExtraProperties
data class AdvertiserRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessName: String = "",
    val contactEmail: String = "",
    val status: String = "pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 30. AdPayments
@Keep
@IgnoreExtraProperties
data class AdPaymentRecord(
    @DocumentId val id: String = "",
    val advertiserId: String = "",
    val adId: String = "",
    val amountInr: Double = 0.0,
    val status: String = "recorded",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 31. AdRenewalRequests
@Keep
@IgnoreExtraProperties
data class AdRenewalRequestRecord(
    @DocumentId val id: String = "",
    val advertiserId: String = "",
    val adId: String = "",
    val additionalBudgetInr: Double = 0.0,
    val status: String = "pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 32. AppDownloads
@Keep
@IgnoreExtraProperties
data class AppDownloadRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val platform: String = "android",
    val versionName: String = "1.0.0",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 33. MonetizationMilestones
@Keep
@IgnoreExtraProperties
data class MonetizationMilestoneRecord(
    @DocumentId val id: String = "",
    val title: String = "",
    val targetFollowers: Long = 0L,
    val targetViews: Long = 0L,
    val rewardLabel: String = "",
    val sortOrder: Long = 0L,
)

// 34. AppVersions
@Keep
@IgnoreExtraProperties
data class AppVersionRecord(
    @DocumentId val id: String = "",
    val versionCode: Long = 1L,
    val versionName: String = "1.0.0",
    val minSupported: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// 35. ProblemReports
@Keep
@IgnoreExtraProperties
data class ProblemReportRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subject: String = "",
    val description: String = "",
    val status: String = "open",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// --- Phase 1 Owner-Only System Collections ---

// OwnerLicenses (Owner-only; never stores raw passwords or private keys)
@Keep
@IgnoreExtraProperties
data class OwnerLicenseRecord(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerEmail: String = "",
    val ownerUsername: String = "",
    val licenseRefMasked: String = "",
    val status: String = "active",
    val note: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// OwnerSettings (Owner-only master switches — ALL OFF by default)
@Keep
@IgnoreExtraProperties
data class OwnerControlConfigRecord(
    @DocumentId val id: String = "",
    val monetizationEnabled: Boolean = false,
    val monetizationStatus: String = "off", // off, on, paused
    val automaticMonetizationEnabled: Boolean = false,
    val automaticCampaignActivationEnabled: Boolean = false,
    val monetizationTargetAmountInr: Double = 0.0,
    val monetizationViewsTarget: Long = 0L,
    val monetizationAutoRuleEnabled: Boolean = false,
    val monetizationStartDate: String = "",
    val monetizationStartTime: String = "",
    val monetizationStopDate: String = "",
    val monetizationStopTime: String = "",
    val advertisementsEnabled: Boolean = false,
    val creatorPaymentsEnabled: Boolean = false,
    val automaticPaymentsEnabled: Boolean = false,
    val adSchedulingEnabled: Boolean = false,
    val adPlaybackEnabled: Boolean = false,
    val adDurationSec: Long = 15L,
    val adSkipEnabled: Boolean = true,
    val adSkipAfterSec: Long = 3L,
    val adScheduleStatus: String = "stopped", // active, paused, stopped
    val adScheduleDays: Long = 0L,
    val adScheduleMonths: Long = 0L,
    val adScheduleYears: Long = 0L,
    val adStartDate: String = "",
    val adEndDate: String = "",
    val adStartTime: String = "",
    val adEndTime: String = "",
    val adDailyCampaignLimit: Long = 0L,
    val adTotalCampaignLimit: Long = 0L,
    // Complete Owner ON/OFF Feature Controls (safe defaults: Ads/Monetization/Payments/CreatorCenter OFF; existing core features ON)
    val musicLibraryEnabled: Boolean = true,
    val videoUploadsEnabled: Boolean = true,
    val commentsEnabled: Boolean = true,
    val likesEnabled: Boolean = true,
    val sharingEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val appUpdatesEnabled: Boolean = true,
    val downloadsEnabled: Boolean = true,
    val spellCheckEnabled: Boolean = true,
    val creatorCenterEnabled: Boolean = false,
    val copyrightCheckEnabled: Boolean = true,
    val safeSearchEnabled: Boolean = true,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// OwnerPayments (Owner-only payment ledger — ₹0 to ₹50,000 cap; records only, no auto-transfer)
@Keep
@IgnoreExtraProperties
data class OwnerPaymentRecord(
    @DocumentId val id: String = "",
    val creatorUid: String = "",
    val creatorUsername: String = "",
    val stage: String = "first", // first, second, third, custom
    val amountInr: Double = 0.0,
    val status: String = "pending", // pending, approved, rejected, scheduled, held
    val scheduledFor: String = "",
    val note: String = "",
    val approvedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// Trusted admins registry (Owner-only create/update/delete)
@Keep
@IgnoreExtraProperties
data class AdminEntryRecord(
    @DocumentId val id: String = "",
    val adminUid: String = "",
    val email: String = "",
    val label: String = "",
    val grantedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// OwnerMedia (Owner-only ad videos, promo videos, images, banners — metadata & local preview URI)
@Keep
@IgnoreExtraProperties
data class OwnerMediaRecord(
    @DocumentId val id: String = "",
    val fileName: String = "",
    val mediaType: String = "ad_video", // ad_video, promo_video, image, banner, other
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val localUriHint: String = "",
    val remoteUrl: String = "",
    val storagePath: String = "",
    val storageSynced: Boolean = false,
    val title: String = "",
    val description: String = "",
    val active: Boolean = false,
    val deleted: Boolean = false,
    val deletedAt: String = "",
    val uploadedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// OwnerDeleteLogs (Immutable Owner-only soft-delete / recovery / permanent delete audit trail)
@Keep
@IgnoreExtraProperties
data class OwnerDeleteLogRecord(
    @DocumentId val id: String = "",
    val targetType: String = "media", // media, ad_campaign, promo_video, image, banner
    val targetId: String = "",
    val fileName: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val actionLabel: String = "soft_deleted", // soft_deleted, restored, permanently_deleted
    val dateLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// AppUpdateConfig (Latest app update metadata managed by Owner; readable by all signed-in users)
@Keep
@IgnoreExtraProperties
data class AppUpdateConfigRecord(
    @DocumentId val id: String = "latest",
    val latestVersionCode: Long = 1L,
    val latestVersionName: String = "1.0.0",
    val updateMessage: String = "",
    val downloadUrl: String = "https://github.com/namasudrakaruna91-oss/india-tiktok-app/releases/latest/download/KABRAZO.apk",
    val mandatory: Boolean = false,
    val enabled: Boolean = true,
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

// Developers (Developer permission registry managed strictly by Owner)
@Keep
@IgnoreExtraProperties
data class DeveloperEntryRecord(
    @DocumentId val id: String = "",
    val email: String = "",
    val username: String = "",
    val userId: String = "",
    val label: String = "Developer",
    val allowMonetizationControl: Boolean = false,
    val allowFeatureControls: Boolean = false,
    val active: Boolean = true,
    val grantedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
