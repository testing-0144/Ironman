package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.IronmanViewModel
import com.example.R
import com.example.data.ChatMessageEntity
import com.example.data.IronmanDefaults
import com.example.data.OrbState
import com.example.ui.components.EmergencyStopButton
import com.example.ui.components.FuturisticHudGrid
import com.example.ui.components.GlassCard
import com.example.ui.components.IronmanOrb
import com.example.ui.components.NeonSweepDivider
import com.example.ui.components.QuickActionDock
import com.example.ui.components.StatusPill
import com.example.ui.components.VoiceWaveform
import com.example.ui.components.neonGlowBorder
import com.example.ui.components.neonPulseBackdrop
import com.example.ui.components.orbColorsFor
import com.example.ui.components.rememberIronmanHaptics
import com.example.ui.theme.LocalIronmanColors

@Composable
fun CoreScreen(
    viewModel: IronmanViewModel,
    onJumpToScreenTab: () -> Unit,
    onJumpToAgentsTab: () -> Unit,
    onJumpToMemoryTab: () -> Unit,
    onJumpToSettingsTab: () -> Unit,
    isImeVisible: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = rememberIronmanHaptics()
    val ext = LocalIronmanColors.current

    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val selectedAgent by viewModel.selectedAgent.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val agents by viewModel.agents.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val a11yConnected by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val amplitude by viewModel.voiceEngine.amplitude.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.voiceEngine.partialTranscript.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val defaultProvider = remember(providers) {
        providers.firstOrNull { it.isDefault }
    }
    val defaultProviderName = defaultProvider?.name ?: "Ironman Neural Core"
    val enabledAgentsCount = remember(agents) { agents.count { it.isEnabled } }

    val systemVoiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) {
                viewModel.sendMessage(spoken, fromVoice = true)
            }
        }
    }

    fun launchSystemVoice() {
        runCatching {
            systemVoiceLauncher.launch(
                com.example.ai.VoiceEngine.buildRecognizerIntent(prefs.language, context.packageName)
            )
        }.onFailure {
            viewModel.showBanner("No speech recognition service available on this device.")
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleListening(onNeedsSystemVoiceFallback = ::launchSystemVoice)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val src = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                        decoder.isMutableRequired = true
                    }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
                viewModel.analyzeScreenshot(bitmap, "")
                onJumpToScreenTab()
            }
        }
    }

    fun triggerVoice() {
        haptics.impact()
        if (isSpeaking) {
            viewModel.stopSpeaking()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.toggleListening(onNeedsSystemVoiceFallback = ::launchSystemVoice)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(messages.size, streamingReply.length, isImeVisible) {
        val lastItemIndex = messages.size + if (streamingReply.isNotEmpty()) 1 else 0
        if (lastItemIndex > 0) {
            listState.animateScrollToItem(lastItemIndex)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Clean subtle obsidian backdrop
        if (ext.isDark) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF060A12),
                                Color(0xFF080E18),
                                Color(0xFF050810)
                            )
                        )
                    )
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_ironman_core_logo),
                        contentDescription = "IRONMAN logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "IRONMAN",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = selectedAgent.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "• $defaultProviderName",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = {
                            haptics.tap()
                            val next = !prefs.autoSpeakReplies
                            viewModel.setAutoSpeak(next)
                            if (!next && isSpeaking) {
                                viewModel.stopSpeaking()
                            }
                        },
                        modifier = Modifier.testTag("toggle_autospeak_button")
                    ) {
                        Icon(
                            imageVector = if (prefs.autoSpeakReplies) Icons.AutoMirrored.Filled.VolumeUp
                            else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = if (prefs.autoSpeakReplies) "Mute auto-speak" else "Enable auto-speak",
                            tint = if (prefs.autoSpeakReplies) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    if (messages.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                haptics.reject()
                                viewModel.clearChat()
                            },
                            modifier = Modifier.testTag("clear_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Clear conversation",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    EmergencyStopButton(onClick = {
                        haptics.impact()
                        viewModel.emergencyStop()
                    })
                }
            }

            val (headerGlow, headerSecondary) = orbColorsFor(orbState)
            NeonSweepDivider(
                color = headerGlow,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            // Main scrollable conversation + orb hero
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "orb_hero") {
                    val (rawStatusColor, rawSecondaryColor) = orbColorsFor(orbState)
                    val statusColor by animateColorAsState(
                        targetValue = rawStatusColor,
                        animationSpec = tween(420),
                        label = "hero_status_color"
                    )
                    val secondaryColor by animateColorAsState(
                        targetValue = rawSecondaryColor,
                        animationSpec = tween(420),
                        label = "hero_secondary_color"
                    )
                    val isLive = orbState != OrbState.IDLE || isListening || isSpeaking
                    val orbSize by animateDpAsState(
                        targetValue = when {
                            isImeVisible -> 72.dp
                            messages.isEmpty() -> 188.dp
                            else -> 112.dp
                        },
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "orb_size"
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Futuristic Orb Cockpit Stage with breathing neon aura & sweeping rim
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .neonPulseBackdrop(color = statusColor, active = isLive)
                                .neonGlowBorder(
                                    color = statusColor,
                                    secondaryColor = secondaryColor,
                                    cornerRadius = 28.dp,
                                    active = isLive,
                                    strokeWidth = 1.6.dp
                                ),
                            cornerRadius = 28.dp,
                            contentPadding = PaddingValues(
                                horizontal = 16.dp,
                                vertical = if (messages.isEmpty()) 20.dp else 12.dp
                            ),
                            borderColor = statusColor.copy(alpha = 0.34f)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(
                                        label = if (isListening) "LISTENING • ${prefs.language.label.uppercase()}"
                                        else if (isSpeaking) "SPEAKING • TAP TO INTERRUPT"
                                        else "${orbState.statusLabel.uppercase()} • ${prefs.language.label.uppercase()}",
                                        color = statusColor,
                                        pulse = orbState != OrbState.IDLE
                                    )
                                    Text(
                                        text = "CORE v3",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Spacer(Modifier.height(if (messages.isEmpty()) 12.dp else 6.dp))

                                IronmanOrb(
                                    orbState = orbState,
                                    amplitude = amplitude,
                                    onClick = { triggerVoice() },
                                    modifier = Modifier.size(orbSize)
                                )

                                Spacer(Modifier.height(if (messages.isEmpty()) 10.dp else 6.dp))

                                VoiceWaveform(
                                    active = isListening || isSpeaking || orbState == OrbState.THINKING || orbState == OrbState.EXECUTING,
                                    amplitude = amplitude,
                                    color = statusColor,
                                    barCount = if (messages.isEmpty()) 28 else 22,
                                    height = if (messages.isEmpty()) 38.dp else 26.dp,
                                    modifier = Modifier.fillMaxWidth(0.92f)
                                )

                                AnimatedVisibility(visible = partialTranscript.isNotBlank()) {
                                    Text(
                                        text = "\"$partialTranscript\"",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 8.dp)
                                    )
                                }

                                if (messages.isEmpty() && !isImeVisible) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "Tap the orb to speak in English, Hindi, or Hinglish",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (messages.isEmpty() && !isImeVisible) {
                            // Instant Tactical Action Dock
                            QuickActionDock(
                                onVoice = { triggerVoice() },
                                onScanScreen = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onAgents = onJumpToAgentsTab,
                                onMemory = onJumpToMemoryTab
                            )

                            // Futuristic 2x2 HUD Telemetry Bento Grid
                            FuturisticHudGrid(
                                providerName = defaultProviderName,
                                providerLatencyMs = defaultProvider?.lastLatencyMs ?: 0L,
                                activeAgentsCount = enabledAgentsCount,
                                totalAgentsCount = agents.size.coerceAtLeast(1),
                                memoryCount = memories.size,
                                memoryEnabled = prefs.memoryEnabled,
                                accessibilityOn = a11yConnected,
                                ttsEngine = prefs.ttsEngine,
                                onOpenProviders = onJumpToSettingsTab,
                                onOpenAgents = onJumpToAgentsTab,
                                onOpenMemory = onJumpToMemoryTab,
                                onOpenScreen = onJumpToScreenTab
                            )

                            // Quick Prompts Strip
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IronmanDefaults.quickCommands.forEach { cmd ->
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable {
                                                haptics.tap()
                                                viewModel.sendMessage(cmd)
                                            },
                                        shape = RoundedCornerShape(16.dp),
                                        color = ext.glassFill,
                                        border = BorderStroke(1.dp, ext.glassBorder)
                                    ) {
                                        Text(
                                            text = cmd,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                items(messages, key = { it.id }) { msg ->
                    ChatBubbleCard(
                        message = msg,
                        onSpeak = {
                            haptics.tap()
                            viewModel.speakText(msg.content)
                        },
                        onCopy = {
                            haptics.tap()
                            viewModel.copyTextToClipboard(msg.content)
                        },
                        onShare = {
                            haptics.tap()
                            viewModel.shareTextContent("IRONMAN Reply", msg.content)
                        },
                        onSaveMemory = {
                            haptics.confirm()
                            viewModel.saveMessageToMemory(msg.content)
                        },
                        onOpenProviders = {
                            haptics.tap()
                            onJumpToSettingsTab()
                        },
                        modifier = Modifier.animateItem()
                    )
                }

                if (streamingReply.isNotEmpty()) {
                    item(key = "streaming_bubble") {
                        ChatBubbleCard(
                            message = ChatMessageEntity(
                                role = "assistant",
                                content = streamingReply,
                                agentName = selectedAgent.name,
                                providerLabel = "Streaming..."
                            ),
                            onSpeak = {},
                            onCopy = {},
                            onShare = {},
                            onSaveMemory = {}
                        )
                    }
                }
            }

            // Bottom Liquid Glass input dock with neon rim when typing
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .neonGlowBorder(
                        color = headerGlow,
                        secondaryColor = headerSecondary,
                        cornerRadius = 26.dp,
                        active = inputText.isNotBlank() || isListening,
                        strokeWidth = 1.3.dp
                    ),
                cornerRadius = 26.dp,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("attach_screen_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ImageSearch,
                            contentDescription = "Analyze screenshot",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = "Ask Ironman...",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        singleLine = false,
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (inputText.isNotBlank()) {
                                    viewModel.sendMessage(inputText)
                                    inputText = ""
                                }
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_input_field")
                    )

                    IconButton(
                        onClick = { triggerVoice() },
                        modifier = Modifier.testTag("mic_button")
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Filled.MicOff
                            else if (isSpeaking) Icons.Filled.GraphicEq
                            else Icons.Filled.Mic,
                            contentDescription = if (isListening) "Stop listening" else "Speak command",
                            tint = if (isListening) ext.danger else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .testTag("send_button")
                            .clickable {
                                if (inputText.isNotBlank()) {
                                    haptics.click()
                                    viewModel.sendMessage(inputText)
                                    inputText = ""
                                }
                            },
                        shape = CircleShape,
                        color = if (inputText.isNotBlank()) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send message",
                                tint = if (inputText.isNotBlank()) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleCard(
    message: ChatMessageEntity,
    onSpeak: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSaveMemory: () -> Unit,
    onOpenProviders: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ext = LocalIronmanColors.current
    val isUser = message.role == "user"
    val isSystemError = message.role == "system"

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (isUser) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.84f),
                shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        } else {
            GlassCard(
                modifier = Modifier.fillMaxWidth(0.94f),
                cornerRadius = 20.dp,
                contentPadding = PaddingValues(14.dp),
                borderColor = if (isSystemError) ext.danger.copy(alpha = 0.6f) else ext.glassBorder
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = message.agentName,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSystemError) ext.danger else MaterialTheme.colorScheme.primary
                    )
                    val meta = buildString {
                        append(message.providerLabel)
                        if (message.latencyMs > 0) append(" • ${message.latencyMs}ms")
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isSystemError) ext.danger else MaterialTheme.colorScheme.onSurface
                )
                if (isSystemError) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenProviders,
                        modifier = Modifier.testTag("error_open_providers_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = "Open AI Provider Vault",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Open AI Provider Vault")
                    }
                } else if (message.id > 0) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(onClick = onCopy) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Copy reply",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onShare) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "Share reply",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onSpeak) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Read reply aloud",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onSaveMemory) {
                            Icon(
                                imageVector = Icons.Filled.BookmarkAdd,
                                contentDescription = "Save reply to memory",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
