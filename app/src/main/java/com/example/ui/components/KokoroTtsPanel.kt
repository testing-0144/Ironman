package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.IronmanViewModel
import com.example.ai.KokoroPlaybackState
import com.example.data.TtsEngine
import com.example.data.VoiceLanguage
import com.example.ui.theme.LocalIronmanColors
import java.util.Locale

private val KOKORO_REGIONS = listOf("All", "US", "UK", "Hindi", "Other")
private val KOKORO_FORMATS = listOf("pcm", "mp3", "wav", "opus")
private val SPEED_PRESETS = listOf(0.8f, 1.0f, 1.2f, 1.5f)

@Composable
fun KokoroTtsPanel(
    viewModel: IronmanViewModel,
    modifier: Modifier = Modifier
) {
    val ext = LocalIronmanColors.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val kokoroStatus by viewModel.kokoroStatus.collectAsStateWithLifecycle()
    val telemetry by viewModel.kokoroTelemetry.collectAsStateWithLifecycle()
    val voices by viewModel.kokoroVoices.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()

    var kokoroUrl by remember(prefs.kokoroBaseUrl) { mutableStateOf(prefs.kokoroBaseUrl) }
    var kokoroVoice by remember(prefs.kokoroVoice) { mutableStateOf(prefs.kokoroVoice) }
    var kokoroFormat by remember(prefs.kokoroFormat) { mutableStateOf(prefs.kokoroFormat) }
    var streamingEnabled by remember(prefs.kokoroStreamingEnabled) { mutableStateOf(prefs.kokoroStreamingEnabled) }
    var speechSpeed by remember(prefs.speechSpeed) { mutableFloatStateOf(prefs.speechSpeed) }
    var selectedRegion by remember { mutableStateOf("All") }
    var previewScript by remember {
        mutableStateOf("Good evening. Ironman voice synthesis is online and streaming cleanly.")
    }

    val filteredVoices = remember(voices, selectedRegion) {
        if (selectedRegion == "All") voices
        else voices.filter { it.region.equals(selectedRegion, ignoreCase = true) }
    }

    val stateColor = when (telemetry.state) {
        KokoroPlaybackState.STREAMING, KokoroPlaybackState.PLAYING -> ext.orbSpeaking
        KokoroPlaybackState.CONNECTING -> ext.orbCore
        KokoroPlaybackState.FALLBACK -> ext.warning
        KokoroPlaybackState.ERROR -> ext.danger
        KokoroPlaybackState.IDLE -> ext.success
    }

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = if (isSpeaking) ext.orbSpeaking.copy(alpha = 0.65f) else null
    ) {
        // Live Telemetry Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = "Kokoro TTS Studio",
                    tint = stateColor,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Kokoro Audio Studio",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = telemetry.lastMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            StatusPill(
                label = telemetry.state.label,
                color = stateColor,
                pulse = telemetry.state == KokoroPlaybackState.STREAMING ||
                    telemetry.state == KokoroPlaybackState.CONNECTING ||
                    telemetry.state == KokoroPlaybackState.PLAYING
            )
        }

        Spacer(Modifier.height(10.dp))

        // Telemetry Metrics Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TelemetryMiniBox(
                label = "TTFB",
                value = if (telemetry.ttfbMs > 0L) "${telemetry.ttfbMs} ms" else "—",
                modifier = Modifier.weight(1f)
            )
            TelemetryMiniBox(
                label = "STREAM",
                value = "${telemetry.bytesReceived / 1024L} KB",
                modifier = Modifier.weight(1f)
            )
            TelemetryMiniBox(
                label = "CACHE",
                value = "${telemetry.cacheCount} (${telemetry.cacheSizeKb} KB)",
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = ext.glassBorder.copy(alpha = 0.35f))
        Spacer(Modifier.height(12.dp))

        // Language & Engine Selection
        Text("Spoken & Reply Language", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VoiceLanguage.entries.forEach { lang ->
                FilterChip(
                    selected = prefs.language == lang,
                    onClick = { viewModel.setLanguage(lang) },
                    label = { Text(lang.label) },
                    modifier = Modifier.testTag("kokoro_lang_${lang.name.lowercase(Locale.US)}")
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Text("TTS Engine", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TtsEngine.entries.forEach { eng ->
                FilterChip(
                    selected = prefs.ttsEngine == eng,
                    onClick = { viewModel.setTtsEngine(eng) },
                    label = { Text(eng.label) },
                    modifier = Modifier.testTag("tts_engine_${eng.name.lowercase(Locale.US)}")
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = kokoroUrl,
            onValueChange = { kokoroUrl = it },
            label = { Text("Kokoro Open TTS Server URL") },
            placeholder = { Text("http://10.0.2.2:8880") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("kokoro_server_url_input")
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Status: $kokoroStatus",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = { viewModel.testKokoroServer(kokoroUrl) },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.testTag("kokoro_sync_voices_button")
            ) {
                Icon(Icons.Filled.Sync, contentDescription = "Test and sync voices", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Test & Sync Voices")
            }
        }

        Spacer(Modifier.height(12.dp))

        // Region Filter + Dynamic Voice Picker
        Text("Voice Selection (${filteredVoices.size})", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            KOKORO_REGIONS.forEach { region ->
                FilterChip(
                    selected = selectedRegion == region,
                    onClick = { selectedRegion = region },
                    label = { Text(region) },
                    modifier = Modifier.testTag("kokoro_region_${region.lowercase(Locale.US)}")
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        if (filteredVoices.isEmpty()) {
            Text(
                text = "No voices match \"$selectedRegion\" yet — try All or sync from your Kokoro server.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filteredVoices.forEach { voice ->
                    val badge = "${voice.region} • ${voice.gender.first()}"
                    FilterChip(
                        selected = kokoroVoice == voice.id,
                        onClick = { kokoroVoice = voice.id },
                        label = { Text("${voice.label} ($badge)") },
                        modifier = Modifier.testTag("kokoro_voice_${voice.id}")
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Speech Rate Slider & Quick Presets
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Speech Rate", style = MaterialTheme.typography.labelLarge)
            Text(
                text = String.format(Locale.US, "%.2fx", speechSpeed),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        Slider(
            value = speechSpeed,
            onValueChange = { speechSpeed = it },
            valueRange = 0.5f..2.0f,
            modifier = Modifier.testTag("kokoro_speed_slider")
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SPEED_PRESETS.forEach { preset ->
                val isSelected = kotlin.math.abs(speechSpeed - preset) < 0.04f
                FilterChip(
                    selected = isSelected,
                    onClick = { speechSpeed = preset },
                    label = { Text(String.format(Locale.US, "%.1fx", preset)) },
                    modifier = Modifier.testTag("kokoro_speed_${(preset * 10).toInt()}")
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Streaming PCM Toggle + Audio Format
        KokoroToggleRow(
            title = "Live PCM streaming",
            subtitle = "Stream 24kHz AudioTrack chunks for instant first-word latency (falls back automatically)",
            checked = streamingEnabled,
            onChange = {
                streamingEnabled = it
                if (it) kokoroFormat = "pcm"
            },
            testTag = "kokoro_streaming_switch"
        )
        Spacer(Modifier.height(4.dp))
        Text("Audio Format", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KOKORO_FORMATS.forEach { fmt ->
                FilterChip(
                    selected = kokoroFormat.equals(fmt, ignoreCase = true),
                    onClick = {
                        kokoroFormat = fmt
                        streamingEnabled = (fmt == "pcm")
                    },
                    label = { Text(fmt.uppercase(Locale.US)) },
                    modifier = Modifier.testTag("kokoro_format_$fmt")
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Custom Preview Script
        OutlinedTextField(
            value = previewScript,
            onValueChange = { previewScript = it },
            label = { Text("Preview Script") },
            minLines = 2,
            maxLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("kokoro_preview_input")
        )

        Spacer(Modifier.height(10.dp))

        // Action Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSpeaking) {
                Button(
                    onClick = { viewModel.stopSpeaking() },
                    modifier = Modifier.testTag("kokoro_stop_button")
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = "Stop playback", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Stop")
                }
            } else {
                Button(
                    onClick = {
                        viewModel.previewKokoro(
                            text = previewScript,
                            engine = prefs.ttsEngine,
                            language = prefs.language,
                            baseUrl = kokoroUrl,
                            voice = kokoroVoice,
                            format = kokoroFormat,
                            speed = speechSpeed,
                            streamingEnabled = streamingEnabled
                        )
                    },
                    modifier = Modifier.testTag("kokoro_preview_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Preview voice", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Preview")
                }
            }
            OutlinedButton(
                onClick = {
                    viewModel.saveKokoroConfig(
                        baseUrl = kokoroUrl,
                        voice = kokoroVoice,
                        format = kokoroFormat,
                        speed = speechSpeed,
                        streamingEnabled = streamingEnabled
                    )
                },
                modifier = Modifier.testTag("kokoro_save_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = "Save Kokoro configuration", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save")
            }
            OutlinedButton(
                onClick = { viewModel.clearKokoroCache() },
                modifier = Modifier.testTag("kokoro_clear_cache_button")
            ) {
                Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear audio cache", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Clear Cache")
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = ext.glassBorder.copy(alpha = 0.35f))
        Spacer(Modifier.height(6.dp))

        // Preserved Voice Behavior Toggles
        KokoroToggleRow(
            title = "Auto-speak voice replies",
            subtitle = "Automatically read replies aloud after voice commands",
            checked = prefs.autoSpeakReplies,
            onChange = { viewModel.setAutoSpeak(it) },
            testTag = "kokoro_auto_speak_switch"
        )
        KokoroToggleRow(
            title = "Continuous dialogue mode",
            subtitle = "Keeps conversation context warm across voice turns",
            checked = prefs.continuousMode,
            onChange = { viewModel.setContinuousMode(it) },
            testTag = "kokoro_continuous_switch"
        )
        KokoroToggleRow(
            title = "Hey Ironman wake indicator",
            subtitle = "Note: OS limits unrestricted background mic; active while app is open",
            checked = prefs.wakeWordEnabled,
            onChange = { viewModel.setWakeWordEnabled(it) },
            testTag = "kokoro_wake_word_switch"
        )
    }
}

@Composable
private fun TelemetryMiniBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val ext = LocalIronmanColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = ext.glassFill,
        border = BorderStroke(1.dp, ext.glassBorder.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun KokoroToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
