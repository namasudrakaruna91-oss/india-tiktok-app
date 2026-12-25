package com.example.data

object SeedCatalog {
    const val OWNER_EMAIL = "namasudrakaruna2@gmail.com"
    const val OWNER_USERNAME = "karuna_777"
    const val OWNER_DISPLAY_NAME = "Karuna.777"
    const val DEFAULT_LOCALE = "en-IN"
    const val TIMEZONE = "Asia/Kolkata"
    const val APP_ID = "aAA_00001"
    const val DOC_VERSION = "20 दिसंबर 2026"
    const val THEME_ID = "tAC_00030"
    const val ROLE_ID_USER = "usAA_00001"
    const val ROLE_ID_ADMIN = "usAA_00002"
    const val ROLE_ID_OWNER = "usAC_00006"
    const val BREVO_DATA_SOURCE_ID = "oAC_00P4Q"
    const val PLATFORM_SETTINGS_COUNT = 23

    // Phase 1 Owner System constants (strict defaults OFF; payment range ₹0–₹50,000; views target 0–2,000,000)
    const val OWNER_PAYMENT_MIN_INR = 0.0
    const val OWNER_PAYMENT_MAX_INR = 50_000.0
    const val OWNER_VIEWS_TARGET_MIN = 0L
    const val OWNER_VIEWS_TARGET_MAX = 2_000_000L
    const val OWNER_MEDIA_MAX_VIDEO_BYTES = 100L * 1024L * 1024L // 100 MB
    const val OWNER_MEDIA_MAX_IMAGE_BYTES = 10L * 1024L * 1024L  // 10 MB
    val AD_DURATION_OPTIONS_SEC: List<Int> = listOf(1, 2, 3, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55, 60)
    val AD_SKIP_OPTIONS_SEC: List<Int> = listOf(1, 2, 3)

    // Exact 8 documented feature flags (9th is intentionally not invented)
    val defaultFeatureFlags: List<FeatureFlagRecord> = listOf(
        FeatureFlagRecord(id = "ads_enabled", key = "ads_enabled", label = "Ads Enabled", description = "Advertisements stay OFF by default until manually activated by the Owner.", enabled = false, updatedBy = OWNER_USERNAME),
        FeatureFlagRecord(id = "ads_management", key = "ads_management", label = "Ads Management", description = "Enable expanded advertiser campaign management tools (OFF by default).", enabled = false, updatedBy = OWNER_USERNAME),
        FeatureFlagRecord(id = "comments_enabled", key = "comments_enabled", label = "Comments Enabled", description = "Allow threaded comments and replies on approved videos.", enabled = true, updatedBy = OWNER_USERNAME),
        FeatureFlagRecord(id = "creator_center", key = "creator_center", label = "Creator Center", description = "Unlock advanced Creator Studio analytics modules.", enabled = false, updatedBy = OWNER_USERNAME),
        FeatureFlagRecord(id = "creator_monetization", key = "creator_monetization", label = "Creator Monetization", description = "Creator monetization kept disabled by default until Owner activates it.", enabled = false, updatedBy = OWNER_USERNAME),
        FeatureFlagRecord(id = "uploads_enabled", key = "uploads_enabled", label = "Uploads Enabled", description = "Allow authenticated creators to submit pending videos for review.", enabled = true, updatedBy = OWNER_USERNAME),
        FeatureFlagRecord(id = "spell_check", key = "spell_check", label = "Spell Check", description = "Enable caption spell-check assistance across supported languages.", enabled = true, updatedBy = OWNER_USERNAME),
        FeatureFlagRecord(id = "apk_downloads", key = "apk_downloads", label = "APK Downloads", description = "Show download center and release installation guides.", enabled = true, updatedBy = OWNER_USERNAME),
    )

