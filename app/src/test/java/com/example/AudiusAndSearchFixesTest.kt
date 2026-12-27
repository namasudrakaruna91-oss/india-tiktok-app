package com.example

import com.example.data.AudiusMusicSearchService
import com.example.data.ItunesHttpResponse
import com.example.data.MusicSearchUiState
import com.example.data.ProfileRecord
import com.example.data.VideoRecord
import com.example.ui.util.SearchEngine
import com.example.ui.util.SearchFilter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AudiusAndSearchFixesTest {

    @Test
    fun audiusBuildsCorrectSearchAndStreamUrlsAndLanguageQuery() {
        assertEquals(
            "https://api.audius.co/v1/tracks/search?query=Hindi+song&app_name=KABRAZO",
            AudiusMusicSearchService.buildSearchUrl("Hindi song"),
        )
        assertEquals(
            "https://api.audius.co/v1/tracks/abc123/stream?app_name=KABRAZO",
            AudiusMusicSearchService.buildStreamUrl("abc123"),
        )
        assertEquals("Assamese song", AudiusMusicSearchService.buildEffectiveQuery("", "Assamese"))
        assertEquals("bihu Assamese", AudiusMusicSearchService.buildEffectiveQuery("bihu", "Assamese"))
        assertEquals("Hindi remix", AudiusMusicSearchService.buildEffectiveQuery("Hindi remix", "Hindi"))
    }

    @Test
    fun audiusParsesSongsWithArtistArtworkDurationAndStreamUrl() = runTest {
        val sampleJson = """
            {
              "data": [
                {
                  "id": "track99",
                  "title": "Guwahati Sunset",
                  "duration": 215,
                  "genre": "Folk",
                  "is_streamable": true,
                  "artwork": {
                    "150x150": "https://cdn.audius.co/150.jpg",
                    "480x480": "https://cdn.audius.co/480.jpg"
                  },
                  "user": {
                    "name": "Bihu Collective",
                    "handle": "bihucollective"
                  }
                },
                {
                  "id": "blocked01",
                  "title": "Not Streamable Track",
                  "is_streamable": false,
                  "user": { "name": "Hidden" }
                }
              ]
            }
        """.trimIndent()

        val service = AudiusMusicSearchService { ItunesHttpResponse(200, sampleJson) }
        val state = service.search("sunset", languageCode = "as", languageName = "Assamese")
        assertTrue(state is MusicSearchUiState.Success)
        val tracks = (state as MusicSearchUiState.Success).tracks
        assertEquals(1, tracks.size)
        val track = tracks.first()
        assertEquals("audius_track99", track.id)
        assertEquals("Guwahati Sunset", track.title)
        assertEquals("Bihu Collective", track.singer)
        assertEquals("https://cdn.audius.co/480.jpg", track.coverUrl)
        assertEquals("https://api.audius.co/v1/tracks/track99/stream?app_name=KABRAZO", track.audioUrl)
        assertEquals(215L, track.durationSec)
        assertEquals("as", track.languageCode)
        assertTrue(track.languageName.contains("Assamese"))
        assertTrue(track.languageName.contains("Audius"))
    }

    @Test
    fun audiusReturnsEmptyOnlyOnHttp200ZeroResultsAndErrorOnNetworkFailures() = runTest {
        val emptyService = AudiusMusicSearchService { ItunesHttpResponse(200, """{"data":[]}""") }
        assertTrue(emptyService.search("zzznomatch") is MusicSearchUiState.Empty)

        val httpErrService = AudiusMusicSearchService { ItunesHttpResponse(503, "down") }
        assertTrue(httpErrService.search("hindi") is MusicSearchUiState.Error)

        val offlineService = AudiusMusicSearchService { throw UnknownHostException("no internet") }
        assertTrue(offlineService.search("bengali") is MusicSearchUiState.Error)

        val blankService = AudiusMusicSearchService { ItunesHttpResponse(200, "") }
        assertTrue(blankService.search("bhojpuri") is MusicSearchUiState.Error)

        assertTrue(emptyService.search("   ") is MusicSearchUiState.Idle)
    }

    @Test
    fun creatorSearchMatchesUsernameAndDisplayNameAndPreservesAvatarUrl() {
        val profiles = listOf(
            ProfileRecord(
                id = "uid_k1",
                userId = "uid_k1",
                username = "karuna_das",
                displayName = "Karuna Das",
                bio = "Assamese creator",
                avatarUrl = "https://example.com/karuna.jpg",
                verified = true,
                videosCount = 4L,
            ),
            ProfileRecord(
                id = "uid_r2",
                userId = "uid_r2",
                username = "rohan_beats",
                displayName = "Rohan Mehta",
                avatarUrl = "https://example.com/rohan.jpg",
            ),
        )

        val byDisplay = SearchEngine.search(
            rawQuery = "Karuna",
            videos = emptyList(),
            profiles = profiles,
            filter = SearchFilter.CREATORS,
        )
        assertEquals(1, byDisplay.creators.size)
        assertEquals("karuna_das", byDisplay.creators.first().username)
        assertEquals("https://example.com/karuna.jpg", byDisplay.creators.first().avatarUrl)

        val byHandle = SearchEngine.search(
            rawQuery = "@rohan_beats",
            videos = emptyList(),
            profiles = profiles,
            filter = SearchFilter.CREATORS,
        )
        assertEquals(1, byHandle.creators.size)
        assertEquals("Rohan Mehta", byHandle.creators.first().displayName)
        assertEquals("https://example.com/rohan.jpg", byHandle.creators.first().avatarUrl)
    }

    @Test
    fun videoSearchMatchesCaptionWordsAndPreservesRealThumbnail() {
        val videos = listOf(
            VideoRecord(
                id = "vid_tea_1",
                userId = "uid_k1",
                creatorUsername = "karuna_das",
                creatorDisplayName = "Karuna Das",
                caption = "Morning tea garden walk in Jorhat",
                thumbnailUrl = "https://res.cloudinary.com/demo/image/upload/tea.jpg",
                languageCode = "as",
                status = "approved",
            ),
            VideoRecord(
                id = "vid_city_2",
                userId = "uid_r2",
                creatorUsername = "rohan_beats",
                creatorDisplayName = "Rohan Mehta",
                caption = "Mumbai nightlife drive",
                thumbnailUrl = "https://res.cloudinary.com/demo/image/upload/city.jpg",
                languageCode = "hi",
                status = "approved",
            ),
        )

        val res = SearchEngine.search(
            rawQuery = "tea garden",
            videos = videos,
            filter = SearchFilter.VIDEOS,
        )
        assertEquals(1, res.videos.size)
        assertEquals("vid_tea_1", res.videos.first().id)
        assertEquals("https://res.cloudinary.com/demo/image/upload/tea.jpg", res.videos.first().thumbnailUrl)
    }

    @Test
    fun onlineAudiusSongsAreNotDroppedWhenLanguageChipFilterIsActive() = runTest {
        val sampleJson = """
            {
              "data": [
                {
                  "id": "bhojpuri1",
                  "title": "Desi Beat",
                  "duration": 180,
                  "genre": "Electronic",
                  "is_streamable": true,
                  "user": { "name": "Patna Groove" }
                }
              ]
            }
        """.trimIndent()
        val tracks = AudiusMusicSearchService.parseResultsJson(
            jsonBody = sampleJson,
            languageCode = "bho",
            languageName = "Bhojpuri",
        )
        // Even if the query is "bhojpuri" or the track came from Audius with blank/generic languageCode,
        // SearchEngine must retain the server-matched online track under the active language filter chip.
        val resMusicTab = SearchEngine.search(
            rawQuery = "bhojpuri",
            videos = emptyList(),
            musicTracks = tracks,
            filter = SearchFilter.MUSIC,
            languageFilter = "bho",
        )
        assertEquals(1, resMusicTab.songs.size)
        assertEquals("audius_bhojpuri1", resMusicTab.songs.first().id)

        val resEmptyQueryLangChip = SearchEngine.search(
            rawQuery = "",
            videos = emptyList(),
            musicTracks = tracks,
            filter = SearchFilter.MUSIC,
            languageFilter = "bho",
        )
        assertEquals(1, resEmptyQueryLangChip.songs.size)
    }
}
