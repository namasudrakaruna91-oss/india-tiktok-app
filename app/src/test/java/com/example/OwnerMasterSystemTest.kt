package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AdEventRecord
import com.example.data.AdRecord
import com.example.data.AppDownloadRecord
import com.example.data.OwnerMediaRecord
import com.example.data.OwnerSystemPolicies
import com.example.data.SeedCatalog
import com.example.ui.navigation.AppRoute
import com.example.ui.util.AuditReportExporter
import com.example.ui.util.MissingSystemsChecker
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OwnerMasterSystemTest {

    @Test
    fun `all expanded master switches and auto rules default strictly to OFF`() {
        val cfg = OwnerSystemPolicies.defaultConfig()
        assertFalse(cfg.monetizationEnabled)
        assertEquals("off", cfg.monetizationStatus)
        assertFalse(cfg.automaticMonetizationEnabled)
        assertFalse(cfg.automaticCampaignActivationEnabled)
        assertFalse(cfg.monetizationAutoRuleEnabled)
        assertFalse(cfg.advertisementsEnabled)
        assertFalse(cfg.creatorPaymentsEnabled)
        assertFalse(cfg.automaticPaymentsEnabled)
        assertFalse(cfg.adSchedulingEnabled)
        assertFalse(cfg.adPlaybackEnabled)
        assertEquals(0.0, cfg.monetizationTargetAmountInr, 0.0)
        assertEquals(0L, cfg.monetizationViewsTarget)
        assertEquals("off", OwnerSystemPolicies.effectiveMonetizationStatus(cfg))
    }

    @Test
    fun `monetization status supports off on and paused cleanly`() {
        val base = OwnerSystemPolicies.defaultConfig()
        assertEquals("off", OwnerSystemPolicies.effectiveMonetizationStatus(base))
        assertEquals("on", OwnerSystemPolicies.effectiveMonetizationStatus(base.copy(monetizationEnabled = true, monetizationStatus = "on")))
        assertEquals("paused", OwnerSystemPolicies.effectiveMonetizationStatus(base.copy(monetizationEnabled = false, monetizationStatus = "paused")))
        assertEquals("paused", OwnerSystemPolicies.effectiveMonetizationStatus(base.copy(monetizationEnabled = true, monetizationStatus = "paused")))
    }

    @Test
    fun `views target enforces 0 to 2000000 and computes remaining views accurately`() {
        assertTrue(OwnerSystemPolicies.validateViewsTarget(0L).isSuccess)
        assertTrue(OwnerSystemPolicies.validateViewsTarget(500_000L).isSuccess)
        assertTrue(OwnerSystemPolicies.validateViewsTarget(2_000_000L).isSuccess)
        assertTrue(OwnerSystemPolicies.validateViewsTarget(-1L).isFailure)
        assertTrue(OwnerSystemPolicies.validateViewsTarget(2_000_001L).isFailure)

        assertEquals(1_250_000L, OwnerSystemPolicies.computeRemainingViews(750_000L, 2_000_000L))
        assertEquals(0L, OwnerSystemPolicies.computeRemainingViews(2_500_000L, 2_000_000L))
    }

    @Test
    fun `owner media validation enforces type whitelist and max size limits`() {
        assertTrue(OwnerSystemPolicies.validateOwnerMediaFile("promo.mp4", "video/mp4", 50_000_000L).isSuccess)
        assertTrue(OwnerSystemPolicies.validateOwnerMediaFile("banner.png", "image/png", 2_000_000L).isSuccess)
        assertTrue(OwnerSystemPolicies.validateOwnerMediaFile("bad.exe", "application/octet-stream", 1024L).isFailure)
        assertTrue(OwnerSystemPolicies.validateOwnerMediaFile("", "video/mp4", 1024L).isFailure)
        assertTrue(OwnerSystemPolicies.validateOwnerMediaFile("huge.mp4", "video/mp4", SeedCatalog.OWNER_MEDIA_MAX_VIDEO_BYTES + 1).isFailure)
        assertTrue(OwnerSystemPolicies.validateOwnerMediaFile("huge.jpg", "image/jpeg", SeedCatalog.OWNER_MEDIA_MAX_IMAGE_BYTES + 1).isFailure)
    }

    @Test
    fun `weekly download stats and 7 day trend compute exact buckets`() {
        val tz = TimeZone.getTimeZone(SeedCatalog.TIMEZONE)
        val now = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 20, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val today = Calendar.getInstance(tz).apply { timeInMillis = now.timeInMillis; add(Calendar.HOUR_OF_DAY, -1) }
        val threeDaysAgo = Calendar.getInstance(tz).apply { timeInMillis = now.timeInMillis; add(Calendar.DAY_OF_YEAR, -3) }
        val tenDaysAgo = Calendar.getInstance(tz).apply { timeInMillis = now.timeInMillis; add(Calendar.DAY_OF_YEAR, -10) }

        val downloads = listOf(
            AppDownloadRecord(id = "d1", userId = "u1", createdAt = Timestamp(Date(today.timeInMillis))),
            AppDownloadRecord(id = "d2", userId = "u2", createdAt = Timestamp(Date(threeDaysAgo.timeInMillis))),
            AppDownloadRecord(id = "d3", userId = "u3", createdAt = Timestamp(Date(tenDaysAgo.timeInMillis))),
        )
        val stats = OwnerSystemPolicies.computeDownloadStats(downloads, nowMillis = now.timeInMillis)
        assertEquals(3, stats.total)
        assertEquals(1, stats.daily)
        assertEquals(2, stats.weekly)
        assertEquals(3, stats.monthly)
        assertEquals(7, stats.trend7Days.size)
        assertEquals(2, stats.trend7Days.sumOf { it.count })
    }

    @Test
    fun `ad performance aggregates real media campaigns impressions clicks and skips`() {
        val media = listOf(
            OwnerMediaRecord(id = "m1", active = true, deleted = false),
            OwnerMediaRecord(id = "m2", active = false, deleted = false),
            OwnerMediaRecord(id = "m3", active = false, deleted = true),
        )
        val ads = listOf(
            AdRecord(id = "a1", status = "approved", campaignStatus = "active", impressions = 100, clicks = 12, skipCount = 40),
            AdRecord(id = "a2", status = "approved", campaignStatus = "paused", impressions = 50, clicks = 5, skipCount = 20),
            AdRecord(id = "a3", status = "approved", campaignStatus = "completed", impressions = 20, clicks = 2, skipCount = 5),
            AdRecord(id = "a4", status = "approved", campaignStatus = "stopped", deleted = true, impressions = 999, clicks = 99),
        )
        val events = listOf(
            AdEventRecord(id = "e1", adId = "a1", eventType = "impression"),
            AdEventRecord(id = "e2", adId = "a1", eventType = "click"),
        )
        val perf = OwnerSystemPolicies.computeAdPerformance(media, ads, events)
        assertEquals(2, perf.totalUploadedMedia)
        assertEquals(1, perf.activeMediaCount)
        assertEquals(1, perf.deletedMediaCount)
        assertEquals(3, perf.totalCampaigns)
        assertEquals(1, perf.activeCampaigns)
        assertEquals(1, perf.pausedCampaigns)
        assertEquals(1, perf.completedCampaigns)
        assertEquals(170L, perf.totalImpressions)
        assertEquals(19L, perf.totalClicks)
        assertEquals(65L, perf.totalSkips)
    }

    @Test
    fun `app route count invariant remains 40 and expanded PDF report exports cleanly`() {
        assertEquals(40, AppRoute.totalRouteCount)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val items = AuditReportExporter.buildOwnerSystemReportItems(
            ownerEmail = SeedCatalog.OWNER_EMAIL,
            licenseStatus = "active",
            totalUsers = 5,
            totalCreators = 2,
            totalVideos = 4,
            totalViews = 1000L,
            totalDownloads = 10,
            dailyDownloads = 2,
            monthlyDownloads = 8,
            monetizationOn = false,
            adsOn = false,
            creatorPaymentsOn = false,
            autoPaymentsOn = false,
            adSchedulingOn = false,
            adPlaybackOn = false,
            adDurationSec = 15L,
            adSkipEnabled = true,
            adSkipAfterSec = 3L,
            paymentCount = 1,
            openReports = 0,
            openTickets = 0,
            weeklyDownloads = 5,
            monetizationStatus = "off",
            autoMonetizationOn = false,
            autoCampaignActivationOn = false,
            monetizationTargetInr = 25_000.0,
            monetizationViewsTarget = 1_000_000L,
            uploadedAdMediaCount = 2,
            activeCampaignCount = 1,
            deleteLogCount = 3,
        )
        assertTrue(items.any { it.reason.contains("Weekly: 5") })
        assertTrue(items.any { it.reason.contains("Views Target: 1000000") })
        assertTrue(items.any { it.reason.contains("Uploaded Media: 2") })
        val pdfBytes = AuditReportExporter.buildPdfBytes(items, MissingSystemsChecker.inspect(context), "2026-12-20 11:00:00 UTC")
        assertTrue(pdfBytes.size > 300)
        assertEquals("%PDF-", String(pdfBytes.copyOfRange(0, 5), Charsets.US_ASCII))
    }
}
