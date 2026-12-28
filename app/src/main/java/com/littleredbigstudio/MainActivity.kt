package com.littleredbigstudio

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.google.firebase.auth.FirebaseAuth
import com.littleredbigstudio.audio.BeatEnergyEngine
import com.littleredbigstudio.model.StudioTab
import com.littleredbigstudio.ui.StudioViewModel
import com.littleredbigstudio.ui.artists.ArtistsScreen
import com.littleredbigstudio.ui.artists.PublicStationScreen
import com.littleredbigstudio.ui.auth.AuthScreen
import com.littleredbigstudio.ui.components.AnimatedCrimsonBackground
import com.littleredbigstudio.ui.components.AnimatedEqualizerBars
import com.littleredbigstudio.ui.components.QuickCaptureSheet
import com.littleredbigstudio.ui.components.StudioLogoImage
import com.littleredbigstudio.ui.components.StudioSplashScreen
import com.littleredbigstudio.ui.create.CreateScreen
import com.littleredbigstudio.ui.home.HomeScreen
import com.littleredbigstudio.ui.legends.LegendsScreen
import com.littleredbigstudio.ui.mind.MindOfRedScreen
import com.littleredbigstudio.ui.mix.MixScreen
import com.littleredbigstudio.ui.owner.OwnerDashboardScreen
import com.littleredbigstudio.ui.theme.LittleRedsBigStudioTheme
import com.littleredbigstudio.ui.theme.LocalStudioPalette
import com.littleredbigstudio.ui.theme.StudioHaptics
import com.littleredbigstudio.ui.vault.ReleaseVaultScreen
import com.littleredbigstudio.ui.video.VideoScreen
import com.littleredbigstudio.ui.voice.MyVoiceInSongScreen
import com.littleredbigstudio.ui.voice.VoiceLibraryScreen
import com.littleredbigstudio.widget.QuickCaptureWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

@Serializable
object StudioHomeRoute

@Serializable
object AuthRoute

@Serializable
object OwnerDashboardRoute

@Serializable
object MindOfRedRoute

@Serializable
object VaultRoute

@Serializable
object LegendsRoute

@Serializable
object MyVoiceSongRoute

@Serializable
object VoiceLibraryRoute

@Serializable
data class StationRoute(val handle: String)

class MainActivity : ComponentActivity() {
    private var launchQuickCapture by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // CRITICAL: Configure Firebase App Check with launch intent BEFORE Compose UI or ViewModels.
        configureAppCheck(this, intent)

        launchQuickCapture = intent?.getBooleanExtra(QuickCaptureWidgetProvider.EXTRA_QUICK_CAPTURE, false) == true

