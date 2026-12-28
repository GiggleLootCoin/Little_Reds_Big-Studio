package com.littleredbigstudio.ui.vault

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.littleredbigstudio.R
import com.littleredbigstudio.data.StudioRepository
import com.littleredbigstudio.model.CollaboratorSplit
import com.littleredbigstudio.ui.StudioUiState
import com.littleredbigstudio.ui.StudioViewModel
import com.littleredbigstudio.ui.components.GlassCard
import com.littleredbigstudio.ui.components.StudioChip
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.components.StudioNote
import com.littleredbigstudio.ui.components.StudioPrimaryButton
import com.littleredbigstudio.ui.theme.ALL_STUDIO_PALETTES
import com.littleredbigstudio.ui.theme.LocalStudioPalette
import com.littleredbigstudio.ui.theme.StudioHaptics
import com.littleredbigstudio.vault.VaultCryptoPdfHelper
import java.util.UUID

/**
 * The Release Vault & Visual Identity Pack Studio:
 * - Real SHA-256 Proof of Authorship sealing
 * - Collaborator Split Sheet editor (100% validation)
 * - Native Android PdfDocument Certificate & Split Sheet export
 * - Release Identity Pack (1:1 Cover, 16:9 Thumbnail, 9:16 Shorts preview + SEO copy)
 * - Dynamic Room Lighting Palette & OLED True-Black studio toggle
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReleaseVaultScreen(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val palette = LocalStudioPalette.current
    val activeProject = remember(uiState.studio) { StudioRepository.projectFromActiveMirror(uiState.studio) }
    val cert = uiState.studio.vaultCertificate

    val splits = remember(cert?.id) {
        mutableStateListOf<CollaboratorSplit>().apply {
            val existingSplits = cert?.splits
            if (!existingSplits.isNullOrEmpty()) {
                addAll(existingSplits)
            } else {
                add(
                    CollaboratorSplit(
                        id = "owner-split",
                        name = uiState.studio.profile.displayName.ifBlank { "Independent Creator" },
                        role = "Artist / Writer / Master Owner",
                        percentage = 100f,
                    ),
                )
            }
        }
    }

    var isrcInput by remember(cert?.isrcCode) { mutableStateOf(cert?.isrcCode.orEmpty()) }
    var collabName by remember { mutableStateOf("") }
    var collabRole by remember { mutableStateOf("Producer") }
    var collabPct by remember { mutableStateOf("20") }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val totalSplit = splits.sumOf { it.percentage.toDouble() }.toFloat()
    val splitsValid = kotlin.math.abs(totalSplit - 100f) <= 0.1f

    val coverRes = if (uiState.studio.selectedCoverStyleId == "crimson_vinyl") {
        R.drawable.img_cover_vinyl
    } else {
        R.drawable.img_cover_sample
    }

    Box(modifier = modifier.fillMaxSize().background(palette.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.85f))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("vault_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("YOU OWN YOUR MASTERS", style = MaterialTheme.typography.labelMedium, color = palette.gold)
                    Text("The Release Vault", style = MaterialTheme.typography.titleLarge, color = Color.White)
                }
                if (cert != null) StudioChip("SEALED", highlighted = true)
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Hero Vault Door Banner
                item(key = "vault_hero") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color.Black,
                        border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().height(176.dp),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            val preview = if (LocalInspectionMode.current) painterResource(R.drawable.img_vault_door) else null
                            AsyncImage(
                                model = R.drawable.img_vault_door,
                                contentDescription = "Release Vault door",
                                placeholder = preview,
                                error = preview,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().alpha(0.72f),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color.Black.copy(alpha = 0.90f), Color.Black.copy(alpha = 0.35f)),
                                        ),
                                    ),
                            )
                            Column(
                                modifier = Modifier.align(Alignment.CenterStart).padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text("CRYPTOGRAPHIC PROOF + PDF", style = MaterialTheme.typography.labelMedium, color = palette.gold)
                                Text(
                                    activeProject.title.ifBlank { activeProject.name },
                                    style = MaterialTheme.typography.displayMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "Stamp SHA-256 authorship, verify 100% splits, export a formal PDF certificate.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.80f),
                                )
                            }
                        }
                    }
                }

                // SHA-256 Proof & Split Sheet Editor
                item(key = "vault_splits") {
                    GlassCard(borderColor = palette.gold.copy(alpha = 0.42f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = palette.gold)
                            Text("MASTER OWNERSHIP & SPLITS", style = MaterialTheme.typography.labelMedium, color = palette.gold)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = isrcInput,
                            onValueChange = { isrcInput = it },
                            label = { Text("ISRC / Catalog Code (optional)") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.primary, unfocusedBorderColor = palette.border),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        splits.forEach { sp ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black.copy(alpha = 0.48f))
                                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sp.name, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                    Text(sp.role, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("${"%.1f".format(sp.percentage)}%", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = palette.gold)
                                if (splits.size > 1) {
                                    IconButton(onClick = { splits.removeAll { it.id == sp.id } }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Remove collaborator", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = collabName,
                                onValueChange = { collabName = it },
                                label = { Text("Collaborator") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.primary, unfocusedBorderColor = palette.border),
                            )
                            OutlinedTextField(
                                value = collabPct,
                                onValueChange = { collabPct = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text("%") },
                                singleLine = true,
                                modifier = Modifier.weight(0.55f),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.primary, unfocusedBorderColor = palette.border),
                            )
                            IconButton(
                                onClick = {
                                    val pct = collabPct.toFloatOrNull() ?: 0f
                                    if (collabName.isNotBlank() && pct > 0f && pct <= 100f) {
                                        splits.add(CollaboratorSplit(UUID.randomUUID().toString(), collabName.trim(), collabRole, pct))
                                        collabName = ""
                                    }
                                },
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Add collaborator", tint = palette.gold)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (splitsValid) "Split total: 100.0% — Ready to seal" else "Split total: ${"%.1f".format(totalSplit)}% — Adjust to equal 100%",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (splitsValid) palette.gold else palette.primary,
                        )
                        Spacer(Modifier.height(10.dp))
                        StudioPrimaryButton(
                            text = if (cert != null) "Re-Seal SHA-256 Authorship Proof" else "Seal SHA-256 Authorship Proof",
                            icon = Icons.Filled.Verified,
                            enabled = splitsValid,
                            onClick = {
                                StudioHaptics.checkpointSaved(context)
                                viewModel.sealVaultCertificate(isrcInput.trim(), splits.toList())
                                statusMessage = "Cryptographic SHA-256 proof sealed on device."
                            },
                            modifier = Modifier.fillMaxWidth().testTag("vault_seal_button"),
                        )

                        if (cert != null) {
                            Spacer(Modifier.height(10.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black.copy(alpha = 0.7f))
                                    .border(1.dp, palette.gold.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = palette.gold, modifier = Modifier.size(16.dp))
                                    Text("SEALED SHA-256 FINGERPRINT", style = MaterialTheme.typography.labelSmall, color = palette.gold)
                                }
                                Text(
                                    cert.sha256Hash,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = Color.White.copy(alpha = 0.9f),
                                )
                                StudioGhostButton(
                                    text = "Export Certificate & Split Sheet PDF",
                                    icon = Icons.Filled.PictureAsPdf,
                                    onClick = {
                                        runCatching {
                                            val pdfFile = VaultCryptoPdfHelper.generateCertificatePdf(
                                                context = context,
                                                creatorName = uiState.studio.profile.displayName.ifBlank { "Independent Creator" },
                                                certificate = cert,
                                                project = activeProject,
                                            )
                                            VaultCryptoPdfHelper.sharePdf(context, pdfFile, activeProject.title.ifBlank { activeProject.name })
                                            statusMessage = "Certificate PDF generated and ready to share."
                                        }.onFailure { err ->
                                            statusMessage = "PDF export failed: ${err.localizedMessage}"
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("vault_export_pdf_button"),
                                )
                            }
                        }
                        if (!statusMessage.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            StudioNote(statusMessage.orEmpty())
                        }
                    }
                }

                // One-Tap Release Identity Pack (Cover / Thumbnail / Shorts Canvas)
                item(key = "identity_pack") {
                    GlassCard(borderColor = palette.primary.copy(alpha = 0.42f)) {
                        Text("RELEASE IDENTITY PACK", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                        Text("Cohesive cover, YouTube thumbnail & Shorts canvas.", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            CoverOptionTile(
                                label = "Forbidden Fruit",
                                imageRes = R.drawable.img_cover_sample,
                                selected = uiState.studio.selectedCoverStyleId != "crimson_vinyl",
                                onClick = { viewModel.selectCoverStyle("forbidden_fruit") },
                                modifier = Modifier.weight(1f),
                            )
                            CoverOptionTile(
                                label = "Crown Vinyl",
                                imageRes = R.drawable.img_cover_vinyl,
                                selected = uiState.studio.selectedCoverStyleId == "crimson_vinyl",
                                onClick = { viewModel.selectCoverStyle("crimson_vinyl") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        // Live 16:9 YouTube Thumbnail mockup preview
                        val previewTitle = activeProject.title.ifBlank { activeProject.name }.uppercase()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.5.dp, palette.gold.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                        ) {
                            AsyncImage(
                                model = coverRes,
                                contentDescription = "YouTube thumbnail mockup",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent))),
                            )
                            Column(
                                modifier = Modifier.align(Alignment.CenterStart).padding(16.dp).fillMaxWidth(0.66f),
                            ) {
                                Text("OFFICIAL RELEASE", style = MaterialTheme.typography.labelSmall, color = palette.gold)
                                Text(previewTitle, style = MaterialTheme.typography.displayMedium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(uiState.studio.profile.displayName, style = MaterialTheme.typography.bodySmall, color = palette.primary)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        StudioPrimaryButton(
                            text = "Share Complete Release Pack",
                            icon = Icons.Filled.Share,
                            onClick = {
                                val yt = uiState.studio.youtubePrep
                                val pack = buildString {
                                    appendLine("RELEASE PACK — $previewTitle")
                                    appendLine("Artist: ${uiState.studio.profile.displayName}")
                                    appendLine("Cover Direction: ${if (uiState.studio.selectedCoverStyleId == "crimson_vinyl") "Crown on Obsidian Vinyl" else "Obsidian Macro Realism"}")
                                    appendLine("BPM: ${activeProject.bpm} | Aspect: ${activeProject.aspectRatio}")
                                    if (cert != null) appendLine("SHA-256 Authorship Seal: ${cert.sha256Hash}")
                                    if (yt.videoTitle.isNotBlank()) appendLine("\nYouTube Title: ${yt.videoTitle}")
                                    if (yt.description.isNotBlank()) appendLine("\nDescription:\n${yt.description}")
                                    if (yt.tags.isNotBlank()) appendLine("\nTags: ${yt.tags}")
                                    appendLine("\nPinned Comment: Big Smile Culture — what lyric hit you hardest? Drop your timestamp below!")
                                }
                                viewModel.shareText("Release Identity Pack — $previewTitle", pack)
                            },
                            modifier = Modifier.fillMaxWidth().testTag("vault_share_pack_button"),
                        )
                    }
                }

                // Dynamic Room Lighting Palette & OLED True-Black Mode
                item(key = "room_lighting") {
                    GlassCard(borderColor = palette.border) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Palette, contentDescription = null, tint = palette.primary)
                            Text("ROOM LIGHTING & OLED CRAFT", style = MaterialTheme.typography.labelMedium, color = palette.gold)
                        }
                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ALL_STUDIO_PALETTES.forEach { pal ->
                                val active = uiState.studio.roomPaletteId == pal.id
                                Surface(
                                    shape = CircleShape,
                                    color = if (active) pal.primary.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.55f),
                                    border = BorderStroke(1.5.dp, if (active) pal.gold else pal.border),
                                    modifier = Modifier
                                        .clickable { viewModel.setRoomPalette(pal.id) }
                                        .testTag("palette_chip_${pal.id}"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(pal.primary))
                                        Text(pal.label, style = MaterialTheme.typography.labelMedium, color = Color.White)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.DarkMode, contentDescription = null, tint = palette.gold)
                                Column {
                                    Text("OLED True-Black Mode", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                    Text("Pure #000000 darkroom glass & lower battery draw.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Switch(
                                checked = uiState.studio.oledTrueBlack,
                                onCheckedChange = viewModel::setOledTrueBlack,
                                colors = SwitchDefaults.colors(checkedThumbColor = palette.gold, checkedTrackColor = palette.primary),
                                modifier = Modifier.testTag("oled_mode_switch"),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverOptionTile(
    label: String,
    imageRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStudioPalette.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Black,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) palette.gold else palette.border),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AsyncImage(
                model = imageRes,
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) palette.gold else Color.White,
                modifier = Modifier.padding(vertical = 6.dp),
            )
        }
    }
}
