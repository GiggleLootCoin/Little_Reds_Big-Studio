package com.littleredbigstudio.ui.legends

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.littleredbigstudio.R
import com.littleredbigstudio.model.StudioPersistedState
import com.littleredbigstudio.ui.StudioUiState
import com.littleredbigstudio.ui.StudioViewModel
import com.littleredbigstudio.ui.components.GlassCard
import com.littleredbigstudio.ui.components.StudioChip
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.theme.LocalStudioPalette
import com.littleredbigstudio.ui.theme.StudioHaptics

data class DailyRedism(
    val title: String,
    val quote: String,
    val cue: String,
)

val DAILY_REDISMS = listOf(
    DailyRedism(
        "YOU OWN YOUR MASTERS",
        "Every raw take, lyric scribble, stem, and storyboard you craft belongs to your vision. Keep control of your art and publish on your terms.",
        "Seal a split sheet in Release Vault before dropping.",
    ),
    DailyRedism(
        "BE KIND. BE CREATIVE. BE YOU.",
        "Big Smile Culture turns pressure into momentum. Make space for joy and honesty in the booth — listeners hear the difference in 2 seconds.",
        "Share one genuine behind-the-scenes line with your fans.",
    ),
    DailyRedism(
        "STRIP BEFORE THE DROP",
        "When a chorus feels small, silence the drums for one beat right before it lands. Contrast makes your hook hit twice as hard.",
        "Test mute-drop contrast using Mix Lab Stem faders.",
    ),
    DailyRedism(
        "THE 2 AM SPARK RULE",
        "An imperfect hum recorded at midnight carries more soul than ten over-polished templates. Capture the truth first, polish second.",
        "Tap Instant Voice Capture whenever a hook hits.",
    ),
    DailyRedism(
        "OBSIDIAN CONTRAST",
        "Great music videos breathe between highlights. Pair deep velvet shadow with one unmistakable crimson focal point per scene.",
        "Preview your scenes inside Cinema Room's Animatic Stage.",
    ),
)

data class StudioChallenge(
    val id: String,
    val title: String,
    val rewardLabel: String,
    val points: Int,
)

val TODAY_STUDIO_CHALLENGES = listOf(
    StudioChallenge("hook_seed", "Drop a 4-line chorus hook or voice spark", "+15 XP", 15),
    StudioChallenge("qrange_seal", "Audition a mix preset & save a Q-Range checkpoint", "+20 XP", 20),
    StudioChallenge("cinema_pass", "Step through 3 scenes in Cinema Room Animatic Stage", "+15 XP", 15),
)

data class StudioHonor(
    val id: String,
    val title: String,
    val requirement: String,
    val unlocked: Boolean,
    val icon: ImageVector,
)

data class CreatorRankSummary(
    val rankTitle: String,
    val xp: Int,
    val nextRankTitle: String,
    val nextThreshold: Int,
    val progressFraction: Float,
    val honors: List<StudioHonor>,
)

