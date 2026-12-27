package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.SeedCatalog
import com.example.ui.components.DocumentationPageFooter
import com.example.ui.components.DocumentationPageHeader
import com.example.ui.components.QrCodeView
import com.example.ui.navigation.AppRoute
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.NoirBackground
import com.example.ui.theme.NoirBorder
import com.example.ui.theme.NoirSurfaceElevated
import com.example.ui.theme.NoirTextMuted
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.NoirTextSecondary
import com.example.ui.viewmodel.AppViewModel

@Composable
fun DownloadGuideScreen(vm: AppViewModel, isGoPage: Boolean, onNavigate: (AppRoute, String) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            DocumentationPageHeader(
                badge = if (isGoPage) "/download/go" else "/download",
                title = if (isGoPage) "Install KABRAZO" else "Add to Home Screen",
                subtitle = "Native Android app built with Jetpack Compose. For mobile browsers, install the web companion via 'Add to Home Screen'.",
            )
        }
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                QrCodeView(payload = "https://${com.example.ui.util.MediaDownloader.SHARE_HOST}${com.example.ui.util.MediaDownloader.SHARE_PATH}", size = 160.dp)
                Spacer(Modifier.height(10.dp))
                Text("Scan to open the installation guide", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
            }
        }
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Android Release Status", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                    Text("This build compiles cleanly as an Android debug APK inside AI Studio. Do not distribute as a signed Play Store AAB until a real release signing build succeeds.", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                }
            }
        }
        item {
            Button(
                onClick = { vm.recordDownload("android_guide") },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text("Log Install Guide Visit") }
        }
        item {
            DocumentationPageFooter(
                onOpenHelp = { onNavigate(AppRoute.HELP, "") },
                onOpenPrivacy = { onNavigate(AppRoute.PRIVACY, "") },
                onOpenTerms = { onNavigate(AppRoute.TERMS, "") },
            )
        }
    }
}

@Composable
fun HelpScreen(vm: AppViewModel, onNavigate: (AppRoute, String) -> Unit) {
    var subject by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            DocumentationPageHeader(
                badge = "/help",
                title = "Help & Support",
                subtitle = "Submit a problem report directly to the ProblemReports Firestore collection.",
            )
        }
        item { NoirInputField(subject, { subject = it }, labelText = "Subject", singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { NoirInputField(description, { description = it }, labelText = "Describe the issue", minLines = 3, modifier = Modifier.fillMaxWidth()) }
        item {
            Button(
                onClick = { vm.submitProblemReport(subject, description); subject = ""; description = "" },
                enabled = subject.trim().length >= 3 && description.trim().length >= 5,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text("Submit Support Ticket") }
        }
        item {
            DocumentationPageFooter(
                onOpenHelp = {},
                onOpenPrivacy = { onNavigate(AppRoute.PRIVACY, "") },
                onOpenTerms = { onNavigate(AppRoute.TERMS, "") },
            )
        }
    }
}

@Composable
fun LegalDocScreen(isPrivacy: Boolean, onNavigate: (AppRoute, String) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            DocumentationPageHeader(
                badge = if (isPrivacy) "/privacy" else "/terms",
                title = if (isPrivacy) "Privacy Policy" else "Terms & Conditions",
                subtitle = "Effective for KABRAZO (Locale: ${SeedCatalog.DEFAULT_LOCALE}, Timezone: ${SeedCatalog.TIMEZONE}).",
            )
        }
        item {
            val sections = if (isPrivacy) listOf(
                "Private User Data Isolation" to "Saved videos (/Saves), search history (/SearchHistory), notifications (/Notifications), block lists (/Blocks), and masked payout details (/CreatorPayoutDetails) are strictly isolated to the owning userId via Firestore security rules.",
                "Authentication & Security" to "Google Sign-In via Jetpack Credential Manager is used for verified identity. Passwords are never stored or exposed.",
                "Zero Unsolicited Deletion" to "User authentication records and historical data are never casually deleted or overwritten.",
            ) else listOf(
                "Moderation Policy" to "All newly uploaded videos enter pending status and require Owner approval before public visibility.",
                "Licensing & Demo Library" to "Only properly licensed media may be published. Unverified demo media is not auto-copied.",
                "Monetization & Ads" to "Creator monetization is disabled by default. All ads require Owner review prior to delivery.",
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                sections.forEach { (h, b) ->
                    Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(h, style = MaterialTheme.typography.titleSmall, color = CrimsonPrimary)
                            Text(b, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                        }
                    }
                }
            }
        }
        item {
            DocumentationPageFooter(
                onOpenHelp = { onNavigate(AppRoute.HELP, "") },
                onOpenPrivacy = { onNavigate(AppRoute.PRIVACY, "") },
                onOpenTerms = { onNavigate(AppRoute.TERMS, "") },
            )
        }
    }
}

