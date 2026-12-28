package com.littleredbigstudio.ui.owner

import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.UploadFile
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.littleredbigstudio.R
import com.littleredbigstudio.brain.CircuitState
import com.littleredbigstudio.brain.HealthStatus
import com.littleredbigstudio.brain.SelfHealingCoordinator
import com.littleredbigstudio.data.BuddyAiRepository
import com.littleredbigstudio.ui.StudioUiState
import com.littleredbigstudio.ui.StudioViewModel
import com.littleredbigstudio.ui.components.GlassCard
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.components.StudioNote
import com.littleredbigstudio.ui.components.StudioPrimaryButton
import com.littleredbigstudio.ui.components.StudioReadout
import com.littleredbigstudio.ui.home.queryDisplayName
import com.littleredbigstudio.ui.theme.CrimsonBackground
import com.littleredbigstudio.ui.theme.CrimsonBorder
import com.littleredbigstudio.ui.theme.CrimsonDestructive
import com.littleredbigstudio.ui.theme.CrimsonGold
import com.littleredbigstudio.ui.theme.CrimsonPrimary
import com.littleredbigstudio.ui.theme.CrimsonSecondary

/**
 * Strictly Owner-Only dashboard protecting AI Brain Management, Red's Ways Of Thinking
 * integrity inspection, Voice Management, Self-Healing controls, Rollback Checkpoints,
 * and System Health Diagnostics behind a salted SHA-256 local PIN gate.
 */
