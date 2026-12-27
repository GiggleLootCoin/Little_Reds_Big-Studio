package com.littleredbigstudio.ui.mind

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.littleredbigstudio.R
import com.littleredbigstudio.model.MindNode
import com.littleredbigstudio.model.StudioTab
import com.littleredbigstudio.ui.StudioUiState
import com.littleredbigstudio.ui.StudioViewModel
import com.littleredbigstudio.ui.components.GlassCard
import com.littleredbigstudio.ui.components.StudioChip
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.components.StudioPrimaryButton
import com.littleredbigstudio.ui.theme.LocalStudioPalette
import com.littleredbigstudio.ui.theme.StudioHaptics
import kotlin.math.hypot
import kotlin.math.sin

private val DEFAULT_CONSTELLATION = listOf(
    MindNode("core_red", "Big Smile Culture", "Be kind, stay creative, protect your voice and peace while building lasting art.", "thinking", 0.50f, 0.48f, listOf("core_masters", "core_hook", "core_garden")),
    MindNode("core_masters", "You Own Your Masters", "Every vocal, stem, lyric, and story you create belongs 100% to you with full creative authorship.", "thinking", 0.22f, 0.26f, listOf("core_red", "core_cinema")),
    MindNode("core_hook", "First 8-Second Hook", "Catch listeners before the scroll with an undeniable vocal line or crimson visual contrast.", "hook", 0.78f, 0.28f, listOf("core_red", "core_chorus")),
    MindNode("core_garden", "Midnight Voice Seeds", "Raw 2 AM hummed melodies often carry more soul than polished studio starts.", "voice", 0.25f, 0.72f, listOf("core_red", "core_chorus")),
    MindNode("core_cinema", "Obsidian + Crimson Light", "Visual worlds steeped in velvet black, glossy ruby highlights, and warm candle gold.", "project", 0.76f, 0.74f, listOf("core_masters", "core_chorus")),
    MindNode("core_chorus", "Chorus Lift", "Strip drums one bar before the final chorus so the return hits with maximum heart.", "lyric", 0.52f, 0.82f, listOf("core_hook", "core_garden")),
)

