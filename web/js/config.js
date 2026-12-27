// Exact existing KABRAZO Firebase, Cloudinary, and Catalog configuration.
// No API secret or private key is included in client code.

export const FIREBASE_CONFIG = {
  apiKey: "AIzaSyCPgORBqLvxRf4baTZ2TeyRoQnl16Z2-K0",
  authDomain: "gen-lang-client-0412344879.firebaseapp.com",
  projectId: "gen-lang-client-0412344879",
  storageBucket: "gen-lang-client-0412344879.firebasestorage.app",
  messagingSenderId: "475916578560",
  appId: "1:475916578560:android:402f073174c02dfcf0cde5",
};

export const FIRESTORE_DATABASE_ID =
  "ai-studio-android-indiatik-157dd54f-33bb-49b4-b81d-af8747eda4ca";

export const OWNER_EMAIL = "namasudrakaruna2@gmail.com";
export const OWNER_DISPLAY_NAME = "Karuna.777";
export const APP_VERSION = "v18";
export const DEFAULT_APK_DOWNLOAD_URL =
  "https://github.com/namasudrakaruna91-oss/india-tiktok-app/releases/latest/download/KABRAZO.apk";

export const CLOUDINARY = {
  cloudName: "qjgj6a3a",
  uploadPreset: "india_tiktok_upload",
  uploadEndpoint: "https://api.cloudinary.com/v1_1/qjgj6a3a/video/upload",
  chunkSizeBytes: 6 * 1024 * 1024, // 6 MB (>= Cloudinary's 5 MB minimum non-final chunk)
  maxRetriesPerChunk: 3,
};

export const UPLOAD_LIMITS = {
  maxVideoBytes: 500 * 1024 * 1024, // 500 MB
  maxVideoDurationSec: 180, // 3 minutes
  maxAvatarBytes: 10 * 1024 * 1024, // 10 MB
  videoOnlyMessage: "Sirf video upload hoga",
};

export const ITUNES_SEARCH_URL = "https://itunes.apple.com/search";

export const CATEGORIES = [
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
];

// Complete 41 languages matching SeedCatalog.kt
export const LANGUAGES = [
  { code: "en-IN", name: "English (India)", native: "English (India)" },
  { code: "hi", name: "Hindi", native: "हिन्दी" },
  { code: "bn", name: "Bengali", native: "বাংলা" },
  { code: "te", name: "Telugu", native: "తెలుగు" },
  { code: "mr", name: "Marathi", native: "मराठी" },
  { code: "ta", name: "Tamil", native: "தமிழ்" },
  { code: "ur", name: "Urdu", native: "اردو" },
  { code: "gu", name: "Gujarati", native: "ગુજરાતી" },
  { code: "kn", name: "Kannada", native: "ಕನ್ನಡ" },
  { code: "ml", name: "Malayalam", native: "മലയാളം" },
  { code: "or", name: "Odia", native: "ଓଡ଼ିଆ" },
  { code: "pa", name: "Punjabi", native: "ਪੰਜਾਬੀ" },
  { code: "as", name: "Assamese", native: "অসমীয়া" },
  { code: "mai", name: "Maithili", native: "मैथिली" },
  { code: "sat", name: "Santali", native: "ᱥᱟᱱᱛᱟᱲᱤ" },
  { code: "ks", name: "Kashmiri", native: "कॉशुर" },
  { code: "ne", name: "Nepali", native: "नेपाली" },
  { code: "kok", name: "Konkani", native: "कोंकणी" },
  { code: "sd", name: "Sindhi", native: "सिन्धी" },
  { code: "doi", name: "Dogri", native: "डोगरी" },
  { code: "mni", name: "Manipuri", native: "ꯃꯩꯇꯩꯂꯣꯟ" },
  { code: "brx", name: "Bodo", native: "बड़ो" },
  { code: "sa", name: "Sanskrit", native: "संस्कृतम्" },
  { code: "bho", name: "Bhojpuri", native: "भोजपुरी" },
  { code: "raj", name: "Rajasthani", native: "राजस्थानी" },
  { code: "hne", name: "Chhattisgarhi", native: "छत्तीसगढ़ी" },
  { code: "mag", name: "Magahi", native: "मगही" },
  { code: "awa", name: "Awadhi", native: "अवधी" },
  { code: "bgc", name: "Haryanvi", native: "हरियाणवी" },
  { code: "tcy", name: "Tulu", native: "ತುಳು" },
  { code: "en-US", name: "English (US)", native: "English (US)" },
  { code: "en-GB", name: "English (UK)", native: "English (UK)" },
  { code: "es", name: "Spanish", native: "Español" },
  { code: "fr", name: "French", native: "Français" },
  { code: "de", name: "German", native: "Deutsch" },
  { code: "pt", name: "Portuguese", native: "Português" },
  { code: "ar", name: "Arabic", native: "العربية" },
  { code: "id", name: "Indonesian", native: "Bahasa Indonesia" },
  { code: "ja", name: "Japanese", native: "日本語" },
  { code: "ko", name: "Korean", native: "한국어" },
  { code: "zh", name: "Chinese", native: "中文" },
];

