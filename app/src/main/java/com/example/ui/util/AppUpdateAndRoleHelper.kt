package com.example.ui.util

import com.example.data.AppUpdateConfigRecord
import com.example.data.DeveloperEntryRecord
import com.example.data.SeedCatalog

/**
 * Pure Kotlin helpers for App Update version comparison, dialog visibility rules,
 * and Owner/Developer role enforcement.
 */
object AppUpdateAndRoleHelper {

    fun parseSemVerParts(versionName: String): List<Int> {
        return versionName
            .trim()
            .removePrefix("v")
            .removePrefix("V")
            .split('.', '-', '_')
            .mapNotNull { segment ->
                segment.takeWhile { it.isDigit() }.toIntOrNull()
            }
    }

    fun isNewerVersion(
        currentVersionCode: Long,
        currentVersionName: String,
        latestVersionCode: Long,
        latestVersionName: String,
    ): Boolean {
        if (latestVersionCode > currentVersionCode) return true
        if (latestVersionCode < currentVersionCode) return false
        val curr = parseSemVerParts(currentVersionName)
        val latest = parseSemVerParts(latestVersionName)
        val maxLen = maxOf(curr.size, latest.size)
        for (i in 0 until maxLen) {
            val c = curr.getOrElse(i) { 0 }
            val l = latest.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }

    /**
     * - Mandatory updates always display until the user updates.
     * - Optional updates display only once per app open (suppressed once dismissed this session).
     */
    fun shouldShowUpdateDialog(
        config: AppUpdateConfigRecord?,
        currentVersionCode: Long,
        currentVersionName: String,
        optionalDismissedThisSession: Boolean,
        appUpdatesGloballyEnabled: Boolean = true,
    ): Boolean {
        if (!appUpdatesGloballyEnabled) return false
        if (config == null || !config.enabled) return false
        if (config.latestVersionName.isBlank() && config.latestVersionCode <= 0L) return false
        val newer = isNewerVersion(
            currentVersionCode = currentVersionCode,
            currentVersionName = currentVersionName,
            latestVersionCode = config.latestVersionCode,
            latestVersionName = config.latestVersionName,
        )
        if (!newer) return false
        return if (config.mandatory) true else !optionalDismissedThisSession
    }

    const val DEFAULT_APK_DOWNLOAD_URL =
        "https://github.com/namasudrakaruna91-oss/india-tiktok-app/releases/latest/download/KABRAZO.apk"

    fun isValidDownloadUrl(url: String): Boolean {
        val clean = url.trim()
        return clean.startsWith("https://", ignoreCase = true) ||
            clean.startsWith("http://", ignoreCase = true)
    }

    fun resolveDownloadUrl(rawUrl: String?): String {
        val clean = rawUrl?.trim().orEmpty()
        return if (isValidDownloadUrl(clean)) clean else DEFAULT_APK_DOWNLOAD_URL
    }

    fun normalizeDeveloperInput(raw: String): String =
        raw.trim().removePrefix("@").lowercase()

    fun isOwnerIdentifier(input: String): Boolean {
        val clean = normalizeDeveloperInput(input)
        return clean.equals(SeedCatalog.OWNER_EMAIL, ignoreCase = true) ||
            clean.equals(SeedCatalog.OWNER_USERNAME, ignoreCase = true)
    }

    fun isProtectedOwnerEntry(entry: DeveloperEntryRecord): Boolean {
        return entry.email.equals(SeedCatalog.OWNER_EMAIL, ignoreCase = true) ||
            entry.username.equals(SeedCatalog.OWNER_USERNAME, ignoreCase = true)
    }

    fun canAccessDeveloperPanel(isVerifiedOwner: Boolean, devAccess: DeveloperEntryRecord?): Boolean {
        return isVerifiedOwner || (devAccess != null && devAccess.active && !isProtectedOwnerEntry(devAccess))
    }

    fun canControlMonetization(isVerifiedOwner: Boolean, devAccess: DeveloperEntryRecord?): Boolean {
        return isVerifiedOwner || (devAccess != null && devAccess.active && devAccess.allowMonetizationControl)
    }

    fun canControlFeatures(isVerifiedOwner: Boolean, devAccess: DeveloperEntryRecord?): Boolean {
        return isVerifiedOwner || (devAccess != null && devAccess.active && devAccess.allowFeatureControls)
    }

    fun sanitizeDocId(raw: String): String {
        val cleaned = raw.trim().lowercase().replace(Regex("[^a-z0-9_\\-]"), "_")
        return cleaned.trim('_').take(120).ifBlank { "dev_entry" }
    }
}
