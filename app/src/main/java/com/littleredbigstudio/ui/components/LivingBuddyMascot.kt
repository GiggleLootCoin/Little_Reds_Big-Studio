package com.littleredbigstudio.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.littleredbigstudio.R
import com.littleredbigstudio.ui.theme.LocalStudioPalette
import com.littleredbigstudio.ui.theme.StudioHaptics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class BuddyMood(val badge: String) {
    IDLE("READY"),
    LISTENING("LISTENING"),
    THINKING("THINKING"),
    WORKING("CREATING"),
    SPEAKING("SPEAKING"),
    MIXING("ON DECKS"),
    CELEBRATING("BIG WIN"),
}

/**
 * Interactive Living Buddy state-machine mascot:
 * breathes gently with a polite velvet halo, subtle damped BeatEnergyEngine sway,
 * and calm mood accents without harsh strobing or distracting motion.
 */
@Composable
fun LivingBuddyMascot(
    mood: BuddyMood,
    beatPulse: Float,
    modifier: Modifier = Modifier,
    size: Dp = 74.dp,
    useStatueArt: Boolean = false,
    showBadge: Boolean = false,
    onTap: (() -> Unit)? = null,
) {
    val palette = LocalStudioPalette.current
    val context = LocalContext.current
    val infinite = rememberInfiniteTransition(label = "living_buddy")
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            tween(if (mood == BuddyMood.THINKING || mood == BuddyMood.MIXING) 6200 else 9600, easing = LinearEasing),
            RepeatMode.Restart,
        ),
        label = "buddy_orbit",
    )
    val breathe by infinite.animateFloat(
        initialValue = 0.992f,
        targetValue = 1.010f,
        animationSpec = infiniteRepeatable(tween(3400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "buddy_breathe",
    )
    val smoothPulse by animateFloatAsState(
        targetValue = beatPulse.coerceIn(0f, 1f),
        animationSpec = tween(480, easing = FastOutSlowInEasing),
        label = "buddy_polite_pulse",
    )

    val auraColor = when (mood) {
        BuddyMood.LISTENING -> Color(0xFFD6384B)
        BuddyMood.THINKING -> palette.gold
        BuddyMood.SPEAKING -> palette.ember
        BuddyMood.MIXING -> palette.primary
        BuddyMood.CELEBRATING -> palette.gold
        else -> palette.primary
    }

    val bobOffsetDp = -(smoothPulse * when (mood) {
        BuddyMood.MIXING, BuddyMood.CELEBRATING -> 1.8f
        BuddyMood.SPEAKING, BuddyMood.LISTENING -> 1.3f
        else -> 0.8f
    })
    val pulseScale = breathe + smoothPulse * 0.012f
    val artRes = if (useStatueArt) R.drawable.img_buddy_statue else R.drawable.img_buddy_avatar

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Box(
            modifier = Modifier
                .size(size + 18.dp)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                ) {
                    StudioHaptics.buddyHeartbeat(context)
                    onTap?.invoke()
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val baseR = this.size.minDimension * 0.41f

                // Polite, soft velvet halo bloom
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(
                            auraColor.copy(alpha = (0.10f + smoothPulse * 0.08f).coerceIn(0f, 0.20f)),
                            auraColor.copy(alpha = 0.03f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = baseR * 1.34f,
                    ),
                    radius = baseR * 1.34f,
                    center = center,
                )

                // Whisper-thin hairline halo ring
                drawCircle(
                    color = auraColor.copy(alpha = (0.16f + smoothPulse * 0.12f).coerceIn(0f, 0.30f)),
                    radius = baseR + 3.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )

                // Gentle orbiting shimmer motes only when actively thinking/celebrating/mixing
                val sparkCount = when (mood) {
                    BuddyMood.CELEBRATING -> 3
                    BuddyMood.THINKING, BuddyMood.MIXING, BuddyMood.SPEAKING -> 2
                    else -> 1
                }
                for (i in 0 until sparkCount) {
                    val a = orbitAngle + i * (2f * PI.toFloat() / sparkCount)
                    val sx = center.x + cos(a.toDouble()).toFloat() * (baseR + 4.dp.toPx())
                    val sy = center.y + sin(a.toDouble()).toFloat() * (baseR + 4.dp.toPx())
                    drawCircle(
                        color = (if (i % 2 == 0) palette.gold else auraColor).copy(alpha = 0.42f),
                        radius = (1.6f + smoothPulse * 0.4f).dp.toPx(),
                        center = Offset(sx, sy),
                    )
                }
            }

            val preview = if (LocalInspectionMode.current) painterResource(artRes) else null
            AsyncImage(
                model = artRes,
                contentDescription = stringResource(R.string.cd_buddy_avatar),
                placeholder = preview,
                error = preview,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .offset(y = bobOffsetDp.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(Color.Black)
                    .border(1.dp, auraColor.copy(alpha = 0.45f), CircleShape),
            )
        }

        if (showBadge) {
            Surface(
                shape = CircleShape,
                color = auraColor.copy(alpha = 0.16f),
                modifier = Modifier.padding(top = 2.dp),
            ) {
                Text(
                    text = mood.badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = auraColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}
