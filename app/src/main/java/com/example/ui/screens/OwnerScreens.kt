package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.FeatureFlagRecord
import com.example.data.OwnerSystemPolicies
import com.example.data.SeedCatalog
import com.example.data.UiState
import com.example.data.VideoRecord
import com.example.ui.components.IndiaTikTokLogoBanner
import com.example.ui.components.IndiaTikTokLogoHeader
import com.example.ui.components.IndiaTikTokLogoSize
import com.example.ui.components.MasterControlCard
import com.example.ui.devpanel.DevControlPanelScreen
import com.example.ui.navigation.AppRoute
import com.example.ui.screens.owner.OwnerActivityHistoryTab
import com.example.ui.screens.owner.OwnerAdsControlTab
import com.example.ui.screens.owner.OwnerAnalyticsTab
import com.example.ui.screens.owner.OwnerCopyrightClaimsTab
import com.example.ui.screens.owner.OwnerDeleteSystemTab
import com.example.ui.screens.owner.OwnerDownloadsTab
import com.example.ui.screens.owner.OwnerMediaUploadTab
import com.example.ui.screens.owner.OwnerMonetizationPaymentsTab
import com.example.ui.screens.owner.OwnerMusicManagementTab
import com.example.ui.screens.owner.OwnerReportsTab
import com.example.ui.screens.owner.OwnerSecurityTab
import com.example.ui.screens.owner.OwnerUsersAndCreatorsTab
import com.example.ui.util.AppUpdateAndRoleHelper
import com.example.ui.util.FeedAndSocialHelpers
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.CrimsonSoft
import com.example.ui.theme.NoirBackground
import com.example.ui.theme.NoirBorder
import com.example.ui.theme.NoirSurfaceElevated
import com.example.ui.theme.NoirTextMuted
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.NoirTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.util.AuditExportResult
import com.example.ui.util.AuditReportExporter
import com.example.ui.util.AuditReportFormat
import com.example.ui.util.MissingSystemsChecker
import com.example.ui.viewmodel.AppViewModel

private enum class OwnerTab(val label: String) {
    OVERVIEW("Overview"),
    USERS("Users"),
    VIDEOS("Videos"),
    MUSIC("Music"),
    MEDIA("Ad Upload"),
    DELETE("Ad Delete"),
    MONETIZE("Monetize"),
    ADS("Ads"),
    ANALYTICS("Analytics"),
    DOWNLOADS("Downloads"),
    REPORTS("Reports"),
    COPYRIGHT("Copyright"),
    SECURITY("Security"),
    ACTIVITY("Activity"),
    FLAGS("Flags"),
    LANGUAGES("Languages"),
    RELEASES("Releases"),
    UPDATES("Updates"),
    MAINTENANCE("Maintenance"),
}

private fun AppRoute.toInitialOwnerTab(): OwnerTab = when (this) {
    AppRoute.OWNER_VIDEOS -> OwnerTab.VIDEOS
    AppRoute.OWNER_ADS -> OwnerTab.ADS
    AppRoute.OWNER_LANGUAGES -> OwnerTab.LANGUAGES
    AppRoute.OWNER_FEATURES -> OwnerTab.FLAGS
    AppRoute.OWNER_RELEASES -> OwnerTab.RELEASES
    AppRoute.OWNER_MONETIZATION -> OwnerTab.MONETIZE
    AppRoute.OWNER_UPDATES -> OwnerTab.UPDATES
    AppRoute.OWNER_MAINTENANCE -> OwnerTab.MAINTENANCE
    else -> OwnerTab.OVERVIEW
}