@Composable
fun OwnerDashboardScreen(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var pinInput by remember { mutableStateOf("") }
    var checkpointLabel by remember { mutableStateOf("") }
    var selectedPrimaryUri by remember { mutableStateOf<Uri?>(null) }
    var selectedPrimaryName by remember { mutableStateOf<String?>(null) }
    var selectedIndexUri by remember { mutableStateOf<Uri?>(null) }
    var selectedIndexName by remember { mutableStateOf<String?>(null) }
    var selectedConfigUri by remember { mutableStateOf<Uri?>(null) }
    var selectedConfigName by remember { mutableStateOf<String?>(null) }

    var workerUrlInput by remember(uiState.studio.ownerWorkerConfig.workerUrl) {
        mutableStateOf(uiState.studio.ownerWorkerConfig.workerUrl)
    }
    var workerTokenInput by remember(uiState.studio.ownerWorkerConfig.sharedToken) {
        mutableStateOf(uiState.studio.ownerWorkerConfig.sharedToken)
    }

    val primaryModelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedPrimaryUri = uri
            selectedPrimaryName = queryDisplayName(context, uri) ?: "buddy_voice.pth"
        }
    }
    val indexFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedIndexUri = uri
            selectedIndexName = queryDisplayName(context, uri) ?: "added.index"
        }
    }
    val configFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedConfigUri = uri
            selectedConfigName = queryDisplayName(context, uri) ?: "config.json"
        }
    }
    val hasPin = viewModel.hasOwnerPin()

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "owner_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("owner_back_button"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                            tint = CrimsonPrimary,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "OWNER CONTROL CENTER",
                            style = MaterialTheme.typography.labelMedium,
                            color = CrimsonPrimary,
                        )
                        Text(
                            text = "Health, AI Brain & Voice Security",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (uiState.ownerUnlocked) {
                        IconButton(
                            onClick = viewModel::lockOwnerMode,
                            modifier = Modifier.testTag("owner_lock_button"),
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = "Lock Owner Mode", tint = CrimsonGold)
                        }
                    }
                }
            }

            if (!uiState.ownerUnlocked) {
                item(key = "owner_gate") {
                    GlassCard(borderColor = CrimsonPrimary.copy(alpha = 0.55f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.Shield, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(28.dp))
                            Column {
                                Text(
                                    text = if (hasPin) "Owner PIN Required" else "Set Up Owner PIN",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (hasPin) {
                                        "Ordinary Studio users cannot access AI Brain settings, Red's Ways Of Thinking integrity, Voice management, or Self-Healing controls."
                                    } else {
                                        "Create a 4+ digit Owner PIN stored locally as a salted SHA-256 hash. No hardcoded password exists."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { if (it.length <= 12) pinInput = it.filter(Char::isDigit) },
                            label = { Text(if (hasPin) "Enter Owner PIN" else "Choose 4+ digit PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CrimsonPrimary,
                                unfocusedBorderColor = CrimsonBorder,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("owner_pin_input"),
                        )
                        if (!uiState.ownerFeedback.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            StudioNote(uiState.ownerFeedback.orEmpty())
                        }
                        Spacer(Modifier.height(12.dp))
                        StudioPrimaryButton(
                            text = if (hasPin) "Unlock Owner Controls" else "Create PIN & Unlock",
                            icon = Icons.Filled.LockOpen,
                            onClick = {
                                if (hasPin) viewModel.unlockOwnerMode(pinInput) else viewModel.setupOwnerPin(pinInput)
                                pinInput = ""
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("owner_unlock_button"),
                        )
                    }
                }
            } else {
                // 1. System Health Dashboard
                item(key = "health_card") {
                    val integrity = remember(uiState.ownerUnlocked) { viewModel.thinkingIntegrity() }
                    GlassCard(borderColor = CrimsonPrimary.copy(alpha = 0.45f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.HealthAndSafety, contentDescription = null, tint = CrimsonPrimary)
                                Text("System Health Dashboard", style = MaterialTheme.typography.titleMedium)
                            }
                            StudioGhostButton(
                                text = "Run Check",
                                icon = Icons.Filled.Refresh,
                                onClick = viewModel::runSystemHealthCheck,
                                modifier = Modifier.testTag("run_health_check_button"),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StudioReadout(
                                "Private Brain",
                                "${integrity.loadedCount}/${integrity.expectedCount}",
                                modifier = Modifier.weight(1f),
                            )
                            StudioReadout(
                                "Primary AI",
                                BuddyAiRepository.PRIMARY_MODEL,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            uiState.healthComponents.forEach { comp ->
                                val dotColor = when (comp.status) {
                                    HealthStatus.HEALTHY -> CrimsonGold
                                    HealthStatus.DEGRADED -> CrimsonPrimary
                                    HealthStatus.UNAVAILABLE -> CrimsonDestructive
                                    HealthStatus.UNKNOWN -> CrimsonBorder
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = CrimsonBackground.copy(alpha = 0.7f),
                                    border = BorderStroke(1.dp, CrimsonBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(dotColor),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${comp.name} · ${comp.status.label}",
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                comp.detail + (comp.lastLatencyMs?.let { " (${it}ms)" } ?: ""),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (comp.circuitState != CircuitState.CLOSED || comp.consecutiveFailures > 0) {
                                            StudioGhostButton(
                                                text = "Reset",
                                                onClick = { viewModel.resetServiceCircuit(comp.id) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. AI Brain Management (Red's Ways Of Thinking)
                item(key = "ai_brain_card") {
                    val sec = uiState.studio.ownerSecurity
                    val integrity = remember(uiState.ownerUnlocked) { viewModel.thinkingIntegrity() }
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Psychology, contentDescription = null, tint = CrimsonPrimary)
                            Text("AI Brain & Private Knowledge", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        StudioNote(
                            "Red's Ways Of Thinking status: ${if (integrity.verifiedIntact) "INTACT" else "CHECK REQUIRED"} " +
                                "(${integrity.loadedCount}/${integrity.expectedCount} verbatim entries loaded privately). " +
                                "Raw source text is never surfaced to ordinary Studio users.",
                        )
                        Spacer(Modifier.height(10.dp))
                        ToggleRow(
                            title = "Red's Ways Of Thinking Lens",
                            subtitle = "Guides Buddy's private creative & epistemic framing",
                            checked = sec.redThinkingEnabled,
                            onCheckedChange = viewModel::toggleRedThinkingLens,
                        )
                        Spacer(Modifier.height(8.dp))
                        ToggleRow(
                            title = "Free Live Web Research",
                            subtitle = "DuckDuckGo Instant Answer + Wikipedia fallback (zero API key)",
                            checked = sec.webResearchEnabled,
                            onCheckedChange = viewModel::toggleWebResearch,
                        )
                        Spacer(Modifier.height(8.dp))
                        StudioReadout(
                            "Active Model Pair",
                            "${BuddyAiRepository.PRIMARY_MODEL} (LOW) → ${BuddyAiRepository.FALLBACK_MODEL} (MINIMAL)",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // 3. Owner Private Trained Buddy Voice Model & HTTPS RVC Worker
                item(key = "owner_voice_card") {
                    val ownerModel = uiState.studio.ownerBuddyModel
                    val worker = uiState.studio.ownerWorkerConfig
                    GlassCard(borderColor = CrimsonGold.copy(alpha = 0.45f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = CrimsonGold)
                            Text("Private Buddy Default Voice Model", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Owner-only private storage (.pth, .onnx, or .safetensors + optional .index & .json). Inspects architecture, sample rate, F0 pitch & index compatibility before allowing activation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StudioReadout(
                                "Default Voice",
                                if (ownerModel?.activeDefault == true) "${ownerModel.displayName} (Default)" else "${uiState.studio.voiceProfile.speakerId} (Fallback)",
                                modifier = Modifier.weight(1f),
                            )
                            StudioReadout(
                                "Playback Engine",
                                if (uiState.voiceState.usingTrainedModel) "Trained RVC" else "Device TTS Fallback",
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        StudioNote(uiState.voiceState.statusNote)

                        Spacer(Modifier.height(10.dp))
                        Text("IMPORT TRAINED MODEL BUNDLE (PRIVATE)", style = MaterialTheme.typography.labelMedium, color = CrimsonPrimary)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StudioGhostButton(
                                text = selectedPrimaryName ?: "Pick .pth / .onnx",
                                icon = Icons.Filled.UploadFile,
                                onClick = { primaryModelPicker.launch(arrayOf("*/*")) },
                                modifier = Modifier.weight(1f).testTag("owner_pick_model_button"),
                            )
                            StudioGhostButton(
                                text = selectedIndexName ?: "+ .index (opt)",
                                onClick = { indexFilePicker.launch(arrayOf("*/*")) },
                                modifier = Modifier.weight(1f).testTag("owner_pick_index_button"),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StudioGhostButton(
                                text = selectedConfigName ?: "+ config.json (opt)",
                                onClick = { configFilePicker.launch(arrayOf("application/json", "*/*")) },
                                modifier = Modifier.weight(1f).testTag("owner_pick_config_button"),
                            )
                            StudioPrimaryButton(
                                text = "Inspect & Validate",
                                enabled = selectedPrimaryUri != null,
                                onClick = {
                                    val uri = selectedPrimaryUri ?: return@StudioPrimaryButton
                                    viewModel.importAndValidateOwnerBuddyModel(
                                        primaryUri = uri,
                                        primaryName = selectedPrimaryName ?: "buddy_model.pth",
                                        indexUri = selectedIndexUri,
                                        indexName = selectedIndexName,
                                        configUri = selectedConfigUri,
                                    )
                                },
                                modifier = Modifier.weight(1f).testTag("owner_validate_model_button"),
                            )
                        }

                        if (!uiState.ownerModelValidationNote.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            StudioNote(uiState.ownerModelValidationNote.orEmpty())
                        }

                        if (ownerModel != null) {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = CrimsonBackground.copy(alpha = 0.78f),
                                border = BorderStroke(1.dp, if (ownerModel.activeDefault) CrimsonGold else CrimsonPrimary),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = "${ownerModel.displayName} (${ownerModel.format.uppercase()})",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (ownerModel.activeDefault) CrimsonGold else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(onClick = viewModel::clearOwnerBuddyModel, modifier = Modifier.testTag("owner_clear_model_button")) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete private model", tint = CrimsonDestructive)
                                        }
                                    }
                                    Text(
                                        text = "${ownerModel.architecture} · ${ownerModel.sampleRateHz / 1000} kHz · ${ownerModel.embedderHint} · F0=${ownerModel.f0PitchGuided}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "SHA-256: ${ownerModel.sha256.take(18)}… · Index: ${if (ownerModel.indexPath != null) "Attached & Verified" else "None"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CrimsonGold,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        StudioGhostButton(
                                            text = "Run Test Speech",
                                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                                            onClick = viewModel::runOwnerModelTestSpeech,
                                            modifier = Modifier.weight(1f).testTag("owner_test_model_button"),
                                        )
                                        StudioPrimaryButton(
                                            text = if (ownerModel.activeDefault) "Active Default" else "Approve Default",
                                            icon = Icons.Filled.CheckCircle,
                                            enabled = ownerModel.validated,
                                            onClick = viewModel::approveAndActivateOwnerBuddyModel,
                                            modifier = Modifier.weight(1f).testTag("owner_approve_model_button"),
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Text("ZERO-COST PRIVATE HTTPS PROCESSING WORKER (APPLIO / COLAB)", style = MaterialTheme.typography.labelMedium, color = CrimsonPrimary)
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = workerUrlInput,
                            onValueChange = { workerUrlInput = it },
                            label = { Text("HTTPS Worker URL (https://…)") },
                            placeholder = { Text("https://your-colab-or-tunnel.trycloudflare.com") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                            modifier = Modifier.fillMaxWidth().testTag("owner_worker_url_input"),
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = workerTokenInput,
                            onValueChange = { workerTokenInput = it },
                            label = { Text("Shared Bearer Token (optional)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonPrimary, unfocusedBorderColor = CrimsonBorder),
                            modifier = Modifier.fillMaxWidth().testTag("owner_worker_token_input"),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StudioGhostButton(
                                text = "Save Worker",
                                onClick = { viewModel.updateOwnerWorkerConfig(workerUrlInput, workerTokenInput) },
                                modifier = Modifier.weight(1f).testTag("owner_save_worker_button"),
                            )
                            StudioPrimaryButton(
                                text = if (uiState.workerHealthBusy) "Checking…" else "Test Worker",
                                icon = Icons.Filled.CloudDone,
                                enabled = !uiState.workerHealthBusy,
                                onClick = {
                                    viewModel.updateOwnerWorkerConfig(workerUrlInput, workerTokenInput)
                                    viewModel.testOwnerWorkerConnection()
                                },
                                modifier = Modifier.weight(1f).testTag("owner_test_worker_button"),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        StudioNote("Worker Status: ${worker.lastHealthStatus}")

                        Spacer(Modifier.height(8.dp))
                        var showWorkerGuide by remember { mutableStateOf(false) }
                        var guideCopied by remember { mutableStateOf(false) }
                        val clipboard = LocalClipboardManager.current
                        val workerGuideSpec = """
                            Free ${'$'}0 Colab / Applio FastAPI Worker Endpoints:
                            1. GET  /health          -> {"engines":["RVC v2","Demucs","RMVPE"]}
                            2. POST /buddy/tts       -> multipart(text, model, index, architecture, sample_rate) -> audio/wav
                            3. POST /separate        -> multipart(audio, quality) -> {"instrumental_url","vocals_url"}
                            4. POST /rvc/convert     -> multipart(vocals, model, index, pitch, formant_shift, f0_method, embedder, protect, rms_mix_rate, de_ess, de_reverb, auto_pitch_key) -> audio/wav
                            5. POST /rvc/train       -> multipart(profile_name, samples_0.., sample_rate, f0_method) -> {"model_url","index_url"}
                            Auth Header (if token set): Authorization: Bearer <shared_token>
                            Tunnel via Cloudflare Quick Tunnel: cloudflared tunnel --url http://localhost:8000
                        """.trimIndent()
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CrimsonBackground.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, CrimsonBorder),
                            onClick = { showWorkerGuide = !showWorkerGuide },
                            modifier = Modifier.fillMaxWidth().testTag("owner_worker_guide_toggle"),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Free \$0 Colab / Applio Worker Guide", style = MaterialTheme.typography.titleSmall, color = CrimsonGold)
                                    Icon(
                                        imageVector = if (showWorkerGuide) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = if (showWorkerGuide) "Hide worker guide" else "Show worker guide",
                                        tint = CrimsonGold,
                                    )
                                }
                                if (showWorkerGuide) {
                                    Text(
                                        text = workerGuideSpec,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    StudioGhostButton(
                                        text = if (guideCopied) "Copied Endpoint Spec!" else "Copy Worker Spec",
                                        icon = Icons.Filled.ContentCopy,
                                        onClick = {
                                            clipboard.setText(AnnotatedString(workerGuideSpec))
                                            guideCopied = true
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("owner_copy_worker_spec_button"),
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Rollback Checkpoints & Failover Policy Matrix
                item(key = "rollback_card") {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Restore, contentDescription = null, tint = CrimsonPrimary)
                            Text("Config Rollback Checkpoints", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = checkpointLabel,
                                onValueChange = { checkpointLabel = it },
                                label = { Text("Checkpoint name") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CrimsonPrimary,
                                    unfocusedBorderColor = CrimsonBorder,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            StudioPrimaryButton(
                                text = "Save",
                                onClick = {
                                    viewModel.createConfigCheckpoint(checkpointLabel.ifBlank { "Snapshot" })
                                    checkpointLabel = ""
                                },
                                modifier = Modifier.testTag("save_checkpoint_button"),
                            )
                        }
                        if (!uiState.ownerFeedback.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            StudioNote(uiState.ownerFeedback.orEmpty())
                        }
                        Spacer(Modifier.height(8.dp))
                        uiState.studio.checkpoints.forEach { cp ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CrimsonBackground.copy(alpha = 0.65f))
                                    .border(1.dp, CrimsonBorder, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cp.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Voice: ${cp.voiceProfile.speakerId} · Red Lens: ${if (cp.redThinkingEnabled) "On" else "Off"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                StudioGhostButton(
                                    text = "Restore",
                                    onClick = { viewModel.restoreConfigCheckpoint(cp.id) },
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Text("FAILOVER SAFETY POLICY", style = MaterialTheme.typography.labelMedium, color = CrimsonPrimary)
                        Spacer(Modifier.height(6.dp))
                        SelfHealingCoordinator.FAILOVER_POLICY.forEach { rule ->
                            Text(
                                text = "${if (rule.approved) "ALLOWED" else "BLOCKED"}: ${rule.requested} → ${rule.target} — ${rule.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (rule.approved) CrimsonGold else CrimsonDestructive,
                                modifier = Modifier.padding(vertical = 2.dp),
                            )
                        }
                    }
                }

                // 5. Redacted Diagnostic Log
                if (uiState.diagnosticEvents.isNotEmpty()) {
                    item(key = "diag_log") {
                        GlassCard {
                            Text("DIAGNOSTIC EVENT LOG (REDACTED)", style = MaterialTheme.typography.labelMedium, color = CrimsonPrimary)
                            Spacer(Modifier.height(8.dp))
                            uiState.diagnosticEvents.take(15).forEach { evt ->
                                Text(
                                    text = "[${evt.level}] ${evt.component}: ${evt.message}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = if (evt.level == "ERROR") CrimsonDestructive else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CrimsonBackground.copy(alpha = 0.65f))
            .border(1.dp, CrimsonBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CrimsonPrimary,
                checkedTrackColor = CrimsonSecondary,
            ),
        )
    }
}
