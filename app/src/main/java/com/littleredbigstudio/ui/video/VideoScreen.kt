package com.littleredbigstudio.ui.video

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.littleredbigstudio.data.StudioExportHelper
import com.littleredbigstudio.model.FreeRunnersCatalog
import com.littleredbigstudio.ui.StudioUiState
import com.littleredbigstudio.ui.StudioViewModel
import com.littleredbigstudio.ui.components.CollapsibleStudioPanel
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.components.StudioNote
import com.littleredbigstudio.ui.components.StudioPrimaryButton
import com.littleredbigstudio.ui.components.StudioReadout
import com.littleredbigstudio.ui.components.StudioSliderControl
import com.littleredbigstudio.ui.theme.CrimsonBackground
import com.littleredbigstudio.ui.theme.CrimsonBorder
import com.littleredbigstudio.ui.theme.CrimsonGold
import com.littleredbigstudio.ui.theme.CrimsonPrimary
import com.littleredbigstudio.ui.theme.CrimsonSecondary
import java.io.File

@Composable
fun VideoScreen(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    beatPulse: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var pendingSaveMp4 by remember { mutableStateOf<File?>(null) }
    val mp4SaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4"),
    ) { destUri: Uri? ->
        val src = pendingSaveMp4
        if (destUri != null && src != null) {
            StudioExportHelper.writeFileToSafDestination(context, src, destUri)
        }
    }
    var storyboardExpanded by remember { mutableStateOf(true) }
    var videoExpanded by remember { mutableStateOf(true) }
    var seoExpanded by remember { mutableStateOf(true) }

    LaunchedEffect(uiState.openPanelRequest) {
        when (uiState.openPanelRequest) {
            "automated-storyboarding" -> {
                storyboardExpanded = true
                viewModel.clearOpenPanelRequest()
            }
            "full-music-video" -> {
                videoExpanded = true
                viewModel.clearOpenPanelRequest()
            }
            "youtube-workspace" -> {
                seoExpanded = true
                viewModel.clearOpenPanelRequest()
            }
        }
    }

    val ratios = listOf("16:9", "9:16", "1:1")
    val yt = uiState.studio.youtubePrep

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "storyboard_panel") {
                CollapsibleStudioPanel(
                    eyebrow = "Music Video Production",
                    title = "Storyboard & Scene Timeline",
                    icon = Icons.Filled.MovieCreation,
                    expanded = storyboardExpanded,
                    onToggle = { storyboardExpanded = !storyboardExpanded },
                ) {
                    Text(
                        text = "Generate structured beat-aligned scenes with Buddy AI (or use Offline Template), choosing your release aspect ratio.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ratios.forEach { ratio ->
                            FilterChip(
                                selected = uiState.studio.aspectRatio == ratio,
                                onClick = { viewModel.updateAspectRatio(ratio) },
                                label = {
                                    Text(
                                        when (ratio) {
                                            "16:9" -> "16:9 YouTube"
                                            "9:16" -> "9:16 Shorts"
                                            else -> "1:1 Square"
                                        },
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonPrimary.copy(alpha = 0.28f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = uiState.studio.title,
                        onValueChange = viewModel::updateTitle,
                        label = { Text("Track title") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CrimsonPrimary,
                            unfocusedBorderColor = CrimsonBorder,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("video_title_input"),
                    )
                    OutlinedTextField(
                        value = uiState.studio.direction,
                        onValueChange = viewModel::updateDirection,
                        label = { Text("Visual direction") },
                        placeholder = { Text("Obsidian stage, crimson rim light, slow tracking shots…") },
                        minLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CrimsonPrimary,
                            unfocusedBorderColor = CrimsonBorder,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("video_direction_input"),
                    )
                    StudioSliderControl(
                        label = "Scenes",
                        value = uiState.studio.sceneCount.toFloat(),
                        valueDisplay = "${uiState.studio.sceneCount}",
                        valueRange = 3f..24f,
                        onValueChange = { viewModel.updateSceneCount(it.toInt()) },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioPrimaryButton(
                            text = if (uiState.storyboardBusy) "Generating…" else "Buddy AI Storyboard",
                            icon = Icons.Filled.AutoAwesome,
                            enabled = !uiState.storyboardBusy,
                            onClick = viewModel::buildStoryboardWithBuddy,
                            modifier = Modifier.weight(1f).testTag("ai_storyboard_button"),
                        )
                        StudioGhostButton(
                            text = "Offline Template",
                            icon = Icons.Filled.MovieCreation,
                            onClick = viewModel::buildStoryboardLocally,
                            modifier = Modifier.weight(1f).testTag("build_storyboard_button"),
                        )
                    }
                    if (!uiState.videoStatus.isNullOrBlank()) {
                        StudioNote(uiState.videoStatus.orEmpty())
                    }
                    AnimaticPlayerCard(
                        title = uiState.studio.title,
                        lyrics = uiState.studio.lyrics,
                        scenes = uiState.studio.storyboardScenes,
                        aspectRatio = uiState.studio.aspectRatio,
                        coverStyleId = uiState.studio.selectedCoverStyleId,
                        beatPulse = beatPulse,
                    )
                    if (uiState.studio.storyboardScenes.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            uiState.studio.storyboardScenes.forEach { scene ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = CrimsonBackground.copy(alpha = 0.72f),
                                    border = BorderStroke(1.dp, CrimsonBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Scene ${scene.number} · ${scene.shotType}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                            Text(scene.timestampLabel, style = MaterialTheme.typography.labelSmall, color = CrimsonGold)
                                        }
                                        Text(scene.action, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                        Text("Light: ${scene.lighting}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            StudioGhostButton(
                                text = "Share Full Storyboard",
                                icon = Icons.Filled.Share,
                                onClick = {
                                    viewModel.shareText(
                                        uiState.studio.title.ifBlank { "Studio Storyboard" },
                                        uiState.studio.storyboard,
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            item(key = "video_generator_panel") {
                CollapsibleStudioPanel(
                    eyebrow = "Open Video Runners",
                    title = "Full Music Video Generator",
                    icon = Icons.Filled.Movie,
                    expanded = videoExpanded,
                    onToggle = { videoExpanded = !videoExpanded },
                ) {
                    Text(
                        text = "Export a real native H.264 .MP4 lyric & spectrum music video using your cover art and master audio right on device (\$0), or open external open-compute GPU runners for AI diffusion video.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioReadout(
                            "Song",
                            uiState.studio.audioName ?: "Not loaded",
                            modifier = Modifier.weight(1f),
                        )
                        StudioReadout(
                            "Aspect",
                            uiState.studio.aspectRatio,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    StudioPrimaryButton(
                        text = if (uiState.videoExportBusy) {
                            "Encoding .MP4 (${(uiState.videoExportProgress * 100).toInt()}%)…"
                        } else {
                            "Render Real .MP4 Music Video"
                        },
                        icon = Icons.Filled.Movie,
                        enabled = !uiState.videoExportBusy,
                        onClick = viewModel::exportMusicVideoMp4,
                        modifier = Modifier.fillMaxWidth().testTag("render_mp4_video_button"),
                    )
                    if (uiState.videoExportBusy) {
                        LinearProgressIndicator(
                            progress = { uiState.videoExportProgress.coerceIn(0f, 1f) },
                            color = CrimsonGold,
                            trackColor = CrimsonSecondary,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        )
                    }
                    val exportedMp4 = uiState.studio.lastExportedVideoPath?.let(::File)?.takeIf { it.exists() }
                    if (exportedMp4 != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StudioGhostButton(
                                text = "Save .MP4",
                                icon = Icons.Filled.Download,
                                onClick = {
                                    pendingSaveMp4 = exportedMp4
                                    mp4SaveLauncher.launch(exportedMp4.name)
                                },
                                modifier = Modifier.weight(1f).testTag("save_mp4_video_button"),
                            )
                            StudioGhostButton(
                                text = "Share .MP4",
                                icon = Icons.Filled.Share,
                                onClick = {
                                    StudioExportHelper.shareExportFile(
                                        context,
                                        exportedMp4,
                                        "video/mp4",
                                        uiState.studio.title.ifBlank { "Music Video" },
                                    )
                                },
                                modifier = Modifier.weight(1f).testTag("share_mp4_video_button"),
                            )
                        }
                    }
                    StudioGhostButton(
                        text = "Open Wan 2.2 Video Engine",
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        onClick = {
                            FreeRunnersCatalog.byId("hf-wan22-fast-preview")?.url?.let(viewModel::openExternalUrl)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("open_wan_video_button"),
                    )
                    StudioGhostButton(
                        text = "Generate Cover Artwork (Z-Image)",
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        onClick = {
                            FreeRunnersCatalog.byId("hf-zimage-turbo")?.url?.let(viewModel::openExternalUrl)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("open_zimage_button"),
                    )
                }
            }

            item(key = "seo_panel") {
                CollapsibleStudioPanel(
                    eyebrow = "YouTube Partner Programme",
                    title = "YouTube & Creator Workspace",
                    icon = Icons.Filled.PlayCircle,
                    expanded = seoExpanded,
                    onToggle = { seoExpanded = !seoExpanded },
                ) {
                    Text(
                        text = "Build titles, descriptions, tags, intro hook scripts, and obsidian/crimson thumbnail briefs directly inside your project.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    StudioPrimaryButton(
                        text = if (uiState.youtubeBusy) "Generating Kit…" else "Generate YouTube Kit with Buddy AI",
                        icon = Icons.Filled.AutoAwesome,
                        enabled = !uiState.youtubeBusy,
                        onClick = viewModel::generateYouTubeKitWithBuddy,
                        modifier = Modifier.fillMaxWidth().testTag("generate_youtube_kit_button"),
                    )
                    RetentionOverlayCard(
                        importedPoints = uiState.studio.retentionPoints,
                        onImportCsvPoints = viewModel::saveRetentionPoints,
                    )
                    OutlinedTextField(
                        value = yt.videoTitle,
                        onValueChange = { v -> viewModel.updateYouTubePrep { it.copy(videoTitle = v) } },
                        label = { Text("Video title") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = yt.description,
                        onValueChange = { v -> viewModel.updateYouTubePrep { it.copy(description = v) } },
                        label = { Text("Description") },
                        minLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = yt.tags,
                        onValueChange = { v -> viewModel.updateYouTubePrep { it.copy(tags = v) } },
                        label = { Text("Tags / Hashtags") },
                        minLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = yt.hookScript,
                        onValueChange = { v -> viewModel.updateYouTubePrep { it.copy(hookScript = v) } },
                        label = { Text("Opening 15-sec hook script") },
                        minLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = yt.thumbnailBrief,
                        onValueChange = { v -> viewModel.updateYouTubePrep { it.copy(thumbnailBrief = v) } },
                        label = { Text("Thumbnail art brief") },
                        minLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioGhostButton(
                            text = "Share Kit",
                            icon = Icons.Filled.Share,
                            onClick = {
                                val text = buildString {
                                    appendLine("TITLE: ${yt.videoTitle}")
                                    appendLine("\nDESCRIPTION:\n${yt.description}")
                                    appendLine("\nTAGS: ${yt.tags}")
                                    appendLine("\nHOOK SCRIPT:\n${yt.hookScript}")
                                    appendLine("\nTHUMBNAIL BRIEF:\n${yt.thumbnailBrief}")
                                }
                                viewModel.shareText("YouTube Release Kit", text)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        StudioGhostButton(
                            text = "Founder Channel",
                            icon = Icons.Filled.PlayCircle,
                            onClick = viewModel::openRedYouTubeChannel,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
