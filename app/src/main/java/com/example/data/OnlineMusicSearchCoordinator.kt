package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

data class MusicLanguageChip(
    val code: String,
    val label: String,
    val fallbackQueries: List<String>,
) {
    /** Primary query string used for display/selection matching. */
    val searchQuery: String
        get() = fallbackQueries.firstOrNull().orEmpty()
}

/**
 * Coordinates online-only music search across iTunes Search API (primary, country=IN)
 * and Audius public REST API (secondary), merging unique tracks with iTunes results first.
 * Language chips run multiple fallback queries (e.g. Assamese tries "Zubeen Garg", "Bihu",
 * "Assamese", "Papon Assamese") and deduplicate so chips never show empty when songs exist.
 * Never crashes on network failures and never falls back to offline/sample songs.
 */
class OnlineMusicSearchCoordinator(
    private val itunesService: ItunesMusicSearchService = ItunesMusicSearchService(),
    private val audiusService: AudiusMusicSearchService = AudiusMusicSearchService(),
) {
    companion object {
        const val DEFAULT_TRENDING_QUERY = "Bollywood Hindi"
        const val DEFAULT_TRENDING_LANG_CODE = "hi"
        const val DEFAULT_TRENDING_LANG_NAME = "Hindi"

        val languageChips: List<MusicLanguageChip> = listOf(
            MusicLanguageChip(
                code = "All",
                label = "All Languages",
                fallbackQueries = listOf("Bollywood Hindi", "Assamese", "Bengali", "Indian hits"),
            ),
            MusicLanguageChip(
                code = "hi",
                label = "Hindi",
                fallbackQueries = listOf("Bollywood Hindi", "Arijit Singh", "Hindi hits", "Hindi"),
            ),
            MusicLanguageChip(
                code = "as",
                label = "Assamese",
                fallbackQueries = listOf("Zubeen Garg", "Bihu", "Assamese", "Papon Assamese"),
            ),
            MusicLanguageChip(
                code = "bn",
                label = "Bengali",
                fallbackQueries = listOf("Bengali", "Bengali hits", "Arijit Singh Bengali", "Rabindra Sangeet"),
            ),
            MusicLanguageChip(
                code = "bho",
                label = "Bhojpuri",
                fallbackQueries = listOf("Bhojpuri", "Pawan Singh", "Khesari Lal", "Bhojpuri hits"),
            ),
            MusicLanguageChip(
                code = "pa",
                label = "Punjabi",
                fallbackQueries = listOf("Punjabi", "Diljit Dosanjh", "Sidhu Moose Wala", "Punjabi hits"),
            ),
            MusicLanguageChip(
                code = "ta",
                label = "Tamil",
                fallbackQueries = listOf("Tamil", "Anirudh Tamil", "A R Rahman Tamil", "Tamil hits"),
            ),
            MusicLanguageChip(
                code = "te",
                label = "Telugu",
                fallbackQueries = listOf("Telugu", "Devi Sri Prasad", "Telugu hits", "Tollywood"),
            ),
            MusicLanguageChip(
                code = "mr",
                label = "Marathi",
                fallbackQueries = listOf("Marathi", "Ajay Atul", "Marathi hits"),
            ),
            MusicLanguageChip(
                code = "en-IN",
                label = "English",
                fallbackQueries = listOf("Indian English", "Pop hits", "English"),
            ),
            MusicLanguageChip(
                code = "gu",
                label = "Gujarati",
                fallbackQueries = listOf("Gujarati", "Garba", "Gujarati hits"),
            ),
            MusicLanguageChip(
                code = "ml",
                label = "Malayalam",
                fallbackQueries = listOf("Malayalam", "Malayalam hits", "A R Rahman Malayalam"),
            ),
            MusicLanguageChip(
                code = "kn",
                label = "Kannada",
                fallbackQueries = listOf("Kannada", "Kannada hits", "Sandalwood"),
            ),
        )

        fun findLanguageChip(languageCode: String, fallbackName: String = ""): MusicLanguageChip? {
            val cleanCode = languageCode.trim()
            val cleanName = fallbackName.trim()
            return languageChips.firstOrNull { it.code.equals(cleanCode, ignoreCase = true) }
                ?: languageChips.firstOrNull { it.label.equals(cleanName, ignoreCase = true) }
        }

        fun resolveLanguageFallbackQueries(languageCode: String, fallbackName: String = ""): List<String> {
            val chip = findLanguageChip(languageCode, fallbackName)
            if (chip != null && chip.fallbackQueries.isNotEmpty()) return chip.fallbackQueries
            val cleanName = fallbackName.trim().takeIf { !it.equals("All", ignoreCase = true) }.orEmpty()
            return if (cleanName.isNotEmpty()) listOf(cleanName, "$cleanName hits") else emptyList()
        }

        fun resolveLanguageSearchQuery(languageCode: String, fallbackName: String = ""): String =
            resolveLanguageFallbackQueries(languageCode, fallbackName).firstOrNull().orEmpty()

        fun mergeTracks(
            itunesTracks: List<MusicTrackRecord>,
            audiusTracks: List<MusicTrackRecord>,
        ): List<MusicTrackRecord> {
            val merged = ArrayList<MusicTrackRecord>(itunesTracks.size + audiusTracks.size)
            val seenIds = HashSet<String>()
            val seenSignatures = HashSet<String>()

            fun addIfUnique(track: MusicTrackRecord) {
                val id = track.id.trim()
                if (id.isEmpty() || !seenIds.add(id)) return
                val sig = "${track.title.trim().lowercase()}|${track.singer.trim().lowercase()}"
                if (sig != "|" && !seenSignatures.add(sig)) return
                merged.add(track)
            }

            itunesTracks.forEach(::addIfUnique)
            audiusTracks.forEach(::addIfUnique)
            return merged
        }

        /**
         * Merges online search results preferring full-length streams (e.g. Audius full songs)
         * ahead of short (~30s) previews (e.g. iTunes) so users can search and cut up to 2 minutes
         * (120 seconds) from full online tracks whenever available.
         */
        fun mergeOnlineTracks(
            itunesTracks: List<MusicTrackRecord>,
            audiusTracks: List<MusicTrackRecord>,
        ): List<MusicTrackRecord> {
            val bestBySig = LinkedHashMap<String, MusicTrackRecord>()
            val seenIds = HashSet<String>()

            fun isBetterCandidate(candidate: MusicTrackRecord, existing: MusicTrackRecord): Boolean {
                val candIsFull = candidate.id.startsWith("audius_", ignoreCase = true) || candidate.durationSec > 45L
                val existIsFull = existing.id.startsWith("audius_", ignoreCase = true) || existing.durationSec > 45L
                return when {
                    candIsFull && !existIsFull -> true
                    !candIsFull && existIsFull -> false
                    candidate.id.startsWith("audius_", ignoreCase = true) &&
                        !existing.id.startsWith("audius_", ignoreCase = true) -> true
                    else -> candidate.durationSec > existing.durationSec
                }
            }

            (audiusTracks + itunesTracks).forEach { track ->
                val id = track.id.trim()
                if (id.isEmpty() || !seenIds.add(id)) return@forEach
                val sig = "${track.title.trim().lowercase()}|${track.singer.trim().lowercase()}"
                val key = if (sig != "|") sig else id
                val existing = bestBySig[key]
                if (existing == null || isBetterCandidate(track, existing)) {
                    bestBySig[key] = track
                }
            }

            return bestBySig.values.sortedWith(
                compareByDescending<MusicTrackRecord> {
                    it.id.startsWith("audius_", ignoreCase = true) || it.durationSec > 45L
                }.thenByDescending {
                    it.id.startsWith("audius_", ignoreCase = true)
                }
            )
        }

        /**
         * Merges Owner-added Firestore Music Library tracks (filtered by query/album/singer/language)
         * ahead of online search results so newly added Owner songs are always searchable immediately.
         */
        fun mergeOwnerAndOnlineTracks(
            ownerTracks: List<MusicTrackRecord>,
            onlineTracks: List<MusicTrackRecord>,
            query: String,
            languageCode: String,
        ): List<MusicTrackRecord> {
            val cleanQuery = query.trim()
            val cleanLang = languageCode.trim().ifBlank { "All" }
            val matchingOwner = ownerTracks.filter { track ->
                if (!track.active) return@filter false
                if (com.example.ui.util.AppSafetyAndLanguageHelper.isExplicitSexualText(track.title) ||
                    com.example.ui.util.AppSafetyAndLanguageHelper.isExplicitSexualText(track.singer)
                ) return@filter false
                val matchesLang = com.example.ui.util.AppSafetyAndLanguageHelper.matchesLanguageFilter(
                    languageCode = track.languageCode,
                    languageName = track.languageName,
                    filterCode = cleanLang,
                )
                if (!matchesLang) return@filter false
                if (cleanQuery.isEmpty()) return@filter true
                val hay = com.example.ui.util.AppSafetyAndLanguageHelper.musicTrackSearchBlob(track)
                val tokens = com.example.ui.util.AppSafetyAndLanguageHelper.foldText(cleanQuery)
                    .split(' ')
                    .filter { it.isNotEmpty() }
                tokens.isEmpty() || tokens.all {
                    com.example.ui.util.AppSafetyAndLanguageHelper.haystackMatchesToken(hay, it)
                }
            }
            val filteredOnline = if (cleanLang.equals("All", ignoreCase = true) || cleanLang.isBlank()) {
                onlineTracks
            } else {
                onlineTracks
            }
            return mergeTracks(matchingOwner, filteredOnline)
        }
    }

    suspend fun search(
        rawQuery: String,
        languageCode: String = "",
        languageName: String = "",
        useLanguageFallbacks: Boolean = false,
    ): MusicSearchUiState {
        val cleanQuery = rawQuery.trim()
        val isAllLanguages = languageCode.trim().equals("All", ignoreCase = true) ||
            languageName.trim().equals("All Languages", ignoreCase = true)
        val cleanLangCode = languageCode.trim().takeIf { !it.equals("All", ignoreCase = true) }.orEmpty()
        val cleanLangName = languageName.trim().takeIf {
            !it.equals("All", ignoreCase = true) && !it.equals("All Languages", ignoreCase = true)
        }.orEmpty()

        val matchedChip = if (isAllLanguages) findLanguageChip("All") else findLanguageChip(cleanLangCode, cleanLangName)
        val shouldUseFallbacks = useLanguageFallbacks ||
            cleanQuery.isEmpty() ||
            (matchedChip != null && (
                cleanQuery.equals(matchedChip.label, ignoreCase = true) ||
                    cleanQuery.equals(matchedChip.searchQuery, ignoreCase = true)
                ))

        val itunesQueries = if (shouldUseFallbacks && isAllLanguages && cleanQuery.isEmpty()) {
            findLanguageChip("All")?.fallbackQueries.orEmpty()
        } else if (shouldUseFallbacks && (cleanLangCode.isNotEmpty() || cleanLangName.isNotEmpty())) {
            val resolved = resolveLanguageFallbackQueries(cleanLangCode, cleanLangName)
            if (cleanQuery.isNotEmpty() && resolved.none { it.equals(cleanQuery, ignoreCase = true) }) {
                listOf(cleanQuery) + resolved
            } else {
                resolved
            }
        } else if (cleanQuery.isNotEmpty()) {
            listOf(cleanQuery)
        } else {
            emptyList()
        }.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

        val displayQuery = when {
            shouldUseFallbacks && isAllLanguages && cleanQuery.isEmpty() -> "All Languages"
            shouldUseFallbacks && cleanLangName.isNotEmpty() -> cleanLangName
            else -> cleanQuery.ifBlank { cleanLangName.ifBlank { itunesQueries.firstOrNull().orEmpty() } }
        }

        if (itunesQueries.isEmpty()) return MusicSearchUiState.Idle

        val audiusQuery = if (cleanQuery.isNotEmpty() && !shouldUseFallbacks) {
            cleanQuery
        } else {
            cleanLangName.ifBlank { itunesQueries.first() }
        }

        return coroutineScope {
            val itunesDeferreds = itunesQueries.map { q ->
                async {
                    try {
                        itunesService.search(
                            rawQuery = q,
                            languageCode = cleanLangCode,
                            languageName = cleanLangName,
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        MusicSearchUiState.Error(
                            query = q,
                            message = "iTunes search failed: ${t.localizedMessage ?: "connection error"}.",
                        )
                    }
                }
            }
            val audiusDeferred = async {
                try {
                    audiusService.search(
                        rawQuery = audiusQuery,
                        languageCode = cleanLangCode,
                        languageName = cleanLangName,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    MusicSearchUiState.Error(
                        query = audiusQuery,
                        message = "Audius search failed: ${t.localizedMessage ?: "connection error"}.",
                    )
                }
            }

            val itunesStates = itunesDeferreds.awaitAll()
            val audiusState = audiusDeferred.await()

            val itunesTracks = itunesStates
                .filterIsInstance<MusicSearchUiState.Success>()
                .flatMap { it.tracks }
            val audiusTracks = (audiusState as? MusicSearchUiState.Success)?.tracks.orEmpty()
            val merged = mergeOnlineTracks(itunesTracks, audiusTracks)

            val firstItunesError = itunesStates.filterIsInstance<MusicSearchUiState.Error>().firstOrNull()
            val audiusError = audiusState as? MusicSearchUiState.Error

            when {
                merged.isNotEmpty() -> MusicSearchUiState.Success(query = displayQuery, tracks = merged)
                firstItunesError != null -> MusicSearchUiState.Error(
                    query = displayQuery,
                    message = firstItunesError.message,
                )
                audiusError != null -> MusicSearchUiState.Error(
                    query = displayQuery,
                    message = audiusError.message,
                )
                else -> MusicSearchUiState.Empty(query = displayQuery)
            }
        }
    }
}
