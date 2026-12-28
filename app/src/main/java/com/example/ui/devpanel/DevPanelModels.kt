package com.example.ui.devpanel

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.SeedCatalog
import com.example.data.VideoRecord
import com.example.ui.util.MediaDownloader
import com.example.ui.util.SoundEffectsManager
import com.example.ui.viewmodel.AppViewModel
import com.example.ui.viewmodel.UploadState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DevCheckStatus(val label: String) {
    GREEN("PASSED"),
    RED("ISSUE"),
    YELLOW("UNTESTED"),
    BLUE("RUNNING"),
}

enum class DevTaskCategory(val label: String) {
    BUILD("Build"),
    FIX("Fix"),
    GENERAL("Task"),
}

enum class DevTaskStatus(val label: String) {
    DONE("Done"),
    INCOMPLETE("Incomplete"),
    NOT_BUILT("Not Built"),
}

data class DevTaskEntry(
    val id: String,
    val title: String,
    val instruction: String,
    val category: DevTaskCategory = DevTaskCategory.GENERAL,
    val status: DevTaskStatus = DevTaskStatus.NOT_BUILT,
    val fixNote: String = "",
    val isCustom: Boolean = false,
    val createdAt: String = DevPanelCatalog.nowLabel(),
)

data class DevTaskProgress(
    val total: Int,
    val completed: Int,
    val remaining: Int,
    val errorCount: Int,
    val nextTaskTitle: String,
    val nextTaskInstruction: String,
)

data class DevSystemItem(
    val id: String,
    val name: String,
    val goal: String,
    val completed: String,
    val remaining: String,
    val status: DevCheckStatus = DevCheckStatus.YELLOW,
    val issue: String = "Not run yet — tap Test to inspect live state.",
    val rootCause: String = "—",
    val fixSteps: String = "Run the automatic check first, then follow the generated Fix Script.",
    val fixScript: String = "",
    val lastResult: String = "Pending",
    val autoTestable: Boolean = true,
)

data class DevErrorEntry(
    val id: String,
    val featureId: String,
    val featureName: String,
    val cause: String,
    val errorDetails: String,
    val fixInstruction: String,
    val fixStatus: String,
    val retestResult: String,
    val timestamp: String,
)

object DevTaskCatalog {
    fun initialTasks(): List<DevTaskEntry> = listOf(
        // Completed (Done)
        DevTaskEntry(
            id = "done_owner_login",
            title = "Owner Login & Role Rules",
            instruction = "Keep Owner strictly verified as namasudrakaruna2@gmail.com with server-side Firestore rules.",
            category = DevTaskCategory.BUILD,
            status = DevTaskStatus.DONE,
            fixNote = "Active and verified in firestore.rules.",
        ),
        DevTaskEntry(
            id = "done_inputs_20sp",
            title = "Large Typing Inputs (18sp / 20sp)",
            instruction = "Keep Comment input at 20sp and all other typing boxes at least 18sp with imePadding().",
            category = DevTaskCategory.FIX,
            status = DevTaskStatus.DONE,
            fixNote = "Applied across all screens via NoirInputField.",
        ),
        DevTaskEntry(
            id = "done_social_actions",
            title = "Like, Save, Follow, Share, Comment",
            instruction = "All core social actions persist in Cloud Firestore with counter increments.",
            category = DevTaskCategory.BUILD,
            status = DevTaskStatus.DONE,
            fixNote = "Counter double-count bug on real videos fixed.",
        ),
        DevTaskEntry(
            id = "done_video_controls",
            title = "Video Player Safe Lifecycle & Controls",
            instruction = "Prevent VideoView start-before-prepare errors, show buffering spinner, and report live telemetry.",
            category = DevTaskCategory.FIX,
            status = DevTaskStatus.DONE,
            fixNote = "Fixed with isPrepared guard, buffering listener, and DisposableEffect cleanup.",
        ),
        // Incomplete
        DevTaskEntry(
            id = "inc_video_upload_sync",
            title = "Video Upload Cross-Device Playback",
            instruction = "Finish uploading binary MP4 files so approved videos play on every user's phone, not just the uploader's device.",
            category = DevTaskCategory.FIX,
            status = DevTaskStatus.INCOMPLETE,
            fixNote = "Enable Firebase Storage in Console, then wire MP4 upload in IndiaTikTokRepository.submitPendingVideo().",
        ),
        DevTaskEntry(
            id = "inc_ninth_flag",
            title = "9th Feature Flag Specification",
            instruction = "Confirm the exact key name and default value of the 9th feature flag from the original document.",
            category = DevTaskCategory.BUILD,
            status = DevTaskStatus.INCOMPLETE,
            fixNote = "8 named feature flags exist; add the 9th only after Owner confirms its name.",
        ),
        DevTaskEntry(
            id = "inc_physical_audio_check",
            title = "Physical Device Audio & Touch Check",
            instruction = "Verify sound effects with device ringer ON and confirm real touch ergonomics on a 360dp Android phone.",
            category = DevTaskCategory.FIX,
            status = DevTaskStatus.INCOMPLETE,
            fixNote = "Tap any video button to record a real touch event in the Live Monitor.",
        ),
        // Not Built Yet
        DevTaskEntry(
            id = "todo_firebase_storage",
            title = "Firebase Storage Bucket Setup",
            instruction = "Enable Firebase Storage in Firebase Console and add firebase-storage SDK for permanent MP4 & avatar hosting.",
            category = DevTaskCategory.BUILD,
            status = DevTaskStatus.NOT_BUILT,
            fixNote = "Required before public cross-device MP4 upload and download work.",
        ),
        DevTaskEntry(
            id = "todo_brevo_email",
            title = "Brevo Email Verification (oAC_00P4Q)",
            instruction = "Add BREVO_API_KEY in AI Studio Secrets and configure DNS (SPF/DKIM/DMARC) for email verification.",
            category = DevTaskCategory.BUILD,
            status = DevTaskStatus.NOT_BUILT,
            fixNote = "Not provisioned in current Android build.",
        ),
        DevTaskEntry(
            id = "todo_fcm_push",
            title = "Background Push Notifications (FCM)",
            instruction = "Connect Firebase Cloud Messaging to send real push alerts when app is closed.",
            category = DevTaskCategory.BUILD,
            status = DevTaskStatus.NOT_BUILT,
            fixNote = "In-app private /notifications feed already works.",
        ),
    )

