package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.CopyrightClaimRecord
import com.example.data.FirebaseStorageHelper
import com.example.data.SeedCatalog
import com.example.data.LastUploadLogRecord
import com.example.data.UiState
import com.example.data.UploadCrashLogStore
import com.example.data.UploadStepLog
import com.example.data.UploadStepStatus
import com.example.data.VideoRecord
import com.example.ui.viewmodel.UploadState
import com.example.ui.viewmodel.canNavigateHomeAfterUpload
import com.example.ui.components.IndiaTikTokLogo
import com.example.ui.components.IndiaTikTokLogoHeader
import com.example.ui.components.IndiaTikTokLogoSize
import com.example.ui.components.VideoGridCard
import com.example.ui.components.formatCount
import com.example.ui.navigation.AppRoute
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.CrimsonSoft
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.NoirBackground
import com.example.ui.theme.NoirBorder
import com.example.ui.theme.NoirSurfaceElevated
import com.example.ui.theme.NoirTextMuted
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.NoirTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.util.FeedAndSocialHelpers
import com.example.ui.util.MediaPickerHelper
import com.example.ui.util.MusicClipHelper
import com.example.ui.util.MusicPreviewPlayer
import com.example.ui.util.ResolvedMediaMeta
import com.example.ui.util.formatDurationSeconds
import com.example.ui.viewmodel.AppViewModel

