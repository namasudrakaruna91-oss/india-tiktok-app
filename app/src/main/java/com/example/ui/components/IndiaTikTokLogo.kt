package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.NoirBackground
import com.example.ui.theme.NoirBorder
import com.example.ui.theme.NoirTextMuted
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.NoirTextSecondary
import kotlinx.coroutines.delay

/**
 * Intrinsic aspect ratio of the official attached KABRAZO logo (941 x 1672 px).
 * Always preserved with [ContentScale.Fit] so the logo is never stretched, cropped, or distorted.
 */
const val INDIA_TIKTOK_LOGO_ASPECT_RATIO: Float = 941f / 1672f

enum class IndiaTikTokLogoSize(
    val height: Dp,
    val cornerRadius: Dp,
) {
    MINI(height = 24.dp, cornerRadius = 5.dp),
    SMALL(height = 32.dp, cornerRadius = 7.dp),
    MEDIUM(height = 46.dp, cornerRadius = 10.dp),
    LARGE(height = 96.dp, cornerRadius = 14.dp),
    HERO(height = 168.dp, cornerRadius = 18.dp),
}

/**
 * Reusable global official KABRAZO logo component for compact header/footer slots.
 * Uses the centered square KABRAZO emblem ([R.drawable.ic_launcher_logo_square]) cropped from
 * the official attached logo so small headers remain sharp and balanced without stretching.
 */
@Composable
fun IndiaTikTokLogo(
    size: IndiaTikTokLogoSize = IndiaTikTokLogoSize.SMALL,
    modifier: Modifier = Modifier,
    heightOverride: Dp? = null,
    maxWidth: Dp? = null,
    showBorder: Boolean = false,
    borderColor: Color = NoirBorder,
    contentDescription: String = stringResource(R.string.cd_app_logo),
    testTag: String = "india_tiktok_logo",
) {
    val targetHeight = heightOverride ?: size.height
    val baseModifier = modifier
        .then(if (maxWidth != null) Modifier.widthIn(max = maxWidth) else Modifier)
        .height(targetHeight)
        .aspectRatio(1f, matchHeightConstraintsFirst = true)
        .clip(RoundedCornerShape(size.cornerRadius))
        .testTag(testTag)

    if (showBorder) {
        Surface(
            color = NoirBackground,
            shape = RoundedCornerShape(size.cornerRadius),
            border = BorderStroke(1.dp, borderColor),
            modifier = baseModifier,
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_logo_square),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else {
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_logo_square),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = baseModifier,
        )
    }
}

/**
 * Responsive banner version of the official attached KABRAZO logo (941x1672) that displays
 * the complete unmodified artwork cleanly with proportional sizing (zero crop / zero stretch).
 */
@Composable
fun IndiaTikTokLogoBanner(
    modifier: Modifier = Modifier,
    maxWidth: Dp = 220.dp,
    cornerRadius: Dp = 16.dp,
    showBorder: Boolean = true,
    borderColor: Color = Color(0x55F59E0B),
    contentDescription: String = stringResource(R.string.cd_app_logo),
    testTag: String = "india_tiktok_logo_banner",
) {
    Surface(
        color = NoirBackground,
        shape = RoundedCornerShape(cornerRadius),
        border = if (showBorder) BorderStroke(1.2.dp, borderColor) else null,
        modifier = modifier
            .widthIn(max = maxWidth)
            .aspectRatio(INDIA_TIKTOK_LOGO_ASPECT_RATIO)
            .testTag(testTag),
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_india_tiktok_logo),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Consistent branded header combining the official INDIA TIKTOK logo with a screen title/subtitle.
 */
@Composable
fun IndiaTikTokLogoHeader(
    title: String,
    subtitle: String? = null,
    logoSize: IndiaTikTokLogoSize = IndiaTikTokLogoSize.MEDIUM,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IndiaTikTokLogo(
            size = logoSize,
            showBorder = true,
            borderColor = NoirBorder,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = NoirTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Official KABRAZO Splash Screen displayed briefly on cold launch.
 */
@Composable
fun IndiaTikTokSplashScreen(
    onFinished: () -> Unit,
    durationMs: Long = 1100L,
) {
    val alpha = remember { Animatable(0f) }
    val scale = remember { Animatable(0.92f) }

    LaunchedEffect(Unit) {
        alpha.animateTo(1f, animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing))
        scale.animateTo(1f, animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing))
        delay(durationMs)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF14110B), NoirBackground, NoirBackground),
                )
            )
            .padding(horizontal = 24.dp)
            .testTag("india_tiktok_splash_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .alpha(alpha.value)
                .scale(scale.value),
        ) {
            IndiaTikTokLogoBanner(
                maxWidth = 220.dp,
                cornerRadius = 20.dp,
                showBorder = true,
                borderColor = Color(0x88F59E0B),
                testTag = "splash_logo",
            )
            Text(
                text = stringResource(R.string.brand_wordmark),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.6.sp,
                ),
                color = NoirTextPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.tagline),
                style = MaterialTheme.typography.bodyLarge,
                color = NoirTextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                color = CrimsonPrimary,
                trackColor = Color(0xFF27272A),
                modifier = Modifier
                    .widthIn(max = 180.dp)
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
            )
        }
        Text(
            text = "Trending Videos · Short Video Platform",
            style = MaterialTheme.typography.labelSmall,
            color = NoirTextMuted,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 28.dp),
        )
    }
}

/**
 * Reusable global loading screen featuring the official KABRAZO logo.
 */
@Composable
fun IndiaTikTokLoadingView(
    message: String = "Loading KABRAZO…",
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NoirBackground)
            .padding(24.dp)
            .testTag("india_tiktok_loading_view"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            IndiaTikTokLogoBanner(
                maxWidth = 220.dp,
                cornerRadius = 14.dp,
                showBorder = true,
                borderColor = NoirBorder,
                testTag = "loading_logo",
            )
            CircularProgressIndicator(
                color = CrimsonPrimary,
                strokeWidth = 3.dp,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = NoirTextSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}