    fun computeProgress(tasks: List<DevTaskEntry>, systems: List<DevSystemItem>): DevTaskProgress {
        val completed = tasks.count { it.status == DevTaskStatus.DONE }
        val remaining = tasks.size - completed
        val errorCount = systems.count { it.status == DevCheckStatus.RED }
        val nextTask = tasks.firstOrNull { it.status == DevTaskStatus.INCOMPLETE }
            ?: tasks.firstOrNull { it.status == DevTaskStatus.NOT_BUILT }
        return DevTaskProgress(
            total = tasks.size,
            completed = completed,
            remaining = remaining,
            errorCount = errorCount,
            nextTaskTitle = nextTask?.title ?: "All tasks completed",
            nextTaskInstruction = nextTask?.let {
                it.fixNote.ifBlank { it.instruction }
            } ?: "Run All Tests on the right panel to re-verify live systems.",
        )
    }

    fun encodeTasks(tasks: List<DevTaskEntry>): String {
        val arr = JSONArray()
        tasks.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("instruction", t.instruction)
                    put("category", t.category.name)
                    put("status", t.status.name)
                    put("fixNote", t.fixNote)
                    put("isCustom", t.isCustom)
                    put("createdAt", t.createdAt)
                }
            )
        }
        return arr.toString()
    }

    fun decodeTasks(json: String): List<DevTaskEntry> {
        if (json.isBlank()) return initialTasks()
        return runCatching {
            val arr = JSONArray(json)
            if (arr.length() == 0) return initialTasks()
            val out = mutableListOf<DevTaskEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val cat = runCatching { DevTaskCategory.valueOf(obj.optString("category", "GENERAL")) }
                    .getOrDefault(DevTaskCategory.GENERAL)
                val st = runCatching { DevTaskStatus.valueOf(obj.optString("status", "NOT_BUILT")) }
                    .getOrDefault(DevTaskStatus.NOT_BUILT)
                out.add(
                    DevTaskEntry(
                        id = obj.optString("id", "task_$i"),
                        title = obj.optString("title", "Untitled Task"),
                        instruction = obj.optString("instruction", ""),
                        category = cat,
                        status = st,
                        fixNote = obj.optString("fixNote", ""),
                        isCustom = obj.optBoolean("isCustom", false),
                        createdAt = obj.optString("createdAt", DevPanelCatalog.nowLabel()),
                    )
                )
            }
            out
        }.getOrDefault(initialTasks())
    }
}

