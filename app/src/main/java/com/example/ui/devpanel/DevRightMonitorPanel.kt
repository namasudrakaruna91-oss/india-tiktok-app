package com.example.ui.devpanel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.example.ui.util.AuditExportResult
import com.example.ui.util.AuditReportExporter
import com.example.ui.util.AuditReportFormat
import com.example.ui.util.AuditReportItem
import com.example.ui.util.MissingSystemItem
import com.example.ui.util.MissingSystemsChecker
import com.example.ui.util.VideoPlaybackTelemetry

fun devStatusColor(status: DevCheckStatus): Color = when (status) {
    DevCheckStatus.GREEN -> SuccessGreen
    DevCheckStatus.RED -> CrimsonPrimary
    DevCheckStatus.YELLOW -> NoirTextMuted // GREY = NOT TESTED
    DevCheckStatus.BLUE -> InfoBlue
}

private fun auditStatusLabel(item: DevSystemItem): String = when {
    item.status == DevCheckStatus.GREEN -> "PASS"
    item.status == DevCheckStatus.RED -> "FAIL"
    item.lastResult.startsWith("PARTIAL") || item.lastResult.startsWith("WAIT") -> "PARTIAL"
    item.status == DevCheckStatus.BLUE -> "RUNNING"
    else -> "NOT TESTED"
}

private fun auditColor(label: String): Color = when (label) {
    "PASS", "CONFIGURED" -> SuccessGreen
    "FAIL", "MISSING" -> CrimsonPrimary
    "PARTIAL" -> WarningAmber
    "RUNNING" -> InfoBlue
    else -> NoirTextMuted
}