export const POSTER_MAP = {
  mumbai: "./assets/poster-mumbai.jpg",
  fitness: "./assets/poster-fitness.jpg",
  music: "./assets/poster-music.jpg",
};

export function resolvePoster(posterKey) {
  const key = (posterKey || "").toLowerCase();
  if (key === "fitness") return POSTER_MAP.fitness;
  if (key === "music") return POSTER_MAP.music;
  return POSTER_MAP.mumbai;
}

// Licensed preview placeholders shown alongside live approved Firestore videos
export const PREVIEW_VIDEOS = [
  {
    id: "preview_mumbai_noir",
    userId: "creator_mumbai",
    creatorUsername: "arjun_noir",
    creatorDisplayName: "Arjun Rao",
    caption: "Midnight monsoon choreography under crimson neon in Colaba #mumbai #dance #kabrazo #cinemanoir",
    posterKey: "mumbai",
    languageCode: "en-IN",
    category: "Dance",
    hashtags: ["mumbai", "dance", "kabrazo", "cinemanoir"],
    status: "approved",
    downloadAllowed: true,
    durationSec: 28,
    viewsCount: 148200,
    likesCount: 18420,
    commentsCount: 412,
    savesCount: 2910,
    sharesCount: 1204,
    videoUrl: "",
  },
  {
    id: "preview_fitness_ropes",
    userId: "creator_fit",
    creatorUsername: "kabir_iron",
    creatorDisplayName: "Kabir Sen",
    caption: "60-second explosive battle rope conditioning finisher for stamina #fitness #workout #kabrazo",
    posterKey: "fitness",
    languageCode: "hi",
    category: "Fitness",
    hashtags: ["fitness", "workout", "kabrazo"],
    status: "approved",
    downloadAllowed: true,
    durationSec: 36,
    viewsCount: 92400,
    likesCount: 11300,
    commentsCount: 289,
    savesCount: 4120,
    sharesCount: 876,
    videoUrl: "",
  },
  {
    id: "preview_indie_stage",
    userId: "creator_music",
    creatorUsername: "meera_sound",
    creatorDisplayName: "Meera Collective",
    caption: "Late night guitar riff recorded live on the Bengaluru indie stage #music #indie #live #bengaluru",
    posterKey: "music",
    languageCode: "en-IN",
    category: "Music",
    hashtags: ["music", "indie", "live", "bengaluru"],
    status: "approved",
    downloadAllowed: false,
    durationSec: 42,
    viewsCount: 214900,
    likesCount: 31050,
    commentsCount: 742,
    savesCount: 6890,
    sharesCount: 2340,
    videoUrl: "",
  },
];
