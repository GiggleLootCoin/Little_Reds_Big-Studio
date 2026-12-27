package com.littleredbigstudio.ui.video

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.littleredbigstudio.R
import com.littleredbigstudio.model.StoryboardScene
import com.littleredbigstudio.ui.theme.LocalStudioPalette
import kotlinx.coroutines.delay

/**
 * Playable Cinema Room Animatic Stage:
 * automatically steps through storyboard scenes on beat with Ken Burns zoom motion,
 * crimson crossfades, kinetic Cinzel/Outfit lyric overlays, and direct scene backdrop selector.
 */
@Composable
fun AnimaticPlayerCard(
    title: String,
    lyrics: String,
    scenes: List<StoryboardScene>,
    aspectRatio: String,
    coverStyleId: String,
    beatPulse: Float,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStudioPalette.current
    var playing by remember { mutableStateOf(false) }
    var sceneIdx by remember { mutableIntStateOf(0) }

    val backdropPool = remember(coverStyleId) {
        listOf(
            R.drawable.img_scene_neon_drive,
            R.drawable.img_room_cinema,
            R.drawable.img_room_creative_forge,
            R.drawable.img_room_voice_studio,
            R.drawable.img_room_studio,
            R.drawable.img_room_dj,
            R.drawable.img_scene_stage_finale,
            R.drawable.img_hearth_lounge,
            R.drawable.img_room_legends_hall,
            if (coverStyleId == "crimson_vinyl") R.drawable.img_cover_vinyl else R.drawable.img_cover_sample,
        )
    }
    val lyricLines = remember(lyrics) {
        lyrics.lines().map { it.trim() }.filter { it.isNotBlank() && !it.startsWith("[") }
    }
    val effectiveScenes = if (scenes.isNotEmpty()) scenes else listOf(
        StoryboardScene(1, "0:00–0:08", "wide opening", "Midnight boulevard — wet obsidian asphalt glows under crimson beams.", "Neon street mist", ""),
        StoryboardScene(2, "0:08–0:16", "cinema dolly", "Inside Cinema Room, spotlight reveals the velvet storyboard wall.", "Warm projector beam", ""),
        StoryboardScene(3, "0:16–0:24", "studio macro", "Close-up inside Voice Studio — ribbon mic catches the pre-chorus breath.", "Ruby key halo", ""),
        StoryboardScene(4, "0:24–0:36", "chorus finale", "Full stage lights ignite across obsidian floor as the final hook lands.", "Volumetric gold & ruby", ""),
    )

    LaunchedEffect(playing, effectiveScenes.size) {
        while (playing) {
            delay(3400L)
            sceneIdx = (sceneIdx + 1) % effectiveScenes.size
        }
    }

    val safeIdx = sceneIdx % effectiveScenes.size
    val activeScene = effectiveScenes[safeIdx]
    val activeLyric = lyricLines.getOrNull(safeIdx % lyricLines.size.coerceAtLeast(1)) ?: activeScene.action

    val infinite = rememberInfiniteTransition(label = "ken_burns")
    val kenBurnsScale by infinite.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(tween(4600, easing = LinearEasing)),
        label = "kb_scale",
    )

    val ratioFloat = when (aspectRatio) {
        "9:16" -> 0.72f
        "1:1" -> 1f
        else -> 16f / 9f
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.Black,
        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.5f)),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("ANIMATIC STAGE · $aspectRatio", style = MaterialTheme.typography.labelMedium, color = palette.gold)
                    Text("Scene ${activeScene.number}/${effectiveScenes.size} · ${activeScene.timestampLabel}", style = MaterialTheme.typography.titleSmall, color = Color.White)
                }
                Row {
                    IconButton(onClick = { playing = !playing }, modifier = Modifier.testTag("animatic_play_button")) {
                        Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = "Play or pause animatic", tint = palette.primary)
                    }
                    IconButton(onClick = { sceneIdx = (sceneIdx + 1) % effectiveScenes.size }) {
                        Icon(Icons.Filled.SkipNext, contentDescription = "Next scene", tint = Color.White)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratioFloat)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = safeIdx,
                    transitionSpec = { fadeIn(tween(520)).togetherWith(fadeOut(tween(520))) },
                    label = "animatic_scene_fade",
                ) { idx ->
                    val imgRes = backdropPool[idx % backdropPool.size]
                    val preview = if (LocalInspectionMode.current) painterResource(imgRes) else null
                    Box(modifier = Modifier.fillMaxSize()) {
                        AsyncImage(
                            model = imgRes,
                            contentDescription = "Animatic frame ${idx + 1}",
                            placeholder = preview,
                            error = preview,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .scale(if (playing) kenBurnsScale + (beatPulse.coerceIn(0f, 1f) * 0.008f) else 1.01f),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.22f),
                                            Color.Black.copy(alpha = 0.18f),
                                            Color.Black.copy(alpha = 0.88f),
                                        ),
                                    ),
                                ),
                        )
                    }
                }

                // Kinetic caption overlay
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (title.isNotBlank()) {
                        Text(
                            title.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.gold,
                        )
                    }
                    Text(
                        text = activeLyric,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = activeScene.shotType.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.primary,
                    )
                }
            }

            // Direct interactive scene strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                effectiveScenes.forEachIndexed { idx, s ->
                    val active = idx == safeIdx
                    val thumbRes = backdropPool[idx % backdropPool.size]
                    val thumbPreview = if (LocalInspectionMode.current) painterResource(thumbRes) else null
                    Box(
                        modifier = Modifier
                            .width(72.dp)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (active) 2.dp else 1.dp,
                                color = if (active) palette.gold else palette.border,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { sceneIdx = idx }
                            .testTag("animatic_thumb_${s.number}"),
                    ) {
                        AsyncImage(
                            model = thumbRes,
                            contentDescription = "Select Scene ${s.number}",
                            placeholder = thumbPreview,
                            error = thumbPreview,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = if (active) 0.25f else 0.52f)),
                        )
                        Text(
                            text = "S${s.number}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) palette.gold else Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(4.dp),
                        )
                    }
                }
            }

            LinearProgressIndicator(
                progress = { (safeIdx + 1).toFloat() / effectiveScenes.size.toFloat() },
                color = palette.primary,
                trackColor = palette.secondary,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)),
            )
        }
    }
}
