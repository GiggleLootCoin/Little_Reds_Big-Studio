package com.littleredbigstudio.ui.mix

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.littleredbigstudio.R
import com.littleredbigstudio.model.FreeRunnersCatalog
import com.littleredbigstudio.model.StudioMediaItem
import com.littleredbigstudio.ui.StudioUiState
import com.littleredbigstudio.ui.StudioViewModel
import com.littleredbigstudio.ui.components.AudioPlaybackCard
import com.littleredbigstudio.ui.components.CollapsibleStudioPanel
import com.littleredbigstudio.ui.components.QRangeRotaryGauge
import com.littleredbigstudio.ui.components.StudioChip
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.components.StudioNote
import com.littleredbigstudio.ui.components.StudioPrimaryButton
import com.littleredbigstudio.ui.components.StudioReadout
import com.littleredbigstudio.ui.components.StudioSliderControl
import com.littleredbigstudio.ui.home.queryDisplayName
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.littleredbigstudio.audio.BeatEnergyEngine
import com.littleredbigstudio.audio.MasteringDspEngine
import com.littleredbigstudio.data.StudioExportHelper
import com.littleredbigstudio.data.StudioRepository
import com.littleredbigstudio.ui.theme.CrimsonBackground
import com.littleredbigstudio.ui.theme.CrimsonBorder
import com.littleredbigstudio.ui.theme.CrimsonDestructive
import com.littleredbigstudio.ui.theme.CrimsonEmber
import com.littleredbigstudio.ui.theme.CrimsonGold
import com.littleredbigstudio.ui.theme.CrimsonPrimary
import com.littleredbigstudio.ui.theme.CrimsonSecondary
import com.littleredbigstudio.ui.theme.StudioHaptics
import java.io.File
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MixScreen(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var uploadExpanded by remember { mutableStateOf(true) }
    var multitrackExpanded by remember { mutableStateOf(true) }
    var qRangeExpanded by remember { mutableStateOf(true) }
    var labExpanded by remember { mutableStateOf(false) }
    var bitDepth24 by remember { mutableStateOf(false) }
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }

    val clipAudioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val name = queryDisplayName(context, uri) ?: "clip.wav"
            viewModel.addMixClipFromUri(uri, name)
        }
    }

    val safExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { destUri ->
        val src = pendingSaveFile
        pendingSaveFile = null
        if (destUri != null && src != null && src.exists()) {
            StudioExportHelper.writeFileToSafDestination(context, src, destUri)
        }
    }

    LaunchedEffect(uiState.openPanelRequest) {
        when (uiState.openPanelRequest) {
            "audio-voice-file-uploads" -> {
                uploadExpanded = true
                viewModel.clearOpenPanelRequest()
            }
            "red-qrange" -> {
                qRangeExpanded = true
                viewModel.clearOpenPanelRequest()
            }
            "stem-studio" -> {
                labExpanded = true
                viewModel.clearOpenPanelRequest()
            }
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val name = queryDisplayName(context, uri) ?: "track.wav"
            viewModel.addUploadedFile(StudioMediaItem(UUID.randomUUID().toString(), name, uri.toString(), "audio"))
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val name = queryDisplayName(context, uri) ?: "reference-image.jpg"
            viewModel.addUploadedFile(StudioMediaItem(UUID.randomUUID().toString(), name, uri.toString(), "image"))
        }
    }

    val q = uiState.studio.qRange
    val stems = uiState.studio.stemLevels
    val meters by MasteringDspEngine.meters.collectAsStateWithLifecycle()
    val beat by BeatEnergyEngine.state.collectAsStateWithLifecycle()

    LaunchedEffect(q) {
        MasteringDspEngine.applySettings(q)
    }
    LaunchedEffect(beat.beatIndex, beat.bass) {
        MasteringDspEngine.refreshMetersFromBeat(beat)
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // UploadPanel
            item(key = "upload_panel") {
                CollapsibleStudioPanel(
                    eyebrow = "Local files",
                    title = "Audio, Voice & File Uploads",
                    icon = Icons.Filled.CloudUpload,
                    expanded = uploadExpanded,
                    onToggle = { uploadExpanded = !uploadExpanded },
                ) {
                    Text(
                        text = "Load audio tracks via Storage Access Framework or reference images via Android Photo Picker — zero broad storage permissions required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioPrimaryButton(
                            text = "Pick Audio",
                            icon = Icons.Filled.MusicNote,
                            onClick = { audioPicker.launch(arrayOf("audio/*")) },
                            modifier = Modifier.weight(1f).testTag("mix_pick_audio_button"),
                        )
                        StudioGhostButton(
                            text = "Pick Image",
                            icon = Icons.Filled.Image,
                            onClick = {
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f).testTag("mix_pick_image_button"),
                        )
                    }

                    if (uiState.studio.uploadedFiles.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            uiState.studio.uploadedFiles.forEach { file ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(CrimsonBackground.copy(alpha = 0.55f))
                                        .border(1.dp, CrimsonBorder, RoundedCornerShape(14.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(onClick = { viewModel.removeUploadedFile(file.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.cd_delete_item), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    if (file.kind == "audio") {
                                        AudioPlaybackCard(title = file.name, uriString = file.uriString, qRangeSettings = q)
                                    } else {
                                        AsyncImage(
                                            model = file.uriString,
                                            contentDescription = file.name,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(16f / 9f)
                                                .clip(RoundedCornerShape(10.dp)),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioReadout("Storage", "On-device", modifier = Modifier.weight(1f))
                        StudioReadout("API key", "None", modifier = Modifier.weight(1f))
                        StudioReadout("Account", "Optional", modifier = Modifier.weight(1f))
                    }
                }
            }

            // Pro Multitrack Timeline & Master Export Panel
            item(key = "multitrack_timeline_panel") {
                val effects = uiState.studio.mixEffects
                val clips = uiState.studio.mixClips
                CollapsibleStudioPanel(
                    eyebrow = "Audio Editor & Master",
                    title = "Multitrack Timeline & Export (${clips.size})",
                    icon = Icons.Filled.GraphicEq,
                    expanded = multitrackExpanded,
                    onToggle = { multitrackExpanded = !multitrackExpanded },
                ) {
                    Text(
                        text = "Trim, split, align offsets, pan, fade, add reverb/delay/compression, and render lossless WAV + AAC M4A or complete project .zip bundles.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioGhostButton(
                            text = "Load Stems",
                            icon = Icons.Filled.MusicNote,
                            onClick = viewModel::loadSessionStemsIntoMixClips,
                            modifier = Modifier.weight(1f).testTag("mix_load_stems_button"),
                        )
                        StudioPrimaryButton(
                            text = "+ Add Clip",
                            icon = Icons.Filled.Add,
                            onClick = { clipAudioPicker.launch(arrayOf("audio/*")) },
                            modifier = Modifier.weight(1f).testTag("mix_add_clip_button"),
                        )
                    }
                    StudioGhostButton(
                        text = if (uiState.activeMixRenderBusy) "Splitting 4 Stems…" else "Split 4 Stems (Vocals · Drums · Bass · Other)",
                        icon = Icons.Filled.ContentCut,
                        enabled = !uiState.activeMixRenderBusy,
                        onClick = viewModel::splitTrackIntoFourMixStems,
                        modifier = Modifier.fillMaxWidth().testTag("mix_split_four_stems_button"),
                    )

                    val splitStems = listOf(
                        "Vocals Stem" to uiState.studio.myVoiceSession.cachedOriginalVocalsPath,
                        "Drums Stem" to uiState.studio.myVoiceSession.cachedDrumsPath,
                        "Bass Stem" to uiState.studio.myVoiceSession.cachedBassPath,
                        "Other / Synth Stem" to uiState.studio.myVoiceSession.cachedOtherPath,
                    ).mapNotNull { (lbl, path) ->
                        path?.let(::File)?.takeIf { it.exists() }?.let { lbl to it }
                    }
                    if (splitStems.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("ISOLATED 4-STEM EXPORTS", style = MaterialTheme.typography.labelSmall, color = CrimsonGold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                splitStems.forEach { (stemTitle, stemFile) ->
                                    StudioGhostButton(
                                        text = "Save ${stemTitle.removeSuffix(" Stem")}",
                                        icon = Icons.Filled.Download,
                                        onClick = {
                                            pendingSaveFile = stemFile
                                            safExportLauncher.launch(stemFile.name)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (clips.isEmpty()) {
                        StudioNote("No timeline clips yet. Tap Split 4 Stems, Load Stems after My Voice In This Song, or + Add Clip from device.")
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            clips.forEach { clip ->
                                val maxSec = (clip.durationMs / 1000f).coerceAtLeast(1f)
                                val startSec = clip.trimStartMs / 1000f
                                val endSec = if (clip.trimEndMs > clip.trimStartMs) clip.trimEndMs / 1000f else maxSec
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(CrimsonBackground.copy(alpha = 0.72f))
                                        .border(1.dp, CrimsonBorder, RoundedCornerShape(14.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(clip.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${clip.lane} · ${maxSec.toInt()}s", style = MaterialTheme.typography.labelSmall, color = CrimsonGold)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = { viewModel.splitMixClipAtMidpoint(clip.id) }) {
                                                Icon(Icons.AutoMirrored.Filled.CallSplit, contentDescription = "Split clip", tint = CrimsonGold)
                                            }
                                            Switch(
                                                checked = !clip.muted,
                                                onCheckedChange = { active -> viewModel.updateMixClip(clip.id) { it.copy(muted = !active) } },
                                                colors = SwitchDefaults.colors(checkedThumbColor = CrimsonPrimary, checkedTrackColor = CrimsonSecondary),
                                            )
                                            IconButton(onClick = { viewModel.removeMixClip(clip.id) }) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Remove clip", tint = CrimsonDestructive)
                                            }
                                        }
                                    }
                                    StudioSliderControl(
                                        label = "Gain",
                                        value = clip.volume,
                                        valueDisplay = "${(clip.volume * 100).toInt()}%",
                                        valueRange = 0f..2f,
                                        onValueChange = { v -> viewModel.updateMixClip(clip.id) { it.copy(volume = v) } },
                                    )
                                    StudioSliderControl(
                                        label = "Pan",
                                        value = clip.pan,
                                        valueDisplay = when {
                                            clip.pan < -0.05f -> "L ${(-clip.pan * 100).toInt()}"
                                            clip.pan > 0.05f -> "R ${(clip.pan * 100).toInt()}"
                                            else -> "C"
                                        },
                                        valueRange = -1f..1f,
                                        onValueChange = { v -> viewModel.updateMixClip(clip.id) { it.copy(pan = v) } },
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            StudioSliderControl(
                                                label = "Trim In",
                                                value = startSec.coerceIn(0f, maxSec),
                                                valueDisplay = "${"%.1f".format(startSec)}s",
                                                valueRange = 0f..maxSec,
                                                onValueChange = { v ->
                                                    val ms = (v * 1000L).toLong()
                                                    viewModel.updateMixClip(clip.id) { it.copy(trimStartMs = ms.coerceAtMost((it.trimEndMs - 300L).coerceAtLeast(0L))) }
                                                },
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            StudioSliderControl(
                                                label = "Trim Out",
                                                value = endSec.coerceIn(0f, maxSec),
                                                valueDisplay = "${"%.1f".format(endSec)}s",
                                                valueRange = 0f..maxSec,
                                                onValueChange = { v ->
                                                    val ms = (v * 1000L).toLong()
                                                    viewModel.updateMixClip(clip.id) { it.copy(trimEndMs = ms.coerceAtLeast(it.trimStartMs + 300L)) }
                                                },
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            StudioSliderControl(
                                                label = "Offset",
                                                value = clip.timelineOffsetMs / 1000f,
                                                valueDisplay = "+${"%.1f".format(clip.timelineOffsetMs / 1000f)}s",
                                                valueRange = 0f..30f,
                                                onValueChange = { v -> viewModel.updateMixClip(clip.id) { it.copy(timelineOffsetMs = (v * 1000L).toLong()) } },
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            StudioSliderControl(
                                                label = "Clip Fade In/Out",
                                                value = clip.fadeInSec,
                                                valueDisplay = "${"%.1f".format(clip.fadeInSec)}s",
                                                valueRange = 0f..6f,
                                                onValueChange = { v -> viewModel.updateMixClip(clip.id) { it.copy(fadeInSec = v, fadeOutSec = v) } },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Effects Chain
                    StudioSliderControl(
                        label = "Vocal Presence (+dB)",
                        value = effects.vocalPresenceDb,
                        valueDisplay = "${"%.1f".format(effects.vocalPresenceDb)} dB",
                        valueRange = -4f..8f,
                        onValueChange = { v -> viewModel.updateMixEffects { it.copy(vocalPresenceDb = v) } },
                    )
                    StudioSliderControl(
                        label = "Stereo Reverb Mix",
                        value = effects.reverbMix,
                        valueDisplay = "${(effects.reverbMix * 100).toInt()}%",
                        valueRange = 0f..0.5f,
                        onValueChange = { v -> viewModel.updateMixEffects { it.copy(reverbMix = v) } },
                    )
                    StudioSliderControl(
                        label = "Ping-Pong Delay Mix",
                        value = effects.delayMix,
                        valueDisplay = "${(effects.delayMix * 100).toInt()}%",
                        valueRange = 0f..0.5f,
                        onValueChange = { v -> viewModel.updateMixEffects { it.copy(delayMix = v) } },
                    )
                    StudioSliderControl(
                        label = "Compressor Ratio",
                        value = effects.compressorRatio,
                        valueDisplay = "${"%.1f".format(effects.compressorRatio)}:1",
                        valueRange = 1f..8f,
                        onValueChange = { v -> viewModel.updateMixEffects { it.copy(compressorRatio = v) } },
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("24-bit Lossless WAV Export", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = bitDepth24,
                            onCheckedChange = { bitDepth24 = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = CrimsonGold, checkedTrackColor = CrimsonSecondary),
                        )
                    }

                    StudioPrimaryButton(
                        text = if (uiState.activeMixRenderBusy) "Rendering WAV + AAC M4A…" else "Render Master Mix",
                        icon = Icons.Filled.AutoAwesome,
                        enabled = !uiState.activeMixRenderBusy,
                        onClick = { viewModel.renderMasterMixAndSave(bitDepth24 = bitDepth24, exportM4a = true) },
                        modifier = Modifier.fillMaxWidth().testTag("render_master_mix_button"),
                    )

                    if (effects.lastMeasuredLufs != null && effects.lastMeasuredTruePeakDb != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StudioReadout("Integrated LUFS", "${"%.1f".format(effects.lastMeasuredLufs)}", modifier = Modifier.weight(1f))
                            StudioReadout("True Peak", "${"%.1f".format(effects.lastMeasuredTruePeakDb)} dBTP", modifier = Modifier.weight(1f))
                        }
                    }

                    val renderedWav = effects.lastRenderedWavPath?.let(::File)?.takeIf { it.exists() }
                    val renderedM4a = effects.lastRenderedM4aPath?.let(::File)?.takeIf { it.exists() }
                    if (renderedWav != null) {
                        AudioPlaybackCard(
                            title = "Master Render Preview",
                            uriString = Uri.fromFile(renderedWav).toString(),
                            qRangeSettings = q,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioGhostButton(
                                text = "Save WAV",
                                icon = Icons.Filled.Download,
                                onClick = {
                                    pendingSaveFile = renderedWav
                                    safExportLauncher.launch(renderedWav.name)
                                },
                            )
                            if (renderedM4a != null) {
                                StudioGhostButton(
                                    text = "Save M4A",
                                    icon = Icons.Filled.Download,
                                    onClick = {
                                        pendingSaveFile = renderedM4a
                                        safExportLauncher.launch(renderedM4a.name)
                                    },
                                )
                            }
                            StudioGhostButton(
                                text = "Export Project .ZIP",
                                icon = Icons.Filled.Archive,
                                onClick = {
                                    val activeProj = StudioRepository.projectFromActiveMirror(uiState.studio)
                                    val zipTmp = File(StudioExportHelper.exportDir(context), "${activeProj.name.replace(Regex("[^A-Za-z0-9_-]"), "_")}_bundle.zip")
                                    StudioExportHelper.createProjectZipBundle(context, activeProj, zipTmp)
                                    pendingSaveFile = zipTmp
                                    safExportLauncher.launch(zipTmp.name)
                                },
                            )
                            IconButton(
                                onClick = { StudioExportHelper.shareExportFile(context, renderedWav, "audio/wav", uiState.studio.title) },
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Share master WAV", tint = CrimsonGold)
                            }
                        }
                    }
                }
            }

            // QRangePanel
            item(key = "qrange_panel") {
                CollapsibleStudioPanel(
                    eyebrow = "Mix core",
                    title = "Studio QRange",
                    icon = Icons.Filled.Tune,
                    expanded = qRangeExpanded,
                    onToggle = { qRangeExpanded = !qRangeExpanded },
                ) {
                    Text(
                        text = "Lightweight session controls stored locally on this device. No account or API key required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    QRangeRotaryGauge(
                        range = q.range,
                        warmth = q.warmth,
                        glue = q.glue,
                        ceilingDb = q.ceilingDb,
                    )
                    MasteringMetersCard(
                        meters = meters,
                        beat = beat,
                        onToggleBypass = { MasteringDspEngine.setBypassed(!meters.bypassed) },
                        onTapTempo = {
                            val bpm = BeatEnergyEngine.tapTempo()
                            viewModel.updateBpm(bpm)
                        },
                    )
                    EqCurveCard(
                        eqLow = q.eqLow,
                        eqMid = q.eqMid,
                        eqHigh = q.eqHigh,
                        onSelectPreset = { presetId ->
                            StudioHaptics.checkpointSaved(context)
                            viewModel.applyMixPreset(presetId)
                        },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioGhostButton(
                            text = "Undo (${uiState.studio.mixUndoStack.size})",
                            enabled = uiState.studio.mixUndoStack.isNotEmpty(),
                            onClick = viewModel::undoMixEdit,
                            modifier = Modifier.weight(1f).testTag("mix_undo_button"),
                        )
                        StudioGhostButton(
                            text = "Redo (${uiState.studio.mixRedoStack.size})",
                            enabled = uiState.studio.mixRedoStack.isNotEmpty(),
                            onClick = viewModel::redoMixEdit,
                            modifier = Modifier.weight(1f).testTag("mix_redo_button"),
                        )
                    }
                    StudioSliderControl(
                        label = "Q range",
                        value = q.range,
                        valueDisplay = "${q.range.toInt()}",
                        onValueChange = { v -> viewModel.updateQRange { it.copy(range = v) } },
                    )
                    StudioSliderControl(
                        label = "Harmonic warmth",
                        value = q.warmth,
                        valueDisplay = "${q.warmth.toInt()}",
                        onValueChange = { v -> viewModel.updateQRange { it.copy(warmth = v) } },
                    )
                    StudioSliderControl(
                        label = "Bus glue",
                        value = q.glue,
                        valueDisplay = "${q.glue.toInt()}",
                        onValueChange = { v -> viewModel.updateQRange { it.copy(glue = v) } },
                    )
                    StudioSliderControl(
                        label = "True-peak ceiling",
                        value = q.ceilingDb,
                        valueDisplay = "${"%.1f".format(q.ceilingDb)} dB",
                        valueRange = -3.0f..0.0f,
                        onValueChange = { v -> viewModel.updateQRange { it.copy(ceilingDb = v) } },
                    )
                    StudioSliderControl(
                        label = "Stereo pan",
                        value = q.pan,
                        valueDisplay = when {
                            q.pan < -1f -> "L ${(-q.pan).toInt()}"
                            q.pan > 1f -> "R ${q.pan.toInt()}"
                            else -> "Center"
                        },
                        valueRange = -100f..100f,
                        onValueChange = { v -> viewModel.updateQRange { it.copy(pan = v) } },
                    )
                    StudioSliderControl(
                        label = "EQ Low / Bass",
                        value = q.eqLow,
                        valueDisplay = "${"%.1f".format(q.eqLow)} dB",
                        valueRange = -12f..12f,
                        onValueChange = { v -> viewModel.updateQRange { it.copy(eqLow = v) } },
                    )
                    StudioSliderControl(
                        label = "EQ Mid / Vocal",
                        value = q.eqMid,
                        valueDisplay = "${"%.1f".format(q.eqMid)} dB",
                        valueRange = -12f..12f,
                        onValueChange = { v -> viewModel.updateQRange { it.copy(eqMid = v) } },
                    )
                    StudioSliderControl(
                        label = "EQ High / Air",
                        value = q.eqHigh,
                        valueDisplay = "${"%.1f".format(q.eqHigh)} dB",
                        valueRange = -12f..12f,
                        onValueChange = { v -> viewModel.updateQRange { it.copy(eqHigh = v) } },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            StudioSliderControl(
                                label = "Fade In",
                                value = q.fadeInSec,
                                valueDisplay = "${"%.1f".format(q.fadeInSec)}s",
                                valueRange = 0f..10f,
                                onValueChange = { v -> viewModel.updateQRange { it.copy(fadeInSec = v) } },
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            StudioSliderControl(
                                label = "Fade Out",
                                value = q.fadeOutSec,
                                valueDisplay = "${"%.1f".format(q.fadeOutSec)}s",
                                valueRange = 0f..10f,
                                onValueChange = { v -> viewModel.updateQRange { it.copy(fadeOutSec = v) } },
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StudioChip("Non-destructive")
                        StudioChip("Undo / Redo")
                        StudioChip("Project Saved")
                    }
                    StudioNote("Live playback routes directly through Android's hardware Equalizer, BassBoost, and LoudnessEnhancer when supported by your device.")
                    StudioPrimaryButton(
                        text = if (uiState.qRangeApplied) "Checkpoint Saved" else "Save Mix Checkpoint",
                        icon = if (uiState.qRangeApplied) Icons.Filled.Check else Icons.Filled.Tune,
                        onClick = {
                            StudioHaptics.checkpointSaved(context)
                            viewModel.commitMixCheckpoint("QRange checkpoint")
                        },
                        modifier = Modifier.fillMaxWidth().testTag("apply_qrange_button"),
                    )
                }
            }

            // LabPanel
            item(key = "stem_studio_panel") {
                CollapsibleStudioPanel(
                    eyebrow = "Audio lab",
                    title = "Mix Lab Stem Studio",
                    icon = Icons.Filled.ContentCut,
                    expanded = labExpanded,
                    onToggle = { labExpanded = !labExpanded },
                ) {
                    Text(
                        text = "Local stem faders plus the free/open Demucs stem separator.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val audioUri = uiState.studio.audioUri
                    if (!audioUri.isNullOrBlank()) {
                        AudioPlaybackCard(
                            title = uiState.studio.audioName ?: "Loaded Track",
                            uriString = audioUri,
                            qRangeSettings = q,
                        )
                    } else {
                        StudioNote("Pick a track in Audio, Voice & File Uploads above first.")
                    }

                    MultiLaneDawOverview(stems = stems)

                    StemFaderCard("Vocals", stems.vocals, seed = 1) { v -> viewModel.updateStemLevels { it.copy(vocals = v) } }
                    StemFaderCard("Drums", stems.drums, seed = 2) { v -> viewModel.updateStemLevels { it.copy(drums = v) } }
                    StemFaderCard("Bass", stems.bass, seed = 3) { v -> viewModel.updateStemLevels { it.copy(bass = v) } }
                    StemFaderCard("Other", stems.other, seed = 4) { v -> viewModel.updateStemLevels { it.copy(other = v) } }

                    StudioPrimaryButton(
                        text = "Open Demucs Stem Separator",
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        onClick = {
                            FreeRunnersCatalog.byId("hf-demucs")?.url?.let(viewModel::openExternalUrl)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("open_demucs_button"),
                    )
                }
            }
        }
    }
}

@Composable
private fun StemFaderCard(
    name: String,
    level: Float,
    seed: Int,
    onChange: (Float) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CrimsonBackground.copy(alpha = 0.55f))
            .border(1.dp, CrimsonBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text("${level.toInt()}%", style = MaterialTheme.typography.bodySmall, color = CrimsonPrimary)
        }
        // Stylized waveform bars scaled by stem level
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(CrimsonPrimary.copy(alpha = 0.1f))
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val scale = (level / 100f).coerceIn(0.15f, 1f)
            repeat(24) { idx ->
                val rawH = 0.25f + (((idx * 17 + seed * 23) % 75) / 100f)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height((26f * rawH * scale).dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(CrimsonPrimary.copy(alpha = 0.72f)),
                )
            }
        }
        StudioSliderControl(
            label = "Level",
            value = level,
            valueDisplay = "${level.toInt()}%",
            onValueChange = onChange,
        )
    }
}

@Composable
private fun EqCurveCard(
    eqLow: Float,
    eqMid: Float,
    eqHigh: Float,
    onSelectPreset: (String) -> Unit,
) {
    val presets = remember {
        listOf(
            "universal_lufs" to "Universal -14 LUFS",
            "fire_punch" to "Fire Punch",
            "tape_clarity" to "Tape Clarity",
            "spatial_warmth" to "Spatial Warmth",
            "sub_club" to "Sub Club",
            "flat" to "Reset Flat",
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .border(1.dp, CrimsonBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("3-BAND EQ CURVE", style = MaterialTheme.typography.labelMedium, color = CrimsonGold)
            Text(
                text = "L ${"%.1f".format(eqLow)} · M ${"%.1f".format(eqMid)} · H ${"%.1f".format(eqHigh)} dB",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(CrimsonBackground.copy(alpha = 0.55f)),
        ) {
            val w = size.width
            val h = size.height
            val midY = h * 0.5f

            // Reference grid
            drawLine(Color.White.copy(alpha = 0.14f), Offset(0f, midY), Offset(w, midY), strokeWidth = 1.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.08f), Offset(w * 0.25f, 0f), Offset(w * 0.25f, h), strokeWidth = 1.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.08f), Offset(w * 0.50f, 0f), Offset(w * 0.50f, h), strokeWidth = 1.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.08f), Offset(w * 0.75f, 0f), Offset(w * 0.75f, h), strokeWidth = 1.dp.toPx())

            fun dbToY(db: Float): Float = (midY - (db / 12f) * (h * 0.36f)).coerceIn(8f, h - 8f)
            val yLow = dbToY(eqLow)
            val yMid = dbToY(eqMid)
            val yHigh = dbToY(eqHigh)

            val curve = Path().apply {
                moveTo(0f, yLow)
                cubicTo(w * 0.18f, yLow, w * 0.32f, yMid, w * 0.50f, yMid)
                cubicTo(w * 0.68f, yMid, w * 0.82f, yHigh, w, yHigh)
            }
            val fill = Path().apply {
                addPath(curve)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = fill,
                brush = Brush.verticalGradient(listOf(CrimsonPrimary.copy(alpha = 0.34f), Color.Transparent)),
            )
            drawPath(
                path = curve,
                brush = Brush.horizontalGradient(listOf(CrimsonEmber, CrimsonPrimary, CrimsonGold)),
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
            )
            listOf(w * 0.12f to yLow, w * 0.50f to yMid, w * 0.88f to yHigh).forEach { (px, py) ->
                drawCircle(color = CrimsonGold, radius = 4.dp.toPx(), center = Offset(px, py))
                drawCircle(color = Color.Black, radius = 1.8.dp.toPx(), center = Offset(px, py))
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            presets.forEach { (id, label) ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CrimsonSecondary.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, CrimsonBorder),
                    modifier = Modifier
                        .clickable { onSelectPreset(id) }
                        .testTag("mix_preset_$id"),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiLaneDawOverview(stems: com.littleredbigstudio.model.StemLevels) {
    val lanes = listOf(
        Triple("VOCALS", stems.vocals, CrimsonPrimary),
        Triple("DRUMS", stems.drums, CrimsonGold),
        Triple("BASS", stems.bass, CrimsonEmber),
        Triple("OTHER", stems.other, Color(0xFFB38890)),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .border(1.dp, CrimsonBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("MIX LAB MULTI-LANE OVERVIEW", style = MaterialTheme.typography.labelMedium, color = CrimsonGold)
        lanes.forEachIndexed { laneIdx, (label, pct, tint) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = tint,
                    modifier = Modifier.width(56.dp),
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(18.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(tint.copy(alpha = 0.12f))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val scale = (pct / 100f).coerceIn(0.18f, 1f)
                    repeat(28) { i ->
                        val hFrac = (0.3f + (((i * 19 + laneIdx * 31) % 70) / 100f)) * scale
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height((14f * hFrac).dp)
                                .clip(RoundedCornerShape(1.dp))
                                .background(tint.copy(alpha = 0.85f)),
                        )
                    }
                }
                Text(
                    text = "${pct.toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.width(34.dp),
                )
            }
        }
    }
}

