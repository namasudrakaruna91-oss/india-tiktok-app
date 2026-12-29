package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.AdRecord
import com.example.data.OwnerControlConfigRecord
import com.example.data.OwnerSystemPolicies
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.NoirBackground
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.NoirTextSecondary
import com.example.ui.util.OwnerAdPlaybackHelper
import kotlinx.coroutines.delay

/**
 * Full-screen interstitial ad overlay rendered inside VerticalFeedScreen only when
 * Master Ads + Playback + Schedule are active and an uploaded ad with real media is eligible.
 * Never renders a blank screen: if media fails to load or URL is blank, auto-dismisses cleanly.
 */
@Composable
fun InterstitialAdOverlay(
    ad: AdRecord,
    config: OwnerControlConfigRecord,
    onImpression: () -> Unit,
    onClick: () -> Unit,
    onSkip: () -> Unit,
    onComplete: () -> Unit,
) {
    val context = LocalContext.current
    val mediaUrl = remember(ad) { OwnerAdPlaybackHelper.resolveAdMediaUrl(ad) }
    val mediaType = remember(ad) { OwnerAdPlaybackHelper.resolveAdMediaType(ad) }
    val thumbnailUrl = remember(ad) { OwnerAdPlaybackHelper.resolveAdThumbnailUrl(ad) }
    val safeClickUrl = remember(ad.targetUrl) {
        if (OwnerAdPlaybackHelper.isSafeClickUrl(ad.targetUrl)) ad.targetUrl.trim() else ""
    }

    val currentOnComplete by rememberUpdatedState(onComplete)
    val currentOnImpression by rememberUpdatedState(onImpression)

    val totalDurationSec = remember(config.adDurationSec) {
        OwnerAdPlaybackHelper.resolveTotalDurationSec(config)
    }
    var elapsedSec by remember(ad.id) { mutableIntStateOf(0) }
    var mediaReady by remember(ad.id) { mutableStateOf(mediaType == "image") }
    var videoFailed by remember(ad.id) { mutableStateOf(false) }

    // Safety guard: never display a blank ad screen
    LaunchedEffect(ad.id, mediaUrl) {
        if (mediaUrl.isBlank()) {
            currentOnComplete()
            return@LaunchedEffect
        }
        currentOnImpression()
    }

    // Independent full-duration timer: NEVER auto-skips when the Skip countdown finishes.
    // Ends automatically ONLY when the entire Owner-configured Ad Duration finishes.
    LaunchedEffect(ad.id, totalDurationSec) {
        if (mediaUrl.isBlank()) return@LaunchedEffect
        while (!OwnerAdPlaybackHelper.shouldAutoCompleteAd(elapsedSec, totalDurationSec)) {
            delay(1000L)
            elapsedSec += 1
        }
        currentOnComplete()
    }

    if (mediaUrl.isBlank()) return

    val remainingSec = (totalDurationSec - elapsedSec).coerceAtLeast(0)
    val skipState = OwnerAdPlaybackHelper.resolveSkipState(config, elapsedSec)

    val keepAdScreenOn = mediaType != "image" && !videoFailed && mediaUrl.isNotBlank()
    com.example.ui.util.KeepScreenOnEffect(enabled = keepAdScreenOn)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("interstitial_ad_overlay"),
    ) {
        // Real media canvas (never stock imagery)
        if (mediaType == "image" || videoFailed) {
            if (thumbnailUrl.isNotBlank() || mediaUrl.isNotBlank()) {
                AsyncImage(
                    model = if (mediaType == "image") mediaUrl else thumbnailUrl,
                    contentDescription = ad.title.ifBlank { "Advertisement" },
                    contentScale = ContentScale.Fit,
                    onSuccess = { mediaReady = true },
                    onError = { if (videoFailed) onComplete() },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        keepScreenOn = true
                        setMediaController(null as MediaController?)
                        setVideoURI(Uri.parse(mediaUrl))
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            mediaReady = true
                            start()
                        }
                        setOnErrorListener { _, _, _ ->
                            videoFailed = true
                            if (thumbnailUrl.isBlank()) {
                                onComplete()
                            }
                            true
                        }
                    }
                },
                onRelease = { view ->
                    view.keepScreenOn = false
                    runCatching { view.stopPlayback() }
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (!mediaReady) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (thumbnailUrl.isNotBlank()) {
                        AsyncImage(
                            model = thumbnailUrl,
                            contentDescription = ad.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    CircularProgressIndicator(color = CrimsonPrimary, modifier = Modifier.size(36.dp))
                }
            }
        }

        // Top & bottom subtle dark scrims for readable controls
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent))),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))),
        )

        // Top bar: Ad pill + countdown + Skip button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.68f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
            ) {
                Text(
                    text = "Ad · ${remainingSec}s",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = NoirTextPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            if (skipState.visible) {
                Surface(
                    onClick = onSkip,
                    enabled = skipState.enabled,
                    color = if (skipState.enabled) Color.Black.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.58f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (skipState.enabled) NoirTextPrimary.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.25f),
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("interstitial_ad_skip_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = skipState.label,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (skipState.enabled) NoirTextPrimary else NoirTextSecondary,
                            maxLines = 1,
                        )
                        if (skipState.enabled) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Skip Ad",
                                tint = NoirTextPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        // Main Ad CTA button anchored to the exact horizontal and vertical center of the screen
        if (safeClickUrl.isNotBlank()) {
            Button(
                onClick = {
                    onClick()
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(safeClickUrl)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(min = 180.dp, max = 300.dp)
                    .height(52.dp)
                    .testTag("interstitial_ad_cta_button"),
            ) {
                Text("Learn More", color = NoirTextPrimary, fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    tint = NoirTextPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Bottom bar: ad title only (main Ad button is strictly centered above)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .align(Alignment.BottomCenter),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = ad.title.ifBlank { "Sponsored" },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = NoirTextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
