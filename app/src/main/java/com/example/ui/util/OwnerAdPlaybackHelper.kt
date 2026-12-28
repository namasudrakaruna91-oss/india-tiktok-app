package com.example.ui.util

import com.example.data.AdRecord
import com.example.data.OwnerControlConfigRecord
import com.example.data.OwnerMediaRecord
import com.example.data.OwnerSystemPolicies
import com.example.data.SeedCatalog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure helper functions for Owner-uploaded interstitial ads:
 * - Resolves eligible active ads (approved + active + non-deleted + in date range + real media URL)
 * - Falls back cleanly to matching OwnerMedia record when running against older Firestore rules
 * - Computes interstitial display eligibility from existing Master/Playback/Schedule, frequency, and cooldown
 */
object OwnerAdPlaybackHelper {
    const val DEFAULT_INTERSTITIAL_FREQUENCY_SWIPES = 4
    const val DEFAULT_INTERSTITIAL_COOLDOWN_MS = 60_000L

    fun todayIsoDate(nowMillis: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone(SeedCatalog.TIMEZONE)
        }.format(Date(nowMillis))

    fun isSafeClickUrl(raw: String): Boolean {
        val clean = raw.trim().lowercase(Locale.US)
        return clean.startsWith("https://") || clean.startsWith("http://")
    }

    fun isWithinDateWindow(startDate: String, endDate: String, todayIso: String): Boolean {
        val cleanStart = startDate.trim()
        val cleanEnd = endDate.trim()
        val isoRegex = Regex("""^\d{4}-\d{2}-\d{2}$""")
        if (isoRegex.matches(cleanStart) && todayIso < cleanStart) return false
        if (isoRegex.matches(cleanEnd) && todayIso > cleanEnd) return false
        return true
    }

    fun resolveAdMediaUrl(ad: AdRecord, ownerMedia: List<OwnerMediaRecord> = emptyList()): String {
        val direct = ad.mediaUrl.trim()
        if (direct.startsWith("https://") || direct.startsWith("http://")) return direct
        val linked = findLinkedOwnerMedia(ad, ownerMedia)
        val remote = linked?.remoteUrl?.trim().orEmpty()
        return if (remote.startsWith("https://") || remote.startsWith("http://")) remote else ""
    }

    fun resolveAdMediaType(ad: AdRecord, ownerMedia: List<OwnerMediaRecord> = emptyList()): String {
        val direct = ad.mediaType.trim().lowercase(Locale.US)
        if (direct == "image" || direct == "video") return direct
        val linked = findLinkedOwnerMedia(ad, ownerMedia)
        if (linked != null) {
            if (linked.mimeType.lowercase(Locale.US).startsWith("image/") || linked.mediaType == "image" || linked.mediaType == "banner") {
                return "image"
            }
            return "video"
        }
        val url = resolveAdMediaUrl(ad, ownerMedia).lowercase(Locale.US)
        return if (url.contains("/image/upload/") || url.endsWith(".jpg") || url.endsWith(".jpeg") || url.endsWith(".png") || url.endsWith(".webp")) {
            "image"
        } else {
            "video"
        }
    }

    fun resolveAdThumbnailUrl(ad: AdRecord, ownerMedia: List<OwnerMediaRecord> = emptyList()): String {
        val explicit = ad.thumbnailUrl.trim()
        if (explicit.startsWith("https://") || explicit.startsWith("http://")) return explicit
        val mediaUrl = resolveAdMediaUrl(ad, ownerMedia)
        if (mediaUrl.isBlank()) return ""
        return if (resolveAdMediaType(ad, ownerMedia) == "image") {
            mediaUrl
        } else {
            VideoThumbnailHelper.deriveCloudinaryThumbnailUrl(mediaUrl)
        }
    }

    fun findLinkedOwnerMedia(ad: AdRecord, ownerMedia: List<OwnerMediaRecord>): OwnerMediaRecord? {
        if (ownerMedia.isEmpty()) return null
        if (ad.ownerMediaId.isNotBlank()) {
            ownerMedia.firstOrNull { it.id == ad.ownerMediaId && !it.deleted }?.let { return it }
        }
        return ownerMedia.firstOrNull {
            !it.deleted && it.title.isNotBlank() && it.title.equals(ad.title, ignoreCase = true)
        }
    }

    fun enrichAdsWithOwnerMedia(
        ads: List<AdRecord>,
        ownerMedia: List<OwnerMediaRecord>,
    ): List<AdRecord> {
        if (ownerMedia.isEmpty()) return ads
        return ads.map { ad ->
            if (ad.mediaUrl.isNotBlank() && ad.thumbnailUrl.isNotBlank()) return@map ad
            val resolvedUrl = resolveAdMediaUrl(ad, ownerMedia)
            if (resolvedUrl.isBlank()) return@map ad
            val resolvedType = resolveAdMediaType(ad, ownerMedia)
            val resolvedThumb = resolveAdThumbnailUrl(ad.copy(mediaUrl = resolvedUrl, mediaType = resolvedType), ownerMedia)
            ad.copy(
                mediaUrl = ad.mediaUrl.ifBlank { resolvedUrl },
                mediaType = ad.mediaType.ifBlank { resolvedType },
                thumbnailUrl = ad.thumbnailUrl.ifBlank { resolvedThumb },
            )
        }
    }

    fun resolveEligibleAds(
        ads: List<AdRecord>,
        ownerMedia: List<OwnerMediaRecord> = emptyList(),
        todayIso: String = todayIsoDate(),
    ): List<AdRecord> {
        return enrichAdsWithOwnerMedia(ads, ownerMedia).filter { ad ->
            !ad.deleted &&
                ad.status.equals("approved", ignoreCase = true) &&
                ad.campaignStatus.equals("active", ignoreCase = true) &&
                isWithinDateWindow(ad.startDate, ad.endDate, todayIso) &&
                resolveAdMediaUrl(ad, ownerMedia).isNotBlank()
        }
    }

    fun shouldShowInterstitialAd(
        config: OwnerControlConfigRecord,
        eligibleAds: List<AdRecord>,
        swipesSinceLastAd: Int,
        lastShownAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        frequencySwipes: Int = DEFAULT_INTERSTITIAL_FREQUENCY_SWIPES,
        cooldownMs: Long = DEFAULT_INTERSTITIAL_COOLDOWN_MS,
    ): Boolean {
        if (!OwnerSystemPolicies.isAdPlaybackAllowed(config)) return false
        if (eligibleAds.isEmpty()) return false
        if (swipesSinceLastAd < frequencySwipes.coerceAtLeast(1)) return false
        if (lastShownAtMs > 0L && (nowMs - lastShownAtMs) < cooldownMs.coerceAtLeast(0L)) return false
        return true
    }

    fun pickNextAd(eligibleAds: List<AdRecord>, rotationIndex: Int): AdRecord? {
        if (eligibleAds.isEmpty()) return null
        val safeIdx = ((rotationIndex % eligibleAds.size) + eligibleAds.size) % eligibleAds.size
        return eligibleAds[safeIdx]
    }
}
