package com.example.ui.screens.owner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.example.data.CopyrightClaimRecord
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
fun OwnerCopyrightClaimsTab(vm: AppViewModel) {
    val claims by vm.ownerCopyrightClaims.collectAsState()
    val copyrightError by vm.copyrightError.collectAsState()
    var decisionTarget by remember { mutableStateOf<Pair<CopyrightClaimRecord, Boolean>?>(null) }
    var decisionNote by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Copyright Claims (Stolen Re-Uploads)", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Surface(
                color = CrimsonSoft,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) {
                Text(
                    "Internal-only stolen video protection. Claims trigger ONLY when a different creator re-uploads the same video (≥90% visual frame match + matching audio + similar duration). Songs alone never trigger claims.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextPrimary,
                    modifier = Modifier.padding(12.dp),
                )
            }
            copyrightError?.let { err ->
                Surface(
                    color = CrimsonPrimary.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("owner_copyright_error_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(err, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.clearCopyrightError() }, modifier = Modifier.height(48.dp)) {
                            Text("Dismiss", color = NoirTextSecondary)
                        }
                    }
                }
            }
        }

        if (claims.isEmpty()) {
            item {
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, NoirBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "No copyright claims under review right now.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NoirTextMuted,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        } else {
            items(claims, key = { it.id }) { claim ->
                val statusColor = when (claim.status) {
                    "approved" -> CrimsonPrimary
                    "rejected" -> SuccessGreen
                    else -> WarningAmber
                }
                val statusLabel = when (claim.status) {
                    "approved" -> "CLAIM APPROVED (BLOCKED)"
                    "rejected" -> "CLAIM REJECTED (PUBLIC)"
                    else -> "UNDER REVIEW"
                }
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().testTag("owner_copyright_claim_${claim.id}"),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${claim.frameSimilarityPct}% visual match",
                                style = MaterialTheme.typography.titleSmall,
                                color = InfoBlue,
                            )
                            Surface(color = statusColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    statusLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                        Text(
                            "Original: @${claim.originalCreatorUsername.ifBlank { "creator" }} (${claim.originalDurationSec}s) — \"${claim.originalCaption.take(100)}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirTextPrimary,
                        )
                        Text(
                            "Duplicate: @${claim.duplicateCreatorUsername.ifBlank { "creator" }} (${claim.duplicateDurationSec}s) — \"${claim.duplicateCaption.take(100)}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirTextSecondary,
                        )
                        Text(
                            "Audio matched: ${if (claim.audioMatched) "YES" else "NO"} · Duration matched: ${if (claim.durationMatched) "YES" else "NO"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextMuted,
                        )
                        if (claim.appealMessage.isNotBlank()) {
                            Surface(
                                color = NoirBackground,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, InfoBlue.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    "Uploader Appeal: ${claim.appealMessage}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InfoBlue,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                        if (claim.ownerDecisionNote.isNotBlank()) {
                            Text(
                                "Owner Note: ${claim.ownerDecisionNote}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NoirTextSecondary,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { decisionTarget = claim to true; decisionNote = "" },
                                enabled = vm.isVerifiedOwner && claim.status != "approved",
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("owner_copyright_approve_${claim.id}"),
                            ) { Text("Approve Claim") }
                            OutlinedButton(
                                onClick = { decisionTarget = claim to false; decisionNote = "" },
                                enabled = vm.isVerifiedOwner && claim.status != "rejected",
                                border = BorderStroke(1.dp, SuccessGreen),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("owner_copyright_reject_${claim.id}"),
                            ) { Text("Reject Claim", color = SuccessGreen) }
                        }
                    }
                }
            }
        }
    }

    decisionTarget?.let { (claim, approveClaim) ->
        AlertDialog(
            onDismissRequest = { decisionTarget = null },
            containerColor = NoirSurfaceElevated,
            title = {
                Text(
                    if (approveClaim) "Approve Claim & Block Duplicate?" else "Reject Claim & Publish Duplicate?",
                    color = if (approveClaim) CrimsonPrimary else SuccessGreen,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (approveClaim) "The duplicate upload by @${claim.duplicateCreatorUsername} will stay blocked/removed and both creators will be notified."
                        else "The duplicate upload by @${claim.duplicateCreatorUsername} will be approved and made public, and both creators will be notified.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextSecondary,
                    )
                    NoirInputField(
                        value = decisionNote,
                        onValueChange = { decisionNote = it },
                        labelText = "Optional note for creators",
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.resolveCopyrightClaim(claim, approveClaim, decisionNote)
                        decisionTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (approveClaim) CrimsonPrimary else SuccessGreen),
                ) {
                    Text(
                        if (approveClaim) "Confirm Approve" else "Confirm Reject",
                        color = if (approveClaim) NoirTextPrimary else NoirBackground,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { decisionTarget = null }) { Text("Cancel", color = NoirTextSecondary) }
            },
        )
    }
}