@Composable
fun DevRightMonitorPanel(
    systems: List<DevSystemItem>,
    errors: List<DevErrorEntry>,
    progress: DevTaskProgress,
    videoTelemetry: VideoPlaybackTelemetry,
    touchEventsCount: Int,
    selectedItemId: String,
    onSelectItem: (String) -> Unit,
    onRunSingle: (String) -> Unit,
    onOpenPreview: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val missingSystems: List<MissingSystemItem> = remember(context) { MissingSystemsChecker.inspect(context) }

    var showExportDialog by remember { mutableStateOf(false) }
    var lastExport by remember { mutableStateOf<AuditExportResult?>(null) }

    val reportItems = remember(systems) {
        systems.map { s ->
            AuditReportItem(
                id = s.id,
                name = s.name,
                status = auditStatusLabel(s),
                reason = s.issue,
                missingFeature = if (s.status == DevCheckStatus.RED || s.lastResult.startsWith("PARTIAL")) s.remaining else "—",
                recommendedFix = s.fixSteps,
                lastResult = s.lastResult,
            )
        }
    }

    val passCount = reportItems.count { it.status == "PASS" }
    val failCount = reportItems.count { it.status == "FAIL" }
    val partialCount = reportItems.count { it.status == "PARTIAL" }
    val notTestedCount = reportItems.count { it.status == "NOT TESTED" || it.status == "RUNNING" }
    val missingCount = missingSystems.count { it.status != "CONFIGURED" }
    val progressFraction = if (progress.total > 0) progress.completed.toFloat() / progress.total else 0f
    val failingSystems = systems.filter { it.status == DevCheckStatus.RED }

    fun export(format: AuditReportFormat) {
        val result = AuditReportExporter.exportReport(
            context = context,
            format = format,
            items = reportItems,
            missingSystems = missingSystems,
        )
        result.onSuccess { exported ->
            lastExport = exported
            onNotify("Saved ${exported.format.label}: ${exported.savedLocation} (${exported.byteCount} bytes)")
        }.onFailure { err ->
            onNotify("Export failed: ${err.localizedMessage ?: "Unable to write report"}")
        }
    }

    LazyColumn(
        modifier = modifier
            .background(NoirBackground)
            .testTag("dev_right_monitor_panel"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Section Header + DOWNLOAD FULL AUDIT REPORT Button
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "TESTING REPORT & LIVE MONITOR",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = NoirTextPrimary,
                )
                Text(
                    "GREEN = PASS · RED = FAIL · YELLOW = PARTIAL · GREY = NOT TESTED",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirTextSecondary,
                )
                Button(
                    onClick = { showExportDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("download_full_audit_report_button"),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = "Download Full Audit Report", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("DOWNLOAD FULL AUDIT REPORT (PDF / CSV / JSON)", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        // Last Exported Report Feedback Banner
        lastExport?.let { exported ->
            item {
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SuccessGreen),
                    modifier = Modifier.fillMaxWidth().testTag("last_export_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Exported: ${exported.format.label}", style = MaterialTheme.typography.titleSmall, color = SuccessGreen)
                            Text("${exported.savedLocation} (${exported.byteCount} bytes)", style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
                        }
                        OutlinedButton(
                            onClick = { AuditReportExporter.launchShareIntent(context, exported) },
                            border = BorderStroke(1.dp, SuccessGreen),
                            modifier = Modifier.height(48.dp).testTag("share_exported_report_button"),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Share report", tint = SuccessGreen, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share", color = SuccessGreen, maxLines = 1)
                        }
                    }
                }
            }
        }

        // AUTOMATIC TEST REPORT SUMMARY (Total / Pass / Fail / Partial / Not Tested / Missing)
        item {
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier.fillMaxWidth().testTag("audit_summary_card"),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "AUTO TEST SUMMARY",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = InfoBlue,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricChip("Total", systems.size.toString(), NoirTextPrimary, Modifier.weight(1f))
                        MetricChip("Pass", passCount.toString(), SuccessGreen, Modifier.weight(1f))
                        MetricChip("Fail", failCount.toString(), CrimsonPrimary, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricChip("Partial", partialCount.toString(), WarningAmber, Modifier.weight(1f))
                        MetricChip("Not Tested", notTestedCount.toString(), NoirTextMuted, Modifier.weight(1f))
                        MetricChip("Missing", missingCount.toString(), CrimsonPrimary, Modifier.weight(1f))
                    }
                    Text(
                        "Note: Live Chrome Android / Desktop Chrome checks require a real browser and Google account sign-in (marked NOT TESTED in headless build).",
                        style = MaterialTheme.typography.labelSmall,
                        color = NoirTextSecondary,
                    )
                }
            }
        }

        // TASK PROGRESS SECTION
        item {
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier.fillMaxWidth().testTag("task_progress_card"),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "TASK PROGRESS",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = InfoBlue,
                    )
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                        color = SuccessGreen,
                        trackColor = NoirBorder,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricChip("Total", progress.total.toString(), NoirTextPrimary, Modifier.weight(1f))
                        MetricChip("Done", progress.completed.toString(), SuccessGreen, Modifier.weight(1f))
                        MetricChip("Left", progress.remaining.toString(), WarningAmber, Modifier.weight(1f))
                        MetricChip("Errors", progress.errorCount.toString(), CrimsonPrimary, Modifier.weight(1f))
                    }
                    Text(
                        "Next: ${progress.nextTaskTitle}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = NoirTextPrimary,
                    )
                }
            }
        }

        // MISSING SYSTEMS INSPECTOR (9 Infrastructure Checks)
        item {
            Text(
                "INFRASTRUCTURE & MISSING SYSTEMS (${missingSystems.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = NoirTextPrimary,
            )
        }
        items(missingSystems, key = { "ms_${it.id}" }) { sys ->
            val c = auditColor(sys.status)
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, c.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().testTag("missing_sys_${sys.id}"),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(sys.name, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary, modifier = Modifier.weight(1f))
                        Surface(color = c.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                            Text(
                                sys.status,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = c,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Text(sys.details, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    Text("Action: ${sys.requiredAction}", style = MaterialTheme.typography.labelSmall, color = InfoBlue)
                }
            }
        }

        // LIVE VIDEO MONITOR SECTION
        item {
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    when {
                        videoTelemetry.errorMessage != null -> CrimsonPrimary
                        videoTelemetry.isPlaying -> SuccessGreen
                        videoTelemetry.isLoading -> InfoBlue
                        else -> WarningAmber
                    },
                ),
                modifier = Modifier.fillMaxWidth().testTag("live_video_monitor_card"),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Videocam, contentDescription = "Live Video Monitor", tint = CrimsonPrimary, modifier = Modifier.size(18.dp))
                            Text("LIVE VIDEO MONITOR", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = NoirTextPrimary)
                        }
                        Text(videoTelemetry.lastUpdatedAt, style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                    }

                    MonitorRow("Video Uploaded", if (videoTelemetry.uploadedThisSession) "YES" else "NO", if (videoTelemetry.uploadedThisSession) SuccessGreen else WarningAmber)
                    Text(videoTelemetry.lastUploadStatus, style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    MonitorRow("Loading / Buffering", if (videoTelemetry.isLoading) "LOADING…" else "READY", if (videoTelemetry.isLoading) InfoBlue else SuccessGreen)
                    MonitorRow("Playing", if (videoTelemetry.isPlaying) "PLAYING" else "NOT PLAYING", if (videoTelemetry.isPlaying) SuccessGreen else WarningAmber)
                    MonitorRow("Paused", if (videoTelemetry.isPaused) "PAUSED" else "ACTIVE", if (videoTelemetry.isPaused) WarningAmber else InfoBlue)
                    MonitorRow("Video URL Valid", if (videoTelemetry.urlValid) "VALID" else "EMPTY / PREVIEW", if (videoTelemetry.urlValid) SuccessGreen else WarningAmber)
                    MonitorRow("Video Error", videoTelemetry.errorMessage ?: "NONE", if (videoTelemetry.errorMessage != null) CrimsonPrimary else SuccessGreen)
                    MonitorRow("Real Touch Taps", touchEventsCount.toString(), if (touchEventsCount > 0) SuccessGreen else NoirTextMuted)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Button(
                            onClick = { onRunSingle("video_playback") },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("test_video_playback_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Test Playback", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Test Video", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onOpenPreview,
                            border = BorderStroke(1.dp, InfoBlue),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("open_live_preview_button"),
                        ) {
                            Icon(Icons.Filled.PlayCircle, contentDescription = "Open Live Preview", tint = InfoBlue, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Live Preview", color = InfoBlue, maxLines = 1)
                        }
                    }
                }
            }
        }

        // ERROR & FIX SYSTEM
        if (failingSystems.isNotEmpty() || errors.isNotEmpty()) {
            item {
                Text(
                    "ERROR & FIX SYSTEM (${failingSystems.size} active issue${if (failingSystems.size == 1) "" else "s"})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = CrimsonPrimary,
                )
            }
            items(failingSystems, key = { "err_${it.id}" }) { sys ->
                val fixPrompt = buildString {
                    appendLine("FIX REQUEST — ${sys.name} [${auditStatusLabel(sys)}]")
                    appendLine("CAUSE: ${sys.rootCause}")
                    appendLine("ERROR DETAILS: ${sys.issue}")
                    appendLine("HOW TO FIX: ${sys.fixSteps}")
                    appendLine("SCRIPT: ${sys.fixScript}")
                }
                Surface(
                    color = CrimsonSoft,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().testTag("error_fix_card_${sys.id}"),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.BugReport, contentDescription = "Error", tint = CrimsonPrimary, modifier = Modifier.size(16.dp))
                            Text(sys.name, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                        }
                        Text("Cause: ${sys.rootCause}", style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                        Text("Details: ${sys.issue}", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                        Text("Fix: ${sys.fixSteps}", style = MaterialTheme.typography.labelSmall, color = WarningAmber)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                            Button(
                                onClick = {
                                    clipboard.setText(AnnotatedString(fixPrompt))
                                    onNotify("Copied fix instructions for ${sys.name}.")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("copy_error_fix_${sys.id}"),
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Fix", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy Fix", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onRunSingle(sys.id) },
                                border = BorderStroke(1.dp, NoirTextPrimary),
                                modifier = Modifier.height(48.dp).testTag("retest_error_${sys.id}"),
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Retest", tint = NoirTextPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retest", color = NoirTextPrimary, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // ALL FEATURE CHECKS
        item {
            Text(
                "ALL FEATURE CHECKS (${systems.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = NoirTextPrimary,
            )
        }
        items(systems, key = { it.id }) { item ->
            val label = auditStatusLabel(item)
            val c = auditColor(label)
            Surface(
                onClick = { onSelectItem(item.id) },
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (item.id == selectedItemId) c else NoirBorder),
                modifier = Modifier.fillMaxWidth().testTag("dev_item_${item.id}"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(c))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                        Text("$label · ${item.lastResult}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = c)
                        Text(item.issue, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onRunSingle(item.id) },
                        border = BorderStroke(1.dp, c),
                        modifier = Modifier.height(48.dp).testTag("dev_test_btn_${item.id}"),
                    ) {
                        Text("Test", color = c, maxLines = 1)
                    }
                }
            }
        }
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            containerColor = NoirSurfaceElevated,
            title = { Text("Download Full Audit Report", color = NoirTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Choose format to save into Downloads/IndiaTikTok (and share instantly via FileProvider):",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextSecondary,
                    )
                    AuditReportFormat.entries.forEach { fmt ->
                        Button(
                            onClick = {
                                showExportDialog = false
                                export(fmt)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (fmt == AuditReportFormat.PDF) CrimsonPrimary else NoirBackground,
                            ),
                            border = BorderStroke(1.dp, if (fmt == AuditReportFormat.PDF) CrimsonPrimary else NoirBorder),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_format_${fmt.name.lowercase()}"),
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = fmt.label, tint = NoirTextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("${fmt.label} (.${fmt.extension})", color = NoirTextPrimary)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text("Cancel", color = NoirTextSecondary)
                }
            },
        )
    }
}

@Composable
private fun MetricChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = NoirBackground,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary, maxLines = 1)
        }
    }
}

@Composable
private fun MonitorRow(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
        Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}
