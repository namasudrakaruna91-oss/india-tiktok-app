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
import com.example.ui.screens.owner.OwnerDeleteSystemTab
import com.example.ui.screens.owner.OwnerDownloadsTab
import com.example.ui.screens.owner.OwnerMediaUploadTab
import com.example.ui.screens.owner.OwnerMonetizationPaymentsTab
import com.example.ui.screens.owner.OwnerMusicManagementTab
import com.example.ui.screens.owner.OwnerReportsTab
import com.example.ui.screens.owner.OwnerSecurityTab
import com.example.ui.screens.owner.OwnerUsersAndCreatorsTab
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
            Text(
                "Signed in as ${vm.currentUserEmail}. Only the authorized Owner account (${SeedCatalog.OWNER_DISPLAY_NAME} / @${SeedCatalog.OWNER_USERNAME}) can open the Owner Console. Roles are enforced server-side in Firestore rules.",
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
    var rejectTarget by remember { mutableStateOf<VideoRecord?>(null) }
    var rejectReason by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<VideoRecord?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Video Moderation (/owner/videos)", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Text("Unapproved videos remain hidden from public feeds. Only the Owner can permanently delete.", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
        }
        if (videos.isEmpty()) {
            item { Text("Moderation queue is currently empty.", color = NoirTextMuted) }
        } else {
            items(videos, key = { it.id }) { v ->
                Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("@${v.creatorUsername}", style = MaterialTheme.typography.titleSmall, color = CrimsonPrimary)
                            Text(v.status.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = if (v.status == "approved") SuccessGreen else WarningAmber)
                        }
                        Text(v.caption, style = MaterialTheme.typography.bodyMedium, color = NoirTextPrimary)
                        if (v.rejectionReason.isNotBlank()) {
                            Text("Reason: ${v.rejectionReason}", style = MaterialTheme.typography.labelSmall, color = CrimsonPrimary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { vm.moderateVideo(v, "approved") },
                                enabled = vm.isVerifiedOwner,
                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Approve", color = NoirBackground) }
                            OutlinedButton(
                                onClick = { rejectTarget = v },
                                enabled = vm.isVerifiedOwner,
                                border = BorderStroke(1.dp, CrimsonPrimary),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Reject", color = CrimsonPrimary) }
                            OutlinedButton(
                                onClick = { vm.moderateVideo(v, "removed", "Removed by Owner") },
                                enabled = vm.isVerifiedOwner,
                                border = BorderStroke(1.dp, NoirBorder),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Remove") }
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
    var pendingChange by remember { mutableStateOf<Pair<FeatureFlagRecord, Boolean>?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Feature Flags (/owner/features)", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Surface(color = CrimsonSoft, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(
                    "8 documented flags shown below. Ads and Monetization flags default to OFF. Every change requires confirmation and logs to ControlAuditLog.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextPrimary,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        items(flags, key = { it.key }) { flag ->
            MasterControlCard(title = flag.label, keyLabel = flag.key, description = flag.description, checked = flag.enabled, enabled = vm.isVerifiedOwner, onCheckedChange = { next -> pendingChange = flag to next })
        }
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
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Release Center (/owner/updates)", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Text("Total logged releases: ${releases.size}. No APK/AAB is claimed until a real Gradle release build produces it.", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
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
