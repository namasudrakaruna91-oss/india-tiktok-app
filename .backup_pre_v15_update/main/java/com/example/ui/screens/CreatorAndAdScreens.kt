package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.UiState
import com.example.ui.components.IndiaTikTokLogoBanner
import com.example.ui.components.IndiaTikTokLogoHeader
import com.example.ui.components.IndiaTikTokLogoSize
import com.example.ui.components.formatCount
import com.example.ui.navigation.AppRoute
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
import com.example.ui.viewmodel.AppViewModel

// /studio
@Composable
fun CreatorStudioScreen(vm: AppViewModel, onNavigate: (AppRoute, String) -> Unit) {
    val myVideosState by vm.myVideos.collectAsState()
    val flags by vm.featureFlags.collectAsState()
    val ownerConfig by vm.ownerControlConfig.collectAsState()
    val studioEnabled = ownerConfig.creatorCenterEnabled || flags.firstOrNull { it.key == "creator_center" }?.enabled == true
    val vids = (myVideosState as? UiState.Success)?.data.orEmpty()
    val totalViews = vids.sumOf { it.viewsCount }
    val pending = vids.count { it.status == "pending" }
    val approved = vids.count { it.status == "approved" }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            IndiaTikTokLogoHeader(
                title = "Creator Center",
                subtitle = if (studioEnabled) "Creator Center is ON" else "Creator Center is currently OFF (Owner control)",
                logoSize = IndiaTikTokLogoSize.MEDIUM,
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MetricBox("My Videos", vids.size.toString(), Modifier.weight(1f))
                MetricBox("Approved", approved.toString(), Modifier.weight(1f))
                MetricBox("Pending", pending.toString(), Modifier.weight(1f))
            }
        }
        item { MetricBox("Total Views", formatCount(totalViews), Modifier.fillMaxWidth()) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onNavigate(AppRoute.UPLOAD, "") },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) { Text("Upload New") }
                OutlinedButton(
                    onClick = { onNavigate(AppRoute.STUDIO_MONETIZATION, "") },
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) { Text("Monetization", color = CrimsonPrimary) }
            }
        }
    }
}

// /studio/monetization
@Composable
fun StudioMonetizationScreen(vm: AppViewModel) {
    val flags by vm.featureFlags.collectAsState()
    val ownerConfig by vm.ownerControlConfig.collectAsState()
    val milestones by vm.milestones.collectAsState()
    val apps by vm.monetizationApps.collectAsState()
    val monEnabled = ownerConfig.monetizationEnabled || flags.firstOrNull { it.key == "creator_monetization" }?.enabled == true

    var reason by remember { mutableStateOf("") }
    var holder by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("UPI") }
    var maskedRef by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.MonetizationOn, null, tint = CrimsonPrimary)
                Text("Creator Monetization", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            }
            Surface(color = if (monEnabled) SuccessGreen.copy(alpha = 0.16f) else CrimsonSoft, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(
                    if (monEnabled) "Monetization is currently ON (enabled by Owner). Real payouts still require a verified payment provider and Owner approval."
                    else "Monetization is currently OFF (disabled by Owner). Features stay inactive until the Owner turns the switch ON.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextPrimary,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        item { Text("Milestones", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary) }
        items(milestones) { m ->
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(m.title, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                        Text("${formatCount(m.targetFollowers)} followers · ${formatCount(m.targetViews)} views", style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                    }
                    Text(m.rewardLabel, style = MaterialTheme.typography.labelMedium, color = CrimsonPrimary)
                }
            }
        }
        item {
            Text("Apply for Review (${apps.size} submitted)", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
            Spacer(Modifier.height(6.dp))
            NoirInputField(reason, { reason = it }, labelText = "Why should your channel qualify?", minLines = 2, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { vm.submitMonetizationApplication(reason); reason = "" },
                enabled = reason.trim().length >= 5,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text("Submit Application") }
        }
        item {
            Text("Private Masked Payout Reference", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
            Text("Store only masked references (never raw passwords or card numbers).", style = MaterialTheme.typography.bodySmall, color = NoirTextMuted)
            Spacer(Modifier.height(6.dp))
            NoirInputField(holder, { holder = it }, labelText = "Account Holder Name", singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            NoirInputField(method, { method = it }, labelText = "Method (UPI / Bank)", singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            NoirInputField(maskedRef, { maskedRef = it }, labelText = "Masked Reference (e.g., ••••@okaxis)", singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { vm.savePayoutDetails(holder, method, maskedRef); holder = ""; maskedRef = "" },
                enabled = holder.isNotBlank() && maskedRef.isNotBlank(),
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text("Save Masked Details") }
        }
    }
}

// /advertise
@Composable
fun AdvertiseIntroScreen(onNavigate: (AppRoute, String) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            IndiaTikTokLogoBanner(
                maxWidth = 210.dp,
                cornerRadius = 16.dp,
                showBorder = true,
                testTag = "advertise_logo_banner",
            )
        }
        item {
            Text("Advertise on KABRAZO", style = MaterialTheme.typography.headlineLarge, color = NoirTextPrimary)
            Text("Reach Trending Videos audiences across 41 regional languages. All ads require Owner approval prior to public delivery.", style = MaterialTheme.typography.bodyLarge, color = NoirTextSecondary)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onNavigate(AppRoute.ADVERTISER_DASHBOARD, "") },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) { Text("Dashboard") }
                OutlinedButton(
                    onClick = { onNavigate(AppRoute.ADVERTISER_NEW_CAMPAIGN, "") },
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) { Text("New Campaign", color = CrimsonPrimary) }
            }
        }
    }
}

