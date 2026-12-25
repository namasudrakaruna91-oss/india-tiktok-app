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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.ui.draw.alpha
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
        // Soft ambient edge-to-edge fill so ultra-tall or wide screens have zero harsh black bars
        Image(
            painter = painterResource(id = R.drawable.ic_india_tiktok_logo),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.32f),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x8809090A)),
        )

        // Full-screen KABRAZO promotional poster kept fully uncropped (crown, golden K, name, taglines)
        Image(
            painter = painterResource(id = R.drawable.ic_india_tiktok_logo),
            contentDescription = stringResource(R.string.cd_app_logo),
            contentScale = ContentScale.Fit,
            alignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .testTag(if (ownerMode) "owner_login_logo" else "auth_logo"),
        )

        // Subtle top scrim for status bar icon legibility
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(64.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0x55000000), Color.Transparent),
                    )
                ),
        )

        // Bottom gradient scrim so overlaid action buttons remain crisp over the poster
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(280.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xB809090A),
                            Color(0xEE09090A),
                        ),
                    )
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (ownerMode) {
                Surface(
                    color = Color(0xDD141418),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = null,
                            tint = CrimsonPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Owner Login · ${SeedCatalog.OWNER_DISPLAY_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            color = NoirTextPrimary,
                        )
                    }
                }
            }

            if (!ownerMode && !pendingVideoId.isNullOrBlank()) {
                Surface(
                    color = CrimsonSoft,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_shared_video_banner"),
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
                    color = Color(0xEE3A0B14),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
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
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color(0xCC0D0D10),
                    contentColor = NoirTextPrimary,
                ),
                border = BorderStroke(1.dp, if (ownerMode) CrimsonPrimary else NoirBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("toggle_owner_login_button"),
            ) {
                Icon(Icons.Filled.Lock, null, tint = NoirTextPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (ownerMode) "Back to User Login (/login)" else "Owner Login (/owner-login)",
                    color = NoirTextPrimary,
                )
            }
        }
    }
}