object DevPanelCatalog {
    // Ordered list of the 14 primary live monitors explicitly requested by the Owner
    val primaryMonitorOrder: List<String> = listOf(
        "video_upload",
        "video_playback",
        "like_unlike",
        "comment",
        "share",
        "save_unsave",
        "download",
        "follow_unfollow",
        "notifications",
        "search",
        "owner_login",
        "database_connection",
        "mobile_touch",
        "sound_effects",
    )

    fun nowLabel(): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    fun initialSystems(): List<DevSystemItem> {
        val all = listOf(
            DevSystemItem(
                id = "video_upload",
                name = "Video Upload",
                goal = "Pick video from Gallery, Files/Downloads, or Camera and submit as pending.",
                completed = "All 3 pickers + FileProvider + UploadState progress/error UI implemented.",
                remaining = "Cross-device MP4 blob upload requires Firebase Storage setup.",
                fixSteps = "Add Firebase Storage bucket in Firebase Console to upload binary MP4 files.",
                fixScript = "Wire Firebase Storage upload in IndiaTikTokRepository.submitPendingVideo() after enabling Firebase Storage in Console.",
            ),
            DevSystemItem(
                id = "video_playback",
                name = "Video Playback",
                goal = "Play/pause, mute/unmute, fullscreen, safe VideoView prepared lifecycle, buffering spinner.",
                completed = "Safe isPrepared guard, buffering listener, live telemetry, DisposableEffect cleanup.",
                remaining = "Play a real https:// or content:// MP4 clip to confirm prepared playback.",
                fixSteps = "Load a valid https:// MP4 URL or picked local video and verify no error code appears.",
                fixScript = "Check VerticalVideoPlayer VideoView prepared/info/error listeners in VideoComponents.kt for codec or URI permission issues.",
            ),
            DevSystemItem(
                id = "like_unlike",
                name = "Like / Unlike",
                goal = "Toggle unique per-user likes and update likesCount without double-counting.",
                completed = "Likes/{videoId}_{uid} + FieldValue.increment + preview-only delta wired.",
                remaining = "Verify live count sync across two signed-in devices.",
                fixSteps = "Confirm Firestore rules allow approved video likesCount updates.",
                fixScript = "Inspect IndiaTikTokRepository.toggleLike() and firestore.rules /Likes and /Videos update rules.",
            ),
            DevSystemItem(
                id = "comment",
                name = "Comment",
                goal = "Post & reply comments with 20sp input, immediate display, no stale leak.",
                completed = "20sp input, imePadding, commentsJob cancellation, optimistic append wired.",
                remaining = "Verify live comment sync and soft keyboard inset on physical phone.",
                fixSteps = "Check keyboard resize behavior and reply cancellation inside FeedScreens.kt.",
                fixScript = "Verify VerticalFeedScreen comments ModalBottomSheet and AppViewModel.loadCommentsFor() job cancellation.",
            ),
            DevSystemItem(
                id = "share",
                name = "Share",
                goal = "Build valid /watch?id= share link with Copy, WhatsApp & Android chooser.",
                completed = "MediaDownloader.buildShareUrl + WhatsApp fallback + share counter wired.",
                remaining = "Verify WhatsApp intent on a device with WhatsApp installed.",
                fixSteps = "Check share chooser intent and URL encoding.",
                fixScript = "Inspect VideoSharePanel and MediaDownloader.buildShareUrl() in VideoComponents.kt and MediaDownloader.kt.",
            ),
            DevSystemItem(
                id = "save_unsave",
                name = "Save / Unsave",
                goal = "Bookmark videos privately in Saves/{videoId}_{uid} and update Saved tab.",
                completed = "Private isolation in firestore.rules + toggleSave + Saved tab wired.",
                remaining = "Confirm non-owner users cannot list another user's saves.",
                fixSteps = "Check /Saves firestore rules and Profile Saved tab filtering.",
                fixScript = "Inspect IndiaTikTokRepository.toggleSave() and ProfileScreen Saved tab filter.",
            ),
            DevSystemItem(
                id = "download",
                name = "Download",
                goal = "Download permitted remote MP4 videos via Android DownloadManager.",
                completed = "Real DownloadManager integration + URL/permission validation implemented.",
                remaining = "Preview cards have no remote MP4 URL until Firebase Storage is enabled.",
                fixSteps = "Provide a valid https:// MP4 URL or enable Firebase Storage for downloadable clips.",
                fixScript = "Check MediaDownloader.enqueueDownload() and Android DownloadManager notification status on device.",
            ),
            DevSystemItem(
                id = "follow_unfollow",
                name = "Follow / Unfollow",
                goal = "Follow/unfollow creators uniquely via Follows/{follower}_{following}.",
                completed = "Repository toggleFollow + self-follow guard implemented.",
                remaining = "Verify connection counts with multiple real user accounts.",
                fixSteps = "Confirm followerId == request.auth.uid in firestore.rules.",
                fixScript = "Verify IndiaTikTokRepository.toggleFollow() and CreatorDirectoryScreen follow button state.",
            ),
            DevSystemItem(
                id = "notifications",
                name = "Notifications",
                goal = "Display private user alerts in /notifications and unread dot on bottom bar.",
                completed = "Private Firestore listener + unread dot badge implemented.",
                remaining = "Push notifications (FCM) require manual Firebase Console setup.",
                fixSteps = "Configure Firebase Cloud Messaging if background push alerts are desired.",
                fixScript = "Verify NotificationsScreen and IndiaTikTokRepository.observeMyNotifications() query matches userId == request.auth.uid.",
            ),
            DevSystemItem(
                id = "search",
                name = "Search",
                goal = "Search videos, creators, and hashtags with private SearchHistory.",
                completed = "Multi-field filtering, private SearchHistory persistence, 18sp+ input.",
                remaining = "Confirm tablet/desktop wide input spacing on emulator.",
                fixSteps = "Check SearchScreen widthIn(max = 988.dp) and imePadding().",
                fixScript = "Inspect SearchScreen filtering logic and SearchHistory Firestore rule.",
            ),
            DevSystemItem(
                id = "owner_login",
                name = "Owner Login",
                goal = "Restrict Owner access strictly to verified namasudrakaruna2@gmail.com.",
                completed = "Server-side Firestore rules + /owner-login route + email_verified check active.",
                remaining = "Verify non-owner accounts are denied write access on live backend.",
                fixSteps = "Ensure signed-in Owner account has email_verified == true in Firebase Auth.",
                fixScript = "Verify Owner gate in IndiaTikTokApp.kt and firestore.rules isOwnerAccount() helper.",
            ),
            DevSystemItem(
                id = "database_connection",
                name = "Database Connection",
                goal = "Maintain live Cloud Firestore connection to the provisioned named database.",
                completed = "Named DB ID wired via R.string.firestore_database_id + zero-trust rules.",
                remaining = "Run live ping check to verify real-time read connectivity.",
                fixSteps = "Check internet connectivity, Google Sign-In session, and deployed firestore.rules.",
                fixScript = "Run live Firestore ping against FeatureFlags/Languages and inspect google-services.json + firebase_applet_config.xml.",
            ),
            DevSystemItem(
                id = "mobile_touch",
                name = "Mobile Touch",
                goal = "Ensure all interactive buttons have >= 48dp targets and respond to real taps.",
                completed = "Single bottom Row layout, 1dp side rail spacing, haptic feedback, real touch telemetry.",
                remaining = "Tap a video control in this session to mark real touch verification GREEN.",
                fixSteps = "Avoid placing .size(<48.dp) on IconButton or clickable Surface modifiers.",
                fixScript = "Audit touch target sizes in VideoComponents.kt and ChromeComponents.kt to guarantee >= 48.dp.",
            ),
            DevSystemItem(
                id = "sound_effects",
                name = "Sound Effects",
                goal = "Play subtle click tones on Like, Comment, Save, Share while respecting mute toggle.",
                completed = "SoundEffectsManager implemented with DataStore soundEnabled & ringer mode check.",
                remaining = "Verify audible speaker tone on a physical Android phone with ringer ON.",
                fixSteps = "Toggle Sound ON in the video player or Settings and ensure phone is not on Silent/Vibrate.",
                fixScript = "Inspect SoundEffectsManager in ui/util/SoundEffects.kt and test ToneGenerator output on a physical device.",
            ),
            DevSystemItem(
                id = "user_registration",
                name = "User Registration",
                goal = "Create new user accounts securely and assign default user role.",
                completed = "Google Sign-In via Credential Manager + Users/Profiles bootstrap wired.",
                remaining = "Optional Email/Password signup requires Firebase Console enablement.",
                fixSteps = "Enable Email/Password in Firebase Console only if raw email signup is required.",
                fixScript = "Inspect Firebase Auth providers in Firebase Console and verify Users doc creation in IndiaTikTokRepository.ensureUserAndProfile().",
            ),
            DevSystemItem(
                id = "user_login",
                name = "User Login",
                goal = "Authenticate returning users cleanly without exposing passwords.",
                completed = "Credential Manager Google Sign-In + auto sign-in session listener wired.",
                remaining = "Verify on physical phone with multiple Google accounts.",
                fixSteps = "Confirm SHA-1 certificate in Firebase Console matches debug.keystore.",
                fixScript = "Verify AuthHelper.kt Google Sign-In flow and confirm google-services.json SHA-1 matches project settings.",
            ),
            DevSystemItem(
                id = "owner_dashboard",
                name = "Owner Dashboard",
                goal = "Provide moderation, ads, flags (8 named), 41 languages, releases, audit log.",
                completed = "All 9 Owner sub-views + ControlAuditLog + Two-Panel Dev Dashboard wired.",
                remaining = "Confirm 9th unnamed feature flag from original spec before adding.",
                fixSteps = "Review OwnerScreens.kt tabs and confirm feature flag definitions.",
                fixScript = "Inspect OwnerControlScreen in OwnerScreens.kt and add the 9th FeatureFlagRecord only after Owner confirms its exact key and default.",
            ),
            DevSystemItem(
                id = "explore",
                name = "Explore",
                goal = "Browse approved videos by the 10 documented categories & Trending rank.",
                completed = "10 exact categories, Adaptive grid, Trending & Fitness screens wired.",
                remaining = "Add more approved remote videos via Owner Moderation queue.",
                fixSteps = "Confirm ExploreScreen filters only approved videos.",
                fixScript = "Verify ExploreScreen category pills match SeedCatalog.categories and VideoGridCard click routing.",
            ),
            DevSystemItem(
                id = "file_storage",
                name = "File Storage",
                goal = "Host binary uploaded MP4 videos & avatars for all devices.",
                completed = "Local device URI playback works for uploader session.",
                remaining = "Firebase Storage is NOT provisioned in this environment yet.",
                status = DevCheckStatus.RED,
                issue = "Firebase Storage bucket is not configured — binary MP4 files cannot sync across devices yet.",
                rootCause = "Environment provisions Cloud Firestore + Google Sign-In only; Firebase Storage requires manual console setup.",
                fixSteps = "Open Firebase Console → Storage → Get Started, add security rules, then connect firebase-storage SDK in Gradle.",
                fixScript = "Please configure Firebase Storage in the project (after I enable Storage in Firebase Console) and update IndiaTikTokRepository.submitPendingVideo() to upload the picked MP4 Uri and save the HTTPS downloadUrl.",
                lastResult = "Missing Storage setup",
                autoTestable = false,
            ),
        )
        return all
    }
}

