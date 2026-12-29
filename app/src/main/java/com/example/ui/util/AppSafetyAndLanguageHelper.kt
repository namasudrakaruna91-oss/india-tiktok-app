package com.example.ui.util

import com.example.data.LanguageRecord
import com.example.data.MusicTrackRecord
import com.example.data.SeedCatalog
import com.example.data.VideoRecord
import java.text.Normalizer

/**
 * Pure Kotlin helper for:
 * 1) Strict adult / explicit sexual content safety filtering across search, trending, and recommendations.
 * 2) Matching across all 41 supported languages (English name, code, native script, Romanized aliases).
 * 3) Partial spelling, case-insensitive, diacritic-stripped, and lightweight fuzzy matching.
 */
object AppSafetyAndLanguageHelper {

    const val SAFETY_BLOCK_MESSAGE =
        "Explicit or adult content is not allowed on KABRAZO. Please search for safe, creator-friendly videos, music, or hashtags."

    // Unmistakable explicit sexual / adult terms (English + common Romanized Hindi/Assamese/Bengali).
    // Checked with word boundaries for short terms to avoid false positives (e.g., "assam", "class", "pass").
    private val EXPLICIT_EXACT_WORDS: Set<String> = setOf(
        "porn", "porno", "pornhub", "xvideos", "xnxx", "xxx", "xxxx",
        "sex", "sexy", "sexx", "nude", "nudes", "nudity", "naked",
        "nsfw", "hentai", "boob", "boobs", "tits", "titties", "pussy",
        "dick", "cock", "penis", "vagina", "blowjob", "handjob",
        "cumshot", "orgasm", "anal", "dildo", "erotic", "erotica",
        "fuck", "fucking", "milf", "bdsm", "fetish", "stripper",
        "camgirl", "onlyfans", "chudai", "chut", "lund", "bhosda",
        "bhosdi", "randi", "gand", "gaand", "ashleel", "ashlil",
        "nanga", "nangi", "nangaa", "khulla", "jism", "kamuk",
        "chudna", "chud", "sexvideo", "hotvideo", "bluefilm", "bfvideo",
        "18plus", "18+", "adultonly", "adultvideo", "desisex", "bhabhisex",
    )

    // Multi-character unmistakable substrings that shouldn't appear inside safe Indian words.
    private val EXPLICIT_SUBSTRINGS: List<String> = listOf(
        "pornhub", "xvideos", "xnxx", "onlyfans", "bluefilm", "sexvideo",
        "nudevideo", "blowjob", "handjob", "cumshot", "chudai", "ashleel",
        "ashlil", "hardcoresex", "adultcontent", "explicitsex", "bhabhisex",
        "desisex", "xxxvideo", "hotnude", "nangi",
    )

    // Romanized aliases & native-script search hints for India's 41 documented languages
    private val LANGUAGE_ALIASES: Map<String, List<String>> = mapOf(
        "en-IN" to listOf("english", "angrezi", "inglish", "eng", "india english", "in"),
        "hi" to listOf("hindi", "hind", "हिंदी", "हिन्दी", "hindustani", "bollywood"),
        "bn" to listOf("bengali", "bangla", "bangali", "বাংলা", "kolkata"),
        "te" to listOf("telugu", "telgu", "తెలుగు", "tollywood"),
        "mr" to listOf("marathi", "marati", "मराठी", "maharashtra"),
        "ta" to listOf("tamil", "tamizh", "தமிழ்", "kollywood"),
        "ur" to listOf("urdu", "ardoo", "اردو", "shayari", "ghazal"),
        "gu" to listOf("gujarati", "gujrati", "ગુજરાતી", "garba"),
        "kn" to listOf("kannada", "kanada", "ಕನ್ನಡ", "sandalwood"),
        "ml" to listOf("malayalam", "malayali", "മലയാളം", "mollywood"),
        "or" to listOf("odia", "oriya", "ଓଡ଼ିଆ", "odisha"),
        "pa" to listOf("punjabi", "panjabi", "ਪੰਜਾਬੀ", "bhangra"),
        "as" to listOf("assamese", "axomiya", "axomia", "asomiya", "asamiya", "অসমীয়া", "assam", "bihu"),
        "mai" to listOf("maithili", "methili", "मैथिली", "mithila"),
        "sat" to listOf("santali", "santhali", "ᱥᱟᱱᱛᱟᱲᱤ"),
        "ks" to listOf("kashmiri", "kashmir", "koshur", "कॉशुर", "کٲشُر"),
        "ne" to listOf("nepali", "gorkhali", "नेपाली"),
        "kok" to listOf("konkani", "konkni", "कोंकणी", "goa"),
        "sd" to listOf("sindhi", "सिन्धी", "سنڌي"),
        "doi" to listOf("dogri", "डोगरी", "jammu"),
        "mni" to listOf("manipuri", "meitei", "meetei", "ꯃꯩꯇꯩꯂꯣꯟ", "manipur"),
        "brx" to listOf("bodo", "boro", "बड़ो", "bodoland"),
        "sa" to listOf("sanskrit", "sanskritam", "संस्कृतम्", "shloka"),
        "bho" to listOf("bhojpuri", "bhojpur", "भोजपुरी"),
        "raj" to listOf("rajasthani", "marwari", "राजस्थानी", "rajasthan"),
        "hne" to listOf("chhattisgarhi", "cg", "छत्तीसगढ़ी"),
        "mag" to listOf("magahi", "magadhi", "मगही"),
        "awa" to listOf("awadhi", "avadhi", "अवधी"),
        "bgc" to listOf("haryanvi", "haryanavi", "हरियाणवी", "haryana"),
        "tcy" to listOf("tulu", "ತುಳು", "tuluva"),
        "en-US" to listOf("english us", "american english", "us english"),
        "en-GB" to listOf("english uk", "british english", "uk english"),
        "es" to listOf("spanish", "espanol", "español"),
        "fr" to listOf("french", "francais", "français"),
        "de" to listOf("german", "deutsch"),
        "pt" to listOf("portuguese", "portugues", "português"),
        "ar" to listOf("arabic", "arabi", "العربية"),
        "id" to listOf("indonesian", "bahasa", "bahasa indonesia"),
        "ja" to listOf("japanese", "nihongo", "日本語"),
        "ko" to listOf("korean", "hangul", "한국어", "kpop"),
        "zh" to listOf("chinese", "mandarin", "中文"),
    )

