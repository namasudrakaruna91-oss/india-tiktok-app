package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.CommentRecord
import com.example.data.FirebaseStorageHelper
import com.example.data.MusicSearchUiState
import com.example.ui.util.AppSafetyAndLanguageHelper
import com.example.ui.util.FeedAndSocialHelpers
import com.example.ui.util.MediaDownloader
import com.example.ui.util.MusicPreviewPlayer
import com.example.ui.util.SearchEngine
import com.example.ui.util.SearchFilter
import com.example.ui.util.SearchSuggestionKind
import com.example.ui.util.SoundEffectsManager
import com.example.ui.util.VideoThumbnailImage
import com.example.ui.util.formatDurationSeconds
import com.example.data.SeedCatalog
import com.example.data.UiState
import com.example.data.VideoRecord
import kotlinx.coroutines.launch
import com.example.ui.components.IndiaTikTokLoadingView
import com.example.ui.components.IndiaTikTokLogo
import com.example.ui.components.IndiaTikTokLogoHeader
import com.example.ui.components.IndiaTikTokLogoSize
import com.example.ui.components.QrCodeView
import com.example.ui.components.VerticalVideoPlayer
import com.example.ui.components.VideoGridCard
import com.example.ui.components.VideoSharePanel
import com.example.data.AdRecord
import com.example.ui.components.InterstitialAdOverlay
import com.example.ui.components.formatCount
import com.example.ui.components.resolvePosterDrawable
import com.example.ui.navigation.AppRoute
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.NoirBackground
import com.example.ui.theme.NoirBorder
import com.example.ui.theme.NoirSurface
import com.example.ui.theme.NoirSurfaceElevated
import com.example.ui.theme.NoirTextMuted
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.NoirTextSecondary
import com.example.ui.util.OwnerAdPlaybackHelper
import com.example.ui.util.ShortsPlayerHelper
import com.example.ui.viewmodel.AppViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerticalFeedScreen(
    vm: AppViewModel,
    videos: List<VideoRecord>,
    onNavigate: (AppRoute, String) -> Unit,
    initialVideoId: String = "",
    hasMorePages: Boolean = false,
    isLoading: Boolean = false,
    onLoadMore: () -> Unit = {},
) {
    val likedIds by vm.likedVideoIds.collectAsState()
    val likedCommentIds by vm.likedCommentIds.collectAsState()
    val savedIds by vm.savedVideoIds.collectAsState()
    val followedIds by vm.followedUserIds.collectAsState()
    val soundEnabled by vm.soundEnabled.collectAsState()
    val autoScrollEnabled by vm.autoScrollEnabled.collectAsState()
    val musicTracks by vm.musicTracks.collectAsState()
    val ownerConfig by vm.ownerControlConfig.collectAsState()
    val eligibleAds by vm.eligibleInterstitialAds.collectAsState()
    val ownerMediaList by vm.ownerMedia.collectAsState()
    val resolvedEligibleAds = remember(eligibleAds, ownerMediaList) {
        OwnerAdPlaybackHelper.resolveEligibleAds(eligibleAds, ownerMediaList)
    }
    val comments by vm.activeComments.collectAsState()
    val threadedComments = remember(comments) {
        FeedAndSocialHelpers.groupThreadedComments(comments)
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val soundEffects = remember(context) { SoundEffectsManager(context) }
    LaunchedEffect(soundEnabled) { soundEffects.setSoundEnabled(soundEnabled) }
    DisposableEffect(soundEffects) { onDispose { soundEffects.release() } }

    val myProfile by vm.currentUser.collectAsState()
    val myHandle = (myProfile as? UiState.Success)?.data?.username.orEmpty()
    val safeVideos = remember(videos) {
        FeedAndSocialHelpers.deduplicateVideos(videos)
    }
    if (safeVideos.isEmpty() && isLoading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NoirBackground)
                .testTag("feed_loading_view"),
            contentAlignment = Alignment.Center,
        ) {
            IndiaTikTokLoadingView(
                message = "Loading videos…",
            )
        }
        return
    }
    if (safeVideos.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NoirBackground)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier.fillMaxWidth().widthIn(max = 440.dp).testTag("empty_feed_card"),
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IndiaTikTokLogo(
                        size = IndiaTikTokLogoSize.MEDIUM,
                        showBorder = true,
                        testTag = "empty_feed_logo",
                    )
                    Text(
                        text = "No videos yet",
                        style = MaterialTheme.typography.headlineSmall,
                        color = NoirTextPrimary,
                    )
                    Text(
                        text = "Real videos uploaded by creators will appear here immediately.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NoirTextSecondary,
                    )
                    Button(
                        onClick = { onNavigate(AppRoute.UPLOAD, "") },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier.height(48.dp).testTag("empty_feed_upload_button"),
                    ) { Text("Upload First Video") }
                }
            }
        }
        return
    }

    val currentAutoScrollEnabled by rememberUpdatedState(autoScrollEnabled)
    val currentSafeVideos by rememberUpdatedState(safeVideos)
    val currentHasMorePages by rememberUpdatedState(hasMorePages)

    val startIdx = remember(initialVideoId) {
        safeVideos.indexOfFirst { it.id == initialVideoId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = startIdx,
        pageCount = { currentSafeVideos.size },
    )
    var hasScrolledToInitial by remember(initialVideoId) { mutableStateOf(false) }

    // Jump once to a deep-linked/selected video without snapping back on live count/like/comment updates
    LaunchedEffect(initialVideoId, safeVideos.size) {
        if (initialVideoId.isNotBlank() && !hasScrolledToInitial) {
            val targetIdx = safeVideos.indexOfFirst { it.id == initialVideoId }
            if (targetIdx >= 0) {
                hasScrolledToInitial = true
                if (targetIdx != pagerState.currentPage) {
                    pagerState.scrollToPage(targetIdx)
                }
            }
        }
    }

    // Keep currentPage valid if videos are removed while viewing
    LaunchedEffect(safeVideos.size) {
        if (safeVideos.isNotEmpty() && pagerState.currentPage >= safeVideos.size) {
            pagerState.scrollToPage(safeVideos.lastIndex)
        }
    }

    // Log feed list size and active pager state for scroll debugging
    LaunchedEffect(safeVideos.size, pagerState.currentPage, pagerState.pageCount, autoScrollEnabled, initialVideoId) {
        android.util.Log.d(
            "KabrazoFeed",
            "VerticalFeedScreen: videos=${safeVideos.size}, pageCount=${pagerState.pageCount}, currentPage=${pagerState.currentPage}, autoScroll=$autoScrollEnabled, initialVideoId=$initialVideoId, ids=${safeVideos.map { it.id }}",
        )
    }

    // Refresh real likesCount, commentsCount, and liked state from server when Home feed loads
    val feedVideoIdsKey = remember(safeVideos) { safeVideos.map { it.id }.joinToString(",") }
    LaunchedEffect(feedVideoIdsKey) {
        val ids = safeVideos.map { it.id }.filter { it.isNotBlank() }
        if (ids.isNotEmpty()) {
            vm.refreshFeedEngagement(ids)
        }
    }

    // Trigger incremental pagination smoothly before the user reaches the end of the loaded slice
    LaunchedEffect(pagerState.currentPage, safeVideos.size, hasMorePages) {
        if (hasMorePages && safeVideos.isNotEmpty() && pagerState.currentPage >= safeVideos.size - 2) {
            onLoadMore()
        }
    }

    var commentVideo by remember { mutableStateOf<VideoRecord?>(null) }
    var shareVideo by remember { mutableStateOf<VideoRecord?>(null) }
    var reportVideo by remember { mutableStateOf<VideoRecord?>(null) }
    var commentText by remember { mutableStateOf("") }
    var replyTargetId by remember { mutableStateOf("") }
    var replyTargetUser by remember { mutableStateOf("") }
    var reportReason by remember { mutableStateOf("") }
    var isFullScreen by remember { mutableStateOf(false) }

    // Interstitial ad rotation state (never shows a blank screen when no ad is eligible)
    var swipesSinceLastAd by remember { mutableIntStateOf(0) }
    var lastAdShownAtMs by remember { mutableLongStateOf(0L) }
    var adRotationIndex by remember { mutableIntStateOf(0) }
    var lastObservedPage by remember { mutableIntStateOf(pagerState.currentPage) }
    var activeInterstitialAd by remember { mutableStateOf<AdRecord?>(null) }

    LaunchedEffect(pagerState.currentPage, ownerConfig, resolvedEligibleAds) {
        val currentPage = pagerState.currentPage
        if (currentPage != lastObservedPage) {
            lastObservedPage = currentPage
            if (activeInterstitialAd == null) {
                swipesSinceLastAd += 1
                if (OwnerAdPlaybackHelper.shouldShowInterstitialAd(
                        config = ownerConfig,
                        eligibleAds = resolvedEligibleAds,
                        swipesSinceLastAd = swipesSinceLastAd,
                        lastShownAtMs = lastAdShownAtMs,
                    )
                ) {
                    val nextAd = OwnerAdPlaybackHelper.pickNextAd(resolvedEligibleAds, adRotationIndex)
                    if (nextAd != null && OwnerAdPlaybackHelper.resolveAdMediaUrl(nextAd, ownerMediaList).isNotBlank()) {
                        activeInterstitialAd = nextAd
                        swipesSinceLastAd = 0
                        lastAdShownAtMs = System.currentTimeMillis()
                        adRotationIndex += 1
                    }
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirBackground),
        contentAlignment = Alignment.Center,
    ) {
        val playerMaxWidth = if (isFullScreen || maxWidth < 600.dp) maxWidth else 1056.dp
        val pagerFlingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            pagerSnapDistance = PagerSnapDistance.atMost(1),
        )
        VerticalPager(
            state = pagerState,
            userScrollEnabled = true,
            beyondViewportPageCount = 1,
            flingBehavior = pagerFlingBehavior,
            key = { index ->
                currentSafeVideos.getOrNull(index)?.id?.takeIf { it.isNotBlank() } ?: "page_$index"
            },
            modifier = Modifier
                .widthIn(max = playerMaxWidth)
                .fillMaxSize()
                .background(NoirBackground)
                .testTag("vertical_feed_pager"),
        ) { page ->
            val video = safeVideos.getOrNull(page) ?: return@VerticalPager
            val isActive = pagerState.currentPage == page
            VerticalVideoPlayer(
                video = video,
                isActive = isActive,
                liked = video.id in likedIds,
                saved = video.id in savedIds,
                following = video.userId in followedIds,
                soundEnabled = soundEnabled,
                attachedAudioUrl = MusicPreviewPlayer.resolveAudioUrl(
                    musicId = video.musicId,
                    tracks = musicTracks,
                    directPreviewUrl = video.musicPreviewUrl,
                ),
                isOwnVideo = FeedAndSocialHelpers.isOwnVideo(
                    video = video,
                    currentUserId = vm.currentUserId,
                    currentUsername = myHandle,
                ),
                isFullScreen = isFullScreen,
                autoScrollEnabled = autoScrollEnabled,
                canAutoAdvance = page < safeVideos.lastIndex || hasMorePages,
                onToggleAutoScroll = {
                    vm.recordTouchEvent()
                    soundEffects.playTap()
                    vm.toggleAutoScroll()
                },
                onVideoCompleted = {
                    val liveVideos = currentSafeVideos
                    val liveHasMore = currentHasMorePages
                    val nextPage = FeedAndSocialHelpers.nextAutoScrollIndex(
                        autoScrollEnabled = currentAutoScrollEnabled,
                        currentIndex = page,
                        totalCount = liveVideos.size,
                    )
                    if (nextPage != null && nextPage < pagerState.pageCount && pagerState.currentPage == page) {
                        scope.launch {
                            if (nextPage >= liveVideos.size - 2 && liveHasMore) onLoadMore()
                            runCatching { pagerState.animateScrollToPage(nextPage) }
                                .onFailure { runCatching { pagerState.scrollToPage(nextPage) } }
                        }
                    } else if (liveHasMore && currentAutoScrollEnabled) {
                        onLoadMore()
                    }
                },
                onToggleFullScreen = {
                    vm.recordTouchEvent()
                    soundEffects.playTap()
                    isFullScreen = !isFullScreen
                },
                onToggleSound = {
                    vm.recordTouchEvent()
                    val willEnable = !soundEnabled
                    soundEffects.setSoundEnabled(willEnable)
                    if (willEnable) soundEffects.playTap()
                    vm.toggleSound()
                },
                onLike = {
                    vm.recordTouchEvent()
                    soundEffects.playLike()
                    vm.toggleLike(video.id)
                },
                onSave = {
                    vm.recordTouchEvent()
                    soundEffects.playSave()
                    vm.toggleSave(video.id)
                },
                onFollow = {
                    vm.recordTouchEvent()
                    soundEffects.playTap()
                    vm.toggleFollow(video.userId, video.creatorUsername)
                },
                onOpenComments = {
                    vm.recordTouchEvent()
                    soundEffects.playTap()
                    vm.loadCommentsFor(video.id)
                    commentVideo = video
                },
                onOpenShare = {
                    vm.recordTouchEvent()
                    if (!ownerConfig.sharingEnabled && !vm.isVerifiedOwner) {
                        vm.showFeedbackMessage("Sharing is currently turned OFF by the Owner.")
                    } else {
                        soundEffects.playShare()
                        shareVideo = video
                    }
                },
                onDownload = {
                    vm.recordTouchEvent()
                    if (!ownerConfig.downloadsEnabled && !vm.isVerifiedOwner) {
                        vm.showFeedbackMessage("Downloads are currently turned OFF by the Owner.")
                    } else {
                        soundEffects.playTap()
                        val result = MediaDownloader.enqueueDownload(context, video)
                        if (result.isSuccess) {
                            vm.recordDownload("video_${video.id}")
                            vm.showFeedbackMessage("Download started — check Downloads folder / notification bar.")
                        } else {
                            vm.showFeedbackMessage(result.exceptionOrNull()?.message ?: "Unable to download video.")
                        }
                    }
                },
                onReport = {
                    vm.recordTouchEvent()
                    reportVideo = video
                },
                onCreatorClick = {
                    vm.recordTouchEvent()
                    onNavigate(AppRoute.CREATOR_PROFILE, video.creatorUsername)
                },
                onHashtagClick = { tag ->
                    vm.recordTouchEvent()
                    onNavigate(AppRoute.HASHTAG_DETAIL, tag)
                },
                onVideoViewed = { vm.recordView(video) },
                onTelemetry = { vm.updateVideoTelemetry(it) },
                onUseSound = if (ShortsPlayerHelper.canReuseVideoSound(video)) {
                    {
                        vm.recordTouchEvent()
                        soundEffects.playTap()
                        val reusable = ShortsPlayerHelper.buildReusableMusicTrack(video, musicTracks)
                        if (reusable != null && reusable.audioUrl.isNotBlank()) {
                            vm.selectMusicForUpload(reusable)
                            vm.showFeedbackMessage("Sound selected: ${reusable.title}")
                        } else if (video.songTitle.isNotBlank()) {
                            vm.showFeedbackMessage("Search \"${video.songTitle}\" in Upload Music to attach this song.")
                        }
                        onNavigate(AppRoute.UPLOAD, "")
                    }
                } else {
                    null
                },
            )
        }

        val currentAd = activeInterstitialAd
        if (currentAd != null && OwnerAdPlaybackHelper.resolveAdMediaUrl(currentAd, ownerMediaList).isNotBlank()) {
            InterstitialAdOverlay(
                ad = currentAd,
                config = ownerConfig,
                onImpression = { vm.recordAdImpression(currentAd) },
                onClick = { vm.recordAdClick(currentAd) },
                onSkip = {
                    vm.recordAdSkip(currentAd)
                    activeInterstitialAd = null
                },
                onComplete = {
                    activeInterstitialAd = null
                },
            )
        }
    }

    commentVideo?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { commentVideo = null; replyTargetId = ""; replyTargetUser = "" },
            containerColor = NoirSurface,
            contentColor = NoirTextPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                val liveCommentCount = (safeVideos.firstOrNull { it.id == target.id }?.commentsCount ?: target.commentsCount).coerceAtLeast(0L)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Comments (${maxOf(comments.size.toLong(), liveCommentCount)})", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { commentVideo = null; replyTargetId = ""; replyTargetUser = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close comments", tint = NoirTextSecondary)
                    }
                }
                if (threadedComments.isEmpty()) {
                    Text(
                        "No comments yet. Start the conversation below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NoirTextMuted,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(threadedComments, key = { it.comment.id.ifBlank { it.comment.hashCode().toString() } }) { thread ->
                            val parent = thread.comment
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                CommentThreadCard(
                                    comment = parent,
                                    isReply = false,
                                    isLiked = parent.id in likedCommentIds,
                                    canDelete = parent.userId == vm.currentUserId || vm.isVerifiedOwner,
                                    onLike = { vm.toggleCommentLike(parent.id) },
                                    onReply = {
                                        replyTargetId = parent.id
                                        replyTargetUser = parent.username
                                    },
                                    onDelete = { vm.deleteComment(parent.id, target.id) },
                                )
                                thread.replies.forEach { reply ->
                                    CommentThreadCard(
                                        comment = reply,
                                        isReply = true,
                                        isLiked = reply.id in likedCommentIds,
                                        canDelete = reply.userId == vm.currentUserId || vm.isVerifiedOwner,
                                        onLike = { vm.toggleCommentLike(reply.id) },
                                        onReply = {
                                            replyTargetId = parent.id
                                            replyTargetUser = reply.username
                                        },
                                        onDelete = { vm.deleteComment(reply.id, target.id) },
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (replyTargetId.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (replyTargetUser.isNotBlank()) "Replying to @$replyTargetUser" else "Replying to comment",
                            style = MaterialTheme.typography.labelLarge,
                            color = CrimsonPrimary,
                        )
                        TextButton(onClick = { replyTargetId = ""; replyTargetUser = "" }) {
                            Text("Cancel", color = NoirTextSecondary)
                        }
                    }
                }
                if (!ownerConfig.commentsEnabled && !vm.isVerifiedOwner) {
                    Surface(
                        color = NoirSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, NoirBorder),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp).testTag("comments_paused_notice"),
                    ) {
                        Text(
                            "Comments are currently turned OFF by the Owner. Existing comments remain visible.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirTextSecondary,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NoirInputField(
                            value = commentText,
                            onValueChange = { commentText = it },
                            placeholderText = if (replyTargetId.isNotBlank()) "Write a reply…" else "Add a comment…",
                            singleLine = true,
                            textSizeSp = 20,
                            modifier = Modifier.weight(1f).testTag("comment_input"),
                        )
                        IconButton(
                            onClick = {
                                if (commentText.isNotBlank()) {
                                    soundEffects.playComment()
                                    vm.postComment(target.id, commentText, replyTargetId)
                                    commentText = ""
                                    replyTargetId = ""
                                    replyTargetUser = ""
                                }
                            },
                            modifier = Modifier.testTag("comment_send_button"),
                        ) {
                            Icon(Icons.Filled.Send, contentDescription = "Send comment", tint = CrimsonPrimary)
                        }
                    }
                }
            }
        }
    }

    shareVideo?.let { target ->
        VideoSharePanel(
            video = target,
            onDismiss = { shareVideo = null },
            onCopied = { msg ->
                vm.showFeedbackMessage(msg)
                shareVideo = null
            },
            onDownload = {
                val result = MediaDownloader.enqueueDownload(context, target)
                if (result.isSuccess) {
                    vm.recordDownload("video_${target.id}")
                    vm.showFeedbackMessage("Download started — check Downloads folder / notification bar.")
                } else {
                    vm.showFeedbackMessage(result.exceptionOrNull()?.message ?: "Unable to download video.")
                }
                shareVideo = null
            },
            onShareRecorded = {
                soundEffects.playShare()
                vm.recordShare(target.id)
            },
        )
    }

    reportVideo?.let { target ->
        AlertDialog(
            onDismissRequest = { reportVideo = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Report Video", color = NoirTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Help keep KABRAZO safe. Tell us what's wrong with this video.", color = NoirTextSecondary)
                    NoirInputField(
                        value = reportReason,
                        onValueChange = { reportReason = it },
                        placeholderText = "Reason (spam, copyright, safety…)",
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.reportContent("video", target.id, reportReason.ifBlank { "Community guideline review" })
                        reportReason = ""
                        reportVideo = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                ) { Text("Submit Report") }
            },
            dismissButton = {
                TextButton(onClick = { reportVideo = null }) { Text("Cancel", color = NoirTextSecondary) }
            },
        )
    }
}

