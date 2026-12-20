package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.IronmanViewModel
import com.example.R
import com.example.data.AiProviderEntity
import com.example.data.AuthType
import com.example.data.ProviderType
import com.example.data.ThemeMode
import com.example.ui.components.CrossDeviceSyncPanel
import com.example.ui.components.GlassCard
import com.example.ui.components.KokoroTtsPanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalIronmanColors

@Composable
fun SettingsScreen(
    viewModel: IronmanViewModel,
    onOpenProviderConfig: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalIronmanColors.current
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val testingId by viewModel.testingProviderId.collectAsStateWithLifecycle()
    val telemetry by viewModel.deviceTelemetry.collectAsStateWithLifecycle()

    var editingProvider by remember { mutableStateOf<AiProviderEntity?>(null) }
    var showAddProvider by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // AI Providers Vault Entry Card
        item {
            SectionHeader(
                title = "AI Providers",
                subtitle = "Keys encrypted with Android Keystore AES-256-GCM",
                trailing = {
                    Button(
                        onClick = onOpenProviderConfig,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("open_provider_vault_button")
                    ) {
                        Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Configure Vault")
                    }
                }
            )
        }

        items(providers, key = { it.id }) { provider ->
            val isBuiltin = provider.providerType == ProviderType.FIREBASE_GEMINI.name
            GlassCard(
                borderColor = if (provider.isDefault) MaterialTheme.colorScheme.primary else null
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = provider.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${provider.modelId} • ${viewModel.getMaskedKey(provider.secretAlias)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (provider.isDefault) StatusPill(label = "DEFAULT", color = ext.success)
                        if (provider.isFallback) StatusPill(label = "FALLBACK", color = ext.orbCore)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Status: ${provider.lastTestStatus}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { viewModel.testProvider(provider) },
                        enabled = testingId != provider.id
                    ) {
                        if (testingId == provider.id) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("Test")
                    }
                    if (!provider.isDefault) {
                        OutlinedButton(onClick = { viewModel.setDefaultProvider(provider) }) {
                            Text("Set Default")
                        }
                    }
                    if (!provider.isFallback) {
                        OutlinedButton(onClick = { viewModel.setFallbackProvider(provider) }) {
                            Text("Set Fallback")
                        }
                    }
                    if (!isBuiltin) {
                        IconButton(onClick = { editingProvider = provider }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit provider", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { viewModel.deleteProvider(provider) }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete provider", tint = ext.danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Voice & Kokoro Open TTS Section
        item {
            Spacer(Modifier.height(4.dp))
            SectionHeader(
                title = "Voice & Kokoro TTS",
                subtitle = "Streaming AudioTrack PCM with automatic Android TTS fallback"
            )
        }

        item {
            KokoroTtsPanel(viewModel = viewModel)
        }

        // Appearance & Security
        item {
            SectionHeader(title = "Appearance & Security")
        }
        item {
            GlassCard {
                Text("Theme", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = prefs.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SettingsToggleRow(
                        title = "Material You dynamic color",
                        subtitle = "Match system wallpaper palette (Android 12+)",
                        checked = prefs.dynamicColorEnabled,
                        onChange = { viewModel.setDynamicColorEnabled(it) }
                    )
                }
                SettingsToggleRow(
                    title = "Confirm sensitive actions",
                    subtitle = "Prompt before launching apps, scrolling, or opening URLs",
                    checked = prefs.confirmSensitiveActions,
                    onChange = { viewModel.setConfirmSensitive(it) }
                )
                SettingsToggleRow(
                    title = "Haptic feedback",
                    subtitle = "Tactile pulse on orb, send, and emergency stop",
                    checked = prefs.hapticsEnabled,
                    onChange = { viewModel.setHapticsEnabled(it) }
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = ext.success, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Hardware attestation active • Android Keystore AES-256-GCM • Zero plaintext logging",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Phase 9: Android System Assistant, Quick Settings Tile & Live Telemetry
        item {
            SectionHeader(
                title = "System Assistant & Telemetry",
                subtitle = "Live Android device pulse & Quick Settings tile",
                trailing = {
                    IconButton(onClick = { viewModel.refreshDeviceTelemetry() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh telemetry")
                    }
                }
            )
        }
        item {
            GlassCard {
                Text(
                    text = "${telemetry.deviceLabel} • ${telemetry.androidVersion}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = telemetry.toCompactLine(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Tip: Swipe down Android Quick Settings, tap Edit, and drag \"Ask Ironman\" to launch voice commands from any app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Phase 11: Cross-Device Cloud Synchronization
        item {
            SectionHeader(
                title = "Cross-Device Cloud Sync",
                subtitle = "Google Sign-In & Firestore Enterprise sync across Android devices"
            )
        }
        item {
            CrossDeviceSyncPanel(viewModel = viewModel)
        }

        // Phase 12: Release Readiness & Self-Diagnostics
        item {
            SectionHeader(
                title = "Build & Release Health",
                subtitle = "Play compliance, manifest services & security audit"
            )
        }
        item {
            val ctx = LocalContext.current
            var report by remember {
                mutableStateOf(com.example.services.ReleaseDiagnosticsHelper.runAudit(ctx))
            }
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_ironman_core_logo),
                        contentDescription = "IRONMAN app logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "IRONMAN ${report.versionLabel} • ${report.buildModeLabel}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${report.storedKeyCount} Keystore secret(s) • Zero broad storage permissions",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        label = if (report.allPassed) "VERIFIED" else "CHECK",
                        color = if (report.allPassed) ext.success else ext.warning
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Title Policy: ${if (report.appNameLengthOk) "Pass" else "Check"} • Photo Picker Only: ${if (report.storagePermissionFree) "Pass" else "Check"} • Services: ${if (report.accessibilityDeclared && report.quickTileDeclared) "Pass" else "Check"} • Cloud DB: ${if (report.firestoreConfigPresent) "Ready" else "Missing"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { report = com.example.services.ReleaseDiagnosticsHelper.runAudit(ctx) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("run_release_diagnostics_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Diagnostics")
                    }
                    Button(
                        onClick = {
                            val base = prefs.githubUrl.trimEnd('/')
                            val releasesUrl = if (base.contains("/releases")) base else "$base/releases"
                            com.example.services.AndroidActionExecutor.openUrl(ctx, releasesUrl)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_releases_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Releases")
                    }
                }
            }
        }
    }

    if (showAddProvider || editingProvider != null) {
        ProviderEditorDialog(
            existing = editingProvider,
            onDismiss = {
                showAddProvider = false
                editingProvider = null
            },
            onSave = { name, type, baseUrl, endpoint, modelId, authType, key, headers, temp, maxTok, timeout, stream ->
                viewModel.saveProvider(
                    existingId = editingProvider?.id,
                    name = name,
                    type = type,
                    baseUrl = baseUrl,
                    endpointPath = endpoint,
                    modelId = modelId,
                    authType = authType,
                    apiKey = key,
                    customHeadersJson = headers,
                    temperature = temp,
                    maxTokens = maxTok,
                    timeoutSeconds = timeout,
                    streaming = stream
                )
                showAddProvider = false
                editingProvider = null
            }
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ProviderEditorDialog(
    existing: AiProviderEntity?,
    onDismiss: () -> Unit,
    onSave: (String, ProviderType, String, String, String, AuthType, String, String, Float, Int, Int, Boolean) -> Unit
) {
    var type by remember {
        mutableStateOf(
            runCatching { ProviderType.valueOf(existing?.providerType.orEmpty()) }
                .getOrDefault(ProviderType.OPENAI)
        )
    }
    var name by remember { mutableStateOf(existing?.name ?: type.displayName) }
    var baseUrl by remember { mutableStateOf(existing?.baseUrl ?: type.defaultBaseUrl) }
    var endpoint by remember { mutableStateOf(existing?.endpointPath ?: "/chat/completions") }
    var modelId by remember { mutableStateOf(existing?.modelId ?: type.defaultModel) }
    var authType by remember {
        mutableStateOf(
            runCatching { AuthType.valueOf(existing?.authType.orEmpty()) }
                .getOrDefault(AuthType.BEARER)
        )
    }
    var apiKey by remember { mutableStateOf("") }
    var headersJson by remember { mutableStateOf(existing?.customHeadersJson.orEmpty()) }
    var temp by remember { mutableFloatStateOf(existing?.temperature ?: 0.7f) }
    var maxTokens by remember { mutableStateOf((existing?.maxTokens ?: 2048).toString()) }
    var timeout by remember { mutableStateOf((existing?.timeoutSeconds ?: 30).toString()) }
    var streaming by remember { mutableStateOf(existing?.streamingEnabled ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add AI Provider" else "Edit AI Provider") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (existing == null) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProviderType.entries
                            .filter { it != ProviderType.FIREBASE_GEMINI }
                            .forEach { option ->
                                FilterChip(
                                    selected = type == option,
                                    onClick = {
                                        type = option
                                        name = option.displayName
                                        baseUrl = option.defaultBaseUrl
                                        modelId = option.defaultModel
                                        endpoint = if (option == ProviderType.ANTHROPIC) "/messages" else "/chat/completions"
                                        authType = when (option) {
                                            ProviderType.ANTHROPIC -> AuthType.X_API_KEY
                                            ProviderType.OLLAMA -> AuthType.NONE
                                            else -> AuthType.BEARER
                                        }
                                    },
                                    label = { Text(option.displayName) }
                                )
                            }
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Provider name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(if (existing != null) "API Key (leave blank to keep)" else "API Key (Keystore encrypted)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Base URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = endpoint, onValueChange = { endpoint = it }, label = { Text("Endpoint path") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = modelId, onValueChange = { modelId = it }, label = { Text("Model ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AuthType.entries.forEach { a ->
                        FilterChip(
                            selected = authType == a,
                            onClick = { authType = a },
                            label = { Text(a.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = headersJson,
                    onValueChange = { headersJson = it },
                    label = { Text("Custom headers JSON (optional)") },
                    placeholder = { Text("{\"HTTP-Referer\":\"https://ironman.app\"}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Temperature: ${"%.2f".format(temp)}", style = MaterialTheme.typography.labelLarge)
                Slider(value = temp, onValueChange = { temp = it }, valueRange = 0f..2f)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = maxTokens, onValueChange = { maxTokens = it.filter(Char::isDigit) }, label = { Text("Max tokens") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = timeout, onValueChange = { timeout = it.filter(Char::isDigit) }, label = { Text("Timeout (s)") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable streaming", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = streaming, onCheckedChange = { streaming = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    name,
                    type,
                    baseUrl,
                    endpoint,
                    modelId,
                    authType,
                    apiKey,
                    headersJson,
                    temp,
                    maxTokens.toIntOrNull() ?: 2048,
                    timeout.toIntOrNull() ?: 30,
                    streaming
                )
            }) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
