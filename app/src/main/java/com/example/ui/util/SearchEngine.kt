package com.example.ui.util

import com.example.data.HashtagRecord
import com.example.data.MusicTrackRecord
import com.example.data.ProfileRecord
import com.example.data.SearchHistoryRecord
import com.example.data.VideoRecord

enum class SearchFilter(val label: String) {
    ALL("All"),
    CREATORS("Creators"),
    VIDEOS("Videos"),
    HASHTAGS("Hashtags"),
    CATEGORIES("Categories"),
    MUSIC("Music"),
}

data class CreatorSearchHit(
    val userId: String,
    val username: String,
    val displayName: String,
    val bio: String = "",
    val avatarUrl: String = "",
    val verified: Boolean = false,
    val videosCount: Int = 0,
)

data class HashtagSearchHit(
    val tag: String,
    val videosCount: Long,
)

data class CategorySearchHit(
    val category: String,
    val videosCount: Int,
)

enum class SearchSuggestionKind(val prefix: String) {
    RECENT(""),
    SONG("♪ "),
    CREATOR("@"),
    HASHTAG("#"),
    CATEGORY(""),
    VIDEO(""),
}

data class SearchSuggestion(
    val query: String,
    val label: String,
    val kind: SearchSuggestionKind,
)

data class SearchResults(
    val query: String,
    val normalizedQuery: String,
    val creators: List<CreatorSearchHit>,
    val videos: List<VideoRecord>,
    val hashtags: List<HashtagSearchHit>,
    val categories: List<CategorySearchHit>,
    val songs: List<MusicTrackRecord> = emptyList(),
    val blockedBySafety: Boolean = false,
    val safetyNotice: String = "",
    val languageFilter: String = "All",
) {
    val totalCount: Int
        get() = creators.size + videos.size + hashtags.size + categories.size + songs.size

    val isEmpty: Boolean
        get() = totalCount == 0
}

/**
 * Pure Kotlin search & suggestion engine operating strictly on existing available
 * INDIA TIKTOK content ([videos], [profiles], [hashtags], [musicTracks], [recentHistory]).
 *
 * Enforces strict adult/explicit sexual content blocking, supports all 41 documented languages,
 * Romanized/English-letter aliases, and partial/minor-typo matching. Never invents songs, creators, or videos.
 */
object SearchEngine {

    const val SONG_SCHEMA_NOTICE =
        "Online song search uses the free Audius API (no offline songs, no fake songs). " +
            "Tap a language chip or type a song name or artist to search and preview live."

    fun normalizeQuery(raw: String): String =
        AppSafetyAndLanguageHelper.foldText(raw)

    private fun stripPrefixes(token: String): String =
        token.trimStart('@', '#')

    private fun tokenize(raw: String): List<String> =
        normalizeQuery(raw)
            .split(' ')
            .map { stripPrefixes(it) }
            .filter { it.isNotEmpty() }

    private fun filterSafeVideos(
        videos: List<VideoRecord>,
        blockedVideoIds: Set<String>,
    ): List<VideoRecord> = videos.filter {
        AppSafetyAndLanguageHelper.isVideoSafeForDiscovery(it, blockedVideoIds)
    }

    private fun collectCreators(
        videos: List<VideoRecord>,
        profiles: List<ProfileRecord>,
    ): List<CreatorSearchHit> {
        val countsByUsername = videos.groupingBy { it.creatorUsername.lowercase() }.eachCount()
        val countsByUserId = videos.filter { it.userId.isNotBlank() }.groupingBy { it.userId }.eachCount()
        val byKey = linkedMapOf<String, CreatorSearchHit>()

        profiles.forEach { p ->
            val resolvedUserId = p.userId.ifBlank { p.id }
            val resolvedUsername = p.username.trim()
            val key = resolvedUsername.lowercase().ifBlank { resolvedUserId.lowercase() }
            if (key.isNotBlank() &&
                !AppSafetyAndLanguageHelper.isExplicitSexualText(resolvedUsername) &&
                !AppSafetyAndLanguageHelper.isExplicitSexualText(p.displayName)
            ) {
                val count = maxOf(
                    countsByUsername[resolvedUsername.lowercase()] ?: 0,
                    countsByUserId[resolvedUserId] ?: 0,
                    p.videosCount.toInt(),
                )
                byKey[key] = CreatorSearchHit(
                    userId = resolvedUserId,
                    username = resolvedUsername,
                    displayName = p.displayName.ifBlank { resolvedUsername.ifBlank { "Creator" } },
                    bio = p.bio,
                    avatarUrl = p.avatarUrl.trim(),
                    verified = p.verified,
                    videosCount = count,
                )
            }
        }

        videos.forEach { v ->
            val cleanUser = v.creatorUsername.trim()
            val key = cleanUser.lowercase().ifBlank { v.userId.lowercase() }
            if (key.isNotBlank() && key !in byKey) {
                byKey[key] = CreatorSearchHit(
                    userId = v.userId,
                    username = cleanUser,
                    displayName = v.creatorDisplayName.ifBlank { cleanUser },
                    bio = "",
                    avatarUrl = "",
                    verified = false,
                    videosCount = maxOf(
                        countsByUsername[cleanUser.lowercase()] ?: 0,
                        countsByUserId[v.userId] ?: 0,
                        1,
                    ),
                )
            }
        }

        return byKey.values.toList()
    }

