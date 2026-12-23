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
 * Never invents songs, creators, or videos.
 */
object SearchEngine {

    const val SONG_SCHEMA_NOTICE =
        "Music search checks authorized songs in MusicTracks (title, singer, language, category) " +
            "plus existing video song tags, captions, and hashtags. No fake songs are invented."

    fun normalizeQuery(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase()

    private fun stripPrefixes(token: String): String =
        token.trimStart('@', '#')

    private fun tokenize(raw: String): List<String> =
        normalizeQuery(raw)
            .split(' ')
            .map { stripPrefixes(it) }
            .filter { it.isNotEmpty() }

    private fun collectCreators(
        videos: List<VideoRecord>,
        profiles: List<ProfileRecord>,
    ): List<CreatorSearchHit> {
        val countsByUsername = videos.groupingBy { it.creatorUsername.lowercase() }.eachCount()
        val byKey = linkedMapOf<String, CreatorSearchHit>()

        profiles.forEach { p ->
            val key = p.username.lowercase().ifBlank { p.userId.lowercase() }
            if (key.isNotBlank()) {
                val count = countsByUsername[p.username.lowercase()] ?: p.videosCount.toInt()
                byKey[key] = CreatorSearchHit(
                    userId = p.userId,
                    username = p.username,
                    displayName = p.displayName.ifBlank { p.username },
                    bio = p.bio,
                    verified = p.verified,
                    videosCount = count,
                )
            }
        }

        videos.forEach { v ->
            val key = v.creatorUsername.lowercase().ifBlank { v.userId.lowercase() }
            if (key.isNotBlank() && key !in byKey) {
                byKey[key] = CreatorSearchHit(
                    userId = v.userId,
                    username = v.creatorUsername,
                    displayName = v.creatorDisplayName.ifBlank { v.creatorUsername },
                    bio = "",
                    verified = false,
                    videosCount = countsByUsername[v.creatorUsername.lowercase()] ?: 1,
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
                if (clean.isNotEmpty()) {
                    counts[clean] = (counts[clean] ?: 0L) + 1L
                }
            }
        }
        hashtagDocs.forEach { doc ->
            val clean = doc.tag.trim().trimStart('#').lowercase()
            if (clean.isNotEmpty()) {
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
            .filter { it.isNotEmpty() }
            .groupingBy { it }
            .eachCount()
            .entries
            .map { (cat, count) -> CategorySearchHit(category = cat, videosCount = count) }
            .sortedByDescending { it.videosCount }

    private fun videoMatchesTokens(video: VideoRecord, tokens: List<String>): Boolean {
        if (tokens.isEmpty()) return true
        val haystack = buildString {
            append(video.caption.lowercase())
            append(' ')
            append(video.creatorUsername.lowercase())
            append(' ')
            append(video.creatorDisplayName.lowercase())
            append(' ')
            append(video.category.lowercase())
            append(' ')
            append(video.languageCode.lowercase())
            append(' ')
            append(video.songTitle.lowercase())
            append(' ')
            append(video.singerName.lowercase())
            append(' ')
            append(video.hashtags.joinToString(" ") { it.trimStart('#').lowercase() })
        }
        return tokens.all { token -> haystack.contains(token) }
    }

    private fun videoRelevanceScore(video: VideoRecord, clean: String, tokens: List<String>): Int {
        if (clean.isEmpty()) return 0
        var score = 0
        val uname = video.creatorUsername.lowercase()
        val dname = video.creatorDisplayName.lowercase()
        val cat = video.category.lowercase()
        val cap = video.caption.lowercase()
        val song = video.songTitle.lowercase()
        val singer = video.singerName.lowercase()
        val tags = video.hashtags.map { it.trimStart('#').lowercase() }

        if (uname == clean) score += 120
        if (song == clean) score += 115
        if (tags.any { it == clean }) score += 110
        if (cat == clean) score += 100
        if (dname == clean || singer == clean) score += 95
        if (uname.contains(clean)) score += 60
        if (dname.contains(clean) || song.contains(clean) || singer.contains(clean)) score += 55
        if (tags.any { it.contains(clean) }) score += 50
        if (cat.contains(clean)) score += 45
        if (cap.contains(clean)) score += 40
        tokens.forEach { t ->
            if (uname.contains(t) || dname.contains(t) || song.contains(t) || singer.contains(t)) score += 15
            if (tags.any { it.contains(t) }) score += 12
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
        val hay = "${track.title} ${track.singer} ${track.languageCode} ${track.languageName} ${track.category}".lowercase()
        return tokens.all { hay.contains(it) }
    }

    private fun songRelevanceScore(track: MusicTrackRecord, clean: String, tokens: List<String>): Int {
        if (clean.isEmpty()) return 0
        var score = 0
        val title = track.title.lowercase()
        val singer = track.singer.lowercase()
        val lang = "${track.languageCode} ${track.languageName}".lowercase()
        val cat = track.category.lowercase()
        if (title == clean) score += 120
        if (singer == clean) score += 100
        if (title.contains(clean)) score += 65
        if (singer.contains(clean)) score += 55
        if (lang.contains(clean)) score += 45
        if (cat.contains(clean)) score += 40
        tokens.forEach { t ->
            if (title.contains(t)) score += 15
            if (singer.contains(t)) score += 12
            if (lang.contains(t) || cat.contains(t)) score += 8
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
    ): SearchResults {
        val norm = normalizeQuery(rawQuery)
        val clean = stripPrefixes(norm)
        val tokens = tokenize(rawQuery)

        val allCreators = collectCreators(videos, profiles)
        val allHashtags = collectHashtags(videos, hashtagDocs)
        val allCategories = collectCategories(videos)

        val matchedCreators = if (clean.isEmpty()) {
            allCreators
        } else {
            allCreators.filter { c ->
                val hay = "${c.username} ${c.displayName} ${c.bio}".lowercase()
                tokens.all { hay.contains(it) }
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
                tokens.all { h.tag.contains(it) }
            }
        }

        val matchedCategories = if (clean.isEmpty()) {
            allCategories
        } else {
            allCategories.filter { c ->
                tokens.all { c.category.lowercase().contains(it) }
            }
        }

        val candidateVideos = if (filter == SearchFilter.MUSIC) {
            videos.filter { isMusicRelated(it) }
        } else {
            videos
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

        val matchedSongs = if (clean.isEmpty()) {
            musicTracks.filter { it.active }
        } else {
            musicTracks
                .filter { it.active && songMatchesTokens(it, tokens) }
                .sortedByDescending { songRelevanceScore(it, clean, tokens) }
        }

        return when (filter) {
            SearchFilter.ALL -> SearchResults(
                query = rawQuery.trim(),
                normalizedQuery = norm,
                creators = matchedCreators,
                videos = matchedVideos,
                hashtags = matchedHashtags,
                categories = matchedCategories,
                songs = matchedSongs,
            )
            SearchFilter.CREATORS -> SearchResults(
                query = rawQuery.trim(),
                normalizedQuery = norm,
                creators = matchedCreators,
                videos = emptyList(),
                hashtags = emptyList(),
                categories = emptyList(),
                songs = emptyList(),
            )
            SearchFilter.VIDEOS -> SearchResults(
                query = rawQuery.trim(),
                normalizedQuery = norm,
                creators = emptyList(),
                videos = matchedVideos,
                hashtags = emptyList(),
                categories = emptyList(),
                songs = emptyList(),
            )
            SearchFilter.MUSIC -> SearchResults(
                query = rawQuery.trim(),
                normalizedQuery = norm,
                creators = emptyList(),
                videos = matchedVideos,
                hashtags = emptyList(),
                categories = emptyList(),
                songs = matchedSongs,
            )
            SearchFilter.HASHTAGS -> SearchResults(
                query = rawQuery.trim(),
                normalizedQuery = norm,
                creators = emptyList(),
                videos = emptyList(),
                hashtags = matchedHashtags,
                categories = emptyList(),
                songs = emptyList(),
            )
            SearchFilter.CATEGORIES -> SearchResults(
                query = rawQuery.trim(),
                normalizedQuery = norm,
                creators = emptyList(),
                videos = emptyList(),
                hashtags = emptyList(),
                categories = matchedCategories,
                songs = emptyList(),
            )
        }
    }

    /**
     * Generates autocomplete/browse suggestions derived strictly from existing available
     * videos, profiles, hashtags, music tracks, and the user's private recent search history.
     */
    fun buildSuggestions(
        rawQuery: String,
        videos: List<VideoRecord>,
        profiles: List<ProfileRecord> = emptyList(),
        hashtagDocs: List<HashtagRecord> = emptyList(),
        recentHistory: List<SearchHistoryRecord> = emptyList(),
        maxItems: Int = 10,
        musicTracks: List<MusicTrackRecord> = emptyList(),
    ): List<SearchSuggestion> {
        val norm = normalizeQuery(rawQuery)
        val clean = stripPrefixes(norm)
        val seen = linkedSetOf<String>()
        val out = mutableListOf<SearchSuggestion>()

        fun add(query: String, label: String, kind: SearchSuggestionKind) {
            if (out.size >= maxItems) return
            val key = "${kind.name}:${query.lowercase()}"
            if (query.isNotBlank() && seen.add(key)) {
                out += SearchSuggestion(query = query, label = label, kind = kind)
            }
        }

        val creators = collectCreators(videos, profiles)
        val hashtags = collectHashtags(videos, hashtagDocs)
        val categories = collectCategories(videos)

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
            .filter { it.active && songMatchesTokens(it, tokenize(rawQuery)) }
            .take(3)
            .forEach { s ->
                add(s.title, "${s.title} — ${s.singer}", SearchSuggestionKind.SONG)
            }

        creators
            .filter {
                it.username.lowercase().contains(clean) || it.displayName.lowercase().contains(clean)
            }
            .take(4)
            .forEach { c ->
                add(c.displayName, "${c.displayName} (@${c.username})", SearchSuggestionKind.CREATOR)
            }

        hashtags
            .filter { it.tag.contains(clean) }
            .take(4)
            .forEach { h ->
                add("#${h.tag}", "#${h.tag}", SearchSuggestionKind.HASHTAG)
            }

        categories
            .filter { it.category.lowercase().contains(clean) }
            .take(3)
            .forEach { c ->
                add(c.category, c.category, SearchSuggestionKind.CATEGORY)
            }

        videos
            .filter { it.caption.lowercase().contains(clean) }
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
