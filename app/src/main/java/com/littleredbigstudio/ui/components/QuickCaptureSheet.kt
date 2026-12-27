package com.littleredbigstudio.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.littleredbigstudio.audio.BeatEnergyEngine
import com.littleredbigstudio.ui.theme.CrimsonBackground
import com.littleredbigstudio.ui.theme.CrimsonBorder
import com.littleredbigstudio.ui.theme.CrimsonGold
import com.littleredbigstudio.ui.theme.CrimsonPrimary
import com.littleredbigstudio.ui.theme.LocalStudioPalette
import com.littleredbigstudio.ui.theme.StudioHaptics

private val VOICE_COMMAND_EXAMPLES = listOf(
    "Open Mix",
    "Open Cinema",
    "Open Mind",
    "Open Vault",
    "Critique my song",
    "Save checkpoint",
    "OLED on",
)

/**
 * Hands-Free Voice-to-Song Capture & Voice Command Modal Sheet.
 * Launched from the header mic icon, the Android Home-Screen Widget, or the Quick Settings Tile.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickCaptureSheet(
    currentBpm: Int,
    onDismiss: () -> Unit,
    onCreateProject: (spokenText: String, bpm: Int) -> Unit,
    onExecuteCommand: (commandText: String) -> String,
) {
    val context = LocalContext.current
    val palette = LocalStudioPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var capturedText by remember { mutableStateOf("") }
    var bpm by remember(currentBpm) { mutableIntStateOf(currentBpm) }
    var listening by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Tap the mic to capture a lyric, hummed idea, or Studio command.") }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }

    DisposableEffect(Unit) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                listening = true
                statusText = "Listening… speak your lyric spark or voice command."
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                listening = false
            }
            override fun onError(error: Int) {
                listening = false
                statusText = "Didn't catch that. Tap mic to try again or type below."
            }
            override fun onResults(results: Bundle?) {
                listening = false
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
                if (!spoken.isNullOrBlank()) {
                    capturedText = spoken
                    statusText = "Captured! Run as command or save as a brand-new Studio project."
                    StudioHaptics.checkpointSaved(context)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) capturedText = partial
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose { runCatching { recognizer?.destroy() } }
    }

    fun startListening() {
        val sr = recognizer ?: run {
            statusText = "Speech recognition unavailable on this device. Type your spark below."
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        runCatching { sr.startListening(intent) }.onFailure {
            statusText = "Could not start microphone."
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMicPermission = granted
        if (granted) startListening()
        else statusText = "Microphone permission denied. You can still type and tap BPM."
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF100607),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "INSTANT CAPTURE & VOICE COMMANDS",
                        style = MaterialTheme.typography.labelMedium,
                        color = CrimsonGold,
                    )
                    Text(
                        text = "Hands-Free Studio",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                    )
                }
                StudioChip("$bpm BPM", highlighted = true)
            }

            // Big tactile mic + Tap BPM row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Transparent,
                    border = BorderStroke(
                        2.dp,
                        if (listening) CrimsonGold else palette.primary,
                    ),
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    if (listening) CrimsonGold.copy(alpha = 0.4f) else palette.primary.copy(alpha = 0.35f),
                                    Color.Black,
                                ),
                            ),
                        )
                        .clickable {
                            StudioHaptics.buddyHeartbeat(context)
                            if (listening) {
                                listening = false
                                runCatching { recognizer?.stopListening() }
                            } else if (hasMicPermission) {
                                startListening()
                            } else {
                                permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                        .testTag("quick_capture_mic_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (listening) Icons.Filled.MicOff else Icons.Filled.Mic,
                            contentDescription = if (listening) "Stop listening" else "Start voice capture",
                            tint = if (listening) CrimsonGold else Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    StudioGhostButton(
                        text = "Tap Tempo ($bpm BPM)",
                        icon = Icons.Filled.GraphicEq,
                        onClick = {
                            val tapped = BeatEnergyEngine.tapTempo()
                            bpm = tapped
                            StudioHaptics.detentTick(context)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_capture_tap_bpm"),
                    )
                }
            }

            OutlinedTextField(
                value = capturedText,
                onValueChange = { capturedText = it },
                label = { Text("Lyric spark or voice command") },
                placeholder = { Text("e.g. \"Crimson shadow chorus\" or \"Open Mind\"") },
                minLines = 2,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.primary,
                    unfocusedBorderColor = CrimsonBorder,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_capture_input"),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StudioPrimaryButton(
                    text = "Save as New Project",
                    icon = Icons.Filled.AddCircle,
                    enabled = capturedText.isNotBlank(),
                    onClick = {
                        onCreateProject(capturedText.trim(), bpm)
                        StudioHaptics.checkpointSaved(context)
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_capture_save_project"),
                )
                StudioGhostButton(
                    text = "Run Cmd",
                    icon = Icons.Filled.PlayArrow,
                    enabled = capturedText.isNotBlank(),
                    onClick = {
                        statusText = onExecuteCommand(capturedText.trim())
                        StudioHaptics.softTap(context)
                    },
                    modifier = Modifier.testTag("quick_capture_run_command"),
                )
            }

            Text(
                text = "QUICK VOICE COMMANDS",
                style = MaterialTheme.typography.labelSmall,
                color = CrimsonPrimary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VOICE_COMMAND_EXAMPLES.forEach { cmd ->
                    Surface(
                        shape = CircleShape,
                        color = CrimsonBackground,
                        border = BorderStroke(1.dp, CrimsonBorder),
                        modifier = Modifier
                            .clickable {
                                capturedText = cmd
                                statusText = onExecuteCommand(cmd)
                                StudioHaptics.softTap(context)
                            },
                    ) {
                        Text(
                            text = cmd,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}
