package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.OrbState
import com.example.ui.theme.LocalIronmanColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    borderColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalIronmanColors.current
    val shape = RoundedCornerShape(cornerRadius)
    val clickModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Surface(
        modifier = modifier
            .clip(shape)
            .then(clickModifier),
        shape = shape,
        color = ext.glassFill,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    borderColor ?: ext.glassBorder,
                    ext.glassHighlight,
                    (borderColor ?: ext.glassBorder).copy(alpha = 0.25f)
                )
            )
        ),
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    pulse: Boolean = false
) {
    val animColor by animateColorAsState(
        targetValue = color,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "status_pill_color"
    )
    val transition = rememberInfiniteTransition(label = "status_pulse")
    val alpha by transition.animateFloat(
        initialValue = if (pulse) 0.4f else 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = animColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, animColor.copy(alpha = 0.42f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(animColor.copy(alpha = alpha))
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = animColor,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun EmergencyStopButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalIronmanColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .tactilePressScale(pressed, pressedScale = 0.94f)
            .testTag("emergency_stop_button")
            .semantics { contentDescription = "Emergency stop all active tasks" }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = ext.danger),
                onClick = onClick
            ),
        shape = CircleShape,
        color = ext.danger.copy(alpha = if (pressed) 0.28f else 0.16f),
        border = BorderStroke(1.dp, ext.danger.copy(alpha = if (pressed) 0.90f else 0.58f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.StopCircle,
                contentDescription = null,
                tint = ext.danger,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "STOP",
                style = MaterialTheme.typography.labelMedium,
                color = ext.danger,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun orbColorsFor(orbState: OrbState): Pair<Color, Color> {
    val ext = LocalIronmanColors.current
    return when (orbState) {
        OrbState.IDLE -> ext.orbCore to ext.orbGlow
        OrbState.LISTENING -> ext.orbCore to ext.orbSpeaking
        OrbState.THINKING -> ext.orbThinking to ext.orbCore
        OrbState.SPEAKING -> ext.orbSpeaking to ext.orbCore
        OrbState.EXECUTING -> ext.warning to ext.orbCore
        OrbState.ERROR -> ext.danger to ext.danger.copy(alpha = 0.55f)
    }
}

/**
 * Animated Arc-Reactor Liquid Glass Orb featuring expanding shockwave ripples,
 * segmented counter-rotating orbital rings, glowing glass sphere core,
 * inner geometric reactor triangle, and satellite telemetry ticks.
 */
@Composable
fun IronmanOrb(
    orbState: OrbState,
    amplitude: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val (primaryColor, secondaryColor) = orbColorsFor(orbState)
    val isLive = orbState == OrbState.LISTENING || orbState == OrbState.SPEAKING ||
        orbState == OrbState.THINKING || orbState == OrbState.EXECUTING

    val transition = rememberInfiniteTransition(label = "orb_transition")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (orbState == OrbState.THINKING || orbState == OrbState.EXECUTING) 3200 else 10500,
                easing = LinearEasing
            )
        ),
        label = "spin"
    )
    val breathe by transition.animateFloat(
        initialValue = 0.91f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isLive) 850 else 2100,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )
    val ripple by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900, easing = FastOutSlowInEasing)
        ),
        label = "ripple"
    )

    val dynamicScale = breathe + (amplitude * 0.14f)

    Box(
        modifier = modifier
            .size(if (compact) 62.dp else 188.dp)
            .testTag(if (compact) "floating_ironman_orb" else "ironman_orb")
            .semantics {
                contentDescription = "Ironman AI orb, status ${orbState.statusLabel}. Tap to talk or stop."
            }
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension / 2f

            // Ambient caustic halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = if (isLive) 0.42f else 0.30f),
                        secondaryColor.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * dynamicScale
                ),
                radius = baseRadius,
                center = center
            )

            // Expanding pulse shockwave when active
            if (isLive && !compact) {
                val r1 = baseRadius * (0.50f + ripple * 0.48f)
                drawCircle(
                    color = primaryColor.copy(alpha = (1f - ripple) * 0.42f),
                    radius = r1,
                    center = center,
                    style = Stroke(width = 1.6.dp.toPx())
                )
                val secondPhase = (ripple + 0.5f) % 1f
                val r2 = baseRadius * (0.50f + secondPhase * 0.48f)
                drawCircle(
                    color = secondaryColor.copy(alpha = (1f - secondPhase) * 0.28f),
                    radius = r2,
                    center = center,
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }

            // Outer segmented orbital ring
            val outerR = baseRadius * if (compact) 0.88f else 0.78f
            val ringStroke = if (compact) 2.2.dp.toPx() else 3.2.dp.toPx()
            drawArc(
                color = primaryColor.copy(alpha = 0.82f),
                startAngle = spin,
                sweepAngle = 215f,
                useCenter = false,
                topLeft = Offset(center.x - outerR, center.y - outerR),
                size = Size(outerR * 2f, outerR * 2f),
                style = Stroke(width = ringStroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = secondaryColor.copy(alpha = 0.60f),
                startAngle = spin + 240f,
                sweepAngle = 82f,
                useCenter = false,
                topLeft = Offset(center.x - outerR, center.y - outerR),
                size = Size(outerR * 2f, outerR * 2f),
                style = Stroke(width = ringStroke * 0.68f, cap = StrokeCap.Round)
            )

            // Counter-rotating inner precision ring
            val innerR = baseRadius * if (compact) 0.68f else 0.60f
            drawArc(
                color = primaryColor.copy(alpha = 0.55f),
                startAngle = -spin * 1.45f,
                sweepAngle = 145f,
                useCenter = false,
                topLeft = Offset(center.x - innerR, center.y - innerR),
                size = Size(innerR * 2f, innerR * 2f),
                style = Stroke(width = if (compact) 1.4.dp.toPx() else 2.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = Color.White.copy(alpha = 0.42f),
                startAngle = -spin * 1.45f + 185f,
                sweepAngle = 108f,
                useCenter = false,
                topLeft = Offset(center.x - innerR, center.y - innerR),
                size = Size(innerR * 2f, innerR * 2f),
                style = Stroke(width = if (compact) 1.dp.toPx() else 1.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // Liquid glass core sphere
            val coreR = baseRadius * (if (compact) 0.48f else 0.40f) * dynamicScale.coerceAtMost(1.10f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.94f),
                        primaryColor.copy(alpha = 0.85f),
                        secondaryColor.copy(alpha = 0.68f),
                        Color(0xFF06101F).copy(alpha = 0.96f)
                    ),
                    center = Offset(center.x - coreR * 0.22f, center.y - coreR * 0.24f),
                    radius = coreR * 1.3f
                ),
                radius = coreR,
                center = center
            )

            // Inner glowing arc-reactor inverted triangle emblem
            val triR = coreR * 0.48f
            val triangle = Path().apply {
                moveTo(center.x, center.y + triR * 0.95f)
                lineTo(center.x - triR * 0.92f, center.y - triR * 0.62f)
                lineTo(center.x + triR * 0.92f, center.y - triR * 0.62f)
                close()
            }
            drawPath(
                path = triangle,
                color = Color.White.copy(alpha = 0.90f),
                style = Stroke(
                    width = if (compact) 1.5.dp.toPx() else 2.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            )

            // Orbiting telemetry node markers (full-size hero orb)
            if (!compact) {
                val tickRadius = baseRadius * 0.90f
                for (i in 0 until 16) {
                    val angle = (i * 22.5 + spin * 0.22) * PI / 180.0
                    val p = Offset(
                        x = center.x + (cos(angle) * tickRadius).toFloat(),
                        y = center.y + (sin(angle) * tickRadius).toFloat()
                    )
                    drawCircle(
                        color = if (i % 4 == 0) Color.White.copy(alpha = 0.85f)
                        else primaryColor.copy(alpha = 0.28f),
                        radius = if (i % 4 == 0) 2.5.dp.toPx() else 1.4.dp.toPx(),
                        center = p
                    )
                }
            }
        }
    }
}

