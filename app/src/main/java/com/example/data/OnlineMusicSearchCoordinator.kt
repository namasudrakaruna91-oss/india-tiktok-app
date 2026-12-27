package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

data class MusicLanguageChip(
    val code: String,
    val label: String,
    val searchQuery: String,
)

/**
 * Coordinates online-only music search across iTunes Search API (primary, country=IN)
 * and Audius public REST API (secondary), merging unique tracks with iTunes results first.
 * Never crashes on network failures and never falls back to offline/sample songs.
 */
class OnlineMusicSearchCoordinator(
    private val itunesService: ItunesMusicSearchService = ItunesMusicSearchService(),
    private val audiusService: AudiusMusicSearchService = AudiusMusicSearchService(),
) {
    companion object {
        const val DEFAULT_TRENDING_QUERY = "Bollywood Hindi hits"
        const val DEFAULT_TRENDING_LANG_CODE = "hi"
        const val DEFAULT_TRENDING_LANG_NAME = "Hindi"

        val languageChips: List<MusicLanguageChip> = listOf(
            MusicLanguageChip(code = "hi", label = "Hindi", searchQuery = "Bollywood Hindi hits"),
            MusicLanguageChip(code = "as", label = "Assamese", searchQuery = "Zubeen Garg Assamese Bihu"),
            MusicLanguageChip(code = "bn", label = "Bengali", searchQuery = "Bengali hits"),
            MusicLanguageChip(code = "bho", label = "Bhojpuri", searchQuery = "Bhojpuri hits"),
            MusicLanguageChip(code = "pa", label = "Punjabi", searchQuery = "Punjabi hits"),
            MusicLanguageChip(code = "ta", label = "Tamil", searchQuery = "Tamil hits"),
            MusicLanguageChip(code = "te", label = "Telugu", searchQuery = "Telugu hits"),
            MusicLanguageChip(code = "mr", label = "Marathi", searchQuery = "Marathi hits"),
            MusicLanguageChip(code = "en-IN", label = "English", searchQuery = "Indian English hits"),
            MusicLanguageChip(code = "gu", label = "Gujarati", searchQuery = "Gujarati hits"),
            MusicLanguageChip(code = "ml", label = "Malayalam", searchQuery = "Malayalam hits"),
            MusicLanguageChip(code = "kn", label = "Kannada", searchQuery = "Kannada hits"),
        )

        fun resolveLanguageSearchQuery(languageCode: String, fallbackName: String = ""): String {
            val cleanCode = languageCode.trim()
            val chip = languageChips.firstOrNull { it.code.equals(cleanCode, ignoreCase = true) }
                ?: languageChips.firstOrNull { it.label.equals(fallbackName.trim(), ignoreCase = true) }
            if (chip != null) return chip.searchQuery
            val cleanName = fallbackName.trim().takeIf { !it.equals("All", ignoreCase = true) }.orEmpty()
            return if (cleanName.isNotEmpty()) "$cleanName hits" else ""
        }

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
    }

    suspend fun search(
        rawQuery: String,
        languageCode: String = "",
        languageName: String = "",
    ): MusicSearchUiState {
        val cleanQuery = rawQuery.trim()
        val cleanLangCode = languageCode.trim().takeIf { !it.equals("All", ignoreCase = true) }.orEmpty()
        val cleanLangName = languageName.trim().takeIf { !it.equals("All", ignoreCase = true) }.orEmpty()
        val effectiveQuery = if (cleanQuery.isNotEmpty()) {
            cleanQuery
        } else {
            resolveLanguageSearchQuery(cleanLangCode, cleanLangName)
        }
        val displayQuery = cleanQuery.ifBlank { cleanLangName.ifBlank { effectiveQuery } }
        if (effectiveQuery.isEmpty()) return MusicSearchUiState.Idle

        return coroutineScope {
            val itunesDeferred = async {
                try {
                    itunesService.search(
                        rawQuery = effectiveQuery,
                        languageCode = cleanLangCode,
                        languageName = cleanLangName,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    MusicSearchUiState.Error(
                        query = displayQuery,
                        message = "iTunes search failed: ${t.localizedMessage ?: "connection error"}.",
                    )
                }
            }
            val audiusDeferred = async {
                try {
                    audiusService.search(
                        rawQuery = effectiveQuery,
                        languageCode = cleanLangCode,
                        languageName = cleanLangName,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    MusicSearchUiState.Error(
                        query = displayQuery,
                        message = "Audius search failed: ${t.localizedMessage ?: "connection error"}.",
                    )
                }
            }

            val itunesState = itunesDeferred.await()
            val audiusState = audiusDeferred.await()

            val itunesTracks = (itunesState as? MusicSearchUiState.Success)?.tracks.orEmpty()
            val audiusTracks = (audiusState as? MusicSearchUiState.Success)?.tracks.orEmpty()
            val merged = mergeTracks(itunesTracks, audiusTracks)

            when {
                merged.isNotEmpty() -> MusicSearchUiState.Success(query = displayQuery, tracks = merged)
                itunesState is MusicSearchUiState.Error && audiusState is MusicSearchUiState.Error ->
                    MusicSearchUiState.Error(
                        query = displayQuery,
                        message = itunesState.message,
                    )
                itunesState is MusicSearchUiState.Error ->
                    MusicSearchUiState.Error(
                        query = displayQuery,
                        message = itunesState.message,
                    )
                audiusState is MusicSearchUiState.Error ->
                    MusicSearchUiState.Error(
                        query = displayQuery,
                        message = audiusState.message,
                    )
                else -> MusicSearchUiState.Empty(query = displayQuery)
            }
        }
    }
}
