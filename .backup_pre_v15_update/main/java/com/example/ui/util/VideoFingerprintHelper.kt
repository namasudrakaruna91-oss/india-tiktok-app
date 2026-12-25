package com.example.ui.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * In-app video fingerprint used ONLY to detect stolen re-uploaded videos by a DIFFERENT creator
 * (near-exact visual frames + matching audio fingerprint + similar duration together).
 *
 * Rules strictly enforced:
 * - Same song with different video visuals -> NO copyright claim.
 * - Same creator re-uploading their own video -> NO copyright claim.
 * - Normal original video -> NO copyright claim.
 * - No external copyright database is used.
 * - Fail-open: any extraction error or timeout returns an empty fingerprint so uploads never crash or hang.
 */
data class VideoFingerprint(
    val frameHashes: List<String> = emptyList(),
    val durationSec: Long = 0L,
    val audioHash: String = "",
    val error: String? = null,
) {
    val isUsableForMatching: Boolean
        get() = frameHashes.size >= VideoFingerprintHelper.MIN_USABLE_FRAMES &&
            durationSec > 0L &&
            audioHash.isNotBlank()
}

data class CopyrightMatchResult(
    val isMatch: Boolean,
    val frameSimilarity: Double,
    val audioMatched: Boolean,
    val durationMatched: Boolean,
    val reason: String,
) {
    val frameSimilarityPct: Long
        get() = (frameSimilarity * 100.0).toLong().coerceIn(0L, 100L)
}

object VideoFingerprintHelper {
    private const val TAG = "VideoFingerprint"
    const val SAMPLE_FRAME_COUNT = 5
    const val MIN_USABLE_FRAMES = 3
    const val MIN_FRAME_SIMILARITY = 0.90
    const val MAX_DURATION_DIFF_RATIO = 0.08
    const val MIN_DURATION_TOLERANCE_SEC = 2L
    private const val MAX_AUDIO_SAMPLE_BYTES = 512 * 1024 // 512 KB bounded stream read
    private const val EXTRACTION_TIMEOUT_MS = 10_000L

    /**
     * Pure Kotlin 64-bit difference hash (dHash) over a 9x8 grayscale luminance array (72 values).
     * Returns a 16-character lowercase hex string.
     */
    fun computePerceptualHashFromLuminance(gray9x8: IntArray): String {
        if (gray9x8.size < 72) return ""
        var bits = 0L
        var bitIndex = 0
        for (row in 0 until 8) {
            val rowOffset = row * 9
            for (col in 0 until 8) {
                val left = gray9x8[rowOffset + col]
                val right = gray9x8[rowOffset + col + 1]
                if (left > right) {
                    bits = bits or (1L shl bitIndex)
                }
                bitIndex++
            }
        }
        return String.format(Locale.US, "%016x", bits)
    }

    /**
     * Computes a 64-bit dHash from an Android [Bitmap] using a tiny 9x8 scaled copy.
     */
    fun computePerceptualHash(bitmap: Bitmap): String {
        val scaled = try {
            Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        } catch (_: Throwable) {
            return ""
        }
        return try {
            val gray = IntArray(72)
            var idx = 0
            for (y in 0 until 8) {
                for (x in 0 until 9) {
                    val px = scaled.getPixel(x, y)
                    val lum = (Color.red(px) * 299 + Color.green(px) * 587 + Color.blue(px) * 114) / 1000
                    gray[idx++] = lum
                }
            }
            computePerceptualHashFromLuminance(gray)
        } catch (_: Throwable) {
            ""
        } finally {
            if (scaled !== bitmap) {
                try { scaled.recycle() } catch (_: Throwable) {}
            }
        }
    }

    /**
     * Returns normalized bit similarity in [0.0, 1.0] between two 16-char hex perceptual hashes.
     */
    fun hammingSimilarity(hashA: String, hashB: String): Double {
        val aClean = hashA.trim().lowercase(Locale.US)
        val bClean = hashB.trim().lowercase(Locale.US)
        if (aClean.length != 16 || bClean.length != 16) return 0.0
        val aVal = try { java.lang.Long.parseUnsignedLong(aClean, 16) } catch (_: Throwable) { return 0.0 }
        val bVal = try { java.lang.Long.parseUnsignedLong(bClean, 16) } catch (_: Throwable) { return 0.0 }
        val diffBits = java.lang.Long.bitCount(aVal xor bVal)
        return ((64 - diffBits).coerceAtLeast(0)) / 64.0
    }