    // Complete 41 documented languages with native names and spell-check flags
    val defaultLanguages: List<LanguageRecord> = listOf(
        LanguageRecord("en-IN", "en-IN", "English (India)", "English (India)", true, false, true, 1),
        LanguageRecord("hi", "hi", "Hindi", "हिन्दी", true, false, true, 2),
        LanguageRecord("bn", "bn", "Bengali", "বাংলা", true, false, true, 3),
        LanguageRecord("te", "te", "Telugu", "తెలుగు", true, false, true, 4),
        LanguageRecord("mr", "mr", "Marathi", "मराठी", true, false, true, 5),
        LanguageRecord("ta", "ta", "Tamil", "தமிழ்", true, false, true, 6),
        LanguageRecord("ur", "ur", "Urdu", "اردو", true, false, false, 7),
        LanguageRecord("gu", "gu", "Gujarati", "ગુજરાતી", true, false, true, 8),
        LanguageRecord("kn", "kn", "Kannada", "ಕನ್ನಡ", true, false, true, 9),
        LanguageRecord("ml", "ml", "Malayalam", "മലയാളം", true, false, true, 10),
        LanguageRecord("or", "or", "Odia", "ଓଡ଼ିଆ", true, false, false, 11),
        LanguageRecord("pa", "pa", "Punjabi", "ਪੰਜਾਬੀ", true, false, true, 12),
        LanguageRecord("as", "as", "Assamese", "অসমীয়া", true, false, false, 13),
        LanguageRecord("mai", "mai", "Maithili", "मैथिली", false, true, false, 14),
        LanguageRecord("sat", "sat", "Santali", "ᱥᱟᱱᱛᱟᱲᱤ", false, true, false, 15),
        LanguageRecord("ks", "ks", "Kashmiri", "कॉशुर", false, true, false, 16),
        LanguageRecord("ne", "ne", "Nepali", "नेपाली", true, false, true, 17),
        LanguageRecord("kok", "kok", "Konkani", "कोंकणी", false, true, false, 18),
        LanguageRecord("sd", "sd", "Sindhi", "सिन्धी", false, true, false, 19),
        LanguageRecord("doi", "doi", "Dogri", "डोगरी", false, true, false, 20),
        LanguageRecord("mni", "mni", "Manipuri", "ꯃꯩꯇꯩꯂꯣꯟ", false, true, false, 21),
        LanguageRecord("brx", "brx", "Bodo", "बड़ो", false, true, false, 22),
        LanguageRecord("sa", "sa", "Sanskrit", "संस्कृतम्", false, true, false, 23),
        LanguageRecord("bho", "bho", "Bhojpuri", "भोजपुरी", true, false, false, 24),
        LanguageRecord("raj", "raj", "Rajasthani", "राजस्थानी", false, true, false, 25),
        LanguageRecord("hne", "hne", "Chhattisgarhi", "छत्तीसगढ़ी", false, true, false, 26),
        LanguageRecord("mag", "mag", "Magahi", "मगही", false, true, false, 27),
        LanguageRecord("awa", "awa", "Awadhi", "अवधी", false, true, false, 28),
        LanguageRecord("bgc", "bgc", "Haryanvi", "हरियाणवी", true, false, false, 29),
        LanguageRecord("tcy", "tcy", "Tulu", "ತುಳು", false, true, false, 30),
        LanguageRecord("en-US", "en-US", "English (US)", "English (US)", true, false, true, 31),
        LanguageRecord("en-GB", "en-GB", "English (UK)", "English (UK)", true, false, true, 32),
        LanguageRecord("es", "es", "Spanish", "Español", false, true, true, 33),
        LanguageRecord("fr", "fr", "French", "Français", false, true, true, 34),
        LanguageRecord("de", "de", "German", "Deutsch", false, true, true, 35),
        LanguageRecord("pt", "pt", "Portuguese", "Português", false, true, true, 36),
        LanguageRecord("ar", "ar", "Arabic", "العربية", false, true, false, 37),
        LanguageRecord("id", "id", "Indonesian", "Bahasa Indonesia", false, true, true, 38),
        LanguageRecord("ja", "ja", "Japanese", "日本語", false, true, false, 39),
        LanguageRecord("ko", "ko", "Korean", "한국어", false, true, false, 40),
        LanguageRecord("zh", "zh", "Chinese", "中文", false, true, false, 41),
    )

