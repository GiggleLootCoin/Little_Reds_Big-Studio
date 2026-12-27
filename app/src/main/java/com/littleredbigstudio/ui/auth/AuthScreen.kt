package com.littleredbigstudio.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.littleredbigstudio.ui.CloudSyncState
import com.littleredbigstudio.ui.StudioUiState
import com.littleredbigstudio.ui.StudioViewModel
import com.littleredbigstudio.ui.components.GlassCard
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.components.StudioLogoImage
import com.littleredbigstudio.ui.components.StudioNote
import com.littleredbigstudio.ui.components.StudioPrimaryButton
import com.littleredbigstudio.ui.components.StudioReadout
import com.littleredbigstudio.ui.theme.CrimsonBorder
import com.littleredbigstudio.ui.theme.CrimsonPrimary
import kotlinx.coroutines.launch

private enum class AuthMode { SIGN_IN, SIGN_UP, RESET }

@Composable
fun AuthScreen(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showSupabaseForm by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(AuthMode.SIGN_IN) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    val signedInWithFirebase = !uiState.firebaseUid.isNullOrBlank()
    val syncLabel = when (val s = uiState.cloudSyncState) {
        CloudSyncState.SignedOut -> "Not signed in"
        CloudSyncState.Syncing -> "Syncing…"
        is CloudSyncState.Synced -> s.lastMessage
        is CloudSyncState.Error -> "Error: ${s.message}"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 440.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, CrimsonPrimary.copy(alpha = 0.3f)),
            ) {
                Box(modifier = Modifier.padding(16.dp)) {
                    StudioLogoImage(compact = false)
                }
            }

            GlassCard {
                Text(
                    text = if (signedInWithFirebase) "Cloud Sync Connected" else "Sign in to Little Red's Studio",
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (signedInWithFirebase) {
                        "Your projects, creator profile, and Official Station releases sync securely to your private cloud account."
                    } else {
                        "Sign in with Google to back up and sync your studio projects across devices with Firebase Firestore."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))

                if (signedInWithFirebase) {
                    StudioReadout(
                        label = "Google account",
                        value = uiState.firebaseEmail ?: uiState.firebaseDisplayName ?: "Signed in",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    StudioReadout(
                        label = "Firestore cloud sync",
                        value = syncLabel,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    StudioPrimaryButton(
                        text = "Sync Active Project Now",
                        onClick = viewModel::syncActiveProjectToCloud,
                        modifier = Modifier.fillMaxWidth().testTag("auth_sync_now_button"),
                    )
                    Spacer(Modifier.height(8.dp))
                    StudioGhostButton(
                        text = "Sign Out",
                        onClick = {
                            scope.launch {
                                viewModel.stopCloudSyncListeners()
                                signOutGoogle(credentialManager)
                                viewModel.signOut()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("auth_sign_out_button"),
                    )
                } else {
                    GoogleSignInButton(
                        busy = uiState.authBusy,
                        enabled = isGoogleSignInConfigured(context),
                        onClick = {
                            scope.launch {
                                viewModel.setAuthBusy(true, null)
                                val res = signInWithGoogleCredentialManager(context, credentialManager)
                                res.onSuccess { user ->
                                    viewModel.bindFirebaseUser(user.uid, user.email, user.displayName)
                                    viewModel.setAuthBusy(false, "Signed in with Google as ${user.email ?: user.displayName ?: "creator"}.")
                                }.onFailure { err ->
                                    viewModel.setAuthBusy(false, err.message ?: "Google sign-in failed.")
                                }
                            }
                        },
                    )
                    if (!isGoogleSignInConfigured(context)) {
                        Spacer(Modifier.height(8.dp))
                        StudioNote("Google Sign-In client ID is missing from generated resources. Local Studio features still work offline.")
                    }
                }

                if (!uiState.authFeedback.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    StudioNote(uiState.authFeedback.orEmpty())
                }

                // Keep optional legacy Supabase sign-in tucked away only when explicitly configured
                if (!signedInWithFirebase && viewModel.isSupabaseConfigured) {
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = CrimsonBorder)
                    TextButton(
                        onClick = { showSupabaseForm = !showSupabaseForm },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (showSupabaseForm) "Hide optional Supabase account" else "Use optional Supabase email account",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (showSupabaseForm) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (mode == AuthMode.SIGN_UP) {
                                OutlinedTextField(
                                    value = name,
                                    onValueChange = { name = it },
                                    label = { Text("Display name") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = CrimsonPrimary,
                                        unfocusedBorderColor = CrimsonBorder,
                                    ),
                                    modifier = Modifier.fillMaxWidth().testTag("auth_name_input"),
                                )
                            }
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("Email") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CrimsonPrimary,
                                    unfocusedBorderColor = CrimsonBorder,
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("auth_email_input"),
                            )
                            if (mode != AuthMode.RESET) {
                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text("Password (8+ chars)") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = CrimsonPrimary,
                                        unfocusedBorderColor = CrimsonBorder,
                                    ),
                                    modifier = Modifier.fillMaxWidth().testTag("auth_password_input"),
                                )
                            }
                            StudioPrimaryButton(
                                text = when {
                                    uiState.authBusy -> "Working…"
                                    mode == AuthMode.SIGN_UP -> "Create Supabase Account"
                                    mode == AuthMode.SIGN_IN -> "Sign In with Supabase"
                                    else -> "Send Reset Email"
                                },
                                enabled = !uiState.authBusy,
                                onClick = {
                                    when (mode) {
                                        AuthMode.SIGN_UP -> viewModel.signUp(email, password, name, onBack)
                                        AuthMode.SIGN_IN -> viewModel.signIn(email, password, onBack)
                                        AuthMode.RESET -> viewModel.sendPasswordReset(email)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("auth_submit_button"),
                            )
                            TextButton(
                                onClick = {
                                    mode = if (mode == AuthMode.SIGN_UP) AuthMode.SIGN_IN else AuthMode.SIGN_UP
                                    viewModel.clearAuthFeedback()
                                },
                            ) {
                                Text(
                                    if (mode == AuthMode.SIGN_UP) "Already have an account? Sign in"
                                    else "Need an account? Create one",
                                    color = CrimsonPrimary,
                                )
                            }
                        }
                    }
                }
            }

            TextButton(onClick = onBack, modifier = Modifier.testTag("auth_back_button")) {
                Text("Back to the studio", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