@Composable
private fun CommentThreadCard(
    comment: CommentRecord,
    isReply: Boolean,
    isLiked: Boolean,
    canDelete: Boolean,
    onLike: () -> Unit,
    onReply: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        color = if (isReply) NoirBackground else NoirSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isReply) CrimsonPrimary.copy(alpha = 0.35f) else NoirBorder),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isReply) 22.dp else 0.dp)
            .testTag(if (isReply) "comment_reply_card_${comment.id}" else "comment_card_${comment.id}"),
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "@${comment.username.ifBlank { "creator" }}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = CrimsonPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("comment_delete_${comment.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete comment",
                            tint = NoirTextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Text(
                text = comment.body,
                style = MaterialTheme.typography.bodyMedium,
                color = NoirTextPrimary,
                modifier = Modifier.padding(end = 8.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = onLike,
                    modifier = Modifier.testTag("comment_like_${comment.id}"),
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (isLiked) "Unlike comment" else "Like comment",
                        tint = if (isLiked) CrimsonPrimary else NoirTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = formatCount(comment.likesCount.coerceAtLeast(0L)),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isLiked) CrimsonPrimary else NoirTextSecondary,
                )
                Spacer(Modifier.width(6.dp))
                TextButton(
                    onClick = onReply,
                    modifier = Modifier.height(48.dp).testTag("comment_reply_button_${comment.id}"),
                ) {
                    Text(
                        text = "Reply",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = NoirTextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
fun ExploreScreen(
    vm: AppViewModel,
    onNavigate: (AppRoute, String) -> Unit,
    filterCategory: String = "",
    trendingOnly: Boolean = false,
) {
    val allVideos by vm.feedVideos.collectAsState()
    val flaggedAdultIds by vm.flaggedAdultVideoIds.collectAsState()
    var activeCategory by remember(filterCategory) { mutableStateOf(filterCategory.ifBlank { "All" }) }

    val filtered = remember(allVideos, flaggedAdultIds, activeCategory, trendingOnly) {
        val safe = allVideos.filter {
            AppSafetyAndLanguageHelper.isVideoSafeForDiscovery(it, flaggedAdultIds)
        }
        val list = if (activeCategory == "All") safe
        else safe.filter { it.category.equals(activeCategory, ignoreCase = true) }
        if (trendingOnly) list.sortedByDescending { it.viewsCount } else list
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirBackground)
            .widthIn(max = 1080.dp),
    ) {
        if (trendingOnly || filterCategory.equals("Fitness", true)) {
            Surface(
                color = NoirSurfaceElevated,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, NoirBorder),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    IndiaTikTokLogo(
                        size = IndiaTikTokLogoSize.SMALL,
                        showBorder = true,
                        testTag = "explore_banner_logo",
                    )
                    Icon(
                        imageVector = if (trendingOnly) Icons.Filled.TrendingUp else Icons.Filled.FitnessCenter,
                        contentDescription = null,
                        tint = CrimsonPrimary,
                    )
                    Column {
                        Text(
                            text = if (trendingOnly) "Trending Across India" else "Fitness Vertical Feed",
                            style = MaterialTheme.typography.titleMedium,
                            color = NoirTextPrimary,
                        )
                        Text(
                            text = if (trendingOnly) "Ranked by real views & engagement" else "High-contrast training reels & endurance tips",
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirTextSecondary,
                        )
                    }
                }
            }
        } else {
            IndiaTikTokLogoHeader(
                title = "Explore KABRAZO",
                subtitle = "Discover creators & films across India",
                logoSize = IndiaTikTokLogoSize.SMALL,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                CategoryPill("All", activeCategory == "All") { activeCategory = "All" }
            }
            items(SeedCatalog.categories) { cat ->
                CategoryPill(cat, activeCategory == cat) { activeCategory = cat }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(filtered, key = { it.id }) { video ->
                VideoGridCard(
                    video = video,
                    onClick = { onNavigate(AppRoute.WATCH, video.id) },
                )
            }
        }
    }
}

@Composable
private fun CategoryPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = if (selected) CrimsonPrimary else NoirSurfaceElevated,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, if (selected) CrimsonPrimary else NoirBorder),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) NoirTextPrimary else NoirTextSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
        )
    }
}

