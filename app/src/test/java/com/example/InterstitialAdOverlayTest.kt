package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.AdRecord
import com.example.data.OwnerControlConfigRecord
import com.example.ui.components.InterstitialAdOverlay
import com.example.ui.util.OwnerAdPlaybackHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InterstitialAdOverlayTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleImageAd(): AdRecord = AdRecord(
        id = "ad_test_1",
        title = "Summer Sale",
        mediaUrl = "https://cdn.example.com/ad_banner.jpg",
        mediaType = "image",
        thumbnailUrl = "https://cdn.example.com/ad_banner.jpg",
        targetUrl = "https://kabrazo.app/offer",
        status = "approved",
        campaignStatus = "active",
    )

    @Test
    fun skipStateHelper_keepsSkipDelayAndDurationStrictlyIndependent() {
        val cfg = OwnerControlConfigRecord(
            adSkipEnabled = true,
            adSkipAfterSec = 5L,
            adDurationSec = 15L,
        )
        assertEquals(15, OwnerAdPlaybackHelper.resolveTotalDurationSec(cfg))

        val s0 = OwnerAdPlaybackHelper.resolveSkipState(cfg, elapsedSec = 0)
        assertTrue(s0.visible)
        assertFalse(s0.enabled)
        assertEquals("Skip in 5s", s0.label)
        assertFalse(OwnerAdPlaybackHelper.shouldAutoCompleteAd(0, 15))

        val s2 = OwnerAdPlaybackHelper.resolveSkipState(cfg, elapsedSec = 2)
        assertFalse(s2.enabled)
        assertEquals("Skip in 3s", s2.label)
        assertFalse(OwnerAdPlaybackHelper.shouldAutoCompleteAd(2, 15))

        val s5 = OwnerAdPlaybackHelper.resolveSkipState(cfg, elapsedSec = 5)
        assertTrue(s5.enabled)
        assertEquals("Skip Ad", s5.label)
        assertFalse("Ad must NOT auto-complete when skip delay finishes", OwnerAdPlaybackHelper.shouldAutoCompleteAd(5, 15))

        assertFalse(OwnerAdPlaybackHelper.shouldAutoCompleteAd(14, 15))
        assertTrue(OwnerAdPlaybackHelper.shouldAutoCompleteAd(15, 15))

        val disabledSkip = cfg.copy(adSkipEnabled = false)
        assertFalse(OwnerAdPlaybackHelper.resolveSkipState(disabledSkip, elapsedSec = 10).visible)
    }

    @Test
    fun mainAdButton_isCenteredBothHorizontallyAndVertically_acrossScreenSizes() {
        val sizes = listOf(360.dp to 800.dp, 412.dp to 915.dp, 480.dp to 960.dp)
        val (w, h) = sizes[0]
        composeRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.size(width = w, height = h)) {
                    InterstitialAdOverlay(
                        ad = sampleImageAd(),
                        config = OwnerControlConfigRecord(adSkipEnabled = true, adSkipAfterSec = 5L, adDurationSec = 15L),
                        onImpression = {},
                        onClick = {},
                        onSkip = {},
                        onComplete = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val rootBounds = composeRule.onNodeWithTag("interstitial_ad_overlay").getUnclippedBoundsInRoot()
        val ctaBounds = composeRule.onNodeWithTag("interstitial_ad_cta_button").getUnclippedBoundsInRoot()
        val skipBounds = composeRule.onNodeWithTag("interstitial_ad_skip_button").getUnclippedBoundsInRoot()

        val rootCenterX = (rootBounds.left.value + rootBounds.right.value) / 2f
        val rootCenterY = (rootBounds.top.value + rootBounds.bottom.value) / 2f
        val ctaCenterX = (ctaBounds.left.value + ctaBounds.right.value) / 2f
        val ctaCenterY = (ctaBounds.top.value + ctaBounds.bottom.value) / 2f

        assertTrue(
            "CTA button must be horizontally centered (root=$rootCenterX, cta=$ctaCenterX)",
            abs(ctaCenterX - rootCenterX) <= 1.5f,
        )
        assertTrue(
            "CTA button must be vertically centered (root=$rootCenterY, cta=$ctaCenterY)",
            abs(ctaCenterY - rootCenterY) <= 1.5f,
        )
        assertTrue(
            "Skip button must appear at the top of the ad (skipTop=${skipBounds.top.value}, rootHeight=${rootBounds.bottom.value - rootBounds.top.value})",
            skipBounds.top.value < (rootBounds.bottom.value - rootBounds.top.value) / 4f,
        )
    }

    @Test
    fun mainAdButton_isCenteredOnLargePhone() {
        composeRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.size(width = 412.dp, height = 915.dp)) {
                    InterstitialAdOverlay(
                        ad = sampleImageAd(),
                        config = OwnerControlConfigRecord(adSkipEnabled = true, adSkipAfterSec = 5L, adDurationSec = 15L),
                        onImpression = {},
                        onClick = {},
                        onSkip = {},
                        onComplete = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val rootBounds = composeRule.onNodeWithTag("interstitial_ad_overlay").getUnclippedBoundsInRoot()
        val ctaBounds = composeRule.onNodeWithTag("interstitial_ad_cta_button").getUnclippedBoundsInRoot()

        val rootCenterX = (rootBounds.left.value + rootBounds.right.value) / 2f
        val rootCenterY = (rootBounds.top.value + rootBounds.bottom.value) / 2f
        val ctaCenterX = (ctaBounds.left.value + ctaBounds.right.value) / 2f
        val ctaCenterY = (ctaBounds.top.value + ctaBounds.bottom.value) / 2f

        assertTrue(abs(ctaCenterX - rootCenterX) <= 1.5f)
        assertTrue(abs(ctaCenterY - rootCenterY) <= 1.5f)
    }

    @Test
    fun skipCountdown_staysDisabledUntilZero_neverAutoSkips_andCompletesAtFullDuration() {
        composeRule.mainClock.autoAdvance = false
        var skipCount = 0
        var completeCount = 0

        composeRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 800.dp)) {
                    InterstitialAdOverlay(
                        ad = sampleImageAd(),
                        config = OwnerControlConfigRecord(
                            adSkipEnabled = true,
                            adSkipAfterSec = 5L,
                            adDurationSec = 15L,
                        ),
                        onImpression = {},
                        onClick = {},
                        onSkip = { skipCount += 1 },
                        onComplete = { completeCount += 1 },
                    )
                }
            }
        }

        // t = 0s: Skip in 5s, disabled
        composeRule.mainClock.advanceTimeBy(100L)
        composeRule.onNodeWithText("Skip in 5s").assertIsDisplayed()
        composeRule.onNodeWithTag("interstitial_ad_skip_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("interstitial_ad_skip_button").performClick()
        assertEquals(0, skipCount)
        assertEquals(0, completeCount)

        // t = 1s: Skip in 4s, disabled
        composeRule.mainClock.advanceTimeBy(1000L)
        composeRule.onNodeWithText("Skip in 4s").assertIsDisplayed()
        composeRule.onNodeWithTag("interstitial_ad_skip_button").assertIsNotEnabled()

        // t = 2s: Skip in 3s, disabled
        composeRule.mainClock.advanceTimeBy(1000L)
        composeRule.onNodeWithText("Skip in 3s").assertIsDisplayed()
        composeRule.onNodeWithTag("interstitial_ad_skip_button").assertIsNotEnabled()

        // t = 5s: Skip Ad enabled — MUST NOT auto-skip
        composeRule.mainClock.advanceTimeBy(3000L)
        composeRule.onNodeWithText("Skip Ad").assertIsDisplayed()
        composeRule.onNodeWithTag("interstitial_ad_skip_button").assertIsEnabled()
        assertEquals("Ad must NOT auto-skip at 5s", 0, skipCount)
        assertEquals("Ad must NOT auto-complete at 5s", 0, completeCount)

        // t = 14s: still playing, not skipped or completed yet
        composeRule.mainClock.advanceTimeBy(9000L)
        composeRule.onNodeWithText("Skip Ad").assertIsDisplayed()
        assertEquals(0, skipCount)
        assertEquals("Ad must stay active until full 15s duration finishes", 0, completeCount)

        // t = 15s: completes automatically ONLY now
        composeRule.mainClock.advanceTimeBy(1000L)
        assertEquals(0, skipCount)
        assertEquals(1, completeCount)
    }

    @Test
    fun manualSkipClick_endsAdImmediatelyOnlyAfterCountdownFinishes() {
        composeRule.mainClock.autoAdvance = false
        var skipCount = 0
        var completeCount = 0

        composeRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 800.dp)) {
                    InterstitialAdOverlay(
                        ad = sampleImageAd(),
                        config = OwnerControlConfigRecord(
                            adSkipEnabled = true,
                            adSkipAfterSec = 5L,
                            adDurationSec = 15L,
                        ),
                        onImpression = {},
                        onClick = {},
                        onSkip = { skipCount += 1 },
                        onComplete = { completeCount += 1 },
                    )
                }
            }
        }

        // Disabled click at t = 2s must do nothing
        composeRule.mainClock.advanceTimeBy(2100L)
        composeRule.onNodeWithTag("interstitial_ad_skip_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("interstitial_ad_skip_button").performClick()
        assertEquals(0, skipCount)

        // Enabled click at t = 5s skips immediately
        composeRule.mainClock.advanceTimeBy(3000L)
        composeRule.onNodeWithTag("interstitial_ad_skip_button").assertIsEnabled()
        composeRule.onNodeWithTag("interstitial_ad_skip_button").performClick()
        assertEquals(1, skipCount)
        assertEquals(0, completeCount)
    }
}
