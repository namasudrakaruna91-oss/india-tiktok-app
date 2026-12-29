package com.example

import com.example.data.AudiusMusicSearchService
import com.example.data.ItunesHttpResponse
import com.example.data.ItunesMusicSearchService
import com.example.data.MusicSearchUiState
import com.example.data.MusicTrackRecord
import com.example.data.OnlineMusicSearchCoordinator
import com.example.ui.util.SearchEngine
import com.example.ui.util.SearchFilter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ItunesAndMergedMusicSearchTest {

    @Test
    fun itunesBuildsIndiaSearchUrlWithExpectedParameters() {
        val url = ItunesMusicSearchService.buildSearchUrl("Bollywood Hindi hits")
        assertEquals(
            "https://itunes.apple.com/search?term=Bollywood+Hindi+hits&media=music&entity=song&limit=25&country=IN",
            url,
        )
    }

    @Test
    fun itunesUpgradesArtworkUrlTo600AndHttps() {
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/Music126/v4/ab/cd/ef/source/600x600bb.jpg",
            ItunesMusicSearchService.upgradeArtworkUrl(
                "http://is1-ssl.mzstatic.com/image/thumb/Music126/v4/ab/cd/ef/source/100x100bb.jpg",
            ),
        )
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/Music/source/600x600bb.png?v=1",
            ItunesMusicSearchService.upgradeArtworkUrl(
                "https://is1-ssl.mzstatic.com/image/thumb/Music/source/100x100bb.png?v=1",
            ),
        )
        assertEquals("", ItunesMusicSearchService.upgradeArtworkUrl("ftp://invalid.example/art.jpg"))
        assertEquals("", ItunesMusicSearchService.upgradeArtworkUrl("   "))
    }

    @Test
    fun itunesParsesTrackFieldsSkipsMissingPreviewAndHandlesNullsAndDuplicates() {
        val json = """
            {
              "resultCount": 4,
              "results": [
                {
                  "trackId": 1001,
                  "trackName": "Kesariya",
                  "artistName": "Arijit Singh",
                  "artworkUrl100": "https://is1-ssl.mzstatic.com/image/thumb/source/100x100bb.jpg",
                  "previewUrl": "http://audio-ssl.itunes.apple.com/preview/kesariya.m4a",
                  "trackTimeMillis": 268000,
                  "primaryGenreName": "Bollywood"
                },
                {
                  "trackId": 1001,
                  "trackName": "Kesariya Duplicate",
                  "artistName": "Arijit Singh",
                  "previewUrl": "https://audio-ssl.itunes.apple.com/preview/kesariya2.m4a",
                  "trackTimeMillis": 268000
                },
                {
                  "trackId": 1002,
                  "trackName": "No Preview Song",
                  "artistName": "Unknown",
                  "previewUrl": null,
                  "trackTimeMillis": 200000
                },
                {
                  "trackId": 1003,
                  "trackName": "Mayabini",
                  "artistName": "Zubeen Garg",
                  "artworkUrl100": null,
                  "previewUrl": "https://audio-ssl.itunes.apple.com/preview/mayabini.m4a",
                  "trackTimeMillis": null,
                  "primaryGenreName": null
                }
              ]
            }
        """.trimIndent()

        val tracks = ItunesMusicSearchService.parseResultsJson(
            jsonBody = json,
            languageCode = "hi",
            languageName = "Hindi",
        )
        assertEquals(2, tracks.size)

        val first = tracks[0]
        assertEquals("itunes_1001", first.id)
        assertEquals("Kesariya", first.title)
        assertEquals("Arijit Singh", first.singer)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/source/600x600bb.jpg", first.coverUrl)
        assertEquals("https://audio-ssl.itunes.apple.com/preview/kesariya.m4a", first.audioUrl)
        assertEquals(268L, first.durationSec)
        assertEquals("hi", first.languageCode)
        assertTrue(first.languageName.contains("Hindi"))
        assertTrue(first.languageName.contains("iTunes"))

        val second = tracks[1]
        assertEquals("itunes_1003", second.id)
        assertEquals("", second.coverUrl)
        assertEquals(120L, second.durationSec)
        assertEquals("Music", second.category)
    }

    @Test
    fun languageChipsUseExactRealSearchQueriesAndTrendingHindiDefault() {
        assertEquals("Bollywood Hindi", OnlineMusicSearchCoordinator.DEFAULT_TRENDING_QUERY)
        assertEquals("hi", OnlineMusicSearchCoordinator.DEFAULT_TRENDING_LANG_CODE)
        assertEquals("Hindi", OnlineMusicSearchCoordinator.DEFAULT_TRENDING_LANG_NAME)

        val byLabel = OnlineMusicSearchCoordinator.languageChips.associateBy { it.label }
        assertEquals(
            listOf("Bollywood Hindi", "Arijit Singh", "Hindi hits", "Hindi"),
            byLabel["Hindi"]?.fallbackQueries,
        )
        assertEquals(
            listOf("Zubeen Garg", "Bihu", "Assamese", "Papon Assamese"),
            byLabel["Assamese"]?.fallbackQueries,
        )
        assertEquals(
            listOf("Bengali", "Bengali hits", "Arijit Singh Bengali", "Rabindra Sangeet"),
            byLabel["Bengali"]?.fallbackQueries,
        )
        assertEquals(
            listOf("Bhojpuri", "Pawan Singh", "Khesari Lal", "Bhojpuri hits"),
            byLabel["Bhojpuri"]?.fallbackQueries,
        )
        assertEquals(
            listOf("Punjabi", "Diljit Dosanjh", "Sidhu Moose Wala", "Punjabi hits"),
            byLabel["Punjabi"]?.fallbackQueries,
        )
        assertEquals(
            listOf("Tamil", "Anirudh Tamil", "A R Rahman Tamil", "Tamil hits"),
            byLabel["Tamil"]?.fallbackQueries,
        )
        assertEquals(
            listOf("Telugu", "Devi Sri Prasad", "Telugu hits", "Tollywood"),
            byLabel["Telugu"]?.fallbackQueries,
        )

        // Every language chip should have multiple fallback queries so none show empty unnecessarily.
        OnlineMusicSearchCoordinator.languageChips.forEach { chip ->
            assertTrue("Chip ${chip.label} should have fallback queries", chip.fallbackQueries.size >= 3)
        }

        assertEquals(
            listOf("Zubeen Garg", "Bihu", "Assamese", "Papon Assamese"),
            OnlineMusicSearchCoordinator.resolveLanguageFallbackQueries("as", "Assamese"),
        )
        assertEquals(
            "Zubeen Garg",
            OnlineMusicSearchCoordinator.resolveLanguageSearchQuery("as", "Assamese"),
        )
    }

    @Test
    fun assameseFallbackQueriesMergeDeduplicateAndSurvivePartialFailures() = runTest {
        val requestedUrls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val coordinator = OnlineMusicSearchCoordinator(
            itunesService = ItunesMusicSearchService { url ->
                requestedUrls.add(url)
                when {
                    url.contains("Zubeen+Garg") -> ItunesHttpResponse(
                        200,
                        """
                        {
                          "results": [
                            {
                              "trackId": 901,
                              "trackName": "Mayabini",
                              "artistName": "Zubeen Garg",
                              "previewUrl": "https://audio-ssl.itunes.apple.com/901.m4a",
                              "trackTimeMillis": 250000
                            }
                          ]
                        }
                        """.trimIndent(),
                    )
                    url.contains("Bihu") -> ItunesHttpResponse(
                        200,
                        """
                        {
                          "results": [
                            {
                              "trackId": 901,
                              "trackName": "Mayabini",
                              "artistName": "Zubeen Garg",
                              "previewUrl": "https://audio-ssl.itunes.apple.com/901.m4a",
                              "trackTimeMillis": 250000
                            },
                            {
                              "trackId": 902,
                              "trackName": "Bihu Dhol",
                              "artistName": "Assam Folk",
                              "previewUrl": "https://audio-ssl.itunes.apple.com/902.m4a",
                              "trackTimeMillis": 195000
                            }
                          ]
                        }
                        """.trimIndent(),
                    )
                    url.contains("Assamese") && !url.contains("Papon") -> throw SocketTimeoutException("timeout")
                    else -> ItunesHttpResponse(200, """{"results":[]}""")
                }
            },
            audiusService = AudiusMusicSearchService {
                ItunesHttpResponse(200, """{"data":[]}""")
            },
        )

        val state = coordinator.search(
            rawQuery = "",
            languageCode = "as",
            languageName = "Assamese",
            useLanguageFallbacks = true,
        )
        assertTrue(state is MusicSearchUiState.Success)
        val success = state as MusicSearchUiState.Success
        assertEquals("Assamese", success.query)
        assertEquals(listOf("itunes_901", "itunes_902"), success.tracks.map { it.id })
        assertTrue(requestedUrls.any { it.contains("term=Zubeen+Garg") })
        assertTrue(requestedUrls.any { it.contains("term=Bihu") })
        assertTrue(requestedUrls.any { it.contains("term=Assamese") })
        assertTrue(requestedUrls.any { it.contains("term=Papon+Assamese") })
    }

    @Test
    fun manualArtistSearchSendsExactTypedQueryDirectly() = runTest {
        val requestedUrls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val coordinator = OnlineMusicSearchCoordinator(
            itunesService = ItunesMusicSearchService { url ->
                requestedUrls.add(url)
                ItunesHttpResponse(
                    200,
                    """
                    {
                      "results": [
                        {
                          "trackId": 999,
                          "trackName": "Ya Ali",
                          "artistName": "Zubeen Garg",
                          "previewUrl": "https://audio-ssl.itunes.apple.com/999.m4a",
                          "trackTimeMillis": 280000
                        }
                      ]
                    }
                    """.trimIndent(),
                )
            },
            audiusService = AudiusMusicSearchService { ItunesHttpResponse(200, """{"data":[]}""") },
        )

        val state = coordinator.search(rawQuery = "Zubeen Garg")
        assertTrue(state is MusicSearchUiState.Success)
        assertEquals(1, requestedUrls.size)
        assertTrue(requestedUrls.first().contains("term=Zubeen+Garg"))
        assertEquals("Zubeen Garg", (state as MusicSearchUiState.Success).query)
    }

    @Test
    fun mergeTracksPlacesItunesFirstAndDeduplicates() {
        val itunes = listOf(
            MusicTrackRecord(id = "itunes_1", title = "Tum Hi Ho", singer = "Arijit Singh", audioUrl = "https://itunes/1.m4a"),
            MusicTrackRecord(id = "itunes_2", title = "Mayabini", singer = "Zubeen Garg", audioUrl = "https://itunes/2.m4a"),
        )
        val audius = listOf(
            MusicTrackRecord(id = "audius_1", title = "tum hi ho ", singer = " arijit singh", audioUrl = "https://audius/1"),
            MusicTrackRecord(id = "audius_2", title = "Bihu Fusion", singer = "Assam Indie", audioUrl = "https://audius/2"),
        )

        val merged = OnlineMusicSearchCoordinator.mergeTracks(itunes, audius)
        assertEquals(listOf("itunes_1", "itunes_2", "audius_2"), merged.map { it.id })
    }

    @Test
    fun coordinatorMergesSourcesAndHandlesFailuresGracefully() = runTest {
        val itunesJson = """
            {
              "results": [
                {
                  "trackId": 501,
                  "trackName": "Chaiyya Chaiyya",
                  "artistName": "Sukhwinder Singh",
                  "artworkUrl100": "https://is1-ssl.mzstatic.com/100x100bb.jpg",
                  "previewUrl": "https://audio-ssl.itunes.apple.com/501.m4a",
                  "trackTimeMillis": 210000
                }
              ]
            }
        """.trimIndent()
        val audiusJson = """
            {
              "data": [
                {
                  "id": "aud_9",
                  "title": "Indie Dhol Beat",
                  "duration": 180,
                  "is_streamable": true,
                  "user": { "name": "Mumbai Beats" }
                }
              ]
            }
        """.trimIndent()

        // Both succeed -> full-length Audius first, short iTunes preview second
        val bothOk = OnlineMusicSearchCoordinator(
            itunesService = ItunesMusicSearchService { ItunesHttpResponse(200, itunesJson) },
            audiusService = AudiusMusicSearchService { ItunesHttpResponse(200, audiusJson) },
        )
        val mergedState = bothOk.search("chaiyya", "hi", "Hindi")
        assertTrue(mergedState is MusicSearchUiState.Success)
        assertEquals(
            listOf("audius_aud_9", "itunes_501"),
            (mergedState as MusicSearchUiState.Success).tracks.map { it.id },
        )

        // iTunes succeeds, Audius fails -> still Success
        val itunesOnly = OnlineMusicSearchCoordinator(
            itunesService = ItunesMusicSearchService { ItunesHttpResponse(200, itunesJson) },
            audiusService = AudiusMusicSearchService { throw SocketTimeoutException("audius timeout") },
        )
        val itunesOnlyState = itunesOnly.search("chaiyya")
        assertTrue(itunesOnlyState is MusicSearchUiState.Success)
        assertEquals(listOf("itunes_501"), (itunesOnlyState as MusicSearchUiState.Success).tracks.map { it.id })

        // iTunes fails, Audius succeeds -> still Success
        val audiusOnly = OnlineMusicSearchCoordinator(
            itunesService = ItunesMusicSearchService { throw UnknownHostException("itunes blocked") },
            audiusService = AudiusMusicSearchService { ItunesHttpResponse(200, audiusJson) },
        )
        val audiusOnlyState = audiusOnly.search("dhol")
        assertTrue(audiusOnlyState is MusicSearchUiState.Success)
        assertEquals(listOf("audius_aud_9"), (audiusOnlyState as MusicSearchUiState.Success).tracks.map { it.id })

        // Both fail -> Error, never throws
        val bothFail = OnlineMusicSearchCoordinator(
            itunesService = ItunesMusicSearchService { throw UnknownHostException("no network") },
            audiusService = AudiusMusicSearchService { ItunesHttpResponse(503, "down") },
        )
        assertTrue(bothFail.search("hindi") is MusicSearchUiState.Error)

        // One empty + one error -> Error (do not claim "No results")
        val partialError = OnlineMusicSearchCoordinator(
            itunesService = ItunesMusicSearchService { ItunesHttpResponse(200, """{"results":[]}""") },
            audiusService = AudiusMusicSearchService { throw SocketTimeoutException("timeout") },
        )
        assertTrue(partialError.search("rare") is MusicSearchUiState.Error)

        // Both HTTP 200 empty -> Empty
        val bothEmpty = OnlineMusicSearchCoordinator(
            itunesService = ItunesMusicSearchService { ItunesHttpResponse(200, """{"results":[]}""") },
            audiusService = AudiusMusicSearchService { ItunesHttpResponse(200, """{"data":[]}""") },
        )
        assertTrue(bothEmpty.search("zzznomatch") is MusicSearchUiState.Empty)
    }

    @Test
    fun searchEngineRetainsItunesTracksUnderActiveLanguageChip() {
        val tracks = ItunesMusicSearchService.parseResultsJson(
            jsonBody = """
                {
                  "results": [
                    {
                      "trackId": 777,
                      "trackName": "Lagaan Vibe",
                      "artistName": "A. R. Rahman",
                      "artworkUrl100": "https://is1-ssl.mzstatic.com/100x100bb.jpg",
                      "previewUrl": "https://audio-ssl.itunes.apple.com/777.m4a",
                      "trackTimeMillis": 240000
                    }
                  ]
                }
            """.trimIndent(),
            languageCode = "hi",
            languageName = "Hindi",
        )
        val res = SearchEngine.search(
            rawQuery = "",
            videos = emptyList(),
            musicTracks = tracks,
            filter = SearchFilter.MUSIC,
            languageFilter = "hi",
        )
        assertEquals(1, res.songs.size)
        assertEquals("itunes_777", res.songs.first().id)
    }
}
