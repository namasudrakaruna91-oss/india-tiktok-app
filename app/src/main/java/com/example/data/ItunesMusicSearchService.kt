package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

/**
 * UI state for online iTunes Search API music search.
 * Empty results and network errors are represented separately so the UI only displays
 * "No results" after a successful HTTP 200 response with zero playable songs.
 */
sealed interface MusicSearchUiState {
    data object Idle : MusicSearchUiState
    data class Loading(val query: String) : MusicSearchUiState
    data class Success(val query: String, val tracks: List<MusicTrackRecord>) : MusicSearchUiState
    data class Empty(val query: String) : MusicSearchUiState
    data class Error(val query: String, val message: String) : MusicSearchUiState
}

data class ItunesHttpResponse(
    val statusCode: Int,
    val body: String,
)

/**
 * Online-only song search client backed by the free iTunes Search API:
 * https://itunes.apple.com/search?term=QUERY&media=music&entity=song&limit=25
 *
 * No offline song list or local fallback catalog is returned.
 */
class ItunesMusicSearchService(
    private val fetcher: suspend (url: String) -> ItunesHttpResponse = ::defaultFetch,
) {
    companion object {
        const val BASE_URL = "https://itunes.apple.com/search"
        const val DEFAULT_LIMIT = 25
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 10_000

        fun buildSearchUrl(query: String, limit: Int = DEFAULT_LIMIT): String {
            val encoded = URLEncoder.encode(query.trim(), Charsets.UTF_8.name())
            return "$BASE_URL?term=$encoded&media=music&entity=song&limit=$limit"
        }

        suspend fun defaultFetch(urlString: String): ItunesHttpResponse = withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val url = URL(urlString)
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "KABRAZO-Android/15")
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = if (stream != null) {
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
                } else {
                    ""
                }
                ItunesHttpResponse(statusCode = code, body = body)
            } finally {
                connection?.disconnect()
            }
        }

        /**
         * Parses an iTunes Search API JSON payload into [MusicTrackRecord] items containing
         * title, artist, cover image URL, and previewUrl. Never fabricates songs.
         */
        fun parseResultsJson(jsonBody: String): List<MusicTrackRecord> {
            val root = JSONObject(jsonBody)
            val results = root.optJSONArray("results") ?: return emptyList()
            val tracks = ArrayList<MusicTrackRecord>(results.length())
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val trackName = item.optString("trackName").trim()
                val artistName = item.optString("artistName").trim()
                val previewUrl = item.optString("previewUrl").trim()
                if (trackName.isEmpty() || artistName.isEmpty()) continue
                // Only keep songs with a valid HTTPS/HTTP streamable preview URL or displayable metadata.
                val rawTrackId = item.optLong("trackId", 0L)
                val trackId = if (rawTrackId > 0L) "itunes_$rawTrackId" else "itunes_${trackName.hashCode()}_${artistName.hashCode()}"
                val artworkUrl = item.optString("artworkUrl100").trim()
                val durationMs = item.optLong("trackTimeMillis", 0L).coerceAtLeast(0L)
                val genre = item.optString("primaryGenreName").trim().ifBlank { "Music" }
                tracks.add(
                    MusicTrackRecord(
                        id = trackId,
                        title = trackName.take(120),
                        singer = artistName.take(100),
                        languageCode = "",
                        languageName = "iTunes Online",
                        category = genre.take(40),
                        durationSec = if (durationMs > 0L) (durationMs / 1000L).coerceAtLeast(1L) else 30L,
                        audioUrl = previewUrl,
                        coverUrl = artworkUrl,
                        licenseNote = if (previewUrl.isNotBlank()) "Online 30s preview · iTunes" else "No preview audio",
                        copyrightConfirmed = true,
                        storageSynced = false,
                        active = true,
                    )
                )
            }
            return tracks
        }
    }

    suspend fun search(rawQuery: String): MusicSearchUiState {
        val cleanQuery = rawQuery.trim()
        if (cleanQuery.isEmpty()) return MusicSearchUiState.Idle
        val url = buildSearchUrl(cleanQuery, DEFAULT_LIMIT)
        return try {
            val response = fetcher(url)
            if (response.statusCode !in 200..299) {
                return MusicSearchUiState.Error(
                    query = cleanQuery,
                    message = "Music search server returned HTTP ${response.statusCode}. Please try again.",
                )
            }
            if (response.body.isBlank()) {
                return MusicSearchUiState.Error(
                    query = cleanQuery,
                    message = "Music search returned an empty response body. Check your connection and retry.",
                )
            }
            val parsed = parseResultsJson(response.body)
            if (parsed.isEmpty()) {
                MusicSearchUiState.Empty(query = cleanQuery)
            } else {
                MusicSearchUiState.Success(query = cleanQuery, tracks = parsed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: UnknownHostException) {
            MusicSearchUiState.Error(
                query = cleanQuery,
                message = "No internet connection. Online music search requires network access.",
            )
        } catch (_: SocketTimeoutException) {
            MusicSearchUiState.Error(
                query = cleanQuery,
                message = "Music search timed out. Check your internet connection and tap Retry.",
            )
        } catch (io: IOException) {
            MusicSearchUiState.Error(
                query = cleanQuery,
                message = "Network error while searching music: ${io.localizedMessage ?: "connection failed"}.",
            )
        } catch (t: Throwable) {
            MusicSearchUiState.Error(
                query = cleanQuery,
                message = "Could not parse music search results: ${t.localizedMessage ?: t::class.java.simpleName}.",
            )
        }
    }
}