    /**
     * Compares corresponding frame perceptual hashes.
     * Requires at least [MIN_USABLE_FRAMES] valid hashes in both lists.
     */
    fun computeFrameSetSimilarity(hashesA: List<String>, hashesB: List<String>): Double {
        val cleanA = hashesA.map { it.trim() }.filter { it.length == 16 }
        val cleanB = hashesB.map { it.trim() }.filter { it.length == 16 }
        if (cleanA.size < MIN_USABLE_FRAMES || cleanB.size < MIN_USABLE_FRAMES) return 0.0
        val pairs = minOf(cleanA.size, cleanB.size)
        var sum = 0.0
        for (i in 0 until pairs) {
            sum += hammingSimilarity(cleanA[i], cleanB[i])
        }
        return sum / pairs.toDouble()
    }

    fun isDurationSimilar(durationASec: Long, durationBSec: Long): Boolean {
        if (durationASec <= 0L || durationBSec <= 0L) return false
        val maxDur = max(durationASec, durationBSec)
        val tolerance = max(MIN_DURATION_TOLERANCE_SEC, (maxDur * MAX_DURATION_DIFF_RATIO).toLong())
        return abs(durationASec - durationBSec) <= tolerance
    }

    /**
     * Compares a newly uploaded video fingerprint against an existing video fingerprint.
     * Returns a match ONLY when ALL hold:
     * 1. Different creator user IDs (same creator re-uploading own video -> NO claim).
     * 2. Both videos have usable frame hashes, duration, and audio hash.
     * 3. Duration is within tolerance (~8% or 2 seconds).
     * 4. Audio fingerprint matches (exact SHA-256 hex of bounded audio samples).
     * 5. Frame perceptual similarity is >= 90% (same song with different visuals -> NO claim).
     */
    fun compareFingerprints(
        candidate: VideoFingerprint,
        existing: VideoFingerprint,
        candidateUserId: String,
        existingUserId: String,
    ): CopyrightMatchResult {
        val candUid = candidateUserId.trim()
        val existUid = existingUserId.trim()
        if (candUid.isEmpty() || existUid.isEmpty() || candUid == existUid) {
            return CopyrightMatchResult(
                isMatch = false,
                frameSimilarity = 0.0,
                audioMatched = false,
                durationMatched = false,
                reason = "Same creator or missing user ID — no copyright claim.",
            )
        }
        if (!candidate.isUsableForMatching || !existing.isUsableForMatching) {
            return CopyrightMatchResult(
                isMatch = false,
                frameSimilarity = 0.0,
                audioMatched = false,
                durationMatched = false,
                reason = "Insufficient fingerprint data — upload allowed without claim.",
            )
        }

        val durationMatched = isDurationSimilar(candidate.durationSec, existing.durationSec)
        val audioMatched = candidate.audioHash.trim().equals(existing.audioHash.trim(), ignoreCase = true)
        val frameSimilarity = computeFrameSetSimilarity(candidate.frameHashes, existing.frameHashes)

        val matched = durationMatched && audioMatched && frameSimilarity >= MIN_FRAME_SIMILARITY
        val reason = when {
            matched -> "Near-exact copy detected (${(frameSimilarity * 100).toInt()}% frames + audio + duration match)."
            !audioMatched -> "Different audio fingerprint — allowed."
            !durationMatched -> "Different duration — allowed."
            else -> "Different visuals (${(frameSimilarity * 100).toInt()}% frame match < 90%) — allowed (using same song alone never triggers a claim)."
        }
        return CopyrightMatchResult(
            isMatch = matched,
            frameSimilarity = frameSimilarity,
            audioMatched = audioMatched,
            durationMatched = durationMatched,
            reason = reason,
        )
    }

