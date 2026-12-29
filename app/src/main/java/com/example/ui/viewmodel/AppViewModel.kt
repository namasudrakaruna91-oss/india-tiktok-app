package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import com.example.data.AdEventRecord
import com.example.data.AdRecord
import com.example.data.AdminEntryRecord
import com.example.data.AppDownloadRecord
import com.example.data.AppReleaseRecord
import com.example.data.AppUpdateConfigRecord
import com.example.data.CommentRecord
import com.example.data.ControlAuditLogRecord
import com.example.data.CopyrightClaimRecord
import com.example.data.DeveloperEntryRecord
import com.example.data.FeatureFlagRecord
import com.example.data.FollowRecord
import com.example.data.FraudFlagRecord
import com.example.data.HashtagRecord
import com.example.data.IndiaTikTokRepository
import com.example.data.LanguageRecord
import com.example.data.MonetizationApplicationRecord
import com.example.data.MonetizationMilestoneRecord
import com.example.data.OnlineMusicSearchCoordinator
import com.example.data.MusicSearchUiState
import com.example.data.MusicTrackRecord
import com.example.data.NotificationRecord
import com.example.data.OwnerControlConfigRecord
import com.example.data.OwnerDeleteLogRecord
import com.example.data.OwnerLicenseRecord
import com.example.data.OwnerMediaRecord
import com.example.data.OwnerPaymentRecord
import com.example.data.OwnerSystemPolicies
import com.example.data.PreferencesManager
import com.example.data.ProblemReportRecord
import com.example.data.ProfileRecord
import com.example.data.ReportRecord
import com.example.data.SearchHistoryRecord
import com.example.data.SeedCatalog
import com.example.data.LastUploadLogRecord
import com.example.data.UiState
import com.example.data.UploadCrashLogStore
import com.example.data.UploadStepLog
import com.example.data.UploadStepStatus
import com.example.data.UserRecord
import com.example.data.VideoRecord
import com.example.data.WithdrawalRecord
import com.example.data.extractUploadErrorCode
import com.example.data.unwrapFirestoreUiState
import com.example.auth.refreshEmailVerificationStatus
import com.example.auth.sendFirebaseEmailVerification
import com.example.ui.util.AppSafetyAndLanguageHelper
import com.example.ui.util.AppUpdateAndRoleHelper
import com.example.ui.util.FeedAndSocialHelpers
import com.example.ui.util.MediaPickerHelper
import com.example.ui.util.PaginatedFeedSlice
import com.example.ui.util.VideoPlaybackTelemetry
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MusicLibrarySnapshot(
    val tracks: List<MusicTrackRecord> = SeedCatalog.defaultFallbackMusicTracks,
    val errorMessage: String? = null,
    val usingFallback: Boolean = true,
    val isLoading: Boolean = false,
)

fun formatMusicLoadError(error: Throwable): String {
    val fsErr = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    return if (fsErr != null) {
        val detail = fsErr.localizedMessage?.takeIf { it.isNotBlank() } ?: fsErr.message.orEmpty()
        "MusicTracks error (${fsErr.code}): ${detail.ifBlank { "Unable to read MusicTracks from Firestore." }}"
    } else {
        "MusicTracks error (${error::class.java.simpleName}): ${error.localizedMessage?.takeIf { it.isNotBlank() } ?: "Unable to load music library."}"
    }
}

sealed interface UploadState {
    data object Idle : UploadState
    data class Uploading(
        val progress: Float? = null,
        val stage: String = "Preparing upload…",
        val bytesTransferred: Long = 0L,
        val totalBytes: Long = 0L,
    ) : UploadState
    data class Success(
        val videoId: String,
        val storageSynced: Boolean = false,
        val storageNote: String = "",
        val copyrightFlagged: Boolean = false,
        val copyrightMessage: String = "",
        val copyrightClaimId: String = "",
        val status: String = "pending",
    ) : UploadState
    data class Error(
        val message: String,
        val stepNumber: Int? = null,
        val errorCode: String = "",
    ) : UploadState
}

/**
 * Navigation gate: the Upload screen may navigate to Home ONLY when ALL 5 steps succeeded
 * (authenticated, file read, Storage upload completed, real progress reached 100%, and
 * Firestore document created with a non-blank ID) with zero errors or copyright holds.
 */
fun canNavigateHomeAfterUpload(
    state: UploadState,
    stepLog: UploadStepLog,
): Boolean =
    state is UploadState.Success &&
        state.storageSynced &&
        !state.copyrightFlagged &&
        state.videoId.isNotBlank() &&
        stepLog.failedStep == null &&
        stepLog.step5FirestoreDoc.status == UploadStepStatus.PASS

private data class PendingUploadRequest(
    val caption: String,
    val languageCode: String,
    val category: String,
    val hashtags: String,
    val posterKey: String,
    val downloadAllowed: Boolean,
    val videoUriHint: String,
    val mediaType: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationSec: Long,
    val musicId: String,
    val songTitle: String,
    val singerName: String,
    val musicPreviewUrl: String,
    val musicClipStartSec: Long,
    val musicClipDurationSec: Long,
    val musicVolumePct: Int,
    val originalAudioVolumePct: Int,
    val fileName: String,
    val appContext: Context?,
)

