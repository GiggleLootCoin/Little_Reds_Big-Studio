package com.littleredbigstudio.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.littleredbigstudio.R
import com.littleredbigstudio.ui.theme.CrimsonEmber
import com.littleredbigstudio.ui.theme.CrimsonGold
import com.littleredbigstudio.ui.theme.CrimsonLiveDot
import com.littleredbigstudio.ui.theme.CrimsonPrimary
import com.littleredbigstudio.ui.theme.CrimsonPrimaryDark
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Full-screen GIF-style animated loading screen built around the generated 9:16
 * LittleRed's Big Studio portrait artwork with looping breathing motion, beat-synced
 * crimson heart/halo glow, perspective stage ripples, dancing waveform bars, glossy
 * title sheen, rising embers/hearts, and a liquid crimson progress bar.
 */
@Composable
fun StudioSplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val entranceAlpha = remember { Animatable(0f) }
    val entranceZoom = remember { Animatable(1.09f) }
    val loadProgress = remember { Animatable(0f) }

    val infinite = rememberInfiniteTransition(label = "splash_gif_fx")

    // Smooth camera breath (GIF-like living zoom + gentle vertical float)
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "camera_breath",
    )

    // Fast studio heartbeat pulse driving heart aura, floor ripples, & equalizer glow
    val beatPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "beat_phase",
    )

    // Smooth continuous waveform & particle loop
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_phase",
    )

    // Rising embers & glowing floating hearts loop
    val particlePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "particle_phase",
    )

    // Glossy diagonal light sheen sweeping periodically across the dripping title logo
    val logoSheen by infinite.animateFloat(
        initialValue = -0.45f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "logo_sheen",
    )

    // Liquid loading bar shimmer
    val shimmerOffset by infinite.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "bar_shimmer",
    )

    LaunchedEffect(Unit) {
        coroutineScope {
            launch { entranceAlpha.animateTo(1f, tween(480, easing = FastOutSlowInEasing)) }
            launch { entranceZoom.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
            launch {
                loadProgress.animateTo(1f, tween(3450, easing = FastOutSlowInEasing))
                onFinished()
            }
        }
    }

    val progress = loadProgress.value
    val percent = (progress * 100f).toInt().coerceIn(0, 100)
    val statusCaption = when {
        progress < 0.22f -> "IGNITING STUDIO CORE"
        progress < 0.46f -> "TUNING SOUND ENGINE"
        progress < 0.72f -> "WAKING BUDDY AI"
        progress < 0.94f -> "LIGHTING THE STAGE"
        else -> "READY TO CREATE"
    }

    val particles = remember {
        listOf(
            Triple(0.08f, 0.05f, false),
            Triple(0.16f, 0.42f, true),
            Triple(0.24f, 0.78f, false),
            Triple(0.32f, 0.21f, false),
            Triple(0.41f, 0.63f, false),
            Triple(0.54f, 0.14f, true),
            Triple(0.66f, 0.55f, false),
            Triple(0.75f, 0.87f, true),
            Triple(0.83f, 0.31f, false),
            Triple(0.91f, 0.69f, false),
            Triple(0.12f, 0.91f, false),
            Triple(0.88f, 0.09f, true),
            Triple(0.29f, 0.49f, false),
            Triple(0.71f, 0.18f, false),
            Triple(0.48f, 0.84f, false),
            Triple(0.61f, 0.38f, false),
        )
    }

    // Double-thump heartbeat curve for the hoodie heart & ambient halo
    val heartbeat = remember(beatPhase) {
        val a = sin((beatPhase * 2f * PI).toDouble()).toFloat().coerceAtLeast(0f)
        val b = sin(((beatPhase - 0.18f) * 2f * PI).toDouble()).toFloat().coerceAtLeast(0f)
        (a * 0.65f + b * 0.55f).coerceIn(0f, 1f)
    }

    val heroPreview = if (LocalInspectionMode.current) painterResource(R.drawable.img_splash_hero) else null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0101))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onFinished,
            )
            .testTag("studio_splash_screen"),
    ) {
        // 1. Full-screen generated portrait artwork animated with smooth breathing Ken Burns motion
        AsyncImage(
            model = R.drawable.img_splash_hero,
            contentDescription = stringResource(R.string.cd_studio_logo),
            placeholder = heroPreview,
            error = heroPreview,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(entranceAlpha.value)
                .graphicsLayer {
                    val liveZoom = entranceZoom.value * (1.00f + breath * 0.048f + heartbeat * 0.012f)
                    scaleX = liveZoom
                    scaleY = liveZoom
                    translationY = (breath - 0.5f) * -14f
                    rotationZ = sin(wavePhase.toDouble()).toFloat() * 0.35f
                },
        )

        // 2. GIF-style live crimson light FX, pulsing heart aura, floor bass ripples, waveform bars & floating hearts
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .alpha(entranceAlpha.value),
        ) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f

            // Ambient breathing stage aura behind mascot & headphones
            val headCenter = Offset(cx, h * 0.405f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CrimsonLiveDot.copy(alpha = 0.16f + heartbeat * 0.14f),
                        CrimsonPrimary.copy(alpha = 0.08f + breath * 0.06f),
                        Color.Transparent,
                    ),
                    center = headCenter,
                    radius = w * 0.52f,
                ),
                radius = w * 0.52f,
                center = headCenter,
                blendMode = BlendMode.Plus,
            )

            // Hoodie heart glowing heartbeat pulse
            val heartCenter = Offset(cx, h * 0.515f)
            val heartRadius = w * (0.14f + heartbeat * 0.06f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFF4D4D).copy(alpha = 0.24f + heartbeat * 0.30f),
                        CrimsonPrimary.copy(alpha = 0.10f + heartbeat * 0.12f),
                        Color.Transparent,
                    ),
                    center = heartCenter,
                    radius = heartRadius,
                ),
                radius = heartRadius,
                center = heartCenter,
                blendMode = BlendMode.Plus,
            )

            // Glossy diagonal sheen sweeping across the dripping "LittleRed's Big Studio" logo
            val sheenX = w * logoSheen
            val sheenWidth = w * 0.24f
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFFFFE0B2).copy(alpha = 0.16f),
                        Color.White.copy(alpha = 0.26f),
                        Color(0xFFFF8A80).copy(alpha = 0.14f),
                        Color.Transparent,
                    ),
                    start = Offset(sheenX - sheenWidth, h * 0.12f),
                    end = Offset(sheenX + sheenWidth, h * 0.30f),
                ),
                topLeft = Offset(0f, h * 0.12f),
                size = Size(w, h * 0.20f),
                blendMode = BlendMode.Plus,
            )

            // Perspective circular bass-wave ripples expanding across the dark reflective floor
            val floorY = h * 0.705f
            for (rIdx in 0..2) {
                val rt = (beatPhase + rIdx * 0.333f) % 1f
                val rx = w * (0.18f + rt * 0.42f)
                val ry = rx * 0.20f
                val rippleAlpha = (1f - rt) * (1f - rt) * 0.50f
                drawOval(
                    color = CrimsonLiveDot.copy(alpha = rippleAlpha),
                    topLeft = Offset(cx - rx, floorY - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = Stroke(width = (2.4f - rt * 1.4f).dp.toPx()),
                    blendMode = BlendMode.Plus,
                )
            }

            // Live dancing symmetrical neon equalizer bars behind the mascot edges (left & right wings)
            val eqCenterY = h * 0.505f
            val wingBarCount = 12
            for (i in 0 until wingBarCount) {
                val frac = i / wingBarCount.toFloat()
                val amp = 0.35f + 0.65f * abs(sin((wavePhase * 1.5f + i * 0.62f).toDouble())).toFloat()
                val pulseBoost = 1f + heartbeat * 0.28f
                val barHeight = h * 0.088f * amp * pulseBoost * (0.55f + 0.45f * sin(frac * PI).toFloat())
                val offsetX = w * (0.20f + frac * 0.26f)
                val barWidth = 2.6.dp.toPx()
                val barAlpha = (0.30f + amp * 0.45f) * (1f - frac * 0.32f)

                listOf(cx - offsetX, cx + offsetX).forEach { bx ->
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                CrimsonPrimary.copy(alpha = barAlpha),
                                Color(0xFFFFB4A2).copy(alpha = barAlpha * 0.95f),
                                CrimsonPrimary.copy(alpha = barAlpha),
                                Color.Transparent,
                            ),
                            startY = eqCenterY - barHeight,
                            endY = eqCenterY + barHeight,
                        ),
                        topLeft = Offset(bx - barWidth / 2f, eqCenterY - barHeight),
                        size = Size(barWidth, barHeight * 2f),
                        cornerRadius = CornerRadius(barWidth, barWidth),
                        blendMode = BlendMode.Plus,
                    )
                }
            }

            // Floating glowing crimson embers & tiny hearts rising continuously across the canvas
            particles.forEachIndexed { idx, (xRatio, phase, isHeart) ->
                val t = (particlePhase + phase) % 1f
                val y = h * (0.86f - t * 0.80f)
                val drift = sin((t * 2f * PI + idx * 1.7f).toDouble()).toFloat() * (12f + (idx % 4) * 5f)
                val px = w * xRatio + drift
                val pAlpha = when {
                    t < 0.14f -> t / 0.14f
                    t > 0.78f -> (1f - t) / 0.22f
                    else -> 1f
                } * if (isHeart) 0.78f else 0.56f

                if (isHeart) {
                    val hs = (5.5f + (idx % 3) * 2.2f).dp.toPx()
                    drawMiniGlowHeart(
                        center = Offset(px, y),
                        size = hs,
                        color = CrimsonLiveDot.copy(alpha = pAlpha),
                    )
                } else {
                    val r = (1.6f + (idx % 3) * 1.1f).dp.toPx()
                    drawCircle(
                        color = if (idx % 3 == 0) CrimsonGold.copy(alpha = pAlpha) else CrimsonEmber.copy(alpha = pAlpha),
                        radius = r,
                        center = Offset(px, y),
                        blendMode = BlendMode.Plus,
                    )
                }
            }
        }

        // 3. Clean bottom obsidian gradient scrim for legible loading controls
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xAA080101),
                            Color(0xEB070101),
                            Color(0xFF060101),
                        ),
                    ),
                ),
        )

        // 4. Crisp minimal loading progress area anchored cleanly in the bottom obsidian space
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = 28.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LiquidCrimsonLoadingBar(
                progress = progress,
                shimmerOffset = shimmerOffset,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp),
            )

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = statusCaption,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.90f),
                    letterSpacing = 1.6.sp,
                )
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = CrimsonGold,
                )
            }

            Spacer(Modifier.height(4.dp))

            TextButton(
                onClick = onFinished,
                modifier = Modifier.testTag("splash_skip_button"),
            ) {
                Text(
                    text = "TAP TO ENTER STUDIO",
                    style = MaterialTheme.typography.labelSmall,
                    color = CrimsonPrimary.copy(alpha = 0.92f),
                    letterSpacing = 1.8.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private fun DrawScope.drawMiniGlowHeart(
    center: Offset,
    size: Float,
    color: Color,
) {
    val half = size * 0.5f
    val path = Path().apply {
        moveTo(center.x, center.y + half * 0.72f)
        cubicTo(
            center.x - size * 0.95f, center.y + half * 0.05f,
            center.x - size * 0.75f, center.y - half * 0.95f,
            center.x, center.y - half * 0.25f,
        )
        cubicTo(
            center.x + size * 0.75f, center.y - half * 0.95f,
            center.x + size * 0.95f, center.y + half * 0.05f,
            center.x, center.y + half * 0.72f,
        )
        close()
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = color.alpha * 0.5f), Color.Transparent),
            center = center,
            radius = size * 1.45f,
        ),
        radius = size * 1.45f,
        center = center,
        blendMode = BlendMode.Plus,
    )
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round),
        blendMode = BlendMode.Plus,
    )
}