    /**
     * Safely computes perceptual frame hashes + bounded streaming audio hash on [Dispatchers.IO].
     * Never throws, never loads the full video into RAM, and times out cleanly after 10 seconds.
     */
    suspend fun extractFingerprintSafely(
        context: Context?,
        uriString: String,
        fallbackDurationSec: Long,
    ): VideoFingerprint {
        if (context == null || uriString.isBlank()) {
            return VideoFingerprint(durationSec = fallbackDurationSec.coerceAtLeast(0L))
        }
        val appCtx = context.applicationContext
        return try {
            val result = withTimeoutOrNull(EXTRACTION_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    extractInternal(appCtx, uriString.trim(), fallbackDurationSec)
                }
            }
            result ?: VideoFingerprint(
                durationSec = fallbackDurationSec.coerceAtLeast(0L),
                error = "Fingerprint extraction timed out; upload allowed normally.",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "Fingerprint failed safely: ${t.message}")
            VideoFingerprint(
                durationSec = fallbackDurationSec.coerceAtLeast(0L),
                error = t.localizedMessage ?: t::class.java.simpleName,
            )
        }
    }

    private fun extractInternal(
        appContext: Context,
        uriString: String,
        fallbackDurationSec: Long,
    ): VideoFingerprint {
        val uri = try { Uri.parse(uriString) } catch (_: Throwable) {
            return VideoFingerprint(durationSec = fallbackDurationSec.coerceAtLeast(0L), error = "Invalid URI")
        }
        val frameHashes = mutableListOf<String>()
        var durationSec = fallbackDurationSec.coerceAtLeast(0L)
        var frameError: String? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, uri)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
            if (durMs > 0L) {
                durationSec = max(1L, durMs / 1000L)
            }
            val effectiveMs = if (durMs > 0L) durMs else (durationSec * 1000L)
            if (effectiveMs > 0L) {
                val fractions = listOf(0.10, 0.30, 0.50, 0.70, 0.90)
                for (frac in fractions) {
                    val timeUs = (effectiveMs * frac * 1000.0).toLong().coerceAtLeast(0L)
                    val frame = try {
                        retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } catch (_: Throwable) {
                        null
                    }
                    if (frame != null) {
                        try {
                            val hash = computePerceptualHash(frame)
                            if (hash.isNotBlank()) frameHashes.add(hash)
                        } finally {
                            try { frame.recycle() } catch (_: Throwable) {}
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            frameError = t.localizedMessage ?: t::class.java.simpleName
            Log.w(TAG, "Frame hash extraction skipped: $frameError")
        } finally {
            try { retriever.release() } catch (_: Throwable) {}
        }

        val audioHash = extractAudioHashBounded(appContext, uri)
        return VideoFingerprint(
            frameHashes = frameHashes,
            durationSec = durationSec,
            audioHash = audioHash,
            error = frameError,
        )
    }

    /**
     * Reads at most [MAX_AUDIO_SAMPLE_BYTES] from the audio track using [MediaExtractor]
     * so we never load the full video into RAM. Returns "" if no audio track exists.
     */
    private fun extractAudioHashBounded(appContext: Context, uri: Uri): String {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(appContext, uri, null)
            var audioTrackIndex = -1
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/", ignoreCase = true)) {
                    audioTrackIndex = i
                    break
                }
            }
            if (audioTrackIndex < 0) return ""
            extractor.selectTrack(audioTrackIndex)
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteBuffer.allocate(32 * 1024)
            var bytesHashed = 0
            while (bytesHashed < MAX_AUDIO_SAMPLE_BYTES) {
                buffer.clear()
                val read = extractor.readSampleData(buffer, 0)
                if (read < 0) break
                if (read > 0) {
                    val toHash = minOf(read, MAX_AUDIO_SAMPLE_BYTES - bytesHashed)
                    val arr = ByteArray(toHash)
                    buffer.get(arr, 0, toHash)
                    digest.update(arr)
                    bytesHashed += toHash
                }
                if (!extractor.advance()) break
            }
            if (bytesHashed <= 0) return ""
            digest.digest().joinToString("") { String.format(Locale.US, "%02x", it) }
        } catch (t: Throwable) {
            Log.w(TAG, "Audio fingerprint extraction skipped: ${t.message}")
            ""
        } finally {
            try { extractor.release() } catch (_: Throwable) {}
        }
    }
}
