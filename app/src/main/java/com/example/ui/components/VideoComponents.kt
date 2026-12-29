package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.data.VideoRecord
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.NoirBackground
import com.example.ui.theme.NoirBorder
import com.example.ui.theme.NoirSurface
import com.example.ui.theme.NoirSurfaceElevated
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.NoirTextSecondary
import com.example.ui.util.FeedAndSocialHelpers
import com.example.ui.util.MediaDownloader
import com.example.ui.util.MusicPreviewPlayer
import com.example.ui.util.ShortsPlayerHelper
import com.example.ui.util.VideoPlaybackTelemetry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import com.example.ui.util.VideoThumbnailHelper
import com.example.ui.util.VideoThumbnailImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun resolvePosterDrawable(posterKey: String): Int = when (posterKey.lowercase()) {
    "fitness" -> R.drawable.img_poster_fitness
    "music" -> R.drawable.img_poster_music
    else -> R.drawable.img_poster_mumbai
}

fun formatCount(count: Long): String {
    val safe = count.coerceAtLeast(0L)
    return when {
        safe >= 1_000_000 -> String.format("%.1fM", safe / 1_000_000.0)
        safe >= 1_000 -> String.format("%.1fK", safe / 1_000.0)
        else -> safe.toString()
    }
}

// Component 9: Sound Toggle
@Composable
fun SoundToggle(
    soundEnabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onToggle,
        color = Color(0x9909090A),
        shape = CircleShape,
        border = BorderStroke(1.dp, Color(0x44FFFFFF)),
        modifier = modifier.height(48.dp).testTag("sound_toggle"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                contentDescription = stringResource(if (soundEnabled) R.string.cd_sound_on else R.string.cd_sound_off),
                tint = if (soundEnabled) CrimsonPrimary else NoirTextPrimary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = if (soundEnabled) "UNMUTE" else "MUTE",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = NoirTextPrimary,
            )
        }
    }
}

@Composable
fun AutoScrollToggle(
    autoScrollEnabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onToggle,
        color = Color(0x9909090A),
        shape = CircleShape,
        border = BorderStroke(1.dp, if (autoScrollEnabled) CrimsonPrimary else Color(0x44FFFFFF)),
        modifier = modifier.height(48.dp).testTag("auto_scroll_toggle"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (autoScrollEnabled) Icons.Filled.SkipNext else Icons.Filled.Repeat,
                contentDescription = if (autoScrollEnabled) "Auto-scroll ON" else "Auto-scroll OFF",
                tint = if (autoScrollEnabled) CrimsonPrimary else NoirTextPrimary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = if (autoScrollEnabled) "ON" else "OFF",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = NoirTextPrimary,
            )
        }
    }
}

// Reusable compact right-rail action button preserving strict 48.dp touch target height
@Composable
private fun RailActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    label: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .widthIn(min = 58.dp)
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = label.ifBlank { "0" },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp),
                    shadow = androidx.compose.ui.graphics.Shadow(
                        color = Color(0xCC000000),
                        offset = androidx.compose.ui.geometry.Offset(0f, 1f),
                        blurRadius = 4f,
                    ),
                ),
                color = NoirTextPrimary,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

// Component 11: Video Share Button
@Composable
fun VideoShareButton(
    sharesCount: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RailActionButton(
        icon = Icons.Filled.Share,
        contentDescription = stringResource(R.string.cd_share_video),
        label = formatCount(sharesCount),
        tint = NoirTextPrimary,
        testTag = "video_share_button",
        onClick = onClick,
        modifier = modifier,
    )
}

// Component 13: Video Download Button (clearly visible on eligible videos)
@Composable
fun VideoDownloadButton(
    downloadAllowed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!downloadAllowed) return
    RailActionButton(
        icon = Icons.Filled.Download,
        contentDescription = stringResource(R.string.cd_download_video),
        label = "Download",
        tint = NoirTextPrimary,
        testTag = "video_download_button",
        onClick = onClick,
        modifier = modifier,
    )
}

// Component 4: Video Grid Card
@Composable
fun VideoGridCard(
    video: VideoRecord,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = NoirSurfaceElevated,
        border = BorderStroke(1.dp, NoirBorder),
        modifier = modifier.fillMaxWidth().testTag("video_grid_card_${video.id}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 14f),
        ) {
            VideoThumbnailImage(
                video = video,
                contentDescription = video.caption.ifBlank { "Video thumbnail" },
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xCC09090A)),
                            startY = 120f,
                        )
                    ),
            )
            Surface(
                color = Color(0xAA09090A),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            ) {
                Text(
                    text = video.category.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = CrimsonPrimary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "@${video.creatorUsername}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = NoirTextPrimary,
                    maxLines = 1,
                )
                Text(
                    text = video.caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (video.songTitle.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = CrimsonPrimary,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = if (video.singerName.isNotBlank()) "${video.songTitle} · ${video.singerName}" else video.songTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Visibility,
                        contentDescription = null,
                        tint = NoirTextSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = formatCount(video.viewsCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = NoirTextSecondary,
                    )
                }
            }
        }
    }
}

