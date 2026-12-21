package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.IronmanViewModel
import com.example.data.AiProviderEntity
import com.example.data.AuthType
import com.example.data.ProviderType
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalIronmanColors

private data class ProviderPreset(
    val type: ProviderType,
    val label: String,
    val keyHint: String,
    val keyPrefix: String,
    val defaultBaseUrl: String,
    val defaultEndpoint: String,
    val defaultAuth: AuthType,
    val models: List<String>,
    val showUrlProminent: Boolean = false
)

private val providerPresets = listOf(
    ProviderPreset(
        type = ProviderType.OPENAI,
        label = "OpenAI",
        keyHint = "sk-proj-...",
        keyPrefix = "sk-",
        defaultBaseUrl = ProviderType.OPENAI.defaultBaseUrl,
        defaultEndpoint = "/chat/completions",
        defaultAuth = AuthType.BEARER,
        models = listOf("gpt-4o-mini", "gpt-4o", "o3-mini", "gpt-4.1-mini")
    ),
    ProviderPreset(
        type = ProviderType.CUSTOM_OPENAI,
        label = "NVIDIA NIM",
        keyHint = "nvapi-...",
        keyPrefix = "nvapi-",
        defaultBaseUrl = "https://integrate.api.nvidia.com/v1",
        defaultEndpoint = "/chat/completions",
        defaultAuth = AuthType.BEARER,
        models = listOf(
            "meta/llama-3.3-70b-instruct",
            "deepseek-ai/deepseek-r1",
            "qwen/qwen2.5-72b-instruct",
            "mistralai/mistral-large-2-instruct"
        ),
        showUrlProminent = true
    ),
    ProviderPreset(
        type = ProviderType.ANTHROPIC,
        label = "Anthropic",
        keyHint = "sk-ant-api03-...",
        keyPrefix = "sk-ant-",
        defaultBaseUrl = ProviderType.ANTHROPIC.defaultBaseUrl,
        defaultEndpoint = "/messages",
        defaultAuth = AuthType.X_API_KEY,
        models = listOf("claude-sonnet-4-20250514", "claude-3-5-haiku-latest", "claude-opus-4-20250514")
    ),
    ProviderPreset(
        type = ProviderType.OPENROUTER,
        label = "OpenRouter",
        keyHint = "sk-or-v1-...",
        keyPrefix = "sk-or-",
        defaultBaseUrl = ProviderType.OPENROUTER.defaultBaseUrl,
        defaultEndpoint = "/chat/completions",
        defaultAuth = AuthType.BEARER,
        models = listOf(
            "google/gemini-2.5-flash",
            "openai/gpt-4o-mini",
            "anthropic/claude-3.5-sonnet",
            "meta-llama/llama-3.3-70b-instruct"
        )
    ),
    ProviderPreset(
        type = ProviderType.GEMINI_API,
        label = "Gemini API",
        keyHint = "AIza...",
        keyPrefix = "AIza",
        defaultBaseUrl = ProviderType.GEMINI_API.defaultBaseUrl,
        defaultEndpoint = "/chat/completions",
        defaultAuth = AuthType.BEARER,
        models = listOf("gemini-2.5-flash", "gemini-2.5-pro")
    ),
    ProviderPreset(
        type = ProviderType.CUSTOM_OPENAI,
        label = "Groq",
        keyHint = "gsk_...",
        keyPrefix = "gsk_",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultEndpoint = "/chat/completions",
        defaultAuth = AuthType.BEARER,
        models = listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant", "mixtral-8x7b-32768"),
        showUrlProminent = true
    ),
    ProviderPreset(
        type = ProviderType.CUSTOM_OPENAI,
        label = "DeepSeek",
        keyHint = "sk-...",
        keyPrefix = "sk-",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultEndpoint = "/chat/completions",
        defaultAuth = AuthType.BEARER,
        models = listOf("deepseek-chat", "deepseek-reasoner"),
        showUrlProminent = true
    ),
    ProviderPreset(
        type = ProviderType.OLLAMA,
        label = "Ollama",
        keyHint = "Optional (local)",
        keyPrefix = "",
        defaultBaseUrl = ProviderType.OLLAMA.defaultBaseUrl,
        defaultEndpoint = "/chat/completions",
        defaultAuth = AuthType.NONE,
        models = listOf("llama3.2", "qwen2.5:7b", "mistral"),
        showUrlProminent = true
    ),
    ProviderPreset(
        type = ProviderType.CUSTOM_OPENAI,
        label = "Custom API",
        keyHint = "Optional API key",
        keyPrefix = "",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultEndpoint = "/chat/completions",
        defaultAuth = AuthType.BEARER,
        models = listOf("default"),
        showUrlProminent = true
    )
)

