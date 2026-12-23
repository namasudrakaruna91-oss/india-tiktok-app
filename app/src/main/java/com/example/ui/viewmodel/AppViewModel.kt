package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdEventRecord
import com.example.data.AdRecord
import com.example.data.AdminEntryRecord
import com.example.data.AppDownloadRecord
import com.example.data.AppReleaseRecord
import com.example.data.CommentRecord
import com.example.data.ControlAuditLogRecord
import com.example.data.FeatureFlagRecord
import com.example.data.FollowRecord
import com.example.data.FraudFlagRecord
import com.example.data.HashtagRecord
import com.example.data.IndiaTikTokRepository
import com.example.data.LanguageRecord
import com.example.data.MonetizationApplicationRecord
import com.example.data.MonetizationMilestoneRecord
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
import com.example.data.UiState
import com.example.data.UserRecord
import com.example.data.VideoRecord
import com.example.data.WithdrawalRecord
import com.example.data.unwrapFirestoreUiState
import com.example.auth.refreshEmailVerificationStatus
import com.example.auth.sendFirebaseEmailVerification
import com.example.ui.util.FeedAndSocialHelpers
import com.example.ui.util.PaginatedFeedSlice
import com.example.ui.util.VideoPlaybackTelemetry
import com.google.firebase.auth.auth
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UploadState {
    data object Idle : UploadState
    data class Uploading(val progress: Float? = null, val stage: String = "Preparing upload…") : UploadState
    data class Success(
        val videoId: String,
        val storageSynced: Boolean = false,
        val storageNote: String = "",
    ) : UploadState
    data class Error(val message: String) : UploadState
}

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

    val feedVideos: StateFlow<List<VideoRecord>> = approvedVideosRemote
        .combine(MutableStateFlow(Unit)) { state, _ ->
            val remote = (state as? UiState.Success)?.data.orEmpty().filter { it.status == "approved" }
            val combined = if (remote.isNotEmpty()) remote + SeedCatalog.licensedPreviewVideos
            else SeedCatalog.licensedPreviewVideos
            FeedAndSocialHelpers.deduplicateVideos(combined)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SeedCatalog.licensedPreviewVideos)

    val paginatedFeedSlice: StateFlow<PaginatedFeedSlice> = combine(feedVideos, _feedPageCount) { all, pageCount ->
        FeedAndSocialHelpers.deduplicateAndPaginateVideos(
            videos = all,
            pageSize = FeedAndSocialHelpers.DEFAULT_FEED_PAGE_SIZE,
            pageCount = pageCount,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        FeedAndSocialHelpers.deduplicateAndPaginateVideos(SeedCatalog.licensedPreviewVideos),
    )

    val myVideos: StateFlow<UiState<List<VideoRecord>>> =
        repository.observeMyVideos(currentUserId)
            .unwrapFirestoreUiState("Failed to load your videos")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val moderationVideos: StateFlow<UiState<List<VideoRecord>>> =
        (if (isVerifiedOwner) repository.observeAllVideosForModeration() else repository.observeMyVideos(currentUserId))
            .unwrapFirestoreUiState("Failed to load moderation queue")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val profiles: StateFlow<List<ProfileRecord>> =
        repository.observeProfiles()
            .unwrapFirestoreUiState("Failed to load creators")
            .combine(MutableStateFlow(Unit)) { st, _ ->
                (st as? UiState.Success)?.data.orEmpty()
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val hashtags: StateFlow<List<HashtagRecord>> =
        repository.observeHashtags()
            .unwrapFirestoreUiState("Failed to load hashtags")
            .combine(MutableStateFlow(Unit)) { st, _ ->
                (st as? UiState.Success)?.data.orEmpty()
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val likedVideoIds: StateFlow<Set<String>> =
        repository.observeMyLikes(currentUserId)
            .unwrapFirestoreUiState("Failed to load likes")
            .combine(MutableStateFlow(Unit)) { st, _ -> (st as? UiState.Success)?.data.orEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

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

    // Music Library (starts empty — strictly real Owner-added tracks; no fake songs)
    val musicTracks: StateFlow<List<MusicTrackRecord>> =
        repository.observeMusicTracks(activeOnly = true)
            .unwrapFirestoreUiState("Failed to load music library")
            .combine(MutableStateFlow(Unit)) { st, _ ->
                (st as? UiState.Success)?.data.orEmpty()
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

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

    val ownerControlConfig: StateFlow<OwnerControlConfigRecord> =
        (if (isVerifiedOwner) repository.observeOwnerControlConfig() else MutableStateFlow(OwnerSystemPolicies.defaultConfig()))
            .unwrapFirestoreUiState("Failed to load Owner settings")
            .combine(MutableStateFlow(Unit)) { st, _ ->
                (st as? UiState.Success)?.data ?: OwnerSystemPolicies.defaultConfig()
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), OwnerSystemPolicies.defaultConfig())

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


    init {
        viewModelScope.launch {
            repository.ensureUserAndProfile(
                email = currentUserEmail,
                displayName = currentUserDisplayName,
            )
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

    fun resetUploadState() { _uploadState.value = UploadState.Idle }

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
        if (videoId.isBlank() || !inFlightLikes.add(videoId)) return
        val liked = videoId in likedVideoIds.value
        val isApproved = feedVideos.value.any { it.id == videoId && it.status == "approved" }
        viewModelScope.launch {
            try {
                val res = repository.toggleLike(videoId, liked, updateCounter = isApproved)
                if (res.isFailure) showToast(res.exceptionOrNull()?.localizedMessage ?: "Failed to update like")
            } finally {
                inFlightLikes.remove(videoId)
            }
        }
    }

    fun toggleSave(videoId: String) {
        if (videoId.isBlank() || !inFlightSaves.add(videoId)) return
        val saved = videoId in savedVideoIds.value
        val isApproved = feedVideos.value.any { it.id == videoId && it.status == "approved" }
        viewModelScope.launch {
            try {
                val res = repository.toggleSave(videoId, saved, updateCounter = isApproved)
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
        val isApproved = feedVideos.value.any { it.id == videoId && it.status == "approved" }
        _comments.value = previous.filterNot { it.id == commentId }
        viewModelScope.launch {
            val res = repository.deleteComment(commentId, videoId, updateCounter = isApproved)
            if (res.isSuccess) {
                showToast("Comment deleted")
            } else {
                _comments.value = previous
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
        val clean = body.trim()
        if (clean.isEmpty()) return
        val me = (currentUser.value as? UiState.Success)?.data
        val handle = me?.username ?: currentUserEmail.substringBefore("@").ifBlank { "creator" }
        val display = me?.displayName ?: currentUserDisplayName
        val isApproved = feedVideos.value.any { it.id == videoId && it.status == "approved" }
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
        viewModelScope.launch {
            val res = repository.addComment(
                videoId = videoId,
                username = handle,
                displayName = display,
                body = clean,
                parentCommentId = parentCommentId,
                updateCounter = isApproved,
            )
            if (res.isSuccess) {
                showToast("Comment posted")
            } else {
                _comments.value = _comments.value.filterNot { it.id == tempId }
                showToast(res.exceptionOrNull()?.localizedMessage ?: "Comment failed")
            }
        }
    }

    fun recordShare(videoId: String) {
        viewModelScope.launch {
            val res = repository.incrementShareCount(videoId)
            if (res.isFailure) {
                showToast(res.exceptionOrNull()?.localizedMessage ?: "Could not update share count")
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
    ) {
        val isPhoto = mediaType.equals("photo", ignoreCase = true)
        if (!isPhoto) {
            val durErr = com.example.data.FirebaseStorageHelper.validateVideoDuration(durationSec)
                .exceptionOrNull()?.localizedMessage
            if (durErr != null) {
                _uploadState.value = UploadState.Error(durErr)
                _videoTelemetry.value = _videoTelemetry.value.copy(lastUploadStatus = "Blocked: $durErr")
                showToast(durErr)
                return
            }
        }
        val me = (currentUser.value as? UiState.Success)?.data
        val label = if (isPhoto) "photo" else "video"
        _uploadState.value = UploadState.Uploading(progress = null, stage = "Preparing $label upload…")
        _videoTelemetry.value = _videoTelemetry.value.copy(
            lastUploadStatus = "Uploading $label…",
        )
        viewModelScope.launch {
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
                durationSec = if (isPhoto) 0L else durationSec,
                musicId = musicId,
                songTitle = songTitle,
                singerName = singerName,
                onProgress = { progress, stage ->
                    _uploadState.value = UploadState.Uploading(progress = progress, stage = stage)
                },
            )
            if (res.isSuccess) {
                val outcome = res.getOrThrow()
                _selectedMusicForUpload.value = null
                _uploadState.value = UploadState.Success(
                    videoId = outcome.videoId,
                    storageSynced = outcome.storageSynced,
                    storageNote = outcome.storageNote,
                )
                val statusText = if (outcome.storageSynced) {
                    "Uploaded & synced to cloud (pending) · ID: ${outcome.videoId}"
                } else {
                    "Saved locally — NOT synced to cloud (pending) · ID: ${outcome.videoId}"
                }
                _videoTelemetry.value = _videoTelemetry.value.copy(
                    uploadedThisSession = outcome.storageSynced,
                    lastUploadStatus = statusText,
                )
                showToast(
                    if (outcome.storageSynced) "Uploaded & synced to cloud (pending Owner approval)"
                    else "Saved metadata only — NOT uploaded to cloud. Check Storage bucket or limits."
                )
            } else {
                val err = res.exceptionOrNull()?.localizedMessage ?: "Upload failed. Please check connection and try again."
                _uploadState.value = UploadState.Error(err)
                _videoTelemetry.value = _videoTelemetry.value.copy(
                    lastUploadStatus = "Upload failed: $err",
                    errorMessage = err,
                )
                showToast(err)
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
    ) {
        viewModelScope.launch {
            val res = repository.uploadMyAvatar(localUriString, mimeType, sizeBytes, onProgress)
            if (res.isSuccess) {
                val out = res.getOrThrow()
                showToast("Profile photo uploaded & synced.")
                onComplete(true, out.avatarUrl)
            } else {
                val msg = res.exceptionOrNull()?.localizedMessage ?: "Profile photo upload failed."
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

    fun updateOwnerConfig(
        next: OwnerControlConfigRecord,
        auditAction: String,
        prevSummary: String,
        newSummary: String,
    ) {
        if (!isVerifiedOwner) {
            showToast("Owner authorization required.")
            return
        }
        viewModelScope.launch {
            val res = repository.saveOwnerControlConfig(next, auditAction, prevSummary, newSummary)
            showToast(if (res.isSuccess) "Owner setting saved & logged" else res.exceptionOrNull()?.localizedMessage ?: "Setting update failed")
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

    fun deleteVideoPermanently(video: VideoRecord) {
        if (!isVerifiedOwner) {
            showToast("Only the authorized Owner can permanently delete a video.")
            return
        }
        viewModelScope.launch {
            val res = repository.deleteVideoAsOwner(video.id, video.caption)
            showToast(if (res.isSuccess) "Video permanently deleted & logged" else res.exceptionOrNull()?.localizedMessage ?: "Delete failed")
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
        onComplete: (Boolean, String, Boolean) -> Unit = { _, _, _ -> },
    ) {
        if (!isVerifiedOwner) {
            onComplete(false, "Owner authorization required.", false)
            return
        }
        viewModelScope.launch {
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
            )
            if (res.isSuccess) {
                val outcome = res.getOrThrow()
                showToast(
                    if (outcome.storageSynced) "Owner media synced to Firebase Storage (inactive by default)."
                    else "Media record saved (inactive). ${outcome.storageNote}"
                )
                onComplete(true, outcome.mediaId, outcome.storageSynced)
            } else {
                val msg = res.exceptionOrNull()?.localizedMessage ?: "Upload failed."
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
        onComplete: (Boolean, String) -> Unit = { _, _ -> },
    ) {
        if (!isVerifiedOwner) {
            onComplete(false, "Only the authorized Owner can manage the music library.")
            return
        }
        viewModelScope.launch {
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
            )
            if (res.isSuccess) {
                val (id, synced) = res.getOrThrow()
                val msg = if (synced) "Song added & synced to Music Library." else "Song metadata saved (audio URL not cloud-synced)."
                showToast(msg)
                onComplete(true, id)
            } else {
                val err = res.exceptionOrNull()?.localizedMessage ?: "Failed to add song."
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
        onComplete: (Boolean, String) -> Unit = { _, _ -> },
    ) {
        if (!isVerifiedOwner) {
            onComplete(false, "Only the authorized Owner can edit music tracks.")
            return
        }
        viewModelScope.launch {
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
            )
            if (res.isSuccess) {
                showToast("Song updated & logged.")
                onComplete(true, track.id)
            } else {
                val err = res.exceptionOrNull()?.localizedMessage ?: "Failed to update song."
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
}

