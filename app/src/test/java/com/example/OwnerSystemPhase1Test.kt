package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDownloadRecord
import com.example.data.ControlAuditLogRecord
import com.example.data.OwnerSystemPolicies
import com.example.data.ProblemReportRecord
import com.example.data.ReportRecord
import com.example.data.SeedCatalog
import com.example.data.UserRecord
import com.example.data.VideoRecord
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
class OwnerSystemPhase1Test {

    @Test
    fun `all 6 phase 1 master switches and ads flags default to OFF`() {
        val cfg = OwnerSystemPolicies.defaultConfig()
        assertFalse("Monetization must default OFF", cfg.monetizationEnabled)
        assertFalse("Advertisements must default OFF", cfg.advertisementsEnabled)
        assertFalse("Creator Payments must default OFF", cfg.creatorPaymentsEnabled)
        assertFalse("Automatic Payments must default OFF", cfg.automaticPaymentsEnabled)
        assertFalse("Ad Scheduling must default OFF", cfg.adSchedulingEnabled)
        assertFalse("Ad Playback must default OFF", cfg.adPlaybackEnabled)
        assertEquals("stopped", cfg.adScheduleStatus)
        assertFalse("Effective ad playback must be OFF by default", OwnerSystemPolicies.isAdPlaybackAllowed(cfg))

        val adsFlag = SeedCatalog.defaultFeatureFlags.first { it.key == "ads_enabled" }
        val adsMgmt = SeedCatalog.defaultFeatureFlags.first { it.key == "ads_management" }
        val monFlag = SeedCatalog.defaultFeatureFlags.first { it.key == "creator_monetization" }
        assertFalse("ads_enabled must default OFF", adsFlag.enabled)
        assertFalse("ads_management must default OFF", adsMgmt.enabled)
        assertFalse("creator_monetization must default OFF", monFlag.enabled)
    }

    @Test
    fun `payment limit strictly enforces 0 to 50000 INR range`() {
        assertTrue(OwnerSystemPolicies.validatePaymentAmount(0.0).isSuccess)
        assertTrue(OwnerSystemPolicies.validatePaymentAmount(1.0).isSuccess)
        assertTrue(OwnerSystemPolicies.validatePaymentAmount(25_000.0).isSuccess)
        assertTrue(OwnerSystemPolicies.validatePaymentAmount(50_000.0).isSuccess)

        assertTrue(OwnerSystemPolicies.validatePaymentAmount(-0.01).isFailure)
        assertTrue(OwnerSystemPolicies.validatePaymentAmount(-500.0).isFailure)
        assertTrue(OwnerSystemPolicies.validatePaymentAmount(50_000.01).isFailure)
        assertTrue(OwnerSystemPolicies.validatePaymentAmount(100_000.0).isFailure)
        assertTrue(OwnerSystemPolicies.validatePaymentAmount(Double.NaN).isFailure)
        assertTrue(OwnerSystemPolicies.validatePaymentAmount(Double.POSITIVE_INFINITY).isFailure)
    }

    @Test
    fun `ad duration allows exact 15 documented seconds options`() {
        val expected = listOf(1, 2, 3, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55, 60)
        assertEquals(expected, SeedCatalog.AD_DURATION_OPTIONS_SEC)
        expected.forEach { assertTrue(OwnerSystemPolicies.isValidAdDuration(it)) }
        assertFalse(OwnerSystemPolicies.isValidAdDuration(0))
        assertFalse(OwnerSystemPolicies.isValidAdDuration(4))
        assertFalse(OwnerSystemPolicies.isValidAdDuration(75))
    }

    @Test
    fun `skip button appears only after configured 1s 2s or 3s delay when enabled`() {
        assertEquals(listOf(1, 2, 3), SeedCatalog.AD_SKIP_OPTIONS_SEC)
        listOf(1, 2, 3).forEach { delaySec ->
            val cfg = OwnerSystemPolicies.defaultConfig().copy(
                adSkipEnabled = true,
                adSkipAfterSec = delaySec.toLong(),
            )
            assertFalse("Should be hidden before ${delaySec}s", OwnerSystemPolicies.shouldShowSkipButton(cfg, delaySec - 1))
            assertTrue("Should appear at ${delaySec}s", OwnerSystemPolicies.shouldShowSkipButton(cfg, delaySec))
            assertTrue("Should stay visible after ${delaySec}s", OwnerSystemPolicies.shouldShowSkipButton(cfg, delaySec + 5))

            val disabled = cfg.copy(adSkipEnabled = false)
            assertFalse("Should stay hidden when disabled", OwnerSystemPolicies.shouldShowSkipButton(disabled, delaySec + 10))
        }
    }