fun computeCreatorRank(state: StudioPersistedState): CreatorRankSummary {
    val honors = listOf(
        StudioHonor(
            id = "first_spark",
            title = "First Spark",
            requirement = "Open or create a Studio session",
            unlocked = state.projects.isNotEmpty() || state.brief.isNotBlank(),
            icon = Icons.Filled.AutoAwesome,
        ),
        StudioHonor(
            id = "wordsmith",
            title = "Wordsmith",
            requirement = "Draft lyrics inside Creative Forge",
            unlocked = state.lyrics.trim().length >= 24,
            icon = Icons.Filled.Mic,
        ),
        StudioHonor(
            id = "qrange_master",
            title = "Q-Range Master",
            requirement = "Save a non-destructive mix checkpoint",
            unlocked = state.mixUndoStack.isNotEmpty() || state.checkpoints.isNotEmpty(),
            icon = Icons.Filled.GraphicEq,
        ),
        StudioHonor(
            id = "director",
            title = "Cinema Director",
            requirement = "Build a multi-scene storyboard",
            unlocked = state.storyboardScenes.isNotEmpty() || state.storyboard.isNotBlank(),
            icon = Icons.Filled.MovieCreation,
        ),
        StudioHonor(
            id = "vault_sealed",
            title = "Vault Guardian",
            requirement = "Seal a SHA-256 certificate in Release Vault",
            unlocked = state.vaultCertificate != null,
            icon = Icons.Filled.VerifiedUser,
        ),
        StudioHonor(
            id = "galaxy_mind",
            title = "Mind Architect",
            requirement = "Add a star to Creative Constellation",
            unlocked = state.mindNodes.size > 6,
            icon = Icons.Filled.Psychology,
        ),
        StudioHonor(
            id = "station_host",
            title = "Station Broadcaster",
            requirement = "Publish to your Official Station",
            unlocked = state.stationItems.isNotEmpty(),
            icon = Icons.Filled.LockOpen,
        ),
        StudioHonor(
            id = "challenge_finisher",
            title = "Daily Creator",
            requirement = "Complete a Today's Challenge goal",
            unlocked = state.completedChallenges.isNotEmpty(),
            icon = Icons.Filled.EmojiEvents,
        ),
    )

    val honorXp = honors.count { it.unlocked } * 12
    val challengeXp = TODAY_STUDIO_CHALLENGES.filter { it.id in state.completedChallenges }.sumOf { it.points }
    val projectXp = (state.projects.size * 5 + state.artifacts.size * 3).coerceAtMost(30)
    val totalXp = (honorXp + challengeXp + projectXp).coerceAtLeast(10)

    val tiers = listOf(
        0 to "SPARK",
        25 to "CREATOR",
        50 to "PRODUCER",
        80 to "MAESTRO",
        115 to "LEGEND",
    )
    val currentTierIdx = tiers.indexOfLast { totalXp >= it.first }.coerceAtLeast(0)
    val currentTier = tiers[currentTierIdx]
    val nextTier = tiers.getOrNull(currentTierIdx + 1)
    val progress = if (nextTier == null) {
        1f
    } else {
        ((totalXp - currentTier.first).toFloat() / (nextTier.first - currentTier.first).coerceAtLeast(1)).coerceIn(0f, 1f)
    }

    return CreatorRankSummary(
        rankTitle = currentTier.second,
        xp = totalXp,
        nextRankTitle = nextTier?.second ?: "MAX LEGACY",
        nextThreshold = nextTier?.first ?: totalXp,
        progressFraction = progress,
        honors = honors,
    )
}