    // Exact 35 documented database table names
    val databaseTables: List<Pair<String, String>> = listOf(
        "Users" to "Private user accounts & RBAC role",
        "Profiles" to "Public creator bios & counts",
        "Videos" to "Short-form vertical videos (pending/approved)",
        "Hashtags" to "Hashtag directory & counters",
        "VideoHashtags" to "Video-hashtag join links",
        "Likes" to "Unique per user per video",
        "Saves" to "Private user bookmarks",
        "Comments" to "Comments and threaded replies",
        "CommentLikes" to "Unique per user per comment",
        "Follows" to "Follower / following graph",
        "Blocks" to "Private block list",
        "Reports" to "Video, comment & user reports",
        "Notifications" to "Private user notifications",
        "Languages" to "41 documented languages",
        "SearchHistory" to "Private search queries",
        "Ads" to "Owner-approved ad campaigns",
        "AdEvents" to "Impressions & click events",
        "FeatureFlags" to "Owner-controlled feature switches",
        "PlatformSettings" to "Global configuration values",
        "AppReleases" to "Release notes & status",
        "CreatorEarnings" to "Earnings ledger (disabled by default)",
        "Withdrawals" to "Owner-reviewed payout requests",
        "ControlAuditLog" to "Immutable Owner action audit log",
        "MonetizationApplications" to "Creator eligibility applications",
        "CreatorGifts" to "Virtual gift ledger",
        "FraudFlags" to "Owner-only risk alerts",
        "CreatorPayoutDetails" to "Private masked payout references",
        "MonetizationActivity" to "Activity history ledger",
        "Advertisers" to "Registered business accounts",
        "AdPayments" to "Campaign payment ledger",
        "AdRenewalRequests" to "Campaign renewal workflow",
        "AppDownloads" to "Download tracking events",
        "MonetizationMilestones" to "Eligibility milestones",
        "AppVersions" to "Supported app version registry",
        "ProblemReports" to "User support & bug reports",
    )

    // Unlicensed 13 demo videos notice — verified metadata placeholders only, no copyrighted media bundled
    val licensedPreviewVideos: List<VideoRecord> = listOf(
        VideoRecord(
            id = "preview_mumbai_noir",
            userId = "creator_mumbai",
            creatorUsername = "arjun_noir",
            creatorDisplayName = "Arjun Rao",
            caption = "Midnight monsoon choreography under crimson neon in Colaba #mumbai #dance #indiatiktok #cinemanoir",
            posterKey = "mumbai",
            languageCode = "en-IN",
            category = "Dance",
            hashtags = listOf("mumbai", "dance", "indiatiktok", "cinemanoir"),
            status = "approved",
            downloadAllowed = true,
            durationSec = 28,
            viewsCount = 148200,
            likesCount = 18420,
            commentsCount = 412,
            savesCount = 2910,
            sharesCount = 1204,
            licenseVerified = true,
        ),
        VideoRecord(
            id = "preview_fitness_ropes",
            userId = "creator_fit",
            creatorUsername = "kabir_iron",
            creatorDisplayName = "Kabir Sen",
            caption = "60-second explosive battle rope conditioning finisher for stamina #fitness #workout #indiatiktok",
            posterKey = "fitness",
            languageCode = "hi",
            category = "Fitness",
            hashtags = listOf("fitness", "workout", "indiatiktok"),
            status = "approved",
            downloadAllowed = true,
            durationSec = 36,
            viewsCount = 92400,
            likesCount = 11300,
            commentsCount = 289,
            savesCount = 4120,
            sharesCount = 876,
            licenseVerified = true,
        ),
        VideoRecord(
            id = "preview_indie_stage",
            userId = "creator_music",
            creatorUsername = "meera_sound",
            creatorDisplayName = "Meera Collective",
            caption = "Late night guitar riff recorded live on the Bengaluru indie stage #music #indie #live #bengaluru",
            posterKey = "music",
            languageCode = "en-IN",
            category = "Music",
            hashtags = listOf("music", "indie", "live", "bengaluru"),
            status = "approved",
            downloadAllowed = false,
            durationSec = 42,
            viewsCount = 214900,
            likesCount = 31050,
            commentsCount = 742,
            savesCount = 6890,
            sharesCount = 2340,
            licenseVerified = true,
        ),
        VideoRecord(
            id = "preview_fitness_core",
            userId = "creator_fit",
            creatorUsername = "kabir_iron",
            creatorDisplayName = "Kabir Sen",
            caption = "Late-night gym discipline: chalk, focus, and steady breath #fitness #strength #discipline",
            posterKey = "fitness",
            languageCode = "en-IN",
            category = "Fitness",
            hashtags = listOf("fitness", "strength", "discipline"),
            status = "approved",
            downloadAllowed = true,
            durationSec = 24,
            viewsCount = 64100,
            likesCount = 7420,
            commentsCount = 154,
            savesCount = 1980,
            sharesCount = 420,
            licenseVerified = true,
        ),
    )

