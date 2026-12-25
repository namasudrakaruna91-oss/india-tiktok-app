package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.util.VideoPlaybackTelemetry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

fun resolvePosterDrawable(posterKey: String): Int = when (posterKey.lowercase()) {
    "fitness" -> R.drawable.img_poster_fitness
    "music" -> R.drawable.img_poster_music
    else -> R.drawable.img_poster_mumbai
}

fun formatCount(count: Long): String = when {
    count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format("%.1fK", count / 1_000.0)
    else -> count.toString()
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
            .height(48.dp)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(lineHeight = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp)),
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
            if (video.thumbnailUrl.isNotBlank() && MediaDownloader.isPlayableUri(video.thumbnailUrl)) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.caption,
                    placeholder = painterResource(id = resolvePosterDrawable(video.posterKey)),
                    error = painterResource(id = resolvePosterDrawable(video.posterKey)),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Image(
                    painter = painterResource(id = resolvePosterDrawable(video.posterKey)),
                    contentDescription = video.caption,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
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
    onTelemetry: (VideoPlaybackTelemetry) -> Unit = {},
    attachedAudioUrl: String = "",
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val isPhoto = video.mediaType.equals("photo", ignoreCase = true)
    val playableUrl = remember(video.id, video.videoUrl, isPhoto) {
        if (isPhoto) null else video.videoUrl.takeIf { MediaDownloader.isPlayableUri(it) }
    }
    var paused by remember(video.id) { mutableStateOf(false) }
    var lifecycleResumed by remember { mutableStateOf(true) }
    var isPrepared by remember(video.id, playableUrl) { mutableStateOf(false) }
    var isLoading by remember(video.id, playableUrl) { mutableStateOf(playableUrl != null) }
    var videoError by remember(video.id, playableUrl) { mutableStateOf<String?>(null) }
    var retryNonce by remember(video.id) { mutableIntStateOf(0) }
    var playbackProgress by remember(video.id, retryNonce) { mutableFloatStateOf(0f) }
    var activeMediaPlayer by remember(video.id, playableUrl, retryNonce) { mutableStateOf<MediaPlayer?>(null) }
    var videoViewRef by remember(video.id, playableUrl, retryNonce) { mutableStateOf<VideoView?>(null) }
    val audioScope = rememberCoroutineScope()
    val attachedMusicPlayer = remember(context, video.id) { MusicPreviewPlayer(context.applicationContext, audioScope) }
    val safeAttachedAudioUrl = remember(attachedAudioUrl) { attachedAudioUrl.trim() }
    val hasAttachedMusic = safeAttachedAudioUrl.isNotEmpty()
    var attachedMusicStarted by remember(video.id, safeAttachedAudioUrl) { mutableStateOf(false) }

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
            when (focusChange) {
                AudioManager.AUDIOFOCUS_LOSS,
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                -> paused = true
            }
        }
    }
    val audioFocusRequest = remember(audioFocusChangeListener) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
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
        if (!soundEnabled || audioManager == null) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
                audioManager.requestAudioFocus(audioFocusRequest)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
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

    // Pause cleanly whenever the Activity leaves the foreground and resume only if still active
    DisposableEffect(lifecycleOwner, video.id) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> lifecycleResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    lifecycleResumed = false
                    runCatching { videoViewRef?.pause() }
                    abandonAudioFocus()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { videoViewRef?.stopPlayback() }
            abandonAudioFocus()
        }
    }

    // Stop playback and release audio focus immediately when swiped off-screen
    LaunchedEffect(isActive, soundEnabled, paused, lifecycleResumed, hasAttachedMusic, safeAttachedAudioUrl) {
        if (isActive && lifecycleResumed && !paused && soundEnabled && (playableUrl != null || hasAttachedMusic) && videoError == null) {
            requestAudioFocusIfNeeded()
        } else {
            abandonAudioFocus()
            if (!isActive) {
                runCatching { videoViewRef?.pause() }
                playbackProgress = 0f
            }
        }

        if (hasAttachedMusic) {
            try {
                if (isActive && lifecycleResumed && !paused && soundEnabled) {
                    if (!attachedMusicStarted) {
                        attachedMusicStarted = true
                        attachedMusicPlayer.play(
                            trackId = video.musicId.ifBlank { "vid_music_${video.id}" },
                            audioUrl = safeAttachedAudioUrl,
                            fallbackDurationSec = video.durationSec,
                            loop = true,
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

    // Update looping behavior live whenever autoScrollEnabled or canAutoAdvance changes
    LaunchedEffect(activeMediaPlayer, autoScrollEnabled, canAutoAdvance) {
        activeMediaPlayer?.let { mp ->
            runCatching { mp.isLooping = !(autoScrollEnabled && canAutoAdvance) }
        }
    }

    // Track real playback position for the Cinema Noir progress bar
    LaunchedEffect(isActive, isPrepared, paused, lifecycleResumed, videoViewRef, videoError) {
        while (isActive && isPrepared && !paused && lifecycleResumed && videoError == null) {
            val view = videoViewRef
            if (view != null) {
                val pos = runCatching { view.currentPosition.toLong() }.getOrDefault(0L)
                val dur = runCatching { view.duration.toLong() }.getOrDefault(0L)
                playbackProgress = FeedAndSocialHelpers.computePlaybackProgress(pos, dur)
            }
            delay(250L)
        }
    }

    DisposableEffect(videoViewRef) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    LaunchedEffect(isActive, video.id, playableUrl, paused, isLoading, isPrepared, videoError, lifecycleResumed) {
        if (isActive) {
            val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            onTelemetry(
                VideoPlaybackTelemetry(
                    videoId = video.id,
                    caption = video.caption,
                    videoUrl = video.videoUrl,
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
            .clickable {
                paused = !paused
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            },
    ) {
        // Render uploaded photo/thumbnail via Coil; fall back to Cinema Noir poster
        if (video.thumbnailUrl.isNotBlank() && MediaDownloader.isPlayableUri(video.thumbnailUrl)) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = video.caption,
                placeholder = painterResource(id = resolvePosterDrawable(video.posterKey)),
                error = painterResource(id = resolvePosterDrawable(video.posterKey)),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Image(
                painter = painterResource(id = resolvePosterDrawable(video.posterKey)),
                contentDescription = video.caption,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (!isPhoto && playableUrl != null && isActive && videoError == null) {
            androidx.compose.runtime.key(video.id, retryNonce) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            videoViewRef = this
                            isLoading = true
                            isPrepared = false
                            setVideoURI(Uri.parse(playableUrl))
                            setOnPreparedListener { mp ->
                                activeMediaPlayer = mp
                                isPrepared = true
                                isLoading = false
                                mp.isLooping = !(autoScrollEnabled && canAutoAdvance)
                                val vol = if (soundEnabled) 1f else 0f
                                mp.setVolume(vol, vol)
                                if (soundEnabled && lifecycleResumed && !paused) requestAudioFocusIfNeeded()
                                if (lifecycleResumed && !paused) start()
                            }
                            setOnCompletionListener {
                                playbackProgress = 1f
                                if (autoScrollEnabled && canAutoAdvance && isActive) {
                                    onVideoCompleted()
                                }
                            }
                            setOnInfoListener { _, what, _ ->
                                when (what) {
                                    MediaPlayer.MEDIA_INFO_BUFFERING_START -> isLoading = true
                                    MediaPlayer.MEDIA_INFO_BUFFERING_END,
                                    MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> isLoading = false
                                }
                                false
                            }
                            setOnErrorListener { _, what, extra ->
                                isLoading = false
                                isPrepared = false
                                videoError = "Playback error (code $what/$extra) — check connection or video URL."
                                abandonAudioFocus()
                                true
                            }
                        }
                    },
                    update = { view ->
                        activeMediaPlayer?.let { mp ->
                            val vol = if (soundEnabled) 1f else 0f
                            runCatching { mp.setVolume(vol, vol) }
                            runCatching { mp.isLooping = !(autoScrollEnabled && canAutoAdvance) }
                        }
                        if (isActive && lifecycleResumed && isPrepared && !paused) {
                            if (!view.isPlaying) runCatching { view.start() }
                        } else if (isPrepared) {
                            if (view.isPlaying) runCatching { view.pause() }
                        }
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
                            0.0f to Color(0x8809090A),
                            0.32f to Color.Transparent,
                            0.62f to Color(0x3309090A),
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

        // Official KABRAZO subtle feed badge (hidden when error banner occupies the slot)
        if (videoError == null) {
            Surface(
                color = Color(0x8809090A),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(0.8.dp, Color(0x33FFFFFF)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 66.dp, start = 12.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    IndiaTikTokLogo(
                        size = IndiaTikTokLogoSize.MINI,
                        heightOverride = 20.dp,
                        testTag = "feed_video_logo_${video.id}",
                    )
                    if (isPhoto) {
                        Text(
                            text = "PHOTO",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = NoirTextPrimary,
                        )
                    }
                }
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
                        Surface(
                            onClick = onFollow,
                            color = if (following) NoirSurfaceElevated else CrimsonPrimary,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, if (following) NoirBorder else CrimsonPrimary),
                        ) {
                            Text(
                                text = if (following) "Following" else "Follow",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = NoirTextPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }

                    Text(
                        text = video.caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = NoirTextPrimary,
                        maxLines = if (isCompactHeight) 2 else 3,
                        overflow = TextOverflow.Ellipsis,
                    )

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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = "Song",
                                tint = CrimsonPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (video.singerName.isNotBlank()) "${video.songTitle} — ${video.singerName}" else video.songTitle,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = NoirTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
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
                        Text(
                            text = "${formatCount(video.viewsCount)} views · ${video.languageCode} · ${video.durationSec}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextSecondary,
                        )
                    }

                    // Subtle cinema playback bar
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(0x44FFFFFF)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(
                                        when {
                                            playableUrl != null && isPrepared -> playbackProgress.coerceIn(0f, 1f)
                                            playableUrl != null && isLoading -> 0.08f
                                            else -> 0f
                                        }
                                    )
                                    .height(3.dp)
                                    .background(CrimsonPrimary),
                            )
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
                    }
                }

                Spacer(Modifier.width(1.dp))

                // Right-side social interaction stack (aligned vertically, 1dp gap)
                val isPreview = video.id.startsWith("preview_")
                val displayLikes = video.likesCount + if (isPreview && liked) 1L else 0L
                val displaySaves = video.savesCount + if (isPreview && saved) 1L else 0L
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
                        label = formatCount(video.commentsCount),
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
                }
            }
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
