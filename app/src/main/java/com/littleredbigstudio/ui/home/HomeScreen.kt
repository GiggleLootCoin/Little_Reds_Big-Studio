package com.littleredbigstudio.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Support
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.littleredbigstudio.R
import com.littleredbigstudio.model.StudioTab
import com.littleredbigstudio.ui.StudioUiState
import com.littleredbigstudio.ui.StudioViewModel
import com.littleredbigstudio.ui.components.CollapsibleStudioPanel
import com.littleredbigstudio.ui.components.GlassCard
import com.littleredbigstudio.ui.components.StudioChip
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.components.StudioNote
import com.littleredbigstudio.ui.components.StudioPrimaryButton
import com.littleredbigstudio.ui.legends.DAILY_REDISMS
import com.littleredbigstudio.ui.legends.computeCreatorRank
import com.littleredbigstudio.ui.theme.CrimsonBackground
import com.littleredbigstudio.ui.theme.CrimsonBorder
import com.littleredbigstudio.ui.theme.CrimsonGold
import com.littleredbigstudio.ui.theme.CrimsonPrimary
import com.littleredbigstudio.ui.theme.CrimsonPrimaryDark
import com.littleredbigstudio.ui.theme.CrimsonSecondary

private data class DeckItem(
    val id: String,
    val icon: ImageVector,
    val label: String,
    val note: String,
)

private val DECK_ITEMS = listOf(
    DeckItem("hf-minimax-music3-upsampler", Icons.Filled.MusicNote, "Make a song", "Verified free music generation route."),
    DeckItem("hf-applio", Icons.Filled.Mic, "Voice conversion", "Authorized speaking & singing voice swap."),
    DeckItem("hf-zimage-turbo", Icons.Filled.Image, "Make artwork", "Fast open artwork route with fallback."),
    DeckItem("hf-wan22-fast-preview", Icons.Filled.Movie, "Make video", "Open video generation route."),
    DeckItem("hf-demucs", Icons.Filled.GraphicEq, "Split stems", "Separate vocals & instruments cleanly."),
    DeckItem("hf-qwen3-chat", Icons.Filled.AutoAwesome, "Buddy AI Chat", "Live Firebase AI Logic (no API key)."),
)

private data class StudioRoomItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val imageRes: Int,
    val targetTab: StudioTab,
    val panelId: String? = null,
)

