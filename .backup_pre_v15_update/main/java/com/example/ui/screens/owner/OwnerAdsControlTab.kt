package com.example.ui.screens.owner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AdRecord
import com.example.data.OwnerControlConfigRecord
import com.example.data.OwnerSystemPolicies
import com.example.data.SeedCatalog
import com.example.ui.components.MasterControlCard
import com.example.ui.screens.NoirInputField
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
import com.example.ui.viewmodel.AppViewModel
import kotlinx.coroutines.delay

@Composable
fun OwnerAdsControlTab(vm: AppViewModel) {
    val config by vm.ownerControlConfig.collectAsState()
    val ownerSettingsError by vm.ownerSettingsError.collectAsState()
    val ownerSettingsSaving by vm.ownerSettingsSaving.collectAsState()
    val ads by vm.ownerAds.collectAsState()
    val media by vm.ownerMedia.collectAsState()
    val adEvents by vm.adEvents.collectAsState()

    val visibleAds = remember(ads) { ads.filterNot { it.deleted } }
    val adPerf = remember(media, ads, adEvents) {
        OwnerSystemPolicies.computeAdPerformance(media, ads, adEvents)
    }

    var daysText by remember(config.adScheduleDays) { mutableStateOf(config.adScheduleDays.toString()) }
    var monthsText by remember(config.adScheduleMonths) { mutableStateOf(config.adScheduleMonths.toString()) }
    var yearsText by remember(config.adScheduleYears) { mutableStateOf(config.adScheduleYears.toString()) }
    var startDate by remember(config.adStartDate) { mutableStateOf(config.adStartDate) }
    var endDate by remember(config.adEndDate) { mutableStateOf(config.adEndDate) }
    var startTime by remember(config.adStartTime) { mutableStateOf(config.adStartTime) }
    var endTime by remember(config.adEndTime) { mutableStateOf(config.adEndTime) }
    var dailyLimitText by remember(config.adDailyCampaignLimit) { mutableStateOf(config.adDailyCampaignLimit.toString()) }
    var totalLimitText by remember(config.adTotalCampaignLimit) { mutableStateOf(config.adTotalCampaignLimit.toString()) }

    var selectedAdIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    var extendTarget by remember { mutableStateOf<AdRecord?>(null) }
    var extendEndDate by remember { mutableStateOf("") }

    // Live interactive Skip button timer preview (verifies 1s/2s/3s skip rule directly inside Owner Console)
    var previewRunning by remember { mutableStateOf(false) }
    var previewElapsed by remember { mutableIntStateOf(0) }
    var previewSkipped by remember { mutableStateOf(false) }

    var pendingToggle by remember { mutableStateOf<Triple<String, Boolean, (OwnerControlConfigRecord, Boolean) -> OwnerControlConfigRecord>?>(null) }

    LaunchedEffect(previewRunning, config.adDurationSec) {
        if (!previewRunning) return@LaunchedEffect
        val maxSec = config.adDurationSec.toInt().coerceAtLeast(1)
        while (previewRunning && previewElapsed < maxSec) {
            delay(1000L)
            previewElapsed++
        }
        previewRunning = false
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Advertisement Control (Owner Only)", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Surface(color = CrimsonSoft, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                val activePlayback = OwnerSystemPolicies.isAdPlaybackAllowed(config)
                Text(
                    "Default status: OFF. Owner can turn ON/OFF anytime. Effective playback now: ${if (activePlayback) "ACTIVE" else "OFF (BLOCKED — requires Master ON + Playback ON + Schedule ACTIVE)"}. Saved in OwnerSettings/master for all users.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextPrimary,
                    modifier = Modifier.padding(12.dp),
                )
            }
            if (ownerSettingsSaving) {
                Text(
                    "Saving Owner settings to Firestore…",
                    style = MaterialTheme.typography.labelSmall,
                    color = WarningAmber,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            ownerSettingsError?.let { err ->
                Surface(
                    color = CrimsonPrimary.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("owner_ads_settings_error_banner"),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(err, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { vm.retryOwnerSettingsSync() },
                                border = BorderStroke(1.dp, CrimsonPrimary),
                                modifier = Modifier.height(48.dp).testTag("owner_ads_settings_retry"),
                            ) { Text("Retry Sync", color = CrimsonPrimary) }
                            TextButton(
                                onClick = { vm.clearOwnerSettingsError() },
                                modifier = Modifier.height(48.dp),
                            ) { Text("Dismiss", color = NoirTextSecondary) }
                        }
                    }
                }
            }
        }

        // Master Advertisement Switches (ALL OFF by default)
        item {
            MasterControlCard(
                title = "Advertisements Master Switch",
                keyLabel = if (config.advertisementsEnabled) "STATUS: ON" else "STATUS: OFF (DEFAULT)",
                description = "Global switch for all advertisements.",
                checked = config.advertisementsEnabled,
                enabled = vm.isVerifiedOwner,
                onCheckedChange = { next ->
                    pendingToggle = Triple("Advertisements", next) { c, v -> c.copy(advertisementsEnabled = v) }
                },
            )
        }
        item {
            MasterControlCard(
                title = "Advertisement Playback",
                keyLabel = if (config.adPlaybackEnabled) "STATUS: ON" else "STATUS: OFF (DEFAULT)",
                description = "Keep OFF to block ad playback across all feeds.",
                checked = config.adPlaybackEnabled,
                enabled = vm.isVerifiedOwner,
                onCheckedChange = { next ->
                    pendingToggle = Triple("Advertisement Playback", next) { c, v -> c.copy(adPlaybackEnabled = v) }
                },
            )
        }
        item {
            MasterControlCard(
                title = "Advertisement Scheduling",
                keyLabel = if (config.adSchedulingEnabled) "STATUS: ON" else "STATUS: OFF (DEFAULT)",
                description = "Enable date/time scheduling rules for ads.",
                checked = config.adSchedulingEnabled,
                enabled = vm.isVerifiedOwner,
                onCheckedChange = { next ->
                    pendingToggle = Triple("Advertisement Scheduling", next) { c, v -> c.copy(adSchedulingEnabled = v) }
                },
            )
        }
        item {
            MasterControlCard(
                title = "Automatic Campaign Activation",
                keyLabel = if (config.automaticCampaignActivationEnabled) "STATUS: ON" else "STATUS: OFF (DEFAULT)",
                description = "Keep OFF so uploaded ads and campaigns never activate automatically.",
                checked = config.automaticCampaignActivationEnabled,
                enabled = vm.isVerifiedOwner,
                onCheckedChange = { next ->
                    pendingToggle = Triple("Automatic Campaign Activation", next) { c, v -> c.copy(automaticCampaignActivationEnabled = v) }
                },
            )
        }

        // Ad Performance Card (live real metrics only)
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, InfoBlue.copy(alpha = 0.5f)), modifier = Modifier.fillMaxWidth().testTag("owner_ad_performance_card")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Ad Performance (Live Firestore)", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                    Text("Uploaded Owner Media: ${adPerf.totalUploadedMedia} (Active: ${adPerf.activeMediaCount} · Deleted: ${adPerf.deletedMediaCount})", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    Text("Campaigns: ${adPerf.totalCampaigns} · Active: ${adPerf.activeCampaigns} · Paused: ${adPerf.pausedCampaigns} · Completed: ${adPerf.completedCampaigns} · Pending: ${adPerf.pendingCampaigns}", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    Text("Impressions: ${adPerf.totalImpressions} · Clicks: ${adPerf.totalClicks} · Skips: ${adPerf.totalSkips}", style = MaterialTheme.typography.labelLarge, color = InfoBlue)
                }
            }
        }

        // Duration Selector (exact 15 options: 1s..60s)
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Ad Duration: ${config.adDurationSec} seconds", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                    Text("Select 1 of 15 allowed durations (1s – 60s):", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    SeedCatalog.AD_DURATION_OPTIONS_SEC.chunked(5).forEach { rowValues ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            rowValues.forEach { sec ->
                                val selected = config.adDurationSec.toInt() == sec
                                Surface(
                                    onClick = {
                                        if (vm.isVerifiedOwner) {
                                            vm.updateOwnerConfig(
                                                next = config.copy(adDurationSec = sec.toLong()),
                                                auditAction = "set_ad_duration",
                                                prevSummary = "${config.adDurationSec}s",
                                                newSummary = "${sec}s",
                                            )
                                        }
                                    },
                                    color = if (selected) CrimsonPrimary else NoirBackground,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (selected) CrimsonPrimary else NoirBorder),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("ad_duration_$sec"),
                                ) {
                                    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                        Text("${sec}s", color = if (selected) NoirTextPrimary else NoirTextSecondary, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Skip Button Control (1s / 2s / 3s + Live Preview Timer)
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Skip Button Control", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                            Text("Appears automatically after selected wait time", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                        }
                        Switch(
                            checked = config.adSkipEnabled,
                            enabled = vm.isVerifiedOwner,
                            onCheckedChange = { enabled ->
                                vm.updateOwnerConfig(
                                    next = config.copy(adSkipEnabled = enabled),
                                    auditAction = "toggle_ad_skip",
                                    prevSummary = config.adSkipEnabled.toString(),
                                    newSummary = enabled.toString(),
                                )
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = CrimsonPrimary),
                            modifier = Modifier.testTag("ad_skip_toggle"),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SeedCatalog.AD_SKIP_OPTIONS_SEC.forEach { sec ->
                            val selected = config.adSkipAfterSec.toInt() == sec
                            Surface(
                                onClick = {
                                    if (vm.isVerifiedOwner) {
                                        vm.updateOwnerConfig(
                                            next = config.copy(adSkipAfterSec = sec.toLong()),
                                            auditAction = "set_ad_skip_delay",
                                            prevSummary = "${config.adSkipAfterSec}s",
                                            newSummary = "${sec}s",
                                        )
                                    }
                                },
                                color = if (selected) CrimsonPrimary else NoirBackground,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selected) CrimsonPrimary else NoirBorder),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("ad_skip_after_$sec"),
                            ) {
                                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Skip ${sec}s", color = if (selected) NoirTextPrimary else NoirTextSecondary, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }

                    // Interactive preview strip
                    val showSkip = OwnerSystemPolicies.shouldShowSkipButton(config, previewElapsed)
                    Surface(color = NoirBackground, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, InfoBlue.copy(alpha = 0.5f)), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(10.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = when {
                                    previewSkipped -> "Preview skipped immediately!"
                                    !config.adSkipEnabled -> "Skip disabled (${previewElapsed}s/${config.adDurationSec}s)"
                                    showSkip -> "Elapsed ${previewElapsed}s/${config.adDurationSec}s"
                                    else -> "Skip in ${(config.adSkipAfterSec - previewElapsed).coerceAtLeast(0)}s…"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            if (previewRunning && showSkip && !previewSkipped) {
                                Button(
                                    onClick = { previewRunning = false; previewSkipped = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                    modifier = Modifier.height(48.dp).testTag("ad_preview_skip_now"),
                                ) { Text("Skip Ad", color = NoirBackground) }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        previewElapsed = 0
                                        previewSkipped = false
                                        previewRunning = true
                                    },
                                    border = BorderStroke(1.dp, InfoBlue),
                                    modifier = Modifier.height(48.dp).testTag("ad_preview_start_timer"),
                                ) { Text("Test Timer", color = InfoBlue) }
                            }
                        }
                    }
                }
            }
        }

        // Schedule Controls (Days / Months / Years / Dates / Times + Pause / Resume / Stop)
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Ad Schedule Controls", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                        val stColor = when (config.adScheduleStatus) {
                            "active" -> SuccessGreen
                            "paused" -> WarningAmber
                            else -> CrimsonPrimary
                        }
                        Surface(color = stColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                            Text(config.adScheduleStatus.uppercase(), color = stColor, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        NoirInputField(daysText, { daysText = it.filter(Char::isDigit) }, labelText = "Days", singleLine = true, modifier = Modifier.weight(1f))
                        NoirInputField(monthsText, { monthsText = it.filter(Char::isDigit) }, labelText = "Months", singleLine = true, modifier = Modifier.weight(1f))
                        NoirInputField(yearsText, { yearsText = it.filter(Char::isDigit) }, labelText = "Years", singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        NoirInputField(startDate, { startDate = it }, labelText = "Start Date", singleLine = true, modifier = Modifier.weight(1f))
                        NoirInputField(endDate, { endDate = it }, labelText = "End Date", singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        NoirInputField(startTime, { startTime = it }, labelText = "Start Time", singleLine = true, modifier = Modifier.weight(1f))
                        NoirInputField(endTime, { endTime = it }, labelText = "End Time", singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        NoirInputField(dailyLimitText, { dailyLimitText = it.filter(Char::isDigit) }, labelText = "Daily Limit (0=No cap)", singleLine = true, modifier = Modifier.weight(1f))
                        NoirInputField(totalLimitText, { totalLimitText = it.filter(Char::isDigit) }, labelText = "Total Limit (0=No cap)", singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Button(
                        onClick = {
                            vm.updateOwnerConfig(
                                next = config.copy(
                                    adScheduleDays = daysText.toLongOrNull() ?: 0L,
                                    adScheduleMonths = monthsText.toLongOrNull() ?: 0L,
                                    adScheduleYears = yearsText.toLongOrNull() ?: 0L,
                                    adStartDate = startDate,
                                    adEndDate = endDate,
                                    adStartTime = startTime,
                                    adEndTime = endTime,
                                    adDailyCampaignLimit = dailyLimitText.toLongOrNull() ?: 0L,
                                    adTotalCampaignLimit = totalLimitText.toLongOrNull() ?: 0L,
                                ),
                                auditAction = "update_ad_schedule",
                                prevSummary = "${config.adStartDate}..${config.adEndDate}",
                                newSummary = "${daysText}d/${monthsText}m/${yearsText}y $startDate..$endDate dLim=$dailyLimitText tLim=$totalLimitText",
                            )
                        },
                        enabled = vm.isVerifiedOwner,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_ad_schedule_button"),
                    ) { Text("Save Schedule & Limits") }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                vm.updateOwnerConfig(
                                    next = config.copy(adScheduleStatus = "active"),
                                    auditAction = "resume_ads_schedule",
                                    prevSummary = config.adScheduleStatus,
                                    newSummary = "active",
                                )
                            },
                            enabled = vm.isVerifiedOwner && config.adScheduleStatus != "active",
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("ad_schedule_resume"),
                        ) { Text("Resume", color = NoirBackground) }
                        OutlinedButton(
                            onClick = {
                                vm.updateOwnerConfig(
                                    next = config.copy(adScheduleStatus = "paused"),
                                    auditAction = "pause_ads_schedule",
                                    prevSummary = config.adScheduleStatus,
                                    newSummary = "paused",
                                )
                            },
                            enabled = vm.isVerifiedOwner && config.adScheduleStatus != "paused",
                            border = BorderStroke(1.dp, WarningAmber),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("ad_schedule_pause"),
                        ) { Text("Pause", color = WarningAmber) }
                        OutlinedButton(
                            onClick = {
                                vm.updateOwnerConfig(
                                    next = config.copy(adScheduleStatus = "stopped", adPlaybackEnabled = false),
                                    auditAction = "stop_ads_schedule",
                                    prevSummary = config.adScheduleStatus,
                                    newSummary = "stopped",
                                )
                            },
                            enabled = vm.isVerifiedOwner && config.adScheduleStatus != "stopped",
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("ad_schedule_stop"),
                        ) { Text("Stop", color = CrimsonPrimary) }
                    }
                }
            }
        }

        // Ad Quantity & Multi-Select Bulk Manager (no small app-level campaign cap)
        item {
            Spacer(Modifier.height(4.dp))
            Text("Campaign Manager (${visibleAds.size} campaigns · No app cap)", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
            if (visibleAds.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    OutlinedButton(
                        onClick = {
                            val chosen = visibleAds.filter { it.id in selectedAdIds }
                            vm.bulkPauseAdCampaigns(chosen)
                            selectedAdIds = emptySet()
                        },
                        enabled = vm.isVerifiedOwner && selectedAdIds.isNotEmpty(),
                        border = BorderStroke(1.dp, WarningAmber),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("ads_bulk_pause_button"),
                    ) { Text("Pause (${selectedAdIds.size})", color = WarningAmber) }
                    OutlinedButton(
                        onClick = { confirmBulkDelete = true },
                        enabled = vm.isVerifiedOwner && selectedAdIds.isNotEmpty(),
                        border = BorderStroke(1.dp, CrimsonPrimary),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("ads_bulk_delete_button"),
                    ) { Text("Delete (${selectedAdIds.size})", color = CrimsonPrimary) }
                }
            }
        }
        if (visibleAds.isEmpty()) {
            item { Text("No advertiser campaigns currently listed.", color = NoirTextMuted, style = MaterialTheme.typography.bodySmall) }
        } else {
            items(visibleAds, key = { it.id }) { ad ->
                val checked = ad.id in selectedAdIds
                Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, if (checked) CrimsonPrimary else NoirBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isSel ->
                                    selectedAdIds = if (isSel) selectedAdIds + ad.id else selectedAdIds - ad.id
                                },
                                colors = CheckboxDefaults.colors(checkedColor = CrimsonPrimary),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ad.title, style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                                Text("Budget: ₹${ad.budgetInr.toInt()} · Approval: ${ad.status.uppercase()} · State: ${ad.campaignStatus.uppercase()}", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                                Text("Impr: ${ad.impressions} · Clicks: ${ad.clicks} · Skips: ${ad.skipCount}${if (ad.endDate.isNotBlank()) " · End: ${ad.endDate}" else ""}", style = MaterialTheme.typography.labelSmall, color = InfoBlue)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { vm.reviewAdCampaign(ad, "approved"); vm.updateAdCampaignControl(ad, "active") },
                                enabled = vm.isVerifiedOwner,
                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Approve", color = NoirBackground) }
                            OutlinedButton(
                                onClick = { vm.updateAdCampaignControl(ad, if (ad.campaignStatus == "paused") "active" else "paused") },
                                enabled = vm.isVerifiedOwner,
                                border = BorderStroke(1.dp, WarningAmber),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text(if (ad.campaignStatus == "paused") "Resume" else "Pause", color = WarningAmber) }
                            OutlinedButton(
                                onClick = { extendTarget = ad; extendEndDate = ad.endDate },
                                enabled = vm.isVerifiedOwner,
                                border = BorderStroke(1.dp, InfoBlue),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Extend", color = InfoBlue) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { vm.updateAdCampaignControl(ad, "stopped") },
                                enabled = vm.isVerifiedOwner,
                                border = BorderStroke(1.dp, NoirBorder),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Stop") }
                            OutlinedButton(
                                onClick = { vm.reviewAdCampaign(ad, "rejected") },
                                enabled = vm.isVerifiedOwner,
                                border = BorderStroke(1.dp, CrimsonPrimary),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Reject", color = CrimsonPrimary) }
                        }
                    }
                }
            }
        }
    }

    if (confirmBulkDelete) {
        val chosen = visibleAds.filter { it.id in selectedAdIds }
        AlertDialog(
            onDismissRequest = { confirmBulkDelete = false },
            containerColor = NoirSurfaceElevated,
            title = { Text("Remove ${chosen.size} Campaigns?", color = CrimsonPrimary) },
            text = { Text("Selected campaigns will be stopped, soft-deleted (recoverable in Delete tab), and logged to OwnerDeleteLogs.", color = NoirTextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        vm.bulkDeleteAdCampaigns(chosen)
                        selectedAdIds = emptySet()
                        confirmBulkDelete = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                ) { Text("Confirm Remove") }
            },
            dismissButton = { TextButton(onClick = { confirmBulkDelete = false }) { Text("Cancel", color = NoirTextSecondary) } },
        )
    }

    extendTarget?.let { ad ->
        AlertDialog(
            onDismissRequest = { extendTarget = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Extend Campaign", color = NoirTextPrimary) },
            text = {
                NoirInputField(extendEndDate, { extendEndDate = it }, labelText = "New End Date (e.g. 2027-01-31)", singleLine = true, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.updateAdCampaignControl(ad, ad.campaignStatus.ifBlank { "active" }, endDate = extendEndDate)
                        extendTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                ) { Text("Save Extension") }
            },
            dismissButton = { TextButton(onClick = { extendTarget = null }) { Text("Cancel", color = NoirTextSecondary) } },
        )
    }

    pendingToggle?.let { (label, next, updater) ->
        AlertDialog(
            onDismissRequest = { pendingToggle = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Confirm $label", color = NoirTextPrimary) },
            text = {
                Text(
                    "Set $label to ${if (next) "ON" else "OFF"}? This change is logged immutably to ControlAuditLog.",
                    color = NoirTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.updateOwnerConfig(
                            next = updater(config, next),
                            auditAction = "toggle_${label.lowercase().replace(" ", "_")}",
                            prevSummary = (!next).toString(),
                            newSummary = next.toString(),
                        )
                        pendingToggle = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { pendingToggle = null }) { Text("Cancel", color = NoirTextSecondary) }
            },
        )
    }
}
