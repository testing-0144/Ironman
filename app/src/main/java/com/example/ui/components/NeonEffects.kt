package com.example.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Global toggle mirroring DataStore `hapticsEnabled` so any composable can trigger
 * subtle, consistent micro-haptics without threading preferences everywhere.
 */
val LocalIronmanHapticsEnabled = compositionLocalOf { true }

@Stable
class IronmanHaptics(
    private val view: View,
    private val enabled: Boolean
) {
    /** Ultra-subtle tick for tabs, chips, tiles, and secondary buttons. */
    fun tap() {
        if (!enabled) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            HapticFeedbackConstants.CLOCK_TICK
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        view.performHapticFeedback(constant)
    }

    /** Crisp micro-click for primary actions like send, save, or toggling controls. */
    fun click() {
        if (!enabled) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            HapticFeedbackConstants.CONTEXT_CLICK
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        view.performHapticFeedback(constant)
    }

    /** Soft weighty pulse for voice orb activation or emergency kill switch. */
    fun impact() {
        if (!enabled) return
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    /** Subtle confirmation pulse for completed tasks or authorized actions. */
    fun confirm() {
        if (!enabled) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        view.performHapticFeedback(constant)
    }

    /** Tactile warning pulse when cancelling or rejecting an action. */
    fun reject() {
        if (!enabled) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(constant)
    }
}

@Composable
fun rememberIronmanHaptics(): IronmanHaptics {
    val view = LocalView.current
    val enabled = LocalIronmanHapticsEnabled.current
    return remember(view, enabled) { IronmanHaptics(view, enabled) }
}

/**
 * Adds a smooth spring press-scale animation for interactive glass cards, chips, and tiles.
 */
fun Modifier.tactilePressScale(
    pressed: Boolean,
    pressedScale: Float = 0.965f
): Modifier = composed {
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "tactile_scale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Draws a subtle animated sweeping neon rim around a rounded card border.
 * When `active` is false, it smoothly dims to a gentle ambient edge glow.
 */
fun Modifier.neonGlowBorder(
    color: Color,
    secondaryColor: Color = color.copy(alpha = 0.45f),
    cornerRadius: Dp = 24.dp,
    active: Boolean = true,
    strokeWidth: Dp = 1.5.dp
): Modifier = composed {
    val animColor by animateColorAsState(
        targetValue = color,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "neon_primary"
    )
    val animSecondary by animateColorAsState(
        targetValue = secondaryColor,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "neon_secondary"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (active) 0.92f else 0.28f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "neon_alpha"
    )
    val infinite = rememberInfiniteTransition(label = "neon_sweep")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 3600 else 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "neon_angle"
    )

    drawWithContent {
        drawContent()
        val px = strokeWidth.toPx()
        val cr = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())
        val inset = px / 2f
        val rectSize = Size(size.width - px, size.height - px)
        val topLeft = Offset(inset, inset)

        val sweep = object : androidx.compose.ui.graphics.ShaderBrush() {
            override fun createShader(size: Size): androidx.compose.ui.graphics.Shader {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val colors = intArrayOf(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.argb(
                        ((glowAlpha * 0.45f) * 255).toInt(),
                        (animSecondary.red * 255).toInt(),
                        (animSecondary.green * 255).toInt(),
                        (animSecondary.blue * 255).toInt()
                    ),
                    android.graphics.Color.argb(
                        (glowAlpha * 255).toInt(),
                        (animColor.red * 255).toInt(),
                        (animColor.green * 255).toInt(),
                        (animColor.blue * 255).toInt()
                    ),
                    android.graphics.Color.argb(
                        (glowAlpha * 0.78f * 255).toInt(),
                        255, 255, 255
                    ),
                    android.graphics.Color.argb(
                        (glowAlpha * 0.85f * 255).toInt(),
                        (animColor.red * 255).toInt(),
                        (animColor.green * 255).toInt(),
                        (animColor.blue * 255).toInt()
                    ),
                    android.graphics.Color.TRANSPARENT
                )
                val stops = floatArrayOf(0f, 0.18f, 0.36f, 0.50f, 0.66f, 1f)
                return android.graphics.SweepGradient(cx, cy, colors, stops).apply {
                    val m = android.graphics.Matrix()
                    m.setRotate(angle, cx, cy)
                    setLocalMatrix(m)
                }
            }
        }

        // Outer soft neon bloom
        drawRoundRect(
            brush = sweep,
            topLeft = topLeft,
            size = rectSize,
            cornerRadius = cr,
            style = Stroke(width = px * 2.6f),
            alpha = glowAlpha * 0.28f
        )
        // Crisp inner neon filament
        drawRoundRect(
            brush = sweep,
            topLeft = topLeft,
            size = rectSize,
            cornerRadius = cr,
            style = Stroke(width = px),
            alpha = glowAlpha
        )
    }
}

