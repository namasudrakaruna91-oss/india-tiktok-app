package com.example

import com.example.data.AdRecord
import com.example.data.OwnerControlConfigRecord
import com.example.data.OwnerMediaRecord
import com.example.ui.util.OwnerAdPlaybackHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerAdPlaybackHelperTest {

    private val runningConfig = OwnerControlConfigRecord(
        advertisementsEnabled = true,
        adPlaybackEnabled = true,
        adScheduleStatus = "active",
        adDurationSec = 15L,
        adSkipEnabled = true,
        adSkipAfterSec = 3L,
    )

    @Test
    fun resolveEligibleAds_filtersInactiveDeletedPendingOutOfWindowAndBlankUrl() {
        val media = listOf(
            OwnerMediaRecord(
                id = "m1",
                title = "Linked Video Ad",
                mediaType = "ad_video",
                mimeType = "video/mp4",
                remoteUrl = "https://res.cloudinary.com/qjgj6a3a/video/upload/v1/linked.mp4",
                active = true,
                deleted = false,
            )
        )
        val ads = listOf(
            AdRecord(
                id = "ok_direct",
                title = "Direct Image Ad",
                status = "approved",
                campaignStatus = "active",
                mediaUrl = "https://res.cloudinary.com/qjgj6a3a/image/upload/v1/banner.jpg",
                mediaType = "image",
                startDate = "2026-12-01",
                endDate = "2027-01-31",
            ),
            AdRecord(
                id = "ok_linked",
                title = "Linked Video Ad",
                status = "approved",
                campaignStatus = "active",
                ownerMediaId = "m1",
                startDate = "2026-12-01",
                endDate = "",
            ),
            AdRecord(
                id = "deleted",
                title = "Deleted Ad",
                status = "approved",
                campaignStatus = "active",
                mediaUrl = "https://res.cloudinary.com/qjgj6a3a/image/upload/v1/del.jpg",
                deleted = true,
            ),
            AdRecord(
                id = "paused",
                title = "Paused Ad",
                status = "approved",
                campaignStatus = "paused",
                mediaUrl = "https://res.cloudinary.com/qjgj6a3a/image/upload/v1/p.jpg",
            ),
            AdRecord(
                id = "pending",
                title = "Pending Ad",
                status = "pending",
                campaignStatus = "active",
                mediaUrl = "https://res.cloudinary.com/qjgj6a3a/image/upload/v1/pen.jpg",
            ),
            AdRecord(
                id = "future",
                title = "Future Ad",
                status = "approved",
                campaignStatus = "active",
                mediaUrl = "https://res.cloudinary.com/qjgj6a3a/image/upload/v1/f.jpg",
                startDate = "2027-05-01",
            ),
            AdRecord(
                id = "expired",
                title = "Expired Ad",
                status = "approved",
                campaignStatus = "active",
                mediaUrl = "https://res.cloudinary.com/qjgj6a3a/image/upload/v1/e.jpg",
                endDate = "2026-01-01",
            ),
            AdRecord(
                id = "blank_url",
                title = "No Media Ad",
                status = "approved",
                campaignStatus = "active",
                mediaUrl = "",
            ),
        )

        val result = OwnerAdPlaybackHelper.resolveEligibleAds(ads, media, todayIso = "2026-12-28")
        assertEquals(listOf("ok_direct", "ok_linked"), result.map { it.id })
        assertEquals(
            "https://res.cloudinary.com/qjgj6a3a/video/upload/v1/linked.mp4",
            result.last().mediaUrl,
        )
        assertEquals("video", result.last().mediaType)
    }

    @Test
    fun shouldShowInterstitialAd_respectsMasterPlaybackScheduleEmptyFrequencyAndCooldown() {
        val sampleAd = listOf(
            AdRecord(
                id = "a1",
                title = "Active Ad",
                status = "approved",
                campaignStatus = "active",
                mediaUrl = "https://res.cloudinary.com/qjgj6a3a/image/upload/v1/a.jpg",
                mediaType = "image",
            )
        )

        // Never shows blank screen when no ads uploaded
        assertFalse(
            OwnerAdPlaybackHelper.shouldShowInterstitialAd(
                config = runningConfig,
                eligibleAds = emptyList(),
                swipesSinceLastAd = 10,
                lastShownAtMs = 0L,
                nowMs = 100_000L,
            )
        )
        // Master OFF
        assertFalse(
            OwnerAdPlaybackHelper.shouldShowInterstitialAd(
                config = runningConfig.copy(advertisementsEnabled = false),
                eligibleAds = sampleAd,
                swipesSinceLastAd = 10,
                lastShownAtMs = 0L,
                nowMs = 100_000L,
            )
        )
        // Playback OFF
        assertFalse(
            OwnerAdPlaybackHelper.shouldShowInterstitialAd(
                config = runningConfig.copy(adPlaybackEnabled = false),
                eligibleAds = sampleAd,
                swipesSinceLastAd = 10,
                lastShownAtMs = 0L,
                nowMs = 100_000L,
            )
        )
        // Schedule stopped / paused
        assertFalse(
            OwnerAdPlaybackHelper.shouldShowInterstitialAd(
                config = runningConfig.copy(adScheduleStatus = "paused"),
                eligibleAds = sampleAd,
                swipesSinceLastAd = 10,
                lastShownAtMs = 0L,
                nowMs = 100_000L,
            )
        )
        // Frequency gate
        assertFalse(
            OwnerAdPlaybackHelper.shouldShowInterstitialAd(
                config = runningConfig,
                eligibleAds = sampleAd,
                swipesSinceLastAd = 3,
                lastShownAtMs = 0L,
                nowMs = 100_000L,
            )
        )
        // Cooldown gate
        assertFalse(
            OwnerAdPlaybackHelper.shouldShowInterstitialAd(
                config = runningConfig,
                eligibleAds = sampleAd,
                swipesSinceLastAd = 5,
                lastShownAtMs = 80_000L,
                nowMs = 100_000L,
            )
        )
        // All conditions satisfied
        assertTrue(
            OwnerAdPlaybackHelper.shouldShowInterstitialAd(
                config = runningConfig,
                eligibleAds = sampleAd,
                swipesSinceLastAd = 4,
                lastShownAtMs = 30_000L,
                nowMs = 100_000L,
            )
        )
    }

    @Test
    fun isSafeClickUrl_allowsHttpHttpsAndBlocksUnsafeSchemes() {
        assertTrue(OwnerAdPlaybackHelper.isSafeClickUrl("https://kabrazo.app"))
        assertTrue(OwnerAdPlaybackHelper.isSafeClickUrl("http://example.com/offer"))
        assertFalse(OwnerAdPlaybackHelper.isSafeClickUrl(""))
        assertFalse(OwnerAdPlaybackHelper.isSafeClickUrl("javascript:alert(1)"))
        assertFalse(OwnerAdPlaybackHelper.isSafeClickUrl("data:text/html,hi"))
    }

    @Test
    fun resolveAdThumbnailUrl_and_pickNextAd() {
        val imageAd = AdRecord(
            id = "img",
            mediaUrl = "https://res.cloudinary.com/qjgj6a3a/image/upload/v1/ad.png",
            mediaType = "image",
        )
        val videoAd = AdRecord(
            id = "vid",
            mediaUrl = "https://res.cloudinary.com/qjgj6a3a/video/upload/v1/ad.mp4",
            mediaType = "video",
        )
        val emptyAd = AdRecord(id = "empty")

        assertEquals(imageAd.mediaUrl, OwnerAdPlaybackHelper.resolveAdThumbnailUrl(imageAd))
        val derived = OwnerAdPlaybackHelper.resolveAdThumbnailUrl(videoAd)
        assertTrue("Expected derived video thumb to include so_0 and .jpg, got $derived", derived.contains("so_0") && derived.endsWith(".jpg"))
        assertEquals("", OwnerAdPlaybackHelper.resolveAdThumbnailUrl(emptyAd))

        assertNull(OwnerAdPlaybackHelper.pickNextAd(emptyList(), 0))
        val picked = OwnerAdPlaybackHelper.pickNextAd(listOf(imageAd, videoAd), 3)
        assertNotNull(picked)
        assertEquals("vid", picked?.id)
    }
}