    private fun collectHashtags(
        videos: List<VideoRecord>,
        hashtagDocs: List<HashtagRecord>,
    ): List<HashtagSearchHit> {
        val counts = linkedMapOf<String, Long>()
        videos.forEach { v ->
            v.hashtags.forEach { rawTag ->
                val clean = rawTag.trim().trimStart('#').lowercase()
                if (clean.isNotEmpty() && !AppSafetyAndLanguageHelper.isExplicitSexualText(clean)) {
                    counts[clean] = (counts[clean] ?: 0L) + 1L
                }
            }
        }
        hashtagDocs.forEach { doc ->
            val clean = doc.tag.trim().trimStart('#').lowercase()
            if (clean.isNotEmpty() && !AppSafetyAndLanguageHelper.isExplicitSexualText(clean)) {
                val existing = counts[clean] ?: 0L
                counts[clean] = maxOf(existing, doc.videosCount)
            }
        }
        return counts.entries
            .map { (tag, count) -> HashtagSearchHit(tag = tag, videosCount = count) }
            .sortedByDescending { it.videosCount }
    }

    private fun collectCategories(videos: List<VideoRecord>): List<CategorySearchHit> =
        videos
            .map { it.category.trim() }
            .filter { it.isNotEmpty() && !AppSafetyAndLanguageHelper.isExplicitSexualText(it) }
            .groupingBy { it }
            .eachCount()
            .entries
            .map { (cat, count) -> CategorySearchHit(category = cat, videosCount = count) }
            .sortedByDescending { it.videosCount }

    private fun videoMatchesTokens(video: VideoRecord, tokens: List<String>): Boolean {
        if (tokens.isEmpty()) return true
        val haystack = AppSafetyAndLanguageHelper.foldText(
            buildString {
                append(video.caption)
                append(' ')
                append(video.creatorUsername)
                append(' ')
                append(video.creatorDisplayName)
                append(' ')
                append(video.category)
                append(' ')
                append(AppSafetyAndLanguageHelper.languageSearchBlob(video.languageCode))
                append(' ')
                append(video.songTitle)
                append(' ')
                append(video.singerName)
                append(' ')
                append(video.hashtags.joinToString(" ") { it.trimStart('#') })
            }
        )
        return tokens.all { token -> AppSafetyAndLanguageHelper.haystackMatchesToken(haystack, token) }
    }

    private fun videoRelevanceScore(video: VideoRecord, clean: String, tokens: List<String>): Int {
        if (clean.isEmpty()) return 0
        var score = 0
        val uname = AppSafetyAndLanguageHelper.foldText(video.creatorUsername)
        val dname = AppSafetyAndLanguageHelper.foldText(video.creatorDisplayName)
        val cat = AppSafetyAndLanguageHelper.foldText(video.category)
        val cap = AppSafetyAndLanguageHelper.foldText(video.caption)
        val song = AppSafetyAndLanguageHelper.foldText(video.songTitle)
        val singer = AppSafetyAndLanguageHelper.foldText(video.singerName)
        val lang = AppSafetyAndLanguageHelper.languageSearchBlob(video.languageCode)
        val tags = video.hashtags.map { AppSafetyAndLanguageHelper.foldText(it.trimStart('#')) }

        if (uname == clean) score += 120
        if (song == clean) score += 115
        if (tags.any { it == clean }) score += 110
        if (cat == clean) score += 100
        if (dname == clean || singer == clean) score += 95
        if (uname.contains(clean)) score += 60
        if (dname.contains(clean) || song.contains(clean) || singer.contains(clean)) score += 55
        if (tags.any { it.contains(clean) }) score += 50
        if (cat.contains(clean)) score += 45
        if (lang.contains(clean)) score += 42
        if (cap.contains(clean)) score += 40
        tokens.forEach { t ->
            if (uname.contains(t) || dname.contains(t) || song.contains(t) || singer.contains(t)) score += 15
            if (tags.any { it.contains(t) }) score += 12
            if (lang.contains(t)) score += 10
            if (cap.contains(t)) score += 10
        }
        return score
    }