@Composable
fun ProviderConfigScreen(
    viewModel: IronmanViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val ext = LocalIronmanColors.current
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val testingId by viewModel.testingProviderId.collectAsStateWithLifecycle()

    var showForm by remember { mutableStateOf(false) }
    var editingProvider by remember { mutableStateOf<AiProviderEntity?>(null) }
    var selectedPreset by remember { mutableStateOf(providerPresets.first()) }
    var keyRefreshTick by remember { mutableStateOf(0) }

    val encryptedKeyCount = remember(providers, keyRefreshTick) {
        viewModel.getEncryptedKeyCount()
    }

    fun openPreset(preset: ProviderPreset) {
        editingProvider = null
        selectedPreset = preset
        showForm = true
    }

    fun openEdit(provider: AiProviderEntity) {
        val type = runCatching { ProviderType.valueOf(provider.providerType) }
            .getOrDefault(ProviderType.OPENAI)
        selectedPreset = providerPresets.firstOrNull { it.type == type } ?: providerPresets.first()
        editingProvider = provider
        showForm = true
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header with Back navigation
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("provider_config_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI Provider Vault",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "OpenAI, Anthropic, OpenRouter & custom endpoints",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Hardware Encryption Status Banner
        item {
            GlassCard(
                cornerRadius = 22.dp,
                borderColor = ext.success.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ext.success.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, ext.success.copy(alpha = 0.4f)),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Security,
                                contentDescription = null,
                                tint = ext.success,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Android Keystore",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            StatusPill(label = "AES-256-GCM", color = ext.success)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "$encryptedKeyCount encrypted key(s) stored • Decrypted in memory only • Never logged or backed up",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Quick Add Presets Row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Quick Add Provider",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    providerPresets.forEach { preset ->
                        val accent = presetAccent(preset.type, ext)
                        Surface(
                            modifier = Modifier.testTag("preset_${preset.type.name.lowercase()}"),
                            onClick = { openPreset(preset) },
                            shape = RoundedCornerShape(16.dp),
                            color = accent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.42f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Expandable Full Provider Configuration Form
        item {
            AnimatedVisibility(visible = showForm) {
                ProviderInlineForm(
                    preset = selectedPreset,
                    existing = editingProvider,
                    hasExistingKey = editingProvider?.let { viewModel.hasStoredKey(it.secretAlias) } == true,
                    onCancel = {
                        showForm = false
                        editingProvider = null
                    },
                    onSave = { name, type, baseUrl, endpoint, modelId, authType, apiKey, headers, temp, maxTok, timeout, stream, setAsDefault ->
                        viewModel.saveProvider(
                            existingId = editingProvider?.id,
                            name = name,
                            type = type,
                            baseUrl = baseUrl,
                            endpointPath = endpoint,
                            modelId = modelId,
                            authType = authType,
                            apiKey = apiKey,
                            customHeadersJson = headers,
                            temperature = temp,
                            maxTokens = maxTok,
                            timeoutSeconds = timeout,
                            streaming = stream,
                            setAsDefault = setAsDefault
                        )
                        keyRefreshTick++
                        showForm = false
                        editingProvider = null
                    }
                )
            }
        }

        // Configured Providers List Header
        item {
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Configured Providers (${providers.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (!showForm) {
                    TextButton(
                        onClick = { openPreset(providerPresets.first()) },
                        modifier = Modifier.testTag("open_provider_form_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Custom Key")
                    }
                }
            }
        }

        items(providers, key = { it.id }) { provider ->
            val type = runCatching { ProviderType.valueOf(provider.providerType) }
                .getOrDefault(ProviderType.CUSTOM_OPENAI)
            val isBuiltin = type == ProviderType.FIREBASE_GEMINI
            val accent = presetAccent(type, ext)
            val hasKey = viewModel.hasStoredKey(provider.secretAlias)
            val masked = viewModel.getMaskedKey(provider.secretAlias)

            GlassCard(
                borderColor = when {
                    provider.isDefault -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                    else -> accent.copy(alpha = 0.28f)
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = accent.copy(alpha = 0.14f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isBuiltin) Icons.Filled.Security else Icons.Filled.Key,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = provider.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = provider.modelId,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (provider.isDefault) StatusPill(label = "DEFAULT", color = ext.success)
                        if (provider.isFallback) StatusPill(label = "FALLBACK", color = ext.orbCore)
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Masked Key Row with Hardware Lock Badge
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isBuiltin || hasKey) Icons.Filled.Lock else Icons.Filled.KeyOff,
                                contentDescription = null,
                                tint = if (isBuiltin || hasKey) ext.success else ext.warning,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = masked,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = if (isBuiltin) "ATTESTED" else if (hasKey) "ENCRYPTED" else "NO KEY",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isBuiltin || hasKey) ext.success else ext.warning
                        )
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
                        enabled = testingId != provider.id,
                        modifier = Modifier.testTag("test_provider_${provider.id}")
                    ) {
                        if (testingId == provider.id) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                        } else {
                            Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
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
                        IconButton(onClick = { openEdit(provider) }) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = "Edit provider",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (hasKey) {
                            IconButton(onClick = {
                                viewModel.clearProviderKey(provider)
                                keyRefreshTick++
                            }) {
                                Icon(
                                    Icons.Filled.KeyOff,
                                    contentDescription = "Wipe encrypted key",
                                    tint = ext.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        IconButton(onClick = {
                            viewModel.deleteProvider(provider)
                            keyRefreshTick++
                        }) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "Delete provider",
                                tint = ext.danger,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderInlineForm(
    preset: ProviderPreset,
    existing: AiProviderEntity?,
    hasExistingKey: Boolean,
    onCancel: () -> Unit,
    onSave: (String, ProviderType, String, String, String, AuthType, String, String, Float, Int, Int, Boolean, Boolean) -> Unit
) {
    val ext = LocalIronmanColors.current
    var name by remember(preset, existing) { mutableStateOf(existing?.name ?: preset.label) }
    var apiKey by remember(preset, existing) { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }
    var baseUrl by remember(preset, existing) { mutableStateOf(existing?.baseUrl ?: preset.defaultBaseUrl) }
    var endpoint by remember(preset, existing) { mutableStateOf(existing?.endpointPath ?: preset.defaultEndpoint) }
    var modelId by remember(preset, existing) { mutableStateOf(existing?.modelId ?: preset.models.first()) }
    var authType by remember(preset, existing) {
        mutableStateOf(
            runCatching { AuthType.valueOf(existing?.authType.orEmpty()) }
                .getOrDefault(preset.defaultAuth)
        )
    }
    var customHeaders by remember(preset, existing) { mutableStateOf(existing?.customHeadersJson.orEmpty()) }
    var temperature by remember(preset, existing) { mutableFloatStateOf(existing?.temperature ?: 0.7f) }
    var maxTokens by remember(preset, existing) { mutableStateOf((existing?.maxTokens ?: 2048).toString()) }
    var timeout by remember(preset, existing) { mutableStateOf((existing?.timeoutSeconds ?: 30).toString()) }
    var streaming by remember(preset, existing) { mutableStateOf(existing?.streamingEnabled ?: true) }
    var setAsDefault by remember(preset, existing) { mutableStateOf(existing?.isDefault ?: true) }
    var showAdvanced by remember { mutableStateOf(false) }
    val resolvedPreview = remember(baseUrl, endpoint, preset) {
        com.example.ai.CustomProviderClient.resolveEndpointUrl(
            rawBaseUrl = baseUrl,
            rawEndpointPath = endpoint,
            providerType = preset.type.name
        )
    }

    val keyWarning = remember(apiKey, preset) {
        when {
            apiKey.isBlank() -> null
            preset.keyPrefix.isNotBlank() && !apiKey.trim().startsWith(preset.keyPrefix) ->
                "Heads up: ${preset.label} keys usually start with \"${preset.keyPrefix}\""
            else -> null
        }
    }

    GlassCard(
        cornerRadius = 24.dp,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (existing == null) "Configure ${preset.label}" else "Edit ${existing.name}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Encrypted with Keystore before saving to device",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.success
                )
            }
            IconButton(onClick = onCancel) {
                Icon(Icons.Filled.Close, contentDescription = "Close form")
            }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Display name") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("provider_name_input")
        )

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = {
                Text(
                    if (hasExistingKey) "API Key (leave blank to keep encrypted key)"
                    else "API Key (${preset.keyHint})"
                )
            },
            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = ext.success) },
            trailingIcon = {
                IconButton(onClick = { showApiKey = !showApiKey }) {
                    Icon(
                        imageVector = if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (showApiKey) "Hide key" else "Reveal key"
                    )
                }
            },
            visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
            supportingText = if (keyWarning != null) {
                { Text(keyWarning, color = ext.warning) }
            } else null,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("provider_apikey_input")
        )

        Spacer(Modifier.height(10.dp))

        Text("Recommended Models", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            preset.models.forEach { presetModel ->
                FilterChip(
                    selected = modelId == presetModel,
                    onClick = { modelId = presetModel },
                    label = { Text(presetModel) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = modelId,
            onValueChange = { modelId = it },
            label = { Text("Model ID") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("provider_model_input")
        )

        if (preset.showUrlProminent || existing != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Base URL") },
                placeholder = { Text(preset.defaultBaseUrl) },
                supportingText = if (resolvedPreview.isNotBlank()) {
                    { Text("POST -> $resolvedPreview", style = MaterialTheme.typography.labelSmall) }
                } else null,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("provider_baseurl_input")
            )
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Set as Default AI Engine", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = setAsDefault, onCheckedChange = { setAsDefault = it })
        }

        Spacer(Modifier.height(4.dp))
        TextButton(onClick = { showAdvanced = !showAdvanced }) {
            Text(if (showAdvanced) "Hide Advanced Settings" else "Show Advanced (URL, Auth, Temp, Timeout)")
        }

        AnimatedVisibility(visible = showAdvanced) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!preset.showUrlProminent && existing == null) {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it },
                    label = { Text("Endpoint Path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AuthType.entries.forEach { auth ->
                        FilterChip(
                            selected = authType == auth,
                            onClick = { authType = auth },
                            label = { Text(auth.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = customHeaders,
                    onValueChange = { customHeaders = it },
                    label = { Text("Custom headers JSON (optional)") },
                    placeholder = { Text("{\"HTTP-Referer\":\"https://ironman.app\"}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Temperature: ${"%.2f".format(temperature)}", style = MaterialTheme.typography.labelLarge)
                Slider(value = temperature, onValueChange = { temperature = it }, valueRange = 0f..2f)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = maxTokens,
                        onValueChange = { maxTokens = it.filter(Char::isDigit) },
                        label = { Text("Max tokens") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = timeout,
                        onValueChange = { timeout = it.filter(Char::isDigit) },
                        label = { Text("Timeout (s)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable streaming responses", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = streaming, onCheckedChange = { streaming = it })
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f)
            ) {
                Text("Cancel")
            }
            Button(
                onClick = {
                    onSave(
                        name,
                        preset.type,
                        baseUrl,
                        endpoint,
                        modelId,
                        authType,
                        apiKey,
                        customHeaders,
                        temperature,
                        maxTokens.toIntOrNull() ?: 2048,
                        timeout.toIntOrNull() ?: 30,
                        streaming,
                        setAsDefault
                    )
                },
                enabled = name.isNotBlank() && modelId.isNotBlank(),
                modifier = Modifier
                    .weight(1.4f)
                    .testTag("save_encrypted_provider_button")
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Encrypt & Save")
            }
        }
    }
}

private fun presetAccent(type: ProviderType, ext: com.example.ui.theme.IronmanExtendedColors): Color =
    when (type) {
        ProviderType.FIREBASE_GEMINI -> ext.orbCore
        ProviderType.OPENAI -> ext.success
        ProviderType.ANTHROPIC -> ext.warning
        ProviderType.OPENROUTER -> ext.orbThinking
        ProviderType.GEMINI_API -> ext.orbCore
        ProviderType.OLLAMA -> ext.orbGlow
        ProviderType.CUSTOM_OPENAI -> ext.orbSpeaking
    }
