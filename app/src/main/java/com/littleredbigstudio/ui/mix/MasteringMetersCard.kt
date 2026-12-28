package com.littleredbigstudio.ui.mix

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.littleredbigstudio.audio.BeatEnergyState
import com.littleredbigstudio.audio.MasteringMeterState
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.components.StudioReadout
import com.littleredbigstudio.ui.theme.LocalStudioPalette
import com.littleredbigstudio.ui.theme.StudioHaptics

/**
 * Broadcast-grade mastering telemetry card displaying live LUFS, True Peak (dBTP),
 * RMS, Crest Factor, Stereo Phase Correlation, A/B DSP Bypass, and BPM Tap Tempo.
 */
@Composable
fun MasteringMetersCard(
    meters: MasteringMeterState,
    beat: BeatEnergyState,
    onToggleBypass: () -> Unit,
    onTapTempo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStudioPalette.current
    val context = LocalContext.current
    val view = LocalView.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0C0506))
            .border(1.dp, if (meters.bypassed) palette.gold.copy(alpha = 0.55f) else palette.primary.copy(alpha = 0.42f), RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = palette.primary)
                Text(
                    text = if (meters.dspAttached) "HARDWARE DSP CHAIN" else "MASTERING METERS",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.gold,
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.primary.copy(alpha = if (beat.isLiveAudio) 0.25f else 0.14f),
                border = BorderStroke(1.dp, palette.border),
            ) {
                Text(
                    text = beat.sourceLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (beat.isLiveAudio) palette.gold else palette.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }

        // Triple vertical segmented LED meter bank (IN / GR / OUT)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            MeterBarColumn("BASS", beat.bass, palette.primary, palette.gold, Modifier.weight(1f))
            MeterBarColumn("MID", beat.mid, palette.primary, palette.gold, Modifier.weight(1f))
            MeterBarColumn("HIGH", beat.high, palette.ember, palette.gold, Modifier.weight(1f))
            MeterBarColumn("PEAK", ((meters.truePeakDb + 24f) / 24f).coerceIn(0f, 1f), palette.primary, Color(0xFFFF3B30), Modifier.weight(1f))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            StudioReadout("LUFS", "${"%.1f".format(meters.lufsEstimate)}", modifier = Modifier.weight(1f))
            StudioReadout("Peak", "${"%.1f".format(meters.truePeakDb)} dB", modifier = Modifier.weight(1f))
            StudioReadout("Crest", "${"%.1f".format(meters.crestFactorDb)}", modifier = Modifier.weight(1f))
            StudioReadout("Phase", "${"%.2f".format(meters.stereoCorrelation)}", modifier = Modifier.weight(1f))
        }

        Text(
            text = meters.hardwareSummary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            StudioGhostButton(
                text = if (meters.bypassed) "A/B: DRY (BYPASSED)" else "A/B: MASTERED",
                icon = Icons.AutoMirrored.Filled.CompareArrows,
                onClick = {
                    StudioHaptics.detentTick(view, context)
                    onToggleBypass()
                },
                modifier = Modifier.weight(1.1f).testTag("mix_ab_bypass_button"),
            )
            StudioGhostButton(
                text = "Tap ${beat.bpm} BPM",
                icon = Icons.Filled.Speed,
                onClick = {
                    StudioHaptics.detentTick(view, context)
                    onTapTempo()
                },
                modifier = Modifier.weight(0.9f).testTag("mix_tap_bpm_button"),
            )
        }
    }
}

@Composable
private fun MeterBarColumn(
    label: String,
    level: Float,
    lowColor: Color,
    peakColor: Color,
    modifier: Modifier = Modifier,
) {
    val segments = 8
    val lit = (level.coerceIn(0f, 1f) * segments).toInt()
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
            for (s in segments downTo 1) {
                val active = s <= lit
                val color = when {
                    !active -> Color(0xFF1D0D0E)
                    s >= 7 -> peakColor
                    else -> lowColor
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(
                            if (active) Brush.horizontalGradient(listOf(color.copy(alpha = 0.8f), color))
                            else Brush.horizontalGradient(listOf(color, color)),
                        ),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
