package com.example.ui.screens.owner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.OwnerSystemPolicies
import com.example.data.UiState
import com.example.ui.screens.NoirInputField
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.CrimsonSoft
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.NoirBorder
import com.example.ui.theme.NoirSurfaceElevated
import com.example.ui.theme.NoirTextMuted
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.NoirTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.AppViewModel

@Composable
fun OwnerAnalyticsTab(vm: AppViewModel) {
    val users by vm.allUsers.collectAsState()
    val videosState by vm.moderationVideos.collectAsState()
    val downloads by vm.allDownloads.collectAsState()
    val reports by vm.allReports.collectAsState()
    val tickets by vm.problemReports.collectAsState()
    val logs by vm.auditLogs.collectAsState()
    val ads by vm.ownerAds.collectAsState()
    val adEvents by vm.adEvents.collectAsState()
    val media by vm.ownerMedia.collectAsState()
    val config by vm.ownerControlConfig.collectAsState()

    val vids = (videosState as? UiState.Success)?.data.orEmpty()
    val stats = remember(users, vids, downloads, logs, reports, tickets) {
        OwnerSystemPolicies.computePlatformStats(users, vids, downloads, logs, reports, tickets)
    }
    val adPerf = remember(media, ads, adEvents) {
        OwnerSystemPolicies.computeAdPerformance(media, ads, adEvents)
    }
    val remainingViews = OwnerSystemPolicies.computeRemainingViews(stats.totalViews, config.monetizationViewsTarget)
    val approvedVids = vids.count { it.status == "approved" }
    val pendingVids = vids.count { it.status == "pending" }
    val totalLikes = vids.sumOf { it.likesCount }
    val totalShares = vids.sumOf { it.sharesCount }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Platform Analytics (Live Data)", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Text("All numbers come strictly from live Firestore records — zero fake or estimated metrics.", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Users", stats.totalUsers.toString(), Modifier.weight(1f))
                StatCard("Creators", stats.totalCreators.toString(), Modifier.weight(1f))
                StatCard("Videos", stats.totalVideos.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Approved", approvedVids.toString(), Modifier.weight(1f))
                StatCard("Pending", pendingVids.toString(), Modifier.weight(1f))
                StatCard("Views", stats.totalViews.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Likes", totalLikes.toString(), Modifier.weight(1f))
                StatCard("Shares", totalShares.toString(), Modifier.weight(1f))
                StatCard("Activity", stats.totalActivity.toString(), Modifier.weight(1f))
            }
        }
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Monetization Views Target Progress", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                    Text("Actual Views: ${stats.totalViews}", style = MaterialTheme.typography.bodySmall, color = SuccessGreen)
                    Text("Selected Target: ${config.monetizationViewsTarget}", style = MaterialTheme.typography.bodySmall, color = InfoBlue)
                    Text("Remaining Views: $remainingViews", style = MaterialTheme.typography.bodySmall, color = WarningAmber)
                    Text("Owner Target Amount: ₹${config.monetizationTargetAmountInr.toInt()} (NOT actual earnings)", style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                }
            }
        }
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Ad Funnel Performance", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                    Text("Uploaded Owner Media: ${adPerf.totalUploadedMedia} (Active: ${adPerf.activeMediaCount})", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    Text("Campaigns: ${adPerf.totalCampaigns} · Active: ${adPerf.activeCampaigns} · Paused: ${adPerf.pausedCampaigns} · Done: ${adPerf.completedCampaigns}", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    Text("Impressions: ${adPerf.totalImpressions} · Clicks: ${adPerf.totalClicks} · Skips: ${adPerf.totalSkips}", style = MaterialTheme.typography.bodySmall, color = InfoBlue)
                }
            }
        }
    }
}

@Composable
fun OwnerDownloadsTab(vm: AppViewModel) {
    val downloads by vm.allDownloads.collectAsState()
    val dlStats = remember(downloads) { OwnerSystemPolicies.computeDownloadStats(downloads) }
    val maxBucket = remember(dlStats) { (dlStats.trend7Days.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Download Statistics", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Surface(color = CrimsonSoft, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(
                    "APP INSTALLS ONLY (AppDownloads collection). Video file downloads by viewers are tracked separately from app install events.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextPrimary,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Total Installs", dlStats.total.toString(), Modifier.weight(1f))
                StatCard("Daily", dlStats.daily.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Weekly (7d)", dlStats.weekly.toString(), Modifier.weight(1f))
                StatCard("Monthly", dlStats.monthly.toString(), Modifier.weight(1f))
            }
        }
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth().testTag("owner_download_trends_card")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("7-Day App Install Trend", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                    Row(
                        modifier = Modifier.fillMaxWidth().height(110.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        dlStats.trend7Days.forEach { point ->
                            val frac = (point.count.toFloat() / maxBucket.toFloat()).coerceIn(0.06f, 1f)
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                Text(point.count.toString(), style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height((72 * frac).dp)
                                        .background(if (point.count > 0) CrimsonPrimary else NoirBorder, RoundedCornerShape(4.dp))
                                )
                                Text(point.label.take(6), style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                            }
                        }
                    }
                }
            }
        }
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("App Installs vs Video Downloads", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                    Text("• App Installs (logged in AppDownloads): ${dlStats.total}", style = MaterialTheme.typography.bodySmall, color = SuccessGreen)
                    Text("• Video Downloads: Performed directly on users' devices via Android DownloadManager when a creator allows downloads; no cloud counter is invented.", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                }
            }
        }
    }
}

@Composable
fun OwnerActivityHistoryTab(vm: AppViewModel) {
    val logs by vm.auditLogs.collectAsState()
    var query by remember { mutableStateOf("") }
    val shown = remember(logs, query) {
        if (query.isBlank()) logs
        else logs.filter {
            it.action.contains(query, true) ||
                it.target.contains(query, true) ||
                it.newValue.contains(query, true) ||
                it.actorEmail.contains(query, true)
        }
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Owner Activity History (${logs.size})", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Text("Immutable append-only audit trail (ControlAuditLog). Cannot be edited or deleted.", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
            NoirInputField(
                query,
                { query = it },
                labelText = "Search actions, targets, or emails…",
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("owner_activity_search"),
            )
        }
        if (shown.isEmpty()) {
            item { Text("No matching Owner activity records found.", color = NoirTextMuted, style = MaterialTheme.typography.bodySmall) }
        } else {
            items(shown, key = { it.id }) { l ->
                Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${l.action} → ${l.target}", style = MaterialTheme.typography.titleSmall, color = CrimsonPrimary)
                        Text("${l.previousValue} → ${l.newValue}", style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                        Text("Actor: ${l.actorEmail}", style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = CrimsonPrimary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
        }
    }
}