/**
 * Draws a soft breathing radial caustic neon aura behind a hero surface (e.g. Orb Cockpit).
 */
fun Modifier.neonPulseBackdrop(
    color: Color,
    active: Boolean
): Modifier = composed {
    val animColor by animateColorAsState(
        targetValue = color,
        animationSpec = tween(520, easing = FastOutSlowInEasing),
        label = "backdrop_color"
    )
    val baseAlpha by animateFloatAsState(
        targetValue = if (active) 0.26f else 0.11f,
        animationSpec = tween(420),
        label = "backdrop_alpha"
    )
    val infinite = rememberInfiniteTransition(label = "backdrop_pulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (active) 1400 else 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    drawBehind {
        val radius = (size.minDimension * 0.72f) * pulse
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    animColor.copy(alpha = baseAlpha),
                    animColor.copy(alpha = baseAlpha * 0.32f),
                    Color.Transparent
                ),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )
    }
}

/**
 * Thin glowing hairline divider with a gentle travelling cyan/accent highlight shimmer.
 */
@Composable
fun NeonSweepDivider(
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 1.5.dp
) {
    val animColor by animateColorAsState(
        targetValue = color,
        animationSpec = tween(450, easing = FastOutSlowInEasing),
        label = "divider_color"
    )
    val infinite = rememberInfiniteTransition(label = "divider_shimmer")
    val pos by infinite.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pos"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val w = size.width
        val beamCenter = w * pos
        val beamWidth = w * 0.36f
        val brush = Brush.horizontalGradient(
            colors = listOf(
                animColor.copy(alpha = 0.08f),
                animColor.copy(alpha = 0.65f),
                Color.White.copy(alpha = 0.85f),
                animColor.copy(alpha = 0.65f),
                animColor.copy(alpha = 0.08f)
            ),
            startX = (beamCenter - beamWidth).coerceAtMost(w),
            endX = (beamCenter + beamWidth).coerceAtLeast(0f)
        )
        drawRect(brush = brush)
    }
}

/**
 * Directional holographic glass slide + fade + subtle scale transition between dashboard tabs.
 */
fun <S> AnimatedContentTransitionScope<S>.neonTabTransition(
    forward: Boolean
): ContentTransform {
    val direction = if (forward) 1 else -1
    return (slideInHorizontally(
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        initialOffsetX = { fullWidth -> (fullWidth * 0.07f * direction).toInt() }
    ) + fadeIn(
        animationSpec = tween(260, easing = FastOutSlowInEasing)
    ) + scaleIn(
        initialScale = 0.985f,
        animationSpec = tween(320, easing = FastOutSlowInEasing)
    )) togetherWith (slideOutHorizontally(
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        targetOffsetX = { fullWidth -> (-fullWidth * 0.05f * direction).toInt() }
    ) + fadeOut(
        animationSpec = tween(200, easing = FastOutSlowInEasing)
    ) + scaleOut(
        targetScale = 0.985f,
        animationSpec = tween(240, easing = FastOutSlowInEasing)
    ))
}