@Composable
private fun LiquidCrimsonLoadingBar(
    progress: Float,
    shimmerOffset: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier.clip(RoundedCornerShape(50)),
    ) {
        val trackHeight = 10.dp.toPx()
        val yOffset = (size.height - trackHeight) / 2f
        val radius = trackHeight / 2f
        val clamped = progress.coerceIn(0f, 1f)
        val fillWidth = (size.width * clamped).coerceAtLeast(if (clamped > 0f) trackHeight else 0f)

        drawRoundRect(
            color = Color(0xFF1A0708),
            topLeft = Offset(0f, yOffset),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(radius, radius),
        )
        drawRoundRect(
            color = CrimsonPrimary.copy(alpha = 0.36f),
            topLeft = Offset(0f, yOffset),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round),
        )

        if (fillWidth > 0f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        CrimsonPrimaryDark.copy(alpha = 0.42f),
                        CrimsonPrimary.copy(alpha = 0.68f),
                        CrimsonLiveDot.copy(alpha = 0.85f),
                    ),
                    startX = 0f,
                    endX = fillWidth,
                ),
                topLeft = Offset(0f, yOffset - 3.dp.toPx()),
                size = Size(fillWidth, trackHeight + 6.dp.toPx()),
                cornerRadius = CornerRadius(radius + 3.dp.toPx(), radius + 3.dp.toPx()),
            )

            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF7A0A12),
                        CrimsonPrimary,
                        CrimsonLiveDot,
                        Color(0xFFFF6B57),
                    ),
                    startX = 0f,
                    endX = fillWidth,
                ),
                topLeft = Offset(0f, yOffset),
                size = Size(fillWidth, trackHeight),
                cornerRadius = CornerRadius(radius, radius),
            )

            val shimmerCenter = size.width * shimmerOffset
            val shimmerHalf = size.width * 0.16f
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.48f),
                        Color.Transparent,
                    ),
                    startX = shimmerCenter - shimmerHalf,
                    endX = shimmerCenter + shimmerHalf,
                ),
                topLeft = Offset(0f, yOffset),
                size = Size(fillWidth, trackHeight),
                cornerRadius = CornerRadius(radius, radius),
            )

            val tipX = (fillWidth - radius).coerceIn(radius, size.width - radius)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.96f),
                        CrimsonGold.copy(alpha = 0.82f),
                        CrimsonLiveDot.copy(alpha = 0.40f),
                        Color.Transparent,
                    ),
                    center = Offset(tipX, size.height / 2f),
                    radius = size.height * 0.85f,
                ),
                radius = size.height * 0.85f,
                center = Offset(tipX, size.height / 2f),
            )
        }
    }
}
