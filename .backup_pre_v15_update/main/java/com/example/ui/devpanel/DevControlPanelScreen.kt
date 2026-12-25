package com.example.ui.devpanel

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.SeedCatalog
import com.example.ui.navigation.AppRoute
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.UploadVideoScreen
import com.example.ui.screens.VerticalFeedScreen
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.NoirBackground
import com.example.ui.theme.NoirBorder
import com.example.ui.theme.NoirSurface
import com.example.ui.theme.NoirSurfaceElevated
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.NoirTextSecondary
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.AppViewModel
import kotlinx.coroutines.launch

@Composable
fun DevControlPanelScreen(
    vm: AppViewModel,
    onNavigate: (AppRoute, String) -> Unit,
    onClose: () -> Unit,
) {
    val isPermittedDeveloper by vm.isPermittedDeveloper.collectAsState()
    val canControlMonetization by vm.canControlMonetization.collectAsState()
    val canControlFeatures by vm.canControlFeatures.collectAsState()
    val ownerConfig by vm.ownerControlConfig.collectAsState()
    val ownerSettingsError by vm.ownerSettingsError.collectAsState()
    val copyrightClaims by vm.ownerCopyrightClaims.collectAsState()
    val reports by vm.devVisibleReports.collectAsState()
    val appUpdate by vm.appUpdateConfig.collectAsState()
    var showPreviewOverlay by remember { mutableStateOf(false) }
    var showDevSummary by remember { mutableStateOf(false) }
    var previewRoute by remember { mutableStateOf(AppRoute.HOME) }

    BackHandler {
        when {
            showPreviewOverlay -> showPreviewOverlay = false
            showDevSummary -> showDevSummary = false
            else -> onClose()
        }
    }

    // Strict Owner / Permitted Developer gate: normal users cannot view diagnostics, logs, or settings
    if (!vm.isVerifiedOwner && !isPermittedDeveloper) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(NoirBackground)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Filled.Lock, contentDescription = "Developer access restricted", tint = CrimsonPrimary, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(12.dp))
            Text("Developer Access Required", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Spacer(Modifier.height(8.dp))
            Text(
                "This panel is restricted to the verified Owner (${SeedCatalog.OWNER_EMAIL}) and active Developers approved by the Owner.",
                style = MaterialTheme.typography.bodyMedium,
                color = NoirTextSecondary,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onClose, colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)) {
                Text("Return")
            }
        }
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val savedTasksJson by vm.devTasksJson.collectAsState()
    val savedDraft by vm.devDraftScript.collectAsState()
    val videoTelemetry by vm.videoTelemetry.collectAsState()
    val touchEventsCount by vm.touchEventsCount.collectAsState()

    var tasks by remember { mutableStateOf(DevTaskCatalog.initialTasks()) }
    var tasksHydrated by remember { mutableStateOf(false) }
    LaunchedEffect(savedTasksJson) {
        if (!tasksHydrated && savedTasksJson.isNotBlank()) {
            tasks = DevTaskCatalog.decodeTasks(savedTasksJson)
            tasksHydrated = true
        }
    }

    var draftScript by remember { mutableStateOf("") }
    var draftHydrated by remember { mutableStateOf(false) }
    LaunchedEffect(savedDraft) {
        if (!draftHydrated && savedDraft.isNotBlank()) {
            draftScript = savedDraft
            draftHydrated = true
        }
    }

    var systems by remember { mutableStateOf(DevPanelCatalog.initialSystems()) }
    var errors by remember { mutableStateOf<List<DevErrorEntry>>(emptyList()) }
    var selectedItemId by remember { mutableStateOf("file_storage") }
    var runningAll by remember { mutableStateOf(false) }
    var mobileTab by remember { mutableStateOf("Monitor") }

    val progress = remember(tasks, systems) { DevTaskCatalog.computeProgress(tasks, systems) }
    val selectedFixScript = systems.firstOrNull { it.id == selectedItemId }?.fixScript.orEmpty()

    fun persistTasks(updated: List<DevTaskEntry>) {
        tasks = updated
        vm.saveDevTasksJson(DevTaskCatalog.encodeTasks(updated))
    }

    fun recordOutcome(updated: DevSystemItem) {
        if (updated.status == DevCheckStatus.RED) {
            val entry = DevErrorEntry(
                id = "${updated.id}_${System.currentTimeMillis()}",
                featureId = updated.id,
                featureName = updated.name,
                cause = updated.rootCause,
                errorDetails = updated.issue,
                fixInstruction = updated.fixScript.ifBlank { updated.fixSteps },
                fixStatus = "Open — Fix Ready",
                retestResult = updated.lastResult,
                timestamp = DevPanelCatalog.nowLabel(),
            )
            errors = (listOf(entry) + errors).take(40)
        } else if (updated.status == DevCheckStatus.GREEN) {
            errors = errors.map {
                if (it.featureId == updated.id && !it.fixStatus.startsWith("Resolved")) {
                    it.copy(fixStatus = "Resolved", retestResult = updated.lastResult)
                } else it
            }
        }
    }

    fun runSingleTest(id: String) {
        val current = systems.firstOrNull { it.id == id } ?: return
        systems = systems.map { if (it.id == id) it.copy(status = DevCheckStatus.BLUE, lastResult = "Running…") else it }
        scope.launch {
            val res = DevDiagnosticsRunner.runCheck(context, vm, current)
            systems = systems.map { if (it.id == id) res else it }
            selectedItemId = id
            recordOutcome(res)
        }
    }

    fun runAllTests() {
        if (runningAll) return
        runningAll = true
        scope.launch {
            for (item in systems) {
                systems = systems.map { if (it.id == item.id) it.copy(status = DevCheckStatus.BLUE, lastResult = "Running…") else it }
                val res = DevDiagnosticsRunner.runCheck(context, vm, item)
                systems = systems.map { if (it.id == item.id) res else it }
                recordOutcome(res)
            }
            runningAll = false
            vm.showFeedbackMessage("Checks finished: ${systems.count { it.status == DevCheckStatus.GREEN }} passed, ${systems.count { it.status == DevCheckStatus.RED }} issues.")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirBackground)
            .imePadding(),
    ) {
        // Header Bar
        Surface(color = NoirSurface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(onClick = { if (showPreviewOverlay) showPreviewOverlay = false else onClose() }, modifier = Modifier.testTag("dev_panel_close")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = NoirTextPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (showPreviewOverlay) "LIVE APP PREVIEW" else "TWO-PANEL DEV DASHBOARD",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = NoirTextPrimary,
                        maxLines = 1,
                    )
                    Text(
                        if (vm.isVerifiedOwner) "Owner · Full Control" else "Developer · Restricted Role (Owner Protected)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (vm.isVerifiedOwner) CrimsonPrimary else InfoBlue,
                        maxLines = 1,
                    )
                }
                OutlinedButton(
                    onClick = { showDevSummary = !showDevSummary; showPreviewOverlay = false },
                    border = BorderStroke(1.dp, if (showDevSummary) CrimsonPrimary else NoirBorder),
                    modifier = Modifier.height(48.dp).testTag("dev_panel_summary_toggle"),
                ) {
                    Text(if (showDevSummary) "Panels" else "Settings", color = if (showDevSummary) CrimsonPrimary else NoirTextPrimary, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showPreviewOverlay = !showPreviewOverlay; showDevSummary = false },
                    border = BorderStroke(1.dp, InfoBlue),
                    modifier = Modifier.height(48.dp).testTag("toggle_preview_overlay_button"),
                ) {
                    Icon(Icons.Filled.PlayCircle, contentDescription = "Toggle Live Preview", tint = InfoBlue, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (showPreviewOverlay) "Panels" else "Preview", color = InfoBlue, maxLines = 1)
                }
                Button(
                    onClick = { runAllTests() },
                    enabled = !runningAll,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.height(48.dp).testTag("run_all_tests_button"),
                ) {
                    if (runningAll) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = NoirTextPrimary, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Run All Tests", modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(if (runningAll) "…" else "Run All", maxLines = 1)
                }
            }
        }
        HorizontalDivider(color = NoirBorder)

        if (showDevSummary) {
            DevRoleSummaryPanel(
                isVerifiedOwner = vm.isVerifiedOwner,
                canControlMonetization = canControlMonetization,
                canControlFeatures = canControlFeatures,
                ownerConfig = ownerConfig,
                ownerSettingsError = ownerSettingsError,
                onToggleMonetizationGroup = { key, enabled, label ->
                    vm.toggleMonetizationGroupSwitchForRole(key, enabled, label)
                },
                onToggleFeature = { key, enabled, label ->
                    vm.toggleFeatureSwitchForRole(key, enabled, label)
                },
                copyrightClaimsCount = copyrightClaims.size,
                pendingClaimsCount = copyrightClaims.count { it.status == "under_review" },
                reportsCount = reports.size,
                openReportsCount = reports.count { it.status == "open" },
                latestUpdateVersion = appUpdate?.latestVersionName.orEmpty(),
                latestUpdateMandatory = appUpdate?.mandatory == true,
                latestUpdateEnabled = appUpdate?.enabled ?: true,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        } else if (showPreviewOverlay) {
            LivePreviewOverlay(
                vm = vm,
                route = previewRoute,
                onRouteChange = { previewRoute = it },
                onNavigate = onNavigate,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        } else {
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val isWide = maxWidth >= 600.dp
                if (isWide) {
                    // Computer / Tablet: Both panels side-by-side with independent scrolling
                    Row(modifier = Modifier.fillMaxSize()) {
                        DevLeftScriptPanel(
                            tasks = tasks,
                            draftScript = draftScript,
                            progress = progress,
                            selectedFixScript = selectedFixScript,
                            onDraftChange = {
                                draftScript = it
                                vm.saveDevDraftScript(it)
                            },
                            onAddTask = { title, instruction, cat, status ->
                                val newEntry = DevTaskEntry(
                                    id = "custom_${System.currentTimeMillis()}",
                                    title = title,
                                    instruction = instruction,
                                    category = cat,
                                    status = status,
                                    fixNote = if (cat == DevTaskCategory.FIX) instruction else "",
                                    isCustom = true,
                                    createdAt = DevPanelCatalog.nowLabel(),
                                )
                                persistTasks(listOf(newEntry) + tasks)
                            },
                            onUpdateTaskStatus = { id, status ->
                                persistTasks(tasks.map { if (it.id == id) it.copy(status = status) else it })
                            },
                            onDeleteTask = { id ->
                                persistTasks(tasks.filterNot { it.id == id })
                            },
                            onNotify = { vm.showFeedbackMessage(it) },
                            modifier = Modifier.weight(0.47f).fillMaxHeight(),
                        )
                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(NoirBorder))
                        DevRightMonitorPanel(
                            systems = systems,
                            errors = errors,
                            progress = progress,
                            videoTelemetry = videoTelemetry,
                            touchEventsCount = touchEventsCount,
                            selectedItemId = selectedItemId,
                            onSelectItem = { selectedItemId = it },
                            onRunSingle = { runSingleTest(it) },
                            onOpenPreview = { showPreviewOverlay = true },
                            onNotify = { vm.showFeedbackMessage(it) },
                            modifier = Modifier.weight(0.53f).fillMaxHeight(),
                        )
                    }
                } else {
                    // Mobile phone: Separate tabs for Left Script/Tasks Panel and Right Live Monitor
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf("Script" to "Script & Tasks", "Monitor" to "Live Monitor").forEach { (key, label) ->
                                val selected = mobileTab == key
                                Surface(
                                    onClick = { mobileTab = key },
                                    color = if (selected) CrimsonPrimary else NoirSurfaceElevated,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (selected) CrimsonPrimary else NoirBorder),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("dev_mobile_tab_$key"),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(label, style = MaterialTheme.typography.labelLarge, color = NoirTextPrimary, maxLines = 1)
                                    }
                                }
                            }
                        }
                        if (mobileTab == "Script") {
                            DevLeftScriptPanel(
                                tasks = tasks,
                                draftScript = draftScript,
                                progress = progress,
                                selectedFixScript = selectedFixScript,
                                onDraftChange = {
                                    draftScript = it
                                    vm.saveDevDraftScript(it)
                                },
                                onAddTask = { title, instruction, cat, status ->
                                    val newEntry = DevTaskEntry(
                                        id = "custom_${System.currentTimeMillis()}",
                                        title = title,
                                        instruction = instruction,
                                        category = cat,
                                        status = status,
                                        fixNote = if (cat == DevTaskCategory.FIX) instruction else "",
                                        isCustom = true,
                                        createdAt = DevPanelCatalog.nowLabel(),
                                    )
                                    persistTasks(listOf(newEntry) + tasks)
                                },
                                onUpdateTaskStatus = { id, status ->
                                    persistTasks(tasks.map { if (it.id == id) it.copy(status = status) else it })
                                },
                                onDeleteTask = { id ->
                                    persistTasks(tasks.filterNot { it.id == id })
                                },
                                onNotify = { vm.showFeedbackMessage(it) },
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                        } else {
                            DevRightMonitorPanel(
                                systems = systems,
                                errors = errors,
                                progress = progress,
                                videoTelemetry = videoTelemetry,
                                touchEventsCount = touchEventsCount,
                                selectedItemId = selectedItemId,
                                onSelectItem = { selectedItemId = it },
                                onRunSingle = { runSingleTest(it) },
                                onOpenPreview = { showPreviewOverlay = true },
                                onNotify = { vm.showFeedbackMessage(it) },
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LivePreviewOverlay(
    vm: AppViewModel,
    route: AppRoute,
    onRouteChange: (AppRoute) -> Unit,
    onNavigate: (AppRoute, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val videos by vm.feedVideos.collectAsState()
    val quickPages = listOf(
        AppRoute.HOME to "Home",
        AppRoute.EXPLORE to "Explore",
        AppRoute.SEARCH to "Search",
        AppRoute.UPLOAD to "Upload",
        AppRoute.NOTIFICATIONS to "Alerts",
        AppRoute.PROFILE to "Profile",
    )
    Column(modifier = modifier.background(NoirBackground)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            quickPages.forEach { (r, label) ->
                val sel = route == r
                Surface(
                    onClick = { onRouteChange(r) },
                    color = if (sel) CrimsonPrimary else NoirSurfaceElevated,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (sel) CrimsonPrimary else NoirBorder),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (sel) NoirTextPrimary else NoirTextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(NoirSurface),
        ) {
            when (route) {
                AppRoute.HOME -> VerticalFeedScreen(vm, videos, onNavigate)
                AppRoute.EXPLORE -> ExploreScreen(vm, onNavigate)
                AppRoute.SEARCH -> SearchScreen(vm, onNavigate)
                AppRoute.UPLOAD -> UploadVideoScreen(vm) { onRouteChange(AppRoute.PROFILE) }
                AppRoute.NOTIFICATIONS -> NotificationsScreen(vm)
                AppRoute.PROFILE -> ProfileScreen(
                    vm = vm,
                    onNavigate = onNavigate,
                    onSignOut = { vm.showFeedbackMessage("Use main Profile screen to sign out.") },
                )
                else -> VerticalFeedScreen(vm, videos, onNavigate)
            }
        }
    }
}

@Composable
private fun DevRoleSummaryPanel(
    isVerifiedOwner: Boolean,
    canControlMonetization: Boolean,
    canControlFeatures: Boolean,
    ownerConfig: com.example.data.OwnerControlConfigRecord,
    ownerSettingsError: String?,
    onToggleMonetizationGroup: (String, Boolean, String) -> Unit,
    onToggleFeature: (String, Boolean, String) -> Unit,
    copyrightClaimsCount: Int,
    pendingClaimsCount: Int,
    reportsCount: Int,
    openReportsCount: Int,
    latestUpdateVersion: String,
    latestUpdateMandatory: Boolean,
    latestUpdateEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val monSwitches = listOf(
        Triple("advertisementsEnabled", "Ads Management", ownerConfig.advertisementsEnabled),
        Triple("monetizationEnabled", "Creator Monetization", ownerConfig.monetizationEnabled),
        Triple("creatorPaymentsEnabled", "Creator Payments", ownerConfig.creatorPaymentsEnabled),
    )
    val featureSwitches = listOf(
        Triple("musicLibraryEnabled", "Music Library", ownerConfig.musicLibraryEnabled),
        Triple("videoUploadsEnabled", "Video Upload", ownerConfig.videoUploadsEnabled),
        Triple("commentsEnabled", "Comments", ownerConfig.commentsEnabled),
        Triple("likesEnabled", "Likes", ownerConfig.likesEnabled),
        Triple("sharingEnabled", "Sharing", ownerConfig.sharingEnabled),
        Triple("notificationsEnabled", "Notifications", ownerConfig.notificationsEnabled),
        Triple("appUpdatesEnabled", "App Updates", ownerConfig.appUpdatesEnabled),
        Triple("downloadsEnabled", "Downloads", ownerConfig.downloadsEnabled),
        Triple("creatorCenterEnabled", "Creator Center", ownerConfig.creatorCenterEnabled),
        Triple("spellCheckEnabled", "Spell Check", ownerConfig.spellCheckEnabled),
        Triple("copyrightCheckEnabled", "Internal Copyright Check", ownerConfig.copyrightCheckEnabled),
        Triple("safeSearchEnabled", "Safe Search", ownerConfig.safeSearchEnabled),
    )

    Column(
        modifier = modifier
            .background(NoirBackground)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = if (isVerifiedOwner) "Owner App Settings Overview" else "Developer Settings & Review Overview",
            style = MaterialTheme.typography.titleLarge,
            color = NoirTextPrimary,
        )
        Text(
            text = if (isVerifiedOwner) {
                "You have full Owner control over every ON/OFF switch."
            } else {
                "You have Developer access. You cannot remove or change the Owner. Switches stay locked unless the Owner grants permission."
            },
            style = MaterialTheme.typography.bodySmall,
            color = NoirTextSecondary,
        )
        ownerSettingsError?.let { err ->
            Surface(
                color = CrimsonPrimary.copy(alpha = 0.16f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, CrimsonPrimary),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(err, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary, modifier = Modifier.padding(12.dp))
            }
        }
        Text("Monetization & Ads Controls", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
        monSwitches.forEach { (key, label, isOn) ->
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (canControlMonetization) SuccessGreen else NoirBorder),
                modifier = Modifier.fillMaxWidth().testTag("dev_summary_${key}_card"),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "$label: ${if (isOn) "ON" else "OFF"}",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isOn) SuccessGreen else NoirTextPrimary,
                        )
                        Text(
                            if (canControlMonetization) "Permission granted — you may toggle ON/OFF."
                            else "Locked by Owner.",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextSecondary,
                        )
                    }
                    Switch(
                        checked = isOn,
                        onCheckedChange = { onToggleMonetizationGroup(key, it, label) },
                        enabled = canControlMonetization,
                        colors = SwitchDefaults.colors(checkedTrackColor = SuccessGreen),
                        modifier = Modifier.testTag("dev_summary_${key}_switch"),
                    )
                }
            }
        }
        Text("General App Feature Controls", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
        featureSwitches.forEach { (key, label, isOn) ->
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (canControlFeatures) InfoBlue else NoirBorder),
                modifier = Modifier.fillMaxWidth().testTag("dev_summary_${key}_card"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "$label: ${if (isOn) "ON" else "OFF"}",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isOn) InfoBlue else NoirTextPrimary,
                        )
                        Text(
                            if (canControlFeatures) "Permission granted" else "Locked by Owner",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextSecondary,
                        )
                    }
                    Switch(
                        checked = isOn,
                        onCheckedChange = { onToggleFeature(key, it, label) },
                        enabled = canControlFeatures,
                        colors = SwitchDefaults.colors(checkedTrackColor = InfoBlue),
                        modifier = Modifier.testTag("dev_summary_${key}_switch"),
                    )
                }
            }
        }
        Surface(
            color = NoirSurfaceElevated,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, NoirBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Copyright Claims", style = MaterialTheme.typography.titleSmall, color = WarningAmber)
                Text(
                    "Total: $copyrightClaimsCount · Under review: $pendingClaimsCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextSecondary,
                )
            }
        }
        Surface(
            color = NoirSurfaceElevated,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, NoirBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Reports & Safety Queue", style = MaterialTheme.typography.titleSmall, color = InfoBlue)
                Text(
                    "Total: $reportsCount · Open: $openReportsCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextSecondary,
                )
            }
        }
        Surface(
            color = NoirSurfaceElevated,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, NoirBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("App Update Status", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                Text(
                    if (latestUpdateVersion.isBlank()) "No remote update published yet."
                    else "Latest: v$latestUpdateVersion (${if (latestUpdateMandatory) "COMPULSORY" else "OPTIONAL"}) · ${if (latestUpdateEnabled) "ENABLED" else "DISABLED"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextSecondary,
                )
            }
        }
    }
}