    private fun isMusicRelated(video: VideoRecord): Boolean {
        if (video.songTitle.isNotBlank() || video.singerName.isNotBlank() || video.musicId.isNotBlank()) return true
        if (video.category.equals("Music", ignoreCase = true)) return true
        if (video.hashtags.any { tag ->
                val t = tag.trimStart('#').lowercase()
                t == "music" || t == "song" || t == "songs" || t == "audio" || t == "live" || t == "indie" || t == "singer"
            }
        ) return true
        return false
    }

    private fun songMatchesTokens(track: MusicTrackRecord, tokens: List<String>): Boolean {
        if (tokens.isEmpty()) return true
        val hay = AppSafetyAndLanguageHelper.musicTrackSearchBlob(track)
        return tokens.all { AppSafetyAndLanguageHelper.haystackMatchesToken(hay, it) }
    }

    private fun songRelevanceScore(track: MusicTrackRecord, clean: String, tokens: List<String>): Int {
        if (clean.isEmpty()) return 0
        var score = 0
        val title = AppSafetyAndLanguageHelper.foldText(track.title)
        val singer = AppSafetyAndLanguageHelper.foldText(track.singer)
        val lang = AppSafetyAndLanguageHelper.languageSearchBlob(track.languageCode, track.languageName)
        val cat = AppSafetyAndLanguageHelper.foldText(track.category)
        if (title == clean) score += 120
        if (singer == clean) score += 100
        if (title.contains(clean)) score += 65
        if (singer.contains(clean)) score += 55
        if (lang.contains(clean)) score += 45
        if (cat.contains(clean)) score += 40
        tokens.forEach { t ->
            if (AppSafetyAndLanguageHelper.haystackMatchesToken(title, t)) score += 15
            if (AppSafetyAndLanguageHelper.haystackMatchesToken(singer, t)) score += 12
            if (AppSafetyAndLanguageHelper.haystackMatchesToken(lang, t) || AppSafetyAndLanguageHelper.haystackMatchesToken(cat, t)) score += 8
        }
        return score
    }

