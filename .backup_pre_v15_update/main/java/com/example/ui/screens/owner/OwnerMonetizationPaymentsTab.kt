package com.example.ui.screens.owner

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.OwnerControlConfigRecord
import com.example.data.OwnerPaymentRecord
import com.example.data.OwnerSystemPolicies
import com.example.data.UiState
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

private data class PendingConfigToggle(
    val title: String,
    val previous: Boolean,
    val next: Boolean,
    val apply: (OwnerControlConfigRecord, Boolean) -> OwnerControlConfigRecord,
    val actionKey: String,
)

@Composable
fun OwnerMonetizationPaymentsTab(vm: AppViewModel) {
    val config by vm.ownerControlConfig.collectAsState()
    val ownerSettingsError by vm.ownerSettingsError.collectAsState()
    val ownerSettingsSaving by vm.ownerSettingsSaving.collectAsState()
    val payments by vm.ownerPayments.collectAsState()
    val apps by vm.monetizationApps.collectAsState()
    val withdrawals by vm.withdrawals.collectAsState()
    val fraud by vm.fraudFlags.collectAsState()
    val videosState by vm.moderationVideos.collectAsState()
    val actualViews = remember(videosState) {
        (videosState as? UiState.Success)?.data.orEmpty().sumOf { it.viewsCount }
    }

    var targetMoneyFloat by remember(config.monetizationTargetAmountInr) {
        mutableStateOf(config.monetizationTargetAmountInr.toFloat().coerceIn(0f, 50_000f))
    }
    var targetMoneyInput by remember(config.monetizationTargetAmountInr) {
        mutableStateOf(config.monetizationTargetAmountInr.toInt().toString())
    }
    var targetMoneyError by remember { mutableStateOf<String?>(null) }

    var viewsTargetLong by remember(config.monetizationViewsTarget) {
        mutableStateOf(config.monetizationViewsTarget.coerceIn(0L, OwnerSystemPolicies.MAX_VIEWS_TARGET))
    }
    var viewsTargetInput by remember(config.monetizationViewsTarget) {
        mutableStateOf(config.monetizationViewsTarget.toString())
    }
    var viewsTargetError by remember { mutableStateOf<String?>(null) }

    var monStartDate by remember(config.monetizationStartDate) { mutableStateOf(config.monetizationStartDate) }
    var monStartTime by remember(config.monetizationStartTime) { mutableStateOf(config.monetizationStartTime) }
    var monStopDate by remember(config.monetizationStopDate) { mutableStateOf(config.monetizationStopDate) }
    var monStopTime by remember(config.monetizationStopTime) { mutableStateOf(config.monetizationStopTime) }

    var pendingToggle by remember { mutableStateOf<PendingConfigToggle?>(null) }
    var creatorUid by remember { mutableStateOf("") }
    var creatorUsername by remember { mutableStateOf("") }
    var stage by remember { mutableStateOf("first") }
    var amountInput by remember { mutableStateOf("") }
    var scheduledFor by remember { mutableStateOf("") }
    var paymentNote by remember { mutableStateOf("") }
    var amountError by remember { mutableStateOf<String?>(null) }

    var pendingPaymentDecision by remember { mutableStateOf<Pair<OwnerPaymentRecord, String>?>(null) }
    val effMonStatus = OwnerSystemPolicies.effectiveMonetizationStatus(config)

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Monetization & Payments (Owner Only)", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Surface(color = CrimsonSoft, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(
                    "Default status: OFF. Owner can turn ON/OFF anytime. Saved in OwnerSettings/master for all users. Individual payment range strictly enforced: ₹0 to ₹50,000. Records only — never automatically transfers real money.",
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
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("owner_monetization_settings_error_banner"),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(err, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { vm.retryOwnerSettingsSync() },
                                border = BorderStroke(1.dp, CrimsonPrimary),
                                modifier = Modifier.height(48.dp).testTag("owner_monetization_settings_retry"),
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

        // Master Monetization Switches (ALL OFF by default)
        item {
            MasterControlCard(
                title = "Monetization Master Switch",
                keyLabel = if (config.monetizationEnabled) "STATUS: ON" else "STATUS: OFF (DEFAULT)",
                description = "Only the Owner can activate or deactivate platform monetization.",
                checked = config.monetizationEnabled,
                enabled = vm.isVerifiedOwner,
                onCheckedChange = { next ->
                    pendingToggle = PendingConfigToggle(
                        title = "Monetization",
                        previous = config.monetizationEnabled,
                        next = next,
                        apply = { c, v -> c.copy(monetizationEnabled = v, monetizationStatus = if (v) "on" else "off") },
                        actionKey = "toggle_monetization_master",
                    )
                },
            )
        }
        item {
            MasterControlCard(
                title = "Creator Payments Permission",
                keyLabel = if (config.creatorPaymentsEnabled) "STATUS: ON" else "STATUS: OFF (DEFAULT)",
                description = "Allow manual Owner-reviewed creator payment records.",
                checked = config.creatorPaymentsEnabled,
                enabled = vm.isVerifiedOwner,
                onCheckedChange = { next ->
                    pendingToggle = PendingConfigToggle(
                        title = "Creator Payments",
                        previous = config.creatorPaymentsEnabled,
                        next = next,
                        apply = { c, v -> c.copy(creatorPaymentsEnabled = v) },
                        actionKey = "toggle_creator_payments",
                    )
                },
            )
        }
        item {
            MasterControlCard(
                title = "Automatic Payments",
                keyLabel = if (config.automaticPaymentsEnabled) "STATUS: ON" else "STATUS: OFF (LOCKED BY DEFAULT)",
                description = "Keep OFF until an external verified payment provider is explicitly approved.",
                checked = config.automaticPaymentsEnabled,
                enabled = vm.isVerifiedOwner,
                onCheckedChange = { next ->
                    pendingToggle = PendingConfigToggle(
                        title = "Automatic Payments",
                        previous = config.automaticPaymentsEnabled,
                        next = next,
                        apply = { c, v -> c.copy(automaticPaymentsEnabled = v) },
                        actionKey = "toggle_automatic_payments",
                    )
                },
            )
        }
        item {
            MasterControlCard(
                title = "Automatic Monetization",
                keyLabel = if (config.automaticMonetizationEnabled) "STATUS: ON" else "STATUS: OFF (DEFAULT)",
                description = "Keep OFF so monetization never activates automatically without Owner action.",
                checked = config.automaticMonetizationEnabled,
                enabled = vm.isVerifiedOwner,
                onCheckedChange = { next ->
                    pendingToggle = PendingConfigToggle(
                        title = "Automatic Monetization",
                        previous = config.automaticMonetizationEnabled,
                        next = next,
                        apply = { c, v -> c.copy(automaticMonetizationEnabled = v) },
                        actionKey = "toggle_automatic_monetization",
                    )
                },
            )
        }

        // Monetization Pause / Resume / Off / On Controls
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Monetization Status Control", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                        val stColor = when (effMonStatus) {
                            "on" -> SuccessGreen
                            "paused" -> WarningAmber
                            else -> CrimsonPrimary
                        }
                        Surface(color = stColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                            Text(effMonStatus.uppercase(), color = stColor, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                vm.updateOwnerConfig(
                                    next = config.copy(monetizationEnabled = true, monetizationStatus = "on"),
                                    auditAction = "monetization_resume_on",
                                    prevSummary = effMonStatus,
                                    newSummary = "on",
                                )
                            },
                            enabled = vm.isVerifiedOwner && effMonStatus != "on",
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("monetization_activate_button"),
                        ) { Text(if (effMonStatus == "paused") "Resume" else "Enable", color = NoirBackground) }
                        OutlinedButton(
                            onClick = {
                                vm.updateOwnerConfig(
                                    next = config.copy(monetizationEnabled = false, monetizationStatus = "paused"),
                                    auditAction = "monetization_pause",
                                    prevSummary = effMonStatus,
                                    newSummary = "paused",
                                )
                            },
                            enabled = vm.isVerifiedOwner && effMonStatus != "paused",
                            border = BorderStroke(1.dp, WarningAmber),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("monetization_pause_button"),
                        ) { Text("Pause", color = WarningAmber) }
                        OutlinedButton(
                            onClick = {
                                vm.updateOwnerConfig(
                                    next = config.copy(monetizationEnabled = false, monetizationStatus = "off"),
                                    auditAction = "monetization_disable",
                                    prevSummary = effMonStatus,
                                    newSummary = "off",
                                )
                            },
                            enabled = vm.isVerifiedOwner && effMonStatus != "off",
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("monetization_disable_button"),
                        ) { Text("Disable", color = CrimsonPrimary) }
                    }
                }
            }
        }

        // Money Target Selector (₹0 – ₹50,000 Slider + Input + +/- + Save + Reset)
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth().testTag("monetization_money_selector_card")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Monetization Money Target: ₹${targetMoneyFloat.toInt()}", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                    Text("Owner-defined target / payment amount (₹0 – ₹50,000). This is NOT actual verified earnings.", style = MaterialTheme.typography.bodySmall, color = WarningAmber)
                    Slider(
                        value = targetMoneyFloat,
                        onValueChange = {
                            targetMoneyFloat = it
                            targetMoneyInput = it.toInt().toString()
                            targetMoneyError = null
                        },
                        valueRange = 0f..50_000f,
                        colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary),
                        modifier = Modifier.fillMaxWidth().testTag("monetization_money_slider"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val next = (targetMoneyFloat - 500f).coerceIn(0f, 50_000f)
                                targetMoneyFloat = next; targetMoneyInput = next.toInt().toString(); targetMoneyError = null
                            },
                            modifier = Modifier.height(48.dp),
                        ) { Text("−₹500") }
                        NoirInputField(
                            value = targetMoneyInput,
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit)
                                targetMoneyInput = digits
                                val v = digits.toDoubleOrNull()
                                if (v != null && v in 0.0..50_000.0) {
                                    targetMoneyFloat = v.toFloat(); targetMoneyError = null
                                } else if (digits.isNotEmpty()) {
                                    targetMoneyError = "Enter between ₹0 and ₹50,000."
                                }
                            },
                            labelText = "Manual ₹ (0–50000)",
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("monetization_money_input"),
                        )
                        OutlinedButton(
                            onClick = {
                                val next = (targetMoneyFloat + 500f).coerceIn(0f, 50_000f)
                                targetMoneyFloat = next; targetMoneyInput = next.toInt().toString(); targetMoneyError = null
                            },
                            modifier = Modifier.height(48.dp),
                        ) { Text("+₹500") }
                    }
                    targetMoneyError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = CrimsonPrimary) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                val valD = targetMoneyInput.toDoubleOrNull() ?: Double.NaN
                                val check = OwnerSystemPolicies.validatePaymentAmount(valD)
                                if (check.isFailure) {
                                    targetMoneyError = check.exceptionOrNull()?.message
                                    return@Button
                                }
                                vm.updateOwnerConfig(
                                    next = config.copy(monetizationTargetAmountInr = valD),
                                    auditAction = "set_monetization_money_target",
                                    prevSummary = "₹${config.monetizationTargetAmountInr.toInt()}",
                                    newSummary = "₹${valD.toInt()}",
                                )
                            },
                            enabled = vm.isVerifiedOwner,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("monetization_money_save"),
                        ) { Text("Save") }
                        OutlinedButton(
                            onClick = {
                                targetMoneyFloat = 0f; targetMoneyInput = "0"; targetMoneyError = null
                                vm.updateOwnerConfig(
                                    next = config.copy(monetizationTargetAmountInr = 0.0),
                                    auditAction = "reset_monetization_money_target",
                                    prevSummary = "₹${config.monetizationTargetAmountInr.toInt()}",
                                    newSummary = "₹0",
                                )
                            },
                            enabled = vm.isVerifiedOwner,
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("monetization_money_reset"),
                        ) { Text("Reset") }
                    }
                }
            }
        }

        // Views Target Selector (0 – 2,000,000 Slider + Input + +/- + Save + Reset + Remaining)
        item {
            val remainingViews = OwnerSystemPolicies.computeRemainingViews(actualViews, viewsTargetLong)
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth().testTag("monetization_views_selector_card")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Monetization Views Target: $viewsTargetLong", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                    Text(
                        "Actual Views: $actualViews · Selected Target: $viewsTargetLong · Remaining: $remainingViews · Status: ${effMonStatus.uppercase()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = InfoBlue,
                    )
                    Slider(
                        value = viewsTargetLong.toFloat(),
                        onValueChange = {
                            val v = it.toLong().coerceIn(0L, OwnerSystemPolicies.MAX_VIEWS_TARGET)
                            viewsTargetLong = v; viewsTargetInput = v.toString(); viewsTargetError = null
                        },
                        valueRange = 0f..OwnerSystemPolicies.MAX_VIEWS_TARGET.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = InfoBlue, activeTrackColor = InfoBlue),
                        modifier = Modifier.fillMaxWidth().testTag("monetization_views_slider"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val next = (viewsTargetLong - 10_000L).coerceIn(0L, OwnerSystemPolicies.MAX_VIEWS_TARGET)
                                viewsTargetLong = next; viewsTargetInput = next.toString(); viewsTargetError = null
                            },
                            modifier = Modifier.height(48.dp),
                        ) { Text("-10K") }
                        NoirInputField(
                            value = viewsTargetInput,
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit)
                                viewsTargetInput = digits
                                val v = digits.toLongOrNull()
                                if (v != null && v in 0L..OwnerSystemPolicies.MAX_VIEWS_TARGET) {
                                    viewsTargetLong = v; viewsTargetError = null
                                } else if (digits.isNotEmpty()) {
                                    viewsTargetError = "Enter between 0 and 2,000,000."
                                }
                            },
                            labelText = "Views (0–2000000)",
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("monetization_views_input"),
                        )
                        OutlinedButton(
                            onClick = {
                                val next = (viewsTargetLong + 10_000L).coerceIn(0L, OwnerSystemPolicies.MAX_VIEWS_TARGET)
                                viewsTargetLong = next; viewsTargetInput = next.toString(); viewsTargetError = null
                            },
                            modifier = Modifier.height(48.dp),
                        ) { Text("+10K") }
                    }
                    viewsTargetError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = CrimsonPrimary) }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Allow target auto-activation rule", style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                            Text("OFF by default — changing target will NOT auto-activate monetization.", style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                        }
                        Switch(
                            checked = config.monetizationAutoRuleEnabled,
                            enabled = vm.isVerifiedOwner,
                            onCheckedChange = { enabled ->
                                vm.updateOwnerConfig(
                                    next = config.copy(monetizationAutoRuleEnabled = enabled),
                                    auditAction = "toggle_monetization_auto_rule",
                                    prevSummary = config.monetizationAutoRuleEnabled.toString(),
                                    newSummary = enabled.toString(),
                                )
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = CrimsonPrimary),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                val v = viewsTargetInput.toLongOrNull() ?: -1L
                                val check = OwnerSystemPolicies.validateViewsTarget(v)
                                if (check.isFailure) {
                                    viewsTargetError = check.exceptionOrNull()?.message
                                    return@Button
                                }
                                vm.updateOwnerConfig(
                                    next = config.copy(monetizationViewsTarget = v),
                                    auditAction = "set_monetization_views_target",
                                    prevSummary = config.monetizationViewsTarget.toString(),
                                    newSummary = v.toString(),
                                )
                            },
                            enabled = vm.isVerifiedOwner,
                            colors = ButtonDefaults.buttonColors(containerColor = InfoBlue),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("monetization_views_save"),
                        ) { Text("Save", color = NoirBackground) }
                        OutlinedButton(
                            onClick = {
                                viewsTargetLong = 0L; viewsTargetInput = "0"; viewsTargetError = null
                                vm.updateOwnerConfig(
                                    next = config.copy(monetizationViewsTarget = 0L),
                                    auditAction = "reset_monetization_views_target",
                                    prevSummary = config.monetizationViewsTarget.toString(),
                                    newSummary = "0",
                                )
                            },
                            enabled = vm.isVerifiedOwner,
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("monetization_views_reset"),
                        ) { Text("Reset") }
                    }
                }
            }
        }

        // Monetization Start & Stop Date/Time Control
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Monetization Start & Stop Schedule", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        NoirInputField(monStartDate, { monStartDate = it }, labelText = "Start Date", singleLine = true, modifier = Modifier.weight(1f))
                        NoirInputField(monStartTime, { monStartTime = it }, labelText = "Start Time", singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        NoirInputField(monStopDate, { monStopDate = it }, labelText = "Stop Date", singleLine = true, modifier = Modifier.weight(1f))
                        NoirInputField(monStopTime, { monStopTime = it }, labelText = "Stop Time", singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Button(
                        onClick = {
                            vm.updateOwnerConfig(
                                next = config.copy(
                                    monetizationStartDate = monStartDate,
                                    monetizationStartTime = monStartTime,
                                    monetizationStopDate = monStopDate,
                                    monetizationStopTime = monStopTime,
                                ),
                                auditAction = "update_monetization_schedule",
                                prevSummary = "${config.monetizationStartDate}..${config.monetizationStopDate}",
                                newSummary = "$monStartDate $monStartTime..$monStopDate $monStopTime",
                            )
                        },
                        enabled = vm.isVerifiedOwner,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_monetization_schedule"),
                    ) { Text("Save Start / Stop Window") }
                }
            }
        }

        // Create Owner Payment Record (₹0–₹50,000 strict limit)
        item {
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier.fillMaxWidth().testTag("owner_payment_form"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Create Payment Record (₹0 – ₹50,000)", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                    Text("Select Payment Stage", style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            "first" to "1st Payment",
                            "second" to "2nd Payment",
                            "third" to "3rd Payment",
                            "custom" to "Custom",
                        ).forEach { (key, label) ->
                            val selected = stage == key
                            Surface(
                                onClick = { stage = key },
                                color = if (selected) CrimsonPrimary else NoirBackground,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selected) CrimsonPrimary else NoirBorder),
                                modifier = Modifier.height(48.dp).testTag("payment_stage_$key"),
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) NoirTextPrimary else NoirTextSecondary,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                )
                            }
                        }
                    }
                    NoirInputField(creatorUid, { creatorUid = it }, labelText = "Creator UID", singleLine = true, modifier = Modifier.fillMaxWidth().testTag("payment_creator_uid_input"))
                    NoirInputField(creatorUsername, { creatorUsername = it }, labelText = "Creator Username", singleLine = true, modifier = Modifier.fillMaxWidth())
                    NoirInputField(
                        value = amountInput,
                        onValueChange = {
                            amountInput = it
                            val parsed = it.trim().toDoubleOrNull()
                            amountError = if (it.isBlank()) null
                            else if (parsed == null) "Enter a valid number between 0 and 50000."
                            else OwnerSystemPolicies.validatePaymentAmount(parsed).exceptionOrNull()?.message
                        },
                        labelText = "Amount in ₹ (Min 0, Max 50000)",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("payment_amount_input"),
                    )
                    amountError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = CrimsonPrimary, modifier = Modifier.testTag("payment_amount_error"))
                    }
                    NoirInputField(scheduledFor, { scheduledFor = it }, labelText = "Schedule Date (optional, e.g. 2026-12-31)", singleLine = true, modifier = Modifier.fillMaxWidth())
                    NoirInputField(paymentNote, { paymentNote = it }, labelText = "Owner Note (optional)", singleLine = false, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            val parsed = amountInput.trim().toDoubleOrNull() ?: Double.NaN
                            val check = OwnerSystemPolicies.validatePaymentAmount(parsed)
                            if (check.isFailure) {
                                amountError = check.exceptionOrNull()?.message
                                return@Button
                            }
                            if (creatorUid.trim().isEmpty()) {
                                amountError = "Creator UID is required."
                                return@Button
                            }
                            vm.createOwnerPayment(creatorUid, creatorUsername, stage, parsed, scheduledFor, paymentNote)
                            creatorUid = ""
                            creatorUsername = ""
                            amountInput = ""
                            scheduledFor = ""
                            paymentNote = ""
                            amountError = null
                        },
                        enabled = vm.isVerifiedOwner,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_owner_payment_button"),
                    ) {
                        Text("Record Payment (No Auto-Transfer)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Payment History & Approval Queue
        item {
            Text("Payment History (${payments.size})", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
        }
        if (payments.isEmpty()) {
            item { Text("No Owner payment records recorded yet.", color = NoirTextMuted, style = MaterialTheme.typography.bodySmall) }
        } else {
            items(payments, key = { it.id }) { p ->
                val statusColor = when (p.status) {
                    "approved" -> SuccessGreen
                    "rejected" -> CrimsonPrimary
                    "scheduled" -> InfoBlue
                    else -> WarningAmber
                }
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().testTag("owner_payment_card_${p.id}"),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${p.stage.uppercase()} · @${p.creatorUsername}", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                            Text("₹${p.amountInr.toInt()} · ${p.status.uppercase()}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = statusColor)
                        }
                        if (p.scheduledFor.isNotBlank()) Text("Scheduled: ${p.scheduledFor}", style = MaterialTheme.typography.labelSmall, color = InfoBlue)
                        if (p.note.isNotBlank()) Text(p.note, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { pendingPaymentDecision = p to "approved" },
                                enabled = vm.isVerifiedOwner && p.status != "approved",
                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Approve", color = NoirBackground) }
                            OutlinedButton(
                                onClick = { pendingPaymentDecision = p to "rejected" },
                                enabled = vm.isVerifiedOwner && p.status != "rejected",
                                border = BorderStroke(1.dp, CrimsonPrimary),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Reject", color = CrimsonPrimary) }
                            OutlinedButton(
                                onClick = { pendingPaymentDecision = p to "held" },
                                enabled = vm.isVerifiedOwner && p.status != "held",
                                border = BorderStroke(1.dp, WarningAmber),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Hold", color = WarningAmber) }
                        }
                    }
                }
            }
        }

        // Existing Monetization Applications, Withdrawals, Fraud Flags
        item {
            Text("Creator Applications (${apps.size})", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
        }
        items(apps, key = { "app_${it.id}" }) { app ->
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("@${app.username} · ${app.status.uppercase()}", style = MaterialTheme.typography.titleSmall, color = CrimsonPrimary)
                    Text(app.reason, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.reviewMonetizationApplication(app, "approved") },
                            enabled = vm.isVerifiedOwner && app.status != "approved",
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) { Text("Approve", color = NoirBackground) }
                        OutlinedButton(
                            onClick = { vm.reviewMonetizationApplication(app, "rejected") },
                            enabled = vm.isVerifiedOwner && app.status != "rejected",
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) { Text("Reject", color = CrimsonPrimary) }
                    }
                }
            }
        }

        item {
            Text("Withdrawal Requests (${withdrawals.size})", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
        }
        items(withdrawals, key = { "wd_${it.id}" }) { wd ->
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("UID: ${wd.userId.take(16)} · ₹${wd.amountInr.toInt()} · ${wd.status.uppercase()}", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                    if (wd.note.isNotBlank()) Text(wd.note, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.reviewWithdrawalRequest(wd, "approved") },
                            enabled = vm.isVerifiedOwner && wd.amountInr <= OwnerSystemPolicies.MAX_PAYMENT_INR,
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) { Text("Approve", color = NoirBackground) }
                        OutlinedButton(
                            onClick = { vm.reviewWithdrawalRequest(wd, "rejected") },
                            enabled = vm.isVerifiedOwner,
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) { Text("Reject", color = CrimsonPrimary) }
                    }
                }
            }
        }

        item {
            Text("Fraud Flags (${fraud.size})", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
        }
        items(fraud, key = { "ff_${it.id}" }) { flag ->
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${flag.severity.uppercase()} · ${if (flag.resolved) "RESOLVED" else "OPEN"}", style = MaterialTheme.typography.titleSmall, color = if (flag.resolved) SuccessGreen else CrimsonPrimary)
                        Text(flag.reason, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    }
                    OutlinedButton(
                        onClick = { vm.setFraudFlagResolved(flag, !flag.resolved) },
                        enabled = vm.isVerifiedOwner,
                        modifier = Modifier.height(48.dp),
                    ) { Text(if (flag.resolved) "Reopen" else "Resolve") }
                }
            }
        }
    }

    pendingToggle?.let { req ->
        AlertDialog(
            onDismissRequest = { pendingToggle = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Confirm ${req.title} Change", color = NoirTextPrimary) },
            text = {
                Text(
                    "Set ${req.title} from ${if (req.previous) "ON" else "OFF"} to ${if (req.next) "ON" else "OFF"}?\n\nNo real money is transferred automatically. This change is logged immutably to ControlAuditLog.",
                    color = NoirTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.updateOwnerConfig(
                            next = req.apply(config, req.next),
                            auditAction = req.actionKey,
                            prevSummary = if (req.previous) "ON" else "OFF",
                            newSummary = if (req.next) "ON" else "OFF",
                        )
                        pendingToggle = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                ) { Text("Confirm & Log") }
            },
            dismissButton = {
                TextButton(onClick = { pendingToggle = null }) { Text("Cancel", color = NoirTextSecondary) }
            },
        )
    }

    pendingPaymentDecision?.let { (payment, decision) ->
        AlertDialog(
            onDismissRequest = { pendingPaymentDecision = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Confirm Payment ${decision.uppercase()}", color = NoirTextPrimary) },
            text = {
                Text(
                    "Mark ${payment.stage.uppercase()} payment of ₹${payment.amountInr.toInt()} for @${payment.creatorUsername} as ${decision.uppercase()}?\n\nReminder: records only — no automatic bank/UPI transfer.",
                    color = NoirTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.updateOwnerPaymentStatus(payment, decision)
                        pendingPaymentDecision = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { pendingPaymentDecision = null }) { Text("Cancel", color = NoirTextSecondary) }
            },
        )
    }
}