@Composable
fun OwnerControlScreen(
    vm: AppViewModel,
    route: AppRoute,
    onNavigate: (AppRoute, String) -> Unit,
    onSignOut: () -> Unit = {},
) {
    var showDevPanel by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(route.toInitialOwnerTab()) }

    LaunchedEffect(route) {
        activeTab = route.toInitialOwnerTab()
    }

    // Defense-in-depth strict gate: unauthorized accounts can never open Owner Console or see PDF button
    if (!vm.isVerifiedOwner) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(NoirBackground)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            IndiaTikTokLogoBanner(
                maxWidth = 200.dp,
                cornerRadius = 14.dp,
                showBorder = true,
                borderColor = CrimsonPrimary,
                testTag = "owner_denied_logo",
            )
            Spacer(Modifier.height(14.dp))
            Icon(Icons.Filled.Lock, contentDescription = "Owner restricted", tint = CrimsonPrimary)
            Spacer(Modifier.height(10.dp))
            Text("Owner Access Denied", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Spacer(Modifier.height(6.dp))
            val emailVerified = vm.isEmailVerified.collectAsState().value
            Text(
                "Signed in as ${vm.currentUserEmail} (emailVerified=$emailVerified). Only the authorized Owner account (${SeedCatalog.OWNER_EMAIL}, verified) can open the Owner Console. Roles are enforced server-side in Firestore rules.",
                style = MaterialTheme.typography.bodyMedium,
                color = NoirTextSecondary,
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onNavigate(AppRoute.HOME, "") },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                modifier = Modifier.height(48.dp).testTag("owner_denied_back_home"),
            ) {
                Text("Return to Feed")
            }
        }
        return
    }

    if (showDevPanel) {
        DevControlPanelScreen(
            vm = vm,
            onNavigate = onNavigate,
            onClose = { showDevPanel = false },
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize().background(NoirBackground)) {
        // Scrollable 12-tab Owner bar (keeps AppRoute at exact 40 routes)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OwnerTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Surface(
                    onClick = { activeTab = tab },
                    color = if (selected) CrimsonPrimary else NoirSurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (selected) CrimsonPrimary else NoirBorder),
                    modifier = Modifier.height(48.dp).testTag("owner_tab_${tab.name.lowercase()}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) NoirTextPrimary else NoirTextSecondary,
                        )
                    }
                }
            }
        }

        when (activeTab) {
            OwnerTab.OVERVIEW -> OwnerOverviewTab(
                vm = vm,
                onSelectTab = { activeTab = it },
                onOpenDevPanel = { showDevPanel = true },
                onSignOut = onSignOut,
            )
            OwnerTab.USERS -> OwnerUsersAndCreatorsTab(vm)
            OwnerTab.VIDEOS -> OwnerVideosTab(vm)
            OwnerTab.MUSIC -> OwnerMusicManagementTab(vm)
            OwnerTab.MEDIA -> OwnerMediaUploadTab(vm)
            OwnerTab.DELETE -> OwnerDeleteSystemTab(vm)
            OwnerTab.MONETIZE -> OwnerMonetizationPaymentsTab(vm)
            OwnerTab.ADS -> OwnerAdsControlTab(vm)
            OwnerTab.ANALYTICS -> OwnerAnalyticsTab(vm)
            OwnerTab.DOWNLOADS -> OwnerDownloadsTab(vm)
            OwnerTab.REPORTS -> OwnerReportsTab(vm)
            OwnerTab.COPYRIGHT -> OwnerCopyrightClaimsTab(vm)
            OwnerTab.SECURITY -> OwnerSecurityTab(vm)
            OwnerTab.ACTIVITY -> OwnerActivityHistoryTab(vm)
            OwnerTab.FLAGS -> OwnerFeaturesTab(vm)
            OwnerTab.LANGUAGES -> OwnerLanguagesTab(vm)
            OwnerTab.RELEASES -> OwnerReleasesTab(vm)
            OwnerTab.UPDATES -> OwnerUpdatesTab(vm)
            OwnerTab.MAINTENANCE -> OwnerMaintenanceTab()
        }
    }
}