// /advertiser
@Composable
fun AdvertiserDashboardScreen(vm: AppViewModel, onNavigate: (AppRoute, String) -> Unit) {
    val myAds by vm.myAds.collectAsState()
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Advertiser Dashboard", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
                Button(onClick = { onNavigate(AppRoute.ADVERTISER_NEW_CAMPAIGN, "") }, colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)) {
                    Text("+ New")
                }
            }
        }
        if (myAds.isEmpty()) {
            item {
                Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Campaign, null, tint = NoirTextMuted)
                        Text("No campaigns yet", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                        Text("Submit a campaign for Owner review to appear in feeds.", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    }
                }
            }
        } else {
            items(myAds, key = { it.id }) { ad ->
                Surface(
                    onClick = { onNavigate(AppRoute.ADVERTISER_CAMPAIGN_ANALYTICS, ad.id) },
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, NoirBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ad.title, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                            Text("₹${ad.budgetInr.toInt()} · ${ad.impressions} impr · ${ad.clicks} clicks", style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                        }
                        Text(ad.status.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = if (ad.status == "approved") SuccessGreen else WarningAmber)
                    }
                }
            }
        }
    }
}

// /advertiser/campaigns
@Composable
fun NewCampaignScreen(vm: AppViewModel, onDone: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var headline by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var budget by remember { mutableStateOf("5000") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("New Ad Campaign", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Text("Submitted as pending. Owner approval required before public delivery.", style = MaterialTheme.typography.bodySmall, color = WarningAmber)
        }
        item { NoirInputField(title, { title = it }, labelText = "Campaign Title", singleLine = true, modifier = Modifier.fillMaxWidth().testTag("campaign_title_input")) }
        item { NoirInputField(headline, { headline = it }, labelText = "Ad Headline", minLines = 2, modifier = Modifier.fillMaxWidth()) }
        item { NoirInputField(url, { url = it }, labelText = "Target URL", singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { NoirInputField(budget, { budget = it }, labelText = "Budget (INR)", singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item {
            Button(
                onClick = {
                    vm.createAdCampaign(title, headline, url, budget.toDoubleOrNull() ?: 0.0)
                    onDone()
                },
                enabled = title.trim().length >= 2,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("submit_campaign_button"),
            ) { Text("Submit Campaign for Approval") }
        }
    }
}

// /advertiser/campaigns/:campaignId
@Composable
fun CampaignAnalyticsScreen(vm: AppViewModel, campaignId: String) {
    val myAds by vm.myAds.collectAsState()
    val ad = myAds.firstOrNull { it.id == campaignId }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Campaign Analytics", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary) }
        if (ad == null) {
            item { Text("Campaign ID: $campaignId", color = NoirTextSecondary) }
        } else {
            item {
                Text(ad.title, style = MaterialTheme.typography.titleLarge, color = CrimsonPrimary)
                Text("Status: ${ad.status.uppercase()}", style = MaterialTheme.typography.labelLarge, color = NoirTextSecondary)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricBox("Impressions", ad.impressions.toString(), Modifier.weight(1f))
                    MetricBox("Clicks", ad.clicks.toString(), Modifier.weight(1f))
                    MetricBox("Budget", "₹${ad.budgetInr.toInt()}", Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun MetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = NoirSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, NoirBorder),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
        }
    }
}