    val defaultMilestones: List<MonetizationMilestoneRecord> = listOf(
        MonetizationMilestoneRecord("m1", "Rising Creator", 1_000, 10_000, "Creator Badge", 1),
        MonetizationMilestoneRecord("m2", "Studio Eligible", 10_000, 100_000, "Virtual Gifts Review", 2),
        MonetizationMilestoneRecord("m3", "Noir Partner", 50_000, 500_000, "Ad Revenue Share Review", 3),
    )

    val categories: List<String> = listOf(
        "General",
        "Fitness",
        "Music",
        "Comedy",
        "Food",
        "Travel",
        "Education",
        "Dance",
        "Sports",
        "News",
    )

    val musicCategories: List<String> = listOf(
        "Bihu / Folk",
        "Bollywood",
        "Indie",
        "Classical",
        "Devotional",
        "Pop",
        "Hip-Hop",
        "Instrumental",
        "Workout",
        "Regional",
        "General",
    )

    // Featured Indian language codes for Music Library quick filter chips (Assamese, Hindi, English first)
    val featuredMusicLanguages: List<Pair<String, String>> = listOf(
        "as" to "Assamese",
        "hi" to "Hindi",
        "en-IN" to "English",
        "bn" to "Bengali",
        "ta" to "Tamil",
        "te" to "Telugu",
        "mr" to "Marathi",
        "pa" to "Punjabi",
        "gu" to "Gujarati",
        "kn" to "Kannada",
        "ml" to "Malayalam",
        "bho" to "Bhojpuri",
    )

    // Built-in offline fallback sample tracks (original procedural WAV loops in res/raw)
    // Shown automatically whenever Firestore MusicTracks is empty or fails to load.
    val defaultFallbackMusicTracks: List<MusicTrackRecord> = listOf(
        MusicTrackRecord(
            id = "sample_bihu_breeze",
            title = "Bihu Breeze (Sample)",
            singer = "KABRAZO Studio",
            languageCode = "as",
            languageName = "Assamese",
            category = "Bihu / Folk",
            durationSec = 8L,
            audioUrl = "raw://sample_bihu_breeze",
            licenseNote = "Built-in royalty-free sample preview (offline)",
            copyrightConfirmed = true,
            storageSynced = false,
            active = true,
        ),
        MusicTrackRecord(
            id = "sample_monsoon_nights",
            title = "Monsoon Nights (Sample)",
            singer = "KABRAZO Studio",
            languageCode = "hi",
            languageName = "Hindi",
            category = "Bollywood",
            durationSec = 8L,
            audioUrl = "raw://sample_monsoon_nights",
            licenseNote = "Built-in royalty-free sample preview (offline)",
            copyrightConfirmed = true,
            storageSynced = false,
            active = true,
        ),
        MusicTrackRecord(
            id = "sample_mumbai_noir",
            title = "Mumbai Noir Beat (Sample)",
            singer = "KABRAZO Studio",
            languageCode = "en-IN",
            languageName = "English",
            category = "Indie",
            durationSec = 8L,
            audioUrl = "raw://sample_mumbai_noir",
            licenseNote = "Built-in royalty-free sample preview (offline)",
            copyrightConfirmed = true,
            storageSynced = false,
            active = true,
        ),
        MusicTrackRecord(
            id = "sample_raga_dawn",
            title = "Raga Dawn (Sample)",
            singer = "KABRAZO Studio",
            languageCode = "hi",
            languageName = "Hindi",
            category = "Classical",
            durationSec = 8L,
            audioUrl = "raw://sample_raga_dawn",
            licenseNote = "Built-in royalty-free sample preview (offline)",
            copyrightConfirmed = true,
            storageSynced = false,
            active = true,
        ),
        MusicTrackRecord(
            id = "sample_punjab_pulse",
            title = "Punjab Pulse (Sample)",
            singer = "KABRAZO Studio",
            languageCode = "pa",
            languageName = "Punjabi",
            category = "Workout",
            durationSec = 8L,
            audioUrl = "raw://sample_punjab_pulse",
            licenseNote = "Built-in royalty-free sample preview (offline)",
            copyrightConfirmed = true,
            storageSynced = false,
            active = true,
        ),
        MusicTrackRecord(
            id = "sample_coastal_acoustic",
            title = "Coastal Acoustic (Sample)",
            singer = "KABRAZO Studio",
            languageCode = "bn",
            languageName = "Bengali",
            category = "Instrumental",
            durationSec = 8L,
            audioUrl = "raw://sample_coastal_acoustic",
            licenseNote = "Built-in royalty-free sample preview (offline)",
            copyrightConfirmed = true,
            storageSynced = false,
            active = true,
        ),
    )