@Composable
private fun OwnerOverviewTab(
    vm: AppViewModel,
    onSelectTab: (OwnerTab) -> Unit,
    onOpenDevPanel: () -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val users by vm.allUsers.collectAsState()
    val videosState by vm.moderationVideos.collectAsState()
    val downloads by vm.allDownloads.collectAsState()
    val reports by vm.allReports.collectAsState()
    val tickets by vm.problemReports.collectAsState()
    val logs by vm.auditLogs.collectAsState()
    val config by vm.ownerControlConfig.collectAsState()
    val license by vm.ownerLicense.collectAsState()
    val payments by vm.ownerPayments.collectAsState()
    val media by vm.ownerMedia.collectAsState()
    val ads by vm.ownerAds.collectAsState()
    val adEvents by vm.adEvents.collectAsState()
    val deleteLogs by vm.ownerDeleteLogs.collectAsState()
    val vids = (videosState as? UiState.Success)?.data.orEmpty()

    val stats = remember(users, vids, downloads, logs, reports, tickets) {
        OwnerSystemPolicies.computePlatformStats(users, vids, downloads, logs, reports, tickets)
    }
    val adPerf = remember(media, ads, adEvents) {
        OwnerSystemPolicies.computeAdPerformance(media, ads, adEvents)
    }

    var lastPdfExport by remember { mutableStateOf<AuditExportResult?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            IndiaTikTokLogoHeader(
                title = "Owner Control Center",
                subtitle = "${SeedCatalog.OWNER_DISPLAY_NAME} (@${SeedCatalog.OWNER_USERNAME}) · ${SeedCatalog.APP_ID} · Phase 1 Owner System",
                logoSize = IndiaTikTokLogoSize.MEDIUM,
            )
        }

        // Live Real Metrics (ZERO invented numbers)
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MetricBox("Users", stats.totalUsers.toString(), Modifier.weight(1f))
                MetricBox("Creators", stats.totalCreators.toString(), Modifier.weight(1f))
                MetricBox("Videos", stats.totalVideos.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MetricBox("Views", stats.totalViews.toString(), Modifier.weight(1f))
                MetricBox("Downloads", stats.downloads.total.toString(), Modifier.weight(1f))
                MetricBox("Daily DL", stats.downloads.daily.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MetricBox("Weekly DL", stats.downloads.weekly.toString(), Modifier.weight(1f))
                MetricBox("Monthly DL", stats.downloads.monthly.toString(), Modifier.weight(1f))
                MetricBox("Activity", stats.totalActivity.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MetricBox("Ad Media", adPerf.totalUploadedMedia.toString(), Modifier.weight(1f))
                MetricBox("Campaigns", adPerf.totalCampaigns.toString(), Modifier.weight(1f))
                MetricBox("Open Reports", (stats.openReports + stats.openTickets).toString(), Modifier.weight(1f))
            }
        }

        // Master Default Status Strip
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Master Switch Status (Default: OFF)", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                    StatusRow("Monetization", config.monetizationEnabled)
                    StatusRow("Auto Monetization", config.automaticMonetizationEnabled)
                    StatusRow("Advertisements", config.advertisementsEnabled)
                    StatusRow("Auto Campaign Activation", config.automaticCampaignActivationEnabled)
                    StatusRow("Creator Payments", config.creatorPaymentsEnabled)
                    StatusRow("Automatic Payments", config.automaticPaymentsEnabled)
                    StatusRow("Ad Scheduling", config.adSchedulingEnabled)
                    StatusRow("Ad Playback", config.adPlaybackEnabled)
                }
            }
        }

        // Owner-Only PDF Download Audit Report Button
        if (vm.isVerifiedOwner) {
            item {
                Button(
                    onClick = {
                        val items = AuditReportExporter.buildOwnerSystemReportItems(
                            ownerEmail = SeedCatalog.OWNER_EMAIL,
                            licenseStatus = license?.status ?: "active",
                            totalUsers = stats.totalUsers,
                            totalCreators = stats.totalCreators,
                            totalVideos = stats.totalVideos,
                            totalViews = stats.totalViews,
                            totalDownloads = stats.downloads.total,
                            dailyDownloads = stats.downloads.daily,
                            monthlyDownloads = stats.downloads.monthly,
                            monetizationOn = config.monetizationEnabled,
                            adsOn = config.advertisementsEnabled,
                            creatorPaymentsOn = config.creatorPaymentsEnabled,
                            autoPaymentsOn = config.automaticPaymentsEnabled,
                            adSchedulingOn = config.adSchedulingEnabled,
                            adPlaybackOn = config.adPlaybackEnabled,
                            adDurationSec = config.adDurationSec,
                            adSkipEnabled = config.adSkipEnabled,
                            adSkipAfterSec = config.adSkipAfterSec,
                            paymentCount = payments.size,
                            openReports = stats.openReports,
                            openTickets = stats.openTickets,
                            weeklyDownloads = stats.downloads.weekly,
                            monetizationStatus = OwnerSystemPolicies.effectiveMonetizationStatus(config),
                            autoMonetizationOn = config.automaticMonetizationEnabled,
                            autoCampaignActivationOn = config.automaticCampaignActivationEnabled,
                            monetizationTargetInr = config.monetizationTargetAmountInr,
                            monetizationViewsTarget = config.monetizationViewsTarget,
                            uploadedAdMediaCount = adPerf.totalUploadedMedia,
                            activeCampaignCount = adPerf.activeCampaigns,
                            deleteLogCount = deleteLogs.size,
                        )
                        val missing = MissingSystemsChecker.inspect(context)
                        AuditReportExporter.exportReport(context, AuditReportFormat.PDF, items, missing)
                            .onSuccess { res ->
                                lastPdfExport = res
                                vm.showFeedbackMessage("Owner PDF saved: ${res.savedLocation}")
                            }
                            .onFailure { err ->
                                vm.showFeedbackMessage("PDF export failed: ${err.localizedMessage ?: "Error"}")
                            }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("owner_download_pdf_report_button"),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = "Download Owner Audit PDF Report", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("DOWNLOAD OWNER AUDIT REPORT (PDF)", fontWeight = FontWeight.Bold)
                }
            }

            lastPdfExport?.let { exported ->
                item {
                    Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, SuccessGreen), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Owner Audit PDF Ready", style = MaterialTheme.typography.titleSmall, color = SuccessGreen)
                                Text("${exported.savedLocation} (${exported.byteCount} bytes)", style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
                            }
                            OutlinedButton(
                                onClick = { AuditReportExporter.launchShareIntent(context, exported) },
                                border = BorderStroke(1.dp, SuccessGreen),
                                modifier = Modifier.height(48.dp),
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Share PDF", tint = SuccessGreen, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Share", color = SuccessGreen)
                            }
                        }
                    }
                }
            }
        }

        // Quick Controls
        item {
            Text("Quick Controls", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { onSelectTab(OwnerTab.MONETIZE) }, border = BorderStroke(1.dp, CrimsonPrimary), modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("Payments", color = CrimsonPrimary)
                }
                OutlinedButton(onClick = { onSelectTab(OwnerTab.ADS) }, border = BorderStroke(1.dp, CrimsonPrimary), modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("Ad Controls", color = CrimsonPrimary)
                }
                OutlinedButton(onClick = { onSelectTab(OwnerTab.SECURITY) }, border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("License")
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onOpenDevPanel,
                colors = ButtonDefaults.buttonColors(containerColor = NoirSurfaceElevated),
                border = BorderStroke(1.dp, CrimsonPrimary),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_dev_panel_button"),
            ) {
                Text("Open Two-Panel Dev Dashboard", color = NoirTextPrimary)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onSignOut,
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_sign_out_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Owner Logout", tint = NoirTextPrimary)
                Spacer(Modifier.width(6.dp))
                Text("Owner Logout (End Session)", color = NoirTextPrimary)
            }
        }

        item { Text("Recent Audit Log (${logs.size})", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary) }
        if (logs.isEmpty()) {
            item { Text("No audit entries recorded yet. All Owner changes append here immutably.", style = MaterialTheme.typography.bodySmall, color = NoirTextMuted) }
        } else {
            items(logs.take(10), key = { it.id }) { l ->
                Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("${l.action} → ${l.target}", style = MaterialTheme.typography.titleSmall, color = CrimsonPrimary)
                        Text("${l.previousValue} → ${l.newValue}", style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                        Text("By ${l.actorEmail}", style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, enabled: Boolean) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
        Text(
            text = if (enabled) "ON" else "OFF",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (enabled) WarningAmber else SuccessGreen,
        )
    }
}

@Composable
private fun OwnerVideosTab(vm: AppViewModel) {
    val state by vm.moderationVideos.collectAsState()
    val videos = (state as? UiState.Success)?.data.orEmpty()
    val sortedVideos = remember(videos) { FeedAndSocialHelpers.sortModerationVideosPendingFirst(videos) }
    val pendingCount = remember(sortedVideos) { sortedVideos.count { it.status.equals("pending", ignoreCase = true) } }
    val liveCount = remember(sortedVideos) { sortedVideos.count { it.status.trim().lowercase() in FeedAndSocialHelpers.LIVE_FEED_STATUSES } }
    val hiddenCount = remember(sortedVideos) { sortedVideos.count { it.status.trim().lowercase() in FeedAndSocialHelpers.HIDDEN_FEED_STATUSES } }
    var rejectTarget by remember { mutableStateOf<VideoRecord?>(null) }
    var rejectReason by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<VideoRecord?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Video Moderation (/owner/videos)", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Text("All new uploads go live on Home immediately. Use Hide or Delete to remove any wrong video from everyone's Home.", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
            if (state is UiState.Success) {
                Text(
                    "Live on Home: $liveCount · Old Pending: $pendingCount · Hidden/Removed: $hiddenCount · Total: ${sortedVideos.size}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (pendingCount > 0) WarningAmber else SuccessGreen,
                    modifier = Modifier.padding(top = 4.dp).testTag("owner_videos_pending_summary"),
                )
                if (pendingCount > 0 && vm.isVerifiedOwner) {
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { vm.approveAllPendingVideos() },
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_approve_all_pending_btn"),
                    ) {
                        Text("Approve All Old Pending ($pendingCount)", color = NoirBackground, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        when (val s = state) {
            is UiState.Loading -> item { Text("Loading moderation queue…", color = NoirTextSecondary) }
            is UiState.Error -> item {
                Surface(
                    color = CrimsonSoft,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().testTag("owner_videos_error_banner"),
                ) {
                    Text(
                        "Failed to load videos: ${s.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextPrimary,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
            is UiState.Success -> {
                if (sortedVideos.isEmpty()) {
                    item { Text("No uploaded videos yet.", color = NoirTextMuted) }
                } else {
                    items(sortedVideos, key = { it.id }) { v ->
                        val statusLower = v.status.trim().lowercase()
                        val isHidden = statusLower in FeedAndSocialHelpers.HIDDEN_FEED_STATUSES
                        val badgeLabel = when (statusLower) {
                            "approved" -> "LIVE"
                            "pending" -> "PENDING (LIVE)"
                            "hidden" -> "HIDDEN"
                            "removed" -> "REMOVED"
                            "rejected" -> "REJECTED"
                            else -> statusLower.uppercase()
                        }
                        val badgeColor = when {
                            statusLower == "approved" -> SuccessGreen
                            statusLower == "pending" -> WarningAmber
                            else -> CrimsonPrimary
                        }
                        Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("@${v.creatorUsername}", style = MaterialTheme.typography.titleSmall, color = CrimsonPrimary)
                                    Text(badgeLabel, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = badgeColor)
                                }
                                Text(v.caption, style = MaterialTheme.typography.bodyMedium, color = NoirTextPrimary)
                                if (v.rejectionReason.isNotBlank()) {
                                    Text("Reason: ${v.rejectionReason}", style = MaterialTheme.typography.labelSmall, color = CrimsonPrimary)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (statusLower != "approved") {
                                        Button(
                                            onClick = { vm.moderateVideo(v, "approved") },
                                            enabled = vm.isVerifiedOwner,
                                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_restore_video_${v.id}"),
                                        ) { Text(if (isHidden) "Restore" else "Approve", color = NoirBackground) }
                                    }
                                    if (!isHidden) {
                                        OutlinedButton(
                                            onClick = { vm.moderateVideo(v, "removed", "Hidden by Owner") },
                                            enabled = vm.isVerifiedOwner,
                                            border = BorderStroke(1.dp, NoirBorder),
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_hide_video_${v.id}"),
                                        ) { Text("Hide") }
                                    }
                                    OutlinedButton(
                                        onClick = { rejectTarget = v },
                                        enabled = vm.isVerifiedOwner,
                                        border = BorderStroke(1.dp, CrimsonPrimary),
                                        modifier = Modifier.weight(1f).height(48.dp),
                                    ) { Text("Reject", color = CrimsonPrimary) }
                                }
                                OutlinedButton(
                                    onClick = { deleteTarget = v },
                                    enabled = vm.isVerifiedOwner,
                                    border = BorderStroke(1.dp, CrimsonPrimary),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_hard_delete_video_${v.id}"),
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Permanently delete video", tint = CrimsonPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Permanent Delete (Owner Only)", color = CrimsonPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    rejectTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { rejectTarget = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Reject Video", color = NoirTextPrimary) },
            text = { NoirInputField(rejectReason, { rejectReason = it }, labelText = "Rejection reason", minLines = 2, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                Button(
                    onClick = {
                        vm.moderateVideo(target, "rejected", rejectReason.ifBlank { "Policy review" })
                        rejectReason = ""; rejectTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                ) { Text("Confirm Reject") }
            },
            dismissButton = { TextButton(onClick = { rejectTarget = null }) { Text("Cancel", color = NoirTextSecondary) } },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Permanently Delete Video?", color = CrimsonPrimary) },
            text = { Text("This deletes @${target.creatorUsername}'s video record permanently and logs it to ControlAuditLog. This cannot be undone.", color = NoirTextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteVideoPermanently(target)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                ) { Text("Delete Permanently") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel", color = NoirTextSecondary) } },
        )
    }
}

@Composable
private fun OwnerLanguagesTab(vm: AppViewModel) {
    val langs by vm.languages.collectAsState()
    var filter by remember { mutableStateOf("") }
    val shown = langs.filter {
        filter.isBlank() || it.name.contains(filter, true) || it.nativeName.contains(filter, true) || it.code.contains(filter, true)
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Languages (${langs.size}/41)", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Spacer(Modifier.height(6.dp))
            NoirInputField(filter, { filter = it }, labelText = "Filter languages…", singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        items(shown, key = { it.code }) { lang ->
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${lang.sortOrder}. ${lang.name} (${lang.code})", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                        Text("${lang.nativeName} · Spell-check: ${if (lang.spellCheckAvailable) "Yes" else "No"}${if (lang.scheduled) " · Scheduled" else ""}", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    }
                    Switch(checked = lang.enabled, enabled = vm.isVerifiedOwner, onCheckedChange = { vm.updateLanguage(lang, it, if (it) false else lang.scheduled) }, colors = SwitchDefaults.colors(checkedTrackColor = CrimsonPrimary))
                }
            }
        }
    }
}

@Composable
private fun OwnerFeaturesTab(vm: AppViewModel) {
    val flags by vm.featureFlags.collectAsState()
    val config by vm.ownerControlConfig.collectAsState()
    val settingsError by vm.ownerSettingsError.collectAsState()
    val settingsSaving by vm.ownerSettingsSaving.collectAsState()
    var pendingChange by remember { mutableStateOf<Pair<FeatureFlagRecord, Boolean>?>(null) }
    var pendingMasterToggle by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }

    val masterControls = listOf(
        Triple("advertisementsEnabled", "Ads Management", config.advertisementsEnabled) to "Default OFF. Shows/hides ads across feeds and ad placements.",
        Triple("monetizationEnabled", "Creator Monetization", config.monetizationEnabled) to "Default OFF. Enables creator monetization dashboards & eligibility.",
        Triple("creatorPaymentsEnabled", "Creator Payments", config.creatorPaymentsEnabled) to "Default OFF. Controls creator payout records and withdrawal UI.",
        Triple("musicLibraryEnabled", "Music Library", config.musicLibraryEnabled) to "Shows/hides the Music Library and song picker during video upload.",
        Triple("videoUploadsEnabled", "Video Upload", config.videoUploadsEnabled) to "Allows/pauses new creator video & photo uploads without deleting existing media.",
        Triple("commentsEnabled", "Comments", config.commentsEnabled) to "Allows/pauses posting new comments across videos.",
        Triple("likesEnabled", "Likes", config.likesEnabled) to "Allows/pauses video and comment likes.",
        Triple("sharingEnabled", "Sharing", config.sharingEnabled) to "Shows/hides Share actions and link sharing.",
        Triple("notificationsEnabled", "Notifications", config.notificationsEnabled) to "Shows/pauses in-app notifications feed for users.",
        Triple("appUpdatesEnabled", "App Updates", config.appUpdatesEnabled) to "Global ON/OFF switch for showing remote App Update prompts on app open.",
        Triple("downloadsEnabled", "Downloads", config.downloadsEnabled) to "Shows/hides video download button where allowed by creator.",
        Triple("creatorCenterEnabled", "Creator Center", config.creatorCenterEnabled) to "Default OFF. Controls Creator Studio analytics & tools visibility.",
        Triple("spellCheckEnabled", "Spell Check", config.spellCheckEnabled) to "Enables/disables spell-check & typo tolerance in captions/search.",
        Triple("copyrightCheckEnabled", "Internal Copyright Check", config.copyrightCheckEnabled) to "Checks uploaded videos against existing creator videos (stolen re-uploads only).",
        Triple("safeSearchEnabled", "Safe Search", config.safeSearchEnabled) to "Blocks explicit/adult terms and reported unsafe videos from feeds and search.",
    )

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Complete Owner ON/OFF Controls", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Surface(color = CrimsonSoft, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(
                    "All switches save to Firestore OwnerSettings/master so every user receives the same settings in real time. Turning a feature OFF hides or pauses it without deleting any data. Ads, Monetization, Creator Payments & Creator Center default to OFF.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextPrimary,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        if (settingsSaving) {
            item {
                Text("Saving setting to Firestore OwnerSettings/master…", style = MaterialTheme.typography.labelSmall, color = WarningAmber)
            }
        }
        settingsError?.let { err ->
            item {
                Surface(
                    color = CrimsonPrimary.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().testTag("owner_features_error_banner"),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(err, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { vm.retryOwnerSettingsSync() }) {
                                Text("Retry Sync", color = SuccessGreen)
                            }
                            TextButton(onClick = { vm.clearOwnerSettingsError() }) {
                                Text("Dismiss", color = CrimsonPrimary)
                            }
                        }
                    }
                }
            }
        }
        items(masterControls, key = { it.first.first }) { (triple, desc) ->
            val (key, label, isOn) = triple
            MasterControlCard(
                title = label,
                keyLabel = "$key · ${if (isOn) "ON" else "OFF"}",
                description = desc,
                checked = isOn,
                enabled = vm.isVerifiedOwner && !settingsSaving,
                onCheckedChange = { next -> pendingMasterToggle = Triple(key, label, next) },
            )
        }
        item {
            Spacer(Modifier.height(8.dp))
            Text("Legacy Feature Flags (/owner/features)", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
            Text(
                "8 documented FeatureFlags records synced to ControlAuditLog.",
                style = MaterialTheme.typography.bodySmall,
                color = NoirTextSecondary,
            )
        }
        items(flags, key = { "ff_${it.key}" }) { flag ->
            MasterControlCard(title = flag.label, keyLabel = flag.key, description = flag.description, checked = flag.enabled, enabled = vm.isVerifiedOwner, onCheckedChange = { next -> pendingChange = flag to next })
        }
    }

    pendingMasterToggle?.let { (key, label, next) ->
        AlertDialog(
            onDismissRequest = { pendingMasterToggle = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Confirm ${if (next) "Enable" else "Disable"} $label", color = NoirTextPrimary) },
            text = {
                Text(
                    "Set $label ($key) to ${if (next) "ON" else "OFF"} for all users in OwnerSettings/master?\n\nNo existing user data will be deleted.",
                    color = NoirTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (key in setOf("advertisementsEnabled", "monetizationEnabled", "creatorPaymentsEnabled")) {
                            vm.toggleMonetizationGroupSwitchForRole(key, next, label)
                        } else {
                            vm.toggleFeatureSwitchForRole(key, next, label)
                        }
                        pendingMasterToggle = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.testTag("confirm_master_control_change"),
                ) { Text("Confirm & Save") }
            },
            dismissButton = { TextButton(onClick = { pendingMasterToggle = null }) { Text("Cancel", color = NoirTextSecondary) } },
        )
    }

    pendingChange?.let { (flag, next) ->
        AlertDialog(
            onDismissRequest = { pendingChange = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Confirm Feature Change", color = NoirTextPrimary) },
            text = { Text("Change ${flag.key} from ${flag.enabled} to $next?\n\nThis logs immutably to ControlAuditLog.", color = NoirTextSecondary) },
            confirmButton = {
                Button(onClick = { vm.toggleFeatureFlag(flag, next); pendingChange = null }, colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary), modifier = Modifier.testTag("confirm_flag_change")) {
                    Text("Confirm & Log")
                }
            },
            dismissButton = { TextButton(onClick = { pendingChange = null }) { Text("Cancel", color = NoirTextSecondary) } },
        )
    }
}

@Composable
private fun OwnerReleasesTab(vm: AppViewModel) {
    val releases by vm.releases.collectAsState()
    var version by remember { mutableStateOf("1.0.1") }
    var channel by remember { mutableStateOf("production") }
    var notes by remember { mutableStateOf("") }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("App Releases (/owner/releases)", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary) }
        item {
            NoirInputField(version, { version = it }, labelText = "Version Name", singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            NoirInputField(channel, { channel = it }, labelText = "Channel", singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            NoirInputField(notes, { notes = it }, labelText = "Release Notes", minLines = 3, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Button(onClick = { vm.publishRelease(version, channel, notes); notes = "" }, enabled = vm.isVerifiedOwner && version.isNotBlank() && notes.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary), modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text("Record Release Entry")
            }
        }
        items(releases, key = { it.id }) { r ->
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("v${r.versionName} · ${r.channel}", style = MaterialTheme.typography.titleSmall, color = CrimsonPrimary)
                    Text(r.notes, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                }
            }
        }
    }
}

@Composable
private fun OwnerUpdatesTab(vm: AppViewModel) {
    val releases by vm.releases.collectAsState()
    val currentUpdate by vm.appUpdateConfig.collectAsState()
    val publishError by vm.updatePublishError.collectAsState()
    val publishing by vm.updatePublishBusy.collectAsState()

    var versionCodeText by remember(currentUpdate) {
        mutableStateOf((currentUpdate?.latestVersionCode ?: 1L).toString())
    }
    var versionName by remember(currentUpdate) {
        mutableStateOf(currentUpdate?.latestVersionName.orEmpty().ifBlank { "1.0.0" })
    }
    var updateMessage by remember(currentUpdate) {
        mutableStateOf(currentUpdate?.updateMessage.orEmpty())
    }
    var downloadUrl by remember(currentUpdate) {
        mutableStateOf(
            currentUpdate?.downloadUrl.orEmpty().ifBlank { AppUpdateAndRoleHelper.DEFAULT_APK_DOWNLOAD_URL }
        )
    }
    var mandatory by remember(currentUpdate) {
        mutableStateOf(currentUpdate?.mandatory == true)
    }
    var updateEnabled by remember(currentUpdate) {
        mutableStateOf(currentUpdate?.enabled ?: true)
    }
    var notifyAllUsers by remember { mutableStateOf(true) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("App Update Control (/owner/updates)", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Text(
                "Publish a new app version. Every user sees the update dialog on app open (optional = once per open; compulsory = blocks until updated). Logged releases: ${releases.size}.",
                style = MaterialTheme.typography.bodySmall,
                color = NoirTextSecondary,
            )
        }
        publishError?.let { err ->
            item {
                Surface(
                    color = CrimsonPrimary.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().testTag("owner_update_error_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(err, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.clearUpdatePublishError() }) {
                            Text("Dismiss", color = CrimsonPrimary)
                        }
                    }
                }
            }
        }
        statusBanner?.let { msg ->
            item {
                Surface(
                    color = SuccessGreen.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SuccessGreen),
                    modifier = Modifier.fillMaxWidth().testTag("owner_update_success_banner"),
                ) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary, modifier = Modifier.padding(12.dp))
                }
            }
        }
        item {
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Publish New Version", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                    NoirInputField(
                        value = versionCodeText,
                        onValueChange = { versionCodeText = it.filter { ch -> ch.isDigit() } },
                        labelText = "Version Code (e.g. 2)",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("owner_update_version_code"),
                    )
                    NoirInputField(
                        value = versionName,
                        onValueChange = { versionName = it },
                        labelText = "Version Name (e.g. 1.1.0)",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("owner_update_version_name"),
                    )
                    NoirInputField(
                        value = updateMessage,
                        onValueChange = { updateMessage = it },
                        labelText = "Update Message (shown to creators & users)",
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("owner_update_message"),
                    )
                    NoirInputField(
                        value = downloadUrl,
                        onValueChange = { downloadUrl = it },
                        labelText = "Download Link (leave blank for default KABRAZO.apk release)",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("owner_update_url"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Compulsory (Force Update)", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                            Text(
                                if (mandatory) "Users must update before continuing (no Later button)." else "Optional update — shown once per app open with Later button.",
                                style = MaterialTheme.typography.labelSmall,
                                color = NoirTextSecondary,
                            )
                        }
                        Switch(
                            checked = mandatory,
                            onCheckedChange = { mandatory = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = CrimsonPrimary),
                            modifier = Modifier.testTag("owner_update_mandatory_switch"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Update Prompt Enabled (ON/OFF)", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                            Text(
                                if (updateEnabled) "ON — users on older versions see this update dialog." else "OFF — update dialog is paused for all users.",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (updateEnabled) SuccessGreen else NoirTextSecondary,
                            )
                        }
                        Switch(
                            checked = updateEnabled,
                            onCheckedChange = { updateEnabled = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = SuccessGreen),
                            modifier = Modifier.testTag("owner_update_enabled_switch"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Send In-App Notification to All Users", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                            Text(
                                "Creates an alert in every user's Notifications tab. (Background FCM push requires server-side FCM setup.)",
                                style = MaterialTheme.typography.labelSmall,
                                color = NoirTextSecondary,
                            )
                        }
                        Switch(
                            checked = notifyAllUsers,
                            onCheckedChange = { notifyAllUsers = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = SuccessGreen),
                            modifier = Modifier.testTag("owner_update_notify_switch"),
                        )
                    }
                    Button(
                        onClick = {
                            statusBanner = null
                            val code = versionCodeText.toLongOrNull() ?: 1L
                            vm.publishAppUpdate(
                                versionCode = code,
                                versionName = versionName,
                                updateMessage = updateMessage,
                                downloadUrl = downloadUrl,
                                mandatory = mandatory,
                                notifyAllUsers = notifyAllUsers,
                                enabled = updateEnabled,
                                onComplete = { ok, msg ->
                                    if (ok) statusBanner = msg
                                },
                            )
                        },
                        enabled = vm.isVerifiedOwner && !publishing && versionName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_publish_update_button"),
                    ) {
                        Text(if (publishing) "Publishing…" else "Publish Update & Save")
                    }
                }
            }
        }
        currentUpdate?.let { cfg ->
            item {
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, NoirBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Active Update Config in Firestore", style = MaterialTheme.typography.titleSmall, color = if (cfg.enabled) SuccessGreen else WarningAmber)
                        Text("Version: v${cfg.latestVersionName} (code ${cfg.latestVersionCode}) · ${if (cfg.enabled) "ENABLED" else "DISABLED"}", style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                        Text("Type: ${if (cfg.mandatory) "COMPULSORY" else "OPTIONAL"}", style = MaterialTheme.typography.labelSmall, color = if (cfg.mandatory) WarningAmber else NoirTextSecondary)
                        if (cfg.updateMessage.isNotBlank()) {
                            Text("Message: ${cfg.updateMessage}", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                        }
                        Text(
                            "URL: ${AppUpdateAndRoleHelper.resolveDownloadUrl(cfg.downloadUrl)}",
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
private fun OwnerMaintenanceTab() {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Maintenance Guide (/owner/maintenance)", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            val checklist = listOf(
                "1. Separate Project & Data Safety: Preserves all existing users, videos, and Firestore data.",
                "2. Phase 1 Scope: Only the Owner System was upgraded; normal User and Creator flows were untouched.",
                "3. Defaults OFF: Monetization, Ads, Creator Payments, Auto Payments, Ad Scheduling, and Ad Playback all stay OFF until activated by the Owner.",
                "4. Payment Cap: Individual payments strictly enforce ₹0 to ₹50,000 in both Kotlin and local firestore.rules.",
                "5. Deploy Approval Required: Updated firestore.rules have NOT been deployed yet — approve before deploying.",
                "6. Manual External Setup: Firebase Storage, Brevo email key/DNS, FCM push alerts, and assetlinks.json host.",
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                checklist.forEach { item ->
                    Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                        Text(item, style = MaterialTheme.typography.bodyMedium, color = NoirTextSecondary, modifier = Modifier.padding(14.dp))
                    }
                }
            }
        }
    }
}
