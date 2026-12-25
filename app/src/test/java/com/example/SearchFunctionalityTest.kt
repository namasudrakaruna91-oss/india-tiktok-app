package com.example

import com.example.data.HashtagRecord
import com.example.data.MusicTrackRecord
import com.example.data.ProfileRecord
import com.example.data.SearchHistoryRecord
import com.example.data.SeedCatalog
import com.example.data.VideoRecord
import com.example.ui.screens.filterMusicTracks
import com.example.ui.util.SearchEngine
import com.example.ui.util.SearchFilter
import com.example.ui.util.SearchSuggestionKind
import com.example.ui.util.formatDurationMs
import com.example.ui.util.formatDurationSeconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchFunctionalityTest {

    private val videos = SeedCatalog.licensedPreviewVideos
    private val profiles = listOf(
        ProfileRecord(
            id = "p_karuna",
            userId = "u_karuna",
            username = SeedCatalog.OWNER_USERNAME,
            displayName = SeedCatalog.OWNER_DISPLAY_NAME,
            bio = "Platform owner & filmmaker",
            verified = true,
            videosCount = 0,
        ),
    )
    private val hashtagDocs = listOf(
        HashtagRecord(id = "h_mumbai", tag = "mumbai", videosCount = 1, viewsCount = 148200),
        HashtagRecord(id = "h_music", tag = "music", videosCount = 1, viewsCount = 214900),
    )
    private val recent = listOf(
        SearchHistoryRecord(id = "r1", userId = "u1", query = "fitness"),
        SearchHistoryRecord(id = "r2", userId = "u1", query = "mumbai"),
    )

    @Test
    fun searchesCreatorDisplayNameAndUsernameIncludingAtPrefix() {
        val byDisplayName = SearchEngine.search("Arjun Rao", videos, profiles, hashtagDocs)
        assertTrue(byDisplayName.creators.any { it.username == "arjun_noir" })
        assertTrue(byDisplayName.videos.any { it.id == "preview_mumbai_noir" })

        val byAtUsername = SearchEngine.search("@kabir_iron", videos, profiles, hashtagDocs)
        assertTrue(byAtUsername.creators.any { it.username == "kabir_iron" })
        assertEquals(2, byAtUsername.videos.size)

        val profileWithoutVideo = SearchEngine.search("Karuna.777", videos, profiles, hashtagDocs)
        assertTrue(profileWithoutVideo.creators.any { it.username == SeedCatalog.OWNER_USERNAME })
    }

    @Test
    fun searchesVideoCaptionsAndMultiWordQueries() {
        val res = SearchEngine.search("guitar bengaluru", videos, profiles, hashtagDocs)
        assertEquals(1, res.videos.size)
        assertEquals("preview_indie_stage", res.videos.first().id)

        val monsoon = SearchEngine.search("monsoon choreography", videos, profiles, hashtagDocs)
        assertEquals(1, monsoon.videos.size)
        assertEquals("preview_mumbai_noir", monsoon.videos.first().id)
    }

    @Test
    fun searchesHashtagsWithAndWithoutHashPrefix() {
        val withoutHash = SearchEngine.search("cinemanoir", videos, profiles, hashtagDocs)
        assertTrue(withoutHash.hashtags.any { it.tag == "cinemanoir" })
        assertTrue(withoutHash.videos.any { it.id == "preview_mumbai_noir" })

        val withHash = SearchEngine.search("#indie", videos, profiles, hashtagDocs, SearchFilter.HASHTAGS)
        assertEquals(1, withHash.hashtags.size)
        assertEquals("indie", withHash.hashtags.first().tag)
    }

    @Test
    fun searchesVideoCategoriesAndLanguageTopics() {
        val dance = SearchEngine.search("Dance", videos, profiles, hashtagDocs, SearchFilter.CATEGORIES)
        assertEquals(1, dance.categories.size)
        assertEquals("Dance", dance.categories.first().category)

        val danceVideos = SearchEngine.search("Dance", videos, profiles, hashtagDocs, SearchFilter.VIDEOS)
        assertTrue(danceVideos.videos.any { it.category == "Dance" })

        val hindiVideos = SearchEngine.search("hi", videos, profiles, hashtagDocs, SearchFilter.VIDEOS)
        assertTrue(hindiVideos.videos.any { it.languageCode == "hi" })
    }

    @Test
    fun musicFilterSearchesOnlyExistingMusicContentWithoutInventingSongs() {
        val music = SearchEngine.search("", videos, profiles, hashtagDocs, SearchFilter.MUSIC)
        assertEquals(1, music.videos.size)
        assertEquals("preview_indie_stage", music.videos.first().id)
        assertTrue(music.songs.isEmpty())

        val inventedSong = SearchEngine.search("nonexistent_bollywood_track_xyz", videos, profiles, hashtagDocs, SearchFilter.MUSIC)
        assertTrue(inventedSong.isEmpty)
        assertTrue(SearchEngine.SONG_SCHEMA_NOTICE.lowercase().contains("no fake songs"))
    }

    @Test
    fun musicSearchMatchesTitleSingerLanguageCategoryAndAttachedVideoTags() {
        val sampleTracks = listOf(
            MusicTrackRecord(
                id = "t_as",
                title = "Brahmaputra Dawn",
                singer = "Ananya Das",
                languageCode = "as",
                languageName = "Assamese",
                category = "Bihu / Folk",
                durationSec = 95,
                copyrightConfirmed = true,
                active = true,
            ),
            MusicTrackRecord(
                id = "t_hi",
                title = "Monsoon Echoes",
                singer = "Rohan Mehta",
                languageCode = "hi",
                languageName = "Hindi",
                category = "Indie",
                durationSec = 142,
                copyrightConfirmed = true,
                active = true,
            ),
            MusicTrackRecord(
                id = "t_hidden",
                title = "Secret Draft",
                singer = "Owner",
                languageCode = "en-IN",
                languageName = "English",
                category = "Instrumental",
                copyrightConfirmed = true,
                active = false,
            ),
        )

        val byTitle = SearchEngine.search("Brahmaputra", videos, profiles, hashtagDocs, SearchFilter.ALL, sampleTracks)
        assertEquals(1, byTitle.songs.size)
        assertEquals("t_as", byTitle.songs.first().id)

        val bySinger = SearchEngine.search("Rohan Mehta", videos, profiles, hashtagDocs, SearchFilter.MUSIC, sampleTracks)
        assertEquals(1, bySinger.songs.size)
        assertEquals("t_hi", bySinger.songs.first().id)

        val byLang = SearchEngine.search("Assamese", videos, profiles, hashtagDocs, SearchFilter.MUSIC, sampleTracks)
        assertEquals(1, byLang.songs.size)
        assertEquals("as", byLang.songs.first().languageCode)

        val hiddenExcluded = SearchEngine.search("Secret Draft", videos, profiles, hashtagDocs, SearchFilter.ALL, sampleTracks)
        assertTrue(hiddenExcluded.songs.isEmpty())

        val langFiltered = filterMusicTracks(sampleTracks.filter { it.active }, "", "as", "All")
        assertEquals(1, langFiltered.size)
        assertEquals("Bihu / Folk", langFiltered.first().category)

        val catFiltered = filterMusicTracks(sampleTracks.filter { it.active }, "echoes", "hi", "Indie")
        assertEquals(1, catFiltered.size)

        val taggedVideo = VideoRecord(
            id = "v_song_1",
            creatorUsername = "tester",
            caption = "Evening reel",
            musicId = "t_as",
            songTitle = "Brahmaputra Dawn",
            singerName = "Ananya Das",
            status = "approved",
        )
        val byVideoTag = SearchEngine.search("Ananya Das", listOf(taggedVideo), profiles, hashtagDocs, SearchFilter.MUSIC)
        assertEquals(1, byVideoTag.videos.size)
        assertEquals("v_song_1", byVideoTag.videos.first().id)

        val songSuggestions = SearchEngine.buildSuggestions("monsoon", videos, profiles, hashtagDocs, recent, musicTracks = sampleTracks)
        assertTrue(songSuggestions.any { it.kind == SearchSuggestionKind.SONG && it.query == "Monsoon Echoes" })

        assertEquals("1:35", formatDurationSeconds(95))
        assertEquals("2:22", formatDurationMs(142_000L))
        assertTrue(SeedCatalog.featuredMusicLanguages.any { it.first == "as" && it.second == "Assamese" })
        assertTrue(SeedCatalog.featuredMusicLanguages.any { it.first == "hi" && it.second == "Hindi" })
        assertTrue(SeedCatalog.featuredMusicLanguages.any { it.first == "en-IN" && it.second == "English" })
    }

    @Test
    fun noResultsReturnedForUnmatchedQuery() {
        val res = SearchEngine.search("zzz_no_such_creator_or_video_999", videos, profiles, hashtagDocs)
        assertTrue(res.isEmpty)
        assertEquals(0, res.totalCount)
    }

    @Test
    fun suggestionsComeStrictlyFromExistingContentAndRecentHistory() {
        val browse = SearchEngine.buildSuggestions("", videos, profiles, hashtagDocs, recent)
        assertTrue(browse.any { it.kind == SearchSuggestionKind.RECENT && it.query == "fitness" })
        assertTrue(browse.any { it.kind == SearchSuggestionKind.CATEGORY })
        assertTrue(browse.any { it.kind == SearchSuggestionKind.HASHTAG })

        val typing = SearchEngine.buildSuggestions("meera", videos, profiles, hashtagDocs, recent)
        assertFalse(typing.isEmpty())
        assertTrue(typing.any { it.kind == SearchSuggestionKind.CREATOR && it.label.contains("meera_sound") })

        val none = SearchEngine.buildSuggestions("qqq_unknown_999", videos, profiles, hashtagDocs, recent)
        assertTrue(none.isEmpty())
    }

    @Test
    fun creatorSearchReturnsCreatorAndVideosAcrossAllAndCreatorsFilters() {
        val byPartialDisplay = SearchEngine.search("arj", videos, profiles, hashtagDocs, SearchFilter.CREATORS)
        assertTrue(byPartialDisplay.creators.any { it.username == "arjun_noir" })
        assertTrue(byPartialDisplay.videos.any { it.creatorUsername == "arjun_noir" })

        val byCompactHandle = SearchEngine.search("arjunnoir", videos, profiles, hashtagDocs, SearchFilter.CREATORS)
        assertTrue(byCompactHandle.creators.any { it.username == "arjun_noir" })
        assertTrue(byCompactHandle.videos.any { it.creatorUsername == "arjun_noir" })

        val byCompactOwner = SearchEngine.search("karuna777", videos, profiles, hashtagDocs, SearchFilter.ALL)
        assertTrue(byCompactOwner.creators.any { it.displayName == "Karuna.777" })
    }

    @Test
    fun all41LanguagesReturnSongsAndVideosWithoutEmptyResults() {
        assertEquals(41, SeedCatalog.defaultLanguages.size)
        val allTracks = SeedCatalog.allLanguageSampleMusicTracks
        val allVideos = SeedCatalog.allLanguagePreviewVideos

        SeedCatalog.defaultLanguages.forEach { lang ->
            val musicHits = filterMusicTracks(allTracks, "", lang.code, "All")
            assertTrue("Music filter returned empty for ${lang.code} (${lang.name})", musicHits.isNotEmpty())
            assertTrue(
                "Music sample for ${lang.code} must have resolvable raw preview",
                com.example.ui.util.MusicPreviewPlayer.resolveRawResId(musicHits.first().audioUrl) != null,
            )

            val videoRes = SearchEngine.search(
                rawQuery = "",
                videos = allVideos,
                profiles = profiles,
                hashtagDocs = hashtagDocs,
                filter = SearchFilter.VIDEOS,
                musicTracks = allTracks,
                languageFilter = lang.code,
            )
            assertTrue("Video filter returned empty for ${lang.code} (${lang.name})", videoRes.videos.isNotEmpty())
        }
    }

    @Test
    fun musicAndVideoSearchSupportCaseInsensitivePartialAndCompactQueries() {
        val allTracks = SeedCatalog.allLanguageSampleMusicTracks
        assertTrue(filterMusicTracks(allTracks, "bihufolk", "All", "All").isNotEmpty())
        assertTrue(filterMusicTracks(allTracks, "ASSAM", "All", "All").isNotEmpty())
        assertTrue(filterMusicTracks(allTracks, "studio", "All", "All").size >= 41)
        assertTrue(filterMusicTracks(allTracks, "monso", "hi", "All").any { it.title.contains("Monsoon") })

        val videoByCat = SearchEngine.search("fitn", videos, profiles, hashtagDocs, SearchFilter.VIDEOS)
        assertTrue(videoByCat.videos.isNotEmpty())
        val videoByTag = SearchEngine.search("COLABA", videos, profiles, hashtagDocs, SearchFilter.VIDEOS)
        assertTrue(videoByTag.videos.isNotEmpty())
    }
}