@Composable
fun SearchScreen(
    vm: AppViewModel,
    onNavigate: (AppRoute, String) -> Unit,
    onOpenMusicLibrary: (String) -> Unit = {},
) {
    val videos by vm.feedVideos.collectAsState()
    val profiles by vm.profiles.collectAsState()
    val profilesLoading by vm.profilesLoading.collectAsState()
    val profilesError by vm.profilesError.collectAsState()
    val hashtagDocs by vm.hashtags.collectAsState()
    val history by vm.searchHistory.collectAsState()
    val onlineMusicState by vm.onlineMusicSearchState.collectAsState()
    val flaggedAdultIds by vm.flaggedAdultVideoIds.collectAsState()

    val context = LocalContext.current
    val previewScope = rememberCoroutineScope()
    val previewPlayer = remember(context) { MusicPreviewPlayer(context.applicationContext, previewScope) }
    val previewPlayback by previewPlayer.state.collectAsState()

    DisposableEffect(previewPlayer) {
        onDispose { previewPlayer.release() }
    }

    LaunchedEffect(Unit) {
        vm.refreshCreators()
    }

    var query by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(SearchFilter.ALL) }
    var activeLang by remember { mutableStateOf("All") }

    val activeLangName = remember(activeLang) {
        if (activeLang == "All" || activeLang.isBlank()) ""
        else SeedCatalog.defaultLanguages.firstOrNull { it.code.equals(activeLang, ignoreCase = true) }?.name.orEmpty()
    }

    // Immutable local snapshot prevents ClassCastException during LazyColumn layout when state updates mid-frame
    val currentMusicState = onlineMusicState
    val activeOnlineSongs = (currentMusicState as? MusicSearchUiState.Success)?.tracks.orEmpty()

    val searchVideos = remember(videos) {
        FeedAndSocialHelpers.deduplicateVideos(videos)
    }

    val searchComputation = remember(searchVideos, profiles, hashtagDocs, activeOnlineSongs, flaggedAdultIds, query, activeFilter, activeLang) {
        runCatching {
            SearchEngine.search(
                rawQuery = query,
                videos = searchVideos,
                profiles = profiles,
                hashtagDocs = hashtagDocs,
                filter = activeFilter,
                musicTracks = activeOnlineSongs,
                languageFilter = activeLang,
                blockedVideoIds = flaggedAdultIds,
            )
        }
    }
    val searchRuntimeError = searchComputation.exceptionOrNull()?.let {
        it.localizedMessage ?: "Search encountered an unexpected error. Please try again."
    }
    val results = searchComputation.getOrElse {
        com.example.ui.util.SearchResults(
            query = query.trim(),
            normalizedQuery = "",
            creators = emptyList(),
            videos = emptyList(),
            hashtags = emptyList(),
            categories = emptyList(),
            songs = emptyList(),
            languageFilter = activeLang,
        )
    }

    val suggestions = remember(searchVideos, profiles, hashtagDocs, activeOnlineSongs, flaggedAdultIds, history, query) {
        runCatching {
            SearchEngine.buildSuggestions(
                rawQuery = query,
                videos = searchVideos,
                profiles = profiles,
                hashtagDocs = hashtagDocs,
                recentHistory = history,
                musicTracks = activeOnlineSongs,
                blockedVideoIds = flaggedAdultIds,
            )
        }.getOrDefault(emptyList())
    }

    val clearSearch: () -> Unit = {
        query = ""
        activeFilter = SearchFilter.ALL
        activeLang = "All"
        previewPlayer.stop()
        vm.clearOnlineMusicSearch()
    }

    val loadingMusicState = currentMusicState as? MusicSearchUiState.Loading
    val isSearchingMusicOnline = loadingMusicState != null
    val onlineMusicError = currentMusicState as? MusicSearchUiState.Error
    val waitingOnMusic = (activeFilter == SearchFilter.MUSIC || activeFilter == SearchFilter.ALL) && isSearchingMusicOnline
    val waitingOnCreators = (activeFilter == SearchFilter.CREATORS) && profilesLoading && results.creators.isEmpty()
    val musicErrorBlocksEmpty = (activeFilter == SearchFilter.MUSIC || (activeFilter == SearchFilter.ALL && results.isEmpty)) && onlineMusicError != null
    val creatorErrorBlocksEmpty = (activeFilter == SearchFilter.CREATORS && results.creators.isEmpty() && !profilesError.isNullOrBlank())

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirBackground)
            .imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            IndiaTikTokLogoHeader(
                title = "Search KABRAZO",
                subtitle = "Search videos, creators, songs & hashtags across 41 languages",
                logoSize = IndiaTikTokLogoSize.SMALL,
                modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp),
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NoirInputField(
                    value = query,
                    onValueChange = { next ->
                        query = next
                        previewPlayer.stop()
                        vm.searchOnlineMusic(
                            rawQuery = next,
                            languageCode = if (activeLang == "All") "" else activeLang,
                            languageName = activeLangName,
                        )
                    },
                    placeholderText = "Search creators, @user, songs, videos, #tags",
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search", tint = NoirTextSecondary) },
                    trailingIcon = if (query.isNotEmpty() || activeFilter != SearchFilter.ALL || activeLang != "All") {
                        {
                            IconButton(
                                onClick = clearSearch,
                                modifier = Modifier.testTag("search_clear_button"),
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = NoirTextSecondary)
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("search_input"),
                )
                Button(
                    onClick = {
                        previewPlayer.stop()
                        vm.refreshCreators()
                        if (query.isNotBlank() && !AppSafetyAndLanguageHelper.isExplicitSexualQuery(query)) {
                            vm.saveSearch(query.trim())
                        }
                        if (query.isNotBlank() || activeLang != "All") {
                            vm.searchOnlineMusic(
                                rawQuery = query,
                                immediate = true,
                                languageCode = if (activeLang == "All") "" else activeLang,
                                languageName = activeLangName,
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.height(64.dp).testTag("search_submit_button"),
                ) { Text("Go", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            }
        }
        item {
            LazyRow(
                modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(SearchFilter.entries) { filter ->
                    val selected = activeFilter == filter
                    Surface(
                        onClick = { activeFilter = filter },
                        color = if (selected) CrimsonPrimary else NoirSurfaceElevated,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, if (selected) CrimsonPrimary else NoirBorder),
                        modifier = Modifier.height(48.dp).testTag("search_filter_${filter.name.lowercase()}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) NoirTextPrimary else NoirTextSecondary,
                            )
                        }
                    }
                }
            }
        }
        // All 41 supported languages filter row
        item {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Languages (${SeedCatalog.defaultLanguages.size}) · ${AppSafetyAndLanguageHelper.findLanguageLabel(activeLang)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = NoirTextSecondary,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        CategoryPill("All (41)", activeLang == "All") {
                            activeLang = "All"
                            previewPlayer.stop()
                            if (query.isNotBlank()) {
                                vm.searchOnlineMusic(query, immediate = true)
                            } else {
                                vm.clearOnlineMusicSearch()
                            }
                        }
                    }
                    items(SeedCatalog.defaultLanguages, key = { "slang_${it.code}" }) { lang ->
                        val label = if (lang.nativeName.isNotBlank() && lang.nativeName != lang.name) {
                            "${lang.name} · ${lang.nativeName}"
                        } else {
                            lang.name
                        }
                        Surface(
                            onClick = {
                                activeLang = lang.code
                                previewPlayer.stop()
                                vm.searchOnlineMusic(
                                    rawQuery = query,
                                    immediate = true,
                                    languageCode = lang.code,
                                    languageName = lang.name,
                                )
                            },
                            color = if (activeLang == lang.code) CrimsonPrimary else NoirSurfaceElevated,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, if (activeLang == lang.code) CrimsonPrimary else NoirBorder),
                            modifier = Modifier.height(48.dp).testTag("search_lang_${lang.code}"),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (activeLang == lang.code) NoirTextPrimary else NoirTextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (activeFilter == SearchFilter.MUSIC) {
            item {
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, NoirBorder),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp).testTag("search_music_schema_note"),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(18.dp))
                            Text(
                                text = SearchEngine.SONG_SCHEMA_NOTICE,
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextSecondary,
                            )
                        }
                        OutlinedButton(
                            onClick = { onOpenMusicLibrary(query.trim()) },
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("search_open_music_library_button"),
                        ) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Music Library", color = CrimsonPrimary)
                        }
                    }
                }
            }
        } else {
            item {
                OutlinedButton(
                    onClick = {
                        previewPlayer.stop()
                        onOpenMusicLibrary(query.trim().ifBlank { activeLangName })
                    },
                    border = BorderStroke(1.dp, NoirBorder),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp).height(48.dp).testTag("search_music_library_shortcut"),
                ) {
                    Icon(Icons.Filled.MusicNote, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Online Music Search (iTunes & Audius)", color = NoirTextPrimary)
                }
            }
        }
        if (suggestions.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (query.isBlank()) "Suggestions (from existing content)" else "Search Suggestions",
                        style = MaterialTheme.typography.labelLarge,
                        color = NoirTextSecondary,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(suggestions) { s ->
                            val icon = when (s.kind) {
                                SearchSuggestionKind.RECENT -> Icons.Filled.History
                                SearchSuggestionKind.SONG -> Icons.Filled.MusicNote
                                SearchSuggestionKind.CREATOR -> Icons.Filled.Person
                                SearchSuggestionKind.HASHTAG -> Icons.Filled.Tag
                                SearchSuggestionKind.CATEGORY -> Icons.Filled.Category
                                SearchSuggestionKind.VIDEO -> Icons.Filled.Search
                            }
                            Surface(
                                onClick = {
                                    query = s.query
                                    previewPlayer.stop()
                                    vm.saveSearch(s.query)
                                    vm.searchOnlineMusic(
                                        rawQuery = s.query,
                                        immediate = true,
                                        languageCode = if (activeLang == "All") "" else activeLang,
                                        languageName = activeLangName,
                                    )
                                },
                                color = NoirSurfaceElevated,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, NoirBorder),
                                modifier = Modifier.height(48.dp).testTag("search_suggestion_${s.kind.name.lowercase()}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(icon, contentDescription = null, tint = if (s.kind == SearchSuggestionKind.RECENT) NoirTextMuted else CrimsonPrimary, modifier = Modifier.size(16.dp))
                                    Text(s.label, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (results.blockedBySafety) {
            item {
                Surface(
                    color = CrimsonPrimary.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp).testTag("search_safety_blocked_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Filled.SearchOff, contentDescription = "Blocked by Safe Search", tint = CrimsonPrimary, modifier = Modifier.size(36.dp))
                        Text(
                            text = "Safe Search Filter Active",
                            style = MaterialTheme.typography.titleLarge,
                            color = NoirTextPrimary,
                        )
                        Text(
                            text = results.safetyNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirTextSecondary,
                        )
                        OutlinedButton(
                            onClick = clearSearch,
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.height(48.dp).testTag("search_safety_clear_button"),
                        ) {
                            Text("Clear Search", color = CrimsonPrimary)
                        }
                    }
                }
            }
        } else if (searchRuntimeError != null) {
            item {
                Surface(
                    color = CrimsonPrimary.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp).testTag("search_runtime_error"),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Search error", style = MaterialTheme.typography.titleSmall, color = CrimsonPrimary)
                        Text(searchRuntimeError, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                        OutlinedButton(
                            onClick = clearSearch,
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.height(48.dp),
                        ) { Text("Clear Search", color = CrimsonPrimary) }
                    }
                }
            }
        } else if ((activeFilter == SearchFilter.MUSIC || (activeFilter == SearchFilter.ALL && results.isEmpty)) && waitingOnMusic && loadingMusicState != null) {
            val loadingQuery = loadingMusicState.query
            item {
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, NoirBorder),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp).testTag("search_music_loading"),
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = CrimsonPrimary, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("Searching iTunes & Audius online for \"$loadingQuery\"…", color = NoirTextSecondary)
                    }
                }
            }
        } else if (waitingOnCreators) {
            item {
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, NoirBorder),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp).testTag("search_creators_loading"),
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = CrimsonPrimary, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("Loading creators from Firestore…", color = NoirTextSecondary)
                    }
                }
            }
        } else if (creatorErrorBlocksEmpty) {
            item {
                Surface(
                    color = CrimsonPrimary.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp).testTag("search_creators_error"),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Creator search error", style = MaterialTheme.typography.titleSmall, color = CrimsonPrimary)
                        Text(profilesError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                        OutlinedButton(
                            onClick = { vm.refreshCreators() },
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.height(48.dp),
                        ) { Text("Retry", color = CrimsonPrimary) }
                    }
                }
            }
        } else if (musicErrorBlocksEmpty && onlineMusicError != null) {
            item {
                Surface(
                    color = CrimsonPrimary.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp).testTag("search_music_error"),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Online music search error", style = MaterialTheme.typography.titleSmall, color = CrimsonPrimary)
                        Text(onlineMusicError.message, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                        OutlinedButton(
                            onClick = {
                                vm.searchOnlineMusic(
                                    rawQuery = query,
                                    immediate = true,
                                    languageCode = if (activeLang == "All") "" else activeLang,
                                    languageName = activeLangName,
                                )
                            },
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.height(48.dp),
                        ) { Text("Retry", color = CrimsonPrimary) }
                    }
                }
            }
        } else if (results.isEmpty && (query.isNotBlank() || activeLang != "All") && !waitingOnMusic && !waitingOnCreators) {
            item {
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, NoirBorder),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp).testTag("search_no_results_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        IndiaTikTokLogo(
                            size = IndiaTikTokLogoSize.SMALL,
                            showBorder = true,
                        )
                        Icon(Icons.Filled.SearchOff, contentDescription = "No results found", tint = CrimsonPrimary, modifier = Modifier.size(36.dp))
                        Text(
                            text = "No results found",
                            style = MaterialTheme.typography.titleLarge,
                            color = NoirTextPrimary,
                        )
                        Text(
                            text = buildString {
                                append("No matching creators, videos, songs, hashtags, or categories")
                                if (query.isNotBlank()) append(" for \"${query.trim()}\"")
                                if (activeLang != "All") append(" in ${AppSafetyAndLanguageHelper.findLanguageLabel(activeLang)}")
                                append(". Try another keyword, Romanized spelling, or clear filters.")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirTextSecondary,
                        )
                        OutlinedButton(
                            onClick = clearSearch,
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.height(48.dp).testTag("search_empty_clear_button"),
                        ) {
                            Text("Clear Search", color = CrimsonPrimary)
                        }
                    }
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = buildString {
                            append("${results.totalCount} results")
                            if (query.isNotBlank()) append(" for \"${query.trim()}\"")
                            if (activeFilter != SearchFilter.ALL) append(" in ${activeFilter.label}")
                            if (activeLang != "All") append(" · ${AppSafetyAndLanguageHelper.findLanguageLabel(activeLang)}")
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = NoirTextSecondary,
                        modifier = Modifier.testTag("search_results_summary"),
                    )
                    if (query.isNotBlank() || activeFilter != SearchFilter.ALL || activeLang != "All") {
                        TextButton(onClick = clearSearch) {
                            Text("Clear", color = CrimsonPrimary)
                        }
                    }
                }
            }

            if (activeFilter == SearchFilter.ALL && loadingMusicState != null) {
                val loadingQuery = loadingMusicState.query
                item {
                    Surface(
                        color = NoirSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, NoirBorder),
                        modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp).testTag("search_music_loading_inline"),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(color = CrimsonPrimary, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Searching Audius online for \"$loadingQuery\"…", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                        }
                    }
                }
            } else if (activeFilter == SearchFilter.ALL && onlineMusicError != null) {
                item {
                    Surface(
                        color = CrimsonPrimary.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CrimsonPrimary),
                        modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp).testTag("search_music_error_inline"),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                onlineMusicError.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    vm.searchOnlineMusic(
                                        rawQuery = query,
                                        immediate = true,
                                        languageCode = if (activeLang == "All") "" else activeLang,
                                        languageName = activeLangName,
                                    )
                                },
                            ) { Text("Retry", color = CrimsonPrimary) }
                        }
                    }
                }
            }

            val uniqueSongs = results.songs.distinctBy { it.id.ifBlank { "${it.title}_${it.singer}" } }
            if (uniqueSongs.isNotEmpty()) {
                item {
                    Text(
                        "Songs (${uniqueSongs.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = NoirTextPrimary,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp),
                    )
                }
                items(uniqueSongs, key = { "song_${it.id.ifBlank { "${it.title}_${it.singer}" }}" }) { song ->
                    val isActiveTrack = previewPlayback.activeTrackId == song.id
                    val isPlayingTrack = isActiveTrack && previewPlayback.isPlaying
                    val isBufferingTrack = isActiveTrack && previewPlayback.isBuffering
                    Surface(
                        color = NoirSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (isPlayingTrack) CrimsonPrimary else NoirBorder),
                        modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp).testTag("search_song_${song.id}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    color = CrimsonPrimary.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    if (song.coverUrl.isNotBlank() && FirebaseStorageHelper.isRemoteHttpsUrl(song.coverUrl)) {
                                        AsyncImage(
                                            model = song.coverUrl,
                                            contentDescription = "${song.title} cover art",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)),
                                        )
                                    } else {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(22.dp))
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(song.title, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        buildString {
                                            append(song.singer)
                                            if (song.languageName.isNotBlank()) append(" · ${song.languageName}")
                                            if (song.durationSec > 0L) append(" · ${formatDurationSeconds(song.durationSec)}")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NoirTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Surface(
                                    onClick = { previewPlayer.togglePlayPause(song.id, song.audioUrl, song.durationSec) },
                                    color = if (isPlayingTrack) CrimsonPrimary else NoirSurface,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, CrimsonPrimary),
                                    modifier = Modifier.size(48.dp).testTag("search_song_play_${song.id}"),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (isBufferingTrack) {
                                            CircularProgressIndicator(color = NoirTextPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                        } else {
                                            Icon(
                                                imageVector = if (isPlayingTrack) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                                contentDescription = if (isPlayingTrack) "Pause preview" else "Play preview",
                                                tint = NoirTextPrimary,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                }
                                Button(
                                    onClick = {
                                        previewPlayer.stop()
                                        vm.selectMusicForUpload(song)
                                        onNavigate(AppRoute.UPLOAD, "")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                    modifier = Modifier.height(48.dp).testTag("search_song_use_${song.id}"),
                                ) { Text("Use", maxLines = 1) }
                            }
                            val err = previewPlayback.error
                            if (isActiveTrack && !err.isNullOrBlank()) {
                                Text(err, style = MaterialTheme.typography.labelSmall, color = CrimsonPrimary)
                            }
                        }
                    }
                }
            }

            val uniqueCreators = results.creators.distinctBy { "${it.username.lowercase()}_${it.userId}" }
            if (uniqueCreators.isNotEmpty()) {
                item {
                    Text(
                        "Creators (${uniqueCreators.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = NoirTextPrimary,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp),
                    )
                }
                items(uniqueCreators, key = { "creator_${it.username.lowercase()}_${it.userId}" }) { c ->
                    Surface(
                        onClick = { onNavigate(AppRoute.CREATOR_PROFILE, c.username.ifBlank { c.userId }) },
                        color = NoirSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, NoirBorder),
                        modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp).testTag("search_creator_${c.username}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                color = CrimsonPrimary,
                                shape = CircleShape,
                                modifier = Modifier.size(46.dp),
                            ) {
                                if (FirebaseStorageHelper.isRemoteHttpsUrl(c.avatarUrl)) {
                                    AsyncImage(
                                        model = c.avatarUrl,
                                        contentDescription = "${c.displayName} profile photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = c.displayName.take(1).uppercase().ifBlank { "C" },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = NoirTextPrimary,
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(c.displayName, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (c.verified) Icon(Icons.Filled.Verified, contentDescription = "Verified", tint = CrimsonPrimary, modifier = Modifier.size(16.dp))
                                }
                                Text("@${c.username} · ${c.videosCount} videos", style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                                if (c.bio.isNotBlank()) {
                                    Text(c.bio, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            if (results.categories.isNotEmpty() && (activeFilter == SearchFilter.CATEGORIES || query.isNotBlank())) {
                item {
                    Text(
                        "Categories & Topics (${results.categories.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = NoirTextPrimary,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp),
                    )
                }
                item {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val uniqueCategories = results.categories.distinctBy { it.category.lowercase() }
                        items(uniqueCategories, key = { "cat_${it.category.lowercase()}" }) { cat ->
                            Surface(
                                onClick = {
                                    query = cat.category
                                    activeFilter = SearchFilter.VIDEOS
                                    vm.saveSearch(cat.category)
                                },
                                color = NoirSurfaceElevated,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, NoirBorder),
                                modifier = Modifier.height(48.dp).testTag("search_category_${cat.category.lowercase()}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Filled.Category, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(16.dp))
                                    Text("${cat.category} (${cat.videosCount})", style = MaterialTheme.typography.labelMedium, color = NoirTextPrimary)
                                }
                            }
                        }
                    }
                }
            }

            if (results.hashtags.isNotEmpty() && (activeFilter == SearchFilter.HASHTAGS || query.isNotBlank())) {
                item {
                    Text(
                        "Hashtags (${results.hashtags.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = NoirTextPrimary,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp),
                    )
                }
                item {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val uniqueHashtags = results.hashtags.distinctBy { it.tag.lowercase() }
                        items(uniqueHashtags, key = { "tag_${it.tag.lowercase()}" }) { tag ->
                            Surface(
                                onClick = { onNavigate(AppRoute.HASHTAG_DETAIL, tag.tag) },
                                color = NoirSurfaceElevated,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, NoirBorder),
                                modifier = Modifier.height(48.dp).testTag("search_hashtag_${tag.tag}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Filled.Tag, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(16.dp))
                                    Text("#${tag.tag} (${tag.videosCount})", style = MaterialTheme.typography.labelMedium, color = NoirTextPrimary)
                                }
                            }
                        }
                    }
                }
            }

            val uniqueVideos = results.videos.distinctBy { it.id }
            if (uniqueVideos.isNotEmpty()) {
                item {
                    Text(
                        "Videos (${uniqueVideos.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = NoirTextPrimary,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp),
                    )
                }
                items(uniqueVideos, key = { "video_${it.id}" }) { v ->
                    Surface(
                        onClick = { onNavigate(AppRoute.WATCH, v.id) },
                        color = NoirSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, NoirBorder),
                        modifier = Modifier.fillMaxWidth().widthIn(max = 988.dp).testTag("search_video_${v.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 64.dp, height = 86.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(NoirSurface),
                            ) {
                                VideoThumbnailImage(
                                    video = v,
                                    contentDescription = v.caption.ifBlank { "Video thumbnail" },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    "${v.creatorDisplayName.ifBlank { v.creatorUsername }} (@${v.creatorUsername})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CrimsonPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(v.caption, style = MaterialTheme.typography.bodyMedium, color = NoirTextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${formatCount(v.viewsCount)} views · ${v.category} · ${v.languageCode}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NoirTextMuted,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WatchVideoScreen(
    vm: AppViewModel,
    videoId: String,
    onNavigate: (AppRoute, String) -> Unit,
) {
    val videos by vm.feedVideos.collectAsState()
    val myVideosState by vm.myVideos.collectAsState()
    val inMine = remember(myVideosState, videoId) {
        (myVideosState as? UiState.Success)?.data?.firstOrNull { it.id == videoId }
    }
    val inFeed = remember(videos, inMine, videoId) {
        if (videoId.isBlank()) videos.firstOrNull()
        else videos.firstOrNull { it.id == videoId } ?: inMine
    }
    var resolvedVideo by remember(videoId) { mutableStateOf(inFeed) }
    var isResolving by remember(videoId) { mutableStateOf(videoId.isNotBlank() && inFeed == null) }

    LaunchedEffect(videoId, inFeed) {
        if (inFeed != null) {
            resolvedVideo = inFeed
            isResolving = false
        } else if (videoId.isNotBlank()) {
            isResolving = true
            resolvedVideo = vm.resolveVideoById(videoId)
            isResolving = false
        }
    }

    val video = resolvedVideo
    if (isResolving) {
        IndiaTikTokLoadingView(message = "Opening shared video…")
        return
    }

    if (video == null) {
        Box(
            modifier = Modifier.fillMaxSize().background(NoirBackground).padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    IndiaTikTokLogo(
                        size = IndiaTikTokLogoSize.MEDIUM,
                        showBorder = true,
                        testTag = "watch_unavailable_logo",
                    )
                    Text("Video Unavailable", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
                    Text(
                        "The shared video ID ($videoId) could not be found or has been removed.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NoirTextSecondary,
                    )
                    Button(
                        onClick = { onNavigate(AppRoute.HOME, "") },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier.height(48.dp),
                    ) { Text("Back to Feed") }
                }
            }
        }
        return
    }

    val watchFeed = remember(video, videos) {
        FeedAndSocialHelpers.buildWatchFeed(selectedVideo = video, feedVideos = videos)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirBackground),
    ) {
        VerticalFeedScreen(
            vm = vm,
            videos = watchFeed,
            onNavigate = onNavigate,
            initialVideoId = video.id,
        )
    }
}

@Composable
fun NoirInputField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    labelText: String? = null,
    placeholderText: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    textSizeSp: Int = 18,
) {
    val lineHeightSp = textSizeSp + 8
    val fieldMinHeight = if (minLines >= 3) 144.dp else if (minLines == 2) 104.dp else if (textSizeSp >= 20) 68.dp else 64.dp
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = labelText?.let {
            {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                    ),
                )
            }
        },
        placeholder = placeholderText?.let {
            {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = (textSizeSp - 1).sp,
                        lineHeight = (lineHeightSp - 2).sp,
                    ),
                )
            }
        },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        singleLine = singleLine,
        minLines = minLines,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            fontSize = textSizeSp.sp,
            lineHeight = lineHeightSp.sp,
            color = NoirTextPrimary,
        ),
        colors = noirFieldColors(),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.heightIn(min = fieldMinHeight),
    )
}

@Composable
fun noirFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CrimsonPrimary,
    unfocusedBorderColor = NoirBorder,
    focusedTextColor = NoirTextPrimary,
    unfocusedTextColor = NoirTextPrimary,
    focusedContainerColor = NoirSurfaceElevated,
    unfocusedContainerColor = NoirSurface,
    cursorColor = CrimsonPrimary,
    focusedPlaceholderColor = NoirTextSecondary,
    unfocusedPlaceholderColor = NoirTextSecondary,
    focusedLabelColor = CrimsonPrimary,
    unfocusedLabelColor = NoirTextSecondary,
)
