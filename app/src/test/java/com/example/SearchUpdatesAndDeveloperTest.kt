package com.example

import com.example.data.AppUpdateConfigRecord
import com.example.data.DeveloperEntryRecord
import com.example.data.MusicTrackRecord
import com.example.data.SeedCatalog
import com.example.data.VideoRecord
import com.example.ui.screens.filterMusicTracks
import com.example.ui.util.AppSafetyAndLanguageHelper
import com.example.ui.util.AppUpdateAndRoleHelper
import com.example.ui.util.SearchEngine
import com.example.ui.util.SearchFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SearchUpdatesAndDeveloperTest {

    private val sampleTracks = listOf(
        MusicTrackRecord(
            id = "m_as",
            title = "Bihu Breeze",
            singer = "Ananya Das",
            languageCode = "as",
            languageName = "Assamese",
            category = "Bihu / Folk",
            active = true,
        ),
        MusicTrackRecord(
            id = "m_hi",
            title = "Monsoon Nights",
            singer = "Rohan Mehta",
            languageCode = "hi",
            languageName = "Hindi",
            category = "Indie",
            active = true,
        ),
        MusicTrackRecord(
            id = "m_bn",
            title = "Kolkata Rain",
            singer = "Srijita Sen",
            languageCode = "bn",
            languageName = "Bengali",
            category = "Acoustic",
            active = true,
        ),
    )

    private val safeVideo = VideoRecord(
        id = "v_safe",
        userId = "u1",
        creatorUsername = "arjun_noir",
        creatorDisplayName = "Arjun Rao",
        caption = "Assamese Bihu dance celebration in Guwahati #bihu #assamese",
        languageCode = "as",
        category = "Dance",
        hashtags = listOf("bihu", "assamese"),
        status = "approved",
        copyrightStatus = "clear",
    )

    private val explicitVideo = VideoRecord(
        id = "v_explicit",
        userId = "u2",
        creatorUsername = "bad_actor",
        caption = "Watch hot nude video 18+ #porn #nsfw",
        languageCode = "en-IN",
        category = "Entertainment",
        hashtags = listOf("porn", "nsfw"),
        status = "approved",
    )

    private val reportedAdultVideo = VideoRecord(
        id = "v_reported_adult",
        userId = "u3",
        creatorUsername = "flagged_user",
        caption = "Normal looking caption",
        languageCode = "hi",
        category = "Entertainment",
        status = "approved",
    )

    private val underReviewDuplicate = VideoRecord(
        id = "v_dup_review",
        userId = "u4",
        creatorUsername = "copy_cat",
        caption = "Re-uploaded clip",
        languageCode = "hi",
        category = "Dance",
        status = "approved",
        copyrightStatus = "under_review",
    )

    @Test
    fun supportsAll41DocumentedLanguages() {
        assertEquals(41, AppSafetyAndLanguageHelper.allSupportedLanguages().size)
        assertTrue(AppSafetyAndLanguageHelper.allSupportedLanguages().any { it.code == "as" && it.nativeName == "অসমীয়া" })
        assertTrue(AppSafetyAndLanguageHelper.allSupportedLanguages().any { it.code == "hi" && it.nativeName == "हिन्दी" })
        assertTrue(AppSafetyAndLanguageHelper.allSupportedLanguages().any { it.code == "bn" && it.nativeName == "বাংলা" })
        assertTrue(AppSafetyAndLanguageHelper.allSupportedLanguages().any { it.code == "tcy" && it.name == "Tulu" })
    }

    @Test
    fun romanizedAndNativeQueriesMatchMusicAndVideosAcrossLanguages() {
        // Assamese Romanized alias "axomiya" & native script
        val byAxomiya = filterMusicTracks(sampleTracks, "axomiya", "All", "All")
        assertEquals(1, byAxomiya.size)
        assertEquals("m_as", byAxomiya.first().id)

        val byAssameseScript = filterMusicTracks(sampleTracks, "অসমীয়া", "All", "All")
        assertEquals(1, byAssameseScript.size)
        assertEquals("m_as", byAssameseScript.first().id)

        // Romanized Hindi "baarish" -> matches both "monsoon" and "rain" tracks
        val byBaarish = filterMusicTracks(sampleTracks, "baarish", "All", "All")
        assertEquals(setOf("m_hi", "m_bn"), byBaarish.map { it.id }.toSet())

        // Bengali alias "bangla"
        val byBangla = SearchEngine.search("bangla", listOf(safeVideo), musicTracks = sampleTracks, filter = SearchFilter.ALL)
        assertEquals(1, byBangla.songs.size)
        assertEquals("m_bn", byBangla.songs.first().id)

        // Partial spelling & minor 1-char typo ("monsoom" -> "monsoon")
        val byTypo = filterMusicTracks(sampleTracks, "monsoom", "hi", "All")
        assertEquals(1, byTypo.size)
        assertEquals("m_hi", byTypo.first().id)

        // Safe words containing "ass" must NOT be blocked
        assertFalse(AppSafetyAndLanguageHelper.isExplicitSexualQuery("Assamese classic bihu"))
        assertFalse(AppSafetyAndLanguageHelper.isExplicitSexualQuery("passion class"))
    }

    @Test
    fun explicitSexualQueriesAndFlaggedVideosAreBlocked() {
        assertTrue(AppSafetyAndLanguageHelper.isExplicitSexualQuery("porn"))
        assertTrue(AppSafetyAndLanguageHelper.isExplicitSexualQuery("hot nude video"))
        assertTrue(AppSafetyAndLanguageHelper.isExplicitSexualQuery("ashleel gaana"))
        assertTrue(AppSafetyAndLanguageHelper.isExplicitSexualQuery("xxx"))

        val blockedRes = SearchEngine.search(
            rawQuery = "porn video",
            videos = listOf(safeVideo, explicitVideo),
            musicTracks = sampleTracks,
        )
        assertTrue(blockedRes.blockedBySafety)
        assertTrue(blockedRes.isEmpty)
        assertTrue(blockedRes.safetyNotice.isNotBlank())

        val safeRes = SearchEngine.search(
            rawQuery = "",
            videos = listOf(safeVideo, explicitVideo, reportedAdultVideo, underReviewDuplicate),
            musicTracks = sampleTracks,
            blockedVideoIds = setOf("v_reported_adult"),
        )
        assertEquals(listOf("v_safe"), safeRes.videos.map { it.id })

        val suggestions = SearchEngine.buildSuggestions("nude", listOf(safeVideo, explicitVideo))
        assertTrue(suggestions.isEmpty())

        assertTrue(AppSafetyAndLanguageHelper.isReportAdultOrSexual("Contains explicit sexual content"))
        assertTrue(AppSafetyAndLanguageHelper.isReportAdultOrSexual("18+ adult nudity"))
        assertFalse(AppSafetyAndLanguageHelper.isReportAdultOrSexual("Audio out of sync"))
    }

    @Test
    fun appUpdateVersionComparisonAndOptionalOncePerSessionRule() {
        assertTrue(AppUpdateAndRoleHelper.isNewerVersion(1L, "1.0.0", 2L, "1.0.1"))
        assertTrue(AppUpdateAndRoleHelper.isNewerVersion(1L, "1.0.0", 1L, "1.0.2"))
        assertFalse(AppUpdateAndRoleHelper.isNewerVersion(2L, "1.1.0", 1L, "1.0.0"))
        assertFalse(AppUpdateAndRoleHelper.isNewerVersion(2L, "1.1.0", 2L, "1.1.0"))

        val optionalUpdate = AppUpdateConfigRecord(
            latestVersionCode = 2L,
            latestVersionName = "1.1.0",
            updateMessage = "New music search!",
            downloadUrl = "https://example.com/app.apk",
            mandatory = false,
        )
        assertTrue(AppUpdateAndRoleHelper.shouldShowUpdateDialog(optionalUpdate, 1L, "1.0.0", optionalDismissedThisSession = false))
        assertFalse(AppUpdateAndRoleHelper.shouldShowUpdateDialog(optionalUpdate, 1L, "1.0.0", optionalDismissedThisSession = true))

        val mandatoryUpdate = optionalUpdate.copy(mandatory = true)
        assertTrue(AppUpdateAndRoleHelper.shouldShowUpdateDialog(mandatoryUpdate, 1L, "1.0.0", optionalDismissedThisSession = true))
        assertFalse(AppUpdateAndRoleHelper.shouldShowUpdateDialog(mandatoryUpdate, 2L, "1.1.0", optionalDismissedThisSession = false))
        assertFalse(AppUpdateAndRoleHelper.shouldShowUpdateDialog(mandatoryUpdate.copy(enabled = false), 1L, "1.0.0", optionalDismissedThisSession = false))
        assertFalse(
            AppUpdateAndRoleHelper.shouldShowUpdateDialog(
                config = mandatoryUpdate,
                currentVersionCode = 1L,
                currentVersionName = "1.0.0",
                optionalDismissedThisSession = false,
                appUpdatesGloballyEnabled = false,
            )
        )

        assertTrue(AppUpdateAndRoleHelper.isValidDownloadUrl("https://github.com/org/repo/releases"))
        assertFalse(AppUpdateAndRoleHelper.isValidDownloadUrl("javascript:alert(1)"))
        assertEquals(
            AppUpdateAndRoleHelper.DEFAULT_APK_DOWNLOAD_URL,
            AppUpdateAndRoleHelper.resolveDownloadUrl(""),
        )
        assertEquals(
            AppUpdateAndRoleHelper.DEFAULT_APK_DOWNLOAD_URL,
            AppUpdateAndRoleHelper.resolveDownloadUrl("invalid"),
        )
        assertEquals(
            "https://example.com/custom.apk",
            AppUpdateAndRoleHelper.resolveDownloadUrl("https://example.com/custom.apk"),
        )
        assertEquals(
            AppUpdateAndRoleHelper.DEFAULT_APK_DOWNLOAD_URL,
            AppUpdateConfigRecord().downloadUrl,
        )
    }

    @Test
    fun developerPermissionsProtectOwnerAndEnforceMonetizationGate() {
        assertTrue(AppUpdateAndRoleHelper.isOwnerIdentifier(SeedCatalog.OWNER_EMAIL))
        assertTrue(AppUpdateAndRoleHelper.isOwnerIdentifier("@${SeedCatalog.OWNER_USERNAME}"))
        assertFalse(AppUpdateAndRoleHelper.isOwnerIdentifier("dev@example.com"))

        val ownerLikeEntry = DeveloperEntryRecord(id = "x", email = SeedCatalog.OWNER_EMAIL, username = SeedCatalog.OWNER_USERNAME)
        assertTrue(AppUpdateAndRoleHelper.isProtectedOwnerEntry(ownerLikeEntry))

        val normalDev = DeveloperEntryRecord(
            id = "dev1",
            email = "dev@example.com",
            username = "dev_one",
            allowMonetizationControl = false,
            allowFeatureControls = false,
            active = true,
        )
        assertTrue(AppUpdateAndRoleHelper.canAccessDeveloperPanel(isVerifiedOwner = false, devAccess = normalDev))
        assertFalse(AppUpdateAndRoleHelper.canControlMonetization(isVerifiedOwner = false, devAccess = normalDev))
        assertFalse(AppUpdateAndRoleHelper.canControlFeatures(isVerifiedOwner = false, devAccess = normalDev))

        val monetDev = normalDev.copy(allowMonetizationControl = true)
        assertTrue(AppUpdateAndRoleHelper.canControlMonetization(isVerifiedOwner = false, devAccess = monetDev))
        assertFalse(AppUpdateAndRoleHelper.canControlFeatures(isVerifiedOwner = false, devAccess = monetDev))

        val featDev = normalDev.copy(allowFeatureControls = true)
        assertFalse(AppUpdateAndRoleHelper.canControlMonetization(isVerifiedOwner = false, devAccess = featDev))
        assertTrue(AppUpdateAndRoleHelper.canControlFeatures(isVerifiedOwner = false, devAccess = featDev))

        val revokedDev = monetDev.copy(active = false, allowFeatureControls = true)
        assertFalse(AppUpdateAndRoleHelper.canAccessDeveloperPanel(isVerifiedOwner = false, devAccess = revokedDev))
        assertFalse(AppUpdateAndRoleHelper.canControlMonetization(isVerifiedOwner = false, devAccess = revokedDev))
        assertFalse(AppUpdateAndRoleHelper.canControlFeatures(isVerifiedOwner = false, devAccess = revokedDev))

        assertTrue(AppUpdateAndRoleHelper.canAccessDeveloperPanel(isVerifiedOwner = true, devAccess = null))
        assertTrue(AppUpdateAndRoleHelper.canControlMonetization(isVerifiedOwner = true, devAccess = null))
        assertTrue(AppUpdateAndRoleHelper.canControlFeatures(isVerifiedOwner = true, devAccess = null))
    }

    @Test
    fun ownerControlConfigDefaultsMatchSafetyPolicy() {
        val cfg = com.example.data.OwnerSystemPolicies.defaultConfig()
        assertFalse(cfg.advertisementsEnabled)
        assertFalse(cfg.monetizationEnabled)
        assertFalse(cfg.creatorPaymentsEnabled)
        assertFalse(cfg.creatorCenterEnabled)

        assertTrue(cfg.musicLibraryEnabled)
        assertTrue(cfg.videoUploadsEnabled)
        assertTrue(cfg.commentsEnabled)
        assertTrue(cfg.likesEnabled)
        assertTrue(cfg.sharingEnabled)
        assertTrue(cfg.notificationsEnabled)
        assertTrue(cfg.appUpdatesEnabled)
        assertTrue(cfg.downloadsEnabled)
        assertTrue(cfg.spellCheckEnabled)
        assertTrue(cfg.copyrightCheckEnabled)
        assertTrue(cfg.safeSearchEnabled)
    }

    @Test
    fun firestoreRulesContainAppUpdateDevelopersAndOwnerSettingsRules() {
        val candidates = listOf(
            File("../firestore.rules"),
            File("firestore.rules"),
        )
        val rulesFile = candidates.firstOrNull { it.exists() }
        assertTrue("firestore.rules must exist", rulesFile != null)
        val rules = rulesFile?.readText().orEmpty()
        assertTrue(rules.contains("match /AppUpdateConfig/{configId}"))
        assertTrue(rules.contains("match /Developers/{devId}"))
        assertTrue(rules.contains("isMonetizationDeveloper()"))
        assertTrue(rules.contains("isFeatureControlDeveloper()"))
        assertTrue(rules.contains("musicLibraryEnabled"))
        assertTrue(rules.contains("videoUploadsEnabled"))
        assertTrue(rules.contains("commentsEnabled"))
        assertTrue(rules.contains("likesEnabled"))
        assertTrue(rules.contains("sharingEnabled"))
        assertTrue(rules.contains("notificationsEnabled"))
        assertTrue(rules.contains("appUpdatesEnabled"))
        assertTrue(rules.contains("downloadsEnabled"))
        assertTrue(rules.contains("creatorCenterEnabled"))
        assertTrue(rules.contains("spellCheckEnabled"))
        assertTrue(rules.contains("copyrightCheckEnabled"))
        assertTrue(rules.contains("safeSearchEnabled"))
        assertTrue(rules.contains("allowFeatureControls"))
        assertTrue(rules.contains("match /CopyrightClaims/{claimId}"))
        assertTrue(rules.contains("match /OwnerSettings/{settingId}"))
    }
}
