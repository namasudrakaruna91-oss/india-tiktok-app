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
 * Online-only song search client backed by the free Audius public REST API (no API key required):
 * - Search: https://api.audius.co/v1/tracks/search?query=QUERY&app_name=KABRAZO
 * - Stream: https://api.audius.co/v1/tracks/{trackId}/stream?app_name=KABRAZO
 *
 * Never returns offline songs or a local fallback catalog. Empty results and network errors
 * are represented separately via [MusicSearchUiState] so "not found" is only shown when Audius
 * returns HTTP 200 with zero matching tracks.
 */
class AudiusMusicSearchService(
    private val fetcher: suspend (url: String) -> ItunesHttpResponse = ::defaultFetch,
) {
    companion object {
        const val BASE_URL = "https://api.audius.co/v1"
        const val APP_NAME = "KABRAZO"
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 12_000

        fun buildSearchUrl(query: String): String {
            val encoded = URLEncoder.encode(query.trim(), Charsets.UTF_8.name())
            return "$BASE_URL/tracks/search?query=$encoded&app_name=$APP_NAME"
        }

        fun buildStreamUrl(trackId: String): String {
            val encodedId = URLEncoder.encode(trackId.trim(), Charsets.UTF_8.name())
            return "$BASE_URL/tracks/$encodedId/stream?app_name=$APP_NAME"
        }

        fun buildEffectiveQuery(rawQuery: String, languageName: String = ""): String {
            val cleanQuery = rawQuery.trim()
            val cleanLang = languageName.trim()
            return when {
                cleanQuery.isNotEmpty() && cleanLang.isNotEmpty() && !cleanQuery.contains(cleanLang, ignoreCase = true) ->
                    "$cleanQuery $cleanLang"
                cleanQuery.isNotEmpty() -> cleanQuery
                cleanLang.isNotEmpty() -> "$cleanLang song"
                else -> ""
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
         * Parses an Audius `/v1/tracks/search` JSON response into [MusicTrackRecord] objects
         * containing song title, singer, cover artwork URL, duration, and streamable audio URL.
         */
        fun parseResultsJson(
            jsonBody: String,
            languageCode: String = "",
            languageName: String = "",
        ): List<MusicTrackRecord> {
            val root = JSONObject(jsonBody)
            val dataArray = root.optJSONArray("data") ?: return emptyList()
            val tracks = ArrayList<MusicTrackRecord>(dataArray.length())
            val seenIds = HashSet<String>(dataArray.length())
            val cleanLangCode = languageCode.trim().takeIf { !it.equals("All", ignoreCase = true) }.orEmpty()
            val cleanLangName = languageName.trim().takeIf { !it.equals("All", ignoreCase = true) }.orEmpty()

            for (i in 0 until dataArray.length()) {
                val item = dataArray.optJSONObject(i) ?: continue
                if (item.has("is_streamable") && !item.isNull("is_streamable") && !item.optBoolean("is_streamable", true)) continue

                val rawId = optCleanString(item, "id")
                val title = optCleanString(item, "title")
                if (rawId.isEmpty() || title.isEmpty()) continue
                val trackId = "audius_$rawId"
                if (!seenIds.add(trackId)) continue

                val userObj = if (!item.isNull("user")) item.optJSONObject("user") else null
                val artistName = optCleanString(userObj, "name")
                    .ifBlank { optCleanString(userObj, "handle") }
                    .ifBlank { "Audius Artist" }

                val artworkObj = if (!item.isNull("artwork")) item.optJSONObject("artwork") else null
                val coverUrl = sequenceOf("480x480", "150x150", "1000x1000")
                    .mapNotNull { key -> optCleanString(artworkObj, key).takeIf { it.startsWith("https://", ignoreCase = true) } }
                    .firstOrNull()
                    .orEmpty()

                val durationSec = if (!item.isNull("duration")) item.optLong("duration", 0L).coerceAtLeast(0L) else 0L
                val genre = optCleanString(item, "genre").ifBlank { "Music" }
                val albumName = optCleanString(item, "album").ifBlank { optCleanString(item, "release_name") }
                val streamUrl = buildStreamUrl(rawId)
                val displayLang = if (cleanLangName.isNotEmpty()) "$cleanLangName · Audius" else "Audius Online"

                tracks.add(
                    MusicTrackRecord(
                        id = trackId,
                        title = title.take(120),
                        singer = artistName.take(100),
                        album = albumName.take(120),
                        languageCode = cleanLangCode,
                        languageName = displayLang,
                        category = genre.take(40),
                        durationSec = durationSec,
                        audioUrl = streamUrl,
                        coverUrl = coverUrl,
                        licenseNote = if (durationSec > 45L) "Full online song · Cut up to 2:00" else "Online stream · Audius",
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
        val displayQuery = rawQuery.trim().ifBlank {
            languageName.trim().takeIf { !it.equals("All", ignoreCase = true) }.orEmpty()
        }
        val effectiveQuery = buildEffectiveQuery(rawQuery, languageName)
        if (effectiveQuery.isEmpty()) return MusicSearchUiState.Idle

        val url = buildSearchUrl(effectiveQuery)
        return try {
            val response = fetcher(url)
            if (response.statusCode !in 200..299) {
                return MusicSearchUiState.Error(
                    query = displayQuery,
                    message = "Audius music search returned HTTP ${response.statusCode}. Please try again.",
                )
            }
            if (response.body.isBlank()) {
                return MusicSearchUiState.Error(
                    query = displayQuery,
                    message = "Audius returned an empty response. Check your connection and retry.",
                )
            }
            val parsed = parseResultsJson(
                jsonBody = response.body,
                languageCode = languageCode,
                languageName = languageName,
            )
            if (parsed.isEmpty()) {
                MusicSearchUiState.Empty(query = displayQuery)
            } else {
                MusicSearchUiState.Success(query = displayQuery, tracks = parsed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: UnknownHostException) {
            MusicSearchUiState.Error(
                query = displayQuery,
                message = "No internet connection. Online song search requires network access.",
            )
        } catch (_: SocketTimeoutException) {
            MusicSearchUiState.Error(
                query = displayQuery,
                message = "Audius song search timed out. Check your connection and tap Retry.",
            )
        } catch (io: IOException) {
            MusicSearchUiState.Error(
                query = displayQuery,
                message = "Network error while searching Audius: ${io.localizedMessage ?: "connection failed"}.",
            )
        } catch (t: Throwable) {
            MusicSearchUiState.Error(
                query = displayQuery,
                message = "Could not parse Audius results: ${t.localizedMessage ?: t::class.java.simpleName}.",
            )
        }
    }
}
