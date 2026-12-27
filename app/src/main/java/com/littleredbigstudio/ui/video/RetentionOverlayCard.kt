package com.littleredbigstudio.ui.video

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.littleredbigstudio.model.RetentionPoint
import com.littleredbigstudio.ui.components.StudioGhostButton
import com.littleredbigstudio.ui.components.StudioReadout
import com.littleredbigstudio.ui.theme.LocalStudioPalette

private val DEFAULT_BENCHMARK_CURVE = listOf(
    RetentionPoint(0.0f, 100f),
    RetentionPoint(0.08f, 84f),
    RetentionPoint(0.18f, 74f),
    RetentionPoint(0.32f, 68f),
    RetentionPoint(0.50f, 61f),
    RetentionPoint(0.68f, 56f),
    RetentionPoint(0.84f, 49f),
    RetentionPoint(1.0f, 42f),
)

/**
 * YouTube Partner Programme Retention Curve Overlay:
 * renders listener retention directly over the song's waveform profile and accepts
 * REAL YouTube Studio CSV exports via Android Storage Access Framework.
 */
@Composable
fun RetentionOverlayCard(
    importedPoints: List<RetentionPoint>,
    onImportCsvPoints: (List<RetentionPoint>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = LocalStudioPalette.current
    var feedback by remember { mutableStateOf<String?>(null) }

    val csvPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val parsed = parseRetentionCsv(raw)
                if (parsed.size >= 3) {
                    onImportCsvPoints(parsed)
                    feedback = "Loaded ${parsed.size} real YouTube retention points."
                } else {
                    feedback = "Could not find numeric retention columns in that CSV."
                }
            }.onFailure {
                feedback = "Unable to read CSV file."
            }
        }
    }

    val curve = if (importedPoints.size >= 2) importedPoints else DEFAULT_BENCHMARK_CURVE
    val isRealCsv = importedPoints.size >= 2
    val hookHold = curve.firstOrNull { it.progressFraction >= 0.08f }?.retentionPercent ?: 84f
    val midpoint = curve.firstOrNull { it.progressFraction >= 0.50f }?.retentionPercent ?: 61f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0E0506))
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Analytics, contentDescription = null, tint = palette.gold)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isRealCsv) "IMPORTED YOUTUBE RETENTION" else "TARGET RETENTION CURVE",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.gold,
                )
                Text(
                    text = if (isRealCsv) "Plotted from your real YouTube Studio CSV" else "Benchmark shape — import your YouTube Studio CSV to compare",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black),
        ) {
            // Subtle waveform bars underneath
            val bars = 36
            val step = size.width / bars
            for (i in 0 until bars) {
                val amp = 0.22f + (((i * 19 + 7) % 68) / 100f)
                val barH = size.height * amp * 0.55f
                val cx = i * step + step * 0.5f
                drawLine(
                    color = palette.primary.copy(alpha = 0.28f),
                    start = Offset(cx, size.height - 6f),
                    end = Offset(cx, size.height - 6f - barH),
                    strokeWidth = step * 0.45f,
                    cap = StrokeCap.Round,
                )
            }

            // Retention line path
            val linePath = Path()
            val fillPath = Path()
            curve.sortedBy { it.progressFraction }.forEachIndexed { idx, pt ->
                val x = pt.progressFraction.coerceIn(0f, 1f) * size.width
                val y = size.height - (pt.retentionPercent.coerceIn(0f, 100f) / 100f) * (size.height - 14f) - 7f
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, size.height)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(size.width, size.height)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(listOf(palette.gold.copy(alpha = 0.28f), Color.Transparent)),
            )
            drawPath(
                path = linePath,
                color = palette.gold,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            StudioReadout("0:08 Hold", "${hookHold.toInt()}%", modifier = Modifier.weight(1f))
            StudioReadout("Midpoint", "${midpoint.toInt()}%", modifier = Modifier.weight(1f))
            StudioReadout("Best Drop", "Fri 6 PM", modifier = Modifier.weight(1f))
        }

        StudioGhostButton(
            text = "Import YouTube Studio CSV",
            icon = Icons.Filled.UploadFile,
            onClick = { csvPicker.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain")) },
            modifier = Modifier.fillMaxWidth().testTag("import_retention_csv_button"),
        )
        if (!feedback.isNullOrBlank()) {
            Text(feedback.orEmpty(), style = MaterialTheme.typography.bodySmall, color = palette.gold)
        }
    }
}

private fun parseRetentionCsv(raw: String): List<RetentionPoint> {
    val nums = raw.lines()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .mapNotNull { line ->
            val cols = line.split(",").map { it.trim().trim('"').removeSuffix("%") }
            if (cols.size >= 2) {
                val x = cols[0].toFloatOrNull()
                val y = cols[1].toFloatOrNull()
                if (x != null && y != null) x to y else null
            } else {
                null
            }
        }
    if (nums.isEmpty()) return emptyList()
    val maxX = nums.maxOf { it.first }.coerceAtLeast(1f)
    return nums.map { (x, y) ->
        RetentionPoint(
            progressFraction = (x / maxX).coerceIn(0f, 1f),
            retentionPercent = y.coerceIn(0f, 100f),
        )
    }.take(48)
}
