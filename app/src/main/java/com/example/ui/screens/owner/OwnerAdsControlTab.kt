package com.example.ui.screens.owner

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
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
import com.example.ui.util.MediaPickerHelper
import com.example.ui.util.OwnerAdPlaybackHelper
import com.example.ui.util.ResolvedMediaMeta
import com.example.ui.util.VideoCompressor
import com.example.ui.viewmodel.AppViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    var deleteTarget by remember { mutableStateOf<AdRecord?>(null) }

    // Upload New Ad dialog state
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showUploadAdDialog by remember { mutableStateOf(false) }
    var uploadTitle by remember { mutableStateOf("") }
    var uploadTargetUrl by remember { mutableStateOf("") }
    var uploadStartDate by remember { mutableStateOf(OwnerAdPlaybackHelper.todayIsoDate()) }
    var uploadEndDate by remember { mutableStateOf("") }
    var uploadMeta by remember { mutableStateOf<ResolvedMediaMeta?>(null) }
    var uploadInProgress by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableStateOf<Float?>(null) }
    var uploadStageLabel by remember { mutableStateOf("") }
    var uploadErrorMsg by remember { mutableStateOf<String?>(null) }

    fun handlePickedAdUri(uri: android.net.Uri, sourceLabel: String) {
        uploadErrorMsg = null
        scope.launch {
            try {
                val detectedMime = context.contentResolver.getType(uri).orEmpty()
                val meta = MediaPickerHelper.queryResolvedMediaMetaAsync(
                    context = context,
                    uri = uri,
                    fallbackMime = detectedMime,
                    sourceLabel = sourceLabel,
                    readDuration = detectedMime.startsWith("video/"),
                )
                val isImg = meta.mimeType.trim().lowercase().startsWith("image/") ||
                    MediaPickerHelper.isSupportedPhoto(meta.mimeType, meta.fileName)
                val isVid = meta.mimeType.trim().lowercase().startsWith("video/") ||
                    MediaPickerHelper.isSupportedVideo(meta.mimeType, meta.fileName)
                if (!isImg && !isVid) {
                    uploadErrorMsg = "Please choose a supported video or image file."
                    return@launch
                }
                uploadMeta = meta
                if (uploadTitle.isBlank()) {
                    uploadTitle = meta.fileName.substringBeforeLast('.').take(100)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                uploadErrorMsg = MediaPickerHelper.formatUploadThrowable(t, "Unable to read the selected file.")
            }
        }
    }

    val adVisualPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) handlePickedAdUri(uri, "Gallery")
    }

    val adOpenDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) handlePickedAdUri(uri, "Files")
    }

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
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    uploadErrorMsg = null
                    uploadStageLabel = ""
                    uploadProgress = null
                    if (uploadStartDate.isBlank()) uploadStartDate = OwnerAdPlaybackHelper.todayIsoDate()
                    showUploadAdDialog = true
                },
                enabled = vm.isVerifiedOwner && !uploadInProgress,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("owner_upload_new_ad_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = NoirTextPrimary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Upload New Ad", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = NoirTextPrimary)
            }
            if (visibleAds.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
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
            item { Text("No advertiser campaigns currently listed. Tap \"+ Upload New Ad\" above to add one.", color = NoirTextMuted, style = MaterialTheme.typography.bodySmall) }
        } else {
            items(visibleAds, key = { it.id }) { ad ->
                val checked = ad.id in selectedAdIds
                val isActive = ad.campaignStatus.equals("active", ignoreCase = true) && ad.status.equals("approved", ignoreCase = true)
                val thumbUrl = remember(ad, media) { OwnerAdPlaybackHelper.resolveAdThumbnailUrl(ad, media) }
                val mediaKind = remember(ad, media) { OwnerAdPlaybackHelper.resolveAdMediaType(ad, media) }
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
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(NoirBackground),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (thumbUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = thumbUrl,
                                        contentDescription = ad.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(56.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (mediaKind == "image") Icons.Filled.Image else Icons.Filled.Videocam,
                                        contentDescription = mediaKind,
                                        tint = NoirTextMuted,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(ad.title, style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary, modifier = Modifier.weight(1f, fill = false))
                                    Surface(color = InfoBlue.copy(alpha = 0.16f), shape = RoundedCornerShape(4.dp)) {
                                        Text(
                                            mediaKind.uppercase(),
                                            color = InfoBlue,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Text("Budget: ₹${ad.budgetInr.toInt()} · Approval: ${ad.status.uppercase()} · State: ${ad.campaignStatus.uppercase()}", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                                Text(
                                    "Impr: ${ad.impressions} · Clicks: ${ad.clicks} · Skips: ${ad.skipCount}" +
                                        (if (ad.startDate.isNotBlank()) " · Start: ${ad.startDate}" else "") +
                                        (if (ad.endDate.isNotBlank()) " · End: ${ad.endDate}" else ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InfoBlue,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Switch(
                                    checked = isActive,
                                    enabled = vm.isVerifiedOwner,
                                    onCheckedChange = { nextActive -> vm.toggleOwnerAdActive(ad, nextActive) },
                                    colors = SwitchDefaults.colors(checkedTrackColor = SuccessGreen),
                                    modifier = Modifier.testTag("owner_ad_active_switch_${ad.id}"),
                                )
                                Text(
                                    if (isActive) "Active ON" else "Active OFF",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isActive) SuccessGreen else NoirTextSecondary,
                                )
                            }
                            OutlinedButton(
                                onClick = { deleteTarget = ad },
                                enabled = vm.isVerifiedOwner,
                                border = BorderStroke(1.dp, CrimsonPrimary),
                                modifier = Modifier.height(48.dp).testTag("owner_ad_delete_button_${ad.id}"),
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete ad", tint = CrimsonPrimary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Delete", color = CrimsonPrimary)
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

    if (showUploadAdDialog) {
        val pickedIsVideo = uploadMeta?.let {
            it.mimeType.lowercase().startsWith("video/") || MediaPickerHelper.isSupportedVideo(it.mimeType, it.fileName)
        } ?: false
        val willAutoCompress = pickedIsVideo && VideoCompressor.needsCompression(uploadMeta?.sizeBytes ?: 0L)

        AlertDialog(
            onDismissRequest = { if (!uploadInProgress) showUploadAdDialog = false },
            containerColor = NoirSurfaceElevated,
            title = { Text("Upload New Ad", color = NoirTextPrimary) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        "Pick a video or image from your phone. Videos over 90 MB are automatically compressed to 720p H.264 before upload.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                if (MediaPickerHelper.isSystemPhotoPickerAvailable(context)) {
                                    MediaPickerHelper.safeLaunchPicker(
                                        action = {
                                            adVisualPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                            )
                                        },
                                        onError = { err -> uploadErrorMsg = err },
                                        fallbackAction = {
                                            adOpenDocLauncher.launch(arrayOf("video/*", "image/*"))
                                        },
                                    )
                                } else {
                                    adOpenDocLauncher.launch(arrayOf("video/*", "image/*"))
                                }
                            },
                            enabled = !uploadInProgress,
                            border = BorderStroke(1.dp, InfoBlue),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_ad_pick_media_button"),
                        ) { Text("Gallery", color = InfoBlue) }
                        OutlinedButton(
                            onClick = { adOpenDocLauncher.launch(arrayOf("video/*", "image/*")) },
                            enabled = !uploadInProgress,
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_ad_pick_files_button"),
                        ) { Text("Files", color = NoirTextPrimary) }
                    }

                    uploadMeta?.let { meta ->
                        Surface(
                            color = NoirBackground,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val sizeMb = if (meta.sizeBytes > 0L) String.format(java.util.Locale.US, "%.1f MB", meta.sizeBytes / (1024.0 * 1024.0)) else "size unknown"
                                Text("Selected: ${meta.fileName} ($sizeMb)", style = MaterialTheme.typography.labelLarge, color = SuccessGreen)
                                Text("Type: ${if (pickedIsVideo) "Video" else "Image"} · ${meta.sourceLabel}", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                            }
                        }
                    }

                    if (willAutoCompress) {
                        Surface(
                            color = WarningAmber.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, WarningAmber),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "This video is over 90 MB. It will be compressed automatically to 720p H.264 before uploading.",
                                style = MaterialTheme.typography.bodySmall,
                                color = WarningAmber,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }

                    NoirInputField(
                        value = uploadTitle,
                        onValueChange = { uploadTitle = it.take(100) },
                        labelText = "Ad Title (required)",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("owner_ad_title_input"),
                    )
                    NoirInputField(
                        value = uploadTargetUrl,
                        onValueChange = { uploadTargetUrl = it },
                        labelText = "Link to open on click (optional, https://...)",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("owner_ad_url_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        NoirInputField(
                            value = uploadStartDate,
                            onValueChange = { uploadStartDate = it },
                            labelText = "Start Date (YYYY-MM-DD)",
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("owner_ad_start_date_input"),
                        )
                        NoirInputField(
                            value = uploadEndDate,
                            onValueChange = { uploadEndDate = it },
                            labelText = "End Date (optional)",
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("owner_ad_end_date_input"),
                        )
                    }

                    if (uploadInProgress) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            val prog = uploadProgress
                            if (prog != null) {
                                LinearProgressIndicator(
                                    progress = { prog.coerceIn(0f, 1f) },
                                    color = CrimsonPrimary,
                                    trackColor = NoirBorder,
                                    modifier = Modifier.fillMaxWidth().testTag("owner_ad_upload_progress"),
                                )
                            } else {
                                LinearProgressIndicator(
                                    color = CrimsonPrimary,
                                    trackColor = NoirBorder,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Text(
                                uploadStageLabel.ifBlank { "Uploading ad…" },
                                style = MaterialTheme.typography.bodySmall,
                                color = InfoBlue,
                            )
                        }
                    }

                    uploadErrorMsg?.let { err ->
                        val isTooBig = err.contains("Video too big", ignoreCase = true)
                        Surface(
                            color = (if (isTooBig) WarningAmber else CrimsonPrimary).copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (isTooBig) WarningAmber else CrimsonPrimary),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                err,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isTooBig) WarningAmber else CrimsonPrimary,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val meta = uploadMeta
                        if (meta == null) {
                            uploadErrorMsg = "Please choose a video or image first."
                            return@Button
                        }
                        if (uploadTitle.trim().length < 2) {
                            uploadErrorMsg = "Please enter an ad title (at least 2 characters)."
                            return@Button
                        }
                        uploadErrorMsg = null
                        uploadInProgress = true
                        uploadProgress = 0f
                        uploadStageLabel = if (pickedIsVideo && VideoCompressor.needsCompression(meta.sizeBytes)) {
                            "Compressing video… 0%"
                        } else {
                            "Starting upload…"
                        }
                        vm.uploadAndCreateOwnerAd(
                            title = uploadTitle,
                            targetUrl = uploadTargetUrl,
                            startDate = uploadStartDate,
                            endDate = uploadEndDate,
                            localUriString = meta.uri.toString(),
                            mimeType = meta.mimeType,
                            fileName = meta.fileName,
                            sizeBytes = meta.sizeBytes,
                            context = context,
                            onProgress = { frac, stage ->
                                uploadProgress = frac
                                uploadStageLabel = stage
                            },
                            onComplete = { ok, message ->
                                uploadInProgress = false
                                if (ok) {
                                    uploadTitle = ""
                                    uploadTargetUrl = ""
                                    uploadStartDate = OwnerAdPlaybackHelper.todayIsoDate()
                                    uploadEndDate = ""
                                    uploadMeta = null
                                    uploadProgress = null
                                    uploadStageLabel = ""
                                    showUploadAdDialog = false
                                } else {
                                    uploadErrorMsg = message
                                }
                            },
                        )
                    },
                    enabled = !uploadInProgress,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.height(48.dp).testTag("owner_ad_submit_button"),
                ) { Text(if (uploadInProgress) "Uploading…" else "Upload & Activate Ad", color = NoirTextPrimary) }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!uploadInProgress) showUploadAdDialog = false },
                    enabled = !uploadInProgress,
                    modifier = Modifier.height(48.dp),
                ) { Text("Cancel", color = NoirTextSecondary) }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Delete Ad?", color = CrimsonPrimary) },
            text = {
                Text(
                    "\"${target.title}\" will be stopped, removed from active ad playback, and soft-deleted (recoverable in Delete logs).",
                    color = NoirTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteOwnerAd(target)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.height(48.dp),
                ) { Text("Delete", color = NoirTextPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }, modifier = Modifier.height(48.dp)) {
                    Text("Cancel", color = NoirTextSecondary)
                }
            },
        )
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
