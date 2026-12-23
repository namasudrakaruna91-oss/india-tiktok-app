package com.example.ui.screens.owner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Surface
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
import com.example.data.SeedCatalog
import com.example.data.UiState
import com.example.data.UserRecord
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

@Composable
fun OwnerUsersAndCreatorsTab(vm: AppViewModel) {
    val users by vm.allUsers.collectAsState()
    val modVideosState by vm.moderationVideos.collectAsState()
    val creatorIds = remember(modVideosState) {
        (modVideosState as? UiState.Success)?.data.orEmpty().map { it.userId }.toSet()
    }
    var filter by remember { mutableStateOf("All") }
    var search by remember { mutableStateOf("") }
    var confirmUserAction by remember { mutableStateOf<Pair<UserRecord, String>?>(null) }

    val shown = users.filter { u ->
        val matchesTab = when (filter) {
            "Creators" -> u.userId in creatorIds
            "Suspended" -> u.accountStatus == "suspended"
            else -> true
        }
        val matchesSearch = search.isBlank() ||
            u.username.contains(search, true) ||
            u.displayName.contains(search, true) ||
            u.email.contains(search, true)
        matchesTab && matchesSearch
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Users & Creators (${users.size})", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Text("Creators with uploaded videos: ${creatorIds.size}", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
        }
        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Creators", "Suspended").forEach { tab ->
                    val sel = filter == tab
                    Surface(
                        onClick = { filter = tab },
                        color = if (sel) CrimsonPrimary else NoirSurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (sel) CrimsonPrimary else NoirBorder),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text(tab, color = if (sel) NoirTextPrimary else NoirTextSecondary, modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp))
                    }
                }
            }
        }
        item {
            NoirInputField(search, { search = it }, labelText = "Search users or creators…", singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        if (shown.isEmpty()) {
            item { Text("No matching accounts found.", color = NoirTextMuted) }
        } else {
            items(shown, key = { it.id.ifBlank { it.userId } }) { u ->
                val isOwnerRow = u.email.equals(SeedCatalog.OWNER_EMAIL, ignoreCase = true) || u.role == "owner"
                Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, if (isOwnerRow) CrimsonPrimary else NoirBorder), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${u.displayName} (@${u.username})", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                            Text(u.email, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                            Text(
                                "Role: ${u.role.uppercase()} · Status: ${u.accountStatus.uppercase()}${if (u.userId in creatorIds) " · CREATOR" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (u.accountStatus == "suspended") CrimsonPrimary else SuccessGreen,
                            )
                        }
                        if (!isOwnerRow && vm.isVerifiedOwner) {
                            val next = if (u.accountStatus == "suspended") "active" else "suspended"
                            OutlinedButton(
                                onClick = { confirmUserAction = u to next },
                                border = BorderStroke(1.dp, if (next == "suspended") CrimsonPrimary else SuccessGreen),
                                modifier = Modifier.height(48.dp),
                            ) {
                                Text(if (next == "suspended") "Suspend" else "Activate", color = if (next == "suspended") CrimsonPrimary else SuccessGreen)
                            }
                        }
                    }
                }
            }
        }
    }

    confirmUserAction?.let { (user, next) ->
        AlertDialog(
            onDismissRequest = { confirmUserAction = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Confirm Account Change", color = NoirTextPrimary) },
            text = { Text("Change @${user.username} status from ${user.accountStatus} to $next?", color = NoirTextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        vm.setUserAccountStatus(user.userId, user.accountStatus, next)
                        confirmUserAction = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { confirmUserAction = null }) { Text("Cancel", color = NoirTextSecondary) }
            },
        )
    }
}

