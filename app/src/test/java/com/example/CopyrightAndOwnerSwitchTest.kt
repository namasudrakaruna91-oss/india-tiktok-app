package com.example

import com.example.data.MusicTrackRecord
import com.example.data.OwnerSystemPolicies
import com.example.ui.util.MusicPreviewPlayer
import com.example.ui.util.VideoFingerprint
import com.example.ui.util.VideoFingerprintHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CopyrightAndOwnerSwitchTest {

    private fun sampleHashes(base: String = "0123456789abcdef"): List<String> = List(5) { idx ->
        base.drop(idx) + base.take(idx)
    }

    @Test
    fun perceptualHashAndHammingSimilarityWorkDeterministically() {
        val rising = IntArray(72) { it }
        val falling = IntArray(72) { 72 - it }
        val hashA = VideoFingerprintHelper.computePerceptualHashFromLuminance(rising)
        val hashB = VideoFingerprintHelper.computePerceptualHashFromLuminance(rising)
        val hashC = VideoFingerprintHelper.computePerceptualHashFromLuminance(falling)

        assertEquals(16, hashA.length)
        assertEquals(1.0, VideoFingerprintHelper.hammingSimilarity(hashA, hashB), 0.0001)
        assertTrue(VideoFingerprintHelper.hammingSimilarity(hashA, hashC) < 0.2)
        assertEquals(0.0, VideoFingerprintHelper.hammingSimilarity("", hashA), 0.0001)
    }

    @Test
    fun exactStolenReuploadByDifferentCreatorTriggersMatch() {
        val fp = VideoFingerprint(
            frameHashes = sampleHashes(),
            durationSec = 30L,
            audioHash = "abc123def456audiofingerprint",
        )
        val result = VideoFingerprintHelper.compareFingerprints(
            candidate = fp,
            existing = fp,
            candidateUserId = "creator_b",
            existingUserId = "creator_a",
        )
        assertTrue(result.isMatch)
        assertTrue(result.audioMatched)
        assertTrue(result.durationMatched)
        assertEquals(100L, result.frameSimilarityPct)
    }

    @Test
    fun sameCreatorReuploadingOwnVideoNeverTriggersClaim() {
        val fp = VideoFingerprint(
            frameHashes = sampleHashes(),
            durationSec = 30L,
            audioHash = "abc123def456audiofingerprint",
        )
        val result = VideoFingerprintHelper.compareFingerprints(
            candidate = fp,
            existing = fp,
            candidateUserId = "creator_a",
            existingUserId = "creator_a",
        )
        assertFalse(result.isMatch)
    }

    @Test
    fun sameSongWithDifferentVisualsNeverTriggersClaim() {
        val existing = VideoFingerprint(
            frameHashes = List(5) { "0000000000000000" },
            durationSec = 30L,
            audioHash = "shared_song_hash_999",
        )
        val candidate = VideoFingerprint(
            frameHashes = List(5) { "ffffffffffffffff" },
            durationSec = 30L,
            audioHash = "shared_song_hash_999",
        )
        val result = VideoFingerprintHelper.compareFingerprints(
            candidate = candidate,
            existing = existing,
            candidateUserId = "creator_b",
            existingUserId = "creator_a",
        )
        assertFalse(result.isMatch)
        assertTrue(result.audioMatched)
        assertTrue(result.frameSimilarity < VideoFingerprintHelper.MIN_FRAME_SIMILARITY)
    }

    @Test
    fun sameFramesWithDifferentAudioNeverTriggersClaim() {
        val frames = sampleHashes()
        val existing = VideoFingerprint(frameHashes = frames, durationSec = 30L, audioHash = "audio_1")
        val candidate = VideoFingerprint(frameHashes = frames, durationSec = 30L, audioHash = "audio_2")
        val result = VideoFingerprintHelper.compareFingerprints(
            candidate = candidate,
            existing = existing,
            candidateUserId = "creator_b",
            existingUserId = "creator_a",
        )
        assertFalse(result.isMatch)
        assertFalse(result.audioMatched)
    }

    @Test
    fun differentDurationNeverTriggersClaim() {
        val frames = sampleHashes()
        val existing = VideoFingerprint(frameHashes = frames, durationSec = 30L, audioHash = "same_audio")
        val candidate = VideoFingerprint(frameHashes = frames, durationSec = 45L, audioHash = "same_audio")
        val result = VideoFingerprintHelper.compareFingerprints(
            candidate = candidate,
            existing = existing,
            candidateUserId = "creator_b",
            existingUserId = "creator_a",
        )
        assertFalse(result.isMatch)
        assertFalse(result.durationMatched)
    }

    @Test
    fun frameSimilarityBelow90PercentNeverTriggersClaim() {
        // Flip 10 of 64 bits => 54/64 = 0.84375 (< 0.90)
        val orig = List(5) { "0000000000000000" }
        val slightlyDifferent = List(5) { "00000000000003ff" }
        val existing = VideoFingerprint(frameHashes = orig, durationSec = 30L, audioHash = "same_audio")
        val candidate = VideoFingerprint(frameHashes = slightlyDifferent, durationSec = 30L, audioHash = "same_audio")
        val result = VideoFingerprintHelper.compareFingerprints(
            candidate = candidate,
            existing = existing,
            candidateUserId = "creator_b",
            existingUserId = "creator_a",
        )
        assertFalse(result.isMatch)
        assertTrue(result.frameSimilarity < 0.90)
    }

    @Test
    fun missingOrFailedFingerprintFailsOpen() {
        val valid = VideoFingerprint(frameHashes = sampleHashes(), durationSec = 30L, audioHash = "audio_1")
        val failed = VideoFingerprint(frameHashes = emptyList(), durationSec = 30L, audioHash = "", error = "timeout")
        assertFalse(
            VideoFingerprintHelper.compareFingerprints(failed, valid, "creator_b", "creator_a").isMatch
        )
        assertFalse(
            VideoFingerprintHelper.compareFingerprints(valid, failed, "creator_b", "creator_a").isMatch
        )
    }

    @Test
    fun resolveAudioUrlUsesDirectPreviewOrCatalogWithoutOfflineFallback() {
        val custom = MusicTrackRecord(id = "custom_1", title = "T", singer = "S", audioUrl = "https://example.com/a.mp3")
        assertEquals(
            "https://audio-ssl.itunes.apple.com/direct.m4a",
            MusicPreviewPlayer.resolveAudioUrl(
                musicId = "custom_1",
                tracks = listOf(custom),
                directPreviewUrl = "https://audio-ssl.itunes.apple.com/direct.m4a",
            ),
        )
        assertEquals("https://example.com/a.mp3", MusicPreviewPlayer.resolveAudioUrl("custom_1", listOf(custom)))
        assertEquals("", MusicPreviewPlayer.resolveAudioUrl("track_hindi_1", emptyList()))
        assertEquals("", MusicPreviewPlayer.resolveAudioUrl("unknown_id", emptyList()))
    }

    @Test
    fun ownerSwitchConfigDefaultsOffAndTogglesOnAndOffCleanly() {
        val def = OwnerSystemPolicies.defaultConfig()
        assertFalse(def.monetizationEnabled)
        assertFalse(def.advertisementsEnabled)
        assertEquals("off", OwnerSystemPolicies.effectiveMonetizationStatus(def))
        assertFalse(OwnerSystemPolicies.isAdPlaybackAllowed(def))

        val turnedOn = def.copy(
            monetizationEnabled = true,
            monetizationStatus = "on",
            advertisementsEnabled = true,
            adPlaybackEnabled = true,
            adScheduleStatus = "active",
        )
        assertEquals("on", OwnerSystemPolicies.effectiveMonetizationStatus(turnedOn))
        assertTrue(OwnerSystemPolicies.isAdPlaybackAllowed(turnedOn))

        val turnedBackOff = turnedOn.copy(
            monetizationEnabled = false,
            monetizationStatus = "off",
            advertisementsEnabled = false,
        )
        assertEquals("off", OwnerSystemPolicies.effectiveMonetizationStatus(turnedBackOff))
        assertFalse(OwnerSystemPolicies.isAdPlaybackAllowed(turnedBackOff))
    }

    @Test
    fun firestoreRulesAllowSignedInOwnerSettingsReadAndCopyrightClaims() {
        val rootDir = File(System.getProperty("user.dir") ?: ".").let {
            if (File(it, "firestore.rules").exists()) it else it.parentFile ?: it
        }
        val rules = File(rootDir, "firestore.rules").readText()
        assertTrue(rules.contains("allow get: if isValidId(settingId) && isSignedIn();"))
        assertTrue(rules.contains("match /CopyrightClaims/{claimId}"))
        assertTrue(rules.contains("isValidCopyrightClaim"))
        assertTrue(rules.contains("'frameHashes'"))
        assertTrue(rules.contains("'audioHash'"))
        assertTrue(rules.contains("'copyrightStatus'"))
        assertTrue(rules.contains("incoming().category == 'copyright_claim'"))
    }
}