@Composable
fun DocumentationScreen(onNavigate: (AppRoute, String) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(NoirBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            DocumentationPageHeader(
                badge = "/documentation",
                title = "KABRAZO Documentation",
                subtitle = "App ID: ${SeedCatalog.APP_ID} · ${SeedCatalog.DOC_VERSION} · ${AppRoute.totalRouteCount} routes · 14 components · 35 DB tables · 41 languages.",
            )
        }
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Exact Specification Reference", style = MaterialTheme.typography.titleSmall, color = CrimsonPrimary)
                    Text("Theme: Cinema Noir (${SeedCatalog.THEME_ID}) · Dark Mode Only · #09090A / #EF4444 · Sora + Inter Tight", style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                    Text("Roles: User (${SeedCatalog.ROLE_ID_USER}), Admin (${SeedCatalog.ROLE_ID_ADMIN}), Owner (${SeedCatalog.ROLE_ID_OWNER})", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    Text("Locale: ${SeedCatalog.DEFAULT_LOCALE} · Timezone: ${SeedCatalog.TIMEZONE} · PlatformSettings: ${SeedCatalog.PLATFORM_SETTINGS_COUNT}", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    Text("Email Provider: Brevo (${SeedCatalog.BREVO_DATA_SOURCE_ID}) · Feature Flags: 8 named (9th unspecified in doc)", style = MaterialTheme.typography.bodySmall, color = NoirTextMuted)
                }
            }
        }
        item {
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Google AI Studio Platform", style = MaterialTheme.typography.titleSmall, color = CrimsonPrimary)
                    Text("• Source Code Export: Available as ZIP export or GitHub sync from AI Studio.", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    Text("• Android APK / AAB / Play Store: Native Kotlin + Compose project supports APK/AAB generation via AI Studio build settings (Play Store upload requires your own release keystore and Play Console account).", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    Text("• Persistent Database: Provisioned Cloud Firestore stores data durably across sessions safely.", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    Text("• File Storage & Media: Use Firebase Storage (manual console setup) for binary video uploads and deletion.", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    Text("• External Email & Auth: Add BREVO_API_KEY via Secrets panel for transactional email; enable Email/Password Auth or FCM in Firebase Console if needed.", style = MaterialTheme.typography.bodySmall, color = NoirTextMuted)
                }
            }
        }
        item { Text("All 40 Application Routes", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary) }
        items(AppRoute.entries.toList()) { route ->
            Surface(
                onClick = { onNavigate(route, "") },
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${route.ordinal + 1}. ${route.path}", style = MaterialTheme.typography.labelLarge, color = CrimsonPrimary)
                    Text(route.title, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                }
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            Text("All 35 Database Collections", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
        }
        items(SeedCatalog.databaseTables) { (name, desc) ->
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(name, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                    Text(desc, style = MaterialTheme.typography.bodySmall, color = NoirTextMuted)
                }
            }
        }
        item {
            DocumentationPageFooter(
                onOpenHelp = { onNavigate(AppRoute.HELP, "") },
                onOpenPrivacy = { onNavigate(AppRoute.PRIVACY, "") },
                onOpenTerms = { onNavigate(AppRoute.TERMS, "") },
            )
        }
    }
}
