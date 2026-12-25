package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class OwnerDownloadTrendPoint(
    val label: String,
    val count: Int,
)

data class OwnerDownloadStats(
    val total: Int = 0,
    val daily: Int = 0,
    val weekly: Int = 0,
    val monthly: Int = 0,
    val trend7Days: List<OwnerDownloadTrendPoint> = emptyList(),
)

data class OwnerAdPerformance(
    val totalUploadedMedia: Int = 0,
    val activeMediaCount: Int = 0,
    val deletedMediaCount: Int = 0,
    val totalCampaigns: Int = 0,
    val activeCampaigns: Int = 0,
    val pausedCampaigns: Int = 0,
    val completedCampaigns: Int = 0,
    val pendingCampaigns: Int = 0,
    val totalImpressions: Long = 0L,
    val totalClicks: Long = 0L,
    val totalSkips: Long = 0L,
)

data class OwnerPlatformStats(
    val totalUsers: Int = 0,
    val totalCreators: Int = 0,
    val totalVideos: Int = 0,
    val totalViews: Long = 0L,
    val downloads: OwnerDownloadStats = OwnerDownloadStats(),
    val totalActivity: Int = 0,
    val openReports: Int = 0,
    val openTickets: Int = 0,
)

/**
 * Pure, testable Owner System policy rules for Phase 1.
 * All defaults stay OFF, payments enforce ₹0–₹50,000, and views targets enforce 0–2,000,000.
 */
object OwnerSystemPolicies {
    const val MIN_PAYMENT_INR = SeedCatalog.OWNER_PAYMENT_MIN_INR
    const val MAX_PAYMENT_INR = SeedCatalog.OWNER_PAYMENT_MAX_INR
    const val MIN_VIEWS_TARGET = SeedCatalog.OWNER_VIEWS_TARGET_MIN
    const val MAX_VIEWS_TARGET = SeedCatalog.OWNER_VIEWS_TARGET_MAX

    val ALLOWED_PAYMENT_STAGES = setOf("first", "second", "third", "custom")
    val ALLOWED_PAYMENT_STATUSES = setOf("pending", "approved", "rejected", "scheduled", "held")
    val ALLOWED_SCHEDULE_STATUSES = setOf("active", "paused", "stopped")
    val ALLOWED_MONETIZATION_STATUSES = setOf("off", "on", "paused")
    val ALLOWED_MEDIA_TYPES = listOf("ad_video", "promo_video", "image", "banner", "other")
    val ALLOWED_VIDEO_MIMES = setOf("video/mp4", "video/webm", "video/quicktime", "video/3gpp", "video/x-matroska", "video/mov")
    val ALLOWED_IMAGE_MIMES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp", "image/gif", "image/heic", "image/heif")

    fun defaultConfig(): OwnerControlConfigRecord = OwnerControlConfigRecord(
        id = "master",
        monetizationEnabled = false,
        monetizationStatus = "off",
        automaticMonetizationEnabled = false,
        automaticCampaignActivationEnabled = false,
        monetizationTargetAmountInr = 0.0,
        monetizationViewsTarget = 0L,
        monetizationAutoRuleEnabled = false,
        monetizationStartDate = "",
        monetizationStartTime = "",
        monetizationStopDate = "",
        monetizationStopTime = "",
        advertisementsEnabled = false,
        creatorPaymentsEnabled = false,
        automaticPaymentsEnabled = false,
        adSchedulingEnabled = false,
        adPlaybackEnabled = false,
        adDurationSec = 15L,
        adSkipEnabled = true,
        adSkipAfterSec = 3L,
        adScheduleStatus = "stopped",
        adScheduleDays = 0L,
        adScheduleMonths = 0L,
        adScheduleYears = 0L,
        adStartDate = "",
        adEndDate = "",
        adStartTime = "",
        adEndTime = "",
        adDailyCampaignLimit = 0L,
        adTotalCampaignLimit = 0L,
        musicLibraryEnabled = true,
        videoUploadsEnabled = true,
        commentsEnabled = true,
        likesEnabled = true,
        sharingEnabled = true,
        notificationsEnabled = true,
        appUpdatesEnabled = true,
        downloadsEnabled = true,
        spellCheckEnabled = true,
        creatorCenterEnabled = false,
        copyrightCheckEnabled = true,
        safeSearchEnabled = true,
        updatedBy = SeedCatalog.OWNER_USERNAME,
    )