class AppViewModel(
    private val repository: IndiaTikTokRepository,
    private val preferences: PreferencesManager,
    val currentUserId: String,
    val currentUserEmail: String,
    val currentUserDisplayName: String,
    val isVerifiedOwner: Boolean,
) : ViewModel() {

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _activeVideoId = MutableStateFlow("")
    private var commentsJob: Job? = null
    private val _comments = MutableStateFlow<List<CommentRecord>>(emptyList())
    val activeComments: StateFlow<List<CommentRecord>> = _comments.asStateFlow()

    private val _activeConnectionsUid = MutableStateFlow("")
    private var creatorFollowersJob: Job? = null
    private var creatorFollowingJob: Job? = null
    private val _activeCreatorFollowers = MutableStateFlow<List<FollowRecord>>(emptyList())
    val activeCreatorFollowers: StateFlow<List<FollowRecord>> = _activeCreatorFollowers.asStateFlow()
    private val _activeCreatorFollowing = MutableStateFlow<List<FollowRecord>>(emptyList())
    val activeCreatorFollowing: StateFlow<List<FollowRecord>> = _activeCreatorFollowing.asStateFlow()

    private val _feedPageCount = MutableStateFlow(1)
    private val inFlightLikes = mutableSetOf<String>()
    private val inFlightSaves = mutableSetOf<String>()
    private val inFlightFollows = mutableSetOf<String>()
    private val inFlightCommentLikes = mutableSetOf<String>()

    private val _uploadState = MutableStateFlow<UploadState>(UploadState.Idle)
    val uploadState: StateFlow<UploadState> = _uploadState.asStateFlow()

    private val _uploadStepLog = MutableStateFlow(UploadStepLog.initialForAuth(currentUserId))
    val uploadStepLog: StateFlow<UploadStepLog> = _uploadStepLog.asStateFlow()

    private var lastUploadRequest: PendingUploadRequest? = null

    val lastPersistedUploadLog: StateFlow<LastUploadLogRecord> = UploadCrashLogStore.lastRecord

    fun clearLastUploadLog(context: Context? = null) {
        UploadCrashLogStore.clear(context)
    }

    private fun uploadStepTitle(stepNumber: Int): String = when (stepNumber) {
        1 -> "User logged in?"
        2 -> "Video file read?"
        3 -> "Storage upload started?"
        4 -> "Upload progress %"
        5 -> "Firestore document created?"
        else -> "Upload step $stepNumber"
    }

    private val _videoTelemetry = MutableStateFlow(VideoPlaybackTelemetry())
    val videoTelemetry: StateFlow<VideoPlaybackTelemetry> = _videoTelemetry.asStateFlow()

    private val _touchEventsCount = MutableStateFlow(0)
    val touchEventsCount: StateFlow<Int> = _touchEventsCount.asStateFlow()

    private val _isEmailVerified = MutableStateFlow(
        runCatching { com.google.firebase.Firebase.auth.currentUser?.isEmailVerified == true }.getOrDefault(false)
    )
    val isEmailVerified: StateFlow<Boolean> = _isEmailVerified.asStateFlow()

    private val _emailVerifyBusy = MutableStateFlow(false)
    val emailVerifyBusy: StateFlow<Boolean> = _emailVerifyBusy.asStateFlow()

    val devTasksJson: StateFlow<String> = preferences.devTasksJson
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "")

    val devDraftScript: StateFlow<String> = preferences.devDraftScript
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "")

    val soundEnabled: StateFlow<Boolean> = preferences.soundEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val autoScrollEnabled: StateFlow<Boolean> = preferences.autoScrollEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val selectedLanguage: StateFlow<String> = preferences.selectedLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SeedCatalog.DEFAULT_LOCALE)

    val currentUser: StateFlow<UiState<UserRecord?>> = repository.observeCurrentUser(currentUserId)
        .unwrapFirestoreUiState("Failed to load account")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val approvedVideosRemote: StateFlow<UiState<List<VideoRecord>>> =
        repository.observeApprovedVideos()
            .unwrapFirestoreUiState("Failed to load feed")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _locallyFlaggedAdultIds = MutableStateFlow<Set<String>>(emptySet())
    private val viewedVideoIdsThisSession: MutableSet<String> = java.util.Collections.synchronizedSet(mutableSetOf())
    private val _viewedBaselineCounts = MutableStateFlow<Map<String, Long>>(emptyMap())
    private val _optimisticLikedOverrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val _optimisticLikeCounts = MutableStateFlow<Map<String, Pair<Boolean, Long>>>(emptyMap())
    private val _optimisticCommentDeltas = MutableStateFlow<Map<String, Pair<Long, Long>>>(emptyMap())
    private val _serverLikedVideoIds = MutableStateFlow<Set<String>?>(null)
    private val _serverEngagementCounts = MutableStateFlow<Map<String, com.example.ui.util.VideoEngagementSnapshot>>(emptyMap())

    private val _profileVideosRefreshTrigger = MutableStateFlow(0)
    private val _recentlyUploadedVideos = MutableStateFlow<List<VideoRecord>>(emptyList())

    fun refreshProfileVideos() {
        _profileVideosRefreshTrigger.value = _profileVideosRefreshTrigger.value + 1
    }

    fun refreshFeedEngagement(videoIds: List<String> = emptyList()) {
        val targetIds = (videoIds.ifEmpty { feedVideos.value.map { it.id } })
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("preview_") }
            .distinct()
        viewModelScope.launch {
            repository.fetchMyLikesFromServer(currentUserId)
                .onSuccess { serverLikes ->
                    _serverLikedVideoIds.value = serverLikes
                }
            if (targetIds.isNotEmpty()) {
                repository.fetchVideoEngagementFromServer(targetIds)
                    .onSuccess { fetched ->
                        if (fetched.isNotEmpty()) {
                            _serverEngagementCounts.value = _serverEngagementCounts.value + fetched
                            // Clear optimistic overrides for videos now confirmed by server
                            val confirmedKeys = fetched.keys
                            _optimisticLikeCounts.value = _optimisticLikeCounts.value.filterKeys { it !in confirmedKeys || it in inFlightLikes }
                            _optimisticLikedOverrides.value = _optimisticLikedOverrides.value.filterKeys { it !in confirmedKeys || it in inFlightLikes }
                        }
                    }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val myVideos: StateFlow<UiState<List<VideoRecord>>> =
        combine(
            _profileVideosRefreshTrigger.flatMapLatest { repository.observeMyVideos(currentUserId) }
                .unwrapFirestoreUiState("Failed to load your videos"),
            _recentlyUploadedVideos,
            _viewedBaselineCounts,
            _optimisticLikeCounts,
            _optimisticCommentDeltas,
        ) { state, recentUploads, viewBaselines, likeCounts, commentDeltas ->
            val withRecent = when (state) {
                is UiState.Success -> UiState.Success(
                    FeedAndSocialHelpers.mergeWithRecentUploads(state.data, recentUploads)
                )
                is UiState.Loading -> if (recentUploads.isNotEmpty()) UiState.Success(recentUploads) else state
                is UiState.Error -> if (recentUploads.isNotEmpty()) UiState.Success(recentUploads) else state
            }
            if (withRecent is UiState.Success) {
                val withViews = FeedAndSocialHelpers.applySessionViewBoost(withRecent.data, viewBaselines)
                val withLikes = FeedAndSocialHelpers.applySessionLikeCounts(withViews, likeCounts)
                UiState.Success(FeedAndSocialHelpers.applySessionCommentDeltas(withLikes, commentDeltas))
            } else {
                withRecent
            }
        }.combine(_serverEngagementCounts) { state, serverCounts ->
            if (state is UiState.Success) {
                UiState.Success(
                    FeedAndSocialHelpers.applyServerEngagementCounts(
                        videos = state.data,
                        likedVideoIds = _serverLikedVideoIds.value.orEmpty(),
                        serverCounts = serverCounts,
                    )
                )
            } else state
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val myVideosForFeed: Flow<List<VideoRecord>> =
        myVideos.map { state -> (state as? UiState.Success)?.data.orEmpty() }

    val feedVideos: StateFlow<List<VideoRecord>> = combine(
        approvedVideosRemote,
        myVideosForFeed,
        _locallyFlaggedAdultIds,
        _viewedBaselineCounts,
        _optimisticLikeCounts,
    ) { state, ownVideos, flaggedIds, viewBaselines, likeCounts ->
        val approvedRaw = when (state) {
            is UiState.Loading -> {
                android.util.Log.d("KabrazoFeed", "feedVideos: loading approved videos (own=${ownVideos.size})")
                emptyList()
            }
            is UiState.Error -> {
                android.util.Log.w("KabrazoFeed", "feedVideos: Firestore error=${state.message} (showing own=${ownVideos.size})")
                emptyList()
            }
            is UiState.Success -> state.data
        }
        val merged = FeedAndSocialHelpers.mergeForYouFeed(
            approvedVideos = approvedRaw,
            myVideos = ownVideos,
            currentUserId = currentUserId,
            flaggedAdultIds = flaggedIds,
        )
        android.util.Log.d(
            "KabrazoFeed",
            "feedVideos summary: approvedRaw=${approvedRaw.size}, own=${ownVideos.size}, final=${merged.size}, ids=${merged.map { it.id }}",
        )
        val withViews = FeedAndSocialHelpers.applySessionViewBoost(merged, viewBaselines)
        withViews
    }.combine(_serverEngagementCounts) { videos, serverCounts ->
        FeedAndSocialHelpers.applyServerEngagementCounts(
            videos = videos,
            likedVideoIds = _serverLikedVideoIds.value.orEmpty() + _optimisticLikedOverrides.value.filterValues { it }.keys,
            serverCounts = serverCounts,
        )
    }.combine(_optimisticLikeCounts) { videos, likeCounts ->
        FeedAndSocialHelpers.applySessionLikeCounts(videos, likeCounts)
    }.combine(_optimisticCommentDeltas) { videos, commentDeltas ->
        FeedAndSocialHelpers.applySessionCommentDeltas(videos, commentDeltas)
    }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            emptyList(),
        )

    val isFeedLoading: StateFlow<Boolean> = combine(
        approvedVideosRemote,
        myVideos,
        feedVideos,
    ) { approvedState, myState, merged ->
        merged.isEmpty() && (approvedState is UiState.Loading || myState is UiState.Loading)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val paginatedFeedSlice: StateFlow<PaginatedFeedSlice> = combine(feedVideos, _feedPageCount) { all, pageCount ->
        FeedAndSocialHelpers.deduplicateAndPaginateVideos(
            videos = all,
            pageSize = FeedAndSocialHelpers.DEFAULT_FEED_PAGE_SIZE,
            pageCount = pageCount,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        PaginatedFeedSlice(items = emptyList(), hasMore = false, totalUnique = 0),
    )

    val moderationVideos: StateFlow<UiState<List<VideoRecord>>> =
        (if (isVerifiedOwner) repository.observeAllVideosForModeration() else repository.observeMyVideos(currentUserId))
            .unwrapFirestoreUiState("Failed to load moderation queue")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _fetchedProfiles = MutableStateFlow<List<ProfileRecord>>(emptyList())
    private val _profilesFetchError = MutableStateFlow<String?>(null)
    private val _profilesRefreshing = MutableStateFlow(false)

    private val profilesRemoteState: StateFlow<UiState<List<ProfileRecord>>> =
        repository.observeProfiles()
            .unwrapFirestoreUiState("Failed to load creators")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val profiles: StateFlow<List<ProfileRecord>> =
        combine(profilesRemoteState, _fetchedProfiles) { remoteState, fetched ->
            val remote = (remoteState as? UiState.Success)?.data.orEmpty()
            (remote + fetched)
                .filter { it.userId.isNotBlank() || it.id.isNotBlank() || it.username.isNotBlank() }
                .distinctBy { p ->
                    p.userId.ifBlank { p.id }.ifBlank { p.username.lowercase() }
                }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val profilesLoading: StateFlow<Boolean> =
        combine(profilesRemoteState, _profilesRefreshing, profiles) { remoteState, refreshing, merged ->
            (remoteState is UiState.Loading || refreshing) && merged.isEmpty()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val profilesError: StateFlow<String?> =
        combine(profilesRemoteState, _profilesFetchError, profiles) { remoteState, fetchErr, merged ->
            if (merged.isNotEmpty()) null
            else (remoteState as? UiState.Error)?.message ?: fetchErr
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    fun refreshCreators() {
        viewModelScope.launch {
            _profilesRefreshing.value = true
            _profilesFetchError.value = null
            try {
                repository.fetchProfiles()
                    .onSuccess { list ->
                        _fetchedProfiles.value = list
                    }
                    .onFailure { err ->
                        _profilesFetchError.value = err.localizedMessage ?: "Failed to load creators from Firestore."
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _profilesFetchError.value = t.localizedMessage ?: "Failed to load creators from Firestore."
            } finally {
                _profilesRefreshing.value = false
            }
        }
    }

    val hashtags: StateFlow<List<HashtagRecord>> =
        repository.observeHashtags()
            .unwrapFirestoreUiState("Failed to load hashtags")
            .combine(MutableStateFlow(Unit)) { st, _ ->
                (st as? UiState.Success)?.data.orEmpty()
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val likedVideoIds: StateFlow<Set<String>> =
        combine(
            repository.observeMyLikes(currentUserId).unwrapFirestoreUiState("Failed to load likes"),
            _serverLikedVideoIds,
            _optimisticLikedOverrides,
        ) { st, serverLikes, overrides ->
            val remote = when (st) {
                is UiState.Success -> if (serverLikes != null && st.data.isEmpty() && serverLikes.isNotEmpty()) serverLikes else st.data
                else -> serverLikes.orEmpty()
            }
            if (overrides.isEmpty()) {
                remote
            } else {
                val merged = remote.toMutableSet()
                overrides.forEach { (videoId, shouldLike) ->
                    if (shouldLike) merged.add(videoId) else merged.remove(videoId)
                }
                merged
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val likedCommentIds: StateFlow<Set<String>> =
        repository.observeMyCommentLikes(currentUserId)
            .unwrapFirestoreUiState("Failed to load comment likes")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val savedVideoIds: StateFlow<Set<String>> =
        repository.observeMySaves(currentUserId)
            .unwrapFirestoreUiState("Failed to load saves")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val followedUserIds: StateFlow<Set<String>> =
        repository.observeMyFollows(currentUserId)
            .unwrapFirestoreUiState("Failed to load follows")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val myFollowers: StateFlow<List<FollowRecord>> =
        repository.observeFollowersOf(currentUserId)
            .unwrapFirestoreUiState("Failed to load followers")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val blockedUserIds: StateFlow<Set<String>> =
        repository.observeMyBlocks(currentUserId)
            .unwrapFirestoreUiState("Failed to load blocks")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val notifications: StateFlow<List<NotificationRecord>> =
        repository.observeMyNotifications(currentUserId)
            .unwrapFirestoreUiState("Failed to load notifications")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val searchHistory: StateFlow<List<SearchHistoryRecord>> =
        repository.observeMySearchHistory(currentUserId)
            .unwrapFirestoreUiState("Failed to load search history")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val featureFlags: StateFlow<List<FeatureFlagRecord>> =
        repository.observeFeatureFlags()
            .unwrapFirestoreUiState("Failed to load feature flags")
            .combine(MutableStateFlow(Unit)) { st, _ ->
                val remote = (st as? UiState.Success)?.data.orEmpty()
                if (remote.isEmpty()) SeedCatalog.defaultFeatureFlags
                else {
                    val map = remote.associateBy { it.key }
                    SeedCatalog.defaultFeatureFlags.map { def -> map[def.key] ?: def }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SeedCatalog.defaultFeatureFlags)

    val languages: StateFlow<List<LanguageRecord>> =
        repository.observeLanguages()
            .unwrapFirestoreUiState("Failed to load languages")
            .combine(MutableStateFlow(Unit)) { st, _ ->
                val remote = (st as? UiState.Success)?.data.orEmpty()
                if (remote.isEmpty()) SeedCatalog.defaultLanguages
                else {
                    val map = remote.associateBy { it.code }
                    SeedCatalog.defaultLanguages.map { def -> map[def.code] ?: def }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SeedCatalog.defaultLanguages)

    val myAds: StateFlow<List<AdRecord>> =
        repository.observeMyAds(currentUserId)
            .unwrapFirestoreUiState("Failed to load campaigns")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val ownerAds: StateFlow<List<AdRecord>> =
        (if (isVerifiedOwner) repository.observeAllAdsForOwner() else repository.observeMyAds(currentUserId))
            .unwrapFirestoreUiState("Failed to load ads")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val approvedAds: StateFlow<List<AdRecord>> =
        repository.observeApprovedAds()
            .unwrapFirestoreUiState("Failed to load approved ads")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val auditLogs: StateFlow<List<ControlAuditLogRecord>> =
        (if (isVerifiedOwner) repository.observeAuditLogs() else MutableStateFlow(emptyList()))
            .unwrapFirestoreUiState("Failed to load audit logs")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val releases: StateFlow<List<AppReleaseRecord>> =
        repository.observeReleases()
            .unwrapFirestoreUiState("Failed to load releases")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val monetizationApps: StateFlow<List<MonetizationApplicationRecord>> =
        repository.observeMyMonetizationApps(currentUserId, isVerifiedOwner)
            .unwrapFirestoreUiState("Failed to load monetization applications")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val withdrawals: StateFlow<List<WithdrawalRecord>> =
        repository.observeMyWithdrawals(currentUserId, isVerifiedOwner)
            .unwrapFirestoreUiState("Failed to load withdrawals")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val fraudFlags: StateFlow<List<FraudFlagRecord>> =
        (if (isVerifiedOwner) repository.observeFraudFlags() else MutableStateFlow(emptyList()))
            .unwrapFirestoreUiState("Failed to load fraud flags")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val problemReports: StateFlow<List<ProblemReportRecord>> =
        repository.observeProblemReports(currentUserId, isVerifiedOwner)
            .unwrapFirestoreUiState("Failed to load support tickets")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val milestones: StateFlow<List<MonetizationMilestoneRecord>> =
        repository.observeMilestones()
            .unwrapFirestoreUiState("Failed to load milestones")
            .combine(MutableStateFlow(Unit)) { st, _ ->
                val remote = (st as? UiState.Success)?.data.orEmpty()
                if (remote.isEmpty()) SeedCatalog.defaultMilestones else remote
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SeedCatalog.defaultMilestones)

    // Online Music Search via iTunes Search API (primary, country=IN) + Audius API (secondary).
    private val onlineMusicSearch = OnlineMusicSearchCoordinator()
    private var onlineMusicSearchJob: Job? = null
    private val _onlineMusicSearchState = MutableStateFlow<MusicSearchUiState>(MusicSearchUiState.Idle)
    val onlineMusicSearchState: StateFlow<MusicSearchUiState> = _onlineMusicSearchState.asStateFlow()

    fun loadDefaultTrendingMusic(force: Boolean = false) {
        if (!force && (_onlineMusicSearchState.value is MusicSearchUiState.Success ||
                _onlineMusicSearchState.value is MusicSearchUiState.Loading)
        ) {
            return
        }
        searchOnlineMusic(
            rawQuery = "",
            immediate = true,
            languageCode = OnlineMusicSearchCoordinator.DEFAULT_TRENDING_LANG_CODE,
            languageName = OnlineMusicSearchCoordinator.DEFAULT_TRENDING_LANG_NAME,
            useLanguageFallbacks = true,
        )
    }

    fun searchOnlineMusic(
        rawQuery: String,
        immediate: Boolean = false,
        languageCode: String = "",
        languageName: String = "",
        useLanguageFallbacks: Boolean = false,
    ) {
        val clean = rawQuery.trim()
        val isAllLang = languageCode.trim().equals("All", ignoreCase = true) ||
            languageName.trim().equals("All Languages", ignoreCase = true)
        val cleanLangCode = if (isAllLang) "All" else languageCode.trim()
        val cleanLangName = if (isAllLang) "All Languages" else languageName.trim()
        val effectiveDisplay = when {
            clean.isNotEmpty() -> clean
            useLanguageFallbacks && isAllLang -> "All Languages"
            useLanguageFallbacks && cleanLangName.isNotEmpty() -> cleanLangName
            else -> cleanLangName.takeIf { !it.equals("All Languages", ignoreCase = true) }.orEmpty()
        }
        onlineMusicSearchJob?.cancel()
        if (effectiveDisplay.isEmpty()) {
            _onlineMusicSearchState.value = MusicSearchUiState.Idle
            return
        }
        if (AppSafetyAndLanguageHelper.isExplicitSexualQuery(effectiveDisplay)) {
            _onlineMusicSearchState.value = MusicSearchUiState.Error(
                query = effectiveDisplay,
                message = AppSafetyAndLanguageHelper.SAFETY_BLOCK_MESSAGE,
            )
            return
        }
        onlineMusicSearchJob = viewModelScope.launch {
            try {
                if (!immediate) {
                    delay(350L)
                }
                _onlineMusicSearchState.value = MusicSearchUiState.Loading(effectiveDisplay)
                _onlineMusicSearchState.value = onlineMusicSearch.search(
                    rawQuery = clean,
                    languageCode = cleanLangCode,
                    languageName = cleanLangName,
                    useLanguageFallbacks = useLanguageFallbacks,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _onlineMusicSearchState.value = MusicSearchUiState.Error(
                    query = effectiveDisplay,
                    message = "Online music search failed: ${t.localizedMessage ?: "please try again."}",
                )
            }
        }
    }

    fun clearOnlineMusicSearch() {
        onlineMusicSearchJob?.cancel()
        _onlineMusicSearchState.value = MusicSearchUiState.Idle
    }

    // Remote MusicTracks stream preserved solely for Owner management / already-saved video audio lookup.
    // Never falls back to an offline built-in song library.
    val musicLibraryState: StateFlow<MusicLibrarySnapshot> =
        repository.observeMusicTracks(activeOnly = true)
            .map { remote ->
                MusicLibrarySnapshot(
                    tracks = remote,
                    errorMessage = null,
                    usingFallback = false,
                )
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(
                    MusicLibrarySnapshot(
                        tracks = emptyList(),
                        errorMessage = formatMusicLoadError(error),
                        usingFallback = false,
                    )
                )
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000L),
                MusicLibrarySnapshot(
                    tracks = emptyList(),
                    errorMessage = null,
                    usingFallback = false,
                    isLoading = true,
                ),
            )

    val musicTracks: StateFlow<List<MusicTrackRecord>> =
        musicLibraryState
            .map { it.tracks }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val musicLoadError: StateFlow<String?> =
        musicLibraryState
            .map { it.errorMessage }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val usingFallbackMusic: StateFlow<Boolean> =
        musicLibraryState
            .map { it.usingFallback }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val musicLibraryLoading: StateFlow<Boolean> =
        musicLibraryState
            .map { it.isLoading }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val ownerMusicTracks: StateFlow<List<MusicTrackRecord>> =
        (if (isVerifiedOwner) repository.observeMusicTracks(activeOnly = false) else MutableStateFlow(emptyList()))
            .unwrapFirestoreUiState("Failed to load Owner music tracks")
            .combine(MutableStateFlow(Unit)) { st, _ ->
                (st as? UiState.Success)?.data.orEmpty()
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedMusicForUpload = MutableStateFlow<MusicTrackRecord?>(null)
    val selectedMusicForUpload: StateFlow<MusicTrackRecord?> = _selectedMusicForUpload.asStateFlow()

    // --- Phase 1 Strictly Owner-Only Streams (Never queried for normal users or creators) ---
    val allUsers: StateFlow<List<UserRecord>> =
        (if (isVerifiedOwner) repository.observeAllUsers() else MutableStateFlow(emptyList()))
            .unwrapFirestoreUiState("Failed to load users")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allDownloads: StateFlow<List<AppDownloadRecord>> =
        (if (isVerifiedOwner) repository.observeAllDownloads() else MutableStateFlow(emptyList()))
            .unwrapFirestoreUiState("Failed to load download stats")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allReports: StateFlow<List<ReportRecord>> =
        (if (isVerifiedOwner) repository.observeAllReports() else MutableStateFlow(emptyList()))
            .unwrapFirestoreUiState("Failed to load reports")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminsList: StateFlow<List<AdminEntryRecord>> =
        (if (isVerifiedOwner) repository.observeAdmins() else MutableStateFlow(emptyList()))
            .unwrapFirestoreUiState("Failed to load admins")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val ownerLicense: StateFlow<OwnerLicenseRecord?> =
        (if (isVerifiedOwner) repository.observeOwnerLicense() else MutableStateFlow(null))
            .unwrapFirestoreUiState("Failed to load Owner license")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val _ownerSettingsError = MutableStateFlow<String?>(null)
    val ownerSettingsError: StateFlow<String?> = _ownerSettingsError.asStateFlow()

    private val _ownerSettingsSaving = MutableStateFlow(false)
    val ownerSettingsSaving: StateFlow<Boolean> = _ownerSettingsSaving.asStateFlow()

    private val _ownerConfigOverride = MutableStateFlow<OwnerControlConfigRecord?>(null)
    private val _ownerConfigRetryNonce = MutableStateFlow(0)

    private val remoteOwnerControlConfig: StateFlow<OwnerControlConfigRecord> =
        combine(
            repository.observeOwnerControlConfig()
                .unwrapFirestoreUiState("Unable to load OwnerSettings/master"),
            _ownerConfigRetryNonce,
        ) { st, _ ->
            when (st) {
                is UiState.Success -> {
                    if (_ownerConfigOverride.value == null) {
                        _ownerSettingsError.value = null
                    }
                    st.data ?: OwnerSystemPolicies.defaultConfig()
                }
                is UiState.Error -> {
                    // Only surface OwnerSettings read error to Owner so normal users don't see admin errors
                    if (isVerifiedOwner) {
                        _ownerSettingsError.value = "Load failed: ${st.message}"
                    }
                    OwnerSystemPolicies.defaultConfig()
                }
                is UiState.Loading -> OwnerSystemPolicies.defaultConfig()
            }
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), OwnerSystemPolicies.defaultConfig())

    val ownerControlConfig: StateFlow<OwnerControlConfigRecord> =
        combine(remoteOwnerControlConfig, _ownerConfigOverride) { remote, override ->
            override ?: remote
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), OwnerSystemPolicies.defaultConfig())

    val ownerPayments: StateFlow<List<OwnerPaymentRecord>> =
        (if (isVerifiedOwner) repository.observeOwnerPayments() else MutableStateFlow(emptyList()))
            .unwrapFirestoreUiState("Failed to load Owner payments")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val ownerMedia: StateFlow<List<OwnerMediaRecord>> =
        (if (isVerifiedOwner) repository.observeOwnerMedia() else MutableStateFlow(emptyList()))
            .unwrapFirestoreUiState("Failed to load Owner media")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val eligibleInterstitialAds: StateFlow<List<AdRecord>> =
        combine(approvedAds, ownerAds, ownerMedia) { publicAds, allOwnerAds, mediaList ->
            val merged = (publicAds + allOwnerAds).associateBy { it.id }.values.toList()
            com.example.ui.util.OwnerAdPlaybackHelper.resolveEligibleAds(merged, mediaList)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val ownerDeleteLogs: StateFlow<List<OwnerDeleteLogRecord>> =
        (if (isVerifiedOwner) repository.observeOwnerDeleteLogs() else MutableStateFlow(emptyList()))
            .unwrapFirestoreUiState("Failed to load delete history")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adEvents: StateFlow<List<AdEventRecord>> =
        (if (isVerifiedOwner) repository.observeAdEvents() else MutableStateFlow(emptyList()))
            .unwrapFirestoreUiState("Failed to load ad events")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // --- Developer Permission System (Owner full control; Developers only when active) ---
    private val _developerError = MutableStateFlow<String?>(null)
    val developerError: StateFlow<String?> = _developerError.asStateFlow()

    val developersList: StateFlow<List<DeveloperEntryRecord>> =
        (if (isVerifiedOwner) repository.observeDevelopers() else MutableStateFlow(emptyList()))
            .unwrapFirestoreUiState("Failed to load Developers")
            .combine(MutableStateFlow(Unit)) { st, _ ->
                if (st is UiState.Error && isVerifiedOwner) {
                    _developerError.value = st.message
                }
                (st as? UiState.Success)?.data.orEmpty()
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val myDeveloperAccess: StateFlow<DeveloperEntryRecord?> =
        (if (isVerifiedOwner) {
            flowOf<DeveloperEntryRecord?>(null)
        } else {
            repository.observeMyDeveloperAccess(currentUserId, currentUserEmail)
                .catch { emit(null) }
        }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val isPermittedDeveloper: StateFlow<Boolean> = myDeveloperAccess
        .map { dev -> AppUpdateAndRoleHelper.canAccessDeveloperPanel(isVerifiedOwner, dev) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), isVerifiedOwner)

    val canControlMonetization: StateFlow<Boolean> = myDeveloperAccess
        .map { dev -> AppUpdateAndRoleHelper.canControlMonetization(isVerifiedOwner, dev) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), isVerifiedOwner)

    val canControlFeatures: StateFlow<Boolean> = myDeveloperAccess
        .map { dev -> AppUpdateAndRoleHelper.canControlFeatures(isVerifiedOwner, dev) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), isVerifiedOwner)

    // --- App Update Notification System (All users read; Owner publishes) ---
    private val _updatePublishError = MutableStateFlow<String?>(null)
    val updatePublishError: StateFlow<String?> = _updatePublishError.asStateFlow()

    private val _updatePublishBusy = MutableStateFlow(false)
    val updatePublishBusy: StateFlow<Boolean> = _updatePublishBusy.asStateFlow()

    private val _optionalUpdateDismissedThisSession = MutableStateFlow(false)
    val optionalUpdateDismissedThisSession: StateFlow<Boolean> = _optionalUpdateDismissedThisSession.asStateFlow()

    val appUpdateConfig: StateFlow<AppUpdateConfigRecord?> =
        repository.observeAppUpdateConfig()
            .catch { emit(null) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    // --- Open reports for adult/sexual safety filtering across feed, trending & search ---
    @OptIn(ExperimentalCoroutinesApi::class)
    val devVisibleReports: StateFlow<List<ReportRecord>> = isPermittedDeveloper
        .flatMapLatest { allowed ->
            if (allowed) repository.observeAllReports()
                .unwrapFirestoreUiState("Failed to load reports")
                .map { (it as? UiState.Success)?.data.orEmpty() }
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val flaggedAdultVideoIds: StateFlow<Set<String>> = combine(
        allReports,
        devVisibleReports,
        _locallyFlaggedAdultIds,
    ) { ownerReps, devReps, localIds ->
        val openAdultIds = (ownerReps + devReps)
            .filter {
                it.targetType.equals("video", ignoreCase = true) &&
                    it.status != "resolved" &&
                    it.targetId.isNotBlank() &&
                    AppSafetyAndLanguageHelper.isReportAdultOrSexual(it.reason)
            }
            .map { it.targetId }
            .toSet()
        openAdultIds + localIds
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    // --- Internal Stolen-Video Copyright Claims ---
    private val _copyrightError = MutableStateFlow<String?>(null)
    val copyrightError: StateFlow<String?> = _copyrightError.asStateFlow()

    val myCopyrightClaims: StateFlow<List<CopyrightClaimRecord>> =
        combine(
            repository.observeMyCopyrightClaimsAsOriginal(currentUserId)
                .unwrapFirestoreUiState("Failed to load copyright claims on your videos"),
            repository.observeMyCopyrightClaimsAsDuplicate(currentUserId)
                .unwrapFirestoreUiState("Failed to load copyright claims on your uploads"),
        ) { asOrig, asDup ->
            val err = (asOrig as? UiState.Error)?.message ?: (asDup as? UiState.Error)?.message
            if (err != null) _copyrightError.value = err
            val list = ((asOrig as? UiState.Success)?.data.orEmpty() +
                (asDup as? UiState.Success)?.data.orEmpty())
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
            list
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val ownerCopyrightClaims: StateFlow<List<CopyrightClaimRecord>> = isPermittedDeveloper
        .flatMapLatest { allowed ->
            if (allowed) repository.observeAllCopyrightClaims()
                .unwrapFirestoreUiState("Failed to load CopyrightClaims")
                .map { st ->
                    if (st is UiState.Error && allowed) {
                        _copyrightError.value = st.message
                    }
                    (st as? UiState.Success)?.data.orEmpty()
                }
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())


    init {
        viewModelScope.launch {
            repository.ensureUserAndProfile(
                email = currentUserEmail,
                displayName = currentUserDisplayName,
            )
            repository.fetchMyLikesFromServer(currentUserId)
                .onSuccess { _serverLikedVideoIds.value = it }
            if (isVerifiedOwner) {
                repository.autoApprovePendingVideos()
                    .onSuccess { count ->
                        if (count > 0) {
                            showToast("Auto-approved $count old pending video${if (count == 1) "" else "s"} — now live on Home.")
                        }
                    }
            }
        }
    }

    fun consumeToast() { _toastMessage.value = null }
    private fun showToast(msg: String) { _toastMessage.value = msg }

    fun toggleSound() {
        viewModelScope.launch { preferences.setSoundEnabled(!soundEnabled.value) }
    }

    fun toggleAutoScroll() {
        viewModelScope.launch {
            val next = !autoScrollEnabled.value
            preferences.setAutoScrollEnabled(next)
            showToast(if (next) "Auto-Scroll enabled" else "Auto-Scroll paused (videos will loop)")
        }
    }

    fun loadNextFeedPage() {
        if (paginatedFeedSlice.value.hasMore) {
            _feedPageCount.value = _feedPageCount.value + 1
        }
    }

    fun loadCreatorConnections(creatorUid: String) {
        val cleanUid = creatorUid.trim()
        if (cleanUid.isEmpty() || _activeConnectionsUid.value == cleanUid) return
        _activeConnectionsUid.value = cleanUid
        _activeCreatorFollowers.value = emptyList()
        _activeCreatorFollowing.value = emptyList()
        creatorFollowersJob?.cancel()
        creatorFollowingJob?.cancel()
        creatorFollowersJob = viewModelScope.launch {
            repository.observeFollowersOf(cleanUid)
                .unwrapFirestoreUiState("Failed to load followers")
                .collect { state ->
                    if (state is UiState.Success) _activeCreatorFollowers.value = state.data
                    else if (state is UiState.Error) showToast(state.message)
                }
        }
        creatorFollowingJob = viewModelScope.launch {
            repository.observeFollowingOf(cleanUid)
                .unwrapFirestoreUiState("Failed to load following")
                .collect { state ->
                    if (state is UiState.Success) _activeCreatorFollowing.value = state.data
                    else if (state is UiState.Error) showToast(state.message)
                }
        }
    }

    fun selectLanguage(code: String) {
        viewModelScope.launch {
            preferences.setSelectedLanguage(code)
            showToast("Language preference saved: $code")
        }
    }

    fun resetUploadState() {
        _uploadState.value = UploadState.Idle
        _uploadStepLog.value = UploadStepLog.initialForAuth(
            runCatching { com.google.firebase.Firebase.auth.currentUser?.uid }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: currentUserId.takeIf { it.isNotBlank() }
        )
    }

    fun reportAuthLostDuringUpload(context: Context? = null) {
        val code = "ERROR_NOT_AUTHENTICATED"
        val msg = "Login first — authentication session ended during upload."
        UploadCrashLogStore.saveStepSync(
            context = context,
            stepNumber = 1,
            stepTitle = uploadStepTitle(1),
            status = "FAIL",
            detail = "NOT LOGGED IN",
            errorCode = code,
            errorMessage = msg,
        )
        _uploadStepLog.value = _uploadStepLog.value.withStep(
            stepNumber = 1,
            status = UploadStepStatus.FAIL,
            detail = "NOT LOGGED IN",
            errorCode = code,
            errorMessage = msg,
        )
        _uploadState.value = UploadState.Error(
            message = "Step 1 [$code]: $msg",
            stepNumber = 1,
            errorCode = code,
        )
        _videoTelemetry.value = _videoTelemetry.value.copy(
            lastUploadStatus = "Auth lost: $msg",
            errorMessage = msg,
        )
        showToast("Login first")
    }

    fun selectMusicForUpload(track: MusicTrackRecord?) {
        _selectedMusicForUpload.value = track
        if (track != null) {
            showToast("Selected song: ${track.title} — ${track.singer}")
        }
    }

    fun clearSelectedMusicForUpload() {
        _selectedMusicForUpload.value = null
    }

    suspend fun resolveVideoById(videoId: String): VideoRecord? {
        val clean = videoId.trim()
        if (clean.isEmpty()) return null
        feedVideos.value.firstOrNull { it.id == clean }?.let { return it }
        (myVideos.value as? UiState.Success)?.data?.firstOrNull { it.id == clean }?.let { return it }
        return repository.fetchVideoById(clean).getOrNull()
    }

    fun updateVideoTelemetry(telemetry: VideoPlaybackTelemetry) {
        val current = _videoTelemetry.value
        _videoTelemetry.value = telemetry.copy(
            uploadedThisSession = current.uploadedThisSession,
            lastUploadStatus = current.lastUploadStatus,
        )
    }

    fun recordTouchEvent() {
        _touchEventsCount.value = _touchEventsCount.value + 1
    }

    fun saveDevTasksJson(json: String) {
        viewModelScope.launch { preferences.setDevTasksJson(json) }
    }

    fun saveDevDraftScript(script: String) {
        viewModelScope.launch { preferences.setDevDraftScript(script) }
    }

    fun loadCommentsFor(videoId: String) {
        if (_activeVideoId.value == videoId && commentsJob?.isActive == true) return
        _activeVideoId.value = videoId
        _comments.value = emptyList()
        commentsJob?.cancel()
        commentsJob = viewModelScope.launch {
            repository.observeComments(videoId)
                .unwrapFirestoreUiState("Failed to load comments")
                .collect { state ->
                    if (state is UiState.Success) {
                        _comments.value = state.data
                    } else if (state is UiState.Error) {
                        showToast(state.message)
                    }
                }
        }
    }

    fun toggleLike(videoId: String) {
        if (!ownerControlConfig.value.likesEnabled && !isVerifiedOwner) {
            showToast("Likes are currently turned OFF by the Owner.")
            return
        }
        if (videoId.isBlank() || !inFlightLikes.add(videoId)) return
        val wasLiked = videoId in likedVideoIds.value
        val targetLiked = !wasLiked
        val currentVideo = feedVideos.value.firstOrNull { it.id == videoId }
            ?: (myVideos.value as? UiState.Success)?.data?.firstOrNull { it.id == videoId }
        val currentCount = (currentVideo?.likesCount ?: 0L).coerceAtLeast(0L)
        val optimisticCount = (currentCount + if (targetLiked) 1L else -1L).coerceAtLeast(0L)

        _optimisticLikedOverrides.value = _optimisticLikedOverrides.value + (videoId to targetLiked)
        _optimisticLikeCounts.value = _optimisticLikeCounts.value + (videoId to (targetLiked to optimisticCount))

        viewModelScope.launch {
            try {
                val res = repository.toggleLike(videoId, wasLiked, updateCounter = true)
                if (res.isSuccess) {
                    val confirmed = res.getOrNull()
                    if (confirmed != null) {
                        val existingSnap = _serverEngagementCounts.value[videoId]
                            ?: com.example.ui.util.VideoEngagementSnapshot(
                                likesCount = confirmed,
                                commentsCount = currentVideo?.commentsCount ?: 0L,
                                savesCount = currentVideo?.savesCount ?: 0L,
                                sharesCount = currentVideo?.sharesCount ?: 0L,
                                viewsCount = currentVideo?.viewsCount ?: 0L,
                            )
                        _serverEngagementCounts.value = _serverEngagementCounts.value + (videoId to existingSnap.copy(likesCount = confirmed))
                        _serverLikedVideoIds.value = (_serverLikedVideoIds.value ?: likedVideoIds.value).let { set ->
                            if (targetLiked) set + videoId else set - videoId
                        }
                        _optimisticLikeCounts.value = _optimisticLikeCounts.value - videoId
                        _optimisticLikedOverrides.value = _optimisticLikedOverrides.value - videoId
                    }
                    refreshFeedEngagement(listOf(videoId))
                } else {
                    _optimisticLikedOverrides.value = _optimisticLikedOverrides.value - videoId
                    _optimisticLikeCounts.value = _optimisticLikeCounts.value - videoId
                    showToast(res.exceptionOrNull()?.localizedMessage ?: "Failed to update like")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _optimisticLikedOverrides.value = _optimisticLikedOverrides.value - videoId
                _optimisticLikeCounts.value = _optimisticLikeCounts.value - videoId
                showToast(t.localizedMessage ?: "Failed to update like")
            } finally {
                inFlightLikes.remove(videoId)
            }
        }
    }

    fun toggleSave(videoId: String) {
        if (videoId.isBlank() || !inFlightSaves.add(videoId)) return
        val saved = videoId in savedVideoIds.value
        val isLive = feedVideos.value.any { it.id == videoId && it.status.trim().lowercase() in FeedAndSocialHelpers.LIVE_FEED_STATUSES }
        viewModelScope.launch {
            try {
                val res = repository.toggleSave(videoId, saved, updateCounter = isLive)
                if (res.isSuccess) showToast(if (saved) "Removed from Saved" else "Saved privately")
                else showToast(res.exceptionOrNull()?.localizedMessage ?: "Failed to update save")
            } finally {
                inFlightSaves.remove(videoId)
            }
        }
    }

    fun toggleFollow(targetUserId: String, targetUsername: String) {
        if (targetUserId.isBlank() || targetUserId == currentUserId || !inFlightFollows.add(targetUserId)) return
        val following = targetUserId in followedUserIds.value
        viewModelScope.launch {
            try {
                val res = repository.toggleFollow(targetUserId, targetUsername, following)
                if (res.isSuccess) showToast(if (following) "Unfollowed @$targetUsername" else "Following @$targetUsername")
                else showToast(res.exceptionOrNull()?.localizedMessage ?: "Follow action failed")
            } finally {
                inFlightFollows.remove(targetUserId)
            }
        }
    }

    fun toggleCommentLike(commentId: String) {
        if (!ownerControlConfig.value.likesEnabled && !isVerifiedOwner) {
            showToast("Likes are currently turned OFF by the Owner.")
            return
        }
        if (commentId.isBlank() || commentId.startsWith("temp_") || !inFlightCommentLikes.add(commentId)) return
        val liked = commentId in likedCommentIds.value
        viewModelScope.launch {
            try {
                val res = repository.toggleCommentLike(commentId, liked)
                if (res.isFailure) showToast(res.exceptionOrNull()?.localizedMessage ?: "Failed to update comment like")
            } finally {
                inFlightCommentLikes.remove(commentId)
            }
        }
    }

    fun deleteComment(commentId: String, videoId: String) {
        if (commentId.isBlank() || commentId.startsWith("temp_")) return
        val previous = _comments.value
        val targetVideo = feedVideos.value.firstOrNull { it.id == videoId }
            ?: (myVideos.value as? UiState.Success)?.data?.firstOrNull { it.id == videoId }
        val isApproved = targetVideo?.status == "approved"
        _comments.value = previous.filterNot { it.id == commentId }
        val prevEntry = _optimisticCommentDeltas.value[videoId]
        val baseCount = prevEntry?.first ?: (targetVideo?.commentsCount ?: 0L).coerceAtLeast(0L)
        val prevDelta = prevEntry?.second ?: 0L
        _optimisticCommentDeltas.value = _optimisticCommentDeltas.value + (videoId to (baseCount to (prevDelta - 1L)))
        viewModelScope.launch {
            val res = repository.deleteComment(commentId, videoId, updateCounter = true)
            if (res.isSuccess) {
                _optimisticCommentDeltas.value = _optimisticCommentDeltas.value - videoId
                refreshFeedEngagement(listOf(videoId))
                showToast("Comment deleted")
            } else {
                _comments.value = previous
                if (prevEntry != null) {
                    _optimisticCommentDeltas.value = _optimisticCommentDeltas.value + (videoId to prevEntry)
                } else {
                    _optimisticCommentDeltas.value = _optimisticCommentDeltas.value - videoId
                }
                showToast(res.exceptionOrNull()?.localizedMessage ?: "Could not delete comment")
            }
        }
    }

    fun toggleBlock(targetUserId: String) {
        val blocked = targetUserId in blockedUserIds.value
        viewModelScope.launch {
            val res = repository.toggleBlock(targetUserId, blocked)
            if (res.isSuccess) showToast(if (blocked) "User unblocked" else "User blocked")
        }
    }

    fun postComment(videoId: String, body: String, parentCommentId: String = "") {
        if (!ownerControlConfig.value.commentsEnabled && !isVerifiedOwner) {
            showToast("Comments are currently turned OFF by the Owner.")
            return
        }
        val clean = body.trim()
        if (clean.isEmpty()) return
        val me = (currentUser.value as? UiState.Success)?.data
        val handle = me?.username ?: currentUserEmail.substringBefore("@").ifBlank { "creator" }
        val display = me?.displayName ?: currentUserDisplayName
        val targetVideo = feedVideos.value.firstOrNull { it.id == videoId }
            ?: (myVideos.value as? UiState.Success)?.data?.firstOrNull { it.id == videoId }
        val isApproved = targetVideo?.status == "approved"
        val tempId = "temp_${System.currentTimeMillis()}"
        val optimistic = CommentRecord(
            id = tempId,
            videoId = videoId,
            userId = currentUserId,
            username = handle,
            displayName = display,
            parentCommentId = parentCommentId,
            body = clean,
        )
        _comments.value = _comments.value + optimistic
        val prevEntry = _optimisticCommentDeltas.value[videoId]
        val baseCount = prevEntry?.first ?: (targetVideo?.commentsCount ?: 0L).coerceAtLeast(0L)
        val prevDelta = prevEntry?.second ?: 0L
        _optimisticCommentDeltas.value = _optimisticCommentDeltas.value + (videoId to (baseCount to (prevDelta + 1L)))
        viewModelScope.launch {
            val res = repository.addComment(
                videoId = videoId,
                username = handle,
                displayName = display,
                body = clean,
                parentCommentId = parentCommentId,
                updateCounter = true,
            )
            if (res.isSuccess) {
                _optimisticCommentDeltas.value = _optimisticCommentDeltas.value - videoId
                refreshFeedEngagement(listOf(videoId))
                showToast("Comment posted")
            } else {
                _comments.value = _comments.value.filterNot { it.id == tempId }
                if (prevEntry != null) {
                    _optimisticCommentDeltas.value = _optimisticCommentDeltas.value + (videoId to prevEntry)
                } else {
                    _optimisticCommentDeltas.value = _optimisticCommentDeltas.value - videoId
                }
                showToast(res.exceptionOrNull()?.localizedMessage ?: "Comment failed")
            }
        }
    }

    fun recordShare(videoId: String) {
        if (!ownerControlConfig.value.sharingEnabled && !isVerifiedOwner) {
            showToast("Sharing is currently turned OFF by the Owner.")
            return
        }
        viewModelScope.launch {
            val res = repository.incrementShareCount(videoId)
            if (res.isFailure) {
                showToast(res.exceptionOrNull()?.localizedMessage ?: "Could not update share count")
            }
        }
    }

    fun recordView(video: VideoRecord) {
        val videoId = video.id.trim()
        if (videoId.isEmpty() || !viewedVideoIdsThisSession.add(videoId)) return
        val baseline = video.viewsCount.coerceAtLeast(0L)
        _viewedBaselineCounts.value = _viewedBaselineCounts.value + (videoId to baseline)
        if (videoId.startsWith("preview_") || video.status.trim().lowercase() !in FeedAndSocialHelpers.LIVE_FEED_STATUSES) return
        viewModelScope.launch {
            val res = repository.incrementViewCount(videoId)
            if (res.isFailure) {
                _viewedBaselineCounts.value = _viewedBaselineCounts.value - videoId
                android.util.Log.w("ViewCount", "View increment failed for $videoId: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    fun reportContent(targetType: String, targetId: String, reason: String) {
        viewModelScope.launch {
            val res = repository.submitReport(targetType, targetId, reason)
            showToast(if (res.isSuccess) "Report submitted for review" else res.exceptionOrNull()?.localizedMessage ?: "Report failed")
        }
    }

    fun saveSearch(query: String) {
        viewModelScope.launch { repository.recordSearch(query) }
    }

    fun updateProfile(username: String, displayName: String, bio: String, lang: String) {
        viewModelScope.launch {
            val res = repository.updateProfileSetup(username, displayName, bio, lang)
            showToast(if (res.isSuccess) "Profile updated" else res.exceptionOrNull()?.localizedMessage ?: "Update failed")
        }
    }

    fun retryLastUpload(): Boolean {
        val req = lastUploadRequest ?: return false
        if (_uploadState.value is UploadState.Uploading) return false
        uploadVideo(
            caption = req.caption,
            languageCode = req.languageCode,
            category = req.category,
            hashtags = req.hashtags,
            posterKey = req.posterKey,
            downloadAllowed = req.downloadAllowed,
            videoUriHint = req.videoUriHint,
            mediaType = req.mediaType,
            mimeType = req.mimeType,
            sizeBytes = req.sizeBytes,
            durationSec = req.durationSec,
            musicId = req.musicId,
            songTitle = req.songTitle,
            singerName = req.singerName,
            musicPreviewUrl = req.musicPreviewUrl,
            musicClipStartSec = req.musicClipStartSec,
            musicClipDurationSec = req.musicClipDurationSec,
            musicVolumePct = req.musicVolumePct,
            originalAudioVolumePct = req.originalAudioVolumePct,
            fileName = req.fileName,
            context = req.appContext,
        )
        return true
    }

    fun uploadVideo(
        caption: String,
        languageCode: String,
        category: String,
        hashtags: String,
        posterKey: String,
        downloadAllowed: Boolean,
        videoUriHint: String,
        mediaType: String = "video",
        mimeType: String = "",
        sizeBytes: Long = 0L,
        durationSec: Long = 0L,
        musicId: String = _selectedMusicForUpload.value?.id.orEmpty(),
        songTitle: String = _selectedMusicForUpload.value?.title.orEmpty(),
        singerName: String = _selectedMusicForUpload.value?.singer.orEmpty(),
        musicPreviewUrl: String = _selectedMusicForUpload.value?.audioUrl.orEmpty(),
        musicClipStartSec: Long = _selectedMusicForUpload.value?.clipStartSec ?: 0L,
        musicClipDurationSec: Long = _selectedMusicForUpload.value?.clipDurationSec ?: 0L,
        musicVolumePct: Int = _selectedMusicForUpload.value?.musicVolumePct ?: 100,
        originalAudioVolumePct: Int = _selectedMusicForUpload.value?.originalAudioVolumePct ?: 100,
        fileName: String = "",
        context: Context? = null,
        onStarted: () -> Unit = {},
    ) {
        if (_uploadState.value is UploadState.Uploading) {
            return
        }
        val appContext = context?.applicationContext
        // Persist synchronously BEFORE Step 1 check so any crash inside auth/upload leaves a disk record
        UploadCrashLogStore.saveStepSync(
            context = appContext,
            stepNumber = 1,
            stepTitle = uploadStepTitle(1),
            status = "RUNNING",
            detail = "Checking Firebase auth session…",
        )
        val firebaseUid = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid }.getOrNull().orEmpty().trim()
        val effectiveUid = firebaseUid.ifBlank { currentUserId.trim() }
        if (effectiveUid.isBlank() || firebaseUid.isBlank()) {
            val code = "ERROR_NOT_AUTHENTICATED"
            val msg = "Login first"
            UploadCrashLogStore.saveStepSync(
                context = appContext,
                stepNumber = 1,
                stepTitle = uploadStepTitle(1),
                status = "FAIL",
                detail = "NOT LOGGED IN",
                errorCode = code,
                errorMessage = msg,
            )
            _uploadStepLog.value = UploadStepLog.initialForAuth(null)
            _uploadState.value = UploadState.Error(
                message = "Step 1 [$code]: $msg",
                stepNumber = 1,
                errorCode = code,
            )
            _videoTelemetry.value = _videoTelemetry.value.copy(lastUploadStatus = "Blocked: $msg", errorMessage = msg)
            showToast(msg)
            return
        }
        if (!ownerControlConfig.value.videoUploadsEnabled && !isVerifiedOwner) {
            val code = "UPLOADS_PAUSED"
            val msg = "Video uploads are currently paused by the Owner."
            UploadCrashLogStore.saveStepSync(
                context = appContext,
                stepNumber = 1,
                stepTitle = uploadStepTitle(1),
                status = "FAIL",
                detail = msg,
                errorCode = code,
                errorMessage = msg,
            )
            _uploadStepLog.value = UploadStepLog.initialForAuth(effectiveUid)
            _uploadState.value = UploadState.Error(
                message = "Policy [$code]: $msg",
                stepNumber = 1,
                errorCode = code,
            )
            _videoTelemetry.value = _videoTelemetry.value.copy(lastUploadStatus = "Blocked: $msg")
            showToast(msg)
            return
        }
        val isPhoto = mediaType.equals("photo", ignoreCase = true) ||
            mimeType.trim().lowercase().startsWith("image/") ||
            MediaPickerHelper.isSupportedPhoto(mimeType, fileName)
        if (isPhoto) {
            val code = "VIDEO_ONLY"
            val msg = com.example.data.FirebaseStorageHelper.VIDEO_ONLY_MESSAGE
            UploadCrashLogStore.saveStepSync(
                context = appContext,
                stepNumber = 2,
                stepTitle = uploadStepTitle(2),
                status = "FAIL",
                detail = msg,
                errorCode = code,
                errorMessage = msg,
            )
            _uploadStepLog.value = UploadStepLog.initialForAuth(effectiveUid).withStep(
                stepNumber = 2,
                status = UploadStepStatus.FAIL,
                detail = msg,
                errorCode = code,
                errorMessage = msg,
            )
            _uploadState.value = UploadState.Error(
                message = "Step 2 [$code]: $msg",
                stepNumber = 2,
                errorCode = code,
            )
            _videoTelemetry.value = _videoTelemetry.value.copy(lastUploadStatus = "Blocked: $msg", errorMessage = msg)
            showToast(msg)
            return
        }
        if (videoUriHint.isBlank()) {
            val code = "NO_FILE_SELECTED"
            val msg = "No video selected. Pick a video from Gallery, Files, or Camera."
            UploadCrashLogStore.saveStepSync(
                context = appContext,
                stepNumber = 2,
                stepTitle = uploadStepTitle(2),
                status = "FAIL",
                detail = "No file selected",
                errorCode = code,
                errorMessage = msg,
            )
            _uploadStepLog.value = UploadStepLog.initialForAuth(effectiveUid).withStep(
                stepNumber = 2,
                status = UploadStepStatus.FAIL,
                detail = "No file selected",
                errorCode = code,
                errorMessage = msg,
            )
            _uploadState.value = UploadState.Error(
                message = "Step 2 [$code]: $msg",
                stepNumber = 2,
                errorCode = code,
            )
            _videoTelemetry.value = _videoTelemetry.value.copy(lastUploadStatus = "Blocked: $msg", errorMessage = msg)
            showToast(msg)
            return
        }
        if (durationSec > 0L) {
            val durCheck = com.example.data.FirebaseStorageHelper.validateVideoDuration(durationSec)
            if (durCheck.isFailure) {
                val code = "VIDEO_TOO_LONG"
                val msg = durCheck.exceptionOrNull()?.localizedMessage
                    ?: "Video is longer than 2 minutes (120s). Please trim or cut it before uploading."
                UploadCrashLogStore.saveStepSync(
                    context = appContext,
                    stepNumber = 2,
                    stepTitle = uploadStepTitle(2),
                    status = "FAIL",
                    detail = msg,
                    errorCode = code,
                    errorMessage = msg,
                )
                _uploadStepLog.value = UploadStepLog.initialForAuth(effectiveUid).withStep(
                    stepNumber = 2,
                    status = UploadStepStatus.FAIL,
                    detail = msg,
                    errorCode = code,
                    errorMessage = msg,
                )
                _uploadState.value = UploadState.Error(
                    message = msg,
                    stepNumber = 2,
                    errorCode = code,
                )
                _videoTelemetry.value = _videoTelemetry.value.copy(lastUploadStatus = "Blocked: $msg", errorMessage = msg)
                showToast(msg)
                return
            }
        }
        val me = (currentUser.value as? UiState.Success)?.data
        val label = "video"
        val safeDurationSec = durationSec.coerceIn(0L, com.example.data.FirebaseStorageHelper.MAX_VIDEO_DURATION_SEC)
        lastUploadRequest = PendingUploadRequest(
            caption = caption,
            languageCode = languageCode,
            category = category,
            hashtags = hashtags,
            posterKey = posterKey,
            downloadAllowed = downloadAllowed,
            videoUriHint = videoUriHint,
            mediaType = mediaType,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            durationSec = safeDurationSec,
            musicId = musicId,
            songTitle = songTitle,
            singerName = singerName,
            musicPreviewUrl = musicPreviewUrl,
            musicClipStartSec = musicClipStartSec,
            musicClipDurationSec = musicClipDurationSec,
            musicVolumePct = musicVolumePct,
            originalAudioVolumePct = originalAudioVolumePct,
            fileName = fileName,
            appContext = appContext,
        )
        UploadCrashLogStore.saveStepSync(
            context = appContext,
            stepNumber = 2,
            stepTitle = uploadStepTitle(2),
            status = "RUNNING",
            detail = "Original $label selected (${MediaPickerHelper.formatFileSizeLabel(sizeBytes)}, ${mimeType.ifBlank { "unknown" }})",
        )
        _uploadStepLog.value = UploadStepLog.initialForAuth(effectiveUid).withStep(
            stepNumber = 2,
            status = UploadStepStatus.RUNNING,
            detail = "Checking selected $label…",
        )
        val needsCompress = com.example.ui.util.VideoCompressor.needsCompression(sizeBytes)
        _uploadState.value = UploadState.Uploading(
            progress = 0f,
            stage = if (needsCompress) "Compressing video… 0%" else "Preparing upload…",
            bytesTransferred = 0L,
            totalBytes = sizeBytes.coerceAtLeast(0L),
        )
        _videoTelemetry.value = _videoTelemetry.value.copy(
            lastUploadStatus = if (needsCompress) "Compressing video…" else "Uploading $label in background…",
        )
        onStarted()
        viewModelScope.launch {
            try {
                var lastPersistedDecile = -1
                val res = repository.submitPendingVideo(
                    creatorUsername = me?.username ?: currentUserEmail.substringBefore("@"),
                    creatorDisplayName = me?.displayName ?: currentUserDisplayName,
                    caption = caption,
                    languageCode = languageCode,
                    category = category,
                    hashtagsInput = hashtags,
                    posterKey = posterKey,
                    downloadAllowed = downloadAllowed,
                    videoUriHint = videoUriHint,
                    mediaType = mediaType,
                    mimeType = mimeType,
                    sizeBytes = sizeBytes,
                    durationSec = safeDurationSec,
                    musicId = musicId,
                    songTitle = songTitle,
                    singerName = singerName,
                    musicPreviewUrl = musicPreviewUrl,
                    musicClipStartSec = musicClipStartSec,
                    musicClipDurationSec = musicClipDurationSec,
                    musicVolumePct = musicVolumePct,
                    originalAudioVolumePct = originalAudioVolumePct,
                    onProgress = { progress, stage ->
                        _uploadState.value = UploadState.Uploading(progress = progress, stage = stage)
                    },
                    fileName = fileName,
                    appContext = appContext,
                    copyrightCheckEnabled = false,
                    onTransferProgress = { progress, stage, sent, total ->
                        _uploadState.value = UploadState.Uploading(
                            progress = progress,
                            stage = stage,
                            bytesTransferred = sent,
                            totalBytes = total,
                        )
                    },
                    onStepLogUpdate = { step, status, detail, errorCode, errorMessage ->
                        val shouldPersistSync = if (step == 4 && status == UploadStepStatus.RUNNING) {
                            val pct = detail.substringBefore("%").trim().toIntOrNull()
                            val decile = if (pct != null) pct / 10 else -1
                            if (decile >= 0 && decile != lastPersistedDecile) {
                                lastPersistedDecile = decile
                                true
                            } else {
                                false
                            }
                        } else {
                            true
                        }
                        if (shouldPersistSync) {
                            UploadCrashLogStore.saveStepSync(
                                context = appContext,
                                stepNumber = step,
                                stepTitle = uploadStepTitle(step),
                                status = status.name,
                                detail = detail,
                                errorCode = errorCode,
                                errorMessage = errorMessage,
                            )
                        }
                        _uploadStepLog.value = _uploadStepLog.value.withStep(
                            stepNumber = step,
                            status = status,
                            detail = detail,
                            errorCode = errorCode,
                            errorMessage = errorMessage,
                        )
                    },
                )
                if (res.isSuccess) {
                    val outcome = res.getOrThrow()
                    UploadCrashLogStore.saveStepSync(
                        context = appContext,
                        stepNumber = 5,
                        stepTitle = uploadStepTitle(5),
                        status = "PASS",
                        detail = "Document ID: ${outcome.videoId}",
                    )
                    _selectedMusicForUpload.value = null
                    lastUploadRequest = null
                    outcome.createdVideo?.let { created ->
                        _recentlyUploadedVideos.value = listOf(created) +
                            _recentlyUploadedVideos.value.filterNot { it.id == created.id }
                    }
                    refreshProfileVideos()
                    val isAutoApproved = outcome.status.equals("approved", ignoreCase = true)
                    _uploadState.value = UploadState.Success(
                        videoId = outcome.videoId,
                        storageSynced = outcome.storageSynced,
                        storageNote = outcome.storageNote,
                        copyrightFlagged = outcome.copyrightFlagged,
                        copyrightMessage = outcome.copyrightMessage,
                        copyrightClaimId = outcome.copyrightClaimId,
                        status = outcome.status,
                    )
                    val statusText = when {
                        outcome.copyrightFlagged -> "Copyright Claim - Under Review · ID: ${outcome.videoId}"
                        outcome.storageSynced && isAutoApproved -> "Video uploaded · LIVE on Home · ID: ${outcome.videoId}"
                        outcome.storageSynced -> "Video uploaded · visible in your Profile & Home · ID: ${outcome.videoId}"
                        else -> "Saved metadata only — NOT uploaded to cloud (${outcome.status}) · ID: ${outcome.videoId}"
                    }
                    _videoTelemetry.value = _videoTelemetry.value.copy(
                        uploadedThisSession = outcome.storageSynced,
                        lastUploadStatus = statusText,
                    )
                    showToast(
                        when {
                            outcome.copyrightFlagged -> "Copyright Claim - Under Review. Video is NOT public."
                            outcome.storageSynced -> "Video uploaded"
                            else -> "Saved metadata only — NOT uploaded to cloud."
                        }
                    )
                } else {
                    val thrown = res.exceptionOrNull()
                    val isTooBig = com.example.ui.util.VideoCompressor.isCloudinarySizeLimitError(thrown)
                    val err = if (isTooBig) {
                        com.example.ui.util.VideoCompressor.VIDEO_TOO_BIG_MESSAGE
                    } else {
                        thrown?.let { MediaPickerHelper.formatUploadThrowable(it, "Upload failed. Please check connection and try again.") }
                            ?: "Upload failed. Please check connection and try again."
                    }
                    val currentLog = _uploadStepLog.value
                    val code = if (isTooBig) {
                        com.example.ui.util.VideoCompressor.VIDEO_TOO_BIG_ERROR_CODE
                    } else {
                        currentLog.errorCode.ifBlank { extractUploadErrorCode(thrown) }
                    }
                    val failStep = if (isTooBig) 2 else (currentLog.failedStep ?: 3)
                    UploadCrashLogStore.saveStepSync(
                        context = appContext,
                        stepNumber = failStep,
                        stepTitle = uploadStepTitle(failStep),
                        status = "FAIL",
                        detail = err,
                        errorCode = code,
                        errorMessage = err,
                    )
                    if (currentLog.failedStep == null) {
                        _uploadStepLog.value = currentLog.withStep(
                            stepNumber = failStep,
                            status = UploadStepStatus.FAIL,
                            detail = err,
                            errorCode = code,
                            errorMessage = err,
                        )
                    }
                    _uploadState.value = UploadState.Error(
                        message = err,
                        stepNumber = failStep,
                        errorCode = code,
                    )
                    _videoTelemetry.value = _videoTelemetry.value.copy(
                        lastUploadStatus = if (isTooBig) err else "Upload failed (Step $failStep [$code]): $err",
                        errorMessage = err,
                    )
                    showToast(if (isTooBig) err else "Step $failStep failed ($code)")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val isTooBig = com.example.ui.util.VideoCompressor.isCloudinarySizeLimitError(t)
                val err = if (isTooBig) {
                    com.example.ui.util.VideoCompressor.VIDEO_TOO_BIG_MESSAGE
                } else {
                    MediaPickerHelper.formatUploadThrowable(t, "Unexpected upload error.")
                }
                val code = if (isTooBig) {
                    com.example.ui.util.VideoCompressor.VIDEO_TOO_BIG_ERROR_CODE
                } else {
                    extractUploadErrorCode(t)
                }
                val currentLog = _uploadStepLog.value
                val failStep = if (isTooBig) 2 else (currentLog.failedStep ?: 3)
                UploadCrashLogStore.saveStepSync(
                    context = appContext,
                    stepNumber = failStep,
                    stepTitle = uploadStepTitle(failStep),
                    status = "FAIL",
                    detail = err,
                    errorCode = code,
                    errorMessage = err,
                )
                if (currentLog.failedStep == null) {
                    _uploadStepLog.value = currentLog.withStep(
                        stepNumber = failStep,
                        status = UploadStepStatus.FAIL,
                        detail = err,
                        errorCode = code,
                        errorMessage = err,
                    )
                }
                _uploadState.value = UploadState.Error(
                    message = err,
                    stepNumber = failStep,
                    errorCode = code,
                )
                _videoTelemetry.value = _videoTelemetry.value.copy(
                    lastUploadStatus = if (isTooBig) err else "Upload failed (Step $failStep [$code]): $err",
                    errorMessage = err,
                )
                showToast(if (isTooBig) err else "Step $failStep failed ($code)")
            }
        }
    }

    fun deleteMyMedia(video: VideoRecord) {
        viewModelScope.launch {
            val res = repository.deleteMyUploadedMedia(video)
            showToast(
                if (res.isSuccess) "Your media was deleted."
                else res.exceptionOrNull()?.localizedMessage ?: "Unable to delete media."
            )
        }
    }

    fun uploadAvatar(
        localUriString: String,
        mimeType: String,
        sizeBytes: Long,
        onProgress: (Float) -> Unit = {},
        onComplete: (Boolean, String) -> Unit = { _, _ -> },
        fileName: String = "",
        context: Context? = null,
    ) {
        val appContext = context?.applicationContext
        viewModelScope.launch {
            try {
                val res = repository.uploadMyAvatar(
                    localUriString = localUriString,
                    mimeType = mimeType,
                    sizeBytes = sizeBytes,
                    onProgress = onProgress,
                    fileName = fileName,
                    appContext = appContext,
                )
                if (res.isSuccess) {
                    val out = res.getOrThrow()
                    showToast("Profile photo uploaded & synced.")
                    onComplete(true, out.avatarUrl)
                } else {
                    val msg = res.exceptionOrNull()?.let { MediaPickerHelper.formatUploadThrowable(it, "Profile photo upload failed.") }
                        ?: "Profile photo upload failed."
                    showToast(msg)
                    onComplete(false, msg)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val msg = MediaPickerHelper.formatUploadThrowable(t, "Profile photo upload failed.")
                showToast(msg)
                onComplete(false, msg)
            }
        }
    }

    fun moderateVideo(video: VideoRecord, newStatus: String, reason: String = "") {
        viewModelScope.launch {
            val res = repository.moderateVideo(
                videoId = video.id,
                previousStatus = video.status,
                newStatus = newStatus,
                rejectionReason = reason,
                creatorUserId = video.userId,
            )
            if (res.isSuccess) {
                _recentlyUploadedVideos.value = _recentlyUploadedVideos.value.map { item ->
                    if (item.id == video.id) item.copy(status = newStatus, rejectionReason = reason) else item
                }
                refreshProfileVideos()
            }
            showToast(
                if (res.isSuccess) "Video status updated to $newStatus & creator notified"
                else res.exceptionOrNull()?.localizedMessage ?: "Moderation failed"
            )
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            val res = repository.markNotificationRead(notificationId)
            if (res.isFailure) showToast(res.exceptionOrNull()?.localizedMessage ?: "Could not mark notification read")
        }
    }

    fun deleteNotification(notificationId: String) {
        viewModelScope.launch {
            val res = repository.deleteNotification(notificationId)
            if (res.isSuccess) showToast("Notification removed")
            else showToast(res.exceptionOrNull()?.localizedMessage ?: "Could not remove notification")
        }
    }

    fun refreshEmailVerification() {
        _emailVerifyBusy.value = true
        viewModelScope.launch {
            val res = refreshEmailVerificationStatus()
            _emailVerifyBusy.value = false
            res.onSuccess { verified ->
                _isEmailVerified.value = verified
                showToast(if (verified) "Email verified status confirmed." else "Email is not verified yet.")
            }.onFailure { err ->
                showToast(err.localizedMessage ?: "Unable to refresh email verification status.")
            }
        }
    }

    fun requestEmailVerificationLink() {
        _emailVerifyBusy.value = true
        viewModelScope.launch {
            val res = sendFirebaseEmailVerification()
            _emailVerifyBusy.value = false
            res.onSuccess { msg ->
                _isEmailVerified.value = runCatching { com.google.firebase.Firebase.auth.currentUser?.isEmailVerified == true }.getOrDefault(_isEmailVerified.value)
                showToast(msg)
            }.onFailure { err ->
                showToast(err.localizedMessage ?: "Unable to send verification email.")
            }
        }
    }

    fun toggleFeatureFlag(flag: FeatureFlagRecord, newValue: Boolean) {
        viewModelScope.launch {
            val res = repository.toggleFeatureFlag(flag, newValue)
            showToast(
                if (res.isSuccess) "${flag.key} set to $newValue & logged to ControlAuditLog"
                else res.exceptionOrNull()?.localizedMessage ?: "Owner permission required"
            )
        }
    }

    fun updateLanguage(language: LanguageRecord, enabled: Boolean, scheduled: Boolean) {
        viewModelScope.launch {
            val res = repository.updateLanguage(language, enabled, scheduled)
            showToast(
                if (res.isSuccess) "Updated ${language.name}"
                else res.exceptionOrNull()?.localizedMessage ?: "Owner permission required"
            )
        }
    }

    fun createAdCampaign(title: String, headline: String, url: String, budgetInr: Double) {
        viewModelScope.launch {
            val res = repository.createAdCampaign(title, headline, url, budgetInr)
            showToast(
                if (res.isSuccess) "Campaign submitted (pending Owner approval)"
                else res.exceptionOrNull()?.localizedMessage ?: "Campaign creation failed"
            )
        }
    }

    fun reviewAdCampaign(ad: AdRecord, status: String) {
        viewModelScope.launch {
            val res = repository.reviewAdCampaign(ad.id, ad.status, status)
            showToast(
                if (res.isSuccess) "Campaign marked $status"
                else res.exceptionOrNull()?.localizedMessage ?: "Action failed"
            )
        }
    }

    fun submitMonetizationApplication(reason: String) {
        val me = (currentUser.value as? UiState.Success)?.data
        viewModelScope.launch {
            val res = repository.submitMonetizationApplication(
                username = me?.username ?: currentUserEmail.substringBefore("@"),
                reason = reason,
            )
            showToast(if (res.isSuccess) "Application submitted (monetization remains disabled by default)" else res.exceptionOrNull()?.localizedMessage ?: "Failed")
        }
    }

    fun savePayoutDetails(holder: String, method: String, maskedRef: String) {
        viewModelScope.launch {
            val res = repository.saveMaskedPayoutDetails(holder, method, maskedRef)
            showToast(if (res.isSuccess) "Masked payout reference saved privately" else res.exceptionOrNull()?.localizedMessage ?: "Failed")
        }
    }

    fun publishRelease(versionName: String, channel: String, notes: String) {
        viewModelScope.launch {
            val res = repository.recordRelease(versionName, channel, notes)
            showToast(if (res.isSuccess) "Release $versionName logged" else res.exceptionOrNull()?.localizedMessage ?: "Owner permission required")
        }
    }

    fun submitProblemReport(subject: String, description: String) {
        viewModelScope.launch {
            val res = repository.submitProblemReport(subject, description)
            showToast(if (res.isSuccess) "Support ticket submitted" else res.exceptionOrNull()?.localizedMessage ?: "Failed")
        }
    }

    fun recordDownload(platform: String) {
        viewModelScope.launch {
            repository.recordAppDownload(platform)
            showToast("Install event recorded for $platform")
        }
    }

    fun showFeedbackMessage(message: String) {
        showToast(message)
    }

    // --- Phase 1 Owner-Only System Actions ---

    fun saveOwnerLicense(licenseRef: String, status: String, note: String) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.saveOwnerLicenseMetadata(licenseRef, status, note)
            showToast(if (res.isSuccess) "Owner license updated & logged" else res.exceptionOrNull()?.localizedMessage ?: "License update failed")
        }
    }

    fun clearOwnerSettingsError() {
        _ownerSettingsError.value = null
    }

    fun retryOwnerSettingsSync() {
        _ownerSettingsError.value = null
        _ownerConfigOverride.value = null
        _ownerConfigRetryNonce.value = _ownerConfigRetryNonce.value + 1
    }

    fun updateOwnerConfig(
        next: OwnerControlConfigRecord,
        auditAction: String,
        prevSummary: String,
        newSummary: String,
    ) {
        if (!isVerifiedOwner) {
            val msg = "Owner authorization required (signed in as '$currentUserEmail'; expected '${SeedCatalog.OWNER_EMAIL}')."
            _ownerSettingsError.value = msg
            showToast(msg)
            return
        }
        // Optimistically display the Owner's selected value and do NOT silently revert to OFF on error.
        _ownerConfigOverride.value = next
        _ownerSettingsError.value = null
        _ownerSettingsSaving.value = true
        viewModelScope.launch {
            try {
                val res = repository.saveOwnerControlConfig(next, auditAction, prevSummary, newSummary)
                if (res.isSuccess) {
                    _ownerSettingsError.value = null
                    _ownerConfigOverride.value = null
                    showToast("Owner setting saved & logged")
                } else {
                    val errText = res.exceptionOrNull()?.let {
                        MediaPickerHelper.formatUploadThrowable(it, "Unable to save OwnerSettings/master to Firestore.")
                    } ?: "Unable to save OwnerSettings/master to Firestore."
                    _ownerSettingsError.value = "Save failed (kept locally, NOT saved to Firestore): $errText"
                    showToast("Owner setting save failed: $errText")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val errText = MediaPickerHelper.formatUploadThrowable(t, "Unexpected error saving Owner settings.")
                _ownerSettingsError.value = "Save failed (kept locally, NOT saved to Firestore): $errText"
                showToast("Owner setting save failed: $errText")
            } finally {
                _ownerSettingsSaving.value = false
            }
        }
    }

    fun clearCopyrightError() {
        _copyrightError.value = null
    }

    fun submitCopyrightAppeal(claimId: String, appealMessage: String, onDone: (Boolean, String) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            try {
                val res = repository.submitCopyrightAppeal(claimId, appealMessage)
                if (res.isSuccess) {
                    _copyrightError.value = null
                    showToast("Appeal sent to Owner for review.")
                    onDone(true, "Appeal submitted.")
                } else {
                    val err = res.exceptionOrNull()?.let { MediaPickerHelper.formatUploadThrowable(it, "Appeal failed.") } ?: "Appeal failed."
                    _copyrightError.value = err
                    showToast(err)
                    onDone(false, err)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = MediaPickerHelper.formatUploadThrowable(t, "Appeal failed.")
                _copyrightError.value = err
                showToast(err)
                onDone(false, err)
            }
        }
    }

    fun resolveCopyrightClaim(claim: CopyrightClaimRecord, approveClaim: Boolean, ownerNote: String = "") {
        if (!isVerifiedOwner) {
            val msg = "Only the verified Owner can approve or reject copyright claims."
            _copyrightError.value = msg
            showToast(msg)
            return
        }
        viewModelScope.launch {
            try {
                val res = repository.resolveCopyrightClaim(claim, approveClaim, ownerNote)
                if (res.isSuccess) {
                    _copyrightError.value = null
                    showToast(
                        if (approveClaim) "Claim approved — duplicate video blocked & both creators notified."
                        else "Claim rejected — duplicate video approved & made public."
                    )
                } else {
                    val err = res.exceptionOrNull()?.let { MediaPickerHelper.formatUploadThrowable(it, "Could not resolve claim.") } ?: "Could not resolve claim."
                    _copyrightError.value = err
                    showToast(err)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = MediaPickerHelper.formatUploadThrowable(t, "Could not resolve claim.")
                _copyrightError.value = err
                showToast(err)
            }
        }
    }

    fun createOwnerPayment(
        creatorUid: String,
        creatorUsername: String,
        stage: String,
        amountInr: Double,
        scheduledFor: String,
        note: String,
    ) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        val check = OwnerSystemPolicies.validatePaymentAmount(amountInr)
        if (check.isFailure) {
            showToast(check.exceptionOrNull()?.message ?: "Invalid payment amount.")
            return
        }
        viewModelScope.launch {
            val res = repository.createOwnerPaymentRecord(creatorUid, creatorUsername, stage, amountInr, scheduledFor, note)
            showToast(if (res.isSuccess) "Payment record created (no automatic transfer)" else res.exceptionOrNull()?.localizedMessage ?: "Payment failed")
        }
    }

    fun updateOwnerPaymentStatus(payment: OwnerPaymentRecord, newStatus: String, note: String = "") {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.updateOwnerPaymentStatus(payment, newStatus, note)
            showToast(if (res.isSuccess) "Payment marked $newStatus" else res.exceptionOrNull()?.localizedMessage ?: "Update failed")
        }
    }

    fun setUserAccountStatus(targetUid: String, previousStatus: String, newStatus: String) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.updateUserAccountStatus(targetUid, previousStatus, newStatus)
            showToast(if (res.isSuccess) "Account status set to $newStatus" else res.exceptionOrNull()?.localizedMessage ?: "Failed")
        }
    }

    fun setReportStatus(collectionName: String, reportId: String, previousStatus: String, newStatus: String) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.updateReportStatus(collectionName, reportId, previousStatus, newStatus)
            showToast(if (res.isSuccess) "Report marked $newStatus" else res.exceptionOrNull()?.localizedMessage ?: "Failed")
        }
    }

    fun approveAllPendingVideos() {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.autoApprovePendingVideos()
            if (res.isSuccess) {
                val count = res.getOrNull() ?: 0
                showToast(
                    if (count > 0) "Approved $count pending video${if (count == 1) "" else "s"} — live on Home."
                    else "No pending videos left."
                )
            } else {
                showToast(res.exceptionOrNull()?.localizedMessage ?: "Auto-approve failed")
            }
        }
    }

    fun deleteVideoPermanently(video: VideoRecord) {
        if (!isVerifiedOwner) {
            showToast("Only the authorized Owner can permanently delete a video.")
            return
        }
        viewModelScope.launch {
            val res = repository.deleteVideoAsOwner(video.id, video.caption)
            if (res.isSuccess) {
                _recentlyUploadedVideos.value = _recentlyUploadedVideos.value.filterNot { it.id == video.id }
                _serverEngagementCounts.value = _serverEngagementCounts.value - video.id
                refreshProfileVideos()
            }
            showToast(if (res.isSuccess) "Video permanently deleted & removed from Home" else res.exceptionOrNull()?.localizedMessage ?: "Delete failed")
        }
    }

    fun grantAdmin(adminUid: String, email: String, label: String) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.addAdminEntry(adminUid, email, label)
            showToast(if (res.isSuccess) "Admin access granted & logged" else res.exceptionOrNull()?.localizedMessage ?: "Grant failed")
        }
    }

    fun revokeAdmin(adminUid: String) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.removeAdminEntry(adminUid)
            showToast(if (res.isSuccess) "Admin access revoked & logged" else res.exceptionOrNull()?.localizedMessage ?: "Revoke failed")
        }
    }

    fun reviewMonetizationApplication(app: MonetizationApplicationRecord, newStatus: String) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.reviewMonetizationApp(app.id, app.status, newStatus)
            showToast(if (res.isSuccess) "Application marked $newStatus" else res.exceptionOrNull()?.localizedMessage ?: "Update failed")
        }
    }

    fun reviewWithdrawalRequest(withdrawal: WithdrawalRecord, newStatus: String) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.reviewWithdrawal(withdrawal, newStatus)
            showToast(if (res.isSuccess) "Withdrawal marked $newStatus" else res.exceptionOrNull()?.localizedMessage ?: "Update failed")
        }
    }

    fun setFraudFlagResolved(flag: FraudFlagRecord, resolved: Boolean) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.resolveFraudFlag(flag.id, resolved)
            showToast(if (res.isSuccess) "Fraud flag updated" else res.exceptionOrNull()?.localizedMessage ?: "Update failed")
        }
    }

    fun uploadOwnerMedia(
        fileName: String,
        mediaType: String,
        mimeType: String,
        sizeBytes: Long,
        localUriHint: String,
        title: String,
        description: String,
        onProgress: (Float) -> Unit = {},
        context: Context? = null,
        onComplete: (Boolean, String, Boolean) -> Unit = { _, _, _ -> },
    ) {
        if (!isVerifiedOwner) {
            onComplete(false, "Owner authorization required.", false)
            return
        }
        val appContext = context?.applicationContext
        viewModelScope.launch {
            try {
                val res = repository.uploadOwnerMediaRecord(
                    fileName = fileName,
                    mediaType = mediaType,
                    mimeType = mimeType,
                    sizeBytes = sizeBytes,
                    localUriHint = localUriHint,
                    title = title,
                    description = description,
                    active = false,
                    onProgress = onProgress,
                    appContext = appContext,
                )
                if (res.isSuccess) {
                    val outcome = res.getOrThrow()
                    showToast(
                        if (outcome.storageSynced) "Owner media synced to Firebase Storage (inactive by default)."
                        else "Media record saved (inactive). ${outcome.storageNote}"
                    )
                    onComplete(true, outcome.mediaId, outcome.storageSynced)
                } else {
                    val err = res.exceptionOrNull()
                    val msg = if (com.example.ui.util.VideoCompressor.isCloudinarySizeLimitError(err)) {
                        com.example.ui.util.VideoCompressor.VIDEO_TOO_BIG_MESSAGE
                    } else {
                        err?.let { MediaPickerHelper.formatUploadThrowable(it, "Upload failed.") } ?: "Upload failed."
                    }
                    showToast(msg)
                    onComplete(false, msg, false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val msg = if (com.example.ui.util.VideoCompressor.isCloudinarySizeLimitError(t)) {
                    com.example.ui.util.VideoCompressor.VIDEO_TOO_BIG_MESSAGE
                } else {
                    MediaPickerHelper.formatUploadThrowable(t, "Upload failed.")
                }
                showToast(msg)
                onComplete(false, msg, false)
            }
        }
    }

    fun updateOwnerMediaDetails(media: OwnerMediaRecord, title: String, description: String, active: Boolean) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.updateOwnerMediaDetails(media, title, description, active)
            showToast(if (res.isSuccess) "Media updated & logged" else res.exceptionOrNull()?.localizedMessage ?: "Update failed")
        }
    }

    private fun todayDateLabel(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date())

    fun softDeleteOwnerMedia(media: OwnerMediaRecord) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.softDeleteOwnerMedia(media, todayDateLabel())
            showToast(if (res.isSuccess) "Moved to Deleted (recoverable)" else res.exceptionOrNull()?.localizedMessage ?: "Delete failed")
        }
    }

    fun restoreOwnerMedia(media: OwnerMediaRecord) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.restoreOwnerMedia(media, todayDateLabel())
            showToast(if (res.isSuccess) "Media restored & logged" else res.exceptionOrNull()?.localizedMessage ?: "Restore failed")
        }
    }

    fun permanentlyDeleteOwnerMedia(media: OwnerMediaRecord) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.permanentlyDeleteOwnerMedia(media, todayDateLabel())
            showToast(if (res.isSuccess) "Media permanently deleted & logged" else res.exceptionOrNull()?.localizedMessage ?: "Delete failed")
        }
    }

    fun updateAdCampaignControl(
        ad: AdRecord,
        campaignStatus: String,
        startDate: String = ad.startDate,
        endDate: String = ad.endDate,
        dailyLimit: Long = ad.dailyLimit,
        totalLimit: Long = ad.totalLimit,
    ) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.updateAdCampaignControl(ad, campaignStatus, startDate, endDate, dailyLimit, totalLimit)
            showToast(if (res.isSuccess) "Campaign updated: ${campaignStatus.uppercase()}" else res.exceptionOrNull()?.localizedMessage ?: "Update failed")
        }
    }

    fun bulkPauseAdCampaigns(ads: List<AdRecord>) {
        if (!isVerifiedOwner || ads.isEmpty()) return
        viewModelScope.launch {
            val res = repository.bulkPauseAds(ads)
            showToast(if (res.isSuccess) "Paused ${ads.size} selected campaigns" else res.exceptionOrNull()?.localizedMessage ?: "Bulk pause failed")
        }
    }

    fun bulkDeleteAdCampaigns(ads: List<AdRecord>) {
        if (!isVerifiedOwner || ads.isEmpty()) return
        viewModelScope.launch {
            val res = repository.bulkDeleteAds(ads, todayDateLabel())
            showToast(if (res.isSuccess) "Removed ${ads.size} selected campaigns (logged & recoverable)" else res.exceptionOrNull()?.localizedMessage ?: "Bulk delete failed")
        }
    }

    fun restoreAdCampaign(ad: AdRecord) {
        if (!isVerifiedOwner) return
        viewModelScope.launch {
            val res = repository.restoreAdCampaign(ad, todayDateLabel())
            showToast(if (res.isSuccess) "Campaign restored as PAUSED" else res.exceptionOrNull()?.localizedMessage ?: "Restore failed")
        }
    }

    fun uploadAndCreateOwnerAd(
        title: String,
        targetUrl: String,
        startDate: String,
        endDate: String,
        localUriString: String,
        mimeType: String,
        fileName: String,
        sizeBytes: Long,
        context: Context?,
        onProgress: (Float?, String) -> Unit = { _, _ -> },
        onComplete: (Boolean, String) -> Unit = { _, _ -> },
    ) {
        if (!isVerifiedOwner) {
            onComplete(false, "Owner authorization required.")
            return
        }
        val appContext = context?.applicationContext
        viewModelScope.launch {
            try {
                val res = repository.createOwnerAd(
                    title = title,
                    targetUrl = targetUrl,
                    startDate = startDate,
                    endDate = endDate,
                    localUriString = localUriString,
                    mimeType = mimeType,
                    fileName = fileName,
                    sizeBytes = sizeBytes,
                    appContext = appContext,
                    onProgress = onProgress,
                )
                if (res.isSuccess) {
                    showToast("Ad uploaded & set ACTIVE!")
                    onComplete(true, "Ad uploaded & set ACTIVE!")
                } else {
                    val msg = res.exceptionOrNull()?.message ?: "Ad upload failed."
                    showToast(msg)
                    onComplete(false, msg)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                val msg = com.example.ui.util.MediaPickerHelper.formatUploadThrowable(t, "Ad upload failed.")
                showToast(msg)
                onComplete(false, msg)
            }
        }
    }

    fun toggleOwnerAdActive(ad: AdRecord, active: Boolean) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.toggleOwnerAdActive(ad, active)
            showToast(if (res.isSuccess) "Ad ${if (active) "activated" else "paused"}" else res.exceptionOrNull()?.localizedMessage ?: "Update failed")
        }
    }

    fun deleteOwnerAd(ad: AdRecord) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.deleteOwnerAd(ad, todayDateLabel())
            showToast(if (res.isSuccess) "Ad deleted & logged" else res.exceptionOrNull()?.localizedMessage ?: "Delete failed")
        }
    }

    fun recordAdImpression(ad: AdRecord) {
        viewModelScope.launch {
            repository.recordAdEvent(ad.id, "impression", ad.impressions)
        }
    }

    fun recordAdClick(ad: AdRecord) {
        viewModelScope.launch {
            repository.recordAdEvent(ad.id, "click", ad.clicks)
        }
    }

    fun recordAdSkip(ad: AdRecord) {
        viewModelScope.launch {
            repository.recordAdEvent(ad.id, "skip", ad.skipCount)
        }
    }

    // --- Owner Music Library Management ---

    fun addMusicTrack(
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
        context: Context? = null,
        onComplete: (Boolean, String) -> Unit = { _, _ -> },
    ) {
        if (!isVerifiedOwner) {
            onComplete(false, "Only the authorized Owner can manage the music library.")
            return
        }
        val appContext = context?.applicationContext
        viewModelScope.launch {
            try {
                val res = repository.addMusicTrack(
                    title = title,
                    singer = singer,
                    languageCode = languageCode,
                    languageName = languageName,
                    category = category,
                    durationSec = durationSec,
                    audioUriOrUrl = audioUriOrUrl,
                    audioMimeType = audioMimeType,
                    audioSizeBytes = audioSizeBytes,
                    coverUriOrUrl = coverUriOrUrl,
                    coverMimeType = coverMimeType,
                    coverSizeBytes = coverSizeBytes,
                    licenseNote = licenseNote,
                    copyrightConfirmed = copyrightConfirmed,
                    active = active,
                    onProgress = onProgress,
                    appContext = appContext,
                )
                if (res.isSuccess) {
                    val (id, synced) = res.getOrThrow()
                    val msg = if (synced) "Song added & synced to Music Library." else "Song metadata saved (audio URL not cloud-synced)."
                    showToast(msg)
                    onComplete(true, id)
                } else {
                    val err = res.exceptionOrNull()?.let { MediaPickerHelper.formatUploadThrowable(it, "Failed to add song.") } ?: "Failed to add song."
                    showToast(err)
                    onComplete(false, err)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = MediaPickerHelper.formatUploadThrowable(t, "Failed to add song.")
                showToast(err)
                onComplete(false, err)
            }
        }
    }

    fun updateMusicTrack(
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
        context: Context? = null,
        onComplete: (Boolean, String) -> Unit = { _, _ -> },
    ) {
        if (!isVerifiedOwner) {
            onComplete(false, "Only the authorized Owner can edit music tracks.")
            return
        }
        val appContext = context?.applicationContext
        viewModelScope.launch {
            try {
                val res = repository.updateMusicTrack(
                    track = track,
                    title = title,
                    singer = singer,
                    languageCode = languageCode,
                    languageName = languageName,
                    category = category,
                    durationSec = durationSec,
                    audioUriOrUrl = audioUriOrUrl,
                    audioMimeType = audioMimeType,
                    audioSizeBytes = audioSizeBytes,
                    coverUriOrUrl = coverUriOrUrl,
                    coverMimeType = coverMimeType,
                    coverSizeBytes = coverSizeBytes,
                    licenseNote = licenseNote,
                    copyrightConfirmed = copyrightConfirmed,
                    active = active,
                    onProgress = onProgress,
                    appContext = appContext,
                )
                if (res.isSuccess) {
                    showToast("Song updated & logged.")
                    onComplete(true, track.id)
                } else {
                    val err = res.exceptionOrNull()?.let { MediaPickerHelper.formatUploadThrowable(it, "Failed to update song.") } ?: "Failed to update song."
                    showToast(err)
                    onComplete(false, err)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = MediaPickerHelper.formatUploadThrowable(t, "Failed to update song.")
                showToast(err)
                onComplete(false, err)
            }
        }
    }

    fun toggleMusicTrackActive(track: MusicTrackRecord, nextActive: Boolean) {
        updateMusicTrack(
            track = track,
            title = track.title,
            singer = track.singer,
            languageCode = track.languageCode,
            languageName = track.languageName,
            category = track.category,
            durationSec = track.durationSec,
            audioUriOrUrl = track.audioUrl,
            audioMimeType = "",
            audioSizeBytes = 0L,
            coverUriOrUrl = track.coverUrl,
            coverMimeType = "",
            coverSizeBytes = 0L,
            licenseNote = track.licenseNote,
            copyrightConfirmed = track.copyrightConfirmed,
            active = nextActive,
        )
    }

    fun deleteMusicTrack(track: MusicTrackRecord) {
        if (!isVerifiedOwner) {
            showToast("Only the authorized Owner can remove music tracks.")
            return
        }
        viewModelScope.launch {
            val res = repository.deleteMusicTrack(track)
            showToast(
                if (res.isSuccess) "Removed \"${track.title}\" from Music Library."
                else res.exceptionOrNull()?.localizedMessage ?: "Failed to remove song."
            )
        }
    }

    // --- App Update Actions ---

    fun dismissOptionalUpdateDialog() {
        _optionalUpdateDismissedThisSession.value = true
    }

    fun clearUpdatePublishError() {
        _updatePublishError.value = null
    }

    fun publishAppUpdate(
        versionCode: Long,
        versionName: String,
        updateMessage: String,
        downloadUrl: String,
        mandatory: Boolean,
        notifyAllUsers: Boolean,
        enabled: Boolean = true,
        onComplete: (Boolean, String) -> Unit = { _, _ -> },
    ) {
        if (!isVerifiedOwner) {
            val msg = "Only the verified Owner can publish app updates."
            _updatePublishError.value = msg
            onComplete(false, msg)
            return
        }
        _updatePublishBusy.value = true
        _updatePublishError.value = null
        viewModelScope.launch {
            try {
                val res = repository.publishAppUpdate(
                    versionCode = versionCode,
                    versionName = versionName,
                    updateMessage = updateMessage,
                    downloadUrl = downloadUrl,
                    mandatory = mandatory,
                    notifyAllUsers = notifyAllUsers,
                    enabled = enabled,
                )
                if (res.isSuccess) {
                    val count = res.getOrDefault(0)
                    val msg = if (notifyAllUsers) {
                        "Update v$versionName published & sent to $count user(s) in-app."
                    } else {
                        "Update v$versionName published."
                    }
                    showToast(msg)
                    onComplete(true, msg)
                } else {
                    val err = res.exceptionOrNull()?.let {
                        MediaPickerHelper.formatUploadThrowable(it, "Failed to publish update.")
                    } ?: "Failed to publish update."
                    _updatePublishError.value = err
                    showToast(err)
                    onComplete(false, err)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = MediaPickerHelper.formatUploadThrowable(t, "Failed to publish update.")
                _updatePublishError.value = err
                showToast(err)
                onComplete(false, err)
            } finally {
                _updatePublishBusy.value = false
            }
        }
    }

    // --- Developer Permission Actions ---

    fun clearDeveloperError() {
        _developerError.value = null
    }

    fun addDeveloper(
        emailOrUsername: String,
        label: String,
        allowMonetizationControl: Boolean,
        allowFeatureControls: Boolean = false,
        onComplete: (Boolean, String) -> Unit = { _, _ -> },
    ) {
        if (!isVerifiedOwner) {
            val msg = "Only the verified Owner can add Developers."
            _developerError.value = msg
            onComplete(false, msg)
            return
        }
        _developerError.value = null
        viewModelScope.launch {
            try {
                val res = repository.addDeveloperByEmailOrUsername(
                    rawInput = emailOrUsername,
                    label = label,
                    allowMonetizationControl = allowMonetizationControl,
                    allowFeatureControls = allowFeatureControls,
                )
                if (res.isSuccess) {
                    val dev = res.getOrThrow()
                    val who = dev.email.ifBlank { "@${dev.username}" }
                    val msg = "Developer access granted to $who."
                    showToast(msg)
                    onComplete(true, msg)
                } else {
                    val err = res.exceptionOrNull()?.let {
                        MediaPickerHelper.formatUploadThrowable(it, "Failed to add Developer.")
                    } ?: "Failed to add Developer."
                    _developerError.value = err
                    showToast(err)
                    onComplete(false, err)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = MediaPickerHelper.formatUploadThrowable(t, "Failed to add Developer.")
                _developerError.value = err
                showToast(err)
                onComplete(false, err)
            }
        }
    }

    fun setDeveloperMonetizationAllowed(dev: DeveloperEntryRecord, allow: Boolean) {
        if (!isVerifiedOwner) {
            val msg = "Only the verified Owner can change Developer permissions."
            _developerError.value = msg
            showToast(msg)
            return
        }
        viewModelScope.launch {
            val res = repository.updateDeveloperMonetizationPermission(dev, allow)
            if (res.isSuccess) {
                _developerError.value = null
                showToast(
                    if (allow) "Monetization toggle allowed for ${dev.email.ifBlank { dev.username }}."
                    else "Monetization toggle locked for ${dev.email.ifBlank { dev.username }}."
                )
            } else {
                val err = res.exceptionOrNull()?.localizedMessage ?: "Failed to update Developer permission."
                _developerError.value = err
                showToast(err)
            }
        }
    }

    fun removeDeveloper(dev: DeveloperEntryRecord) {
        if (!isVerifiedOwner) {
            val msg = "Only the verified Owner can remove Developers."
            _developerError.value = msg
            showToast(msg)
            return
        }
        if (AppUpdateAndRoleHelper.isProtectedOwnerEntry(dev)) {
            _developerError.value = "Owner cannot be removed."
            showToast("Owner cannot be removed.")
            return
        }
        viewModelScope.launch {
            val res = repository.removeDeveloper(dev)
            if (res.isSuccess) {
                _developerError.value = null
                showToast("Developer access removed for ${dev.email.ifBlank { dev.username }}.")
            } else {
                val err = res.exceptionOrNull()?.localizedMessage ?: "Failed to remove Developer."
                _developerError.value = err
                showToast(err)
            }
        }
    }

    fun toggleMonetizationForRole(enabled: Boolean) {
        val current = ownerControlConfig.value
        if (isVerifiedOwner) {
            updateOwnerConfig(
                next = current.copy(
                    monetizationEnabled = enabled,
                    monetizationStatus = if (enabled) "on" else "off",
                ),
                auditAction = "toggle_monetization",
                prevSummary = if (current.monetizationEnabled) "on" else "off",
                newSummary = if (enabled) "on" else "off",
            )
            return
        }
        if (!canControlMonetization.value) {
            val msg = "Only the Owner (or a Developer with Monetization permission) can change this switch."
            _ownerSettingsError.value = msg
            showToast(msg)
            return
        }
        _ownerConfigOverride.value = current.copy(
            monetizationEnabled = enabled,
            monetizationStatus = if (enabled) "on" else "off",
        )
        _ownerSettingsError.value = null
        _ownerSettingsSaving.value = true
        viewModelScope.launch {
            try {
                val res = repository.saveMonetizationSwitchAsDeveloper(enabled)
                if (res.isSuccess) {
                    _ownerConfigOverride.value = null
                    showToast("Monetization turned ${if (enabled) "ON" else "OFF"}.")
                } else {
                    val err = res.exceptionOrNull()?.let {
                        MediaPickerHelper.formatUploadThrowable(it, "Could not update monetization switch.")
                    } ?: "Could not update monetization switch."
                    _ownerSettingsError.value = "Save failed (NOT reverted): $err"
                    showToast(err)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = MediaPickerHelper.formatUploadThrowable(t, "Could not update monetization switch.")
                _ownerSettingsError.value = "Save failed (NOT reverted): $err"
                showToast(err)
            } finally {
                _ownerSettingsSaving.value = false
            }
        }
    }

    fun setDeveloperFeatureControlAllowed(dev: DeveloperEntryRecord, allow: Boolean) {
        if (!isVerifiedOwner) {
            val msg = "Only the verified Owner can change Developer permissions."
            _developerError.value = msg
            showToast(msg)
            return
        }
        viewModelScope.launch {
            val res = repository.updateDeveloperFeaturePermission(dev, allow)
            if (res.isSuccess) {
                _developerError.value = null
                showToast(
                    if (allow) "Feature controls allowed for ${dev.email.ifBlank { dev.username }}."
                    else "Feature controls locked for ${dev.email.ifBlank { dev.username }}."
                )
            } else {
                val err = res.exceptionOrNull()?.localizedMessage ?: "Failed to update Developer permission."
                _developerError.value = err
                showToast(err)
            }
        }
    }

    fun toggleFeatureSwitchForRole(fieldKey: String, enabled: Boolean, label: String = fieldKey) {
        val current = ownerControlConfig.value
        val updated = when (fieldKey) {
            "musicLibraryEnabled" -> current.copy(musicLibraryEnabled = enabled)
            "videoUploadsEnabled" -> current.copy(videoUploadsEnabled = enabled)
            "commentsEnabled" -> current.copy(commentsEnabled = enabled)
            "likesEnabled" -> current.copy(likesEnabled = enabled)
            "sharingEnabled" -> current.copy(sharingEnabled = enabled)
            "notificationsEnabled" -> current.copy(notificationsEnabled = enabled)
            "appUpdatesEnabled" -> current.copy(appUpdatesEnabled = enabled)
            "downloadsEnabled" -> current.copy(downloadsEnabled = enabled)
            "spellCheckEnabled" -> current.copy(spellCheckEnabled = enabled)
            "creatorCenterEnabled" -> current.copy(creatorCenterEnabled = enabled)
            "copyrightCheckEnabled" -> current.copy(copyrightCheckEnabled = enabled)
            "safeSearchEnabled" -> current.copy(safeSearchEnabled = enabled)
            else -> {
                showToast("Unknown feature control: $fieldKey")
                return
            }
        }
        if (isVerifiedOwner) {
            updateOwnerConfig(
                next = updated,
                auditAction = "toggle_$fieldKey",
                prevSummary = if (enabled) "off" else "on",
                newSummary = if (enabled) "on" else "off",
            )
            return
        }
        if (!canControlFeatures.value) {
            val msg = "Only the Owner (or a Developer granted Feature Control permission) can toggle $label."
            _ownerSettingsError.value = msg
            showToast(msg)
            return
        }
        _ownerConfigOverride.value = updated
        _ownerSettingsError.value = null
        _ownerSettingsSaving.value = true
        viewModelScope.launch {
            try {
                val res = repository.saveFeatureToggleAsDeveloper(fieldKey, enabled)
                if (res.isSuccess) {
                    _ownerConfigOverride.value = null
                    showToast("$label turned ${if (enabled) "ON" else "OFF"}.")
                } else {
                    val err = res.exceptionOrNull()?.let {
                        MediaPickerHelper.formatUploadThrowable(it, "Could not update $label.")
                    } ?: "Could not update $label."
                    _ownerSettingsError.value = "Save failed (NOT reverted): $err"
                    showToast(err)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = MediaPickerHelper.formatUploadThrowable(t, "Could not update $label.")
                _ownerSettingsError.value = "Save failed (NOT reverted): $err"
                showToast(err)
            } finally {
                _ownerSettingsSaving.value = false
            }
        }
    }

    fun toggleMonetizationGroupSwitchForRole(fieldKey: String, enabled: Boolean, label: String = fieldKey) {
        val current = ownerControlConfig.value
        val updated = when (fieldKey) {
            "monetizationEnabled" -> current.copy(
                monetizationEnabled = enabled,
                monetizationStatus = if (enabled) "on" else "off",
            )
            "advertisementsEnabled" -> current.copy(advertisementsEnabled = enabled)
            "creatorPaymentsEnabled" -> current.copy(creatorPaymentsEnabled = enabled)
            else -> {
                showToast("Unknown monetization control: $fieldKey")
                return
            }
        }
        if (isVerifiedOwner) {
            updateOwnerConfig(
                next = updated,
                auditAction = "toggle_$fieldKey",
                prevSummary = if (enabled) "off" else "on",
                newSummary = if (enabled) "on" else "off",
            )
            return
        }
        if (!canControlMonetization.value) {
            val msg = "Only the Owner (or a Developer granted Monetization permission) can toggle $label."
            _ownerSettingsError.value = msg
            showToast(msg)
            return
        }
        _ownerConfigOverride.value = updated
        _ownerSettingsError.value = null
        _ownerSettingsSaving.value = true
        viewModelScope.launch {
            try {
                val res = repository.saveMonetizationFieldAsDeveloper(fieldKey, enabled)
                if (res.isSuccess) {
                    _ownerConfigOverride.value = null
                    showToast("$label turned ${if (enabled) "ON" else "OFF"}.")
                } else {
                    val err = res.exceptionOrNull()?.let {
                        MediaPickerHelper.formatUploadThrowable(it, "Could not update $label.")
                    } ?: "Could not update $label."
                    _ownerSettingsError.value = "Save failed (NOT reverted): $err"
                    showToast(err)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = MediaPickerHelper.formatUploadThrowable(t, "Could not update $label.")
                _ownerSettingsError.value = "Save failed (NOT reverted): $err"
                showToast(err)
            } finally {
                _ownerSettingsSaving.value = false
            }
        }
    }
}