// Component 10: Vertical Video Player (Full-screen Cinema Noir TikTok Experience)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun VerticalVideoPlayer(
    video: VideoRecord,
    isActive: Boolean,
    liked: Boolean,
    saved: Boolean,
    following: Boolean,
    soundEnabled: Boolean,
    onToggleSound: () -> Unit,
    onLike: () -> Unit,
    onSave: () -> Unit,
    onFollow: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenShare: () -> Unit,
    onDownload: () -> Unit,
    onReport: () -> Unit,
    onCreatorClick: () -> Unit,
    onHashtagClick: (String) -> Unit,
    isFullScreen: Boolean = false,
    onToggleFullScreen: () -> Unit = {},
    autoScrollEnabled: Boolean = true,
    canAutoAdvance: Boolean = false,
    onToggleAutoScroll: () -> Unit = {},
    onVideoCompleted: () -> Unit = {},
    onVideoViewed: () -> Unit = {},
    onTelemetry: (VideoPlaybackTelemetry) -> Unit = {},
    attachedAudioUrl: String = "",
    isOwnVideo: Boolean = false,
    onUseSound: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isPhoto = video.mediaType.equals("photo", ignoreCase = true)
    val rawVideoUrl = remember(video.id, video.videoUrl, video.secure_url, isPhoto) {
        if (isPhoto) "" else video.videoUrl.ifBlank { video.secure_url }.trim()
    }
    val playableUrl = remember(video.id, rawVideoUrl, isPhoto) {
        if (isPhoto) null else rawVideoUrl.takeIf { MediaDownloader.isPlayableUri(it) }
    }
    var paused by remember(video.id) { mutableStateOf(false) }
    var lifecycleResumed by remember { mutableStateOf(true) }
    var retryNonce by remember(video.id) { mutableIntStateOf(0) }
    var isPrepared by remember(video.id, playableUrl, retryNonce) { mutableStateOf(false) }
    var hasFirstFrame by remember(video.id, playableUrl, retryNonce) { mutableStateOf(false) }
    var isLoading by remember(video.id, playableUrl, retryNonce) { mutableStateOf(playableUrl != null) }
    var videoError by remember(video.id, playableUrl) { mutableStateOf<String?>(null) }
    var playbackProgress by remember(video.id, retryNonce) { mutableFloatStateOf(0f) }
    var videoDurationMs by remember(video.id, playableUrl, retryNonce) {
        mutableLongStateOf(video.durationSec.coerceAtLeast(0L) * 1000L)
    }
    var isScrubbing by remember(video.id, retryNonce) { mutableStateOf(false) }
    var scrubFraction by remember(video.id, retryNonce) { mutableFloatStateOf(0f) }
    var selectedSpeed by remember(video.id) { mutableFloatStateOf(ShortsPlayerHelper.DEFAULT_SPEED) }
    var isHoldFastForward by remember(video.id) { mutableStateOf(false) }
    var lastAppliedSpeed by remember(video.id, playableUrl, retryNonce) { mutableFloatStateOf(ShortsPlayerHelper.DEFAULT_SPEED) }
    var captionExpanded by remember(video.id) { mutableStateOf(false) }
    var captionHasOverflow by remember(video.id) { mutableStateOf(false) }
    var showMoreSheet by remember(video.id) { mutableStateOf(false) }
    var heartBurstOffset by remember(video.id) { mutableStateOf<Offset?>(null) }
    var heartBurstNonce by remember(video.id) { mutableIntStateOf(0) }
    val heartScale = remember(video.id) { Animatable(0f) }
    val heartAlpha = remember(video.id) { Animatable(0f) }
    val heartRisePx = remember(video.id) { Animatable(0f) }
    var videoWidth by remember(video.id, playableUrl, retryNonce) { mutableIntStateOf(0) }
    var videoHeight by remember(video.id, playableUrl, retryNonce) { mutableIntStateOf(0) }
    var activeMediaPlayer by remember(video.id, playableUrl, retryNonce) { mutableStateOf<MediaPlayer?>(null) }
    var activeSurface by remember(video.id, playableUrl, retryNonce) { mutableStateOf<Surface?>(null) }
    var textureViewRef by remember(video.id, playableUrl, retryNonce) { mutableStateOf<TextureView?>(null) }

    val effectiveSpeed = ShortsPlayerHelper.resolveEffectiveSpeed(selectedSpeed, isHoldFastForward)

    val currentIsActive by rememberUpdatedState(isActive)
    val currentSoundEnabled by rememberUpdatedState(soundEnabled)
    val currentPaused by rememberUpdatedState(paused)
    val currentLiked by rememberUpdatedState(liked)
    val currentOnLike by rememberUpdatedState(onLike)
    val currentEffectiveSpeed by rememberUpdatedState(effectiveSpeed)
    val currentLifecycleResumed by rememberUpdatedState(lifecycleResumed)
    val currentAutoScrollEnabled by rememberUpdatedState(autoScrollEnabled)
    val currentCanAutoAdvance by rememberUpdatedState(canAutoAdvance)
    val currentOnVideoCompleted by rememberUpdatedState(onVideoCompleted)
    val currentOnVideoViewed by rememberUpdatedState(onVideoViewed)

    val audioScope = rememberCoroutineScope()
    val attachedMusicPlayer = remember(context, video.id) { MusicPreviewPlayer(context.applicationContext, audioScope) }
    val safeAttachedAudioUrl = remember(attachedAudioUrl) { attachedAudioUrl.trim() }
    val hasAttachedMusic = safeAttachedAudioUrl.isNotEmpty()
    var attachedMusicStarted by remember(video.id, safeAttachedAudioUrl) { mutableStateOf(false) }
    var autoScrollFiredForPlay by remember(video.id, retryNonce) { mutableStateOf(false) }
    var lastAudioFocusRequestMs by remember(video.id) { mutableStateOf(0L) }

    fun applyVideoTransform(view: TextureView?, vW: Int, vH: Int) {
        val target = view ?: return
        val viewW = target.width.toFloat()
        val viewH = target.height.toFloat()
        if (viewW <= 0f || viewH <= 0f || vW <= 0 || vH <= 0) return
        val scale = FeedAndSocialHelpers.computeVideoScale(
            viewWidth = viewW,
            viewHeight = viewH,
            videoWidth = vW.toFloat(),
            videoHeight = vH.toFloat(),
        )
        val matrix = Matrix()
        matrix.setScale(scale.scaleX, scale.scaleY, viewW / 2f, viewH / 2f)
        target.setTransform(matrix)
    }

    fun releaseActivePlayer() {
        val mp = activeMediaPlayer
        val surf = activeSurface
        activeMediaPlayer = null
        activeSurface = null
        isPrepared = false
        hasFirstFrame = false
        if (mp != null) {
            runCatching { mp.setOnPreparedListener(null) }
            runCatching { mp.setOnCompletionListener(null) }
            runCatching { mp.setOnErrorListener(null) }
            runCatching { mp.setOnInfoListener(null) }
            runCatching { mp.setOnVideoSizeChangedListener(null) }
        }
        if (mp != null || surf != null) {
            // Release off the main thread so streaming HTTP MediaPlayer teardown never blocks swipe gestures.
            Thread {
                runCatching {
                    if (mp != null) {
                        if (mp.isPlaying) mp.stop()
                        mp.reset()
                        mp.release()
                    }
                }
                runCatching { surf?.release() }
            }.apply {
                isDaemon = true
                name = "kabrazo-mp-release"
            }.start()
        }
    }

    DisposableEffect(attachedMusicPlayer) {
        onDispose {
            try {
                attachedMusicPlayer.release()
            } catch (_: Throwable) {
            }
        }
    }

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val audioFocusChangeListener = remember {
        AudioManager.OnAudioFocusChangeListener { focusChange ->
            // Ignore transient loss right after we ourselves request focus for video + attached music.
            val elapsed = System.currentTimeMillis() - lastAudioFocusRequestMs
            if (elapsed < 1500L && focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) return@OnAudioFocusChangeListener
            when (focusChange) {
                AudioManager.AUDIOFOCUS_LOSS -> paused = true
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (!hasAttachedMusic) paused = true
            }
        }
    }
    val audioFocusRequest = remember(audioFocusChangeListener) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )
                .setOnAudioFocusChangeListener(audioFocusChangeListener)
                .build()
        } else {
            null
        }
    }

    fun requestAudioFocusIfNeeded() {
        if (!currentSoundEnabled || audioManager == null) return
        lastAudioFocusRequestMs = System.currentTimeMillis()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
                audioManager.requestAudioFocus(audioFocusRequest)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN,
                )
            }
        }
    }

    fun abandonAudioFocus() {
        if (audioManager == null) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
                audioManager.abandonAudioFocusRequest(audioFocusRequest)
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(audioFocusChangeListener)
            }
        }
    }

    // Animate double-tap bursting heart overlay
    LaunchedEffect(heartBurstNonce) {
        if (heartBurstNonce <= 0) return@LaunchedEffect
        heartScale.snapTo(0.25f)
        heartAlpha.snapTo(1f)
        heartRisePx.snapTo(0f)
        launch {
            heartScale.animateTo(1.22f, animationSpec = spring(dampingRatio = 0.45f, stiffness = 420f))
            heartScale.animateTo(1.0f, animationSpec = tween(120))
        }
        delay(280L)
        val riseTarget = with(density) { -48.dp.toPx() }
        launch { heartRisePx.animateTo(riseTarget, animationSpec = tween(420)) }
        heartAlpha.animateTo(0f, animationSpec = tween(420))
        heartBurstOffset = null
    }

    // Reset manual pause / transient Shorts overlays whenever the user scrolls away
    LaunchedEffect(isActive) {
        if (!isActive) {
            paused = false
            isHoldFastForward = false
            isScrubbing = false
            selectedSpeed = ShortsPlayerHelper.DEFAULT_SPEED
            lastAppliedSpeed = ShortsPlayerHelper.DEFAULT_SPEED
            captionExpanded = false
            showMoreSheet = false
            playbackProgress = 0f
            autoScrollFiredForPlay = false
        } else {
            autoScrollFiredForPlay = false
        }
    }

    LaunchedEffect(autoScrollEnabled) {
        if (autoScrollEnabled) {
            autoScrollFiredForPlay = false
        }
    }

    // Pause cleanly whenever the Activity leaves the foreground and resume only if still active
    DisposableEffect(lifecycleOwner, video.id) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> lifecycleResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    lifecycleResumed = false
                    runCatching {
                        if (activeMediaPlayer?.isPlaying == true) activeMediaPlayer?.pause()
                    }
                    abandonAudioFocus()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            releaseActivePlayer()
            abandonAudioFocus()
        }
    }

    val shouldKeepScreenOn = !isPhoto && playableUrl != null && isActive && lifecycleResumed && !paused && videoError == null
    com.example.ui.util.KeepScreenOnEffect(enabled = shouldKeepScreenOn)

    // Single authoritative playback & audio focus controller
    LaunchedEffect(
        activeMediaPlayer,
        isActive,
        isPrepared,
        soundEnabled,
        paused,
        lifecycleResumed,
        autoScrollEnabled,
        canAutoAdvance,
        videoError,
        hasAttachedMusic,
        safeAttachedAudioUrl,
        effectiveSpeed,
    ) {
        val mp = activeMediaPlayer
        val shouldPlay = isActive && lifecycleResumed && !paused && videoError == null
        textureViewRef?.keepScreenOn = shouldKeepScreenOn
        if (mp != null && isPrepared) {
            val origVol = if (soundEnabled) com.example.ui.util.CameraRecordingHelper.volumePctToFloat(video.originalAudioVolumePct) else 0f
            runCatching { mp.setVolume(origVol, origVol) }
            runCatching { mp.isLooping = !(autoScrollEnabled && canAutoAdvance) }
            if (shouldPlay) {
                if (!mp.isPlaying) runCatching { mp.start() }
            } else {
                if (mp.isPlaying) runCatching { mp.pause() }
            }
            if (abs(effectiveSpeed - lastAppliedSpeed) > 0.01f) {
                ShortsPlayerHelper.applyMediaPlayerSpeed(mp, effectiveSpeed, shouldPlay)
                lastAppliedSpeed = effectiveSpeed
            }
        }

        if (shouldPlay && soundEnabled && (playableUrl != null || hasAttachedMusic)) {
            requestAudioFocusIfNeeded()
        } else if (!isActive || !lifecycleResumed) {
            abandonAudioFocus()
        }

        if (hasAttachedMusic) {
            try {
                val musicVol = if (soundEnabled) com.example.ui.util.CameraRecordingHelper.volumePctToFloat(video.musicVolumePct) else 0f
                attachedMusicPlayer.setVolume(musicVol)
                if (shouldPlay && soundEnabled) {
                    if (!attachedMusicStarted) {
                        attachedMusicStarted = true
                        attachedMusicPlayer.play(
                            trackId = video.musicId.ifBlank { "vid_music_${video.id}" },
                            audioUrl = safeAttachedAudioUrl,
                            fallbackDurationSec = video.durationSec,
                            loop = true,
                            clipStartMs = video.musicClipStartSec.coerceAtLeast(0L) * 1000L,
                            clipDurationMs = video.musicClipDurationSec.coerceAtLeast(0L) * 1000L,
                        )
                    } else {
                        val st = attachedMusicPlayer.state.value
                        if (!st.isPlaying && !st.isBuffering && st.error == null) {
                            attachedMusicPlayer.resume()
                        } else if (st.error != null) {
                            attachedMusicPlayer.play(
                                trackId = video.musicId.ifBlank { "vid_music_${video.id}" },
                                audioUrl = safeAttachedAudioUrl,
                                fallbackDurationSec = video.durationSec,
                                loop = true,
                                clipStartMs = video.musicClipStartSec.coerceAtLeast(0L) * 1000L,
                                clipDurationMs = video.musicClipDurationSec.coerceAtLeast(0L) * 1000L,
                            )
                        }
                    }
                } else if (!isActive) {
                    attachedMusicStarted = false
                    attachedMusicPlayer.stop()
                } else {
                    attachedMusicPlayer.pause()
                }
            } catch (_: Throwable) {
                attachedMusicStarted = false
            }
        }
    }

    // Track real playback position for the Cinema Noir scrubber bar & auto-scroll completion fallback
    LaunchedEffect(isActive, isPrepared, paused, lifecycleResumed, activeMediaPlayer, videoError, isScrubbing) {
        while (isActive && isPrepared && !paused && lifecycleResumed && videoError == null) {
            val mp = activeMediaPlayer
            if (mp != null && !isScrubbing) {
                val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L)
                val dur = runCatching { mp.duration.toLong() }.getOrDefault(0L)
                if (dur > 0L) videoDurationMs = dur
                playbackProgress = FeedAndSocialHelpers.computePlaybackProgress(pos, dur)
                if (FeedAndSocialHelpers.shouldAutoAdvanceAtPosition(
                        autoScrollEnabled = currentAutoScrollEnabled,
                        canAutoAdvance = currentCanAutoAdvance,
                        isActive = currentIsActive,
                        isPrepared = isPrepared,
                        positionMs = pos,
                        durationMs = dur,
                        alreadyFired = autoScrollFiredForPlay,
                    )
                ) {
                    autoScrollFiredForPlay = true
                    playbackProgress = 1f
                    currentOnVideoCompleted()
                    break
                }
            }
            delay(150L)
        }
    }

    // Count a view once this video actually plays for more than 2 seconds
    var playedMsForView by remember(video.id) { mutableLongStateOf(0L) }
    var viewReportedLocally by remember(video.id) { mutableStateOf(false) }
    LaunchedEffect(isActive, isPrepared, paused, lifecycleResumed, videoError, video.id) {
        if (viewReportedLocally) return@LaunchedEffect
        while (isActive && isPrepared && !paused && lifecycleResumed && videoError == null && !viewReportedLocally) {
            delay(250L)
            playedMsForView += 250L
            if (playedMsForView > 2000L) {
                viewReportedLocally = true
                currentOnVideoViewed()
            }
        }
    }

    LaunchedEffect(textureViewRef, videoWidth, videoHeight) {
        applyVideoTransform(textureViewRef, videoWidth, videoHeight)
    }

    LaunchedEffect(isActive, video.id, playableUrl, paused, isLoading, isPrepared, videoError, lifecycleResumed) {
        if (isActive) {
            val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            onTelemetry(
                VideoPlaybackTelemetry(
                    videoId = video.id,
                    caption = video.caption,
                    videoUrl = rawVideoUrl,
                    urlValid = playableUrl != null,
                    isLoading = isLoading && videoError == null && playableUrl != null,
                    isPrepared = isPrepared,
                    isPlaying = playableUrl != null && isPrepared && !paused && lifecycleResumed && videoError == null,
                    isPaused = paused || !lifecycleResumed,
                    errorMessage = videoError,
                    lastUpdatedAt = stamp,
                )
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NoirBackground)
            .testTag("video_page_${video.id}")
            .pointerInput(video.id, isPhoto) {
                detectTapGestures(
                    onTap = {
                        paused = !paused
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    onDoubleTap = { tapOffset ->
                        heartBurstOffset = tapOffset
                        heartBurstNonce += 1
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (ShortsPlayerHelper.shouldLikeOnDoubleTap(currentLiked)) {
                            currentOnLike()
                        }
                    },
                    onLongPress = {
                        if (!isPhoto && !currentPaused && videoError == null) {
                            isHoldFastForward = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    },
                    onPress = {
                        try {
                            tryAwaitRelease()
                        } finally {
                            if (isHoldFastForward) {
                                isHoldFastForward = false
                                if (hasAttachedMusic && currentSoundEnabled) {
                                    val posMs = runCatching { activeMediaPlayer?.currentPosition?.toLong() }.getOrNull() ?: 0L
                                    runCatching { attachedMusicPlayer.seekTo(posMs) }
                                }
                            }
                        }
                    },
                )
            },
    ) {
        // Real video frame only (plain black background while loading or if no thumbnail exists — zero stock placeholders)
        if (isPhoto) {
            VideoThumbnailImage(
                video = video,
                contentDescription = video.caption,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (!isActive || (!isPrepared && !hasFirstFrame)) {
            val hasRealThumb = remember(video.id, video.thumbnailUrl, video.videoUrl, video.secure_url) {
                VideoThumbnailHelper.resolveBestThumbnailUrl(video).isNotEmpty()
            }
            if (hasRealThumb) {
                VideoThumbnailImage(
                    video = video,
                    contentDescription = video.caption,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (!isPhoto && playableUrl != null && isActive && videoError == null) {
            androidx.compose.runtime.key(video.id, playableUrl, retryNonce) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            isOpaque = false
                            textureViewRef = this
                            val layoutListener = View.OnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                                val tv = v as? TextureView
                                applyVideoTransform(tv, videoWidth, videoHeight)
                            }
                            addOnLayoutChangeListener(layoutListener)
                            fun initPlayerForSurface(surfaceTexture: SurfaceTexture) {
                                releaseActivePlayer()
                                isLoading = true
                                isPrepared = false
                                hasFirstFrame = false
                                val surface = Surface(surfaceTexture)
                                activeSurface = surface
                                val mp = MediaPlayer()
                                activeMediaPlayer = mp
                                runCatching {
                                    mp.setAudioAttributes(
                                        AudioAttributes.Builder()
                                            .setUsage(AudioAttributes.USAGE_MEDIA)
                                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                            .build()
                                    )
                                    mp.setSurface(surface)
                                    mp.setDataSource(ctx, Uri.parse(playableUrl))
                                    mp.setOnVideoSizeChangedListener { _, w, h ->
                                        if (w > 0 && h > 0) {
                                            videoWidth = w
                                            videoHeight = h
                                            applyVideoTransform(this, w, h)
                                        }
                                    }
                                    mp.setOnPreparedListener { preparedMp ->
                                        if (activeMediaPlayer !== preparedMp) return@setOnPreparedListener
                                        val w = preparedMp.videoWidth
                                        val h = preparedMp.videoHeight
                                        if (w > 0 && h > 0) {
                                            videoWidth = w
                                            videoHeight = h
                                            applyVideoTransform(this, w, h)
                                        }
                                        val dur = runCatching { preparedMp.duration.toLong() }.getOrDefault(0L)
                                        if (dur > 0L) videoDurationMs = dur
                                        isPrepared = true
                                        isLoading = false
                                        val shouldLoop = !(currentAutoScrollEnabled && currentCanAutoAdvance)
                                        preparedMp.isLooping = shouldLoop
                                        val vol = if (currentSoundEnabled) com.example.ui.util.CameraRecordingHelper.volumePctToFloat(video.originalAudioVolumePct) else 0f
                                        preparedMp.setVolume(vol, vol)
                                        val playNow = currentIsActive && currentLifecycleResumed && !currentPaused
                                        if (playNow) {
                                            if (currentSoundEnabled) requestAudioFocusIfNeeded()
                                            runCatching { preparedMp.start() }
                                        }
                                        if (abs(currentEffectiveSpeed - ShortsPlayerHelper.DEFAULT_SPEED) > 0.01f) {
                                            ShortsPlayerHelper.applyMediaPlayerSpeed(preparedMp, currentEffectiveSpeed, playNow)
                                            lastAppliedSpeed = currentEffectiveSpeed
                                        }
                                    }
                                    mp.setOnCompletionListener { completedMp ->
                                        if (activeMediaPlayer !== completedMp) return@setOnCompletionListener
                                        playbackProgress = 1f
                                        audioScope.launch(Dispatchers.Main.immediate) {
                                            if (currentAutoScrollEnabled && currentCanAutoAdvance && currentIsActive) {
                                                if (!autoScrollFiredForPlay) {
                                                    autoScrollFiredForPlay = true
                                                    currentOnVideoCompleted()
                                                }
                                            } else if (currentIsActive && currentLifecycleResumed && !currentPaused) {
                                                autoScrollFiredForPlay = false
                                                runCatching {
                                                    completedMp.seekTo(0)
                                                    completedMp.start()
                                                }
                                                if (hasAttachedMusic && currentSoundEnabled) {
                                                    runCatching { attachedMusicPlayer.seekTo(0L) }
                                                }
                                            }
                                        }
                                    }
                                    mp.setOnInfoListener { infoMp, what, _ ->
                                        if (activeMediaPlayer !== infoMp) return@setOnInfoListener false
                                        when (what) {
                                            MediaPlayer.MEDIA_INFO_BUFFERING_START -> isLoading = true
                                            MediaPlayer.MEDIA_INFO_BUFFERING_END -> isLoading = false
                                            MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> {
                                                hasFirstFrame = true
                                                isLoading = false
                                            }
                                        }
                                        false
                                    }
                                    mp.setOnErrorListener { errorMp, what, extra ->
                                        if (activeMediaPlayer !== errorMp) return@setOnErrorListener true
                                        isLoading = false
                                        isPrepared = false
                                        hasFirstFrame = false
                                        videoError = "Playback error (code $what/$extra) — check connection or video URL."
                                        abandonAudioFocus()
                                        true
                                    }
                                    mp.prepareAsync()
                                }.onFailure { err ->
                                    isLoading = false
                                    isPrepared = false
                                    hasFirstFrame = false
                                    videoError = "Playback error: ${err.localizedMessage ?: "unable to open video URL."}"
                                    releaseActivePlayer()
                                    abandonAudioFocus()
                                }
                            }
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(
                                    surfaceTexture: SurfaceTexture,
                                    width: Int,
                                    height: Int,
                                ) {
                                    initPlayerForSurface(surfaceTexture)
                                }

                                override fun onSurfaceTextureSizeChanged(
                                    surfaceTexture: SurfaceTexture,
                                    width: Int,
                                    height: Int,
                                ) {
                                    applyVideoTransform(this@apply, videoWidth, videoHeight)
                                }

                                override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                                    removeOnLayoutChangeListener(layoutListener)
                                    releaseActivePlayer()
                                    return true
                                }

                                override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) {
                                    if (!hasFirstFrame && isPrepared) {
                                        hasFirstFrame = true
                                        isLoading = false
                                    }
                                }
                            }
                            if (isAvailable) {
                                surfaceTexture?.let { initPlayerForSurface(it) }
                            }
                        }
                    },
                    update = { view ->
                        view.alpha = if (isPrepared || hasFirstFrame) 1f else 0f
                        view.keepScreenOn = shouldKeepScreenOn
                        applyVideoTransform(view, videoWidth, videoHeight)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Cinema Noir vignette gradient for sharp typography legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.55f to Color.Transparent,
                            0.78f to Color(0x3309090A),
                            1.0f to Color(0xE609090A),
                        )
                    )
                ),
        )

        if (videoError != null) {
            Surface(
                color = Color(0xDD09090A),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CrimsonPrimary),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 64.dp, start = 12.dp, end = 12.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    videoError?.let { errMsg ->
                        Text(
                            text = errMsg,
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextPrimary,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            videoError = null
                            isLoading = playableUrl != null
                            isPrepared = false
                            playbackProgress = 0f
                            retryNonce += 1
                        },
                        border = BorderStroke(1.dp, CrimsonPrimary),
                        modifier = Modifier.height(48.dp).testTag("video_retry_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retry", color = CrimsonPrimary, maxLines = 1)
                    }
                }
            }
        }

        // Show PHOTO pill only for photo posts (duplicate lower K logo removed; top header already shows KABRAZO logo)
        if (videoError == null && isPhoto) {
            Surface(
                color = Color(0x8809090A),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(0.8.dp, Color(0x33FFFFFF)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 66.dp, start = 12.dp),
            ) {
                Text(
                    text = "PHOTO",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = NoirTextPrimary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        // Branded loading indicator when buffering a real video URL
        if (isLoading && playableUrl != null && videoError == null && !paused) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IndiaTikTokLogo(
                    size = IndiaTikTokLogoSize.MEDIUM,
                    showBorder = true,
                    testTag = "video_buffering_logo",
                )
                CircularProgressIndicator(
                    color = CrimsonPrimary,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(34.dp),
                )
            }
        }

        // Pause indicator overlay
        if (paused) {
            Surface(
                color = Color(0xAA09090A),
                shape = CircleShape,
                border = BorderStroke(1.dp, Color(0x55FFFFFF)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(72.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Resume playback",
                    tint = NoirTextPrimary,
                    modifier = Modifier.padding(18.dp),
                )
            }
        }

        // Press-and-hold 2x fast-forward pill (YouTube Shorts style)
        AnimatedVisibility(
            visible = isHoldFastForward && !isPhoto,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 74.dp),
        ) {
            Surface(
                color = Color(0xCC09090A),
                shape = CircleShape,
                border = BorderStroke(1.dp, CrimsonPrimary),
                modifier = Modifier.testTag("hold_speed_2x_badge"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = "2x",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = NoirTextPrimary,
                    )
                    Icon(
                        imageVector = Icons.Filled.FastForward,
                        contentDescription = "Fast forwarding at 2x speed",
                        tint = CrimsonPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // Double-tap bursting heart overlay (YouTube Shorts style)
        heartBurstOffset?.let { tapOffset ->
            val halfHeartPx = with(density) { 46.dp.toPx() }
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = "Liked",
                tint = CrimsonPrimary,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (tapOffset.x - halfHeartPx).roundToInt(),
                            y = (tapOffset.y - halfHeartPx + heartRisePx.value).roundToInt(),
                        )
                    }
                    .size(92.dp)
                    .scale(heartScale.value)
                    .graphicsLayer { alpha = heartAlpha.value }
                    .testTag("double_tap_heart_overlay"),
            )
        }

        // Auto-scroll and Sound buttons have been moved into the right-side video action column
        // so the top-right corner stays completely clear for Search only.

        // Responsive bottom overlay: caption area + minimal 1.dp spacing + vertically aligned right controls
        BoxWithConstraints(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            val isCompactHeight = maxHeight < 520.dp
            val actionSpacing = if (isCompactHeight) 0.dp else 4.dp
            val bottomPad = if (isCompactHeight) 8.dp else 22.dp

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 1.dp, bottom = bottomPad),
                verticalAlignment = Alignment.Bottom,
            ) {
                // Bottom-left creator & caption info
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 910.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "@${video.creatorUsername}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = NoirTextPrimary,
                            modifier = Modifier.clickable(onClick = onCreatorClick),
                        )
                        if (!isOwnVideo) {
                            Surface(
                                onClick = onFollow,
                                color = if (following) NoirSurfaceElevated else CrimsonPrimary,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, if (following) NoirBorder else CrimsonPrimary),
                                modifier = Modifier.testTag("follow_button_${video.id}"),
                            ) {
                                Text(
                                    text = if (following) "Following" else "Follow",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = NoirTextPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    val maxCaptionLines = ShortsPlayerHelper.resolveMaxCaptionLines(
                        isExpanded = captionExpanded,
                        isCompactHeight = isCompactHeight,
                    )
                    Column(
                        modifier = if (captionHasOverflow || captionExpanded) {
                            Modifier.clickable { captionExpanded = !captionExpanded }
                        } else {
                            Modifier
                        },
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = video.caption,
                            style = MaterialTheme.typography.bodyMedium,
                            color = NoirTextPrimary,
                            maxLines = maxCaptionLines,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { result ->
                                if (!captionExpanded && result.hasVisualOverflow) {
                                    captionHasOverflow = true
                                }
                            },
                        )
                        if (captionHasOverflow || captionExpanded) {
                            Text(
                                text = if (captionExpanded) "less" else "…more",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = NoirTextSecondary,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("caption_expand_toggle_${video.id}"),
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        video.hashtags.take(3).forEach { tag ->
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = CrimsonPrimary,
                                modifier = Modifier
                                    .clickable { onHashtagClick(tag) }
                                    .padding(vertical = 4.dp),
                            )
                        }
                    }

                    if (video.songTitle.isNotBlank()) {
                        Surface(
                            onClick = { onUseSound?.invoke() },
                            enabled = onUseSound != null,
                            color = Color(0x6609090A),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(0.8.dp, Color(0x33FFFFFF)),
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .testTag("song_pill_${video.id}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = "Song",
                                    tint = CrimsonPrimary,
                                    modifier = Modifier.size(14.dp),
                                )
                                val clipSuffix = if (video.musicClipDurationSec > 0L) {
                                    " · ${video.musicClipDurationSec}s"
                                } else ""
                                Text(
                                    text = (if (video.singerName.isNotBlank()) "${video.songTitle} — ${video.singerName}" else video.songTitle) + clipSuffix,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = NoirTextPrimary,
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee(),
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = null,
                            tint = NoirTextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                        val viewLabel = if (video.viewsCount == 1L) "1 view" else "${formatCount(video.viewsCount)} views"
                        val timeAgo = remember(video.createdAt) {
                            FeedAndSocialHelpers.formatRelativeTime(video.createdAt?.toDate()?.time)
                        }
                        val metaLine = if (timeAgo.isNotBlank()) "$viewLabel · $timeAgo" else viewLabel
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextSecondary,
                        )
                    }

                    // Live scrubbing MM:SS / MM:SS pill above the interactive seek bar
                    if (isScrubbing && videoDurationMs > 0L) {
                        val scrubPosMs = ShortsPlayerHelper.computeSeekTargetMs(scrubFraction, videoDurationMs)
                        Surface(
                            color = Color(0xCC09090A),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.testTag("seek_timestamp_badge"),
                        ) {
                            Text(
                                text = ShortsPlayerHelper.formatSeekTimestamp(scrubPosMs, videoDurationMs),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = NoirTextPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    // Interactive cinema seek / scrubber bar + speed chip + play/pause + more options
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val displaySliderValue = if (isScrubbing) {
                            scrubFraction.coerceIn(0f, 1f)
                        } else {
                            when {
                                playableUrl != null && isPrepared -> playbackProgress.coerceIn(0f, 1f)
                                playableUrl != null && isLoading -> 0.08f
                                else -> 0f
                            }
                        }
                        Slider(
                            value = displaySliderValue,
                            onValueChange = { frac ->
                                isScrubbing = true
                                scrubFraction = frac.coerceIn(0f, 1f)
                            },
                            onValueChangeFinished = {
                                val targetMs = ShortsPlayerHelper.computeSeekTargetMs(scrubFraction, videoDurationMs)
                                activeMediaPlayer?.let { mp ->
                                    runCatching { mp.seekTo(targetMs.toInt()) }
                                }
                                if (hasAttachedMusic && currentSoundEnabled) {
                                    runCatching { attachedMusicPlayer.seekTo(targetMs) }
                                }
                                playbackProgress = scrubFraction.coerceIn(0f, 1f)
                                isScrubbing = false
                                autoScrollFiredForPlay = false
                            },
                            enabled = !isPhoto && playableUrl != null && isPrepared && videoDurationMs > 0L,
                            colors = SliderDefaults.colors(
                                thumbColor = CrimsonPrimary,
                                activeTrackColor = CrimsonPrimary,
                                inactiveTrackColor = Color(0x44FFFFFF),
                                disabledActiveTrackColor = CrimsonPrimary.copy(alpha = 0.6f),
                                disabledInactiveTrackColor = Color(0x33FFFFFF),
                                disabledThumbColor = Color.Transparent,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("video_seek_slider_${video.id}"),
                        )
                        if (!isPhoto) {
                            Surface(
                                onClick = {
                                    selectedSpeed = ShortsPlayerHelper.nextPlaybackSpeed(selectedSpeed)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                color = if (abs(selectedSpeed - 1f) > 0.01f) CrimsonPrimary.copy(alpha = 0.22f) else Color(0x6609090A),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (abs(selectedSpeed - 1f) > 0.01f) CrimsonPrimary else Color(0x33FFFFFF),
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("playback_speed_button_${video.id}"),
                            ) {
                                Text(
                                    text = ShortsPlayerHelper.formatSpeedLabel(selectedSpeed),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = NoirTextPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                paused = !paused
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            modifier = Modifier.testTag("play_pause_button_${video.id}"),
                        ) {
                            Icon(
                                imageVector = if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = if (paused) "Play video" else "Pause video",
                                tint = NoirTextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showMoreSheet = true
                            },
                            modifier = Modifier.testTag("more_options_button_${video.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "More video options",
                                tint = NoirTextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.width(1.dp))

                // Right-side social interaction stack (aligned vertically, 1dp gap)
                val displayLikes = FeedAndSocialHelpers.resolveDisplayLikesCount(video.likesCount, liked)
                val displayComments = video.commentsCount.coerceAtLeast(0L)
                val displaySaves = video.savesCount.coerceAtLeast(0L)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(actionSpacing),
                ) {
                    Surface(
                        onClick = onCreatorClick,
                        color = CrimsonPrimary,
                        shape = CircleShape,
                        border = BorderStroke(2.dp, NoirTextPrimary),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = video.creatorDisplayName.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = NoirTextPrimary,
                            )
                        }
                    }

                    RailActionButton(
                        icon = if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = stringResource(R.string.cd_like_video),
                        label = formatCount(displayLikes),
                        tint = if (liked) CrimsonPrimary else NoirTextPrimary,
                        testTag = "like_button_${video.id}",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onLike()
                        },
                    )

                    RailActionButton(
                        icon = Icons.Filled.ChatBubble,
                        contentDescription = stringResource(R.string.cd_comment_video),
                        label = formatCount(displayComments),
                        tint = NoirTextPrimary,
                        testTag = "comment_button_${video.id}",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenComments()
                        },
                    )

                    RailActionButton(
                        icon = if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = stringResource(R.string.cd_save_video),
                        label = formatCount(displaySaves),
                        tint = if (saved) CrimsonPrimary else NoirTextPrimary,
                        testTag = "save_button_${video.id}",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSave()
                        },
                    )

                    VideoShareButton(sharesCount = video.sharesCount, onClick = onOpenShare)
                    VideoDownloadButton(downloadAllowed = video.downloadAllowed, onClick = onDownload)
                    RailActionButton(
                        icon = if (autoScrollEnabled) Icons.Filled.SkipNext else Icons.Filled.Repeat,
                        contentDescription = if (autoScrollEnabled) "Auto-scroll ON" else "Auto-scroll OFF",
                        label = if (autoScrollEnabled) "ON" else "OFF",
                        tint = if (autoScrollEnabled) CrimsonPrimary else NoirTextPrimary,
                        testTag = "auto_scroll_toggle",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleAutoScroll()
                        },
                    )
                    RailActionButton(
                        icon = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = stringResource(if (soundEnabled) R.string.cd_sound_on else R.string.cd_sound_off),
                        label = if (soundEnabled) "UNMUTE" else "MUTE",
                        tint = if (soundEnabled) CrimsonPrimary else NoirTextPrimary,
                        testTag = "sound_toggle",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleSound()
                        },
                    )
                    RailActionButton(
                        icon = if (isFullScreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        contentDescription = if (isFullScreen) "Exit full screen" else "Full screen",
                        label = if (isFullScreen) "Exit" else "Full",
                        tint = NoirTextPrimary,
                        testTag = "fullscreen_toggle",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleFullScreen()
                        },
                    )
                    IconButton(onClick = onReport, modifier = Modifier.testTag("report_button_${video.id}")) {
                        Icon(
                            imageVector = Icons.Filled.Flag,
                            contentDescription = "Report video",
                            tint = NoirTextSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    // Spinning vinyl sound disc (YouTube Shorts style)
                    val discRotating = isActive && lifecycleResumed && !paused && videoError == null && !isPhoto
                    val discTransition = rememberInfiniteTransition(label = "sound_disc_spin")
                    val discAngle by discTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 4500, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart,
                        ),
                        label = "sound_disc_angle",
                    )
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (onUseSound != null && ShortsPlayerHelper.canReuseVideoSound(video)) {
                                onUseSound()
                            } else {
                                showMoreSheet = true
                            }
                        },
                        shape = CircleShape,
                        color = Color(0xFF1A1A1D),
                        border = BorderStroke(2.dp, Color(0x66FFFFFF)),
                        modifier = Modifier
                            .size(48.dp)
                            .rotate(if (discRotating) discAngle else 0f)
                            .testTag("sound_disc_${video.id}"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = if (video.songTitle.isNotBlank()) "Use sound: ${video.songTitle}" else "Audio details",
                                tint = CrimsonPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMoreSheet) {
        ShortsOptionsSheet(
            video = video,
            isPhoto = isPhoto,
            selectedSpeed = selectedSpeed,
            autoScrollEnabled = autoScrollEnabled,
            saved = saved,
            canUseSound = onUseSound != null && ShortsPlayerHelper.canReuseVideoSound(video),
            onDismiss = { showMoreSheet = false },
            onSelectSpeed = { newSpeed ->
                selectedSpeed = newSpeed
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            },
            onToggleAutoScroll = {
                onToggleAutoScroll()
            },
            onToggleSave = {
                onSave()
            },
            onShare = {
                showMoreSheet = false
                onOpenShare()
            },
            onDownload = {
                showMoreSheet = false
                onDownload()
            },
            onUseSound = {
                showMoreSheet = false
                onUseSound?.invoke()
            },
            onReport = {
                showMoreSheet = false
                onReport()
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShortsOptionsSheet(
    video: VideoRecord,
    isPhoto: Boolean,
    selectedSpeed: Float,
    autoScrollEnabled: Boolean,
    saved: Boolean,
    canUseSound: Boolean,
    onDismiss: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onToggleAutoScroll: () -> Unit,
    onToggleSave: () -> Unit,
    onShare: () -> Unit,
    onDownload: () -> Unit,
    onUseSound: () -> Unit,
    onReport: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = NoirSurface,
        contentColor = NoirTextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Video Options",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = NoirTextPrimary,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close options", tint = NoirTextSecondary)
                }
            }

            if (!isPhoto) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.Speed, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Playback speed",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = NoirTextPrimary,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ShortsPlayerHelper.PLAYBACK_SPEEDS.forEach { spd ->
                        val active = abs(selectedSpeed - spd) < 0.01f
                        val label = ShortsPlayerHelper.formatSpeedLabel(spd)
                        Surface(
                            onClick = { onSelectSpeed(spd) },
                            color = if (active) CrimsonPrimary else NoirSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (active) CrimsonPrimary else NoirBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("speed_option_$label"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = NoirTextPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            if (video.caption.isNotBlank()) {
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, NoirBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "@${video.creatorUsername}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = CrimsonPrimary,
                        )
                        Text(
                            text = video.caption,
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirTextPrimary,
                        )
                        if (video.hashtags.isNotEmpty()) {
                            Text(
                                text = video.hashtags.joinToString(" ") { "#$it" },
                                style = MaterialTheme.typography.labelSmall,
                                color = NoirTextSecondary,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = NoirBorder)

            if (canUseSound) {
                ShortsSheetActionRow(
                    icon = Icons.Filled.MusicNote,
                    label = if (video.songTitle.isNotBlank()) "Use sound: ${video.songTitle}" else "Use this sound",
                    tint = CrimsonPrimary,
                    onClick = onUseSound,
                    testTag = "sheet_use_sound",
                )
            }
            ShortsSheetActionRow(
                icon = if (autoScrollEnabled) Icons.Filled.SkipNext else Icons.Filled.Repeat,
                label = if (autoScrollEnabled) "Auto-scroll: ON" else "Auto-scroll: OFF",
                tint = if (autoScrollEnabled) CrimsonPrimary else NoirTextPrimary,
                onClick = onToggleAutoScroll,
                testTag = "sheet_auto_scroll",
            )
            ShortsSheetActionRow(
                icon = if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                label = if (saved) "Saved" else "Save video",
                tint = if (saved) CrimsonPrimary else NoirTextPrimary,
                onClick = onToggleSave,
                testTag = "sheet_save_video",
            )
            ShortsSheetActionRow(
                icon = Icons.Filled.Share,
                label = "Share / Copy link",
                tint = NoirTextPrimary,
                onClick = onShare,
                testTag = "sheet_share_video",
            )
            if (video.downloadAllowed) {
                ShortsSheetActionRow(
                    icon = Icons.Filled.Download,
                    label = "Download",
                    tint = NoirTextPrimary,
                    onClick = onDownload,
                    testTag = "sheet_download_video",
                )
            }
            ShortsSheetActionRow(
                icon = Icons.Filled.Flag,
                label = "Report",
                tint = NoirTextSecondary,
                onClick = onReport,
                testTag = "sheet_report_video",
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ShortsSheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = NoirTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// Component 14: Video Share Panel
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoSharePanel(
    video: VideoRecord,
    onDismiss: () -> Unit,
    onCopied: (String) -> Unit,
    onDownload: () -> Unit,
    onShareRecorded: () -> Unit = {},
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val shareUrl = MediaDownloader.buildShareUrl(video.id)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = NoirSurface,
        contentColor = NoirTextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IndiaTikTokLogo(
                    size = IndiaTikTokLogoSize.SMALL,
                    showBorder = true,
                    testTag = "share_panel_logo",
                )
                Text(
                    text = "Share Video",
                    style = MaterialTheme.typography.titleLarge,
                    color = NoirTextPrimary,
                )
            }
            QrCodeView(payload = shareUrl, size = 152.dp)
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = shareUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(14.dp),
                )
            }
            val shareText = FeedAndSocialHelpers.buildShareMessage(video.creatorUsername, video.id)
            fun shareToPackage(pkg: String, label: String) {
                onShareRecorded()
                val targeted = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    setPackage(pkg)
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                runCatching { context.startActivity(targeted) }
                    .onFailure {
                        val fallback = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(fallback, "Share via $label"))
                    }
            }
            val targetRows = FeedAndSocialHelpers.shareTargets.chunked(2)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                targetRows.forEach { rowTargets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowTargets.forEach { target ->
                            OutlinedButton(
                                onClick = { shareToPackage(target.packageName, target.label) },
                                border = BorderStroke(1.dp, if (target.isHighlighted) CrimsonPrimary else NoirBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("share_${target.id}_button"),
                            ) {
                                Text(
                                    text = target.label,
                                    color = if (target.isHighlighted) CrimsonPrimary else NoirTextPrimary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(shareUrl))
                        onShareRecorded()
                        onCopied("Link copied: $shareUrl")
                    },
                    border = BorderStroke(1.dp, NoirBorder),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("share_copy_link_button"),
                ) {
                    Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy Link", maxLines = 1)
                }
                Button(
                    onClick = {
                        onShareRecorded()
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(send, "Share via"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("share_more_button"),
                ) {
                    Icon(Icons.Filled.Share, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("More Apps", maxLines = 1)
                }
            }
            if (video.downloadAllowed) {
                OutlinedButton(
                    onClick = onDownload,
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("share_panel_download_button"),
                ) {
                    Icon(Icons.Filled.Download, null, tint = CrimsonPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Download Original Video", color = CrimsonPrimary)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
