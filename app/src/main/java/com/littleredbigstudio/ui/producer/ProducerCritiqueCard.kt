package com.littleredbigstudio.ui.producer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.littleredbigstudio.model.ProducerCritique
import com.littleredbigstudio.model.StudioPersistedState
import com.littleredbigstudio.ui.components.GlassCard
import com.littleredbigstudio.ui.components.StudioChip
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.components.StudioPrimaryButton
import com.littleredbigstudio.ui.theme.CrimsonBackground
import com.littleredbigstudio.ui.theme.CrimsonBorder
import com.littleredbigstudio.ui.theme.CrimsonDestructive
import com.littleredbigstudio.ui.theme.CrimsonGold
import com.littleredbigstudio.ui.theme.CrimsonPrimary
import com.littleredbigstudio.ui.theme.LocalStudioPalette

/**
 * Proactive "Brutal Honest Producer" A&R Critique Card.
 * Computes an instant deterministic local score (clearly labeled "Instant Local Scan")
 * covering hook timing, 0:08 Shorts hold, lyric density, chorus lift, title punch,
 * and mastering headroom — plus one-tap "Apply Fix" & live Buddy AI deep review.
 */
@Composable
fun ProducerCritiqueCard(
    studio: StudioPersistedState,
    aiBusy: Boolean,
    onApplyFix: (String) -> Unit,
    onRunDeepCritique: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStudioPalette.current
    val (score, critiques) = remember(
        studio.title,
        studio.brief,
        studio.lyrics,
        studio.qRange.ceilingDb,
        studio.qRange.eqMid,
        studio.storyboardScenes.size,
        studio.youtubePrep.hookScript,
    ) {
        evaluateSessionCritique(studio)
    }

    val scoreColor = when {
        score >= 82 -> CrimsonGold
        score >= 58 -> palette.primary
        else -> CrimsonDestructive
    }

    GlassCard(
        modifier = modifier,
        borderColor = palette.primary.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(listOf(palette.primary, palette.primaryDark))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Psychology,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column {
                    Text(
                        text = "BRUTAL HONEST PRODUCER",
                        style = MaterialTheme.typography.labelMedium,
                        color = CrimsonGold,
                    )
                    Text(
                        text = "A&R Release Readiness",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = scoreColor.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.55f)),
            ) {
                Text(
                    text = "$score/100",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = scoreColor,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        LinearProgressIndicator(
            progress = { (score / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = scoreColor,
            trackColor = palette.secondary,
        )

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Instant Local Heuristic Scan · Real-time",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            StudioChip(
                text = when {
                    score >= 82 -> "Release-Ready"
                    score >= 58 -> "Needs Polish"
                    else -> "Early Draft"
                },
                highlighted = score >= 82,
            )
        }

        Spacer(Modifier.height(12.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            critiques.forEach { item ->
                val accent = when (item.severity) {
                    "HIGH" -> CrimsonDestructive
                    "WIN" -> CrimsonGold
                    else -> CrimsonPrimary
                }
                val icon = when (item.severity) {
                    "HIGH" -> Icons.Filled.Warning
                    "WIN" -> Icons.Filled.CheckCircle
                    else -> Icons.AutoMirrored.Filled.TrendingUp
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CrimsonBackground.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.36f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                            Text(
                                text = item.timestampLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = accent,
                            )
                            Text(
                                text = "· ${item.category.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = item.severity,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = accent,
                            )
                        }
                        Text(
                            text = item.headline,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = item.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!item.fixPrompt.isNullOrBlank()) {
                            StudioGhostButton(
                                text = "Apply Fix in Brief",
                                icon = Icons.Filled.AutoAwesome,
                                onClick = { onApplyFix(item.fixPrompt) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("critique_fix_${item.id}"),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        StudioPrimaryButton(
            text = if (aiBusy) "Buddy Reviewing…" else "Run Deep Buddy AI A&R Review",
            icon = Icons.Filled.AutoAwesome,
            enabled = !aiBusy,
            onClick = onRunDeepCritique,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("producer_deep_critique_button"),
        )
    }
}

private fun evaluateSessionCritique(studio: StudioPersistedState): Pair<Int, List<ProducerCritique>> {
    val notes = mutableListOf<ProducerCritique>()
    var score = 45

    // 1. Title punch
    val titleWords = studio.title.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    when {
        titleWords.isEmpty() -> notes.add(
            ProducerCritique(
                id = "title_missing",
                timestampLabel = "0:00",
                category = "Title",
                severity = "HIGH",
                headline = "No song title locked yet",
                detail = "A razor-sharp 2–4 word title anchors thumbnails, hooks, and YouTube CTR.",
                fixPrompt = "Lock a memorable 2-4 word crimson-signature song title with immediate emotional tension.",
            ),
        )
        titleWords.size in 1..4 -> {
            score += 12
            notes.add(
                ProducerCritique(
                    id = "title_punch",
                    timestampLabel = "0:00",
                    category = "Title",
                    severity = "WIN",
                    headline = "Title hits cleanly (${titleWords.size} word${if (titleWords.size == 1) "" else "s"})",
                    detail = "\"${studio.title.trim()}\" is compact enough for mobile thumbnails and chorus chant-backs.",
                ),
            )
        }
        else -> {
            score += 6
            notes.add(
                ProducerCritique(
                    id = "title_long",
                    timestampLabel = "0:00",
                    category = "Title",
                    severity = "MED",
                    headline = "Title runs long (${titleWords.size} words)",
                    detail = "Trim subtitles into brackets or tighten to under 5 words so it punches at a glance.",
                    fixPrompt = "Tighten the working title into a bold 2-4 word hook phrase for instant mobile thumbnail legibility.",
                ),
            )
        }
    }

    // 2. Lyric density & chorus lift
    val lines = studio.lyrics.lines().map { it.trim() }.filter { it.isNotBlank() }
    val hasChorus = lines.any { it.contains("chorus", ignoreCase = true) || it.contains("hook", ignoreCase = true) }
    val firstSectionLength = lines.takeWhile { !it.contains("chorus", ignoreCase = true) && !it.contains("hook", ignoreCase = true) }.size
    when {
        lines.isEmpty() -> notes.add(
            ProducerCritique(
                id = "lyrics_empty",
                timestampLabel = "0:12",
                category = "Songwriting",
                severity = "HIGH",
                headline = "Lyrics sheet is empty",
                detail = "Even a 4-line chorus sketch unlocks A&R pacing, storyboard timing, and vocal coaching.",
                fixPrompt = "Draft a magnetic 4-line chorus hook and a tight opening verse built for a 0:08 Shorts drop.",
            ),
        )
        hasChorus && firstSectionLength <= 8 -> {
            score += 18
            notes.add(
                ProducerCritique(
                    id = "chorus_win",
                    timestampLabel = "0:28",
                    category = "Hook Timing",
                    severity = "WIN",
                    headline = "Chorus arrives fast & cleanly",
                    detail = "You have ${lines.size} lyric lines with an early hook lift that keeps listeners from bouncing.",
                ),
            )
        }
        else -> {
            score += 8
            notes.add(
                ProducerCritique(
                    id = "chorus_late",
                    timestampLabel = "0:34",
                    category = "Hook Timing",
                    severity = "MED",
                    headline = "Push the chorus lift earlier",
                    detail = "Mark your [Chorus] clearly and land your catchiest melodic line within the first 8 lines.",
                    fixPrompt = "Move the strongest payoff line into the first 8 bars and label [Chorus] with higher vocal energy.",
                ),
            )
        }
    }

    // 3. 0:08 Shorts retention hook
    if (studio.youtubePrep.hookScript.isNotBlank() || studio.storyboardScenes.isNotEmpty()) {
        score += 13
        notes.add(
            ProducerCritique(
                id = "shorts_hook_win",
                timestampLabel = "0:08",
                category = "Shorts Hold",
                severity = "WIN",
                headline = "Visual hook & pacing locked",
                detail = "${studio.storyboardScenes.size} scene(s) ready to anchor the first 8 seconds on Reels/Shorts.",
            ),
        )
    } else {
        notes.add(
            ProducerCritique(
                id = "shorts_hook_gap",
                timestampLabel = "0:08",
                category = "Shorts Hold",
                severity = "MED",
                headline = "Missing 0:08 visual scroll-stopper",
                detail = "Build a storyboard or hook script so viewers have a kinetic beat cut before second 8.",
                fixPrompt = "Open visually in the first 3 seconds with a tight crimson-lit vocal close-up before cutting wide on second 8.",
            ),
        )
    }

    // 4. Mastering ceiling headroom
    when {
        studio.qRange.ceilingDb <= -0.5f && studio.qRange.ceilingDb >= -1.5f -> {
            score += 12
            notes.add(
                ProducerCritique(
                    id = "ceiling_win",
                    timestampLabel = "MASTER",
                    category = "Headroom",
                    severity = "WIN",
                    headline = "Streaming-safe true-peak ceiling (${"%.1f".format(studio.qRange.ceilingDb)} dB)",
                    detail = "Clean inter-sample headroom protects punch after YouTube & Spotify loudness normalization.",
                ),
            )
        }
        studio.qRange.ceilingDb > -0.4f -> {
            score += 4
            notes.add(
                ProducerCritique(
                    id = "ceiling_hot",
                    timestampLabel = "MASTER",
                    category = "Headroom",
                    severity = "HIGH",
                    headline = "Limiter ceiling is running hot (${"%.1f".format(studio.qRange.ceilingDb)} dB)",
                    detail = "Pull True-Peak Ceiling down toward -1.0 dB in Mix to prevent lossy AAC clipping on YouTube.",
                    fixPrompt = "Target -1.0 dB true-peak ceiling on the master bus for distortion-free streaming transcodes.",
                ),
            )
        }
        else -> {
            score += 8
            notes.add(
                ProducerCritique(
                    id = "ceiling_quiet",
                    timestampLabel = "MASTER",
                    category = "Headroom",
                    severity = "MED",
                    headline = "Extra headroom available (${"%.1f".format(studio.qRange.ceilingDb)} dB)",
                    detail = "You can nudge ceiling up closer to -1.0 dB for stronger perceived energy.",
                ),
            )
        }
    }

    return score.coerceIn(0, 100) to notes
}
