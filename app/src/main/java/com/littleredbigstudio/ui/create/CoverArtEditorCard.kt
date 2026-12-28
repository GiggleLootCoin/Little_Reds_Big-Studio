package com.littleredbigstudio.ui.create

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.littleredbigstudio.data.StudioExportHelper
import com.littleredbigstudio.ui.StudioUiState
import com.littleredbigstudio.ui.StudioViewModel
import com.littleredbigstudio.ui.components.GlassCard
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.components.StudioNote
import com.littleredbigstudio.ui.components.StudioPrimaryButton
import com.littleredbigstudio.ui.theme.CrimsonBackground
import com.littleredbigstudio.ui.theme.CrimsonBorder
import com.littleredbigstudio.ui.theme.CrimsonDestructive
import com.littleredbigstudio.ui.theme.CrimsonGold
import com.littleredbigstudio.ui.theme.CrimsonPrimary
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoverArtEditorCard(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val versions = uiState.studio.coverVersions
    val activeCover = versions.firstOrNull { it.id == uiState.studio.activeCoverVersionId } ?: versions.firstOrNull()

    var artPromptInput by remember { mutableStateOf("") }
    var remixInput by remember { mutableStateOf("") }
    var exportAsJpeg by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.importCustomCoverImage(uri)
        }
    }

    val coverSaveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(if (exportAsJpeg) "image/jpeg" else "image/png"),
    ) { destUri ->
        val cv = activeCover ?: return@rememberLauncherForActivityResult
        if (destUri != null) {
            val tmp = File(context.cacheDir, if (exportAsJpeg) "export_cover.jpg" else "export_cover.png")
            val exported = StudioExportHelper.exportCoverImage(context, cv, asJpeg = exportAsJpeg, outFile = tmp)
            if (exported != null) {
                StudioExportHelper.writeFileToSafDestination(context, exported, destUri)
                exported.delete()
            }
        }
    }

    // Live non-destructive preview bitmap with typography overlay
    val compositedPreview = remember(
        activeCover?.imagePath,
        activeCover?.titleOverlay,
        activeCover?.subtitleOverlay,
        activeCover?.fontStyle,
        activeCover?.textColorHex,
        activeCover?.textPosition,
    ) {
        val cv = activeCover ?: return@remember null
        val base = BitmapFactory.decodeFile(cv.imagePath) ?: return@remember null
        try {
            StudioExportHelper.renderCoverWithTypography(
                baseBitmap = base,
                titleText = cv.titleOverlay,
                subtitleText = cv.subtitleOverlay,
                fontStyle = cv.fontStyle,
                textColorHex = cv.textColorHex,
                textPosition = cv.textPosition,
            ).asImageBitmap()
        } finally {
            base.recycle()
        }
    }

    GlassCard(
        modifier = modifier,
        borderColor = CrimsonGold.copy(alpha = 0.45f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.Icon(Icons.Filled.Palette, contentDescription = null, tint = CrimsonGold)
            Column(modifier = Modifier.weight(1f)) {
                Text("REAL AI COVER ART & STUDIO EDITOR", style = MaterialTheme.typography.labelMedium, color = CrimsonGold)
                Text("Square 1:1 Vinyl Artwork", style = MaterialTheme.typography.titleMedium)
            }
        }
        Spacer(Modifier.height(10.dp))

        // Square Preview Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(CrimsonBackground)
                .border(1.dp, CrimsonBorder, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (compositedPreview != null) {
                Image(
                    bitmap = compositedPreview,
                    contentDescription = "Square song cover artwork preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    androidx.compose.material3.Icon(Icons.Filled.Image, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(40.dp))
                    Text(
                        text = "Generate real Gemini artwork or pick a custom photo from your device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (uiState.coverArtBusy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = CrimsonGold)
                        Text("Rendering square cover via Gemini Image…", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }
            }
        }

        if (!uiState.coverArtError.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = CrimsonDestructive.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, CrimsonDestructive),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Image error: ${uiState.coverArtError}",
                    style = MaterialTheme.typography.bodySmall,
                    color = CrimsonDestructive,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = artPromptInput,
            onValueChange = { artPromptInput = it },
            label = { Text("Custom cover visual direction (optional)") },
            placeholder = { Text("Uses your Song Direction & Title by default…") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
            modifier = Modifier.fillMaxWidth().testTag("cover_visual_prompt_input"),
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            StudioPrimaryButton(
                text = if (uiState.coverArtBusy) "Generating…" else "Generate Cover Art",
                icon = Icons.Filled.AutoAwesome,
                enabled = !uiState.coverArtBusy,
                onClick = { viewModel.generateCoverArtWithGemini(artPromptInput) },
                modifier = Modifier.weight(1f).testTag("generate_cover_art_button"),
            )
            StudioGhostButton(
                text = "Custom Photo",
                icon = Icons.Filled.PhotoLibrary,
                onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.weight(1f).testTag("pick_custom_cover_button"),
            )
        }

        if (versions.size > 1) {
            Spacer(Modifier.height(10.dp))
            Text("SAVED COVER VERSIONS (${versions.size})", style = MaterialTheme.typography.labelSmall, color = CrimsonGold)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                versions.forEach { cv ->
                    val selected = cv.id == activeCover?.id
                    AsyncImage(
                        model = File(cv.imagePath),
                        contentDescription = cv.titleOverlay,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(if (selected) 2.dp else 1.dp, if (selected) CrimsonGold else CrimsonBorder, RoundedCornerShape(10.dp))
                            .clickable { viewModel.selectCoverVersion(cv.id) },
                    )
                }
            }
        }

        if (activeCover != null) {
            Spacer(Modifier.height(12.dp))
            Text("NON-DESTRUCTIVE TITLE & TYPOGRAPHY EDITOR", style = MaterialTheme.typography.labelMedium, color = CrimsonPrimary)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = activeCover.titleOverlay,
                onValueChange = { t -> viewModel.updateActiveCoverOverlay { it.copy(titleOverlay = t) } },
                label = { Text("Cover Title Text") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                modifier = Modifier.fillMaxWidth().testTag("cover_title_overlay_input"),
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = activeCover.subtitleOverlay,
                onValueChange = { sub -> viewModel.updateActiveCoverOverlay { it.copy(subtitleOverlay = sub) } },
                label = { Text("Artist / Subtitle") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("cinzel" to "Editorial Serif", "outfit" to "Modern Sans").forEach { (key, label) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (activeCover.fontStyle == key) CrimsonPrimary.copy(alpha = 0.25f) else CrimsonBackground,
                        border = BorderStroke(1.dp, if (activeCover.fontStyle == key) CrimsonGold else CrimsonBorder),
                        modifier = Modifier
                            .clickable { viewModel.updateActiveCoverOverlay { it.copy(fontStyle = key) } },
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                listOf("TOP", "CENTER", "BOTTOM").forEach { pos ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (activeCover.textPosition == pos) CrimsonPrimary.copy(alpha = 0.25f) else CrimsonBackground,
                        border = BorderStroke(1.dp, if (activeCover.textPosition == pos) CrimsonGold else CrimsonBorder),
                        modifier = Modifier
                            .clickable { viewModel.updateActiveCoverOverlay { it.copy(textPosition = pos) } },
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        ) {
                            Text(pos, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Color:", style = MaterialTheme.typography.labelSmall)
                listOf("#FFD166" to Color(0xFFFFD166), "#FFFFFF" to Color.White, "#E63946" to CrimsonPrimary, "#FF7A59" to Color(0xFFFF7A59)).forEach { (hex, c) ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { viewModel.updateActiveCoverOverlay { it.copy(textColorHex = hex) } },
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = c,
                            border = BorderStroke(if (activeCover.textColorHex == hex) 2.5.dp else 1.dp, Color.White),
                            modifier = Modifier.size(30.dp),
                        ) {}
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = remixInput,
                    onValueChange = { remixInput = it },
                    label = { Text("AI Remix / Edit existing artwork") },
                    placeholder = { Text("e.g. add glowing embers & gold mist") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                    modifier = Modifier.weight(1f),
                )
                StudioGhostButton(
                    text = "Remix",
                    enabled = !uiState.coverArtBusy && remixInput.isNotBlank(),
                    onClick = {
                        viewModel.remixActiveCoverWithGemini(remixInput)
                        remixInput = ""
                    },
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StudioGhostButton(
                    text = "Download PNG",
                    icon = Icons.Filled.Download,
                    onClick = {
                        exportAsJpeg = false
                        val safeName = activeCover.titleOverlay.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "cover_art" }
                        coverSaveLauncher.launch("${safeName}.png")
                    },
                    modifier = Modifier.weight(1f).testTag("export_cover_png_button"),
                )
                StudioGhostButton(
                    text = "JPEG",
                    icon = Icons.Filled.Download,
                    onClick = {
                        exportAsJpeg = true
                        val safeName = activeCover.titleOverlay.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "cover_art" }
                        coverSaveLauncher.launch("${safeName}.jpg")
                    },
                    modifier = Modifier.weight(1f).testTag("export_cover_jpg_button"),
                )
                StudioGhostButton(
                    text = "Share",
                    icon = Icons.Filled.Share,
                    onClick = {
                        val tmp = File(StudioExportHelper.exportDir(context), "shared_cover.png")
                        StudioExportHelper.exportCoverImage(context, activeCover, asJpeg = false, outFile = tmp)?.let {
                            StudioExportHelper.shareExportFile(context, it, "image/png", activeCover.titleOverlay)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Spacer(Modifier.height(8.dp))
            StudioNote("No cover generated yet. Buddy uses Gemini (${com.littleredbigstudio.data.BuddyAiRepository.IMAGE_MODEL}) to generate authentic square album art with live non-destructive title editing.")
        }
    }
}
