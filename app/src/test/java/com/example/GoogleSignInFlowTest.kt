package com.example

import android.os.Bundle
import androidx.credentials.CustomCredential
import androidx.credentials.PasswordCredential
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import com.example.auth.AuthFlowResult
import com.example.auth.executeGoogleSignIn
import com.example.auth.formatAuthErrorMessage
import com.example.auth.isValidWebClientId
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GoogleSignInFlowTest {

    private fun googleCustomCredential(): CustomCredential =
        CustomCredential(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())

    @Test
    fun webClientIdValidationRejectsBlankAndWrongFormat() {
        assertFalse(isValidWebClientId(null))
        assertFalse(isValidWebClientId(""))
        assertFalse(isValidWebClientId("   "))
        assertFalse(isValidWebClientId("not-a-google-client-id"))
        assertTrue(isValidWebClientId("475916578560-example.apps.googleusercontent.com"))
    }

    @Test
    fun successfulLoginExchangesTokenAndReturnsSuccess() = runTest {
        val stages = mutableListOf<String>()
        var exchangedToken: String? = null

        val result = executeGoogleSignIn(
            fetchCredential = { googleCustomCredential() },
            parseIdToken = { "valid-id-token-123" },
            exchangeFirebaseToken = { token ->
                exchangedToken = token
                true
            },
            onStageChanged = { stages.add(it) },
        )

        assertEquals(AuthFlowResult.Success, result)
        assertEquals("valid-id-token-123", exchangedToken)
        assertTrue(stages.size >= 2)
    }

    @Test
    fun cancelledLoginReturnsCancelledInsteadOfHanging() = runTest {
        val result = executeGoogleSignIn(
            fetchCredential = { throw GetCredentialCancellationException("User dismissed") },
            parseIdToken = { "unused" },
            exchangeFirebaseToken = { true },
        )

        assertTrue(result is AuthFlowResult.Cancelled)
        val msg = (result as AuthFlowResult.Cancelled).message
        assertTrue(msg.contains("User dismissed"))
        assertTrue(msg.contains("GetCredentialCancellationException"))
    }

    @Test
    fun failedLoginReturnsClearErrorForNoAccountAndDeveloperError() = runTest {
        val noAccount = executeGoogleSignIn(
            fetchCredential = { throw NoCredentialException("No credentials available") },
            parseIdToken = { "unused" },
            exchangeFirebaseToken = { true },
        )
        assertTrue(noAccount is AuthFlowResult.Error)
        assertTrue((noAccount as AuthFlowResult.Error).message.contains("No Google account"))
        assertTrue(noAccount.message.contains("NoCredentialException"))

        val devError = executeGoogleSignIn(
            fetchCredential = { throw GetCredentialUnknownException("[28444] Developer console is not set up correctly.") },
            parseIdToken = { "unused" },
            exchangeFirebaseToken = { true },
        )
        assertTrue(devError is AuthFlowResult.Error)
        assertTrue((devError as AuthFlowResult.Error).message.contains("SHA-1/SHA-256"))
        assertTrue(devError.message.contains("28444"))
    }

    @Test
    fun unexpectedCredentialAndBlankTokenAndNullFirebaseUserReturnError() = runTest {
        val wrongType = executeGoogleSignIn(
            fetchCredential = { PasswordCredential("user", "pass") },
            parseIdToken = { "unused" },
            exchangeFirebaseToken = { true },
        )
        assertTrue(wrongType is AuthFlowResult.Error)
        assertTrue((wrongType as AuthFlowResult.Error).message.contains("Unexpected credential type"))

        val blankToken = executeGoogleSignIn(
            fetchCredential = { googleCustomCredential() },
            parseIdToken = { "   " },
            exchangeFirebaseToken = { true },
        )
        assertTrue(blankToken is AuthFlowResult.Error)
        assertTrue((blankToken as AuthFlowResult.Error).message.contains("valid sign-in token"))

        val nullUser = executeGoogleSignIn(
            fetchCredential = { googleCustomCredential() },
            parseIdToken = { "token-abc" },
            exchangeFirebaseToken = { false },
        )
        assertTrue(nullUser is AuthFlowResult.Error)
        assertTrue((nullUser as AuthFlowResult.Error).message.contains("user session"))
    }

    @Test
    fun tokenParsingAndFirebaseErrorsAndTimeoutStopSpinnerWithActionableMessage() = runTest {
        val parseError = executeGoogleSignIn(
            fetchCredential = { googleCustomCredential() },
            parseIdToken = { throw GoogleIdTokenParsingException(RuntimeException("malformed")) },
            exchangeFirebaseToken = { true },
        )
        assertTrue(parseError is AuthFlowResult.Error)
        assertTrue((parseError as AuthFlowResult.Error).message.contains("Failed to read Google account token"))

        val timedOut = executeGoogleSignIn(
            fetchCredential = { googleCustomCredential() },
            parseIdToken = { "token-abc" },
            exchangeFirebaseToken = {
                delay(500L)
                true
            },
            exchangeTimeoutMs = 50L,
        )
        assertTrue(timedOut is AuthFlowResult.Error)
        assertTrue((timedOut as AuthFlowResult.Error).message.contains("timed out"))

        val disabledProviderMsg = formatAuthErrorMessage(
            FirebaseAuthException("ERROR_OPERATION_NOT_ALLOWED", "disabled"),
        )
        assertTrue(disabledProviderMsg.contains("disabled in Firebase Console"))

        val networkMsg = formatAuthErrorMessage(
            FirebaseNetworkException("offline"),
        )
        assertTrue(networkMsg.contains("Network error"))

        val nestedCauseMsg = formatAuthErrorMessage(
            GetCredentialUnknownException(null),
        )
        assertTrue(nestedCauseMsg.contains("GetCredentialUnknownException"))
        val withCause = RuntimeException("", IllegalStateException("DEVELOPER_ERROR_10"))
        assertTrue(formatAuthErrorMessage(withCause).contains("DEVELOPER_ERROR_10"))
        assertTrue(formatAuthErrorMessage(withCause).contains("IllegalStateException"))
    }
}