    fun search(
        rawQuery: String,
        videos: List<VideoRecord>,
        profiles: List<ProfileRecord> = emptyList(),
        hashtagDocs: List<HashtagRecord> = emptyList(),
        filter: SearchFilter = SearchFilter.ALL,
        musicTracks: List<MusicTrackRecord> = emptyList(),
        languageFilter: String = "All",
        blockedVideoIds: Set<String> = emptySet(),
    ): SearchResults {
        val norm = normalizeQuery(rawQuery)
        val clean = stripPrefixes(norm)
        val tokens = tokenize(rawQuery)

        if (AppSafetyAndLanguageHelper.isExplicitSexualQuery(rawQuery)) {
            return SearchResults(
                query = rawQuery.trim(),
                normalizedQuery = norm,
                creators = emptyList(),
                videos = emptyList(),
                hashtags = emptyList(),
                categories = emptyList(),
                songs = emptyList(),
                blockedBySafety = true,
                safetyNotice = AppSafetyAndLanguageHelper.SAFETY_BLOCK_MESSAGE,
                languageFilter = languageFilter,
            )
        }

        val safeVideos = filterSafeVideos(videos, blockedVideoIds)
        val langVideos = if (languageFilter == "All" || languageFilter.isBlank()) {
            safeVideos
        } else {
            safeVideos.filter {
                AppSafetyAndLanguageHelper.matchesLanguageFilter(it.languageCode, "", languageFilter)
            }
        }

        val allCreators = collectCreators(safeVideos, profiles)
        val allHashtags = collectHashtags(langVideos, hashtagDocs)
        val allCategories = collectCategories(langVideos)

        val matchedCreators = if (clean.isEmpty()) {
            allCreators
        } else {
            allCreators.filter { c ->
                val hay = AppSafetyAndLanguageHelper.foldText("${c.username} ${c.displayName} ${c.bio}")
                tokens.all { AppSafetyAndLanguageHelper.haystackMatchesToken(hay, it) }
            }.sortedByDescending { c ->
                when {
                    c.username.equals(clean, true) || c.displayName.equals(clean, true) -> 100
                    c.username.startsWith(clean, true) || c.displayName.startsWith(clean, true) -> 60
                    else -> 20
                } + c.videosCount
            }
        }

        val matchedHashtags = if (clean.isEmpty()) {
            allHashtags
        } else {
            allHashtags.filter { h ->
                tokens.all { AppSafetyAndLanguageHelper.haystackMatchesToken(h.tag, it) }
            }
        }

        val matchedCategories = if (clean.isEmpty()) {
            allCategories
        } else {
            allCategories.filter { c ->
                val cat = AppSafetyAndLanguageHelper.foldText(c.category)
                tokens.all { AppSafetyAndLanguageHelper.haystackMatchesToken(cat, it) }
            }
        }

        val candidateVideos = if (filter == SearchFilter.MUSIC) {
            langVideos.filter { isMusicRelated(it) }
        } else {
            langVideos
        }

        val matchedVideos = if (clean.isEmpty()) {
            candidateVideos.sortedByDescending { it.viewsCount }
        } else {
            candidateVideos
                .filter { videoMatchesTokens(it, tokens) }
                .sortedWith(
                    compareByDescending<VideoRecord> { videoRelevanceScore(it, clean, tokens) }
                        .thenByDescending { it.viewsCount }
                )
        }

        val matchedCreatorIds = matchedCreators.map { it.userId }.filter { it.isNotBlank() }.toSet()
        val matchedCreatorUsernames = matchedCreators.map { it.username.lowercase() }.filter { it.isNotBlank() }.toSet()
        val matchedCreatorVideos = if (clean.isEmpty()) {
            langVideos.sortedByDescending { it.viewsCount }
        } else {
            langVideos
                .filter { v ->
                    (v.userId.isNotBlank() && v.userId in matchedCreatorIds) ||
                        v.creatorUsername.lowercase() in matchedCreatorUsernames
                }
                .sortedByDescending { it.viewsCount }
        }

        val combinedAllVideos = if (clean.isEmpty()) {
            matchedVideos
        } else {
            (matchedVideos + matchedCreatorVideos).distinctBy { it.id }
        }

        val safeSongs = musicTracks.filter { track ->
            val isOnlineTrack = track.id.startsWith("itunes_") ||
                track.id.startsWith("audius_") ||
                track.languageName.contains("iTunes", ignoreCase = true) ||
                track.languageName.contains("Audius", ignoreCase = true)
            track.active &&
                !AppSafetyAndLanguageHelper.isExplicitSexualText(track.title) &&
                !AppSafetyAndLanguageHelper.isExplicitSexualText(track.singer) &&
                (isOnlineTrack || AppSafetyAndLanguageHelper.matchesLanguageFilter(track.languageCode, track.languageName, languageFilter))
        }

        val matchedSongs = if (clean.isEmpty()) {
            safeSongs
        } else {
            val localMatches = safeSongs
                .filter { track ->
                    val isOnlineTrack = track.id.startsWith("itunes_") ||
                        track.id.startsWith("audius_") ||
                        track.languageName.contains("iTunes", ignoreCase = true) ||
                        track.languageName.contains("Audius", ignoreCase = true)
                    isOnlineTrack || songMatchesTokens(track, tokens)
                }
                .sortedByDescending { songRelevanceScore(it, clean, tokens) }
            localMatches
        }

        return when (filter) {
            SearchFilter.ALL -> SearchResults(
                query = rawQuery.trim(),
                normalizedQuery = norm,
                creators = matchedCreators,
                videos = combinedAllVideos,
                hashtags = matchedHashtags,
                categories = matchedCategories,
                songs = matchedSongs,
                languageFilter = languageFilter,
            )
            SearchFilter.CREATORS -> SearchResults(
                query = rawQuery.trim(),
                normalizedQuery = norm,
                creators = matchedCreators,
                videos = matchedCreatorVideos,
                hashtags = emptyList(),
                categories = emptyList(),
                songs = emptyList(),
                languageFilter = languageFilter,
            )
            SearchFilter.VIDEOS -> SearchResults(
                query = rawQuery.trim(),
                normalizedQuery = norm,
                creators = emptyList(),
                videos = matchedVideos,
                hashtags = emptyList(),
                categories = emptyList(),
                songs = emptyList(),
                languageFilter = languageFilter,
            )
            SearchFilter.MUSIC -> SearchResults(
                query = rawQuery.trim(),
                normalizedQuery = norm,
                creators = emptyList(),
                videos = matchedVideos,
                hashtags = emptyList(),
                categories = emptyList(),
                songs = matchedSongs,
                languageFilter = languageFilter,
            )
            SearchFilter.HASHTAGS -> SearchResults(
                query = rawQuery.trim(),
                normalizedQuery = norm,
                creators = emptyList(),
                videos = emptyList(),
                hashtags = matchedHashtags,
                categories = emptyList(),
                songs = emptyList(),
                languageFilter = languageFilter,
            )
            SearchFilter.CATEGORIES -> SearchResults(
                query = rawQuery.trim(),
                normalizedQuery = norm,
                creators = emptyList(),
                videos = emptyList(),
                hashtags = emptyList(),
                categories = matchedCategories,
                songs = emptyList(),
                languageFilter = languageFilter,
            )
        }
    }

