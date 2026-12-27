package com.littleredbigstudio.ui.voice

import android.Manifest
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.ModelTraining
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.littleredbigstudio.audio.StudioAudioEngine
import com.littleredbigstudio.model.UserVoiceProfile
import com.littleredbigstudio.model.VoiceSampleKind
import com.littleredbigstudio.ui.StudioUiState
import com.littleredbigstudio.ui.StudioViewModel
import com.littleredbigstudio.ui.components.AudioPlaybackCard
import com.littleredbigstudio.ui.components.GlassCard
import com.littleredbigstudio.ui.components.StudioChip
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.components.StudioNote
import com.littleredbigstudio.ui.components.StudioPrimaryButton
import com.littleredbigstudio.ui.components.StudioReadout
import com.littleredbigstudio.ui.theme.CrimsonBackground
import com.littleredbigstudio.ui.theme.CrimsonBorder
import com.littleredbigstudio.ui.theme.CrimsonDestructive
import com.littleredbigstudio.ui.theme.CrimsonGold
import com.littleredbigstudio.ui.theme.CrimsonPrimary
import com.littleredbigstudio.ui.theme.CrimsonSecondary
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceLibraryScreen(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scopeId = uiState.firebaseUid ?: "local-device"
    val profiles = remember(uiState.studio.userVoiceProfiles, scopeId) {
        uiState.studio.userVoiceProfiles.filter { it.ownerUid == scopeId }
    }

    var newProfileName by remember { mutableStateOf("") }
    var newSampleKind by remember { mutableStateOf(VoiceSampleKind.SINGING) }
    var targetProfileForUpload by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<UserVoiceProfile?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    val samplePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.addVoiceSampleToProfile(targetProfileForUpload, uri, newSampleKind)
        }
        targetProfileForUpload = null
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startMicRecording()
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = CrimsonBackground,
            title = { Text("Rename Voice Profile") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    label = { Text("Profile name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameVoiceProfile(target.id, renameDraft)
                        renameTarget = null
                    },
                ) { Text("Save", color = CrimsonGold) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            },
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "vl_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("voice_library_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = CrimsonPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("PRIVATE USER ISOLATION", style = MaterialTheme.typography.labelMedium, color = CrimsonGold)
                        Text("Voice-Model Library", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                    StudioChip("${profiles.size} Profiles", highlighted = profiles.isNotEmpty())
                }
            }

            item(key = "vl_create") {
                GlassCard(borderColor = CrimsonPrimary.copy(alpha = 0.45f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = CrimsonGold)
                        Text("Create Private Voice Profile", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Your recordings and trained weights stay private to your account/device ($scopeId). No public sharing or cross-user downloads.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newProfileName,
                        onValueChange = { newProfileName = it },
                        label = { Text("Voice profile name") },
                        placeholder = { Text("e.g. Warm Belt Vocal, Midnight Rap") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                        modifier = Modifier.fillMaxWidth().testTag("new_voice_profile_input"),
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        VoiceSampleKind.entries.forEach { k ->
                            val sel = newSampleKind == k
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) CrimsonPrimary.copy(alpha = 0.25f) else CrimsonBackground,
                                border = BorderStroke(1.dp, if (sel) CrimsonGold else CrimsonBorder),
                                modifier = Modifier.clickable { newSampleKind = k },
                            ) {
                                Text(k.label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    StudioPrimaryButton(
                        text = "Create Voice Profile",
                        icon = Icons.Filled.AddCircle,
                        onClick = {
                            viewModel.createVoiceProfile(newProfileName, newSampleKind)
                            newProfileName = ""
                        },
                        modifier = Modifier.fillMaxWidth().testTag("create_voice_profile_button"),
                    )
                }
            }

            if (profiles.isEmpty()) {
                item(key = "vl_empty") {
                    GlassCard {
                        StudioNote("No voice profiles yet for this account. Create one above, then record speaking, singing, humming, rapping, or beatboxing samples.")
                    }
                }
            }

            items(profiles, key = { it.id }) { prof ->
                val isActive = uiState.studio.activeVoiceProfileId == prof.id
                GlassCard(borderColor = if (isActive) CrimsonGold else CrimsonBorder) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = prof.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isActive) CrimsonGold else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${prof.sampleKind.label} · ${prof.status.replace('_', ' ')} · ${prof.recordingPaths.size} sample(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = CrimsonPrimary,
                            )
                        }
                        IconButton(
                            onClick = {
                                renameDraft = prof.name
                                renameTarget = prof
                            },
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "Rename", tint = CrimsonGold)
                        }
                        IconButton(onClick = { viewModel.deleteVoiceProfile(prof.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete profile", tint = CrimsonDestructive)
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    if (prof.diagnostics.verdict != "UNANALYZED") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StudioReadout("Quality", prof.diagnostics.verdict.replace('_', ' '), modifier = Modifier.weight(1f))
                            StudioReadout("SNR", "${"%.1f".format(prof.diagnostics.snrDb)} dB", modifier = Modifier.weight(1f))
                            StudioReadout("Duration", "${"%.1f".format(prof.diagnostics.durationSec)}s", modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                        StudioNote(prof.diagnostics.summary)
                        Spacer(Modifier.height(8.dp))
                    }

                    val latestSample = prof.recordingPaths.lastOrNull()?.let(::File)?.takeIf { it.exists() }
                    if (latestSample != null) {
                        AudioPlaybackCard(
                            title = "Latest Sample (${prof.sampleKind.label})",
                            uriString = Uri.fromFile(latestSample).toString(),
                        )
                        Spacer(Modifier.height(8.dp))
                    }

                    if (uiState.recordingActive) {
                        LinearProgressIndicator(
                            progress = { uiState.micAmplitude.coerceIn(0.05f, 1f) },
                            color = CrimsonGold,
                            trackColor = CrimsonSecondary,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        )
                        Spacer(Modifier.height(8.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioGhostButton(
                            text = if (uiState.recordingActive) "Stop & Save" else "Record Sample",
                            icon = if (uiState.recordingActive) Icons.Filled.Stop else Icons.Filled.Mic,
                            onClick = {
                                if (uiState.recordingActive) {
                                    viewModel.stopMicRecordingAndSave(prof.id, newSampleKind, asSessionOverdub = false)
                                } else if (StudioAudioEngine.hasRecordAudioPermission(context)) {
                                    viewModel.startMicRecording()
                                } else {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        StudioGhostButton(
                            text = "Upload Sample",
                            icon = Icons.Filled.Upload,
                            onClick = {
                                targetProfileForUpload = prof.id
                                samplePicker.launch(arrayOf("audio/*"))
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioPrimaryButton(
                            text = if (isActive) "Active Voice" else "Use This Voice",
                            icon = Icons.Filled.CheckCircle,
                            onClick = { viewModel.selectActiveVoiceProfile(prof.id) },
                            modifier = Modifier.weight(1f),
                        )
                        StudioGhostButton(
                            text = if (prof.status == "TRAINING") "Training…" else "Train Model",
                            icon = Icons.Filled.ModelTraining,
                            enabled = prof.recordingPaths.isNotEmpty() && prof.status != "TRAINING",
                            onClick = { viewModel.triggerProfileTrainingJob(prof.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
