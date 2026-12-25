package com.example.ui.navigation

enum class RouteCategory { FEED, SOCIAL, CREATOR, ADVERTISER, OWNER, INFO, AUTH }

// All 40 documented routes preserved verbatim
enum class AppRoute(
    val path: String,
    val title: String,
    val category: RouteCategory,
) {
    HOME("/", "Home", RouteCategory.FEED),
    EXPLORE("/explore", "Explore", RouteCategory.FEED),
    SEARCH("/search", "Search", RouteCategory.FEED),
    TRENDING("/trending", "Trending", RouteCategory.FEED),
    FITNESS("/fitness", "Fitness", RouteCategory.FEED),
    DOWNLOAD("/download", "Add to Home", RouteCategory.INFO),
    HELP("/help", "Help & Support", RouteCategory.INFO),
    PRIVACY("/privacy", "Privacy Policy", RouteCategory.INFO),
    TERMS("/terms", "Terms & Conditions", RouteCategory.INFO),
    LOGIN("/login", "User Login", RouteCategory.AUTH),
    SIGNUP("/signup", "User Registration", RouteCategory.AUTH),
    WATCH("/watch", "Watch Video", RouteCategory.FEED),
    PROFILE("/profile", "Profile", RouteCategory.SOCIAL),
    UPLOAD("/upload", "Upload Video", RouteCategory.SOCIAL),
    NOTIFICATIONS("/notifications", "Notifications", RouteCategory.SOCIAL),
    SETTINGS("/settings", "Settings", RouteCategory.SOCIAL),
    STUDIO("/studio", "Creator Center", RouteCategory.CREATOR),
    OWNER("/owner", "Owner Dashboard", RouteCategory.OWNER),
    OWNER_ADS("/owner/ads", "Ads Center", RouteCategory.OWNER),
    OWNER_VIDEOS("/owner/videos", "Video Moderation", RouteCategory.OWNER),
    OWNER_LANGUAGES("/owner/languages", "Languages (41)", RouteCategory.OWNER),
    OWNER_FEATURES("/owner/features", "Feature Flags", RouteCategory.OWNER),
    OWNER_RELEASES("/owner/releases", "App Releases", RouteCategory.OWNER),
    SETUP("/setup", "Complete Profile", RouteCategory.SOCIAL),
    HASHTAGS("/hashtag", "Hashtag Directory", RouteCategory.SOCIAL),
    HASHTAG_DETAIL("/hashtag/:tag", "Hashtag Videos", RouteCategory.SOCIAL),
    CREATORS("/u", "Creator Directory", RouteCategory.SOCIAL),
    CREATOR_PROFILE("/u/:username", "Creator Profile", RouteCategory.SOCIAL),
    CREATOR_CONNECTIONS("/u/:username/connections", "Connections", RouteCategory.SOCIAL),
    STUDIO_MONETIZATION("/studio/monetization", "Creator Monetization", RouteCategory.CREATOR),
    OWNER_MONETIZATION("/owner/monetization", "Monetization Control", RouteCategory.OWNER),
    ADVERTISE("/advertise", "Advertise", RouteCategory.ADVERTISER),
    ADVERTISER_DASHBOARD("/advertiser", "Advertiser Dashboard", RouteCategory.ADVERTISER),
    ADVERTISER_NEW_CAMPAIGN("/advertiser/campaigns", "New Campaign", RouteCategory.ADVERTISER),
    ADVERTISER_CAMPAIGN_ANALYTICS("/advertiser/campaigns/:campaignId", "Campaign Analytics", RouteCategory.ADVERTISER),
    DOWNLOAD_GO("/download/go", "Download Guide", RouteCategory.INFO),
    OWNER_UPDATES("/owner/updates", "Release Center", RouteCategory.OWNER),
    OWNER_MAINTENANCE("/owner/maintenance", "Maintenance Guide", RouteCategory.OWNER),
    OWNER_LOGIN("/owner-login", "Owner Authentication", RouteCategory.AUTH),
    DOCUMENTATION("/documentation", "Documentation", RouteCategory.INFO);

    companion object {
        val totalRouteCount: Int get() = entries.size // 40
    }
}

data class NavDestinationState(
    val route: AppRoute = AppRoute.HOME,
    val param: String = "",
)
