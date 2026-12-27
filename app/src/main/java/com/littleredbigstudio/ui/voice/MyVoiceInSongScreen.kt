package com.littleredbigstudio.ui.voice

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import com.littleredbigstudio.data.StudioExportHelper
import com.littleredbigstudio.model.VoiceSampleKind
import com.littleredbigstudio.ui.StudioUiState
import com.littleredbigstudio.ui.StudioViewModel
import com.littleredbigstudio.ui.components.AudioPlaybackCard
import com.littleredbigstudio.ui.components.CollapsibleStudioPanel
import com.littleredbigstudio.ui.components.GlassCard
import com.littleredbigstudio.ui.components.StudioChip
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.components.StudioNote
import com.littleredbigstudio.ui.components.StudioPrimaryButton
import com.littleredbigstudio.ui.components.StudioReadout
import com.littleredbigstudio.ui.components.StudioSliderControl
import com.littleredbigstudio.ui.theme.CrimsonBackground
import com.littleredbigstudio.ui.theme.CrimsonBorder
import com.littleredbigstudio.ui.theme.CrimsonDestructive
import com.littleredbigstudio.ui.theme.CrimsonGold
import com.littleredbigstudio.ui.theme.CrimsonPrimary
import com.littleredbigstudio.ui.theme.CrimsonSecondary
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyVoiceInSongScreen(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    onOpenVoiceLibrary: () -> Unit,
    onOpenMixStudio: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val session = uiState.studio.myVoiceSession
    val settings = session.conversionSettings
    val scopeId = uiState.firebaseUid ?: "local-device"
    val profiles = remember(uiState.studio.userVoiceProfiles, scopeId) {
        uiState.studio.userVoiceProfiles.filter { it.ownerUid == scopeId }
    }
    val activeProfile = profiles.firstOrNull { it.id == (session.activeVoiceProfileId ?: uiState.studio.activeVoiceProfileId) }
        ?: profiles.firstOrNull()

    var selectedKind by remember { mutableStateOf(activeProfile?.sampleKind ?: VoiceSampleKind.SINGING) }
    var advancedExpanded by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }
    var overdubModeActive by remember { mutableStateOf(false) }
    var pendingExportSource by remember { mutableStateOf<File?>(null) }

    val songPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.loadMyVoiceSong(uri)
        }
    }

    val voiceSamplePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.addVoiceSampleToProfile(activeProfile?.id, uri, selectedKind)
        }
    }

    val exportDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/wav"),
    ) { destUri ->
        val src = pendingExportSource
        pendingExportSource = null
        if (destUri != null && src != null && src.exists()) {
            StudioExportHelper.writeFileToSafDestination(context, src, destUri)
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startMicRecording()
        }
    }

    val latestJob = remember(uiState.studio.studioJobs, session.activeJobId) {
        uiState.studio.studioJobs.firstOrNull { it.id == session.activeJobId }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("my_voice_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = CrimsonPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("RVC & OVERDUB STUDIO", style = MaterialTheme.typography.labelMedium, color = CrimsonGold)
                        Text("My Voice In This Song", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                    StudioGhostButton(
                        text = "Voice Library",
                        icon = Icons.Filled.RecordVoiceOver,
                        onClick = onOpenVoiceLibrary,
                        modifier = Modifier.testTag("open_voice_library_button"),
                    )
                }
            }

            // STEP 1: Upload Song + Inspect Metadata
            item(key = "step_1_song") {
                GlassCard(borderColor = CrimsonPrimary.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("STEP 1 · UPLOAD YOUR SONG", style = MaterialTheme.typography.labelMedium, color = CrimsonGold)
                        if (session.songUri != null) {
                            IconButton(onClick = viewModel::removeMyVoiceSong, modifier = Modifier.testTag("remove_my_voice_song")) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove song", tint = CrimsonDestructive)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    StudioPrimaryButton(
                        text = if (session.songUri == null) "Choose Song Audio File" else "Replace Song",
                        icon = Icons.Filled.Upload,
                        onClick = { songPicker.launch(arrayOf("audio/*")) },
                        modifier = Modifier.fillMaxWidth().testTag("my_voice_pick_song_button"),
                    )
                    if (session.songUri != null) {
                        val m = session.songMeta
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StudioReadout("Duration", "${m.durationMs / 1000}s", modifier = Modifier.weight(1f))
                            StudioReadout("Format", "${m.sampleRateHz / 1000}kHz ${m.channels}ch", modifier = Modifier.weight(1f))
                            StudioReadout(
                                "Vocals",
                                if (m.instrumentalOnly) "Instrumental" else "Detected",
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (m.instrumentalOnly) {
                            Spacer(Modifier.height(8.dp))
                            StudioNote("Instrumental track detected! Instead of removing a singer, you can record your vocal overdub directly over this backing track below.")
                        }
                    }
                }
            }

            // STEP 2: Unchecked Rights & Permission Confirmation
            item(key = "step_2_rights") {
                GlassCard(borderColor = if (session.rightsConfirmed) CrimsonGold.copy(alpha = 0.55f) else CrimsonDestructive.copy(alpha = 0.45f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = if (session.rightsConfirmed) CrimsonGold else CrimsonPrimary)
                        Text("STEP 2 · RIGHTS & PERMISSION", style = MaterialTheme.typography.labelMedium, color = CrimsonGold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CrimsonBackground.copy(alpha = 0.72f))
                            .border(1.dp, if (session.rightsConfirmed) CrimsonGold else CrimsonBorder, RoundedCornerShape(12.dp))
                            .clickable(enabled = session.songUri != null) { viewModel.setRightsConfirmed(!session.rightsConfirmed) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Checkbox(
                            checked = session.rightsConfirmed,
                            enabled = session.songUri != null,
                            onCheckedChange = viewModel::setRightsConfirmed,
                            colors = CheckboxDefaults.colors(checkedColor = CrimsonGold, uncheckedColor = CrimsonPrimary),
                            modifier = Modifier.testTag("rights_confirmation_checkbox"),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.rightsDeclarationText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (session.rightsConfirmed && !session.rightsConfirmedAtUtc.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Confirmed UTC: ${session.rightsConfirmedAtUtc} · Project: ${session.rightsProjectId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CrimsonGold,
                                )
                            }
                        }
                    }
                }
            }

            // STEP 3: Voice Profile + Capture / Diagnostics
            item(key = "step_3_voice") {
                GlassCard {
                    Text("STEP 3 · YOUR VOICE SAMPLE & DIAGNOSTICS", style = MaterialTheme.typography.labelMedium, color = CrimsonGold)
                    Spacer(Modifier.height(8.dp))

                    if (profiles.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            profiles.forEach { prof ->
                                val selected = prof.id == activeProfile?.id
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) CrimsonPrimary.copy(alpha = 0.24f) else CrimsonBackground.copy(alpha = 0.7f),
                                    border = BorderStroke(1.dp, if (selected) CrimsonGold else CrimsonBorder),
                                    modifier = Modifier.clickable { viewModel.selectActiveVoiceProfile(prof.id) },
                                ) {
                                    Text(
                                        text = "${prof.name} (${prof.recordingPaths.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }

                    Text("Capture Mode", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        VoiceSampleKind.entries.forEach { kind ->
                            val isSel = selectedKind == kind
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSel) CrimsonPrimary.copy(alpha = 0.26f) else CrimsonBackground,
                                border = BorderStroke(1.dp, if (isSel) CrimsonGold else CrimsonBorder),
                                modifier = Modifier.clickable { selectedKind = kind },
                            ) {
                                Text(
                                    text = kind.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioPrimaryButton(
                            text = if (uiState.recordingActive && !overdubModeActive) "Stop & Analyze" else "Record ${selectedKind.label}",
                            icon = if (uiState.recordingActive && !overdubModeActive) Icons.Filled.Stop else Icons.Filled.Mic,
                            onClick = {
                                if (uiState.recordingActive) {
                                    viewModel.stopMicRecordingAndSave(activeProfile?.id, selectedKind, asSessionOverdub = overdubModeActive)
                                    overdubModeActive = false
                                } else if (StudioAudioEngine.hasRecordAudioPermission(context)) {
                                    overdubModeActive = false
                                    viewModel.startMicRecording()
                                } else {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("my_voice_record_sample_button"),
                        )
                        StudioGhostButton(
                            text = "Upload Audio",
                            icon = Icons.Filled.Upload,
                            onClick = { voiceSamplePicker.launch(arrayOf("audio/*")) },
                            modifier = Modifier.weight(1f).testTag("my_voice_upload_sample_button"),
                        )
                    }

                    if (uiState.recordingActive) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { uiState.micAmplitude.coerceIn(0.05f, 1f) },
                            color = CrimsonGold,
                            trackColor = CrimsonSecondary,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                        )
                    }

                    if (activeProfile != null && activeProfile.diagnostics.verdict != "UNANALYZED") {
                        val d = activeProfile.diagnostics
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StudioReadout("Verdict", d.verdict.replace('_', ' '), modifier = Modifier.weight(1f))
                            StudioReadout("SNR", "${"%.1f".format(d.snrDb)} dB", modifier = Modifier.weight(1f))
                            StudioReadout("Pitch Med", "${d.f0MedianHz.toInt()} Hz", modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                        StudioNote(d.summary + if (d.warnings.isNotEmpty()) "\nTips: ${d.warnings.joinToString(" ")}" else "")
                    }
                }
            }

            // STEP 4: Conversion Modes, Presets, Advanced Controls & Run
            item(key = "step_4_process") {
                GlassCard(borderColor = CrimsonPrimary.copy(alpha = 0.5f)) {
                    Text("STEP 4 · VOICE REPLACEMENT & CONTROLS", style = MaterialTheme.typography.labelMedium, color = CrimsonGold)
                    Spacer(Modifier.height(8.dp))

                    if (uiState.studio.rvcPresets.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            uiState.studio.rvcPresets.forEach { p ->
                                StudioChip(
                                    text = p.name,
                                    highlighted = p.settings == settings,
                                    modifier = Modifier.clickable { viewModel.applyRvcPreset(p.id) },
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    StudioSliderControl(
                        label = "Pitch Shift (${settings.pitchSemitones} semitones)",
                        value = settings.pitchSemitones.toFloat(),
                        valueDisplay = "${if (settings.pitchSemitones >= 0) "+" else ""}${settings.pitchSemitones} st",
                        valueRange = -12f..12f,
                        onValueChange = { v -> viewModel.updateConversionSettings { it.copy(pitchSemitones = v.toInt()) } },
                    )
                    StudioSliderControl(
                        label = "Voice Similarity / Index Rate",
                        value = settings.similarityIndexRate,
                        valueDisplay = "${(settings.similarityIndexRate * 100).toInt()}%",
                        valueRange = 0f..1f,
                        onValueChange = { v -> viewModel.updateConversionSettings { it.copy(similarityIndexRate = v) } },
                    )

                    CollapsibleStudioPanel(
                        eyebrow = "Pro RVC Settings",
                        title = "Advanced Studio Controls",
                        icon = Icons.Filled.Tune,
                        expanded = advancedExpanded,
                        onToggle = { advancedExpanded = !advancedExpanded },
                    ) {
                        Text("Pitch Extraction Engine", style = MaterialTheme.typography.labelSmall, color = CrimsonGold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("RMVPE", "FCPE", "Crepe", "Harvest", "PM").forEach { method ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (settings.pitchMethod == method) CrimsonPrimary.copy(alpha = 0.25f) else CrimsonBackground,
                                    border = BorderStroke(1.dp, if (settings.pitchMethod == method) CrimsonGold else CrimsonBorder),
                                    modifier = Modifier.clickable { viewModel.updateConversionSettings { it.copy(pitchMethod = method) } },
                                ) {
                                    Text(method, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                                }
                            }
                        }

                        Text("Feature Embedder", style = MaterialTheme.typography.labelSmall, color = CrimsonGold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("ContentVec", "HuBERT", "Spin").forEach { emb ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (settings.embedder == emb) CrimsonPrimary.copy(alpha = 0.25f) else CrimsonBackground,
                                    border = BorderStroke(1.dp, if (settings.embedder == emb) CrimsonGold else CrimsonBorder),
                                    modifier = Modifier.clickable { viewModel.updateConversionSettings { it.copy(embedder = emb) } },
                                ) {
                                    Text(emb, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                                }
                            }
                        }

                        Text("Export Output Format", style = MaterialTheme.typography.labelSmall, color = CrimsonGold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("WAV_24" to "24-bit WAV", "WAV_16" to "16-bit WAV", "M4A_AAC" to "M4A AAC").forEach { (fmt, lbl) ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (settings.outputFormat == fmt) CrimsonPrimary.copy(alpha = 0.25f) else CrimsonBackground,
                                    border = BorderStroke(1.dp, if (settings.outputFormat == fmt) CrimsonGold else CrimsonBorder),
                                    modifier = Modifier.clickable { viewModel.updateConversionSettings { it.copy(outputFormat = fmt) } },
                                ) {
                                    Text(lbl, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                                }
                            }
                        }

                        StudioSliderControl(
                            label = "Formant Shift",
                            value = settings.formantShift,
                            valueDisplay = "${"%.1f".format(settings.formantShift)}",
                            valueRange = -6f..6f,
                            onValueChange = { v -> viewModel.updateConversionSettings { it.copy(formantShift = v) } },
                        )
                        StudioSliderControl(
                            label = "Consonant Protect",
                            value = settings.protectVoiceless,
                            valueDisplay = "${"%.2f".format(settings.protectVoiceless)}",
                            valueRange = 0f..0.5f,
                            onValueChange = { v -> viewModel.updateConversionSettings { it.copy(protectVoiceless = v) } },
                        )
                        StudioSliderControl(
                            label = "RMS Envelope Match",
                            value = settings.rmsMixEnvelope,
                            valueDisplay = "${(settings.rmsMixEnvelope * 100).toInt()}%",
                            valueRange = 0f..1f,
                            onValueChange = { v -> viewModel.updateConversionSettings { it.copy(rmsMixEnvelope = v) } },
                        )
                        StudioSliderControl(
                            label = "Vocal Clarity EQ",
                            value = settings.vocalClarity,
                            valueDisplay = "${(settings.vocalClarity * 100).toInt()}%",
                            valueRange = 0f..1f,
                            onValueChange = { v -> viewModel.updateConversionSettings { it.copy(vocalClarity = v) } },
                        )
                        StudioSliderControl(
                            label = "Noise Gate / Reduction",
                            value = settings.noiseReduction,
                            valueDisplay = "${(settings.noiseReduction * 100).toInt()}%",
                            valueRange = 0f..1f,
                            onValueChange = { v -> viewModel.updateConversionSettings { it.copy(noiseReduction = v) } },
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Subtle Pitch Correction / AutoTune", style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = settings.autotune,
                                onCheckedChange = { c -> viewModel.updateConversionSettings { it.copy(autotune = c) } },
                                colors = SwitchDefaults.colors(checkedThumbColor = CrimsonGold, checkedTrackColor = CrimsonSecondary),
                            )
                        }

                        // Applio Pro Vocal Pre-Clean & Tuning
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Applio De-Esser (Tame Sibilance)", style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = settings.deEss,
                                onCheckedChange = { c -> viewModel.updateConversionSettings { it.copy(deEss = c) } },
                                colors = SwitchDefaults.colors(checkedThumbColor = CrimsonGold, checkedTrackColor = CrimsonSecondary),
                            )
                        }
                        StudioSliderControl(
                            label = "Applio De-Reverb Tail",
                            value = settings.deReverb,
                            valueDisplay = "${(settings.deReverb * 100).toInt()}%",
                            valueRange = 0f..1f,
                            onValueChange = { v -> viewModel.updateConversionSettings { it.copy(deReverb = v) } },
                        )
                        Text("Auto-Pitch Scale Key", style = MaterialTheme.typography.labelSmall, color = CrimsonGold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Chromatic", "C Minor", "A Minor", "F# Minor", "D Major", "G Major").forEach { key ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (settings.autoPitchKey == key) CrimsonPrimary.copy(alpha = 0.25f) else CrimsonBackground,
                                    border = BorderStroke(1.dp, if (settings.autoPitchKey == key) CrimsonGold else CrimsonBorder),
                                    modifier = Modifier.clickable { viewModel.updateConversionSettings { it.copy(autoPitchKey = key) } },
                                ) {
                                    Text(key, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp))
                                }
                            }
                        }

                        // Controlla Voice Harmony Stack & Dual-Voice Blend
                        Text("Controlla Harmony Stack", style = MaterialTheme.typography.labelSmall, color = CrimsonGold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Off", "Duet +3rd", "Power +5th", "Trio Stack", "Octave +12", "Sub -12").forEach { mode ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (settings.harmonyMode == mode) CrimsonPrimary.copy(alpha = 0.25f) else CrimsonBackground,
                                    border = BorderStroke(1.dp, if (settings.harmonyMode == mode) CrimsonGold else CrimsonBorder),
                                    modifier = Modifier.clickable { viewModel.updateConversionSettings { it.copy(harmonyMode = mode) } },
                                ) {
                                    Text(mode, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp))
                                }
                            }
                        }
                        if (settings.harmonyMode != "Off") {
                            StudioSliderControl(
                                label = "Harmony Blend",
                                value = settings.harmonyMix,
                                valueDisplay = "${(settings.harmonyMix * 100).toInt()}%",
                                valueRange = 0f..0.85f,
                                onValueChange = { v -> viewModel.updateConversionSettings { it.copy(harmonyMix = v) } },
                            )
                        }

                        Text("Dual-Voice Blend Profile", style = MaterialTheme.typography.labelSmall, color = CrimsonGold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (settings.secondaryBlendProfileId == null) CrimsonPrimary.copy(alpha = 0.25f) else CrimsonBackground,
                                border = BorderStroke(1.dp, if (settings.secondaryBlendProfileId == null) CrimsonGold else CrimsonBorder),
                                modifier = Modifier.clickable { viewModel.updateConversionSettings { it.copy(secondaryBlendProfileId = null) } },
                            ) {
                                Text("None", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp))
                            }
                            uiState.studio.userVoiceProfiles.forEach { vp ->
                                val selected = settings.secondaryBlendProfileId == vp.id
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) CrimsonPrimary.copy(alpha = 0.25f) else CrimsonBackground,
                                    border = BorderStroke(1.dp, if (selected) CrimsonGold else CrimsonBorder),
                                    modifier = Modifier.clickable { viewModel.updateConversionSettings { it.copy(secondaryBlendProfileId = vp.id) } },
                                ) {
                                    Text(vp.name, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp))
                                }
                            }
                        }
                        if (settings.secondaryBlendProfileId != null) {
                            StudioSliderControl(
                                label = "Dual Blend Ratio",
                                value = settings.secondaryBlendRatio,
                                valueDisplay = "${(settings.secondaryBlendRatio * 100).toInt()}%",
                                valueRange = 0.05f..0.85f,
                                onValueChange = { v -> viewModel.updateConversionSettings { it.copy(secondaryBlendRatio = v) } },
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = presetName,
                                onValueChange = { presetName = it },
                                label = { Text("Save custom preset") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                                modifier = Modifier.weight(1f),
                            )
                            StudioGhostButton(
                                text = "Save",
                                icon = Icons.Filled.BookmarkAdd,
                                enabled = presetName.isNotBlank(),
                                onClick = {
                                    viewModel.saveRvcPreset(presetName)
                                    presetName = ""
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    StudioPrimaryButton(
                        text = if (uiState.myVoiceBusy) "Processing Stems & Vocals…" else "Put My Voice In This Song",
                        icon = Icons.Filled.AutoAwesome,
                        enabled = !uiState.myVoiceBusy && session.songUri != null && session.rightsConfirmed,
                        onClick = viewModel::runMyVoiceSongPipeline,
                        modifier = Modifier.fillMaxWidth().testTag("run_my_voice_pipeline_button"),
                    )

                    if (session.songUri != null && session.rightsConfirmed) {
                        Spacer(Modifier.height(8.dp))
                        StudioGhostButton(
                            text = if (uiState.recordingActive && overdubModeActive) "Stop Overdub & Blend" else "Record Live Overdub Over Instrumental",
                            icon = if (uiState.recordingActive && overdubModeActive) Icons.Filled.Stop else Icons.Filled.GraphicEq,
                            onClick = {
                                if (uiState.recordingActive) {
                                    viewModel.stopMicRecordingAndSave(activeProfile?.id, VoiceSampleKind.SINGING, asSessionOverdub = true)
                                    overdubModeActive = false
                                } else if (StudioAudioEngine.hasRecordAudioPermission(context)) {
                                    overdubModeActive = true
                                    viewModel.startMicRecording()
                                } else {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("my_voice_overdub_button"),
                        )
                    }

                    if (latestJob != null) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { latestJob.progress.coerceIn(0f, 1f) },
                            color = CrimsonGold,
                            trackColor = CrimsonSecondary,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    StudioNote("${session.statusNote}\nStems: ${session.separationEngineLabel}\nVoice: ${session.conversionEngineLabel}")
                }
            }

            // STEP 5: Instant 5-Way Audition Switcher & Downloads
            item(key = "step_5_audition") {
                val trackEntries = listOf(
                    Triple("ORIGINAL", "Original", session.songUri),
                    Triple("INSTRUMENTAL", "Instrumental", session.cachedInstrumentalPath?.let { Uri.fromFile(File(it)).toString() }),
                    Triple("ISOLATED_VOCALS", "Orig Vocal", session.cachedOriginalVocalsPath?.let { Uri.fromFile(File(it)).toString() }),
                    Triple("CONVERTED_VOCALS", "My Vocal", (session.cachedConvertedVocalsPath ?: session.cachedOverdubVocalPath)?.let { Uri.fromFile(File(it)).toString() }),
                    Triple("FINAL_MIX", "Final Mix", session.cachedFinalMixPath?.let { Uri.fromFile(File(it)).toString() }),
                )
                val activeUri = trackEntries.firstOrNull { it.first == session.selectedAuditionTrack }?.third
                    ?: session.songUri

                GlassCard(borderColor = CrimsonGold.copy(alpha = 0.45f)) {
                    Text("STEP 5 · 5-WAY INSTANT AUDITION & DOWNLOAD", style = MaterialTheme.typography.labelMedium, color = CrimsonGold)
                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        trackEntries.forEach { (key, label, uriStr) ->
                            val selected = session.selectedAuditionTrack == key
                            val available = !uriStr.isNullOrBlank()
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) CrimsonPrimary.copy(alpha = 0.28f) else CrimsonBackground,
                                border = BorderStroke(1.dp, if (selected) CrimsonGold else CrimsonBorder.copy(alpha = if (available) 1f else 0.35f)),
                                modifier = Modifier
                                    .clickable(enabled = available) { viewModel.selectAuditionTrack(key) }
                                    .testTag("audition_tab_$key"),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (available) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    if (!activeUri.isNullOrBlank()) {
                        AudioPlaybackCard(
                            title = "Audition: ${trackEntries.firstOrNull { it.first == session.selectedAuditionTrack }?.second ?: "Track"}",
                            uriString = activeUri,
                            qRangeSettings = uiState.studio.qRange,
                        )
                    } else {
                        StudioNote("Upload a song above to audition stems and converted tracks.")
                    }

                    val exportFiles = listOfNotNull(
                        session.cachedFinalMixPath?.let(::File)?.takeIf { it.exists() }?.let { "Final Mix WAV" to it },
                        session.cachedInstrumentalPath?.let(::File)?.takeIf { it.exists() }?.let { "Instrumental" to it },
                        session.cachedOriginalVocalsPath?.let(::File)?.takeIf { it.exists() }?.let { "Orig Vocal" to it },
                        (session.cachedConvertedVocalsPath ?: session.cachedOverdubVocalPath)?.let(::File)?.takeIf { it.exists() }?.let { "My Vocal" to it },
                    )
                    if (exportFiles.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            exportFiles.forEach { (label, file) ->
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    StudioGhostButton(
                                        text = label,
                                        icon = Icons.Filled.Download,
                                        onClick = {
                                            pendingExportSource = file
                                            exportDocLauncher.launch(file.name)
                                        },
                                    )
                                    IconButton(
                                        onClick = { StudioExportHelper.shareExportFile(context, file, "audio/wav", label) },
                                    ) {
                                        Icon(Icons.Filled.Share, contentDescription = "Share $label", tint = CrimsonGold)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        StudioPrimaryButton(
                            text = "Open in Pro Mix & Mastering Lab",
                            icon = Icons.Filled.LibraryMusic,
                            onClick = {
                                viewModel.loadSessionStemsIntoMixClips()
                                onOpenMixStudio()
                            },
                            modifier = Modifier.fillMaxWidth().testTag("send_to_mix_studio_button"),
                        )
                    }
                }
            }
        }
    }
}
