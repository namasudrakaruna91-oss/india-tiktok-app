package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.onGoogleSignInClicked
import com.example.data.SeedCatalog
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.CrimsonSoft
import com.example.ui.theme.NoirBackground
import com.example.ui.theme.NoirBorder
import com.example.ui.theme.NoirSurfaceElevated
import com.example.ui.theme.NoirTextMuted
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.NoirTextSecondary
import com.google.firebase.auth.FirebaseUser

// Component 3: Authentication Screen (Supports /login, /signup, and /owner-login)
@Composable
fun AuthenticationScreen(
    ownerMode: Boolean = false,
    pendingVideoId: String? = null,
    onToggleOwnerMode: (Boolean) -> Unit = {},
    onAuthSuccess: () -> Unit,
    onAuthSuccessUser: ((FirebaseUser) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var loadingStage by remember { mutableStateOf("Connecting to Google…") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            isLoading = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirBackground),
    ) {
        // Atmospheric Cinema Noir hero backdrop
        Image(
            painter = painterResource(id = R.drawable.img_hero_noir),
            contentDescription = "Mumbai Marine Drive Cinema Noir backdrop",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(350.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0x5509090A), NoirBackground),
                        startY = 0f,
                    )
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 460.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                IndiaTikTokLogoBanner(
                    maxWidth = if (ownerMode) 220.dp else 260.dp,
                    cornerRadius = 16.dp,
                    showBorder = true,
                    borderColor = if (ownerMode) CrimsonPrimary else Color(0x88F59E0B),
                    testTag = if (ownerMode) "owner_login_logo" else "auth_logo",
                )

                Text(
                    text = if (ownerMode) "OWNER AUTHENTICATION" else "INDIA TIKTOK",
                    style = MaterialTheme.typography.displayLarge,
                    color = NoirTextPrimary,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = if (ownerMode)
                        "Secure server-verified access for ${SeedCatalog.OWNER_DISPLAY_NAME} (@${SeedCatalog.OWNER_USERNAME}). Role permissions are enforced in Firestore security rules."
                    else
                        "India's Cinema Noir short-form video platform. Discover creators, upload vertical films, and explore 41 regional languages.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = NoirTextSecondary,
                    textAlign = TextAlign.Center,
                )

                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, if (ownerMode) CrimsonPrimary else NoirBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (ownerMode) Icons.Filled.AdminPanelSettings else Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = CrimsonPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = if (ownerMode) "Route: /owner-login → /owner" else "Google Sign-In · Zero Password Leaks",
                                style = MaterialTheme.typography.titleSmall,
                                color = NoirTextPrimary,
                            )
                        }

                        if (!ownerMode && !pendingVideoId.isNullOrBlank()) {
                            Surface(
                                color = CrimsonSoft,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, CrimsonPrimary),
                                modifier = Modifier.fillMaxWidth().testTag("auth_shared_video_banner"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Link,
                                        contentDescription = "Shared video link",
                                        tint = CrimsonPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "Sign in to watch this shared video. You'll jump straight to video ID: $pendingVideoId right after login.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NoirTextPrimary,
                                    )
                                }
                            }
                        }

                        if (errorMessage != null) {
                            Surface(
                                color = CrimsonSoft,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_error_banner"),
                            ) {
                                Text(
                                    text = errorMessage!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NoirTextPrimary,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        if (isLoading) {
                            Text(
                                text = loadingStage,
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("auth_status_label"),
                            )
                        }

                        Button(
                            onClick = {
                                if (isLoading) return@Button
                                isLoading = true
                                loadingStage = "Opening Google account chooser…"
                                errorMessage = null
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isLoading = false
                                        errorMessage = null
                                        onAuthSuccess()
                                    },
                                    onAuthError = { msg ->
                                        isLoading = false
                                        errorMessage = msg
                                    },
                                    scope = scope,
                                    onAuthCancelledMessage = { msg ->
                                        isLoading = false
                                        errorMessage = msg
                                    },
                                    onStageChanged = { stage ->
                                        loadingStage = stage
                                    },
                                    onAuthSuccessUser = { signedIn ->
                                        isLoading = false
                                        errorMessage = null
                                        if (onAuthSuccessUser != null) {
                                            onAuthSuccessUser(signedIn)
                                        } else {
                                            onAuthSuccess()
                                        }
                                    },
                                )
                            },
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("google_sign_in_button"),
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = NoirTextPrimary,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text(
                                    text = if (ownerMode) "Verify Owner with Google" else stringResource(R.string.action_sign_in_google),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { onToggleOwnerMode(!ownerMode) },
                            border = BorderStroke(1.dp, NoirBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("toggle_owner_login_button"),
                        ) {
                            Icon(Icons.Filled.Lock, null, tint = NoirTextSecondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (ownerMode) "Back to User Login (/login)" else "Owner Login (/owner-login)",
                                color = NoirTextSecondary,
                            )
                        }
                    }
                }

                Text(
                    text = "This environment provisions Google Sign-In via Credential Manager exclusively. No passwords are stored or hardcoded. To enable Email/Password login manually, configure it in the Firebase Console.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
