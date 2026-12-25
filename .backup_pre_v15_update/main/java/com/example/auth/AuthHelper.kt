package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

internal const val CREDENTIAL_PICKER_TIMEOUT_MS = 120_000L
internal const val FIREBASE_EXCHANGE_TIMEOUT_MS = 30_000L

sealed interface AuthFlowResult {
    data object Success : AuthFlowResult
    data class Cancelled(val message: String = "Google Sign-In was cancelled.") : AuthFlowResult
    data class Error(val message: String) : AuthFlowResult
}

private var activeAutoSignInJob: Job? = null

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun isValidWebClientId(clientId: String?): Boolean {
    val trimmed = clientId?.trim().orEmpty()
    return trimmed.isNotEmpty() &&
        !trimmed.any { it.isWhitespace() } &&
        trimmed.contains('-') &&
        trimmed.contains('.')
}

private fun sanitizeErrorDetail(raw: String): String = raw
    .replace(Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]*"), "[redacted-token]")
    .replace(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"), "[redacted-email]")
    .trim()
    .take(240)

internal fun formatAuthErrorMessage(error: Throwable): String {
    val primaryMsg = error.message?.takeIf { it.isNotBlank() }
        ?: error.localizedMessage?.takeIf { it.isNotBlank() }
        ?: error.cause?.message?.takeIf { it.isNotBlank() }
        ?: ""
    val rawMessage = sanitizeErrorDetail(primaryMsg)
    val errorType = error.javaClass.simpleName.ifBlank { "Exception" }
    val causeType = error.cause?.javaClass?.simpleName?.takeIf { it.isNotBlank() && it != errorType }
    val tag = if (causeType != null) "$errorType/$causeType" else errorType
    val detailSuffix = if (rawMessage.isNotBlank()) " [$tag: $rawMessage]" else " [$tag]"
    val lower = rawMessage.lowercase()
    return when {
        error is TimeoutCancellationException ->
            "Google Sign-In timed out. Check your internet connection and Google Play Services, then try again.$detailSuffix"
        error is NoCredentialException ->
            "No Google account is available on this device. Add a Gmail account in Android Settings and try again.$detailSuffix"
        error is GetCredentialInterruptedException ->
            "Google Sign-In was interrupted. Please tap Sign in with Google again.$detailSuffix"
        error is GetCredentialProviderConfigurationException ->
            "Google Play Services Credential Manager is unavailable on this device. Update Google Play Services and try again.$detailSuffix"
        error is GetCredentialUnsupportedException ->
            "Google Sign-In is not supported by this device configuration. Update Google Play Services and try again.$detailSuffix"
        error is GoogleIdTokenParsingException ->
            "Failed to read Google account token. Please try signing in again.$detailSuffix"
        error is FirebaseNetworkException ->
            "Network error while connecting to Firebase Authentication. Check your internet connection and try again.$detailSuffix"
        error is FirebaseAuthException -> when (error.errorCode) {
            "ERROR_NETWORK_REQUEST_FAILED" ->
                "Network error while signing in to Firebase. Please check your internet connection.$detailSuffix"
            "ERROR_OPERATION_NOT_ALLOWED" ->
                "Google Sign-In is disabled in Firebase Console. Enable Google under Authentication > Sign-in method.$detailSuffix"
            "ERROR_INVALID_CREDENTIAL", "ERROR_INVALID_CUSTOM_TOKEN" ->
                "Google login token was rejected by Firebase. Please try again.$detailSuffix"
            "ERROR_USER_DISABLED" ->
                "This account has been disabled.$detailSuffix"
            "ERROR_APP_NOT_AUTHORIZED" ->
                "This app certificate is not authorized in Firebase. Verify SHA-1/SHA-256 and package name.$detailSuffix"
            else ->
                "Firebase sign-in failed (${error.errorCode}). Please try again.$detailSuffix"
        }
        error is GetCredentialException && (
            lower.contains("developer_error") ||
                lower.contains("developer console") ||
                lower.contains("28444") ||
                lower.contains("[16]") ||
                lower.contains("reauth") ||
                lower.contains("sha")
            ) ->
            "Google Sign-In authorization failed for this APK certificate. Confirm SHA-1/SHA-256 and Web Client ID in Firebase Console.$detailSuffix"
        error is GetCredentialException ->
            rawMessage.takeIf { it.isNotBlank() }?.let { "Google Sign-In failed: $it [$tag]" }
                ?: "Google Sign-In failed. Please try again. [$tag]"
        else ->
            rawMessage.takeIf { it.isNotBlank() }?.let { "$it [$tag]" }
                ?: "Sign in failed. Please try again. [$tag]"
    }
}

internal suspend fun executeGoogleSignIn(
    fetchCredential: suspend () -> Credential,
    parseIdToken: (Credential) -> String?,
    exchangeFirebaseToken: suspend (String) -> Boolean,
    pickerTimeoutMs: Long = CREDENTIAL_PICKER_TIMEOUT_MS,
    exchangeTimeoutMs: Long = FIREBASE_EXCHANGE_TIMEOUT_MS,
    onStageChanged: (String) -> Unit = {},
): AuthFlowResult {
    return try {
        onStageChanged("Opening Google account chooser…")
        val cred = withTimeout(pickerTimeoutMs) {
            fetchCredential()
        }
        if (cred !is CustomCredential || cred.type != TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return AuthFlowResult.Error("Unexpected credential type received from Google Sign-In.")
        }
        val token = parseIdToken(cred)?.trim().orEmpty()
        if (token.isEmpty()) {
            return AuthFlowResult.Error("Google did not return a valid sign-in token. Please try again.")
        }
        onStageChanged("Completing sign-in…")
        val signedIn = withTimeout(exchangeTimeoutMs) {
            exchangeFirebaseToken(token)
        }
        if (signedIn) {
            AuthFlowResult.Success
        } else {
            AuthFlowResult.Error("Firebase did not return an authenticated user session. Please try again.")
        }
    } catch (e: GetCredentialCancellationException) {
        val reason = sanitizeErrorDetail(e.message.orEmpty())
        val message = if (reason.isNotBlank()) {
            "Google Sign-In cancelled: $reason [GetCredentialCancellationException]"
        } else {
            "Google Sign-In was cancelled. [GetCredentialCancellationException]"
        }
        AuthFlowResult.Cancelled(message)
    } catch (e: TimeoutCancellationException) {
        AuthFlowResult.Error(formatAuthErrorMessage(e))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AuthFlowResult.Error(formatAuthErrorMessage(e))
    }
}

fun cancelPendingAutoSignIn() {
    activeAutoSignInJob?.cancel()
    activeAutoSignInJob = null
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    if (!isValidWebClientId(clientId)) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    cancelPendingAutoSignIn()
    activeAutoSignInJob = scope.launch {
        try {
            val result = executeGoogleSignIn(
                fetchCredential = { credentialManager.getCredential(activity, request).credential },
                parseIdToken = { cred -> GoogleIdTokenCredential.createFrom(cred.data).idToken },
                exchangeFirebaseToken = { token ->
                    val authResult = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                    (authResult.user ?: Firebase.auth.currentUser) != null
                },
                pickerTimeoutMs = 15_000L,
                exchangeTimeoutMs = FIREBASE_EXCHANGE_TIMEOUT_MS,
            )
            when (result) {
                is AuthFlowResult.Success -> onAuthSuccess()
                is AuthFlowResult.Cancelled, is AuthFlowResult.Error -> onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } finally {
            activeAutoSignInJob = null
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
    onStageChanged: (String) -> Unit = {},
    onAuthCancelledMessage: ((String) -> Unit)? = null,
    onAuthSuccessUser: ((FirebaseUser) -> Unit)? = null,
) {
    // Prevent a lingering silent auto-sign-in call from colliding with interactive Credential Manager UI.
    cancelPendingAutoSignIn()

    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
        return
    }
    if (!isValidWebClientId(clientId)) {
        onAuthError("Google Sign-In configuration invalid: Web Client ID is missing or malformed.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        var settled = false
        var authenticatedUser: FirebaseUser? = null
        try {
            val result = executeGoogleSignIn(
                fetchCredential = { credentialManager.getCredential(activity, request).credential },
                parseIdToken = { cred -> GoogleIdTokenCredential.createFrom(cred.data).idToken },
                exchangeFirebaseToken = { token ->
                    val authResult = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                    val user: FirebaseUser? = authResult.user ?: Firebase.auth.currentUser
                    authenticatedUser = user
                    user != null
                },
                onStageChanged = onStageChanged,
            )
            settled = true
            when (result) {
                is AuthFlowResult.Success -> {
                    val user = authenticatedUser ?: Firebase.auth.currentUser
                    if (user != null && onAuthSuccessUser != null) {
                        onAuthSuccessUser(user)
                    } else {
                        onAuthSuccess()
                    }
                }
                is AuthFlowResult.Cancelled -> {
                    Log.w("Auth", "Google Sign-In flow cancelled: ${result.message}")
                    if (onAuthCancelledMessage != null) {
                        onAuthCancelledMessage(result.message)
                    } else {
                        onAuthCancelled()
                    }
                }
                is AuthFlowResult.Error -> {
                    Log.e("Auth", "Google Sign-In error: ${result.message}")
                    onAuthError(result.message)
                }
            }
        } catch (e: CancellationException) {
            // Outer UI scope cancelled (e.g., rotation/unmount); never leave spinner stuck if still observed.
            if (!settled) {
                if (onAuthCancelledMessage != null) {
                    onAuthCancelledMessage("Google Sign-In interrupted before completion. Please try again.")
                } else {
                    onAuthCancelled()
                }
            }
            throw e
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {},
) {
    cancelPendingAutoSignIn()
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

suspend fun refreshEmailVerificationStatus(): Result<Boolean> = runCatching {
    val user = Firebase.auth.currentUser
        ?: throw IllegalStateException("No signed-in user session.")
    user.reload().await()
    user.isEmailVerified
}

suspend fun sendFirebaseEmailVerification(): Result<String> = runCatching {
    val user = Firebase.auth.currentUser
        ?: throw IllegalStateException("Sign in first to check email verification.")
    user.reload().await()
    if (user.isEmailVerified) {
        "Email is already verified (${user.email.orEmpty()})."
    } else {
        user.sendEmailVerification().await()
        "Verification email sent to ${user.email.orEmpty()}. Tap Refresh Status after verifying."
    }
}