    // Common Romanized musical/content keywords so English-letter queries find Hindi/Assamese/Bengali tracks
    private val ROMANIZED_SYNONYMS: Map<String, List<String>> = mapOf(
        "gaana" to listOf("song", "music", "track", "geet"),
        "gana" to listOf("song", "music", "track", "geet"),
        "gaan" to listOf("song", "music", "bihu", "track"),
        "geet" to listOf("song", "music", "folk", "bhajan"),
        "sangeet" to listOf("music", "song", "raga", "classical"),
        "bihu" to listOf("assamese", "as", "folk"),
        "axomiya" to listOf("assamese", "as"),
        "asomiya" to listOf("assamese", "as"),
        "axomia" to listOf("assamese", "as"),
        "bangla" to listOf("bengali", "bn"),
        "panjabi" to listOf("punjabi", "pa"),
        "oriya" to listOf("odia", "or"),
        "baarish" to listOf("monsoon", "rain"),
        "barish" to listOf("monsoon", "rain"),
        "barsaat" to listOf("monsoon", "rain"),
        "subah" to listOf("dawn", "morning"),
        "raat" to listOf("night", "nights", "midnight"),
        "dhol" to listOf("pulse", "beat", "bhangra", "punjab", "bihu"),
        "naach" to listOf("dance", "choreography"),
        "nach" to listOf("dance", "choreography"),
        "nritya" to listOf("dance", "classical"),
        "guitar" to listOf("acoustic", "indie", "music"),
        "dosti" to listOf("friends", "friendship"),
        "vyayam" to listOf("fitness", "workout"),
    )

    private val ADULT_REPORT_KEYWORDS: List<String> = listOf(
        "sexual", "explicit", "adult", "nudity", "nude", "porn", "nsfw",
        "vulgar", "obscene", "18+", "ashleel", "ashlil", "erotic", "harassment",
    )

    fun foldText(raw: String): String {
        val lower = raw.trim().lowercase()
        val decomposed = Normalizer.normalize(lower, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("\\s+"), " ")
    }

    fun isExplicitSexualText(raw: String): Boolean {
        val folded = foldText(raw)
        if (folded.isBlank()) return false
        val compact = folded.replace(Regex("[^a-z0-9+]"), "")
        if (EXPLICIT_SUBSTRINGS.any { compact.contains(it) }) return true
        val words = folded
            .split(Regex("[^a-z0-9+]+"))
            .filter { it.isNotEmpty() }
        return words.any { it in EXPLICIT_EXACT_WORDS }
    }

    fun isExplicitSexualQuery(rawQuery: String): Boolean = isExplicitSexualText(rawQuery)

    fun isReportAdultOrSexual(reason: String): Boolean {
        val folded = foldText(reason)
        return ADULT_REPORT_KEYWORDS.any { folded.contains(it) }
    }

    fun isVideoSafeForDiscovery(
        video: VideoRecord,
        flaggedAdultVideoIds: Set<String> = emptySet(),
    ): Boolean {
        if (video.id.isNotBlank() && video.id in flaggedAdultVideoIds) return false
        if (video.copyrightStatus == "under_review" || video.copyrightStatus == "blocked") return false
        if (isExplicitSexualText(video.caption)) return false
        if (isExplicitSexualText(video.category)) return false
        if (isExplicitSexualText(video.songTitle)) return false
        if (video.hashtags.any { isExplicitSexualText(it) }) return false
        return true
    }

