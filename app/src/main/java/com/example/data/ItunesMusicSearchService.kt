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
        const val DEFAULT_COUNTRY = "IN"
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 10_000

        private val artworkSizeRegex = Regex("""/(\d+)x(\d+)(bb)?(\.[a-zA-Z0-9]+)(\?.*)?$""")

        fun buildSearchUrl(
            query: String,
            limit: Int = DEFAULT_LIMIT,
            country: String = DEFAULT_COUNTRY,
        ): String {
            val encoded = URLEncoder.encode(query.trim(), Charsets.UTF_8.name())
            val safeCountry = country.trim().ifBlank { DEFAULT_COUNTRY }.uppercase()
            return "$BASE_URL?term=$encoded&media=music&entity=song&limit=$limit&country=$safeCountry"
        }

        fun upgradeArtworkUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return ""
            val httpsUrl = if (trimmed.startsWith("http://", ignoreCase = true)) {
                "https://" + trimmed.substring(7)
            } else {
                trimmed
            }
            if (!httpsUrl.startsWith("https://", ignoreCase = true)) return ""
            return when {
                artworkSizeRegex.containsMatchIn(httpsUrl) ->
                    httpsUrl.replace(artworkSizeRegex) { m ->
                        val suffix = m.groupValues[3]
                        val ext = m.groupValues[4]
                        val query = m.groupValues[5]
                        "/600x600$suffix$ext$query"
                    }
                httpsUrl.contains("100x100") -> httpsUrl.replace("100x100", "600x600")
                else -> httpsUrl
            }
        }

        private fun optCleanString(obj: JSONObject?, key: String): String {
            if (obj == null || !obj.has(key) || obj.isNull(key)) return ""
            return obj.optString(key, "").trim()
        }

        suspend fun defaultFetch(urlString: String): ItunesHttpResponse = withContext(Dispatchers.IO) {
            var currentUrl = urlString.trim()
            if (currentUrl.isEmpty()) return@withContext ItunesHttpResponse(statusCode = 400, body = "")
            var redirects = 0
            while (redirects < 4) {
                var connection: HttpURLConnection? = null
                try {
                    val conn = URL(currentUrl).openConnection() as? HttpURLConnection
                        ?: return@withContext ItunesHttpResponse(statusCode = 502, body = "")
                    connection = conn.apply {
                        requestMethod = "GET"
                        instanceFollowRedirects = true
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = READ_TIMEOUT_MS
                        setRequestProperty("Accept", "application/json")
                        setRequestProperty("User-Agent", "KABRAZO-Android")
                    }
                    val code = connection.responseCode
                    if (code in listOf(301, 302, 303, 307, 308)) {
                        val location = connection.getHeaderField("Location").orEmpty().trim()
                        if (location.startsWith("https://", ignoreCase = true)) {
                            currentUrl = location
                            redirects++
                            continue
                        }
                    }
                    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                    val body = if (stream != null) {
                        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
                    } else {
                        ""
                    }
                    return@withContext ItunesHttpResponse(statusCode = code, body = body)
                } finally {
                    runCatching { connection?.disconnect() }
                }
            }
            ItunesHttpResponse(statusCode = 502, body = "")
        }

        /**
         * Parses an iTunes Search API JSON payload into [MusicTrackRecord] items containing
         * title, artist, 600x600 cover artwork URL, 30s previewUrl, and duration. Never fabricates songs.
         */
        fun parseResultsJson(
            jsonBody: String,
            languageCode: String = "",
            languageName: String = "",
        ): List<MusicTrackRecord> {
            val root = JSONObject(jsonBody)
            val results = root.optJSONArray("results") ?: return emptyList()
            val tracks = ArrayList<MusicTrackRecord>(results.length())
            val seenIds = HashSet<String>(results.length())
            val cleanLangCode = languageCode.trim().takeIf { !it.equals("All", ignoreCase = true) }.orEmpty()
            val cleanLangName = languageName.trim().takeIf { !it.equals("All", ignoreCase = true) }.orEmpty()
            val displayLang = if (cleanLangName.isNotEmpty()) "$cleanLangName · iTunes" else "iTunes Online"

            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val trackName = optCleanString(item, "trackName")
                val artistName = optCleanString(item, "artistName")
                val rawPreviewUrl = optCleanString(item, "previewUrl")
                val previewUrl = if (rawPreviewUrl.startsWith("http://", ignoreCase = true)) {
                    "https://" + rawPreviewUrl.substring(7)
                } else {
                    rawPreviewUrl
                }
                if (trackName.isEmpty() || artistName.isEmpty()) continue
                if (!previewUrl.startsWith("https://", ignoreCase = true)) continue

                val rawTrackId = if (!item.isNull("trackId")) item.optLong("trackId", 0L) else 0L
                val trackId = if (rawTrackId > 0L) "itunes_$rawTrackId" else "itunes_${trackName.hashCode()}_${artistName.hashCode()}"
                if (!seenIds.add(trackId)) continue

                val artworkUrl = upgradeArtworkUrl(optCleanString(item, "artworkUrl100"))
                val albumName = optCleanString(item, "collectionName")
                val durationMs = if (!item.isNull("trackTimeMillis")) item.optLong("trackTimeMillis", 0L).coerceAtLeast(0L) else 0L
                val genre = optCleanString(item, "primaryGenreName").ifBlank { "Music" }
                tracks.add(
                    MusicTrackRecord(
                        id = trackId,
                        title = trackName.take(120),
                        singer = artistName.take(100),
                        album = albumName.take(120),
                        languageCode = cleanLangCode,
                        languageName = displayLang,
                        category = genre.take(40),
                        durationSec = if (durationMs > 0L) (durationMs / 1000L).coerceAtLeast(1L) else 30L,
                        audioUrl = previewUrl,
                        coverUrl = artworkUrl,
                        licenseNote = "Online 30s preview · iTunes",
                        copyrightConfirmed = true,
                        storageSynced = false,
                        active = true,
                    )
                )
            }
            return tracks
        }
    }

    suspend fun search(
        rawQuery: String,
        languageCode: String = "",
        languageName: String = "",
    ): MusicSearchUiState {
        val cleanQuery = rawQuery.trim()
        if (cleanQuery.isEmpty()) return MusicSearchUiState.Idle
        val url = buildSearchUrl(cleanQuery, DEFAULT_LIMIT, DEFAULT_COUNTRY)
        return try {
            val response = fetcher(url)
            if (response.statusCode !in 200..299) {
                return MusicSearchUiState.Error(
                    query = cleanQuery,
                    message = "iTunes music search returned HTTP ${response.statusCode}. Please try again.",
                )
            }
            if (response.body.isBlank()) {
                return MusicSearchUiState.Error(
                    query = cleanQuery,
                    message = "iTunes returned an empty response. Check your connection and retry.",
                )
            }
            val parsed = parseResultsJson(
                jsonBody = response.body,
                languageCode = languageCode,
                languageName = languageName,
            )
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
                message = "iTunes music search timed out. Check your internet connection and tap Retry.",
            )
        } catch (io: IOException) {
            MusicSearchUiState.Error(
                query = cleanQuery,
                message = "Network error while searching iTunes: ${io.localizedMessage ?: "connection failed"}.",
            )
        } catch (t: Throwable) {
            MusicSearchUiState.Error(
                query = cleanQuery,
                message = "Could not parse iTunes results: ${t.localizedMessage ?: t::class.java.simpleName}.",
            )
        }
    }
}