private val STUDIO_ROOMS = listOf(
    StudioRoomItem("studio", "MAIN STUDIO", "Mix, Q-Range & DSP", R.drawable.img_room_studio, StudioTab.MIX, "red-qrange"),
    StudioRoomItem("cinema", "CINEMA ROOM", "Animatic & YouTube", R.drawable.img_room_cinema, StudioTab.VIDEO, "automated-storyboarding"),
    StudioRoomItem("forge", "CREATIVE FORGE", "Covers, lyrics & art", R.drawable.img_room_creative_forge, StudioTab.CREATE, null),
    StudioRoomItem("dj_loft", "DJ LOFT", "Beats, mashups & stems", R.drawable.img_room_dj, StudioTab.MIX, "stem-studio"),
    StudioRoomItem("voice", "VOICE STUDIO", "Buddy voice & RVC", R.drawable.img_room_voice_studio, StudioTab.HOME, "voice-studio"),
    StudioRoomItem("garden", "THE GARDEN", "Spark ideas with Buddy", R.drawable.img_room_garden, StudioTab.HOME, null),
    StudioRoomItem("hearth", "THE HEARTH", "Listening Loft & fans", R.drawable.img_hearth_lounge, StudioTab.ARTISTS, null),
    StudioRoomItem("mind", "CREATIVE CONSTELLATION", "Idea galaxy & seeds", R.drawable.img_mind_cosmos, StudioTab.HOME, null),
    StudioRoomItem("vault", "RELEASE VAULT", "SHA-256 & split PDFs", R.drawable.img_vault_door, StudioTab.HOME, null),
    StudioRoomItem("legends", "HALL OF LEGENDS", "Ranks, sparks & honors", R.drawable.img_room_legends_hall, StudioTab.HOME, null),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    beatPulse: Float = 0f,
    onOpenAuth: () -> Unit,
    onOpenOwnerDashboard: () -> Unit,
    onOpenMindOfRed: () -> Unit = {},
    onOpenVault: () -> Unit = {},
    onOpenLegends: () -> Unit = {},
    onOpenMyVoiceSong: () -> Unit = {},
    onOpenVoiceLibrary: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var supportExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Active project quick switcher strip
            item(key = "project_strip") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    uiState.studio.projects.forEach { proj ->
                        val active = proj.id == uiState.studio.activeProjectId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) CrimsonPrimary.copy(alpha = 0.22f) else CrimsonBackground.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, if (active) CrimsonPrimary else CrimsonBorder),
                            modifier = Modifier
                                .clickable { viewModel.switchProject(proj.id) }
                                .testTag("home_project_chip_${proj.id}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Filled.Folder, contentDescription = null, tint = if (active) CrimsonGold else CrimsonPrimary, modifier = Modifier.size(16.dp))
                                Text(
                                    proj.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CrimsonSecondary.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, CrimsonBorder),
                        modifier = Modifier
                            .clickable { viewModel.selectTab(StudioTab.ARTISTS) }
                            .testTag("manage_projects_shortcut"),
                    ) {
                        Text(
                            "+ Manage",
                            style = MaterialTheme.typography.labelLarge,
                            color = CrimsonGold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            item(key = "buddy_chat") {
                BuddyLiveChatCard(uiState = uiState, viewModel = viewModel, beatPulse = beatPulse)
            }

            item(key = "my_voice_feature_banner") {
                GlassCard(borderColor = CrimsonGold.copy(alpha = 0.52f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = CrimsonGold, modifier = Modifier.size(24.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("MY VOICE IN THIS SONG", style = MaterialTheme.typography.labelMedium, color = CrimsonGold)
                            Text("Put your singing, rap, or speaking voice into any song", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioPrimaryButton(
                            text = "My Voice In Song",
                            icon = Icons.Filled.Mic,
                            onClick = onOpenMyVoiceSong,
                            modifier = Modifier.weight(1f).testTag("home_my_voice_song_button"),
                        )
                        StudioGhostButton(
                            text = "Voice Library",
                            icon = Icons.Filled.RecordVoiceOver,
                            onClick = onOpenVoiceLibrary,
                            modifier = Modifier.weight(1f).testTag("home_voice_library_button"),
                        )
                    }
                }
            }

            if (uiState.studio.entitlement.signedIn) {
                item(key = "entitlement") {
                    val ent = uiState.studio.entitlement
                    GlassCard(borderColor = CrimsonPrimary.copy(alpha = 0.4f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.WorkspacePremium, contentDescription = null, tint = CrimsonGold, modifier = Modifier.size(18.dp))
                            Text(
                                text = when {
                                    ent.unlimited -> "Paid — Studio Unlimited"
                                    ent.trialActive -> "FREE — 7 days unlimited"
                                    else -> "Local-first Studio"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = ent.email.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = CrimsonPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            item(key = "welcome") {
                BuddyWelcomeCard(
                    status = uiState.buddyStatus,
                    statusMessage = uiState.buddyMessage,
                    beatPulse = beatPulse,
                    onChooseTask = viewModel::chooseBuddyTask,
                )
            }

            item(key = "choose_your_room") {
                GlassCard(borderColor = CrimsonPrimary.copy(alpha = 0.42f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "EVERY ROOM IS A WORLD",
                                style = MaterialTheme.typography.labelMedium,
                                color = CrimsonGold,
                            )
                            Text(
                                text = "Choose Your Room",
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontSize = MaterialTheme.typography.headlineMedium.fontSize,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        StudioChip("${STUDIO_ROOMS.size} Worlds", highlighted = true)
                    }
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        STUDIO_ROOMS.chunked(2).forEach { rowRooms ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rowRooms.forEach { room ->
                                    val preview = if (LocalInspectionMode.current) painterResource(room.imageRes) else null
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = Color.Black,
                                        border = BorderStroke(1.dp, CrimsonPrimary.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(138.dp)
                                            .clickable {
                                                when (room.id) {
                                                    "voice" -> onOpenMyVoiceSong()
                                                    "garden" -> viewModel.sendChatMessage("Take me to The Garden — give me 3 fresh creative sparks for my next original song.")
                                                    "mind" -> onOpenMindOfRed()
                                                    "vault" -> onOpenVault()
                                                    "legends" -> onOpenLegends()
                                                    else -> if (room.panelId != null) {
                                                        viewModel.jumpToPanel(room.panelId)
                                                    } else {
                                                        viewModel.selectTab(room.targetTab)
                                                    }
                                                }
                                            }
                                            .testTag("room_card_${room.id}"),
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            AsyncImage(
                                                model = room.imageRes,
                                                contentDescription = room.title,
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
                                                            colors = listOf(
                                                                Color.Transparent,
                                                                Color.Black.copy(alpha = 0.35f),
                                                                CrimsonBackground.copy(alpha = 0.94f),
                                                            ),
                                                        ),
                                                    ),
                                            )
                                            Column(
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(12.dp),
                                            ) {
                                                Text(
                                                    text = room.title,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = room.subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CrimsonGold.copy(alpha = 0.92f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "daily_redism_banner") {
                val rank = remember(uiState.studio) { computeCreatorRank(uiState.studio) }
                val redism = DAILY_REDISMS[uiState.studio.dailyRedismIndex % DAILY_REDISMS.size]
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = CrimsonBackground.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, CrimsonGold.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenLegends)
                        .testTag("home_daily_redism_card"),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WorkspacePremium,
                            contentDescription = null,
                            tint = CrimsonGold,
                            modifier = Modifier.size(26.dp),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "DAILY STUDIO SPARK · ${rank.rankTitle} (${rank.xp} XP)",
                                style = MaterialTheme.typography.labelSmall,
                                color = CrimsonGold,
                            )
                            Text(
                                text = redism.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = redism.quote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            item(key = "engine_deck") {
                GlassCard(borderColor = CrimsonPrimary.copy(alpha = 0.35f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(16.dp))
                        Text(
                            text = stringResource(R.string.free_engine_deck_eyebrow).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = CrimsonPrimary,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.free_engine_deck_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Pick what you want to make. Buddy chooses a live compatible free/open route.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DECK_ITEMS.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                pair.forEach { item ->
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { viewModel.selectTab(StudioTab.CREATE) }
                                            .testTag("deck_${item.id}"),
                                        shape = RoundedCornerShape(14.dp),
                                        color = CrimsonBackground.copy(alpha = 0.72f),
                                        border = BorderStroke(1.dp, CrimsonBorder),
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Icon(item.icon, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.height(8.dp))
                                            Text(item.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                            Spacer(Modifier.height(2.dp))
                                            Text(item.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "your_project") {
                GlassCard {
                    Text(
                        text = stringResource(R.string.your_project_title).uppercase(),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.your_project_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StudioChip("Obsidian / Crimson")
                        StudioChip("Free / Open First")
                        StudioChip("Buddy Default Voice")
                        StudioChip("Self-Healing Ready")
                    }
                }
            }

            item(key = "next_moves") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.next_move_title).uppercase(),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.next_move_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (!uiState.studio.entitlement.signedIn) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenAuth)
                                .testTag("home_sign_in_banner"),
                            shape = RoundedCornerShape(14.dp),
                            color = CrimsonPrimary.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, CrimsonPrimary.copy(alpha = 0.4f)),
                        ) {
                            Text(
                                text = "Sign in to sync your Creator Profile & Official Station. Buddy AI & local tools work right away with no API key.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    NextMoveRow(
                        index = 1,
                        title = "Bring in your track",
                        subtitle = "Pick an audio file or reference image to open a session.",
                        icon = Icons.Filled.CloudUpload,
                        done = !uiState.studio.audioUri.isNullOrBlank(),
                        onClick = { viewModel.jumpToPanel("audio-voice-file-uploads") },
                    )
                    NextMoveRow(
                        index = 2,
                        title = "Write or refine the words",
                        subtitle = "Generate original lyrics with Buddy AI or edit freely in Create.",
                        icon = Icons.Filled.Mic,
                        done = uiState.studio.lyrics.isNotBlank(),
                        onClick = { viewModel.jumpToPanel("elite-lyrics-voice-cloning") },
                    )
                    NextMoveRow(
                        index = 3,
                        title = "Get the honest critique",
                        subtitle = "Ask Buddy for a ranked upgrade plan and mix targets.",
                        icon = Icons.Filled.Psychology,
                        done = uiState.studio.chatMessages.size >= 2,
                        onClick = { viewModel.sendChatMessage("Give me an honest critique and upgrade plan for my current track.") },
                    )
                    NextMoveRow(
                        index = 4,
                        title = "Storyboard & YouTube Kit",
                        subtitle = "Map beat-aligned scenes and prepare your YouTube release.",
                        icon = Icons.Filled.MovieCreation,
                        done = uiState.studio.storyboard.isNotBlank(),
                        onClick = { viewModel.jumpToPanel("automated-storyboarding") },
                    )
                }
            }

            // Studio Founder & Credits
            item(key = "creator_credits") {
                GlassCard(borderColor = CrimsonBorder) {
                    Text(
                        text = "STUDIO FOUNDER & CREDITS",
                        style = MaterialTheme.typography.labelMedium,
                        color = CrimsonGold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Little Red's Big Studio — Founded by Red",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Founded by Red (Little Red Big Smile). All original songs, vocals, creative direction, and personal artistry you create here belong 100% to you.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioGhostButton(
                            text = "YouTube Channel",
                            icon = Icons.Filled.PlayCircle,
                            onClick = viewModel::openRedYouTubeChannel,
                            modifier = Modifier.weight(1f).testTag("home_youtube_link"),
                        )
                        StudioGhostButton(
                            text = "Owner Panel",
                            icon = Icons.Filled.Shield,
                            onClick = onOpenOwnerDashboard,
                            modifier = Modifier.weight(1f).testTag("home_owner_panel_button"),
                        )
                    }
                }
            }

            item(key = "support") {
                CollapsibleStudioPanel(
                    eyebrow = "Free by design",
                    title = "Studio Support & Limits",
                    icon = Icons.Filled.Support,
                    expanded = supportExpanded,
                    onToggle = { supportExpanded = !supportExpanded },
                ) {
                    StudioNote(stringResource(R.string.support_note))
                    Spacer(Modifier.height(6.dp))
                    StudioNote(
                        "Honest hardware note: Heavy GPU tasks (full singing voice conversion, RVC training, diffusion video rendering) run via free external open runners rather than locally on mobile CPU.",
                    )
                }
            }

            item(key = "footer") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.edition_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open Little Red Big Smile YouTube",
                        tint = CrimsonPrimary,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable(onClick = viewModel::openRedYouTubeChannel),
                    )
                }
            }
        }
    }
}

@Composable
private fun NextMoveRow(
    index: Int,
    title: String,
    subtitle: String,
    icon: ImageVector,
    done: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("next_move_$index"),
        shape = RoundedCornerShape(14.dp),
        color = if (done) CrimsonPrimary.copy(alpha = 0.14f) else CrimsonBackground.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, if (done) CrimsonPrimary.copy(alpha = 0.45f) else CrimsonBorder),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (done) Brush.linearGradient(listOf(CrimsonPrimary, CrimsonPrimaryDark))
                        else Brush.linearGradient(listOf(CrimsonSecondary, CrimsonSecondary)),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (done) Icons.Filled.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (done) MaterialTheme.colorScheme.onPrimary else CrimsonPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$index. $title",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