@Composable
fun OwnerReportsTab(vm: AppViewModel) {
    val reports by vm.allReports.collectAsState()
    val tickets by vm.problemReports.collectAsState()

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Reports & Complaints", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary) }
        item { Text("Content Reports (${reports.size})", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary) }
        if (reports.isEmpty()) {
            item { Text("No content reports recorded.", color = NoirTextMuted, style = MaterialTheme.typography.bodySmall) }
        } else {
            items(reports, key = { "rep_${it.id}" }) { r ->
                Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${r.targetType.uppercase()} · ${r.status.uppercase()}", style = MaterialTheme.typography.titleSmall, color = if (r.status == "resolved") SuccessGreen else WarningAmber)
                        Text(r.reason, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { vm.setReportStatus("Reports", r.id, r.status, "reviewed") },
                                enabled = vm.isVerifiedOwner && r.status != "reviewed",
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Mark Reviewed") }
                            Button(
                                onClick = { vm.setReportStatus("Reports", r.id, r.status, "resolved") },
                                enabled = vm.isVerifiedOwner && r.status != "resolved",
                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Resolve", color = NoirBackground) }
                        }
                    }
                }
            }
        }

        item { Text("Support Complaints (${tickets.size})", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary) }
        if (tickets.isEmpty()) {
            item { Text("No support complaints recorded.", color = NoirTextMuted, style = MaterialTheme.typography.bodySmall) }
        } else {
            items(tickets, key = { "tkt_${it.id}" }) { t ->
                Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${t.subject} · ${t.status.uppercase()}", style = MaterialTheme.typography.titleSmall, color = if (t.status == "resolved") SuccessGreen else InfoBlue)
                        Text(t.description, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { vm.setReportStatus("ProblemReports", t.id, t.status, "triaged") },
                                enabled = vm.isVerifiedOwner && t.status != "triaged",
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Triage") }
                            Button(
                                onClick = { vm.setReportStatus("ProblemReports", t.id, t.status, "resolved") },
                                enabled = vm.isVerifiedOwner && t.status != "resolved",
                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Resolve", color = NoirBackground) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OwnerSecurityTab(vm: AppViewModel) {
    val license by vm.ownerLicense.collectAsState()
    val admins by vm.adminsList.collectAsState()

    var licenseRefInput by remember { mutableStateOf("") }
    var licenseNote by remember { mutableStateOf("") }
    var newAdminUid by remember { mutableStateOf("") }
    var newAdminEmail by remember { mutableStateOf("") }
    var newAdminLabel by remember { mutableStateOf("") }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Security, License & Access", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Surface(color = CrimsonSoft, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(
                    "Two separate account systems enforced server-side in Firestore rules. Only verified Owner (${SeedCatalog.OWNER_EMAIL}) can view or manage OwnerLicenses, OwnerSettings, OwnerPayments, and trusted admins. No passwords or private keys are stored in code.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextPrimary,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        // Owner License Card (Masked reference only)
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, CrimsonPrimary), modifier = Modifier.fillMaxWidth().testTag("owner_license_card")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Owner License Control", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                    Text("Owner: ${SeedCatalog.OWNER_DISPLAY_NAME} (@${SeedCatalog.OWNER_USERNAME})", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    Text("Masked Ref: ${license?.licenseRefMasked ?: "IND-OWN-••••-777"}", style = MaterialTheme.typography.labelLarge, color = SuccessGreen)
                    Text("License Status: ${(license?.status ?: "active").uppercase()}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = if ((license?.status ?: "active") == "active") SuccessGreen else WarningAmber)
                    NoirInputField(licenseRefInput, { licenseRefInput = it }, labelText = "Update Reference Code (stored masked)", singleLine = true, modifier = Modifier.fillMaxWidth())
                    NoirInputField(licenseNote, { licenseNote = it }, labelText = "License Note", singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { vm.saveOwnerLicense(licenseRefInput, "active", licenseNote); licenseRefInput = ""; licenseNote = "" },
                            enabled = vm.isVerifiedOwner,
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) { Text("Set Active", color = NoirBackground) }
                        OutlinedButton(
                            onClick = { vm.saveOwnerLicense(licenseRefInput, "locked", licenseNote); licenseRefInput = ""; licenseNote = "" },
                            enabled = vm.isVerifiedOwner,
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) { Text("Lock Ref", color = CrimsonPrimary) }
                    }
                }
            }
        }

        // Trusted Admin Registry
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Admin Access Registry (${admins.size})", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                    NoirInputField(newAdminUid, { newAdminUid = it }, labelText = "Trusted Admin UID", singleLine = true, modifier = Modifier.fillMaxWidth())
                    NoirInputField(newAdminEmail, { newAdminEmail = it }, labelText = "Admin Email", singleLine = true, modifier = Modifier.fillMaxWidth())
                    NoirInputField(newAdminLabel, { newAdminLabel = it }, labelText = "Label (e.g. Moderator)", singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            vm.grantAdmin(newAdminUid, newAdminEmail, newAdminLabel)
                            newAdminUid = ""; newAdminEmail = ""; newAdminLabel = ""
                        },
                        enabled = vm.isVerifiedOwner && newAdminUid.isNotBlank() && newAdminEmail.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("Grant Admin Role") }
                }
            }
        }
        items(admins, key = { it.id.ifBlank { it.adminUid } }) { adm ->
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${adm.label.ifBlank { "Admin" }} · ${adm.email}", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                        Text("UID: ${adm.adminUid}", style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                    }
                    OutlinedButton(
                        onClick = { vm.revokeAdmin(adm.adminUid) },
                        enabled = vm.isVerifiedOwner,
                        border = BorderStroke(1.dp, CrimsonPrimary),
                        modifier = Modifier.height(48.dp),
                    ) { Text("Revoke", color = CrimsonPrimary) }
                }
            }
        }
    }
}