    fun validatePaymentAmount(amountInr: Double): Result<Double> {
        if (amountInr.isNaN() || amountInr.isInfinite()) {
            return Result.failure(IllegalArgumentException("Enter a valid numeric payment amount."))
        }
        if (amountInr < MIN_PAYMENT_INR) {
            return Result.failure(IllegalArgumentException("Payment amount cannot be negative (minimum ₹0)."))
        }
        if (amountInr > MAX_PAYMENT_INR) {
            return Result.failure(
                IllegalArgumentException("Payment limit exceeded: maximum individual payment is ₹50,000.")
            )
        }
        return Result.success(amountInr)
    }

    fun validateViewsTarget(views: Long): Result<Long> {
        if (views < MIN_VIEWS_TARGET) {
            return Result.failure(IllegalArgumentException("Views target cannot be negative (minimum 0)."))
        }
        if (views > MAX_VIEWS_TARGET) {
            return Result.failure(IllegalArgumentException("Views target limit exceeded: maximum is 2,000,000 views."))
        }
        return Result.success(views)
    }

    fun computeRemainingViews(actualViews: Long, targetViews: Long): Long =
        (targetViews - actualViews).coerceAtLeast(0L)

    fun validateOwnerMediaFile(
        fileName: String,
        mimeType: String?,
        sizeBytes: Long,
    ): Result<Unit> {
        val cleanName = fileName.trim()
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("File name is required."))
        }
        if (sizeBytes < 0L) {
            return Result.failure(IllegalArgumentException("Invalid file size."))
        }
        val cleanMime = mimeType?.lowercase(Locale.US)?.trim().orEmpty()
        val ext = cleanName.substringAfterLast('.', "").lowercase(Locale.US)
        val isVideo = cleanMime in ALLOWED_VIDEO_MIMES || ext in setOf("mp4", "webm", "mov", "3gp", "3gpp", "mkv", "m4v")
        val isImage = cleanMime in ALLOWED_IMAGE_MIMES || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif")
        if (!isVideo && !isImage) {
            return Result.failure(
                IllegalArgumentException("Unsupported file type. Choose MP4/WEBM/MOV/3GP/MKV video or JPG/PNG/WEBP/GIF/HEIC image.")
            )
        }
        if (isVideo && sizeBytes > SeedCatalog.OWNER_MEDIA_MAX_VIDEO_BYTES) {
            return Result.failure(IllegalArgumentException("Video exceeds 100 MB limit."))
        }
        if (isImage && sizeBytes > SeedCatalog.OWNER_MEDIA_MAX_IMAGE_BYTES) {
            return Result.failure(IllegalArgumentException("Image exceeds 10 MB limit."))
        }
        return Result.success(Unit)
    }

    fun isValidAdDuration(seconds: Int): Boolean = seconds in SeedCatalog.AD_DURATION_OPTIONS_SEC

    fun isValidAdSkipAfter(seconds: Int): Boolean = seconds in SeedCatalog.AD_SKIP_OPTIONS_SEC

    fun isAdPlaybackAllowed(config: OwnerControlConfigRecord): Boolean =
        config.advertisementsEnabled &&
            config.adPlaybackEnabled &&
            config.adScheduleStatus == "active"

    fun effectiveMonetizationStatus(config: OwnerControlConfigRecord): String = when {
        config.monetizationStatus == "paused" -> "paused"
        config.monetizationEnabled || config.monetizationStatus == "on" -> "on"
        else -> "off"
    }

    fun shouldShowSkipButton(config: OwnerControlConfigRecord, elapsedSeconds: Int): Boolean {
        if (!config.adSkipEnabled) return false
        val wait = config.adSkipAfterSec.toInt().coerceIn(1, 3)
        return elapsedSeconds >= wait
    }

    fun computeDownloadStats(
        downloads: List<AppDownloadRecord>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZoneId: String = SeedCatalog.TIMEZONE,
    ): OwnerDownloadStats {
        val tz = TimeZone.getTimeZone(timeZoneId)
        val dayFmt = SimpleDateFormat("dd MMM", Locale.US).apply { timeZone = tz }
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val bucketKeys = mutableListOf<String>()
        val bucketLabels = mutableMapOf<String, String>()
        val bucketCounts = mutableMapOf<String, Int>()
        for (daysAgo in 6 downTo 0) {
            val c = Calendar.getInstance(tz).apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, -daysAgo)
            }
            val key = keyFmt.format(c.time)
            bucketKeys += key
            bucketLabels[key] = dayFmt.format(c.time)
            bucketCounts[key] = 0
        }

        if (downloads.isEmpty()) {
            return OwnerDownloadStats(
                trend7Days = bucketKeys.map { OwnerDownloadTrendPoint(bucketLabels[it] ?: it, 0) }
            )
        }

        val nowCal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
        val nowYear = nowCal.get(Calendar.YEAR)
        val nowMonth = nowCal.get(Calendar.MONTH)
        val nowDay = nowCal.get(Calendar.DAY_OF_YEAR)
        val weekStartMillis = Calendar.getInstance(tz).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -6)
        }.timeInMillis

        var daily = 0
        var weekly = 0
        var monthly = 0
        downloads.forEach { d ->
            val millis = d.createdAt?.toDate()?.time ?: return@forEach
            val cal = Calendar.getInstance(tz).apply { timeInMillis = millis }
            if (cal.get(Calendar.YEAR) == nowYear && cal.get(Calendar.MONTH) == nowMonth) {
                monthly++
                if (cal.get(Calendar.DAY_OF_YEAR) == nowDay) {
                    daily++
                }
            }
            if (millis in weekStartMillis..nowMillis) {
                weekly++
                val k = keyFmt.format(cal.time)
                if (bucketCounts.containsKey(k)) {
                    bucketCounts[k] = (bucketCounts[k] ?: 0) + 1
                }
            }
        }
        return OwnerDownloadStats(
            total = downloads.size,
            daily = daily,
            weekly = weekly,
            monthly = monthly,
            trend7Days = bucketKeys.map { OwnerDownloadTrendPoint(bucketLabels[it] ?: it, bucketCounts[it] ?: 0) },
        )
    }

    fun computeAdPerformance(
        media: List<OwnerMediaRecord>,
        ads: List<AdRecord>,
        adEvents: List<AdEventRecord> = emptyList(),
    ): OwnerAdPerformance {
        val visibleAds = ads.filterNot { it.deleted }
        val activeCampaigns = visibleAds.count {
            it.campaignStatus == "active" || (it.campaignStatus == "pending" && it.status == "approved")
        }
        val pausedCampaigns = visibleAds.count { it.campaignStatus == "paused" }
        val completedCampaigns = visibleAds.count { it.campaignStatus == "completed" || it.campaignStatus == "stopped" }
        val pendingCampaigns = visibleAds.count { it.status == "pending" && it.campaignStatus == "pending" }
        val docImpressions = visibleAds.sumOf { it.impressions }
        val docClicks = visibleAds.sumOf { it.clicks }
        val docSkips = visibleAds.sumOf { it.skipCount }
        val evtImpressions = adEvents.count { it.eventType == "impression" }.toLong()
        val evtClicks = adEvents.count { it.eventType == "click" }.toLong()
        return OwnerAdPerformance(
            totalUploadedMedia = media.count { !it.deleted },
            activeMediaCount = media.count { !it.deleted && it.active },
            deletedMediaCount = media.count { it.deleted },
            totalCampaigns = visibleAds.size,
            activeCampaigns = activeCampaigns,
            pausedCampaigns = pausedCampaigns,
            completedCampaigns = completedCampaigns,
            pendingCampaigns = pendingCampaigns,
            totalImpressions = maxOf(docImpressions, evtImpressions),
            totalClicks = maxOf(docClicks, evtClicks),
            totalSkips = docSkips,
        )
    }

    fun computePlatformStats(
        users: List<UserRecord>,
        videos: List<VideoRecord>,
        downloads: List<AppDownloadRecord>,
        auditLogs: List<ControlAuditLogRecord>,
        reports: List<ReportRecord>,
        tickets: List<ProblemReportRecord>,
        nowMillis: Long = System.currentTimeMillis(),
    ): OwnerPlatformStats {
        val creatorIds = videos.map { it.userId }.filter { it.isNotBlank() }.toSet()
        val dlStats = computeDownloadStats(downloads, nowMillis)
        val totalViews = videos.sumOf { it.viewsCount }
        val openReports = reports.count { it.status == "open" }
        val openTickets = tickets.count { it.status == "open" }
        return OwnerPlatformStats(
            totalUsers = users.size,
            totalCreators = creatorIds.size,
            totalVideos = videos.size,
            totalViews = totalViews,
            downloads = dlStats,
            totalActivity = auditLogs.size + reports.size + tickets.size + downloads.size,
            openReports = openReports,
            openTickets = openTickets,
        )
    }

    fun maskLicenseRef(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return "IND-OWN-••••-777"
        return if (clean.length <= 4) "••••$clean"
        else "••••${clean.takeLast(4)}"
    }
}

