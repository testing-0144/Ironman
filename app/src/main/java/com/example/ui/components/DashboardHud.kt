package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.OrbState
import com.example.data.TtsEngine
import com.example.ui.theme.LocalIronmanColors
import kotlin.math.roundToInt

/**
 * Futuristic 2x2 Bento telemetry dashboard giving live visibility into Ironman's
 * active AI engine, multi-agent fleet, Room memory vault, and Android Control status.
 */
@Composable
fun FuturisticHudGrid(
    providerName: String,
    providerLatencyMs: Long,
    activeAgentsCount: Int,
    totalAgentsCount: Int,
    memoryCount: Int,
    memoryEnabled: Boolean,
    accessibilityOn: Boolean,
    ttsEngine: TtsEngine,
    onOpenProviders: () -> Unit,
    onOpenAgents: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenScreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalIronmanColors.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HudTelemetryTile(
                icon = Icons.Filled.Speed,
                label = "AI ENGINE",
                value = providerName,
                badge = if (providerLatencyMs > 0) "${providerLatencyMs}ms" else "ONLINE",
                accent = ext.orbCore,
                onClick = onOpenProviders,
                modifier = Modifier
                    .weight(1f)
                    .testTag("hud_tile_provider")
            )
            HudTelemetryTile(
                icon = Icons.Filled.Hub,
                label = "AGENT FLEET",
                value = "$activeAgentsCount / $totalAgentsCount Active",
                badge = "DAG READY",
                accent = ext.orbThinking,
                onClick = onOpenAgents,
                modifier = Modifier
                    .weight(1f)
                    .testTag("hud_tile_agents")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HudTelemetryTile(
                icon = Icons.Filled.Memory,
                label = "MEMORY VAULT",
                value = "$memoryCount Notes",
                badge = if (memoryEnabled) "SYNCED" else "PAUSED",
                accent = if (memoryEnabled) ext.success else ext.warning,
                onClick = onOpenMemory,
                modifier = Modifier
                    .weight(1f)
                    .testTag("hud_tile_memory")
            )
            HudTelemetryTile(
                icon = Icons.Filled.AccessibilityNew,
                label = "CONTROL & TTS",
                value = if (ttsEngine == TtsEngine.KOKORO_REMOTE) "Kokoro TTS" else "Android TTS",
                badge = if (accessibilityOn) "A11Y ON" else "A11Y OFF",
                accent = if (accessibilityOn) ext.success else ext.warning,
                onClick = onOpenScreen,
                modifier = Modifier
                    .weight(1f)
                    .testTag("hud_tile_control")
            )
        }
    }
}

@Composable
private fun HudTelemetryTile(
    icon: ImageVector,
    label: String,
    value: String,
    badge: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberIronmanHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val animAccent by animateColorAsState(
        targetValue = accent,
        animationSpec = tween(360),
        label = "hud_tile_accent"
    )
    GlassCard(
        modifier = modifier
            .tactilePressScale(pressed)
            .neonGlowBorder(
                color = animAccent,
                cornerRadius = 18.dp,
                active = pressed,
                strokeWidth = 1.25.dp
            ),
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(12.dp),
        borderColor = animAccent.copy(alpha = if (pressed) 0.72f else 0.30f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {
                        haptics.tap()
                        onClick()
                    }
                )
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = accent.copy(alpha = 0.14f),
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        }
    }
}

/**
 * Compact 4-action dock inside the Core dashboard for instant access to voice,
 * screenshot vision analysis, multi-agent DAG missions, and memory vault.
 */
@Composable
fun QuickActionDock(
    onVoice: () -> Unit,
    onScanScreen: () -> Unit,
    onAgents: () -> Unit,
    onMemory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalIronmanColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        QuickActionChip(Icons.Filled.Mic, "Talk", ext.orbCore, onVoice, Modifier.weight(1f))
        QuickActionChip(Icons.Filled.ScreenshotMonitor, "Scan", ext.orbSpeaking, onScanScreen, Modifier.weight(1f))
        QuickActionChip(Icons.Filled.Hub, "Missions", ext.orbThinking, onAgents, Modifier.weight(1f))
        QuickActionChip(Icons.Filled.Memory, "Memory", ext.warning, onMemory, Modifier.weight(1f))
    }
}

@Composable
private fun QuickActionChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalIronmanColors.current
    val haptics = rememberIronmanHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Surface(
        modifier = modifier
            .height(54.dp)
            .tactilePressScale(pressed, pressedScale = 0.94f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = tint),
                onClick = {
                    haptics.tap()
                    onClick()
                }
            ),
        shape = RoundedCornerShape(16.dp),
        color = if (pressed) tint.copy(alpha = 0.14f) else ext.glassFill,
        border = BorderStroke(1.dp, tint.copy(alpha = if (pressed) 0.78f else 0.30f))
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

/**
 * Draggable Floating AI Orb overlay visible across secondary tabs.
 * Tap the orb to expand a sleek mini-HUD with live waveform, voice toggle, and Return-to-Core action.
 */
@Composable
fun FloatingAiOrbOverlay(
    orbState: OrbState,
    amplitude: Float,
    languageLabel: String,
    onToggleVoice: () -> Unit,
    onOpenCore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberIronmanHaptics()
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var expanded by remember { mutableStateOf(false) }
    val (rawPrimary, rawSecondary) = orbColorsFor(orbState)
    val primary by animateColorAsState(
        targetValue = rawPrimary,
        animationSpec = tween(420),
        label = "float_orb_primary"
    )
    val secondary by animateColorAsState(
        targetValue = rawSecondary,
        animationSpec = tween(420),
        label = "float_orb_secondary"
    )

    Column(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX = (offsetX + dragAmount.x).coerceIn(-680f, 32f)
                    offsetY = (offsetY + dragAmount.y).coerceIn(-980f, 40f)
                }
            },
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f)
        ) {
            GlassCard(
                modifier = Modifier.width(232.dp),
                cornerRadius = 20.dp,
                contentPadding = PaddingValues(12.dp),
                borderColor = primary.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = "${orbState.statusLabel} • $languageLabel",
                        color = primary,
                        pulse = orbState != OrbState.IDLE
                    )
                    IconButton(onClick = { expanded = false }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Collapse floating HUD",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                VoiceWaveform(
                    active = orbState != OrbState.IDLE,
                    amplitude = amplitude,
                    color = primary,
                    barCount = 18,
                    height = 24.dp,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleVoice),
                        shape = CircleShape,
                        color = primary.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, primary.copy(alpha = 0.5f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (orbState == OrbState.LISTENING) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                                contentDescription = "Toggle voice",
                                tint = primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (orbState == OrbState.LISTENING) "Stop" else "Speak",
                                style = MaterialTheme.typography.labelLarge,
                                color = primary
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                expanded = false
                                onOpenCore()
                            },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.OpenInFull,
                                contentDescription = "Open Core dashboard",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Core", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Draggable Floating Orb Bubble with animated neon rim
        Surface(
            modifier = Modifier.neonGlowBorder(
                color = primary,
                secondaryColor = secondary,
                cornerRadius = 32.dp,
                active = orbState != OrbState.IDLE || expanded,
                strokeWidth = 1.6.dp
            ),
            shape = CircleShape,
            color = Color(0xCC060B16),
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, primary.copy(alpha = 0.45f))
        ) {
            IronmanOrb(
                orbState = orbState,
                amplitude = amplitude,
                compact = true,
                onClick = {
                    haptics.click()
                    expanded = !expanded
                }
            )
        }
    }
}
