package com.littleredbigstudio.ui.artists

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.littleredbigstudio.R
import com.littleredbigstudio.ui.CloudSyncState
import com.littleredbigstudio.ui.StudioUiState
import com.littleredbigstudio.ui.StudioViewModel
import com.littleredbigstudio.ui.auth.signOutGoogle
import kotlinx.coroutines.launch
import com.littleredbigstudio.ui.components.CollapsibleStudioPanel
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.components.StudioNote
import com.littleredbigstudio.ui.components.StudioPrimaryButton
import com.littleredbigstudio.ui.components.StudioReadout
import com.littleredbigstudio.ui.theme.CrimsonBackground
import com.littleredbigstudio.ui.theme.CrimsonBorder
import com.littleredbigstudio.ui.theme.CrimsonGold
import com.littleredbigstudio.ui.theme.CrimsonPrimary

@Composable
fun ArtistsScreen(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    onOpenAuth: () -> Unit,
    onOpenStation: (String) -> Unit,
    onOpenOwnerDashboard: () -> Unit,
    onOpenVault: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val profile = uiState.studio.profile

    var projectsExpanded by remember { mutableStateOf(true) }
    var profileExpanded by remember { mutableStateOf(false) }
    var stationExpanded by remember { mutableStateOf(true) }
    var accessExpanded by remember { mutableStateOf(false) }

    var newProjectName by remember { mutableStateOf("") }
    var renameInput by remember { mutableStateOf("") }

    var displayName by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var handle by remember(profile.handle) { mutableStateOf(profile.handle) }
    var stationName by remember(profile.stationName) { mutableStateOf(profile.stationName) }
    var bio by remember(profile.bio) { mutableStateOf(profile.bio) }
    var website by remember(profile.websiteUrl) { mutableStateOf(profile.websiteUrl) }
    var savedBanner by remember { mutableStateOf(false) }

    var releaseKind by remember { mutableStateOf("music") }
    var kindMenuOpen by remember { mutableStateOf(false) }
    var releaseTitle by remember { mutableStateOf("") }
    var releaseUrl by remember { mutableStateOf("") }
    var releaseDesc by remember { mutableStateOf("") }

    val kinds = listOf("music", "video", "artwork", "beat", "other")

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = viewModel.exportActiveProjectJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                if (!raw.isNullOrBlank()) viewModel.importProjectBackupJson(raw)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Big Smile Culture Fireside Listening Loft
            item(key = "listening_loft") {
                ListeningLoftCard(
                    trackTitle = uiState.studio.title.ifBlank { "Active Session" },
                    stationHandle = profile.handle.ifBlank { "studio_creator" },
                    reactions = uiState.studio.waveformReactions,
                    onAddReaction = viewModel::addWaveformReaction,
                    onRemoveReaction = viewModel::removeWaveformReaction,
                    onShareInvite = {
                        val title = uiState.studio.title.ifBlank { "my new track" }
                        viewModel.shareText(
                            "Listening Loft Invite — $title",
                            "Join my Listening Loft for \"$title\" on ${profile.stationName.ifBlank { "My Official Station" }} (@${profile.handle.ifBlank { "studio_creator" }}).",
                        )
                    },
                )
            }

            // Release Vault shortcut card
            item(key = "release_vault_shortcut") {
                StudioPrimaryButton(
                    text = "Open Release Vault (SHA-256 & Split PDF)",
                    icon = Icons.Filled.Shield,
                    onClick = onOpenVault,
                    modifier = Modifier.fillMaxWidth().testTag("artists_open_vault_button"),
                )
            }

            // Unified Project Manager
            item(key = "projects_panel") {
                CollapsibleStudioPanel(
                    eyebrow = "Unified Studio Projects",
                    title = "Project Manager (${uiState.studio.projects.size})",
                    icon = Icons.Filled.Folder,
                    expanded = projectsExpanded,
                    onToggle = { projectsExpanded = !projectsExpanded },
                ) {
                    Text(
                        text = "Every project keeps its own lyrics, audio references, mix edits, storyboard, YouTube kit, and artifacts cleanly isolated.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newProjectName,
                            onValueChange = { newProjectName = it },
                            label = { Text("New project name") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                            modifier = Modifier.weight(1f).testTag("new_project_name_input"),
                        )
                        StudioPrimaryButton(
                            text = "Create",
                            icon = Icons.Filled.Add,
                            onClick = {
                                viewModel.createProject(newProjectName)
                                newProjectName = ""
                            },
                            modifier = Modifier.testTag("create_project_button"),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = renameInput,
                            onValueChange = { renameInput = it },
                            label = { Text("Rename active project") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                            modifier = Modifier.weight(1f),
                        )
                        StudioGhostButton(
                            text = "Rename",
                            enabled = renameInput.isNotBlank(),
                            onClick = {
                                viewModel.renameActiveProject(renameInput)
                                renameInput = ""
                            },
                        )
                    }
                    uiState.studio.projects.forEach { proj ->
                        val active = proj.id == uiState.studio.activeProjectId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) CrimsonPrimary.copy(alpha = 0.16f) else CrimsonBackground.copy(alpha = 0.65f))
                                .border(1.dp, if (active) CrimsonPrimary else CrimsonBorder, RoundedCornerShape(12.dp))
                                .clickable { viewModel.switchProject(proj.id) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    proj.name + if (active) " (Active)" else "",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (active) CrimsonGold else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${proj.artifacts.size} artifact(s) · ${proj.aspectRatio} · ${if (proj.lyrics.isNotBlank()) "Lyrics ready" else "No lyrics"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (uiState.studio.projects.size > 1) {
                                IconButton(onClick = { viewModel.deleteProject(proj.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete project", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioGhostButton(
                            text = "Export Backup",
                            icon = Icons.Filled.Download,
                            onClick = {
                                exportBackupLauncher.launch("studio-project-backup.json")
                            },
                            modifier = Modifier.weight(1f).testTag("export_project_backup_button"),
                        )
                        StudioGhostButton(
                            text = "Restore Backup",
                            icon = Icons.Filled.Upload,
                            onClick = {
                                importBackupLauncher.launch(arrayOf("application/json", "text/plain"))
                            },
                            modifier = Modifier.weight(1f).testTag("import_project_backup_button"),
                        )
                    }
                    if (!uiState.projectFeedback.isNullOrBlank()) {
                        StudioNote(uiState.projectFeedback.orEmpty())
                    }
                }
            }

            item(key = "profile_panel") {
                CollapsibleStudioPanel(
                    eyebrow = "Creator Identity",
                    title = "Creator Profile",
                    icon = Icons.Filled.AccountCircle,
                    expanded = profileExpanded,
                    onToggle = { profileExpanded = !profileExpanded },
                ) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it; savedBanner = false },
                        label = { Text("Display name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                        modifier = Modifier.fillMaxWidth().testTag("profile_display_name_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = handle,
                            onValueChange = { handle = it.replace(Regex("[^a-zA-Z0-9_-]"), ""); savedBanner = false },
                            label = { Text("Station handle") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                            modifier = Modifier.weight(1f).testTag("profile_handle_input"),
                        )
                        OutlinedTextField(
                            value = website,
                            onValueChange = { website = it; savedBanner = false },
                            label = { Text("Channel / Website URL") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = stationName,
                        onValueChange = { stationName = it; savedBanner = false },
                        label = { Text("Station name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it; savedBanner = false },
                        label = { Text("Bio") },
                        minLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    StudioPrimaryButton(
                        text = if (savedBanner) "Profile Saved" else "Save Profile & Station",
                        onClick = {
                            viewModel.updateProfile(displayName, handle, stationName, bio, website)
                            savedBanner = true
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_profile_button"),
                    )
                    StudioGhostButton(
                        text = "Visit Founder YouTube (Little Red Big Smile)",
                        icon = Icons.Filled.PlayCircle,
                        onClick = viewModel::openRedYouTubeChannel,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "station_panel") {
                CollapsibleStudioPanel(
                    eyebrow = "Creator Channel",
                    title = "Official Station",
                    icon = Icons.Filled.Radio,
                    expanded = stationExpanded,
                    onToggle = { stationExpanded = !stationExpanded },
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StudioReadout("Public route", "/station/${profile.handle.ifBlank { "creator" }}", modifier = Modifier.weight(1f))
                        StudioGhostButton(
                            text = "Preview",
                            icon = Icons.Filled.Visibility,
                            onClick = { onOpenStation(profile.handle.ifBlank { "littleredbigsmile" }) },
                            modifier = Modifier.testTag("preview_station_button"),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Box {
                            Surface(
                                modifier = Modifier.clickable { kindMenuOpen = true }.height(56.dp),
                                shape = RoundedCornerShape(10.dp),
                                color = CrimsonBackground.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, CrimsonBorder),
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                    Text(releaseKind.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            DropdownMenu(expanded = kindMenuOpen, onDismissRequest = { kindMenuOpen = false }) {
                                kinds.forEach { k ->
                                    DropdownMenuItem(text = { Text(k.replaceFirstChar { it.uppercase() }) }, onClick = { releaseKind = k; kindMenuOpen = false })
                                }
                            }
                        }
                        OutlinedTextField(
                            value = releaseTitle,
                            onValueChange = { releaseTitle = it },
                            label = { Text("Release title") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                            modifier = Modifier.weight(1f).testTag("station_release_title_input"),
                        )
                    }
                    OutlinedTextField(
                        value = releaseUrl,
                        onValueChange = { releaseUrl = it },
                        label = { Text("Artifact URL (https://...)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                        modifier = Modifier.fillMaxWidth().testTag("station_release_url_input"),
                    )
                    OutlinedTextField(
                        value = releaseDesc,
                        onValueChange = { releaseDesc = it },
                        label = { Text("Short description (optional)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!uiState.stationError.isNullOrBlank()) {
                        StudioNote(uiState.stationError.orEmpty())
                    }
                    StudioPrimaryButton(
                        text = "Publish to Official Station",
                        icon = Icons.Filled.Radio,
                        onClick = {
                            viewModel.publishStationItem(releaseKind, releaseTitle, releaseUrl, releaseDesc)
                            if (releaseTitle.isNotBlank() && (releaseUrl.startsWith("https://") || releaseUrl.startsWith("http://") || releaseUrl.startsWith("content://"))) {
                                releaseTitle = ""
                                releaseUrl = ""
                                releaseDesc = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("publish_station_button"),
                    )
                    uiState.studio.stationItems.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CrimsonBackground.copy(alpha = 0.6f))
                                .border(1.dp, CrimsonBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${item.kind} · ${item.visibility}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { viewModel.openExternalUrl(item.assetUrl) }) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = stringResource(R.string.cd_open_external), tint = CrimsonPrimary)
                            }
                            IconButton(onClick = { viewModel.deleteStationItem(item.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.cd_delete_item), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            item(key = "access_panel") {
                CollapsibleStudioPanel(
                    eyebrow = "Security & Admin",
                    title = "Account, Privacy & Owner Mode",
                    icon = Icons.Filled.Group,
                    expanded = accessExpanded,
                    onToggle = { accessExpanded = !accessExpanded },
                ) {
                    val firebaseSignedIn = !uiState.firebaseUid.isNullOrBlank()
                    val cloudStatusText = when (val cs = uiState.cloudSyncState) {
                        CloudSyncState.SignedOut -> "Local-first"
                        CloudSyncState.Syncing -> "Syncing…"
                        is CloudSyncState.Synced -> "${cs.projectCount} proj · ${cs.stationItemCount} rel"
                        is CloudSyncState.Error -> "Sync error"
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioReadout(
                            "Account",
                            if (firebaseSignedIn) uiState.firebaseEmail ?: "Google user"
                            else if (uiState.studio.entitlement.signedIn) uiState.studio.entitlement.email ?: "Signed in"
                            else "Local-first",
                            modifier = Modifier.weight(1f),
                        )
                        StudioReadout("Firestore sync", cloudStatusText, modifier = Modifier.weight(1f))
                    }
                    val syncErr = (uiState.cloudSyncState as? CloudSyncState.Error)?.message
                    if (!syncErr.isNullOrBlank()) {
                        StudioNote(syncErr)
                    }
                    if (firebaseSignedIn) {
                        StudioPrimaryButton(
                            text = "Sync Active Project to Cloud",
                            onClick = viewModel::syncActiveProjectToCloud,
                            modifier = Modifier.fillMaxWidth().testTag("artists_sync_now_button"),
                        )
                    }
                    StudioGhostButton(
                        text = "Open Owner Health & AI Brain Controls",
                        icon = Icons.Filled.Shield,
                        onClick = onOpenOwnerDashboard,
                        modifier = Modifier.fillMaxWidth().testTag("artists_owner_dashboard_button"),
                    )
                    Spacer(Modifier.height(4.dp))
                    if (firebaseSignedIn || uiState.studio.entitlement.signedIn) {
                        StudioGhostButton(
                            text = "Sign out",
                            onClick = {
                                scope.launch {
                                    viewModel.stopCloudSyncListeners()
                                    if (firebaseSignedIn) signOutGoogle(credentialManager)
                                    viewModel.signOut()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("sign_out_button"),
                        )
                    } else {
                        StudioPrimaryButton(
                            text = "Sign in with Google",
                            onClick = onOpenAuth,
                            modifier = Modifier.fillMaxWidth().testTag("open_auth_button"),
                        )
                    }
                }
            }
        }
    }
}