    fun languageSearchBlob(languageCode: String, languageName: String = ""): String {
        val lang = SeedCatalog.defaultLanguages.firstOrNull {
            it.code.equals(languageCode, ignoreCase = true) ||
                it.name.equals(languageCode, ignoreCase = true) ||
                (languageName.isNotBlank() && it.name.equals(languageName, ignoreCase = true))
        }
        val code = (lang?.code ?: languageCode).lowercase()
        val aliases = LANGUAGE_ALIASES[lang?.code] ?: LANGUAGE_ALIASES.entries
            .firstOrNull { it.key.equals(code, ignoreCase = true) }?.value.orEmpty()
        return buildString {
            append(languageCode)
            append(' ')
            append(languageName)
            if (lang != null) {
                append(' ')
                append(lang.code)
                append(' ')
                append(lang.name)
                append(' ')
                append(lang.nativeName)
            }
            if (aliases.isNotEmpty()) {
                append(' ')
                append(aliases.joinToString(" "))
            }
        }.let(::foldText)
    }

    fun matchesLanguageFilter(
        languageCode: String,
        languageName: String,
        filterCode: String,
    ): Boolean {
        if (filterCode.isBlank() || filterCode.equals("All", ignoreCase = true)) return true
        val normFilter = foldText(filterCode)
        val normCode = foldText(languageCode)
        val normName = foldText(languageName)
        if (normCode == normFilter || normName == normFilter) return true
        val lang = SeedCatalog.defaultLanguages.firstOrNull {
            it.code.equals(filterCode, ignoreCase = true) ||
                it.name.equals(filterCode, ignoreCase = true)
        }
        if (lang != null) {
            if (languageCode.equals(lang.code, ignoreCase = true)) return true
            if (languageName.equals(lang.name, ignoreCase = true)) return true
            if (languageName.equals(lang.nativeName, ignoreCase = true)) return true
        }
        return false
    }

    fun expandToken(rawToken: String): List<String> {
        val clean = foldText(rawToken).trimStart('@', '#')
        if (clean.isEmpty()) return emptyList()
        val extra = ROMANIZED_SYNONYMS[clean].orEmpty()
        return (listOf(clean) + extra).distinct()
    }

    /**
     * Checks whether [foldedHaystack] contains [rawToken] directly, via a Romanized synonym,
     * or via a lightweight single-character spelling typo tolerance for words of length >= 5.
     */
    fun haystackMatchesToken(foldedHaystack: String, rawToken: String): Boolean {
        val variants = expandToken(rawToken)
        if (variants.isEmpty()) return true
        if (variants.any { foldedHaystack.contains(it) }) return true

        val compactHay = foldedHaystack.replace(Regex("[_.\\-/\\s]+"), "")
        if (variants.any { v ->
                val cv = v.replace(Regex("[_.\\-/\\s]+"), "")
                cv.length >= 4 && compactHay.contains(cv)
            }
        ) return true

        val primary = variants.first()
        if (primary.length >= 5) {
            val words = foldedHaystack.split(Regex("[^a-z0-9]+")).filter { it.length >= 4 }
            return words.any { word ->
                val lenDiff = kotlin.math.abs(word.length - primary.length)
                lenDiff <= 1 && isEditDistanceAtMostOne(primary, word)
            }
        }
        return false
    }

    fun isEditDistanceAtMostOne(a: String, b: String): Boolean {
        if (a == b) return true
        val la = a.length
        val lb = b.length
        if (kotlin.math.abs(la - lb) > 1) return false
        var i = 0
        var j = 0
        var edits = 0
        while (i < la && j < lb) {
            if (a[i] == b[j]) {
                i++
                j++
            } else {
                edits++
                if (edits > 1) return false
                when {
                    la > lb -> i++
                    lb > la -> j++
                    else -> {
                        i++
                        j++
                    }
                }
            }
        }
        if (i < la || j < lb) edits++
        return edits <= 1
    }

    fun musicTrackSearchBlob(track: MusicTrackRecord): String {
        return foldText(
            buildString {
                append(track.title)
                append(' ')
                append(track.singer)
                append(' ')
                append(track.album)
                append(' ')
                append(track.category)
                append(' ')
                append(languageSearchBlob(track.languageCode, track.languageName))
            }
        )
    }

    fun findLanguageLabel(code: String): String {
        if (code.equals("All", ignoreCase = true) || code.isBlank()) return "All Languages (41)"
        val match = SeedCatalog.defaultLanguages.firstOrNull { it.code.equals(code, ignoreCase = true) }
        return match?.let { "${it.name} (${it.nativeName})" } ?: code
    }

    fun allSupportedLanguages(): List<LanguageRecord> = SeedCatalog.defaultLanguages
}