        enableEdgeToEdge()
        setContent {
            val studioVm: StudioViewModel = viewModel()
            val uiState by studioVm.uiState.collectAsStateWithLifecycle()
            LittleRedsBigStudioTheme(
                paletteId = uiState.studio.roomPaletteId,
                oledTrueBlack = uiState.studio.oledTrueBlack,
            ) {
                StudioApp(
                    viewModel = studioVm,
                    openQuickCaptureOnStart = launchQuickCapture,
                    onConsumeQuickCapture = { launchQuickCapture = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(QuickCaptureWidgetProvider.EXTRA_QUICK_CAPTURE, false)) {
            launchQuickCapture = true
        }
    }
}

private data class TabMeta(
    val tab: StudioTab,
    val icon: ImageVector,
    val labelRes: Int,
)

private val STUDIO_TABS = listOf(
    TabMeta(StudioTab.HOME, Icons.Filled.Explore, R.string.tab_home),
    TabMeta(StudioTab.CREATE, Icons.Filled.Mic, R.string.tab_create),
    TabMeta(StudioTab.MIX, Icons.Filled.Tune, R.string.tab_mix),
    TabMeta(StudioTab.VIDEO, Icons.Filled.Movie, R.string.tab_video),
    TabMeta(StudioTab.ARTISTS, Icons.Filled.Group, R.string.tab_artists),
)

@Composable
private fun StudioApp(
    viewModel: StudioViewModel,
    openQuickCaptureOnStart: Boolean = false,
    onConsumeQuickCapture: () -> Unit = {},
) {
    val context = LocalContext.current
    val palette = LocalStudioPalette.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val beatState by BeatEnergyEngine.state.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    var showSplash by remember { mutableStateOf(!openQuickCaptureOnStart) }
    var showQuickCapture by remember { mutableStateOf(false) }

    LaunchedEffect(openQuickCaptureOnStart) {
        if (openQuickCaptureOnStart) {
            showSplash = false
            showQuickCapture = true
            onConsumeQuickCapture()
        }
    }

    LaunchedEffect(uiState.studio.bpm) {
        BeatEnergyEngine.setBpm(uiState.studio.bpm)
    }

    // Bind Firebase Auth state changes to auth-gated Firestore sync lifecycle
    DisposableEffect(viewModel) {
        val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull()
        val listener = auth?.let { firebaseAuth ->
            FirebaseAuth.AuthStateListener { authInstance ->
                val user = authInstance.currentUser
                viewModel.bindFirebaseUser(user?.uid, user?.email, user?.displayName)
            }
        }
        if (auth != null && listener != null) {
            auth.addAuthStateListener(listener)
        } else {
            viewModel.bindFirebaseUser(null, null, null)
        }
        onDispose {
            if (auth != null && listener != null) {
                auth.removeAuthStateListener(listener)
            }
        }
    }

    // Hard safety timeout so the animated splash can never linger even on slow devices
    LaunchedEffect(Unit) {
        delay(3400)
        showSplash = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedCrimsonBackground(beatPulse = beatState.beatPulse)

        NavHost(
            navController = navController,
            startDestination = StudioHomeRoute,
            modifier = Modifier.fillMaxSize(),
        ) {
            composable<StudioHomeRoute> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 720.dp

                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        topBar = {
                            Surface(
                                color = palette.background.copy(alpha = 0.90f),
                                border = BorderStroke(0.5.dp, palette.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    StudioLogoImage(
                                        compact = true,
                                        modifier = Modifier
                                            .clickable { viewModel.selectTab(StudioTab.HOME) }
                                            .testTag("header_logo_button"),
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = palette.primary.copy(alpha = 0.14f),
                                            border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.45f)),
                                            modifier = Modifier.clickable {
                                                StudioHaptics.softTap(context)
                                                navController.navigate(MindOfRedRoute)
                                            },
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                            ) {
                                                AnimatedEqualizerBars(
                                                    active = uiState.chatBusy || uiState.voiceState.speaking || uiState.webResearchActive || beatState.isLiveAudio,
                                                    barCount = 3,
                                                    modifier = Modifier.height(14.dp),
                                                )
                                                Text(
                                                    text = stringResource(R.string.buddy_online).uppercase(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = palette.primary,
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                StudioHaptics.buddyHeartbeat(context)
                                                showQuickCapture = true
                                            },
                                            modifier = Modifier.testTag("header_quick_capture_button"),
                                        ) {
                                            Icon(
                                                Icons.Filled.Mic,
                                                contentDescription = "Instant voice capture",
                                                tint = palette.gold,
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                StudioHaptics.softTap(context)
                                                viewModel.setOledTrueBlack(!uiState.studio.oledTrueBlack)
                                            },
                                            modifier = Modifier.testTag("header_oled_toggle_button"),
                                        ) {
                                            Icon(
                                                Icons.Filled.DarkMode,
                                                contentDescription = "Toggle OLED true-black mode",
                                                tint = if (uiState.studio.oledTrueBlack) palette.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        IconButton(
                                            onClick = { navController.navigate(OwnerDashboardRoute) },
                                            modifier = Modifier.testTag("header_owner_button"),
                                        ) {
                                            Icon(
                                                Icons.Filled.Shield,
                                                contentDescription = "Owner Health & Security",
                                                tint = if (uiState.ownerUnlocked) palette.gold else palette.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        bottomBar = {
                            if (!useRail) {
                                NavigationBar(
                                    containerColor = palette.background.copy(alpha = 0.96f),
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ) {
                                    STUDIO_TABS.forEach { meta ->
                                        val selected = uiState.activeTab == meta.tab
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = {
                                                StudioHaptics.softTap(context)
                                                viewModel.selectTab(meta.tab)
                                            },
                                            icon = {
                                                Icon(
                                                    imageVector = meta.icon,
                                                    contentDescription = stringResource(meta.labelRes),
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = stringResource(meta.labelRes),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                )
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = palette.primary,
                                                selectedTextColor = palette.primary,
                                                indicatorColor = palette.primary.copy(alpha = 0.18f),
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                            modifier = Modifier.testTag("nav_tab_${meta.tab.name.lowercase()}"),
                                        )
                                    }
                                }
                            }
                        },
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        ) {
                            if (useRail) {
                                NavigationRail(
                                    containerColor = palette.background.copy(alpha = 0.94f),
                                ) {
                                    Spacer(Modifier.height(12.dp))
                                    STUDIO_TABS.forEach { meta ->
                                        val selected = uiState.activeTab == meta.tab
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = {
                                                StudioHaptics.softTap(context)
                                                viewModel.selectTab(meta.tab)
                                            },
                                            icon = {
                                                Icon(
                                                    imageVector = meta.icon,
                                                    contentDescription = stringResource(meta.labelRes),
                                                )
                                            },
                                            label = { Text(stringResource(meta.labelRes), style = MaterialTheme.typography.labelSmall) },
                                            colors = NavigationRailItemDefaults.colors(
                                                selectedIconColor = palette.primary,
                                                selectedTextColor = palette.primary,
                                                indicatorColor = palette.primary.copy(alpha = 0.18f),
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                        )
                                    }
                                }
                            }

                            AnimatedContent(
                                targetState = uiState.activeTab,
                                transitionSpec = {
                                    (fadeIn(tween(220)) + scaleIn(initialScale = 0.985f, animationSpec = tween(220)))
                                        .togetherWith(fadeOut(tween(140)))
                                },
                                label = "studio_tab_transition",
                                modifier = Modifier.weight(1f),
                            ) { currentTab ->
                                when (currentTab) {
                                    StudioTab.HOME -> HomeScreen(
                                        uiState = uiState,
                                        viewModel = viewModel,
                                        beatPulse = beatState.beatPulse,
                                        onOpenAuth = { navController.navigate(AuthRoute) },
                                        onOpenOwnerDashboard = { navController.navigate(OwnerDashboardRoute) },
                                        onOpenMindOfRed = { navController.navigate(MindOfRedRoute) },
                                        onOpenVault = { navController.navigate(VaultRoute) },
                                        onOpenLegends = { navController.navigate(LegendsRoute) },
                                        onOpenMyVoiceSong = { navController.navigate(MyVoiceSongRoute) },
                                        onOpenVoiceLibrary = { navController.navigate(VoiceLibraryRoute) },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    StudioTab.CREATE -> CreateScreen(
                                        uiState = uiState,
                                        viewModel = viewModel,
                                        onOpenMyVoiceSong = { navController.navigate(MyVoiceSongRoute) },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    StudioTab.MIX -> MixScreen(
                                        uiState = uiState,
                                        viewModel = viewModel,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    StudioTab.VIDEO -> VideoScreen(
                                        uiState = uiState,
                                        viewModel = viewModel,
                                        beatPulse = beatState.beatPulse,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    StudioTab.ARTISTS -> key(uiState.firebaseUid ?: "signed_out") {
                                        ArtistsScreen(
                                            uiState = uiState,
                                            viewModel = viewModel,
                                            onOpenAuth = { navController.navigate(AuthRoute) },
                                            onOpenStation = { handle -> navController.navigate(StationRoute(handle)) },
                                            onOpenOwnerDashboard = { navController.navigate(OwnerDashboardRoute) },
                                            onOpenVault = { navController.navigate(VaultRoute) },
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            composable<MindOfRedRoute> {
                MindOfRedScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                )
            }

            composable<VaultRoute> {
                ReleaseVaultScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                )
            }

            composable<AuthRoute> {
                AuthScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                )
            }

            composable<OwnerDashboardRoute> {
                OwnerDashboardScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                )
            }

            composable<LegendsRoute> {
                LegendsScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                )
            }

            composable<StationRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<StationRoute>()
                PublicStationScreen(
                    handle = route.handle,
                    uiState = uiState,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                )
            }

            composable<MyVoiceSongRoute> {
                MyVoiceInSongScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onOpenVoiceLibrary = { navController.navigate(VoiceLibraryRoute) },
                    onOpenMixStudio = {
                        navController.popBackStack()
                        viewModel.selectTab(StudioTab.MIX)
                    },
                    onBack = { navController.popBackStack() },
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                )
            }

            composable<VoiceLibraryRoute> {
                VoiceLibraryScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                )
            }
        }

        if (showQuickCapture) {
            QuickCaptureSheet(
                currentBpm = uiState.studio.bpm,
                onDismiss = { showQuickCapture = false },
                onCreateProject = viewModel::createQuickCaptureProject,
                onExecuteCommand = { cmd ->
                    viewModel.handleVoiceCommand(
                        spokenText = cmd,
                        onOpenMindOfRed = {
                            showQuickCapture = false
                            navController.navigate(MindOfRedRoute)
                        },
                        onOpenVault = {
                            showQuickCapture = false
                            navController.navigate(VaultRoute)
                        },
                        onOpenLegends = {
                            showQuickCapture = false
                            navController.navigate(LegendsRoute)
                        },
                        onOpenMyVoiceSong = {
                            showQuickCapture = false
                            navController.navigate(MyVoiceSongRoute)
                        },
                        onOpenVoiceLibrary = {
                            showQuickCapture = false
                            navController.navigate(VoiceLibraryRoute)
                        },
                    )
                },
            )
        }

        // Animated full-screen splash featuring Little Red's exact logo and liquid glowing red bar
        AnimatedVisibility(
            visible = showSplash,
            exit = fadeOut(tween(420)),
        ) {
            StudioSplashScreen(onFinished = { showSplash = false })
        }
    }
}