    private val rawPreviewCycle: List<String> = listOf(
        "raw://sample_bihu_breeze",
        "raw://sample_monsoon_nights",
        "raw://sample_mumbai_noir",
        "raw://sample_raga_dawn",
        "raw://sample_punjab_pulse",
        "raw://sample_coastal_acoustic",
    )

    private val posterKeyCycle: List<String> = listOf("mumbai", "fitness", "music")

    /**
     * Full 41-language built-in offline sample music catalog (keeps [defaultFallbackMusicTracks]
     * first and adds one royalty-free offline sample preview for every remaining language so
     * selecting any of the 41 languages in the music filter is never empty).
     */
    val allLanguageSampleMusicTracks: List<MusicTrackRecord> by lazy {
        val coveredCodes = defaultFallbackMusicTracks.map { it.languageCode.lowercase() }.toSet()
        val extras = defaultLanguages
            .filter { it.code.lowercase() !in coveredCodes }
            .mapIndexed { idx, lang ->
                val rawUrl = rawPreviewCycle[idx % rawPreviewCycle.size]
                val safeCode = lang.code.lowercase().replace(Regex("[^a-z0-9]"), "_")
                val category = musicCategories[idx % musicCategories.size]
                MusicTrackRecord(
                    id = "sample_lang_$safeCode",
                    title = "${lang.name} Rhythm (Sample)",
                    singer = "KABRAZO Studio",
                    languageCode = lang.code,
                    languageName = lang.name,
                    category = category,
                    durationSec = 8L,
                    audioUrl = rawUrl,
                    licenseNote = "Built-in royalty-free sample preview (offline)",
                    copyrightConfirmed = true,
                    storageSynced = false,
                    active = true,
                )
            }
        defaultFallbackMusicTracks + extras
    }

    /**
     * Full 41-language preview videos catalog for Search/language filtering (keeps
     * [licensedPreviewVideos] first so Home stays focused while guaranteeing every one of the
     * 41 language filters returns matching video entries).
     */
    val allLanguagePreviewVideos: List<VideoRecord> by lazy {
        val coveredCodes = licensedPreviewVideos.map { it.languageCode.lowercase() }.toSet()
        val extras = defaultLanguages
            .filter { it.code.lowercase() !in coveredCodes }
            .mapIndexed { idx, lang ->
                val safeCode = lang.code.lowercase().replace(Regex("[^a-z0-9]"), "_")
                val poster = posterKeyCycle[idx % posterKeyCycle.size]
                val cat = categories[(idx % (categories.size - 1)) + 1]
                val baseTag = lang.name.lowercase().replace(Regex("[^a-z0-9]"), "")
                VideoRecord(
                    id = "preview_lang_$safeCode",
                    userId = "kabrazo_regional_$safeCode",
                    creatorUsername = "kabrazo_$safeCode",
                    creatorDisplayName = "KABRAZO ${lang.name}",
                    caption = "${lang.name} (${lang.nativeName}) creator showcase · Short Video Platform #$baseTag #${cat.lowercase()} #kabrazo",
                    posterKey = poster,
                    languageCode = lang.code,
                    category = cat,
                    hashtags = listOf(baseTag, cat.lowercase(), "kabrazo"),
                    status = "approved",
                    downloadAllowed = true,
                    durationSec = 24L + (idx % 20),
                    viewsCount = 12_500L + idx * 450L,
                    likesCount = 1_400L + idx * 60L,
                    commentsCount = 48L + idx,
                    savesCount = 210L + idx * 8L,
                    sharesCount = 95L + idx * 4L,
                    licenseVerified = true,
                )
            }
        licensedPreviewVideos + extras
    }
}