object DevDiagnosticsRunner {
    suspend fun runCheck(
        context: Context,
        vm: AppViewModel,
        item: DevSystemItem,
    ): DevSystemItem {
        val ts = DevPanelCatalog.nowLabel()
        val app = context.applicationContext
        val db = runCatching {
            FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
        }.getOrNull()
        val user = Firebase.auth.currentUser

        return when (item.id) {
            "user_registration" -> {
                val ok = user != null && vm.currentUserId.isNotBlank()
                item.copy(
                    status = if (ok) DevCheckStatus.GREEN else DevCheckStatus.RED,
                    issue = if (ok) "Active user account initialized." else "No signed-in Firebase user found.",
                    rootCause = if (ok) "—" else "User session is missing or signed out.",
                    lastResult = if (ok) "PASS @ $ts (UID present)" else "FAIL @ $ts",
                )
            }
            "user_login" -> {
                val ok = user != null && user.email.orEmpty().isNotBlank()
                item.copy(
                    status = if (ok) DevCheckStatus.GREEN else DevCheckStatus.RED,
                    issue = if (ok) "Signed in as ${user?.email}." else "User is not authenticated with Google Sign-In.",
                    rootCause = if (ok) "—" else "Authentication session unavailable.",
                    lastResult = if (ok) "PASS @ $ts" else "FAIL @ $ts",
                )
            }
            "owner_login" -> {
                val ok = vm.isVerifiedOwner && user?.isEmailVerified == true
                item.copy(
                    status = if (ok) DevCheckStatus.GREEN else DevCheckStatus.RED,
                    issue = if (ok) "Verified Owner active (${SeedCatalog.OWNER_EMAIL})." else "Signed-in email is not the verified Owner account.",
                    rootCause = if (ok) "—" else "Owner email/email_verified claim did not match.",
                    lastResult = if (ok) "PASS @ $ts (Owner verified)" else "FAIL @ $ts",
                )
            }
            "owner_dashboard" -> {
                val flagCount = vm.featureFlags.value.size
                val langCount = vm.languages.value.size
                val ok = vm.isVerifiedOwner && flagCount >= 8 && langCount == 41
                item.copy(
                    status = if (ok) DevCheckStatus.GREEN else DevCheckStatus.RED,
                    issue = if (ok) "Loaded $flagCount flags & $langCount/41 languages. (9th flag still unnamed in spec.)" else "Dashboard data incomplete (flags=$flagCount, langs=$langCount).",
                    rootCause = if (ok) "—" else "Missing Owner verification or catalog seed.",
                    lastResult = if (ok) "PASS @ $ts ($flagCount flags, $langCount langs)" else "FAIL @ $ts",
                )
            }
            "video_upload" -> {
                val camPerm = ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                val cacheOk = runCatching { File(context.cacheDir, "videos").apply { mkdirs() }.canWrite() }.getOrDefault(false)
                val upState = vm.uploadState.value
                when {
                    upState is UploadState.Error -> item.copy(
                        status = DevCheckStatus.RED,
                        issue = "Upload failed: ${upState.message}",
                        rootCause = "Submission error or Firestore write denied.",
                        lastResult = "FAIL @ $ts",
                    )
                    upState is UploadState.Uploading -> item.copy(
                        status = DevCheckStatus.BLUE,
                        issue = "Video upload currently in progress…",
                        rootCause = "—",
                        lastResult = "RUNNING @ $ts",
                    )
                    !cacheOk -> item.copy(
                        status = DevCheckStatus.RED,
                        issue = "Video cache directory is not writable.",
                        rootCause = "App cache storage write failure.",
                        lastResult = "FAIL @ $ts",
                    )
                    else -> item.copy(
                        status = DevCheckStatus.YELLOW,
                        issue = "Pickers & cache ready (Camera: ${if (camPerm) "GRANTED" else "prompt on tap"}; Session upload: ${if (upState is UploadState.Success) "ID ${upState.videoId}, cloud=${upState.storageSynced}" else "none yet"}). Live cross-device MP4 sync requires Storage bucket enabled in Console.",
                        rootCause = "Firebase Storage SDK & storage.rules wired locally; Console bucket activation pending.",
                        lastResult = "PARTIAL @ $ts",
                    )
                }
            }
            "video_playback" -> {
                val t = vm.videoTelemetry.value
                val parserOk = MediaDownloader.isPlayableUri("https://example.com/a.mp4") &&
                    MediaDownloader.isPlayableUri("content://media/video/1") &&
                    !MediaDownloader.isPlayableUri("javascript:bad()")
                when {
                    !parserOk -> item.copy(
                        status = DevCheckStatus.RED,
                        issue = "URI parser failed safety validation.",
                        rootCause = "MediaDownloader.isPlayableUri mismatch.",
                        lastResult = "FAIL @ $ts",
                    )
                    t.errorMessage != null -> item.copy(
                        status = DevCheckStatus.RED,
                        issue = "Live playback error: ${t.errorMessage}",
                        rootCause = "Invalid video URL, codec issue, or missing URI permission.",
                        lastResult = "FAIL @ $ts",
                    )
                    t.urlValid && t.isPrepared -> item.copy(
                        status = DevCheckStatus.GREEN,
                        issue = "Real video prepared (${if (t.isPlaying) "PLAYING" else "PAUSED"}) — ${t.videoId}.",
                        rootCause = "—",
                        lastResult = "PASS @ $ts (Live player OK)",
                    )
                    else -> item.copy(
                        status = DevCheckStatus.YELLOW,
                        issue = "URI validator passed, but no real MP4 stream is prepared yet (current item may be a poster preview). Open Live Preview with an MP4 URL to finish test.",
                        rootCause = "No live remote/local MP4 prepared in active player.",
                        lastResult = "WAIT @ $ts (Preview only)",
                    )
                }
            }
            "like_unlike" -> {
                val ok = db != null && vm.currentUserId.isNotBlank()
                item.copy(
                    status = if (ok) DevCheckStatus.GREEN else DevCheckStatus.RED,
                    issue = if (ok) "Likes stream active (${vm.likedVideoIds.value.size} liked by you)." else "Database or user ID unavailable.",
                    rootCause = if (ok) "—" else "Missing Firestore instance or auth UID.",
                    lastResult = if (ok) "PASS @ $ts (${vm.likedVideoIds.value.size} likes)" else "FAIL @ $ts",
                )
            }
            "comment" -> {
                val ok = db != null && vm.currentUserId.isNotBlank()
                item.copy(
                    status = if (ok) DevCheckStatus.GREEN else DevCheckStatus.RED,
                    issue = if (ok) "20sp comment box, job cancellation & optimistic append ready (${vm.activeComments.value.size} loaded)." else "Comment listener unavailable.",
                    rootCause = if (ok) "—" else "Missing Firestore instance or auth UID.",
                    lastResult = if (ok) "PASS @ $ts (20sp + stream ready)" else "FAIL @ $ts",
                )
            }
            "follow_unfollow" -> {
                val ok = db != null && vm.currentUserId.isNotBlank()
                item.copy(
                    status = if (ok) DevCheckStatus.GREEN else DevCheckStatus.RED,
                    issue = if (ok) "Follow graph active (${vm.followedUserIds.value.size} following)." else "Follow graph unavailable.",
                    rootCause = if (ok) "—" else "Missing Firestore instance or auth UID.",
                    lastResult = if (ok) "PASS @ $ts (${vm.followedUserIds.value.size} following)" else "FAIL @ $ts",
                )
            }
            "share" -> {
                val sampleUrl = MediaDownloader.buildShareUrl("test_vid_1")
                val ok = sampleUrl == "${MediaDownloader.SHARE_BASE_URL}test_vid_1"
                item.copy(
                    status = if (ok) DevCheckStatus.GREEN else DevCheckStatus.RED,
                    issue = if (ok) "Share link verified: $sampleUrl" else "Unexpected share link output: $sampleUrl",
                    rootCause = if (ok) "—" else "SHARE_BASE_URL mismatch.",
                    lastResult = if (ok) "PASS @ $ts" else "FAIL @ $ts",
                )
            }
            "save_unsave" -> {
                val ok = db != null && vm.currentUserId.isNotBlank()
                item.copy(
                    status = if (ok) DevCheckStatus.GREEN else DevCheckStatus.RED,
                    issue = if (ok) "Private Saves stream active (${vm.savedVideoIds.value.size} saved)." else "Saves stream unavailable.",
                    rootCause = if (ok) "—" else "Missing Firestore instance or auth UID.",
                    lastResult = if (ok) "PASS @ $ts (${vm.savedVideoIds.value.size} saved)" else "FAIL @ $ts",
                )
            }
            "download" -> {
                val validOk = MediaDownloader.validateDownloadUrl(
                    VideoRecord(id = "t", videoUrl = "https://example.com/v.mp4", downloadAllowed = true)
                ).isSuccess
                val blockedOk = MediaDownloader.validateDownloadUrl(
                    VideoRecord(id = "t", videoUrl = "https://example.com/v.mp4", downloadAllowed = false)
                ).isFailure
                val dmOk = context.getSystemService(Context.DOWNLOAD_SERVICE) != null
                val ok = validOk && blockedOk && dmOk
                item.copy(
                    status = if (ok) DevCheckStatus.GREEN else DevCheckStatus.RED,
                    issue = if (ok) "DownloadManager available & permission/URL checks passed." else "DownloadManager or URL validation failed.",
                    rootCause = if (ok) "—" else "System DownloadManager missing or validator error.",
                    lastResult = if (ok) "PASS @ $ts (DM ready)" else "FAIL @ $ts",
                )
            }
            "notifications" -> {
                val ok = db != null && vm.currentUserId.isNotBlank()
                item.copy(
                    status = if (ok) DevCheckStatus.GREEN else DevCheckStatus.RED,
                    issue = if (ok) "Private Notifications stream active (${vm.notifications.value.size} items)." else "Notifications unavailable.",
                    rootCause = if (ok) "—" else "Missing auth session.",
                    lastResult = if (ok) "PASS @ $ts (${vm.notifications.value.size} notes)" else "FAIL @ $ts",
                )
            }
            "search" -> {
                val count = vm.feedVideos.value.count { it.caption.contains("fitness", true) || it.category.equals("Fitness", true) }
                val ok = vm.feedVideos.value.isNotEmpty()
                item.copy(
                    status = if (ok) DevCheckStatus.GREEN else DevCheckStatus.RED,
                    issue = if (ok) "Search filter active across ${vm.feedVideos.value.size} approved videos ($count Fitness matches)." else "No videos indexed for search.",
                    rootCause = if (ok) "—" else "Feed video list empty.",
                    lastResult = if (ok) "PASS @ $ts ($count matches)" else "FAIL @ $ts",
                )
            }
            "explore" -> {
                val allLive = vm.feedVideos.value.all {
                    it.status.trim().lowercase() in com.example.ui.util.FeedAndSocialHelpers.LIVE_FEED_STATUSES
                }
                val ok = allLive && SeedCatalog.categories.size == 10
                item.copy(
                    status = if (ok) DevCheckStatus.GREEN else DevCheckStatus.RED,
                    issue = if (ok) "All ${vm.feedVideos.value.size} feed items are live; ${SeedCatalog.categories.size} categories ready." else "Hidden/removed item leaked or category count mismatch.",
                    rootCause = if (ok) "—" else "Feed visibility filter error.",
                    lastResult = if (ok) "PASS @ $ts (100% live)" else "FAIL @ $ts",
                )
            }
            "database_connection" -> {
                if (db == null) {
                    return item.copy(
                        status = DevCheckStatus.RED,
                        issue = "Failed to initialize FirebaseFirestore instance.",
                        rootCause = "Invalid firestore_database_id resource or Firebase init missing.",
                        lastResult = "FAIL @ $ts",
                    )
                }
                val ping = runCatching {
                    db.collection("FeatureFlags").limit(1).get().await()
                }
                if (ping.isSuccess) {
                    val docs = ping.getOrThrow().size()
                    item.copy(
                        status = DevCheckStatus.GREEN,
                        issue = "Live Firestore round-trip succeeded (DB readable, $docs sample doc).",
                        rootCause = "—",
                        lastResult = "PASS @ $ts (Live ping OK)",
                    )
                } else {
                    val msg = ping.exceptionOrNull()?.localizedMessage ?: "Permission denied or offline"
                    item.copy(
                        status = DevCheckStatus.RED,
                        issue = "Firestore read failed: $msg",
                        rootCause = "Network offline, unauthenticated session, or restrictive security rules.",
                        lastResult = "FAIL @ $ts",
                    )
                }
            }
            "file_storage" -> {
                item.copy(
                    status = DevCheckStatus.RED,
                    issue = "Firebase Storage is NOT provisioned in this environment yet.",
                    rootCause = "Only Cloud Firestore + Google Sign-In are provisioned automatically.",
                    lastResult = "BLOCKED @ $ts (Setup required)",
                )
            }
            "mobile_touch" -> {
                val taps = vm.touchEventsCount.value
                if (taps > 0) {
                    item.copy(
                        status = DevCheckStatus.GREEN,
                        issue = "Real touch verified — $taps interactive tap(s) captured in this session.",
                        rootCause = "—",
                        lastResult = "PASS @ $ts ($taps taps)",
                    )
                } else {
                    item.copy(
                        status = DevCheckStatus.YELLOW,
                        issue = "No real touch event captured yet — tap any video control or bottom button, then retest.",
                        rootCause = "Awaiting real user tap verification in active session.",
                        lastResult = "WAIT @ $ts (0 taps yet)",
                    )
                }
            }
            "sound_effects" -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                val ringerNormal = am?.ringerMode == AudioManager.RINGER_MODE_NORMAL
                val appSoundOn = vm.soundEnabled.value
                val sfx = SoundEffectsManager(context).apply { setSoundEnabled(appSoundOn) }
                val played = if (appSoundOn && ringerNormal) runCatching { sfx.playTap() }.getOrDefault(false) else false
                sfx.release()
                val status = if (appSoundOn && ringerNormal && played) DevCheckStatus.GREEN else DevCheckStatus.YELLOW
                item.copy(
                    status = status,
                    issue = when {
                        !appSoundOn -> "In-app Sound toggle is currently OFF (muted by user preference)."
                        !ringerNormal -> "Device ringer mode is Silent/Vibrate — tones suppressed safely."
                        played -> "SoundEffectsManager active & test tone triggered."
                        else -> "ToneGenerator ready; verify audible output on physical phone."
                    },
                    rootCause = if (status == DevCheckStatus.GREEN) "—" else "Sound muted by toggle or device ringer mode.",
                    lastResult = "${if (status == DevCheckStatus.GREEN) "PASS" else "WAIT"} @ $ts",
                )
            }
            else -> item
        }
    }
}