/**
 * "The Mind of Red" — Interactive glowing crimson-and-gold constellation memory graph
 * mapping Red's creative principles, hooks, voice seeds, lyrics, and project stars.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MindOfRedScreen(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val palette = LocalStudioPalette.current
    val context = LocalContext.current
    val view = LocalView.current

    val allNodes = remember(uiState.studio.mindNodes, uiState.studio.projects) {
        val base = if (uiState.studio.mindNodes.isEmpty()) DEFAULT_CONSTELLATION else uiState.studio.mindNodes
        base
    }

    var selectedId by remember { mutableStateOf(allNodes.firstOrNull()?.id) }
    var weaveId by remember { mutableStateOf<String?>(null) }
    var newTitle by remember { mutableStateOf("") }
    var newBody by remember { mutableStateOf("") }
    var newCategory by remember { mutableStateOf("hook") }

    val selected = allNodes.find { it.id == selectedId } ?: allNodes.firstOrNull()
    val weaveNode = allNodes.find { it.id == weaveId }

    val infinite = rememberInfiniteTransition(label = "mind_stars")
    val twinkle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "star_twinkle",
    )

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        val bgPreview = if (LocalInspectionMode.current) painterResource(R.drawable.img_mind_cosmos) else null
        AsyncImage(
            model = R.drawable.img_mind_cosmos,
            contentDescription = "Cosmic constellation background",
            placeholder = bgPreview,
            error = bgPreview,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(0.75f),
        )

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("mind_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("CREATIVE CONSTELLATION", style = MaterialTheme.typography.labelMedium, color = palette.gold)
                    Text("Creative Constellation", style = MaterialTheme.typography.titleLarge, color = Color.White)
                }
                StudioChip("${allNodes.size} Stars", highlighted = true)
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "constellation_canvas") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp),
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF070203).copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.35f)),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(allNodes) {
                                        detectTapGestures { offset ->
                                            val hit = allNodes.minByOrNull { node ->
                                                val nx = node.x * size.width
                                                val ny = node.y * size.height
                                                hypot(nx - offset.x, ny - offset.y)
                                            }
                                            if (hit != null) {
                                                val dist = hypot(hit.x * size.width - offset.x, hit.y * size.height - offset.y)
                                                if (dist <= 95f) {
                                                    StudioHaptics.detentTick(view, context)
                                                    if (selectedId != null && selectedId != hit.id && weaveId == selectedId) {
                                                        weaveId = hit.id
                                                    } else {
                                                        selectedId = hit.id
                                                    }
                                                }
                                            }
                                        }
                                    },
                            ) {
                                val byId = allNodes.associateBy { it.id }

                                // Draw constellation threads
                                allNodes.forEach { src ->
                                    val p1 = Offset(src.x * size.width, src.y * size.height)
                                    src.connectedIds.forEach { targetId ->
                                        val dst = byId[targetId] ?: return@forEach
                                        val p2 = Offset(dst.x * size.width, dst.y * size.height)
                                        val highlighted = src.id == selectedId || dst.id == selectedId || src.id == weaveId || dst.id == weaveId
                                        drawLine(
                                            color = if (highlighted) palette.gold.copy(alpha = 0.72f) else palette.primary.copy(alpha = 0.32f),
                                            start = p1,
                                            end = p2,
                                            strokeWidth = if (highlighted) 2.5f else 1.3f,
                                            pathEffect = if (highlighted) null else PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                                        )
                                    }
                                }

                                // Draw glowing star nodes
                                allNodes.forEachIndexed { idx, node ->
                                    val pos = Offset(node.x * size.width, node.y * size.height)
                                    val isSel = node.id == selectedId
                                    val isWeave = node.id == weaveId
                                    val pulse = (sin((twinkle + idx * 0.9f).toDouble()).toFloat() + 1f) / 2f
                                    val starColor = when (node.category) {
                                        "thinking" -> palette.gold
                                        "hook" -> palette.primary
                                        "lyric" -> Color(0xFFFF6B57)
                                        "voice" -> Color(0xFFFF2E43)
                                        else -> palette.ember
                                    }
                                    val haloRadius = when {
                                        isSel -> 36f + pulse * 10f
                                        isWeave -> 30f + pulse * 8f
                                        else -> 20f + pulse * 5f
                                    }
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            listOf(starColor.copy(alpha = if (isSel) 0.58f else 0.35f), Color.Transparent),
                                            center = pos,
                                            radius = haloRadius,
                                        ),
                                        radius = haloRadius,
                                        center = pos,
                                    )
                                    drawCircle(
                                        color = if (isSel) Color.White else starColor,
                                        radius = if (isSel) 9.5f else 6.5f,
                                        center = pos,
                                    )
                                }
                            }
                            Text(
                                text = "Tap any star to inspect its creative link",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 10.dp),
                            )
                        }
                    }
                }

                // Selected star inspector
                if (selected != null) {
                    item(key = "selected_star") {
                        GlassCard(borderColor = palette.gold.copy(alpha = 0.45f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier.size(10.dp).clip(CircleShape).background(palette.gold),
                                    )
                                    Text(selected.category.uppercase(), style = MaterialTheme.typography.labelMedium, color = palette.gold)
                                }
                                if (uiState.studio.mindNodes.any { it.id == selected.id }) {
                                    IconButton(onClick = { viewModel.removeMindNode(selected.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Remove idea star", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(selected.title, style = MaterialTheme.typography.titleLarge, color = Color.White)
                            Spacer(Modifier.height(4.dp))
                            Text(selected.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                StudioPrimaryButton(
                                    text = "Spark with Buddy",
                                    icon = Icons.Filled.AutoAwesome,
                                    onClick = {
                                        val prompt = if (weaveNode != null && weaveNode.id != selected.id) {
                                            "Weave these two Creative Constellation stars into a brand-new original song concept, title, and chorus hook:\n1. ${selected.title}: ${selected.body}\n2. ${weaveNode.title}: ${weaveNode.body}"
                                        } else {
                                            "Expand this Creative Constellation seed into 3 fresh lyric angles and a visual motif: \"${selected.title}\" — ${selected.body}"
                                        }
                                        viewModel.selectTab(StudioTab.HOME)
                                        onBack()
                                        viewModel.sendChatMessage(prompt)
                                    },
                                    modifier = Modifier.weight(1f).testTag("mind_spark_button"),
                                )
                                StudioGhostButton(
                                    text = if (weaveId == selected.id) "Pick 2nd…" else "Weave Pair",
                                    icon = Icons.Filled.Hub,
                                    onClick = {
                                        weaveId = if (weaveId == selected.id) null else selected.id
                                    },
                                    modifier = Modifier.weight(0.85f).testTag("mind_weave_button"),
                                )
                            }
                        }
                    }
                }

                // Quick star picker chips
                item(key = "star_chips") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        allNodes.forEach { node ->
                            FilterChip(
                                selected = node.id == selectedId,
                                onClick = { selectedId = node.id },
                                label = { Text(node.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.primary.copy(alpha = 0.25f),
                                    selectedLabelColor = Color.White,
                                ),
                            )
                        }
                    }
                }

                // Plant a new idea star
                item(key = "plant_star") {
                    GlassCard(borderColor = palette.primary.copy(alpha = 0.42f)) {
                        Text("PLANT AN IDEA SEED", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                        Spacer(Modifier.height(4.dp))
                        Text("Add a lyric fragment, hook, voice memo note, or mood straight into your constellation.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = newTitle,
                            onValueChange = { newTitle = it },
                            label = { Text("Star title (e.g., Velvet Rain Hook)") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.primary, unfocusedBorderColor = palette.border),
                            modifier = Modifier.fillMaxWidth().testTag("mind_new_title_input"),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = newBody,
                            onValueChange = { newBody = it },
                            label = { Text("Thought, lyric line, or feeling") },
                            minLines = 2,
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.primary, unfocusedBorderColor = palette.border),
                            modifier = Modifier.fillMaxWidth().testTag("mind_new_body_input"),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("hook", "lyric", "voice", "thinking").forEach { cat ->
                                FilterChip(
                                    selected = newCategory == cat,
                                    onClick = { newCategory = cat },
                                    label = { Text(cat.replaceFirstChar { it.uppercase() }) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = palette.gold.copy(alpha = 0.22f),
                                        selectedLabelColor = palette.gold,
                                    ),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        StudioPrimaryButton(
                            text = "Add Star to Constellation",
                            icon = Icons.Filled.Add,
                            enabled = newTitle.isNotBlank(),
                            onClick = {
                                StudioHaptics.checkpointSaved(context)
                                viewModel.addMindNode(
                                    title = newTitle.trim(),
                                    body = newBody.trim().ifBlank { "Fresh creative seed." },
                                    category = newCategory,
                                    connectToId = selected?.id,
                                )
                                newTitle = ""
                                newBody = ""
                            },
                            modifier = Modifier.fillMaxWidth().testTag("mind_add_star_button"),
                        )
                    }
                }
            }
        }
    }
}