    @Test
    fun `ad playback requires master ON playback ON and schedule active`() {
        val base = OwnerSystemPolicies.defaultConfig()
        assertFalse(OwnerSystemPolicies.isAdPlaybackAllowed(base))
        assertFalse(OwnerSystemPolicies.isAdPlaybackAllowed(base.copy(advertisementsEnabled = true)))
        assertFalse(OwnerSystemPolicies.isAdPlaybackAllowed(base.copy(advertisementsEnabled = true, adPlaybackEnabled = true, adScheduleStatus = "paused")))
        assertFalse(OwnerSystemPolicies.isAdPlaybackAllowed(base.copy(advertisementsEnabled = true, adPlaybackEnabled = true, adScheduleStatus = "stopped")))
        assertTrue(OwnerSystemPolicies.isAdPlaybackAllowed(base.copy(advertisementsEnabled = true, adPlaybackEnabled = true, adScheduleStatus = "active")))
    }

    @Test
    fun `download and platform stats compute exact real counts with zero invented numbers`() {
        val tz = TimeZone.getTimeZone(SeedCatalog.TIMEZONE)
        val now = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 20, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val earlierToday = Calendar.getInstance(tz).apply {
            timeInMillis = now.timeInMillis
            add(Calendar.HOUR_OF_DAY, -2)
        }
        val sameMonthEarlier = Calendar.getInstance(tz).apply {
            timeInMillis = now.timeInMillis
            set(Calendar.DAY_OF_MONTH, 2)
        }
        val lastMonth = Calendar.getInstance(tz).apply {
            timeInMillis = now.timeInMillis
            add(Calendar.MONTH, -1)
        }

        val downloads = listOf(
            AppDownloadRecord(id = "d1", userId = "u1", createdAt = Timestamp(Date(earlierToday.timeInMillis))),
            AppDownloadRecord(id = "d2", userId = "u2", createdAt = Timestamp(Date(sameMonthEarlier.timeInMillis))),
            AppDownloadRecord(id = "d3", userId = "u3", createdAt = Timestamp(Date(lastMonth.timeInMillis))),
        )
        val users = listOf(
            UserRecord(id = "u1", userId = "u1"),
            UserRecord(id = "u2", userId = "u2"),
        )
        val videos = listOf(
            VideoRecord(id = "v1", userId = "u1", viewsCount = 120L),
            VideoRecord(id = "v2", userId = "u1", viewsCount = 80L),
        )
        val stats = OwnerSystemPolicies.computePlatformStats(
            users = users,
            videos = videos,
            downloads = downloads,
            auditLogs = listOf(ControlAuditLogRecord(id = "l1")),
            reports = listOf(ReportRecord(id = "r1", status = "open")),
            tickets = listOf(ProblemReportRecord(id = "t1", status = "resolved")),
            nowMillis = now.timeInMillis,
        )

        assertEquals(2, stats.totalUsers)
        assertEquals(1, stats.totalCreators)
        assertEquals(2, stats.totalVideos)
        assertEquals(200L, stats.totalViews)
        assertEquals(3, stats.downloads.total)
        assertEquals(1, stats.downloads.daily)
        assertEquals(2, stats.downloads.monthly)
        assertEquals(1, stats.openReports)
        assertEquals(0, stats.openTickets)
        assertEquals(6, stats.totalActivity)
    }

    @Test
    fun `owner license ref masks sensitive suffix safely`() {
        assertEquals("IND-OWN-••••-777", OwnerSystemPolicies.maskLicenseRef(""))
        assertEquals("••••9999", OwnerSystemPolicies.maskLicenseRef("SECRET-KEY-9999"))
    }

    @Test
    fun `owner phase 1 PDF report generates valid spec-compliant PDF bytes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val items = AuditReportExporter.buildOwnerSystemReportItems(
            ownerEmail = SeedCatalog.OWNER_EMAIL,
            licenseStatus = "active",
            totalUsers = 2,
            totalCreators = 1,
            totalVideos = 2,
            totalViews = 200L,
            totalDownloads = 3,
            dailyDownloads = 1,
            monthlyDownloads = 2,
            monetizationOn = false,
            adsOn = false,
            creatorPaymentsOn = false,
            autoPaymentsOn = false,
            adSchedulingOn = false,
            adPlaybackOn = false,
            adDurationSec = 15L,
            adSkipEnabled = true,
            adSkipAfterSec = 3L,
            paymentCount = 0,
            openReports = 0,
            openTickets = 0,
        )
        assertEquals(8, items.size)
        val missing = MissingSystemsChecker.inspect(context)
        val pdfBytes = AuditReportExporter.buildPdfBytes(items, missing, "2026-12-20 10:35:00 UTC")
        assertTrue(pdfBytes.size > 300)
        assertEquals("%PDF-", String(pdfBytes.copyOfRange(0, 5), Charsets.US_ASCII))
    }
}