/**
 * Dual-layer futuristic spectrum waveform responding to live microphone RMS amplitude
 * and AI state with subtle glowing peak-hold dots.
 */
@Composable
fun VoiceWaveform(
    active: Boolean,
    amplitude: Float,
    color: Color,
    modifier: Modifier = Modifier,
    barCount: Int = 26,
    height: Dp = 36.dp
) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1150, easing = LinearEasing)),
        label = "phase"
    )
    Canvas(
        modifier = modifier
            .height(height)
            .fillMaxWidth(0.84f)
    ) {
        val barWidth = (size.width / (barCount * 1.95f)).coerceAtLeast(2.dp.toPx())
        val gap = (size.width - barWidth * barCount) / (barCount - 1).coerceAtLeast(1)
        val midY = size.height / 2f

        for (i in 0 until barCount) {
            val env = sin(PI * i / (barCount - 1)).toFloat()
            val harmonicA = ((sin(phase + i * 0.55f) + 1f) / 2f)
            val harmonicB = ((cos(phase * 1.7f - i * 0.38f) + 1f) / 2f)
            val wave = if (active) {
                (0.20f + (harmonicA * 0.55f + harmonicB * 0.45f) * (0.48f + amplitude * 0.65f)) * env
            } else {
                (0.16f + harmonicA * 0.22f) * (0.45f + 0.55f * env)
            }
            val barH = (size.height * wave).coerceAtLeast(3.dp.toPx())
            val x = i * (barWidth + gap) + barWidth / 2f

            // Soft outer glow stroke
            drawLine(
                color = color.copy(alpha = if (active) 0.28f else 0.10f),
                start = Offset(x, midY - barH * 0.58f),
                end = Offset(x, midY + barH * 0.58f),
                strokeWidth = barWidth * 2.1f,
                cap = StrokeCap.Round
            )
            // Crisp inner core bar
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (active) 0.90f else 0.45f),
                        color.copy(alpha = if (active) 0.95f else 0.42f),
                        color.copy(alpha = if (active) 0.55f else 0.25f)
                    ),
                    startY = midY - barH / 2f,
                    endY = midY + barH / 2f
                ),
                start = Offset(x, midY - barH / 2f),
                end = Offset(x, midY + barH / 2f),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
            // Subtle floating peak dots when active
            if (active && i % 2 == 0) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.72f),
                    radius = barWidth * 0.42f,
                    center = Offset(x, (midY - barH / 2f - 4.dp.toPx()).coerceAtLeast(2.dp.toPx()))
                )
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}
