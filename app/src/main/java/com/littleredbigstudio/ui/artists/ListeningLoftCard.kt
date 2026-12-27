package com.littleredbigstudio.ui.artists

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.littleredbigstudio.R
import com.littleredbigstudio.model.WaveformReaction
import com.littleredbigstudio.ui.components.GlassCard
import com.littleredbigstudio.ui.components.StudioChip
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.components.StudioPrimaryButton
import com.littleredbigstudio.ui.theme.CrimsonBackground
import com.littleredbigstudio.ui.theme.CrimsonBorder
import com.littleredbigstudio.ui.theme.CrimsonGold
import com.littleredbigstudio.ui.theme.CrimsonPrimary
import com.littleredbigstudio.ui.theme.LocalStudioPalette
import com.littleredbigstudio.ui.theme.StudioHaptics

private val REACTION_EMOJIS = listOf("❤️", "🔥", "✨", "💬")
private const val TRACK_DURATION_SEC = 180

/**
 * "Big Smile Culture" Fireside Listening Loft.
 * Displays the bespoke gothic hearth lounge photo, interactive waveform scrubber
 * with pinned timestamped ❤️🔥✨💬 reactions, note pinning, and invite sharing.
 */
@Composable
fun ListeningLoftCard(
    trackTitle: String,
    stationHandle: String,
    reactions: List<WaveformReaction>,
    onAddReaction: (secondMark: Int, emoji: String, note: String) -> Unit,
    onRemoveReaction: (id: String) -> Unit,
    onShareInvite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = LocalStudioPalette.current
    var selectedSec by remember { mutableIntStateOf(42) }
    var selectedEmoji by remember { mutableStateOf("🔥") }
    var noteText by remember { mutableStateOf("") }

    GlassCard(
        modifier = modifier,
        borderColor = CrimsonGold.copy(alpha = 0.42f),
    ) {
        // Hearth Lounge Banner
        val preview = if (LocalInspectionMode.current) painterResource(R.drawable.img_hearth_lounge) else null
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, palette.primary.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
        ) {
            AsyncImage(
                model = R.drawable.img_hearth_lounge,
                contentDescription = "Big Smile Culture Fireside Listening Loft",
                placeholder = preview,
                error = preview,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.35f),
                                CrimsonBackground.copy(alpha = 0.94f),
                            ),
                        ),
                    ),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = CrimsonGold, modifier = Modifier.size(16.dp))
                        Text(
                            text = "BIG SMILE CULTURE",
                            style = MaterialTheme.typography.labelMedium,
                            color = CrimsonGold,
                        )
                    }
                    Text(
                        text = "Listening Loft",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                    )
                    Text(
                        text = "${trackTitle.ifBlank { "Active Session" }} · @$stationHandle",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StudioChip("${reactions.size} pins", highlighted = true)
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Tap waveform to drop a timestamp pin",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatSec(selectedSec),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = CrimsonGold,
            )
        }

        Spacer(Modifier.height(6.dp))

        // Interactive waveform scrubber with pinned reaction dots
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black.copy(alpha = 0.65f))
                .border(1.dp, CrimsonBorder, RoundedCornerShape(14.dp))
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        selectedSec = (frac * TRACK_DURATION_SEC).toInt()
                        StudioHaptics.detentTick(context)
                    }
                }
                .padding(horizontal = 10.dp, vertical = 10.dp),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val barCount = 46
                val step = size.width / barCount
                val barW = (step * 0.58f).coerceAtLeast(2f)
                val centerY = size.height * 0.58f
                val playFrac = selectedSec.toFloat() / TRACK_DURATION_SEC

                for (i in 0 until barCount) {
                    val f = i.toFloat() / barCount
                    val amp = 0.25f + (((i * 31 + 17) % 68) / 100f)
                    val h = size.height * 0.58f * amp
                    val color = if (f <= playFrac) palette.primary else palette.secondary.copy(alpha = 0.9f)
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(i * step + (step - barW) / 2f, centerY - h / 2f),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(3f, 3f),
                    )
                }

                // Selected marker line
                val markerX = playFrac * size.width
                drawLine(
                    color = CrimsonGold,
                    start = Offset(markerX, 0f),
                    end = Offset(markerX, size.height),
                    strokeWidth = 3f,
                )

                // Existing pinned reaction markers
                reactions.forEach { pin ->
                    val px = (pin.secondMark.toFloat() / TRACK_DURATION_SEC).coerceIn(0f, 1f) * size.width
                    drawCircle(
                        color = CrimsonGold,
                        radius = 7f,
                        center = Offset(px, 8f),
                    )
                    drawCircle(
                        color = palette.primary,
                        radius = 4f,
                        center = Offset(px, 8f),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Emoji selector row (48dp touch targets)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            REACTION_EMOJIS.forEach { emoji ->
                val selected = selectedEmoji == emoji
                Surface(
                    shape = CircleShape,
                    color = if (selected) palette.primary.copy(alpha = 0.25f) else CrimsonBackground.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, if (selected) CrimsonGold else CrimsonBorder),
                    modifier = Modifier
                        .size(48.dp)
                        .clickable {
                            selectedEmoji = emoji
                            StudioHaptics.softTap(context)
                        }
                        .testTag("loft_emoji_$emoji"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = emoji, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            StudioGhostButton(
                text = "Invite",
                icon = Icons.Filled.Share,
                onClick = onShareInvite,
                modifier = Modifier.testTag("loft_share_invite_button"),
            )
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = noteText,
            onValueChange = { noteText = it },
            label = { Text("Moment note at ${formatSec(selectedSec)} (optional)") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.primary,
                unfocusedBorderColor = CrimsonBorder,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("loft_note_input"),
        )

        Spacer(Modifier.height(8.dp))

        StudioPrimaryButton(
            text = "Pin $selectedEmoji at ${formatSec(selectedSec)}",
            icon = Icons.Filled.AddComment,
            onClick = {
                onAddReaction(selectedSec, selectedEmoji, noteText.trim())
                noteText = ""
                StudioHaptics.checkpointSaved(context)
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("loft_pin_reaction_button"),
        )

        if (reactions.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                reactions.sortedBy { it.secondMark }.forEach { pin ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CrimsonBackground.copy(alpha = 0.68f),
                        border = BorderStroke(1.dp, CrimsonBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedSec = pin.secondMark },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(pin.emoji, style = MaterialTheme.typography.titleMedium)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${formatSec(pin.secondMark)} · ${pin.author}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = CrimsonGold,
                                )
                                if (pin.note.isNotBlank()) {
                                    Text(
                                        text = pin.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onRemoveReaction(pin.id) },
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Remove reaction pin",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatSec(total: Int): String {
    val safe = total.coerceAtLeast(0)
    return "%d:%02d".format(safe / 60, safe % 60)
}
