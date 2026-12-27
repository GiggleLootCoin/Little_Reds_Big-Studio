package com.littleredbigstudio.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Full-screen animated loading splash uniting Buddy's glowing emblem and LittleRedBigSmile's
 * glossy dripping crimson wordmark over obsidian black with polite halo pulse and liquid red bar.
 */
@Composable
fun StudioSplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val logoScale = remember { Animatable(0.84f) }
    val logoAlpha = remember { Animatable(0f) }
    val loadProgress = remember { Animatable(0f) }

    val infinite = rememberInfiniteTransition(label = "splash_fx")
    val haloPulse by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(3400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "halo_pulse",
    )
    val shimmerOffset by infinite.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(tween(1550, easing = LinearEasing), RepeatMode.Restart),
        label = "bar_shimmer",
    )
    val emberPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "splash_embers",
    )

    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                logoAlpha.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
            }
            launch {
                logoScale.animateTo(
                    1f,
                    spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
                )
            }
            launch {
                loadProgress.animateTo(1f, tween(2250, easing = FastOutSlowInEasing))
                onFinished()
            }
        }
    }

    val progress = loadProgress.value
    val percent = (progress * 100f).toInt().coerceIn(0, 100)
    val statusCaption = when {
        progress < 0.24f -> "IGNITING STUDIO CORE"
        progress < 0.50f -> "PREPARING AUDIO ENGINE"
        progress < 0.76f -> "WAKING BUDDY AI"
        progress < 0.96f -> "SYNCING CREATIVE WORLDS"
        else -> "READY TO CREATE"
    }

    val embers = remember {
        listOf(
            0.10f to 0.08f,
            0.22f to 0.51f,
            0.34f to 0.27f,
            0.48f to 0.73f,
            0.61f to 0.19f,
            0.74f to 0.64f,
            0.86f to 0.42f,
            0.16f to 0.89f,
            0.69f to 0.95f,
            0.91f to 0.13f,
            0.40f to 0.46f,
            0.55f to 0.82f,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onFinished,
            )
            .testTag("studio_splash_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.36f
            val baseRadius = size.minDimension * 0.32f

            // Polite gentle velvet glow behind Buddy
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CrimsonPrimary.copy(alpha = 0.16f * haloPulse),
                        CrimsonPrimaryDark.copy(alpha = 0.06f),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = baseRadius * 1.65f * haloPulse,
                ),
                radius = baseRadius * 1.65f * haloPulse,
                center = Offset(cx, cy),
            )

            // Whisper-thin static hairline ring
            drawCircle(
                color = CrimsonLiveDot.copy(alpha = 0.14f),
                radius = baseRadius * 0.96f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx()),
            )

            // Gentle rising embers
            embers.forEachIndexed { idx, (xRatio, phase) ->
                val t = (emberPhase + phase) % 1f
                val y = size.height * (1.02f - t * 1.08f)
                val drift = sin((t * 2f * PI + idx * 1.3f).toDouble()).toFloat() * 14f
                val emberAlpha = when {
                    t < 0.15f -> t / 0.15f
                    t > 0.80f -> (1f - t) / 0.20f
                    else -> 1f
                } * 0.36f
                drawCircle(
                    color = if (idx % 3 == 0) CrimsonGold.copy(alpha = emberAlpha) else CrimsonEmber.copy(alpha = emberAlpha),
                    radius = 1.8f + (idx % 3) * 1.0f,
                    center = Offset(size.width * xRatio + drift, y),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .padding(horizontal = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 1. Buddy Emblem Logo (user-supplied official icon)
            val buddyPreview = if (LocalInspectionMode.current) painterResource(R.drawable.img_buddy_avatar) else null
            Box(
                modifier = Modifier
                    .size(216.dp)
                    .scale(logoScale.value * (0.994f + (haloPulse - 0.96f) * 0.04f))
                    .alpha(logoAlpha.value)
                    .clip(CircleShape)
                    .border(1.dp, CrimsonPrimary.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = R.drawable.img_buddy_avatar,
                    contentDescription = stringResource(R.string.cd_buddy_avatar),
                    placeholder = buddyPreview,
                    error = buddyPreview,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(Modifier.height(14.dp))

            // 2. LittleRedBigSmile Glossy Dripping Crimson Wordmark
            val wordmarkPreview = if (LocalInspectionMode.current) painterResource(R.drawable.img_studio_logo_full) else null
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .aspectRatio(2.45f)
                    .alpha(logoAlpha.value)
                    .scale(logoScale.value),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = R.drawable.img_studio_logo_full,
                    contentDescription = stringResource(R.string.cd_studio_logo),
                    placeholder = wordmarkPreview,
                    error = wordmarkPreview,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(Modifier.height(22.dp))

            // 3. Liquid crimson glowing loading bar
            LiquidCrimsonLoadingBar(
                progress = progress,
                shimmerOffset = shimmerOffset,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp),
            )

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = statusCaption,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.86f),
                    letterSpacing = 1.6.sp,
                )
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = CrimsonGold,
                )
            }

            Spacer(Modifier.height(14.dp))

            AnimatedEqualizerBars(
                active = true,
                barCount = 7,
                modifier = Modifier.height(20.dp),
            )

            Spacer(Modifier.height(14.dp))

            TextButton(
                onClick = onFinished,
                modifier = Modifier.testTag("splash_skip_button"),
            ) {
                Text(
                    text = "TAP TO ENTER STUDIO",
                    style = MaterialTheme.typography.labelMedium,
                    color = CrimsonPrimary.copy(alpha = 0.90f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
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
        val trackHeight = 11.dp.toPx()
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
            color = CrimsonPrimary.copy(alpha = 0.34f),
            topLeft = Offset(0f, yOffset),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round),
        )

        if (fillWidth > 0f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        CrimsonPrimaryDark.copy(alpha = 0.38f),
                        CrimsonPrimary.copy(alpha = 0.60f),
                        CrimsonLiveDot.copy(alpha = 0.78f),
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
                        Color.White.copy(alpha = 0.45f),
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
                        Color.White.copy(alpha = 0.95f),
                        CrimsonGold.copy(alpha = 0.78f),
                        CrimsonLiveDot.copy(alpha = 0.38f),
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
