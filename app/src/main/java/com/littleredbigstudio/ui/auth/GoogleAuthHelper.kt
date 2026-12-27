package com.littleredbigstudio.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.littleredbigstudio.R
import com.littleredbigstudio.ui.theme.CrimsonBorder
import com.littleredbigstudio.ui.theme.CrimsonGold
import com.littleredbigstudio.ui.theme.CrimsonPrimary
import com.littleredbigstudio.ui.theme.CrimsonSurface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "GoogleAuthHelper"

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun isGoogleSignInConfigured(context: Context): Boolean = runCatching {
    context.getString(R.string.default_web_client_id).isNotBlank()
}.getOrDefault(false)

/**
 * Interactive Google Sign-In flow via Jetpack Credential Manager + Firebase Auth.
 * Resolves the Web Client ID exclusively from generated R.string.default_web_client_id.
 */
suspend fun signInWithGoogleCredentialManager(
    context: Context,
    credentialManager: CredentialManager,
): Result<FirebaseUser> {
    val activity = context.findActivity()
        ?: return Result.failure(IllegalStateException("Open the app screen to sign in with Google."))

    val webClientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrNull()
    if (webClientId.isNullOrBlank()) {
        return Result.failure(IllegalStateException("Google Sign-In client ID is not configured."))
    }

    return try {
        val option = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()

        val result = credentialManager.getCredential(
            request = request,
            context = activity,
        )
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            val authResult = FirebaseAuth.getInstance().signInWithCredential(firebaseCred).await()
            val user = authResult.user
                ?: return Result.failure(IllegalStateException("Google sign-in returned no user."))
            Result.success(user)
        } else {
            Result.failure(IllegalStateException("Unsupported credential type returned."))
        }
    } catch (_: GetCredentialCancellationException) {
        Result.failure(IllegalStateException("Google sign-in canceled."))
    } catch (e: GoogleIdTokenParsingException) {
        Log.e(AUTH_TAG, "Failed to parse Google ID token", e)
        Result.failure(IllegalStateException("Could not read Google account token. Please try again."))
    } catch (e: GetCredentialException) {
        Log.e(AUTH_TAG, "Credential Manager sign-in failed", e)
        Result.failure(IllegalStateException(e.errorMessage?.toString() ?: "Google sign-in unavailable on this device."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Firebase Google sign-in failed", e)
        Result.failure(e)
    }
}

/**
 * Safely clears Credential Manager state and signs out of Firebase Auth inside NonCancellable
 * so listeners and teardown do not race into PERMISSION_DENIED errors.
 */
suspend fun signOutGoogle(credentialManager: CredentialManager, onBeforeAuthSignOut: suspend () -> Unit = {}) {
    withContext(NonCancellable) {
        runCatching { onBeforeAuthSignOut() }
        runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
        runCatching { FirebaseAuth.getInstance().signOut() }
    }
}

@Composable
fun GoogleSignInButton(
    busy: Boolean,
    enabled: Boolean = true,
    label: String = "Continue with Google",
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled && !busy,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (busy) CrimsonBorder else CrimsonGold.copy(alpha = 0.7f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = CrimsonSurface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag("google_sign_in_button"),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 4.dp),
        ) {
            if (busy) {
                CircularProgressIndicator(
                    color = CrimsonPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.AccountCircle,
                    contentDescription = "Google account",
                    tint = CrimsonGold,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = if (busy) "Signing in with Google…" else label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