// /profile
@Composable
fun ProfileScreen(
    vm: AppViewModel,
    onNavigate: (AppRoute, String) -> Unit,
    onSignOut: () -> Unit,
    onOpenDevPanel: (() -> Unit)? = null,
) {
    val userState by vm.currentUser.collectAsState()
    val myVideosState by vm.myVideos.collectAsState()
    val savedIds by vm.savedVideoIds.collectAsState()
    val followedIds by vm.followedUserIds.collectAsState()
    val myFollowers by vm.myFollowers.collectAsState()
    val allVideos by vm.feedVideos.collectAsState()
    val profiles by vm.profiles.collectAsState()

    val user = (userState as? UiState.Success)?.data
    val myProfile = profiles.firstOrNull { it.userId == vm.currentUserId }
    val myVideos = (myVideosState as? UiState.Success)?.data.orEmpty()
    val savedVideos = allVideos.filter { it.id in savedIds }
    val profileContext = LocalContext.current
    LaunchedEffect(profileContext) {
        UploadCrashLogStore.init(profileContext.applicationContext)
    }
    val emailVerified by vm.isEmailVerified.collectAsState()
    val lastUploadLog by vm.lastPersistedUploadLog.collectAsState()
    val myCopyrightClaims by vm.myCopyrightClaims.collectAsState()
    val copyrightError by vm.copyrightError.collectAsState()
    val isPermittedDeveloper by vm.isPermittedDeveloper.collectAsState()
    val listState = rememberLazyListState()
    val profileScope = rememberCoroutineScope()
    val myHandle = user?.username?.takeIf { it.isNotBlank() } ?: vm.currentUserEmail.substringBefore("@")
    var tab by remember { mutableStateOf("Videos") }
    var deleteTarget by remember { mutableStateOf<VideoRecord?>(null) }
    var appealTarget by remember { mutableStateOf<CopyrightClaimRecord?>(null) }
    var appealText by remember { mutableStateOf("") }
    var appealError by remember { mutableStateOf<String?>(null) }

    appealTarget?.let { claim ->
        AlertDialog(
            onDismissRequest = { appealTarget = null; appealError = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Appeal Copyright Claim", color = NoirTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Explain why your upload \"${claim.duplicateCaption.take(80)}\" is original or authorized. Your message goes directly to the Owner for review.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextSecondary,
                    )
                    NoirInputField(
                        value = appealText,
                        onValueChange = { appealText = it; appealError = null },
                        labelText = "Your appeal / dispute message",
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("copyright_appeal_input"),
                    )
                    appealError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = CrimsonPrimary)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (appealText.trim().length < 5) {
                            appealError = "Enter at least 5 characters."
                            return@Button
                        }
                        vm.submitCopyrightAppeal(claim.id, appealText) { ok, msg ->
                            if (ok) {
                                appealTarget = null
                                appealText = ""
                                appealError = null
                            } else {
                                appealError = msg
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.height(48.dp).testTag("copyright_appeal_submit_button"),
                ) { Text("Send Appeal") }
            },
            dismissButton = {
                TextButton(onClick = { appealTarget = null; appealError = null }) {
                    Text("Cancel", color = NoirTextSecondary)
                }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Delete your ${if (target.mediaType.equals("photo", true)) "photo" else "video"}?", color = NoirTextPrimary) },
            text = {
                Text(
                    "\"${target.caption.take(80)}\" will be removed from your uploads" +
                        if (target.storageSynced) " and Firebase Storage." else ".",
                    color = NoirTextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deleteMyMedia(target)
                        deleteTarget = null
                    },
                    modifier = Modifier.testTag("confirm_delete_my_media_button"),
                ) { Text("Delete", color = CrimsonPrimary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel", color = NoirTextSecondary) }
            },
        )
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IndiaTikTokLogo(
                        size = IndiaTikTokLogoSize.SMALL,
                        showBorder = true,
                        testTag = "profile_logo",
                    )
                    Surface(
                        color = CrimsonPrimary,
                        shape = CircleShape,
                        modifier = Modifier.size(72.dp),
                    ) {
                        val avatarUrl = myProfile?.avatarUrl.orEmpty()
                        if (FirebaseStorageHelper.isRemoteHttpsUrl(avatarUrl)) {
                            AsyncImage(
                                model = avatarUrl,
                                contentDescription = "Profile photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    (user?.displayName ?: vm.currentUserDisplayName).take(1).uppercase(),
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = NoirTextPrimary,
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(user?.displayName ?: vm.currentUserDisplayName, style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
                        if (vm.isVerifiedOwner) Icon(Icons.Filled.Verified, null, tint = CrimsonPrimary, modifier = Modifier.size(20.dp))
                    }
                    Text("@${user?.username ?: vm.currentUserEmail.substringBefore("@")}", style = MaterialTheme.typography.bodyMedium, color = NoirTextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = CrimsonSoft, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = when {
                                    vm.isVerifiedOwner -> "ROLE: OWNER"
                                    isPermittedDeveloper -> "ROLE: DEVELOPER"
                                    else -> "ROLE: ${(user?.role ?: "user").uppercase()}"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = CrimsonPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                        Surface(
                            color = (if (emailVerified) SuccessGreen else WarningAmber).copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.testTag("profile_email_verify_badge"),
                        ) {
                            Text(
                                text = if (emailVerified) "EMAIL VERIFIED" else "EMAIL UNVERIFIED",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (emailVerified) SuccessGreen else WarningAmber,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                        Surface(
                            color = NoirBackground,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, CrimsonPrimary.copy(alpha = 0.5f)),
                            modifier = Modifier.testTag("profile_version_badge"),
                        ) {
                            Text(
                                text = "v18",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = NoirTextPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    val gridScrollIndex = 1
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        StatPill("Videos", formatCount(myVideos.size.toLong()), testTag = "profile_stat_videos") {
                            tab = "Videos"
                            profileScope.launch { listState.animateScrollToItem(gridScrollIndex) }
                        }
                        StatPill("Followers", formatCount(myFollowers.size.toLong()), testTag = "profile_stat_followers") {
                            onNavigate(AppRoute.CREATOR_CONNECTIONS, "$myHandle|followers")
                        }
                        StatPill("Following", formatCount(followedIds.size.toLong()), testTag = "profile_stat_following") {
                            onNavigate(AppRoute.CREATOR_CONNECTIONS, "$myHandle|following")
                        }
                        StatPill("Saved", formatCount(savedIds.size.toLong()), testTag = "profile_stat_saved") {
                            tab = "Saved"
                            profileScope.launch { listState.animateScrollToItem(gridScrollIndex) }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onNavigate(AppRoute.SETUP, "") },
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Filled.Edit, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Edit Profile")
                        }
                        OutlinedButton(
                            onClick = { onNavigate(AppRoute.SETTINGS, "") },
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Filled.Settings, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Settings")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onNavigate(AppRoute.STUDIO, "") },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) { Text("Creator Center") }
                        if (vm.isVerifiedOwner) {
                            OutlinedButton(
                                onClick = { onNavigate(AppRoute.OWNER, "") },
                                border = BorderStroke(1.dp, CrimsonPrimary),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Owner Panel", color = CrimsonPrimary) }
                        } else if (isPermittedDeveloper && onOpenDevPanel != null) {
                            OutlinedButton(
                                onClick = onOpenDevPanel,
                                border = BorderStroke(1.dp, InfoBlue),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("profile_developer_panel_button"),
                            ) { Text("Dev Panel", color = InfoBlue) }
                        }
                    }
                }
            }
        }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            ) {
                listOf("Videos", "Saved", "Copyright").forEach { name ->
                    val selected = tab == name
                    val label = when (name) {
                        "Saved" -> "Saved (Private)"
                        "Copyright" -> if (myCopyrightClaims.isNotEmpty()) "Copyright (${myCopyrightClaims.size})" else "Copyright"
                        else -> "My Videos"
                    }
                    Surface(
                        onClick = { tab = name },
                        color = if (selected) CrimsonPrimary else NoirSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp).testTag("profile_tab_${name.lowercase()}"),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) NoirTextPrimary else NoirTextSecondary,
                            )
                        }
                    }
                }
            }
        }
        if (tab == "Copyright") {
            copyrightError?.let { err ->
                item {
                    Surface(
                        color = CrimsonPrimary.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CrimsonPrimary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(err, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary, modifier = Modifier.padding(12.dp))
                    }
                }
            }
            if (myCopyrightClaims.isEmpty()) {
                item {
                    Surface(
                        color = NoirSurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Filled.Verified, null, tint = SuccessGreen, modifier = Modifier.size(32.dp))
                            Text("No copyright claims", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                            Text(
                                "Using the same song never triggers a claim. Claims only apply if a different creator re-uploads the exact same video.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                items(myCopyrightClaims, key = { "cr_${it.id}" }) { claim ->
                    val isOriginalOwner = claim.originalUserId == vm.currentUserId
                    val statusColor = when (claim.status) {
                        "approved" -> CrimsonPrimary
                        "rejected" -> SuccessGreen
                        else -> WarningAmber
                    }
                    val statusText = when (claim.status) {
                        "approved" -> "APPROVED (DUPLICATE BLOCKED)"
                        "rejected" -> "REJECTED (VIDEO PUBLIC)"
                        else -> "Copyright Claim - Under Review"
                    }
                    Surface(
                        color = NoirSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth().testTag("profile_copyright_claim_${claim.id}"),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    if (isOriginalOwner) "You are Original Creator" else "Claim on Your Upload",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isOriginalOwner) InfoBlue else WarningAmber,
                                )
                                Text(
                                    "${claim.frameSimilarityPct}% match",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = InfoBlue,
                                )
                            }
                            Text(statusText, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = statusColor)
                            if (isOriginalOwner) {
                                Text(
                                    "Your video: \"${claim.originalCaption.take(90)}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NoirTextPrimary,
                                )
                                Text(
                                    "Duplicate by @${claim.duplicateCreatorUsername}: \"${claim.duplicateCaption.take(90)}\" (${claim.duplicateDurationSec}s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NoirTextSecondary,
                                )
                            } else {
                                Text(
                                    "Your upload: \"${claim.duplicateCaption.take(90)}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NoirTextPrimary,
                                )
                                Text(
                                    "Matched earlier video by @${claim.originalCreatorUsername}: \"${claim.originalCaption.take(90)}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NoirTextSecondary,
                                )
                            }
                            if (claim.appealMessage.isNotBlank()) {
                                Text("Appeal sent: ${claim.appealMessage}", style = MaterialTheme.typography.labelSmall, color = InfoBlue)
                            }
                            if (claim.ownerDecisionNote.isNotBlank()) {
                                Text("Owner note: ${claim.ownerDecisionNote}", style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
                            }
                            if (!isOriginalOwner && claim.status == "under_review") {
                                OutlinedButton(
                                    onClick = {
                                        appealTarget = claim
                                        appealText = claim.appealMessage
                                        appealError = null
                                    },
                                    border = BorderStroke(1.dp, InfoBlue),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_copyright_appeal_${claim.id}"),
                                ) {
                                    Text(
                                        if (claim.appealMessage.isBlank()) "Send Appeal / Dispute" else "Update Appeal Message",
                                        color = InfoBlue,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
        val list = if (tab == "Saved") savedVideos else myVideos
        if (list.isEmpty()) {
            item {
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.VideoLibrary, null, tint = NoirTextMuted, modifier = Modifier.size(32.dp))
                        Text(
                            if (tab == "Saved") "No private saved videos yet" else "No uploads yet — create your first short",
                            color = NoirTextSecondary,
                        )
                    }
                }
            }
        } else if (tab == "Saved") {
            items(savedVideos.chunked(2), key = { row -> row.joinToString("_") { it.id } }) { rowVideos ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowVideos.forEach { v ->
                        Box(modifier = Modifier.weight(1f)) {
                            VideoGridCard(
                                video = v,
                                onClick = { onNavigate(AppRoute.WATCH, v.id) },
                            )
                            Surface(
                                color = Color(0xBB09090A),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, Color(0x55FFFFFF)),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .testTag("saved_unsave_surface_${v.id}"),
                            ) {
                                IconButton(
                                    onClick = { vm.toggleSave(v.id) },
                                    modifier = Modifier.testTag("saved_unsave_${v.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.BookmarkRemove,
                                        contentDescription = "Remove from saved videos",
                                        tint = CrimsonPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (rowVideos.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            items(myVideos.chunked(2), key = { row -> "my_" + row.joinToString("_") { it.id } }) { rowVideos ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowVideos.forEach { v ->
                        Box(modifier = Modifier.weight(1f)) {
                            VideoGridCard(
                                video = v,
                                onClick = { onNavigate(AppRoute.WATCH, v.id) },
                            )
                            Surface(
                                color = Color(0xCC09090A),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(
                                    0.8.dp,
                                    when (v.status) {
                                        "approved" -> SuccessGreen.copy(alpha = 0.7f)
                                        "pending" -> WarningAmber.copy(alpha = 0.7f)
                                        else -> CrimsonPrimary.copy(alpha = 0.7f)
                                    },
                                ),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 8.dp, top = 34.dp),
                            ) {
                                Text(
                                    text = v.status.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = when (v.status) {
                                        "approved" -> SuccessGreen
                                        "pending" -> WarningAmber
                                        else -> CrimsonPrimary
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            if (v.copyrightStatus == "under_review" || v.copyrightStatus == "blocked") {
                                Surface(
                                    color = Color(0xDD09090A),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(0.8.dp, CrimsonPrimary),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(start = 8.dp, top = 58.dp),
                                ) {
                                    Text(
                                        text = if (v.copyrightStatus == "blocked") "BLOCKED" else "REVIEW",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = CrimsonPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            if (v.userId == vm.currentUserId || vm.isVerifiedOwner) {
                                Surface(
                                    color = Color(0xBB09090A),
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, Color(0x55FFFFFF)),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp),
                                ) {
                                    IconButton(
                                        onClick = { deleteTarget = v },
                                        modifier = Modifier.testTag("delete_my_media_${v.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Delete my upload",
                                            tint = NoirTextPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (rowVideos.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        }
        item {
            OutlinedButton(
                onClick = onSignOut,
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }
}

@Composable
private fun StatPill(
    label: String,
    value: String,
    testTag: String = "",
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .widthIn(min = 64.dp)
            .heightIn(min = 48.dp)
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = NoirTextPrimary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
        }
    }
}

// /upload — Free-to-use Video & Photo uploads via zero-permission Photo Picker, Files, or Camera
@Composable
fun UploadVideoScreen(
    vm: AppViewModel,
    onUploadLockChanged: (Boolean) -> Unit = {},
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localAudioPlayer = remember(context) { MusicPreviewPlayer(context.applicationContext, scope) }
    val localAudioPlayback by localAudioPlayer.state.collectAsState()
    DisposableEffect(localAudioPlayer) {
        onDispose { localAudioPlayer.release() }
    }

    val selectedLang by vm.selectedLanguage.collectAsState()
    val uploadState by vm.uploadState.collectAsState()
    val stepLog by vm.uploadStepLog.collectAsState()
    val liveAuthUid = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid }.getOrNull().orEmpty().trim()
    val isLoggedIn = vm.currentUserId.isNotBlank() && liveAuthUid.isNotBlank()
    val ownerConfig by vm.ownerControlConfig.collectAsState()
    val uploadsPaused = !ownerConfig.videoUploadsEnabled && !vm.isVerifiedOwner
    val musicPaused = !ownerConfig.musicLibraryEnabled && !vm.isVerifiedOwner
    val selectedMusic by vm.selectedMusicForUpload.collectAsState()
    var showMusicPicker by remember { mutableStateOf(false) }
    var showInAppCamera by remember { mutableStateOf(false) }
    var pickedUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedUri by remember { mutableStateOf<Uri?>(pickedUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }) }
    var pickedMeta by remember { mutableStateOf<ResolvedMediaMeta?>(null) }
    var pickedValidationError by remember { mutableStateOf<String?>(null) }
    var pickerLaunchError by remember { mutableStateOf<String?>(null) }
    var pickedSource by rememberSaveable { mutableStateOf("") }
    var pickedLocalAudio by remember { mutableStateOf<ResolvedMediaMeta?>(null) }
    var localAudioError by remember { mutableStateOf<String?>(null) }
    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var isInspectingMedia by remember { mutableStateOf(false) }
    var caption by rememberSaveable { mutableStateOf("") }
    var hashtags by rememberSaveable { mutableStateOf("#kabrazo #mumbai") }
    var category by rememberSaveable { mutableStateOf(SeedCatalog.categories.first()) }
    var language by rememberSaveable { mutableStateOf(selectedLang) }
    var posterKey by rememberSaveable { mutableStateOf("mumbai") }
    var downloadAllowed by rememberSaveable { mutableStateOf(true) }
    var previewPlaying by remember { mutableStateOf(true) }
    var previewMediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var musicVolumePct by remember(selectedMusic?.id) {
        mutableIntStateOf(com.example.ui.util.CameraRecordingHelper.clampVolumePct(selectedMusic?.musicVolumePct ?: 100))
    }
    var originalAudioVolumePct by remember(selectedMusic?.id) {
        mutableIntStateOf(com.example.ui.util.CameraRecordingHelper.clampVolumePct(selectedMusic?.originalAudioVolumePct ?: 100))
    }

    val mediaLabel = "Video"
    val modeMimeTypes = MediaPickerHelper.VIDEO_MIME_TYPES

    fun acceptPickedUri(uri: Uri, source: String) {
        pickerLaunchError = null
        pickedValidationError = null
        isInspectingMedia = true
        val appContext = context.applicationContext
        scope.launch {
            try {
                val meta = MediaPickerHelper.queryResolvedMediaMetaAsync(
                    context = appContext,
                    uri = uri,
                    fallbackMime = "video/mp4",
                    sourceLabel = source,
                    readDuration = false,
                )
                val isImageSelection = meta.mimeType.trim().lowercase().startsWith("image/") ||
                    MediaPickerHelper.isSupportedPhoto(meta.mimeType, meta.fileName)
                if (isImageSelection) {
                    val msg = FirebaseStorageHelper.VIDEO_ONLY_MESSAGE
                    pickedUri = null
                    pickedUriString = null
                    pickedMeta = null
                    pickedSource = ""
                    pickedValidationError = msg
                    pickerLaunchError = msg
                    UploadCrashLogStore.saveStepSync(
                        context = appContext,
                        stepNumber = 2,
                        stepTitle = "Video file read?",
                        status = "FAIL",
                        detail = "Image rejected: ${meta.fileName} (${meta.mimeType})",
                        errorCode = "VIDEO_ONLY",
                        errorMessage = msg,
                    )
                    vm.showFeedbackMessage(msg)
                    return@launch
                }
                val check = FirebaseStorageHelper.validateUploadSizeAndMime(
                    mimeType = meta.mimeType,
                    sizeBytes = meta.sizeBytes,
                    isAvatar = false,
                    fileName = meta.fileName,
                )
                val modeMismatch = if (!MediaPickerHelper.isSupportedVideo(meta.mimeType, meta.fileName)) {
                    "${FirebaseStorageHelper.VIDEO_ONLY_MESSAGE} (${meta.fileName} is not a supported video: MP4, MOV, WEBM, 3GP, MKV)."
                } else {
                    null
                }
                pickedUri = uri
                pickedUriString = uri.toString()
                pickedMeta = meta
                pickedSource = source
                pickedValidationError = modeMismatch ?: check.exceptionOrNull()?.localizedMessage
                if (pickedValidationError != null) {
                    vm.showFeedbackMessage(pickedValidationError!!)
                }
                vm.resetUploadState()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = MediaPickerHelper.formatUploadThrowable(t, "Unable to read the selected file.")
                pickerLaunchError = err
                pickedValidationError = err
                vm.showFeedbackMessage(err)
            } finally {
                isInspectingMedia = false
            }
        }
    }

    fun acceptPickedAudioUri(uri: Uri, source: String) {
        pickerLaunchError = null
        localAudioError = null
        val appContext = context.applicationContext
        scope.launch {
            try {
                val meta = MediaPickerHelper.queryResolvedMediaMetaAsync(
                    context = appContext,
                    uri = uri,
                    fallbackMime = "audio/mpeg",
                    sourceLabel = source,
                    readDuration = false,
                )
                val check = FirebaseStorageHelper.validateMusicAudio(
                    mimeType = meta.mimeType,
                    sizeBytes = meta.sizeBytes,
                    fileName = meta.fileName,
                )
                if (check.isFailure) {
                    localAudioPlayer.stop()
                    pickedLocalAudio = meta
                    localAudioError = check.exceptionOrNull()?.localizedMessage
                } else {
                    pickedLocalAudio = meta
                    localAudioError = null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                localAudioPlayer.stop()
                localAudioError = MediaPickerHelper.formatUploadThrowable(t, "Unable to read the selected audio file.")
            }
        }
    }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) acceptPickedUri(uri, "Gallery")
    }

    val openDocPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) acceptPickedUri(uri, "Files")
    }

    val allFilesPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) acceptPickedUri(uri, "All Files")
    }

    val audioOpenDocPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) acceptPickedAudioUri(uri, "Files")
    }

    val audioAllFilesPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) acceptPickedAudioUri(uri, "All Files")
    }

    fun openGalleryWithFallback() {
        pickerLaunchError = null
        val visualType = ActivityResultContracts.PickVisualMedia.VideoOnly
        if (MediaPickerHelper.isSystemPhotoPickerAvailable(context)) {
            MediaPickerHelper.safeLaunchPicker(
                action = { galleryPicker.launch(PickVisualMediaRequest(visualType)) },
                fallbackAction = { openDocPicker.launch(modeMimeTypes) },
                onError = { pickerLaunchError = it },
            )
        } else {
            MediaPickerHelper.safeLaunchPicker(
                action = { openDocPicker.launch(modeMimeTypes) },
                fallbackAction = { allFilesPicker.launch("video/*") },
                onError = { pickerLaunchError = it },
            )
        }
    }

    fun openFilesWithFallback() {
        pickerLaunchError = null
        MediaPickerHelper.safeLaunchPicker(
            action = { openDocPicker.launch(modeMimeTypes) },
            fallbackAction = { allFilesPicker.launch("video/*") },
            onError = { pickerLaunchError = it },
        )
    }

    val cameraVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { saved ->
        val savedUri = pendingCameraUriString?.let { raw ->
            try { Uri.parse(raw) } catch (_: Throwable) { null }
        }
        pendingCameraUriString = null
        if (saved && savedUri != null) {
            acceptPickedUri(savedUri, "Camera")
        } else if (saved && savedUri == null) {
            val msg = "Camera recording finished, but the temporary file URI was lost. Please pick the video from Gallery."
            pickerLaunchError = msg
            vm.showFeedbackMessage(msg)
        } else {
            vm.showFeedbackMessage("Camera recording cancelled.")
        }
    }

    fun launchCameraCapture() {
        pickerLaunchError = null
        try {
            val videoDir = File(context.cacheDir, "videos").apply { mkdirs() }
            val outFile = File(videoDir, "capture_${System.currentTimeMillis()}.mp4")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            pendingCameraUriString = uri.toString()
            cameraVideoLauncher.launch(uri)
        } catch (err: Throwable) {
            pendingCameraUriString = null
            val msg = "Camera error: ${MediaPickerHelper.formatUploadThrowable(err, "unavailable")}. Use Gallery or Files instead."
            pickerLaunchError = msg
            vm.showFeedbackMessage(msg)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val camGranted = results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (camGranted && micGranted) {
            pickerLaunchError = null
            showInAppCamera = true
        } else if (camGranted) {
            pickerLaunchError = "Microphone permission is needed for in-app camera audio. Opening system camera instead."
            launchCameraCapture()
        } else {
            val msg = "Camera permission denied. Use Gallery or Files instead."
            pickerLaunchError = msg
            vm.showFeedbackMessage(msg)
        }
    }

    val currentUploadState = uploadState
    val isUploading = currentUploadState is UploadState.Uploading
    val keepUploadPreviewScreenOn = pickedUri != null && pickedValidationError == null && previewPlaying && !isUploading
    com.example.ui.util.KeepScreenOnEffect(enabled = keepUploadPreviewScreenOn)

    LaunchedEffect(pickedUri, previewPlaying, selectedMusic, musicVolumePct, originalAudioVolumePct, previewMediaPlayer, isUploading) {
        localAudioPlayer.setVolume(com.example.ui.util.CameraRecordingHelper.volumePctToFloat(musicVolumePct))
        val origVol = com.example.ui.util.CameraRecordingHelper.volumePctToFloat(originalAudioVolumePct)
        previewMediaPlayer?.let { mp -> runCatching { mp.setVolume(origVol, origVol) } }
        val activeMusic = selectedMusic
        val hasVideo = pickedUri != null && pickedValidationError == null && !isUploading
        if (hasVideo && previewPlaying && activeMusic != null && activeMusic.audioUrl.isNotBlank()) {
            val clipDurSec = MusicClipHelper.effectiveClipDurationSec(activeMusic)
            val st = localAudioPlayer.state.value
            if (st.activeTrackId != activeMusic.id || (!st.isPlaying && !st.isBuffering && st.error == null)) {
                localAudioPlayer.play(
                    trackId = activeMusic.id,
                    audioUrl = activeMusic.audioUrl,
                    fallbackDurationSec = activeMusic.durationSec,
                    loop = true,
                    clipStartMs = activeMusic.clipStartSec.coerceAtLeast(0L) * 1000L,
                    clipDurationMs = clipDurSec * 1000L,
                )
            }
        } else if (hasVideo && !previewPlaying && activeMusic != null) {
            if (localAudioPlayer.state.value.activeTrackId == activeMusic.id) {
                localAudioPlayer.pause()
            }
        } else if (!hasVideo && activeMusic != null && localAudioPlayer.state.value.activeTrackId == activeMusic.id) {
            localAudioPlayer.stop()
        }
    }

    fun clearPendingUpload() {
        caption = ""
        hashtags = ""
        pickedUri = null
        pickedUriString = null
        pickedMeta = null
        pickedSource = ""
        pickedValidationError = null
        pickerLaunchError = null
    }

    // Keep UploadVideoScreen pinned during active upload so AuthStateListener cannot silently unmount it
    DisposableEffect(isUploading) {
        onUploadLockChanged(isUploading)
        onDispose { onUploadLockChanged(false) }
    }

    // Prevent accidental Back navigation from silently abandoning an active upload
    BackHandler(enabled = isUploading) {
        vm.showFeedbackMessage("Upload in progress — please wait until it finishes.")
    }

    // Re-resolve metadata if Activity was recreated while a Gallery/Camera URI was already selected
    LaunchedEffect(pickedUriString) {
        val raw = pickedUriString
        if (!raw.isNullOrBlank() && pickedMeta == null && !isInspectingMedia) {
            val restored = runCatching { Uri.parse(raw) }.getOrNull()
            if (restored != null) {
                acceptPickedUri(restored, pickedSource.ifBlank { "Gallery" })
            }
        }
    }

    // Navigate Home ONLY after ALL 5 steps succeeded (auth, file read, Storage upload, 100%, Firestore doc ID).
    // Brief pause lets the user visually confirm all 5 green steps & Document ID.
    // On ANY failure, we NEVER navigate away.
    LaunchedEffect(currentUploadState, stepLog) {
        if (canNavigateHomeAfterUpload(currentUploadState, stepLog)) {
            delay(1500L)
            if (canNavigateHomeAfterUpload(vm.uploadState.value, vm.uploadStepLog.value)) {
                clearPendingUpload()
                vm.refreshProfileVideos()
                vm.showFeedbackMessage("Upload successful")
                onDone()
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            IndiaTikTokLogoHeader(
                title = "Upload $mediaLabel",
                subtitle = "All new uploads are auto-approved and go live on Home immediately for everyone.",
                logoSize = IndiaTikTokLogoSize.MEDIUM,
            )
        }
        if (!isLoggedIn) {
            item {
                Surface(
                    color = CrimsonSoft,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().testTag("upload_login_first_banner"),
                ) {
                    Text(
                        "Login first — NOT LOGGED IN. Please sign in with Google before uploading.",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = CrimsonPrimary,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
        item {
            UploadStepLogCard(
                stepLog = stepLog,
                liveAuthUid = if (isLoggedIn) liveAuthUid else null,
            )
        }
        if (uploadsPaused) {
            item {
                Surface(
                    color = WarningAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, WarningAmber),
                    modifier = Modifier.fillMaxWidth().testTag("uploads_paused_banner"),
                ) {
                    Text(
                        "Uploads are currently paused by the Owner. Existing videos remain safe and visible.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextPrimary,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
        item {
            Surface(
                color = SuccessGreen.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().testTag("free_tier_notice_banner"),
            ) {
                Text(
                    FirebaseStorageHelper.FREE_TIER_NOTICE,
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextPrimary,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        item {
            Surface(
                color = CrimsonSoft,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, CrimsonPrimary.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().testTag("upload_video_only_badge"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    Icon(
                        Icons.Filled.Videocam,
                        contentDescription = "Short video only",
                        tint = CrimsonPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Short Video Only (video/* · Max 3 min · 500 MB)",
                        color = NoirTextPrimary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
        item {
            val cardBorder = when {
                pickedValidationError != null -> CrimsonPrimary
                pickedUri != null -> SuccessGreen
                else -> NoirBorder
            }
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.fillMaxWidth().testTag("pick_video_card"),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        if (pickedUri != null && pickedValidationError == null) Icons.Filled.CheckCircle else Icons.Filled.CloudUpload,
                        contentDescription = "Select $mediaLabel file",
                        tint = when {
                            pickedValidationError != null -> CrimsonPrimary
                            pickedUri != null -> SuccessGreen
                            else -> CrimsonPrimary
                        },
                        modifier = Modifier.size(34.dp),
                    )
                    val activePickedUri = pickedUri
                    Text(
                        when {
                            isInspectingMedia -> "Reading selected $mediaLabel…"
                            activePickedUri != null ->
                                "Selected ($pickedSource): ${pickedMeta?.fileName ?: activePickedUri.lastPathSegment ?: mediaLabel.lowercase()}"
                            else -> "Choose a $mediaLabel Source"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = NoirTextPrimary,
                    )
                    if (isInspectingMedia) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = CrimsonPrimary,
                            trackColor = NoirBackground,
                        )
                    }
                    pickedMeta?.let { meta ->
                        val durSuffix = if (meta.durationSec > 0L) " · ${formatDurationSeconds(meta.durationSec)}" else ""
                        Text(
                            "${meta.mimeType} · ${MediaPickerHelper.formatFileSizeLabel(meta.sizeBytes)}$durSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextSecondary,
                        )
                        if (com.example.ui.util.VideoCompressor.needsCompression(meta.sizeBytes)) {
                            Text(
                                "Video is over 90 MB — it will be compressed to 720p H.264 automatically before upload (audio kept).",
                                style = MaterialTheme.typography.bodySmall,
                                color = WarningAmber,
                                modifier = Modifier.testTag("upload_auto_compress_notice"),
                            )
                        }
                    }
                    pickedValidationError?.let { err ->
                        Text(
                            err,
                            style = MaterialTheme.typography.bodySmall,
                            color = CrimsonPrimary,
                            modifier = Modifier.testTag("upload_validation_error"),
                        )
                    }
                    pickerLaunchError?.let { err ->
                        Surface(
                            color = CrimsonSoft,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.fillMaxWidth().testTag("upload_picker_error"),
                        ) {
                            Text(
                                err,
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextPrimary,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { openGalleryWithFallback() },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("pick_gallery_button"),
                        ) {
                            Text(
                                "Gallery",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = { openFilesWithFallback() },
                            border = BorderStroke(1.dp, NoirBorder),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("pick_downloads_button"),
                        ) {
                            Text(
                                "Files",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                color = NoirTextPrimary,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val camGranted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                val micGranted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (camGranted && micGranted) {
                                    pickerLaunchError = null
                                    showInAppCamera = true
                                } else {
                                    cameraPermissionLauncher.launch(
                                        arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                                    )
                                }
                            },
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("pick_camera_button"),
                        ) {
                            Text(
                                "Camera",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                color = CrimsonPrimary,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            pickerLaunchError = null
                            MediaPickerHelper.safeLaunchPicker(
                                action = { allFilesPicker.launch("video/*") },
                                onError = { pickerLaunchError = it },
                            )
                        },
                        border = BorderStroke(1.dp, NoirBorder),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pick_all_files_button"),
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = NoirTextSecondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Browse Video Folders (video/*)", color = NoirTextSecondary, maxLines = 1)
                    }
                    Text(
                        MediaPickerHelper.PICKER_HELP_HINT,
                        style = MaterialTheme.typography.bodySmall,
                        color = WarningAmber,
                    )
                    Text(
                        "Sirf video upload hoga (video/*). Max video length: 3 minutes (180s) · Max size: 500 MB (videos over 90 MB are compressed automatically to 720p H.264 before upload). Uploads go live on Home immediately.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextMuted,
                    )
                }
            }
        }
        val activePreviewUri = pickedUri
        if (activePreviewUri != null && pickedValidationError == null) {
            item(key = "upload_video_preview_card") {
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (selectedMusic != null) SuccessGreen else NoirBorder),
                    modifier = Modifier.fillMaxWidth().testTag("upload_video_preview_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Video Preview",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = NoirTextPrimary,
                            )
                            OutlinedButton(
                                onClick = { previewPlaying = !previewPlaying },
                                border = BorderStroke(1.dp, CrimsonPrimary),
                                modifier = Modifier.height(48.dp).testTag("upload_preview_play_toggle"),
                            ) {
                                Icon(
                                    if (previewPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (previewPlaying) "Pause video preview" else "Play video preview",
                                    tint = CrimsonPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (previewPlaying) "Pause" else "Play", color = CrimsonPrimary)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black)
                                .clickable { previewPlaying = !previewPlaying },
                            contentAlignment = Alignment.Center,
                        ) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    VideoView(ctx).apply {
                                        setVideoURI(activePreviewUri)
                                        setOnPreparedListener { mp ->
                                            previewMediaPlayer = mp
                                            mp.isLooping = true
                                            val origVol = com.example.ui.util.CameraRecordingHelper.volumePctToFloat(originalAudioVolumePct)
                                            runCatching { mp.setVolume(origVol, origVol) }
                                            if (previewPlaying) start()
                                        }
                                        setOnCompletionListener { mp ->
                                            if (previewPlaying) {
                                                runCatching {
                                                    mp.seekTo(0)
                                                    mp.start()
                                                }
                                                if (selectedMusic != null) {
                                                    runCatching {
                                                        localAudioPlayer.seekTo(localAudioPlayer.state.value.clipStartMs)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                                update = { view ->
                                    view.keepScreenOn = keepUploadPreviewScreenOn
                                    val tagUri = view.tag as? Uri
                                    if (tagUri != activePreviewUri) {
                                        view.tag = activePreviewUri
                                        view.setVideoURI(activePreviewUri)
                                    }
                                    if (previewPlaying && !isUploading && !view.isPlaying) {
                                        runCatching { view.start() }
                                    } else if ((!previewPlaying || isUploading) && view.isPlaying) {
                                        runCatching { view.pause() }
                                    }
                                },
                            )
                        }
                        // Independent Original Video Audio Volume
                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Original Video Audio Volume", style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
                                Text("${originalAudioVolumePct}%", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                            }
                            Slider(
                                value = originalAudioVolumePct.toFloat(),
                                onValueChange = { originalAudioVolumePct = com.example.ui.util.CameraRecordingHelper.clampVolumePct(it.toInt()) },
                                valueRange = 0f..100f,
                                colors = SliderDefaults.colors(
                                    thumbColor = CrimsonPrimary,
                                    activeTrackColor = CrimsonPrimary,
                                    inactiveTrackColor = NoirBorder,
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("upload_original_volume_slider"),
                            )
                        }
                        // Independent Music Volume when a song is selected
                        if (selectedMusic != null) {
                            Column {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Music Volume", style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
                                    Text("${musicVolumePct}%", style = MaterialTheme.typography.labelSmall, color = SuccessGreen)
                                }
                                Slider(
                                    value = musicVolumePct.toFloat(),
                                    onValueChange = { musicVolumePct = com.example.ui.util.CameraRecordingHelper.clampVolumePct(it.toInt()) },
                                    valueRange = 0f..100f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = SuccessGreen,
                                        activeTrackColor = SuccessGreen,
                                        inactiveTrackColor = NoirBorder,
                                    ),
                                    modifier = Modifier.fillMaxWidth().testTag("upload_music_volume_slider"),
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (selectedMusic != null) SuccessGreen else NoirBorder),
                modifier = Modifier.fillMaxWidth().testTag("upload_music_card"),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = "Background Music",
                                tint = if (selectedMusic != null) SuccessGreen else CrimsonPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                            val activeMusic = selectedMusic
                            Column {
                                Text(
                                    text = activeMusic?.title ?: "Add Music (Optional · Free)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = NoirTextPrimary,
                                    maxLines = 1,
                                )
                                Text(
                                    text = if (activeMusic != null) {
                                        val clipBadge = MusicClipHelper.formatClipBadge(
                                            startSec = activeMusic.clipStartSec,
                                            durationSec = activeMusic.clipDurationSec,
                                        )
                                        "${activeMusic.singer} · ${activeMusic.languageName.ifBlank { activeMusic.languageCode }} · $clipBadge"
                                    } else {
                                        "Choose an authorized song from the Music Library"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NoirTextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (selectedMusic != null) {
                            IconButton(
                                onClick = { vm.clearSelectedMusicForUpload() },
                                modifier = Modifier.testTag("upload_music_clear_button"),
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove selected song", tint = NoirTextSecondary)
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { showMusicPicker = true },
                        enabled = !musicPaused,
                        border = BorderStroke(1.dp, if (musicPaused) NoirBorder else CrimsonPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("upload_browse_music_button"),
                    ) {
                        Icon(Icons.Filled.MusicNote, contentDescription = null, tint = if (musicPaused) NoirTextMuted else CrimsonPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                musicPaused -> "Music Library Paused by Owner"
                                selectedMusic != null -> "Change Song"
                                else -> "Browse Music Library"
                            },
                            color = if (musicPaused) NoirTextMuted else CrimsonPrimary,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                pickerLaunchError = null
                                MediaPickerHelper.safeLaunchPicker(
                                    action = { audioOpenDocPicker.launch(MediaPickerHelper.AUDIO_MIME_TYPES) },
                                    fallbackAction = { audioAllFilesPicker.launch("*/*") },
                                    onError = { localAudioError = it },
                                )
                            },
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("upload_pick_local_audio_button"),
                        ) {
                            Icon(Icons.Filled.AudioFile, contentDescription = null, tint = NoirTextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pick MP3 Audio", color = NoirTextPrimary, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                pickerLaunchError = null
                                MediaPickerHelper.safeLaunchPicker(
                                    action = { audioAllFilesPicker.launch("*/*") },
                                    onError = { localAudioError = it },
                                )
                            },
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.height(48.dp).testTag("upload_pick_audio_all_files_button"),
                        ) {
                            Text("All Files", color = NoirTextSecondary, maxLines = 1)
                        }
                    }
                    pickedLocalAudio?.let { audio ->
                        val localId = "local_${audio.uri}"
                        val isPlayingLocal = localAudioPlayback.activeTrackId == localId && localAudioPlayback.isPlaying
                        Surface(
                            color = NoirBackground,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (localAudioError != null) CrimsonPrimary else WarningAmber),
                            modifier = Modifier.fillMaxWidth().testTag("upload_local_audio_preview_card"),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Local Audio (${audio.sourceLabel}): ${audio.fileName}", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary, maxLines = 1)
                                        Text(
                                            buildString {
                                                append(audio.mimeType)
                                                append(" · ")
                                                append(MediaPickerHelper.formatFileSizeLabel(audio.sizeBytes))
                                                if (audio.durationSec > 0L) {
                                                    append(" · ")
                                                    append(formatDurationSeconds(audio.durationSec))
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NoirTextSecondary,
                                        )
                                    }
                                    if (localAudioError == null) {
                                        IconButton(
                                            onClick = {
                                                localAudioPlayer.togglePlayPause(localId, audio.uri.toString(), audio.durationSec)
                                            },
                                        ) {
                                            Icon(
                                                if (isPlayingLocal) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                                contentDescription = if (isPlayingLocal) "Pause local audio" else "Play local audio",
                                                tint = CrimsonPrimary,
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            localAudioPlayer.stop()
                                            pickedLocalAudio = null
                                            localAudioError = null
                                        },
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Clear local audio", tint = NoirTextMuted)
                                    }
                                }
                                if (localAudioError == null) {
                                    Text(
                                        "Selected locally for preview only. Cloud audio hosting (/music_audio) is Owner-only in storage.rules, so this MP3 is NOT uploaded to cloud from a standard user account.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = WarningAmber,
                                    )
                                }
                            }
                        }
                    }
                    localAudioError?.let { err ->
                        Text(err, style = MaterialTheme.typography.labelSmall, color = CrimsonPrimary)
                    }
                    val playbackErr = localAudioPlayback.error
                    if (localAudioPlayback.activeTrackId?.startsWith("local_") == true && !playbackErr.isNullOrBlank()) {
                        Text(playbackErr, style = MaterialTheme.typography.labelSmall, color = CrimsonPrimary)
                    }
                }
            }
        }
        item {
            NoirInputField(
                value = caption,
                onValueChange = { caption = it },
                labelText = "$mediaLabel Caption",
                placeholderText = "Describe your Cinema Noir ${mediaLabel.lowercase()}…",
                minLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("upload_caption_input"),
            )
        }
        item {
            NoirInputField(
                value = hashtags,
                onValueChange = { hashtags = it },
                labelText = "Hashtags",
                placeholderText = "#kabrazo #mumbai",
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Text("Category", style = MaterialTheme.typography.labelLarge, color = NoirTextSecondary)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SeedCatalog.categories) { cat ->
                    val sel = category == cat
                    Surface(
                        onClick = { category = cat },
                        color = if (sel) CrimsonPrimary else NoirSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(cat, color = NoirTextPrimary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                    }
                }
            }
        }
        item {
            Text("Thumbnail Style", style = MaterialTheme.typography.labelLarge, color = NoirTextSecondary)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("mumbai" to "Mumbai Neon", "fitness" to "Fitness Noir", "music" to "Indie Stage").forEach { (key, label) ->
                    val sel = posterKey == key
                    Surface(
                        onClick = { posterKey = key },
                        color = if (sel) CrimsonPrimary else NoirSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(label, color = NoirTextPrimary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                    }
                }
            }
        }
        item {
            NoirInputField(
                value = language,
                onValueChange = { language = it },
                labelText = "Language Code (e.g., en-IN, hi, bn, ta)",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Allow eligible downloads", style = MaterialTheme.typography.bodyLarge, color = NoirTextPrimary)
                Switch(
                    checked = downloadAllowed,
                    onCheckedChange = { downloadAllowed = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = CrimsonPrimary),
                )
            }
        }
        when (val st = currentUploadState) {
            is UploadState.Uploading -> {
                item {
                    val pct = st.progress
                    val pctInt = pct?.let { (it.coerceIn(0f, 1f) * 100f).toInt() }
                    Surface(
                        color = NoirSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth().testTag("upload_progress_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = st.stage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WarningAmber,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                )
                                Text(
                                    text = if (pctInt != null) "$pctInt%" else "…",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = NoirTextPrimary,
                                    modifier = Modifier.testTag("upload_progress_percent"),
                                )
                            }
                            if (pct != null) {
                                LinearProgressIndicator(
                                    progress = { pct.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp),
                                    color = CrimsonPrimary,
                                    trackColor = NoirBackground,
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().height(6.dp),
                                    color = CrimsonPrimary,
                                    trackColor = NoirBackground,
                                )
                            }
                            if (st.totalBytes > 0L) {
                                Text(
                                    text = MediaPickerHelper.formatBytesProgress(
                                        st.bytesTransferred,
                                        st.totalBytes,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NoirTextSecondary,
                                )
                            }
                        }
                    }
                }
            }
            is UploadState.Success -> {
                item {
                    val syncColor = when {
                        st.copyrightFlagged -> WarningAmber
                        st.storageSynced -> SuccessGreen
                        else -> WarningAmber
                    }
                    Surface(
                        color = syncColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (st.copyrightFlagged) CrimsonPrimary else syncColor),
                        modifier = Modifier.fillMaxWidth().testTag("upload_success_banner"),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val isAutoApproved = st.status.equals("approved", ignoreCase = true)
                            val statusUpper = st.status.trim().ifBlank { "pending" }.uppercase()
                            Text(
                                when {
                                    st.copyrightFlagged -> "Copyright Claim - Under Review"
                                    st.storageSynced && isAutoApproved -> "Uploaded & Live on Home · Status: APPROVED"
                                    st.storageSynced -> "Uploaded & Cloud Synced · Status: $statusUpper"
                                    else -> "Saved Locally — NOT Uploaded to Cloud · Status: $statusUpper"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (st.copyrightFlagged) CrimsonPrimary else syncColor,
                            )
                            Text(
                                when {
                                    st.copyrightFlagged -> "${st.copyrightMessage.ifBlank { "This video matches an earlier video by another creator and is NOT public." }} You can send an appeal from Profile -> Copyright."
                                    else -> "ID: ${st.videoId}. ${st.storageNote.ifBlank {
                                        if (st.storageSynced && isAutoApproved) "Your upload is auto-approved and live on Home for everyone right away."
                                        else if (st.storageSynced) "Your upload is saved and visible on your Profile and Home right away."
                                        else "Cloud upload did not complete. Your file is NOT synced across devices yet."
                                    }}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextPrimary,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (canNavigateHomeAfterUpload(st, stepLog)) {
                                    Button(
                                        onClick = {
                                            clearPendingUpload()
                                            vm.refreshProfileVideos()
                                            onDone()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("upload_success_go_home_button"),
                                    ) { Text("Go Home") }
                                }
                                OutlinedButton(
                                    onClick = {
                                        clearPendingUpload()
                                        vm.refreshProfileVideos()
                                        vm.resetUploadState()
                                    },
                                    border = BorderStroke(1.dp, NoirBorder),
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) { Text("Upload Another") }
                            }
                        }
                    }
                }
            }
            is UploadState.Error -> {
                item {
                    val failStep = st.stepNumber ?: stepLog.failedStep ?: 1
                    val errCode = st.errorCode.ifBlank { stepLog.errorCode }.ifBlank { "UNKNOWN_ERROR" }
                    val isVideoTooBig = com.example.ui.util.VideoCompressor.isVideoTooBigErrorCodeOrMessage(errCode, st.message)
                    if (isVideoTooBig) {
                        Surface(
                            color = NoirSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, WarningAmber),
                            modifier = Modifier.fillMaxWidth().testTag("upload_error_banner"),
                        ) {
                            Text(
                                text = com.example.ui.util.VideoCompressor.VIDEO_TOO_BIG_MESSAGE,
                                style = MaterialTheme.typography.bodyMedium,
                                color = NoirTextPrimary,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    } else {
                        Surface(
                            color = CrimsonSoft,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.5.dp, CrimsonPrimary),
                            modifier = Modifier.fillMaxWidth().testTag("upload_error_banner"),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Step $failStep Failed — Stayed on Upload Screen",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = CrimsonPrimary,
                                )
                                Text(
                                    text = "Error Code: $errCode",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = WarningAmber,
                                    modifier = Modifier.testTag("upload_error_code"),
                                )
                                SelectionContainer {
                                    Text(
                                        text = st.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NoirTextPrimary,
                                    )
                                }
                                if (!uploadsPaused && caption.isNotBlank() && pickedValidationError == null) {
                                    OutlinedButton(
                                        onClick = {
                                        vm.uploadVideo(
                                            caption = caption,
                                            languageCode = language.ifBlank { "en-IN" },
                                            category = category,
                                            hashtags = hashtags,
                                            posterKey = posterKey,
                                            downloadAllowed = downloadAllowed,
                                            videoUriHint = pickedUri?.toString().orEmpty(),
                                            mediaType = "video",
                                            mimeType = pickedMeta?.mimeType.orEmpty(),
                                            sizeBytes = pickedMeta?.sizeBytes ?: 0L,
                                            durationSec = 0L,
                                            musicId = selectedMusic?.id.orEmpty(),
                                            songTitle = selectedMusic?.title.orEmpty(),
                                            singerName = selectedMusic?.singer.orEmpty(),
                                            musicPreviewUrl = selectedMusic?.audioUrl.orEmpty(),
                                            musicClipStartSec = selectedMusic?.clipStartSec ?: 0L,
                                            musicClipDurationSec = selectedMusic?.clipDurationSec ?: 0L,
                                            musicVolumePct = musicVolumePct,
                                            originalAudioVolumePct = originalAudioVolumePct,
                                            fileName = pickedMeta?.fileName.orEmpty(),
                                            context = context.applicationContext,
                                        )
                                    },
                                    border = BorderStroke(1.dp, CrimsonPrimary),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("retry_upload_button"),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                        Text("Retry Upload", color = CrimsonPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> Unit
        }
        item {
            Button(
                onClick = {
                    val appCtx = context.applicationContext
                    try {
                        UploadCrashLogStore.saveStepSync(
                            context = appCtx,
                            stepNumber = 0,
                            stepTitle = "Upload button tapped",
                            status = "RUNNING",
                            detail = "mediaType=video, uri=${pickedUri?.toString().orEmpty().take(120)}",
                        )
                        vm.uploadVideo(
                            caption = caption,
                            languageCode = language.ifBlank { "en-IN" },
                            category = category,
                            hashtags = hashtags,
                            posterKey = posterKey,
                            downloadAllowed = downloadAllowed,
                            videoUriHint = pickedUri?.toString().orEmpty(),
                            mediaType = "video",
                            mimeType = pickedMeta?.mimeType.orEmpty(),
                            sizeBytes = pickedMeta?.sizeBytes ?: 0L,
                            durationSec = 0L,
                            musicId = selectedMusic?.id.orEmpty(),
                            songTitle = selectedMusic?.title.orEmpty(),
                            singerName = selectedMusic?.singer.orEmpty(),
                            musicPreviewUrl = selectedMusic?.audioUrl.orEmpty(),
                            musicClipStartSec = selectedMusic?.clipStartSec ?: 0L,
                            musicClipDurationSec = selectedMusic?.clipDurationSec ?: 0L,
                            musicVolumePct = musicVolumePct,
                            originalAudioVolumePct = originalAudioVolumePct,
                            fileName = pickedMeta?.fileName.orEmpty(),
                            context = appCtx,
                        )
                    } catch (t: Throwable) {
                        val msg = MediaPickerHelper.formatUploadThrowable(t, "Upload button crash")
                        UploadCrashLogStore.saveStepSync(
                            context = appCtx,
                            stepNumber = 0,
                            stepTitle = "Upload button tapped",
                            status = "FAIL",
                            detail = msg,
                            errorCode = t::class.java.simpleName,
                            errorMessage = msg,
                        )
                        vm.showFeedbackMessage(msg)
                    }
                },
                enabled = !uploadsPaused && !isUploading && !isInspectingMedia && pickedValidationError == null && (caption.isNotBlank() || !isLoggedIn),
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("submit_upload_button"),
            ) {
                val uploadingState = currentUploadState as? UploadState.Uploading
                val isCompressing = uploadingState?.stage?.startsWith("Compressing", ignoreCase = true) == true
                val pctLabel = uploadingState?.progress?.let { "${(it.coerceIn(0f, 1f) * 100f).toInt()}%" }
                Text(
                    when {
                        !isLoggedIn -> "Login first"
                        uploadsPaused -> "Uploads Paused by Owner"
                        isInspectingMedia -> "Preparing $mediaLabel…"
                        isCompressing && pctLabel != null -> "Compressing video… $pctLabel"
                        isCompressing -> "Compressing video…"
                        isUploading && pctLabel != null -> "Uploading $mediaLabel… $pctLabel"
                        isUploading -> "Uploading $mediaLabel…"
                        else -> "Upload & Post $mediaLabel"
                    }
                )
            }
        }
    }

    if (showMusicPicker) {
        MusicPickerSheet(
            vm = vm,
            onDismiss = { showMusicPicker = false },
            onSelectTrack = { track -> vm.selectMusicForUpload(track) },
        )
    }

    if (showInAppCamera) {
        Dialog(
            onDismissRequest = { showInAppCamera = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            InAppCameraRecorderScreen(
                vm = vm,
                onVideoRecorded = { uri ->
                    showInAppCamera = false
                    acceptPickedUri(uri, "Camera")
                },
                onClose = { showInAppCamera = false },
                onFallbackToGallery = {
                    showInAppCamera = false
                    openGalleryWithFallback()
                },
            )
        }
    }
}

@Composable
private fun LastUploadCrashLogCard(
    record: LastUploadLogRecord,
    onClear: () -> Unit,
) {
    val isBad = record.status.equals("FAIL", ignoreCase = true) ||
        record.status.equals("CRASH", ignoreCase = true)
    val isGood = record.status.equals("PASS", ignoreCase = true)
    val accent = when {
        isBad -> CrimsonPrimary
        isGood -> SuccessGreen
        else -> WarningAmber
    }
    val timeLabel = remember(record.timestampMs) {
        if (record.timestampMs > 0L) {
            runCatching {
                SimpleDateFormat("dd MMM HH:mm:ss", Locale.US).format(Date(record.timestampMs))
            }.getOrDefault("")
        } else {
            ""
        }
    }
    Surface(
        color = accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth().testTag("profile_last_upload_log_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Last Upload Step & Error",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                )
                TextButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("clear_last_upload_log_button"),
                ) {
                    Text("Clear", color = NoirTextSecondary, style = MaterialTheme.typography.labelMedium)
                }
            }
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Step ${record.stepNumber}: ${record.stepTitle} [${record.status}]",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = NoirTextPrimary,
                    )
                    if (record.detail.isNotBlank()) {
                        Text(
                            text = record.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirTextSecondary,
                        )
                    }
                    if (record.errorCode.isNotBlank() || record.errorMessage.isNotBlank()) {
                        val errLine = listOfNotNull(
                            record.errorCode.takeIf { it.isNotBlank() },
                            record.errorMessage.takeIf { it.isNotBlank() },
                        ).joinToString(": ")
                        Text(
                            text = "Error: $errLine",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = CrimsonPrimary,
                        )
                    }
                    if (timeLabel.isNotBlank()) {
                        Text(
                            text = "Recorded: $timeLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UploadStepLogCard(
    stepLog: UploadStepLog,
    liveAuthUid: String?,
) {
    val isFriendlyTooBigFailure = stepLog.failedStep != null &&
        com.example.ui.util.VideoCompressor.isVideoTooBigErrorCodeOrMessage(stepLog.errorCode, stepLog.errorMessage)
    Surface(
        color = NoirSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            when {
                isFriendlyTooBigFailure -> WarningAmber
                stepLog.failedStep != null -> CrimsonPrimary
                stepLog.allPassed -> SuccessGreen
                else -> NoirBorder
            },
        ),
        modifier = Modifier.fillMaxWidth().testTag("upload_step_log_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Upload Step Log (stays on screen on failure)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = NoirTextPrimary,
            )
            stepLog.allEntries.forEach { rawEntry ->
                val entry = if (rawEntry.stepNumber == 1 && rawEntry.status == UploadStepStatus.PENDING) {
                    if (!liveAuthUid.isNullOrBlank()) {
                        rawEntry.copy(status = UploadStepStatus.PASS, detail = "UID: $liveAuthUid")
                    } else {
                        rawEntry.copy(status = UploadStepStatus.FAIL, detail = "NOT LOGGED IN")
                    }
                } else {
                    rawEntry
                }
                val isStepTooBig = entry.status == UploadStepStatus.FAIL &&
                    com.example.ui.util.VideoCompressor.isVideoTooBigErrorCodeOrMessage(stepLog.errorCode, entry.detail)
                val (badgeText, badgeColor) = when {
                    isStepTooBig -> "SIZE" to WarningAmber
                    entry.status == UploadStepStatus.PASS -> "PASS" to SuccessGreen
                    entry.status == UploadStepStatus.RUNNING -> "RUN" to WarningAmber
                    entry.status == UploadStepStatus.FAIL -> "FAIL" to CrimsonPrimary
                    else -> "WAIT" to NoirTextMuted
                }
                Row(
                    modifier = Modifier.fillMaxWidth().testTag("upload_step_${entry.stepNumber}"),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = badgeColor.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Step ${entry.stepNumber}: ${entry.title}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = NoirTextPrimary,
                        )
                        SelectionContainer {
                            Text(
                                text = entry.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = when {
                                    isStepTooBig -> WarningAmber
                                    entry.status == UploadStepStatus.FAIL -> CrimsonPrimary
                                    entry.status == UploadStepStatus.PASS -> SuccessGreen
                                    entry.status == UploadStepStatus.RUNNING -> WarningAmber
                                    else -> NoirTextSecondary
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

// /notifications
@Composable
fun NotificationsScreen(vm: AppViewModel) {
    val notes by vm.notifications.collectAsState()
    val ownerConfig by vm.ownerControlConfig.collectAsState()
    val notificationsPaused = !ownerConfig.notificationsEnabled && !vm.isVerifiedOwner
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            IndiaTikTokLogoHeader(
                title = "Notifications",
                subtitle = if (notificationsPaused) "Notifications temporarily paused by Owner" else "Likes, comments, follows & moderation updates",
                logoSize = IndiaTikTokLogoSize.SMALL,
            )
        }
        if (notificationsPaused) {
            item {
                Surface(
                    color = WarningAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, WarningAmber),
                    modifier = Modifier.fillMaxWidth().testTag("notifications_paused_banner"),
                ) {
                    Text(
                        "Notifications are currently turned OFF by the Owner. Existing alerts are preserved below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextPrimary,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
        if (notes.isEmpty()) {
            item {
                Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Notifications, null, tint = NoirTextMuted, modifier = Modifier.size(34.dp))
                        Text("You're all caught up", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                        Text("Likes, replies, follows, and moderation decisions appear here.", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    }
                }
            }
        } else {
            items(notes, key = { it.id }) { n ->
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (n.read) NoirBorder else CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().testTag("notification_card_${n.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(n.title, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                                if (n.category == "copyright_claim") {
                                    Text("COPYRIGHT", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = WarningAmber)
                                }
                                if (n.category == "app_update") {
                                    Text("UPDATE", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = InfoBlue)
                                }
                                if (!n.read) {
                                    Text("NEW", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = CrimsonPrimary)
                                }
                            }
                            Text(n.message, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                        }
                        if (!n.read) {
                            IconButton(
                                onClick = { vm.markNotificationRead(n.id) },
                                modifier = Modifier.testTag("notification_read_${n.id}"),
                            ) {
                                Icon(Icons.Filled.DoneAll, contentDescription = "Mark notification read", tint = SuccessGreen)
                            }
                        }
                        IconButton(
                            onClick = { vm.deleteNotification(n.id) },
                            modifier = Modifier.testTag("notification_delete_${n.id}"),
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete notification", tint = NoirTextMuted)
                        }
                    }
                }
            }
        }
    }
}

// /settings
@Composable
fun SettingsScreen(
    vm: AppViewModel,
    onNavigate: (AppRoute, String) -> Unit,
    onSignOut: () -> Unit,
) {
    val sound by vm.soundEnabled.collectAsState()
    val autoScroll by vm.autoScrollEnabled.collectAsState()
    val lang by vm.selectedLanguage.collectAsState()
    val blocked by vm.blockedUserIds.collectAsState()
    val emailVerified by vm.isEmailVerified.collectAsState()
    val emailVerifyBusy by vm.emailVerifyBusy.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            IndiaTikTokLogoHeader(
                title = "Account Settings",
                subtitle = "KABRAZO · Security, language & preferences",
                logoSize = IndiaTikTokLogoSize.MEDIUM,
            )
        }
        item {
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (emailVerified) SuccessGreen.copy(alpha = 0.5f) else WarningAmber.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth().testTag("email_verification_card"),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            Icons.Filled.MarkEmailRead,
                            contentDescription = "Email verification status",
                            tint = if (emailVerified) SuccessGreen else WarningAmber,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (emailVerified) "Email Verified" else "Email Not Verified",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (emailVerified) SuccessGreen else WarningAmber,
                            )
                            Text(
                                text = vm.currentUserEmail.ifBlank { "No email attached" },
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextSecondary,
                            )
                        }
                    }
                    Text(
                        text = "Google Sign-In accounts are verified by Google. Custom Brevo transactional email verification requires BREVO_API_KEY in Secrets + DNS setup.",
                        style = MaterialTheme.typography.labelSmall,
                        color = NoirTextMuted,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { vm.refreshEmailVerification() },
                            enabled = !emailVerifyBusy,
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("refresh_email_verify_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Refresh Status", maxLines = 1)
                        }
                        if (!emailVerified) {
                            Button(
                                onClick = { vm.requestEmailVerificationLink() },
                                enabled = !emailVerifyBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("send_email_verify_button"),
                            ) { Text("Verify Email", maxLines = 1) }
                        }
                    }
                }
            }
        }
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Default Sound Preference", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                        Text("Remembered via DataStore", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    }
                    Switch(
                        checked = sound,
                        onCheckedChange = { vm.toggleSound() },
                        colors = SwitchDefaults.colors(checkedTrackColor = CrimsonPrimary),
                        modifier = Modifier.testTag("settings_sound_switch"),
                    )
                }
            }
        }
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Scroll Next Video", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                        Text("Moves to the next video when playback finishes", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    }
                    Switch(
                        checked = autoScroll,
                        onCheckedChange = { vm.toggleAutoScroll() },
                        colors = SwitchDefaults.colors(checkedTrackColor = CrimsonPrimary),
                        modifier = Modifier.testTag("settings_autoscroll_switch"),
                    )
                }
            }
        }
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Locale: $lang · Timezone: ${SeedCatalog.TIMEZONE}", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                    Text("Blocked users: ${blocked.size}", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                }
            }
        }
        item {
            val links = listOf(
                AppRoute.SETUP to "Complete Profile (/setup)",
                AppRoute.DOWNLOAD to "Install Guide (/download)",
                AppRoute.ADVERTISE to "Advertise on KABRAZO (/advertise)",
                AppRoute.HELP to "Help & Support (/help)",
                AppRoute.PRIVACY to "Privacy Policy (/privacy)",
                AppRoute.TERMS to "Terms & Conditions (/terms)",
                AppRoute.DOCUMENTATION to "Project Documentation (/documentation)",
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                links.forEach { (route, label) ->
                    Surface(
                        onClick = { onNavigate(route, "") },
                        color = NoirSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, NoirBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = NoirTextPrimary, modifier = Modifier.padding(16.dp))
                    }
                }
            }
        }
        item {
            OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Sign Out") }
        }
    }
}

// /setup
@Composable
fun SetupProfileScreen(vm: AppViewModel, onSaved: () -> Unit) {
    val context = LocalContext.current
    val me = (vm.currentUser.collectAsState().value as? UiState.Success)?.data
    val profiles by vm.profiles.collectAsState()
    val myProfile = profiles.firstOrNull { it.userId == vm.currentUserId }
    var username by remember(me) { mutableStateOf(me?.username ?: vm.currentUserEmail.substringBefore("@")) }
    var displayName by remember(me) { mutableStateOf(me?.displayName ?: vm.currentUserDisplayName) }
    var bio by remember(myProfile) { mutableStateOf(myProfile?.bio?.ifBlank { "Creating trending short videos on KABRAZO" } ?: "Creating trending short videos on KABRAZO") }
    var language by remember(myProfile) { mutableStateOf(myProfile?.languageCode?.ifBlank { SeedCatalog.DEFAULT_LOCALE } ?: SeedCatalog.DEFAULT_LOCALE) }
    var avatarUrl by remember(myProfile) { mutableStateOf(myProfile?.avatarUrl.orEmpty()) }
    var avatarUploading by remember { mutableStateOf(false) }
    var avatarProgress by remember { mutableFloatStateOf(0f) }
    var avatarStatus by remember { mutableStateOf<String?>(null) }
    var avatarStatusOk by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    fun handleAvatarUri(uri: Uri, source: String) {
        val appContext = context.applicationContext
        avatarUploading = true
        avatarProgress = 0f
        avatarStatusOk = false
        avatarStatus = "Reading selected photo…"
        scope.launch {
            try {
                val meta = MediaPickerHelper.queryResolvedMediaMetaAsync(
                    context = appContext,
                    uri = uri,
                    fallbackMime = "image/jpeg",
                    sourceLabel = source,
                )
                val check = FirebaseStorageHelper.validateUploadSizeAndMime(
                    mimeType = meta.mimeType,
                    sizeBytes = meta.sizeBytes,
                    isAvatar = true,
                    fileName = meta.fileName,
                )
                if (check.isFailure) {
                    avatarUploading = false
                    avatarStatusOk = false
                    avatarStatus = check.exceptionOrNull()?.localizedMessage ?: "Invalid profile photo."
                    return@launch
                }
                avatarStatus = "Uploading profile photo…"
                vm.uploadAvatar(
                    localUriString = uri.toString(),
                    mimeType = meta.mimeType,
                    sizeBytes = meta.sizeBytes,
                    onProgress = { avatarProgress = it },
                    onComplete = { ok, msg ->
                        avatarUploading = false
                        avatarStatusOk = ok
                        if (ok) {
                            avatarUrl = msg
                            avatarStatus = "Profile photo uploaded & synced."
                        } else {
                            avatarStatus = "NOT uploaded: $msg"
                        }
                    },
                    fileName = meta.fileName,
                    context = appContext,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                avatarUploading = false
                avatarStatusOk = false
                avatarStatus = "NOT uploaded: ${MediaPickerHelper.formatUploadThrowable(t, "Unable to read photo.")}"
            }
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) handleAvatarUri(uri, "Gallery")
    }

    val avatarFilesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) handleAvatarUri(uri, "Files")
    }

    val avatarAllFilesPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) handleAvatarUri(uri, "All Files")
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            IndiaTikTokLogoHeader(
                title = "Complete Your Profile",
                subtitle = "KABRAZO · /setup",
                logoSize = IndiaTikTokLogoSize.SMALL,
            )
        }
        item {
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            color = CrimsonPrimary,
                            shape = CircleShape,
                            modifier = Modifier.size(56.dp),
                        ) {
                            if (FirebaseStorageHelper.isRemoteHttpsUrl(avatarUrl)) {
                                AsyncImage(
                                    model = avatarUrl,
                                    contentDescription = "Profile photo preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        displayName.take(1).uppercase().ifBlank { "I" },
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = NoirTextPrimary,
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Profile Photo (Free, max 5 MB)", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                            Text("Stored in your private /avatars folder on Firebase Storage.", style = MaterialTheme.typography.bodySmall, color = NoirTextMuted)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                if (MediaPickerHelper.isSystemPhotoPickerAvailable(context)) {
                                    MediaPickerHelper.safeLaunchPicker(
                                        action = { avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                        fallbackAction = { avatarFilesPicker.launch(MediaPickerHelper.PHOTO_MIME_TYPES) },
                                        onError = {
                                            avatarStatusOk = false
                                            avatarStatus = it
                                        },
                                    )
                                } else {
                                    MediaPickerHelper.safeLaunchPicker(
                                        action = { avatarFilesPicker.launch(MediaPickerHelper.PHOTO_MIME_TYPES) },
                                        fallbackAction = { avatarAllFilesPicker.launch("*/*") },
                                        onError = {
                                            avatarStatusOk = false
                                            avatarStatus = it
                                        },
                                    )
                                }
                            },
                            enabled = !avatarUploading,
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("upload_avatar_button"),
                        ) {
                            Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp), tint = CrimsonPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text(if (avatarUploading) "Uploading…" else "Gallery", color = CrimsonPrimary, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                MediaPickerHelper.safeLaunchPicker(
                                    action = { avatarFilesPicker.launch(MediaPickerHelper.PHOTO_MIME_TYPES) },
                                    fallbackAction = { avatarAllFilesPicker.launch("*/*") },
                                    onError = {
                                        avatarStatusOk = false
                                        avatarStatus = it
                                    },
                                )
                            },
                            enabled = !avatarUploading,
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("upload_avatar_files_button"),
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp), tint = NoirTextPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text("Files", color = NoirTextPrimary, maxLines = 1)
                        }
                    }
                    if (avatarUploading) {
                        LinearProgressIndicator(
                            progress = { avatarProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = CrimsonPrimary,
                            trackColor = NoirBackground,
                        )
                    }
                    avatarStatus?.let { msg ->
                        Text(
                            msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (avatarStatusOk) SuccessGreen else WarningAmber,
                            modifier = Modifier.testTag("avatar_upload_status"),
                        )
                    }
                }
            }
        }
        item { NoirInputField(username, { username = it }, labelText = "Username", singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { NoirInputField(displayName, { displayName = it }, labelText = "Display Name", singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { NoirInputField(bio, { bio = it }, labelText = "Bio", minLines = 3, modifier = Modifier.fillMaxWidth()) }
        item { NoirInputField(language, { language = it }, labelText = "Preferred Language", singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item {
            Button(
                onClick = { vm.updateProfile(username, displayName, bio, language); onSaved() },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("Save Profile") }
        }
    }
}

// /hashtag and /hashtag/:tag
@Composable
fun HashtagDirectoryScreen(vm: AppViewModel, selectedTag: String, onNavigate: (AppRoute, String) -> Unit) {
    val videos by vm.feedVideos.collectAsState()
    val tags = remember(videos) {
        videos.flatMap { it.hashtags }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                if (selectedTag.isBlank()) "Hashtag Directory (/hashtag)" else "#$selectedTag (/hashtag/$selectedTag)",
                style = MaterialTheme.typography.headlineMedium,
                color = NoirTextPrimary,
            )
        }
        if (selectedTag.isBlank()) {
            items(tags) { (tag, count) ->
                Surface(
                    onClick = { onNavigate(AppRoute.HASHTAG_DETAIL, tag) },
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, NoirBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Tag, null, tint = CrimsonPrimary)
                            Text("#$tag", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                        }
                        Text("$count videos", style = MaterialTheme.typography.labelMedium, color = NoirTextSecondary)
                    }
                }
            }
        } else {
            val filtered = videos.filter { it.hashtags.any { t -> t.equals(selectedTag, true) } }
            items(filtered, key = { it.id }) { v ->
                VideoGridCard(video = v, onClick = { onNavigate(AppRoute.WATCH, v.id) })
            }
        }
    }
}

// /u, /u/:username, /u/:username/connections
@Composable
fun CreatorDirectoryScreen(
    vm: AppViewModel,
    selectedUsername: String,
    showConnectionsOnly: Boolean,
    onNavigate: (AppRoute, String) -> Unit,
) {
    val profiles by vm.profiles.collectAsState()
    val videos by vm.feedVideos.collectAsState()
    val followedIds by vm.followedUserIds.collectAsState()
    val activeFollowers by vm.activeCreatorFollowers.collectAsState()
    val activeFollowing by vm.activeCreatorFollowing.collectAsState()

    val currentUserState by vm.currentUser.collectAsState()
    val myUsername = (currentUserState as? UiState.Success)?.data?.username.orEmpty()
    val myEmailHandle = vm.currentUserEmail.substringBefore("@")
    val (parsedHandle, parsedTab) = remember(selectedUsername) {
        FeedAndSocialHelpers.parseConnectionParam(selectedUsername)
    }
    val isSingleCreator = parsedHandle.isNotBlank()
    val targetProfile = remember(profiles, parsedHandle) {
        if (!isSingleCreator) null
        else profiles.firstOrNull { it.username.equals(parsedHandle, ignoreCase = true) }
    }
    val targetVideoSample = remember(videos, parsedHandle) {
        if (!isSingleCreator) null
        else videos.firstOrNull { it.creatorUsername.equals(parsedHandle, ignoreCase = true) }
    }
    val isCurrentUserHandle = isSingleCreator && (
        (myUsername.isNotBlank() && parsedHandle.equals(myUsername, ignoreCase = true)) ||
            (myEmailHandle.isNotBlank() && parsedHandle.equals(myEmailHandle, ignoreCase = true))
        )
    val targetUid = targetProfile?.userId?.takeIf { it.isNotBlank() }
        ?: targetVideoSample?.userId?.takeIf { it.isNotBlank() }
        ?: if (isCurrentUserHandle) vm.currentUserId else ""
    val targetHandle = targetProfile?.username ?: targetVideoSample?.creatorUsername ?: parsedHandle
    val targetDisplay = targetProfile?.displayName?.ifBlank { targetHandle }
        ?: targetVideoSample?.creatorDisplayName?.ifBlank { targetHandle }
        ?: targetHandle
    val targetBio = targetProfile?.bio.orEmpty()
    val targetAvatarUrl = targetProfile?.avatarUrl.orEmpty()
    val targetVerified = targetProfile?.verified == true

    LaunchedEffect(targetUid, isSingleCreator) {
        if (isSingleCreator && targetUid.isNotBlank()) {
            vm.loadCreatorConnections(targetUid)
        }
    }

    val creatorVideos = remember(videos, targetUid, targetHandle) {
        videos.filter { v ->
            (targetUid.isNotBlank() && v.userId == targetUid) ||
                (targetHandle.isNotBlank() && v.creatorUsername.equals(targetHandle, ignoreCase = true))
        }.distinctBy { it.id }
    }

    val creatorStats = remember(creatorVideos, targetUid, targetHandle, activeFollowers.size, activeFollowing.size) {
        FeedAndSocialHelpers.computeCreatorStats(
            videos = creatorVideos,
            creatorUid = targetUid,
            creatorUsername = targetHandle,
            followersCount = activeFollowers.size.toLong(),
            followingCount = activeFollowing.size.toLong(),
        )
    }

    val followersList = remember(activeFollowers, profiles) {
        FeedAndSocialHelpers.resolveConnections(activeFollowers, profiles, isFollowersList = true)
    }
    val followingList = remember(activeFollowing, profiles) {
        FeedAndSocialHelpers.resolveConnections(activeFollowing, profiles, isFollowersList = false)
    }

    var connectionTab by remember(parsedHandle, parsedTab) { mutableStateOf(parsedTab) }

    val directoryProfiles = remember(profiles, videos) {
        if (profiles.isNotEmpty()) profiles
        else videos.distinctBy { it.creatorUsername }.map {
            com.example.data.ProfileRecord(
                userId = it.userId,
                username = it.creatorUsername,
                displayName = it.creatorDisplayName.ifBlank { it.creatorUsername },
                languageCode = it.languageCode,
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!isSingleCreator) {
            item {
                IndiaTikTokLogoHeader(
                    title = "Creators",
                    subtitle = "Browse real creators & channels across KABRAZO",
                    logoSize = IndiaTikTokLogoSize.SMALL,
                )
            }
            if (directoryProfiles.isEmpty()) {
                item {
                    Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No creator profiles found yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = NoirTextSecondary,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }
            } else {
                items(directoryProfiles, key = { "${it.userId}_${it.username}" }) { profile ->
                    val following = profile.userId in followedIds
                    val vidCount = videos.count { v ->
                        (profile.userId.isNotBlank() && v.userId == profile.userId) ||
                            v.creatorUsername.equals(profile.username, ignoreCase = true)
                    }
                    Surface(
                        onClick = { onNavigate(AppRoute.CREATOR_PROFILE, profile.username) },
                        color = NoirSurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, NoirBorder),
                        modifier = Modifier.fillMaxWidth().testTag("creator_card_${profile.username}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CreatorAvatar(
                                avatarUrl = profile.avatarUrl,
                                displayName = profile.displayName.ifBlank { profile.username },
                                sizeDp = 48,
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        profile.displayName.ifBlank { profile.username },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = NoirTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (profile.verified) {
                                        Icon(Icons.Filled.Verified, contentDescription = "Verified", tint = CrimsonPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Text("@${profile.username} · $vidCount videos", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                                if (profile.bio.isNotBlank()) {
                                    Text(profile.bio, style = MaterialTheme.typography.bodySmall, color = NoirTextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (profile.userId.isNotBlank() && profile.userId != vm.currentUserId) {
                                Surface(
                                    onClick = { vm.toggleFollow(profile.userId, profile.username) },
                                    color = if (following) NoirBackground else CrimsonPrimary,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (following) NoirBorder else CrimsonPrimary),
                                    modifier = Modifier.height(48.dp).testTag("creator_follow_${profile.username}"),
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                        Text(
                                            if (following) "Following" else "Follow",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = NoirTextPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Single Creator Profile Header
            item {
                val isFollowingCreator = targetUid in followedIds
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, NoirBorder),
                    modifier = Modifier.fillMaxWidth().testTag("creator_profile_header"),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CreatorAvatar(avatarUrl = targetAvatarUrl, displayName = targetDisplay, sizeDp = 76)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(targetDisplay, style = MaterialTheme.typography.headlineSmall, color = NoirTextPrimary)
                            if (targetVerified) {
                                Icon(Icons.Filled.Verified, contentDescription = "Verified creator", tint = CrimsonPrimary, modifier = Modifier.size(20.dp))
                            }
                        }
                        Text("@$targetHandle", style = MaterialTheme.typography.bodyMedium, color = NoirTextSecondary)
                        if (targetBio.isNotBlank()) {
                            Text(
                                text = targetBio,
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextPrimary,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            StatPill("Videos", formatCount(creatorStats.videosCount)) {
                                if (showConnectionsOnly) onNavigate(AppRoute.CREATOR_PROFILE, targetHandle)
                            }
                            StatPill("Followers", formatCount(creatorStats.followersCount)) {
                                connectionTab = "Followers"
                                if (!showConnectionsOnly) onNavigate(AppRoute.CREATOR_CONNECTIONS, "$targetHandle|followers")
                            }
                            StatPill("Following", formatCount(creatorStats.followingCount)) {
                                connectionTab = "Following"
                                if (!showConnectionsOnly) onNavigate(AppRoute.CREATOR_CONNECTIONS, "$targetHandle|following")
                            }
                            StatPill("Likes", formatCount(creatorStats.totalLikes)) {}
                        }
                        Text(
                            text = "${formatCount(creatorStats.totalViews)} total views · Stats computed live from Firestore",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextMuted,
                        )
                        if (targetUid.isNotBlank() && targetUid != vm.currentUserId) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = { vm.toggleFollow(targetUid, targetHandle) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isFollowingCreator) NoirBackground else CrimsonPrimary,
                                    ),
                                    border = BorderStroke(1.dp, if (isFollowingCreator) NoirBorder else CrimsonPrimary),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("creator_profile_follow_button"),
                                ) {
                                    Text(if (isFollowingCreator) "Following" else "Follow", color = NoirTextPrimary)
                                }
                                OutlinedButton(
                                    onClick = { vm.toggleBlock(targetUid) },
                                    border = BorderStroke(1.dp, NoirBorder),
                                    modifier = Modifier.height(48.dp).testTag("creator_profile_block_button"),
                                ) {
                                    Icon(Icons.Filled.Block, contentDescription = "Block user", tint = NoirTextMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (showConnectionsOnly) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(
                            "Followers" to followersList.size,
                            "Following" to followingList.size,
                        ).forEach { (label, count) ->
                            val selected = connectionTab == label
                            Surface(
                                onClick = { connectionTab = label },
                                color = if (selected) CrimsonPrimary else NoirSurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (selected) CrimsonPrimary else NoirBorder),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("connections_tab_${label.lowercase()}"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("$label ($count)", style = MaterialTheme.typography.labelLarge, color = NoirTextPrimary)
                                }
                            }
                        }
                    }
                }
                val activeList = if (connectionTab == "Followers") followersList else followingList
                if (activeList.isEmpty()) {
                    item {
                        Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (connectionTab == "Followers") "No followers yet." else "Not following anyone yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = NoirTextSecondary,
                                modifier = Modifier.padding(24.dp),
                            )
                        }
                    }
                } else {
                    items(activeList, key = { "${connectionTab}_${it.userId}" }) { item ->
                        val isFollowingItem = item.userId in followedIds
                        Surface(
                            onClick = { onNavigate(AppRoute.CREATOR_PROFILE, item.username) },
                            color = NoirSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.fillMaxWidth().testTag("connection_item_${item.username}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CreatorAvatar(item.avatarUrl, item.displayName, sizeDp = 44)
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(item.displayName, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                                        if (item.verified) Icon(Icons.Filled.Verified, contentDescription = "Verified", tint = CrimsonPrimary, modifier = Modifier.size(14.dp))
                                    }
                                    Text("@${item.username}", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                                }
                                if (item.userId != vm.currentUserId) {
                                    OutlinedButton(
                                        onClick = { vm.toggleFollow(item.userId, item.username) },
                                        border = BorderStroke(1.dp, if (isFollowingItem) NoirBorder else CrimsonPrimary),
                                        modifier = Modifier.height(48.dp),
                                    ) {
                                        Text(
                                            if (isFollowingItem) "Following" else "Follow",
                                            color = if (isFollowingItem) NoirTextSecondary else CrimsonPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    Text(
                        text = "Creator Videos (${creatorVideos.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = NoirTextPrimary,
                    )
                }
                if (creatorVideos.isEmpty()) {
                    item {
                        Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Filled.VideoLibrary, contentDescription = null, tint = NoirTextMuted, modifier = Modifier.size(32.dp))
                                Text("No approved videos yet from @$targetHandle.", color = NoirTextSecondary)
                            }
                        }
                    }
                } else {
                    items(creatorVideos.chunked(2), key = { row -> row.joinToString("_") { it.id } }) { rowVideos ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowVideos.forEach { v ->
                                Box(modifier = Modifier.weight(1f)) {
                                    VideoGridCard(
                                        video = v,
                                        onClick = { onNavigate(AppRoute.WATCH, v.id) },
                                    )
                                }
                            }
                            if (rowVideos.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatorAvatar(
    avatarUrl: String,
    displayName: String,
    sizeDp: Int,
) {
    Surface(
        color = CrimsonPrimary,
        shape = CircleShape,
        modifier = Modifier.size(sizeDp.dp),
    ) {
        if (FirebaseStorageHelper.isRemoteHttpsUrl(avatarUrl)) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = "$displayName profile photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = displayName.take(1).uppercase().ifBlank { "I" },
                    style = if (sizeDp >= 64) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
                    color = NoirTextPrimary,
                )
            }
        }
    }
}