@Composable
fun LegendsScreen(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStudioPalette.current
    val context = LocalContext.current
    val summary = remember(uiState.studio) { computeCreatorRank(uiState.studio) }
    val redism = DAILY_REDISMS[uiState.studio.dailyRedismIndex % DAILY_REDISMS.size]

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "legends_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("legends_back_button")) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                            tint = Color.White,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("HALL OF LEGENDS", style = MaterialTheme.typography.labelMedium, color = palette.gold)
                        Text("Honors, Ranks & Daily Sparks", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                    }
                    StudioChip(summary.rankTitle, highlighted = true)
                }
            }

            item(key = "legends_hero") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black,
                    border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp),
                    ) {
                        val preview = if (LocalInspectionMode.current) painterResource(R.drawable.img_room_legends_hall) else null
                        AsyncImage(
                            model = R.drawable.img_room_legends_hall,
                            contentDescription = "Hall of Legends obsidian trophy gallery",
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
                                            Color.Black.copy(alpha = 0.15f),
                                            Color.Black.copy(alpha = 0.45f),
                                            Color.Black.copy(alpha = 0.94f),
                                        ),
                                    ),
                                ),
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.WorkspacePremium, contentDescription = null, tint = palette.gold, modifier = Modifier.size(22.dp))
                                    Text(
                                        text = "${summary.rankTitle} STATUS",
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                    )
                                }
                                Text(
                                    text = "${summary.xp} XP",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = palette.gold,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { summary.progressFraction },
                                color = palette.gold,
                                trackColor = palette.secondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50)),
                            )
                            Text(
                                text = if (summary.nextRankTitle == "MAX LEGACY") {
                                    "Top Hall of Legends status achieved — keep building your catalog."
                                } else {
                                    "${(summary.nextThreshold - summary.xp).coerceAtLeast(0)} XP to ${summary.nextRankTitle} · ${summary.honors.count { it.unlocked }}/${summary.honors.size} honors unlocked"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f),
                            )
                        }
                    }
                }
            }

            item(key = "daily_redism") {
                GlassCard(borderColor = palette.gold.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("DAILY STUDIO SPARK", style = MaterialTheme.typography.labelMedium, color = palette.gold)
                            Text(redism.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    StudioHaptics.softTap(context)
                                    viewModel.cycleDailyRedism(DAILY_REDISMS.size)
                                },
                                modifier = Modifier.testTag("cycle_redism_button"),
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Next Daily Spark", tint = palette.gold)
                            }
                            IconButton(
                                onClick = { viewModel.shareText("Daily Spark — ${redism.title}", "\"${redism.quote}\" — Little Red's Big Studio") },
                                modifier = Modifier.testTag("share_redism_button"),
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Share Daily Spark", tint = palette.primary)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "\"${redism.quote}\"",
                        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                        color = Color.White.copy(alpha = 0.92f),
                    )
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.35f)),
                    ) {
                        Text(
                            text = "Studio Cue: ${redism.cue}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.gold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            item(key = "todays_challenge") {
                GlassCard(borderColor = palette.primary.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("TODAY'S CHALLENGE", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                            Text("Daily Momentum Quests", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        }
                        StudioChip(
                            "${uiState.studio.completedChallenges.count { id -> TODAY_STUDIO_CHALLENGES.any { it.id == id } }}/${TODAY_STUDIO_CHALLENGES.size} Done",
                            highlighted = true,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TODAY_STUDIO_CHALLENGES.forEach { challenge ->
                            val completed = challenge.id in uiState.studio.completedChallenges
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (completed) palette.gold.copy(alpha = 0.14f) else palette.background.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, if (completed) palette.gold else palette.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        StudioHaptics.checkpointSaved(context)
                                        viewModel.toggleChallengeCompleted(challenge.id)
                                    }
                                    .testTag("challenge_${challenge.id}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = if (completed) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                        contentDescription = if (completed) "Completed" else "Incomplete",
                                        tint = if (completed) palette.gold else palette.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Text(
                                        text = challenge.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = challenge.rewardLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.gold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "honors_grid") {
                GlassCard(borderColor = palette.border) {
                    Text("STUDIO HONORS", style = MaterialTheme.typography.labelMedium, color = palette.gold)
                    Text("Trophies Earned From Real Sessions", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        summary.honors.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                pair.forEach { honor ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (honor.unlocked) palette.gold.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.45f),
                                        border = BorderStroke(1.dp, if (honor.unlocked) palette.gold.copy(alpha = 0.7f) else palette.border.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("honor_${honor.id}"),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (honor.unlocked) palette.gold.copy(alpha = 0.22f)
                                                            else palette.secondary.copy(alpha = 0.6f),
                                                        ),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = honor.icon,
                                                        contentDescription = null,
                                                        tint = if (honor.unlocked) palette.gold else Color.White.copy(alpha = 0.45f),
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                                Text(
                                                    text = if (honor.unlocked) "EARNED" else "LOCKED",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (honor.unlocked) palette.gold else Color.White.copy(alpha = 0.45f),
                                                )
                                            }
                                            Text(
                                                text = honor.title,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = if (honor.unlocked) Color.White else Color.White.copy(alpha = 0.65f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = honor.requirement,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    StudioGhostButton(
                        text = "Back to Studio Lobby",
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