    /**
     * Generates autocomplete/browse suggestions derived strictly from existing available
     * safe videos, profiles, hashtags, music tracks, and the user's private recent search history.
     */
    fun buildSuggestions(
        rawQuery: String,
        videos: List<VideoRecord>,
        profiles: List<ProfileRecord> = emptyList(),
        hashtagDocs: List<HashtagRecord> = emptyList(),
        recentHistory: List<SearchHistoryRecord> = emptyList(),
        maxItems: Int = 10,
        musicTracks: List<MusicTrackRecord> = emptyList(),
        blockedVideoIds: Set<String> = emptySet(),
    ): List<SearchSuggestion> {
        if (AppSafetyAndLanguageHelper.isExplicitSexualQuery(rawQuery)) return emptyList()

        val norm = normalizeQuery(rawQuery)
        val clean = stripPrefixes(norm)
        val tokens = tokenize(rawQuery)
        val seen = linkedSetOf<String>()
        val out = mutableListOf<SearchSuggestion>()

        fun add(query: String, label: String, kind: SearchSuggestionKind) {
            if (out.size >= maxItems) return
            if (AppSafetyAndLanguageHelper.isExplicitSexualQuery(query)) return
            val key = "${kind.name}:${query.lowercase()}"
            if (query.isNotBlank() && seen.add(key)) {
                out += SearchSuggestion(query = query, label = label, kind = kind)
            }
        }

        val safeVideos = filterSafeVideos(videos, blockedVideoIds)
        val creators = collectCreators(safeVideos, profiles)
        val hashtags = collectHashtags(safeVideos, hashtagDocs)
        val categories = collectCategories(safeVideos)

        if (clean.isEmpty()) {
            recentHistory.take(4).forEach { h ->
                add(h.query.trim(), h.query.trim(), SearchSuggestionKind.RECENT)
            }
            categories.take(4).forEach { c ->
                add(c.category, c.category, SearchSuggestionKind.CATEGORY)
            }
            hashtags.take(4).forEach { h ->
                add("#${h.tag}", "#${h.tag}", SearchSuggestionKind.HASHTAG)
            }
            creators.take(3).forEach { c ->
                add("@${c.username}", c.displayName, SearchSuggestionKind.CREATOR)
            }
            return out
        }

        recentHistory
            .filter { normalizeQuery(it.query).contains(clean) && normalizeQuery(it.query) != norm }
            .take(2)
            .forEach { h -> add(h.query.trim(), h.query.trim(), SearchSuggestionKind.RECENT) }

        musicTracks
            .filter { it.active && songMatchesTokens(it, tokens) }
            .take(3)
            .forEach { s ->
                add(s.title, "${s.title} — ${s.singer}", SearchSuggestionKind.SONG)
            }

        creators
            .filter {
                val hay = AppSafetyAndLanguageHelper.foldText("${it.username} ${it.displayName}")
                AppSafetyAndLanguageHelper.haystackMatchesToken(hay, clean)
            }
            .take(4)
            .forEach { c ->
                add(c.displayName, "${c.displayName} (@${c.username})", SearchSuggestionKind.CREATOR)
            }

        hashtags
            .filter { AppSafetyAndLanguageHelper.haystackMatchesToken(it.tag, clean) }
            .take(4)
            .forEach { h ->
                add("#${h.tag}", "#${h.tag}", SearchSuggestionKind.HASHTAG)
            }

        categories
            .filter { AppSafetyAndLanguageHelper.haystackMatchesToken(it.category.lowercase(), clean) }
            .take(3)
            .forEach { c ->
                add(c.category, c.category, SearchSuggestionKind.CATEGORY)
            }

        safeVideos
            .filter { videoMatchesTokens(it, tokens) }
            .take(3)
            .forEach { v ->
                val shortCap = v.caption.substringBefore('#').trim().take(36)
                if (shortCap.isNotEmpty()) {
                    add(shortCap, shortCap, SearchSuggestionKind.VIDEO)
                }
            }

        return out
    }
}
